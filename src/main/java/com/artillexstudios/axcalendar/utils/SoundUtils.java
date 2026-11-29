package com.artillexstudios.axcalendar.utils;

import com.artillexstudios.axapi.utils.StringUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.regex.Pattern;

public class SoundUtils {
    private static final Pattern SPLIT = Pattern.compile("\\|");

    public static void playSound(@NotNull Player player, @Nullable String sound) {
        if (sound == null) return;
        if (sound.isBlank()) return;

        try {
            float volume = 1f;
            float pitch = 1f;
            String[] split = SPLIT.split(sound);
            if (split.length >= 2) volume = Float.parseFloat(split[1]);
            if (split.length >= 3) pitch = Float.parseFloat(split[2]);

            player.playSound(player, split[0], volume, pitch);
        } catch (NumberFormatException exception) {
            Bukkit.getConsoleSender().sendMessage(StringUtils.formatToString("&#FF0000[AxCalendar] The sound %sound% has an invalid volume or pitch, this is a configuration issue!".replace("%sound%", sound)));
        }
    }
}
