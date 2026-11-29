package com.artillexstudios.axcalendar.utils;

import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.util.Arrays;

public class IpUtils {
    public static final int UNKNOWN = 0;

    public static int ipKey(@NotNull Player player) {
        final InetSocketAddress socketAddress = player.getAddress();
        if (socketAddress == null) return UNKNOWN;
        final InetAddress address = socketAddress.getAddress();
        if (address == null) return UNKNOWN;

        final byte[] bytes = address.getAddress();
        if (bytes.length == 4) return ByteBuffer.wrap(bytes).getInt();
        final int key = Arrays.hashCode(Arrays.copyOf(bytes, 8));
        return key == UNKNOWN ? 1 : key;
    }
}
