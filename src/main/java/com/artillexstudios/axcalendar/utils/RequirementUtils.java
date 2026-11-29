package com.artillexstudios.axcalendar.utils;

import com.artillexstudios.axcalendar.AxCalendar;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;

import static com.artillexstudios.axcalendar.AxCalendar.CONFIG;

public class RequirementUtils {

    public static boolean canClaim(@NotNull Player player) {
        final List<String> requirements = CONFIG.getStringList("claim-requirements");
        if (requirements == null || requirements.isEmpty()) return true;

        for (String requirement : requirements) {
            if (requirement == null || requirement.isBlank()) continue;
            final String[] parts = requirement.trim().split("\\s+", 2);
            if (parts.length < 2) {
                AxCalendar.getInstance().getLogger().warning("Invalid claim requirement '" + requirement + "' in config.yml");
                return false;
            }

            switch (parts[0]) {
                case "[PLAYTIME]" -> {
                    final int minutes;
                    try {
                        minutes = Integer.parseInt(parts[1].trim());
                    } catch (NumberFormatException exception) {
                        AxCalendar.getInstance().getLogger().warning("Invalid playtime in claim requirement '" + requirement + "'");
                        return false;
                    }
                    if (player.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20 / 60 < minutes) return false;
                }
                case "[PERMISSION]" -> {
                    if (!player.hasPermission(parts[1].trim())) return false;
                }
                default -> {
                    AxCalendar.getInstance().getLogger().warning("Unknown claim requirement '" + requirement + "' in config.yml");
                    return false;
                }
            }
        }

        return true;
    }
}
