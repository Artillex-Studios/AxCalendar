package com.artillexstudios.axcalendar.commands.subcommands;

import com.artillexstudios.axcalendar.AxCalendar;
import com.artillexstudios.axcalendar.gui.impl.CalendarGui;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.UUID;

import static com.artillexstudios.axcalendar.AxCalendar.MESSAGEUTILS;

public enum Reset {
    INSTANCE;

    public void execute(@NotNull CommandSender sender, @NotNull OfflinePlayer player) {
        final String name = player.getName();
        if (name == null) {
            MESSAGEUTILS.sendLang(sender, "reset.failed", Map.of("%player%", player.getUniqueId().toString()));
            return;
        }

        final UUID uuid = player.getUniqueId();
        AxCalendar.getThreadedQueue().submit(() -> {
            if (AxCalendar.getDatabase().reset(uuid)) {
                MESSAGEUTILS.sendLang(sender, "reset.success", Map.of("%player%", name));
                CalendarGui.refresh(uuid);
            } else {
                MESSAGEUTILS.sendLang(sender, "reset.failed", Map.of("%player%", name));
            }
        });
    }
}
