package com.artillexstudios.axcalendar.rewards;

import com.artillexstudios.axapi.scheduler.Scheduler;
import com.artillexstudios.axcalendar.utils.InventoryUtils;
import com.artillexstudios.axapi.utils.ItemBuilder;
import com.artillexstudios.axcalendar.AxCalendar;
import com.artillexstudios.axcalendar.database.PendingReward;
import com.artillexstudios.axcalendar.gui.data.Day;
import com.artillexstudios.axcalendar.gui.data.MenuManager;
import com.artillexstudios.axcalendar.gui.data.Reward;
import com.artillexstudios.axcalendar.utils.SoundUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.artillexstudios.axcalendar.AxCalendar.CONFIG;
import static com.artillexstudios.axcalendar.AxCalendar.MESSAGEUTILS;

public final class RewardDelivery implements Listener {
    private static final Set<String> inFlight = ConcurrentHashMap.newKeySet();

    public static void runCommands(@NotNull Player player, @NotNull Day day) {
        final String playerName = player.getName();
        final List<String> commands = new ArrayList<>();
        for (Reward reward : day.rewards()) {
            for (String command : reward.claimCommands()) {
                commands.add(command.replace("%player%", playerName));
            }
        }
        if (commands.isEmpty()) return;
        Scheduler.get().run(task -> {
            for (String command : commands) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), AxCalendar.getPlaceholderParser().setPlaceholders(player, command));
            }
        });
    }

    public static void deliverItems(@NotNull UUID uuid, @NotNull PendingReward pending) {
        deliverItems(uuid, pending, null);
    }

    public static void deliverItems(@NotNull UUID uuid, @NotNull PendingReward pending, @Nullable List<Reward> claimedRewards) {
        final String key = uuid + ":" + pending.period() + ":" + pending.day();
        if (!inFlight.add(key)) return;

        final Player player = Bukkit.getPlayer(uuid);
        if (player == null) {
            inFlight.remove(key);
            return;
        }

        Scheduler.get().run(player, task -> {
            if (!player.isOnline()) {
                inFlight.remove(key);
                return;
            }
            final List<Reward> rewards = claimedRewards != null ? claimedRewards : currentRewards(pending.day());
            if (rewards == null) {
                inFlight.remove(key);
                AxCalendar.getInstance().getLogger().warning("Day " + pending.day() + " no longer exists in menu.yml, the pending reward of " + player.getName() + " was kept");
                return;
            }
            try {
                giveItems(player, pending.day(), rewards);
            } catch (RuntimeException exception) {
                inFlight.remove(key);
                throw exception;
            }
            AxCalendar.getThreadedQueue().submit(() -> {
                try {
                    AxCalendar.getDatabase().removePendingReward(uuid, pending);
                } finally {
                    inFlight.remove(key);
                }
            });
        }, () -> inFlight.remove(key));
    }

    @Nullable
    private static List<Reward> currentRewards(int dayNumber) {
        final Day day = MenuManager.getDays().get(dayNumber);
        return day == null ? null : List.copyOf(day.rewards());
    }

    private static void giveItems(@NotNull Player player, int dayNumber, @NotNull List<Reward> rewards) {
        final List<ItemStack> items = new ArrayList<>();
        for (Reward reward : rewards) {
            for (Map<?, ?> map : reward.claimItems()) {
                @SuppressWarnings("unchecked") final Map<Object, Object> itemMap = (Map<Object, Object>) map;
                items.add(ItemBuilder.create(itemMap).get());
            }
        }
        InventoryUtils.giveOrDrop(player, items);

        SoundUtils.playSound(player, CONFIG.getString("sounds.claimed"));
        final Map<String, String> replacements = Map.of("%day%", String.valueOf(dayNumber));
        for (Reward reward : rewards) {
            if (reward.message() != null && !reward.message().isBlank()) {
                MESSAGEUTILS.sendFormatted(player, CONFIG.getString("prefix") + reward.message(), replacements);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(@NotNull PlayerJoinEvent event) {
        final UUID uuid = event.getPlayer().getUniqueId();
        AxCalendar.getThreadedQueue().submit(() -> {
            for (PendingReward pending : AxCalendar.getDatabase().pendingRewards(uuid)) {
                deliverItems(uuid, pending);
            }
        });
    }
}
