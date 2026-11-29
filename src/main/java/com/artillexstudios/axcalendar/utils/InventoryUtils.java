package com.artillexstudios.axcalendar.utils;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;

public final class InventoryUtils {

    private InventoryUtils() {
    }

    public static void giveOrDrop(@NotNull Player player, @NotNull Collection<ItemStack> items) {
        if (items.isEmpty()) return;
        final Location location = player.getLocation();
        for (ItemStack leftover : player.getInventory().addItem(items.toArray(ItemStack[]::new)).values()) {
            player.getWorld().dropItemNaturally(location, leftover);
        }
    }
}
