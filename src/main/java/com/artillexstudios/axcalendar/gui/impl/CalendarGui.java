package com.artillexstudios.axcalendar.gui.impl;

import com.artillexstudios.axapi.scheduler.Scheduler;
import com.artillexstudios.axapi.utils.ContainerUtils;
import com.artillexstudios.axapi.utils.ItemBuilder;
import com.artillexstudios.axapi.utils.StringUtils;
import com.artillexstudios.axcalendar.AxCalendar;
import com.artillexstudios.axcalendar.enums.ClaimStatus;
import com.artillexstudios.axcalendar.gui.GuiFrame;
import com.artillexstudios.axcalendar.gui.data.Day;
import com.artillexstudios.axcalendar.gui.data.MenuManager;
import com.artillexstudios.axcalendar.gui.data.Reward;
import com.artillexstudios.axcalendar.utils.CalendarUtils;
import com.artillexstudios.axcalendar.utils.IpUtils;
import com.artillexstudios.axcalendar.utils.ItemBuilderUtil;
import com.artillexstudios.axcalendar.utils.RequirementUtils;
import com.artillexstudios.axcalendar.utils.SoundUtils;
import com.artillexstudios.axcalendar.utils.TimeUtils;
import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import it.unimi.dsi.fastutil.ints.IntSet;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

import static com.artillexstudios.axcalendar.AxCalendar.CONFIG;
import static com.artillexstudios.axcalendar.AxCalendar.MENU;
import static com.artillexstudios.axcalendar.AxCalendar.MESSAGEUTILS;

public class CalendarGui extends GuiFrame {
    private static final Set<CalendarGui> openMenus = ConcurrentHashMap.newKeySet();

    private final Gui gui;
    private final AtomicBoolean refreshing = new AtomicBoolean(false);
    private final AtomicBoolean refreshQueued = new AtomicBoolean(false);
    private final AtomicBoolean claiming = new AtomicBoolean(false);
    private volatile boolean opened;
    private volatile boolean closed;

    public CalendarGui(Player player) {
        super(MENU, player);

        this.gui = Gui.gui()
                .title(StringUtils.format(AxCalendar.getPlaceholderParser().setPlaceholders(player, MENU.getString("title"))))
                .rows(MENU.getInt("rows", 6))
                .disableAllInteractions()
                .create();

        setGui(gui);

        if (file.getSection("close") != null) {
            super.createItem("close", event -> Scheduler.get().run(player, task -> player.closeInventory(), null));
        }
        gui.setCloseGuiAction(event -> {
            closed = true;
            openMenus.remove(this);
        });
    }

    public static Set<CalendarGui> getOpenMenus() {
        return openMenus;
    }

    public static void refresh(@NotNull UUID uuid) {
        for (CalendarGui menu : openMenus) {
            if (menu.player.getUniqueId().equals(uuid)) menu.open();
        }
    }

    public static void closeAll() {
        for (CalendarGui menu : List.copyOf(openMenus)) {
            openMenus.remove(menu);
            menu.closed = true;
            if (AxCalendar.getInstance().isEnabled()) {
                Scheduler.get().run(menu.player, task -> menu.gui.close(menu.player), null);
            } else {
                menu.gui.close(menu.player);
            }
        }
    }

    public Player getPlayer() {
        return player;
    }

    public Gui getGui() {
        return gui;
    }

    public void open() {
        if (closed || !player.isOnline()) {
            openMenus.remove(this);
            return;
        }
        if (!refreshing.compareAndSet(false, true)) {
            refreshQueued.set(true);
            return;
        }

        final UUID uuid = player.getUniqueId();
        AxCalendar.getThreadedQueue().submit(() -> {
            try {
                final IntSet claimedDays = AxCalendar.getDatabase().claimedDays(uuid, CalendarUtils.getPeriod());
                Scheduler.get().run(player, task -> {
                    try {
                        render(claimedDays);
                        show();
                    } finally {
                        finishRefresh();
                    }
                }, () -> {
                    openMenus.remove(this);
                    refreshing.set(false);
                });
            } catch (RuntimeException exception) {
                finishRefresh();
                AxCalendar.getInstance().getLogger().log(Level.SEVERE, "Failed to refresh the calendar of " + player.getName(), exception);
            }
        });
    }

    private void finishRefresh() {
        refreshing.set(false);
        if (refreshQueued.getAndSet(false)) open();
    }

    private void show() {
        if (closed || !player.isOnline()) return;
        if (opened) {
            gui.update();
            return;
        }
        opened = true;
        openMenus.add(this);
        gui.open(player);
    }

    private void render(@Nullable IntSet claimedDays) {
        for (Map.Entry<Integer, Day> entry : MenuManager.getDays().entrySet()) {
            final Day day = entry.getValue();
            final Map<String, String> replacements = new HashMap<>(4);
            replacements.put("%day%", String.valueOf(day.day()));
            replacements.put("%time%", TimeUtils.fancyTime(CalendarUtils.getMilisUntilDay(entry.getKey())));

            final ClaimStatus status = getClaimStatus(day, claimedDays);
            final GuiItem guiItem = switch (status) {
                case CLAIMED -> new GuiItem(ItemBuilderUtil.parse(day.claimed().clone(), replacements),
                        event -> fail("error.already-claimed", replacements));
                case CLAIMABLE -> new GuiItem(ItemBuilderUtil.parse(day.claimable().clone(), replacements),
                        event -> claim(day, replacements));
                case UNCLAIMABLE -> new GuiItem(ItemBuilderUtil.parse(day.unclaimable().clone(), replacements),
                        event -> fail("error.too-early", replacements));
                case EXPIRED -> new GuiItem(ItemBuilderUtil.parse(day.expired().clone(), replacements),
                        event -> fail("error.too-late", replacements));
            };
            gui.setItem(day.slot(), guiItem);
        }
    }

    private void fail(@NotNull String langKey, @NotNull Map<String, String> replacements) {
        MESSAGEUTILS.sendLang(player, langKey, replacements);
        SoundUtils.playSound(player, CONFIG.getString("sounds.failed"));
    }

    private void claim(@NotNull Day day, @NotNull Map<String, String> replacements) {
        if (!RequirementUtils.canClaim(player)) {
            fail("error.requirements-fail", replacements);
            return;
        }
        if (!claiming.compareAndSet(false, true)) return;

        final UUID uuid = player.getUniqueId();
        final int ipKey = IpUtils.ipKey(player);
        final int maxAccountsPerIp = CONFIG.getInt("max-accounts-per-ip", 3);

        AxCalendar.getThreadedQueue().submit(() -> {
            try {
                final String period = CalendarUtils.getPeriod();
                final IntSet claimedDays = AxCalendar.getDatabase().claimedDays(uuid, period);
                if (claimedDays == null || getClaimStatus(day, claimedDays) != ClaimStatus.CLAIMABLE) {
                    open();
                    return;
                }

                if (maxAccountsPerIp != -1 && ipKey != IpUtils.UNKNOWN) {
                    final int claimsOnIp = AxCalendar.getDatabase().countIps(period, day.day(), ipKey);
                    if (claimsOnIp < 0 || claimsOnIp >= maxAccountsPerIp) {
                        Scheduler.get().run(player, task -> fail("error.too-many-ips", replacements), null);
                        return;
                    }
                }

                if (!AxCalendar.getDatabase().claim(uuid, period, day.day(), ipKey)) {
                    open();
                    return;
                }

                giveRewards(day, replacements);
                open();
            } finally {
                claiming.set(false);
            }
        });
    }

    private void giveRewards(@NotNull Day day, @NotNull Map<String, String> replacements) {
        final List<Reward> rewards = List.copyOf(day.rewards());
        final String playerName = player.getName();

        final List<String> commands = new ArrayList<>();
        for (Reward reward : rewards) {
            for (String command : reward.claimCommands()) {
                commands.add(command.replace("%player%", playerName));
            }
        }
        if (!commands.isEmpty()) {
            Scheduler.get().run(task -> {
                for (String command : commands) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), AxCalendar.getPlaceholderParser().setPlaceholders(player, command));
                }
            });
        }

        Scheduler.get().run(player, task -> {
            SoundUtils.playSound(player, CONFIG.getString("sounds.claimed"));
            final List<ItemStack> items = new ArrayList<>();
            for (Reward reward : rewards) {
                for (Map<?, ?> map : reward.claimItems()) {
                    @SuppressWarnings("unchecked") final Map<Object, Object> itemMap = (Map<Object, Object>) map;
                    items.add(ItemBuilder.create(itemMap).get());
                }
            }
            if (!items.isEmpty()) ContainerUtils.INSTANCE.addOrDrop(player.getInventory(), items, player.getLocation());
            for (Reward reward : rewards) {
                if (reward.message() != null && !reward.message().isBlank()) {
                    MESSAGEUTILS.sendFormatted(player, CONFIG.getString("prefix") + reward.message(), replacements);
                }
            }
        }, null);
    }

    @NotNull
    private ClaimStatus getClaimStatus(@NotNull Day day, @Nullable IntSet claimedDays) {
        if (claimedDays == null) return ClaimStatus.UNCLAIMABLE;
        if (claimedDays.contains(day.day())) return ClaimStatus.CLAIMED;
        if (!CalendarUtils.isSameMonth()) return ClaimStatus.UNCLAIMABLE;
        final int today = CalendarUtils.getDayOfMonth();
        if (today == day.day()) return ClaimStatus.CLAIMABLE;
        if (today > day.day()) return CONFIG.getBoolean("allow-late-claiming", true) ? ClaimStatus.CLAIMABLE : ClaimStatus.EXPIRED;
        return ClaimStatus.UNCLAIMABLE;
    }
}
