package com.artillexstudios.axcalendar.gui.impl;

import com.artillexstudios.axapi.scheduler.Scheduler;
import com.artillexstudios.axapi.utils.StringUtils;
import com.artillexstudios.axcalendar.AxCalendar;
import com.artillexstudios.axcalendar.database.PendingReward;
import com.artillexstudios.axcalendar.enums.ClaimStatus;
import com.artillexstudios.axcalendar.gui.GuiFrame;
import com.artillexstudios.axcalendar.gui.data.Day;
import com.artillexstudios.axcalendar.gui.data.MenuManager;
import com.artillexstudios.axcalendar.rewards.RewardDelivery;
import com.artillexstudios.axcalendar.utils.CalendarUtils;
import com.artillexstudios.axcalendar.utils.IpUtils;
import com.artillexstudios.axcalendar.utils.ItemBuilderUtil;
import com.artillexstudios.axcalendar.utils.RequirementUtils;
import com.artillexstudios.axcalendar.utils.SoundUtils;
import com.artillexstudios.axcalendar.utils.TimeUtils;
import dev.triumphteam.gui.guis.Gui;
import dev.triumphteam.gui.guis.GuiItem;
import it.unimi.dsi.fastutil.ints.IntSet;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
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
    private static final Map<ItemStack, Boolean> timeTemplates = Collections.synchronizedMap(new IdentityHashMap<>());

    private final Gui gui;
    private final AtomicBoolean refreshing = new AtomicBoolean(false);
    private final AtomicBoolean refreshQueued = new AtomicBoolean(false);
    private final Set<Integer> claimingDays = ConcurrentHashMap.newKeySet();
    private volatile boolean opened;
    private volatile boolean closed;
    private final Map<Integer, String> renderedStates = new ConcurrentHashMap<>();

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

    public static void clearTemplateCache() {
        timeTemplates.clear();
    }

    private static boolean usesTime(@NotNull ItemStack template) {
        return timeTemplates.computeIfAbsent(template, item -> {
            final ItemMeta meta = item.getItemMeta();
            if (meta == null) return false;
            if (meta.hasDisplayName() && meta.getDisplayName().contains("%time%")) return true;
            final List<String> lore = meta.getLore();
            if (lore == null) return false;
            for (String line : lore) {
                if (line.contains("%time%")) return true;
            }
            return false;
        });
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
        if (opened) return;
        opened = true;
        openMenus.add(this);
        gui.open(player);
    }

    private void render(@Nullable IntSet claimedDays) {
        for (Map.Entry<Integer, Day> entry : MenuManager.getDays().entrySet()) {
            final Day day = entry.getValue();
            final ClaimStatus status = getClaimStatus(day, claimedDays);
            final ItemStack template = switch (status) {
                case CLAIMED -> day.claimed();
                case CLAIMABLE -> day.claimable();
                case UNCLAIMABLE -> day.unclaimable();
                case EXPIRED -> day.expired();
            };
            final String time = usesTime(template) ? TimeUtils.fancyTime(CalendarUtils.getMilisUntilDay(entry.getKey())) : "";
            final String state = status.name() + '|' + time;
            if (state.equals(renderedStates.put(day.slot(), state))) continue;

            final Map<String, String> replacements = new HashMap<>(4);
            replacements.put("%day%", String.valueOf(day.day()));
            replacements.put("%time%", time);
            final ItemStack item = ItemBuilderUtil.parse(template.clone(), replacements);
            final GuiItem guiItem = switch (status) {
                case CLAIMED -> new GuiItem(item, event -> fail("error.already-claimed", replacements));
                case CLAIMABLE -> new GuiItem(item, event -> claim(day, replacements));
                case UNCLAIMABLE -> new GuiItem(item, event -> fail("error.too-early", replacements));
                case EXPIRED -> new GuiItem(item, event -> fail("error.too-late", replacements));
            };
            if (opened) {
                gui.updateItem(day.slot(), guiItem);
            } else {
                gui.setItem(day.slot(), guiItem);
            }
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
        final int dayNumber = day.day();
        if (!claimingDays.add(dayNumber)) return;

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

                RewardDelivery.runCommands(player, day);
                RewardDelivery.deliverItems(uuid, new PendingReward(period, day.day()), List.copyOf(day.rewards()));
                open();
            } finally {
                claimingDays.remove(dayNumber);
            }
        });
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
