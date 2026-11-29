package com.artillexstudios.axcalendar.gui;

import com.artillexstudios.axapi.config.Config;
import com.artillexstudios.axapi.libs.boostedyaml.block.implementation.Section;
import com.artillexstudios.axapi.utils.NumberUtils;
import com.artillexstudios.axapi.utils.StringUtils;
import com.artillexstudios.axcalendar.AxCalendar;
import com.artillexstudios.axcalendar.utils.ItemBuilderUtil;
import dev.triumphteam.gui.components.GuiAction;
import dev.triumphteam.gui.guis.BaseGui;
import dev.triumphteam.gui.guis.GuiItem;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class GuiFrame {
    protected final Config file;
    protected BaseGui gui;
    protected Player player;

    public BaseGui getGui() {
        return gui;
    }

    public GuiFrame(Config file, Player player) {
        this.file = file;
        this.player = player;
    }

    public static IntArrayList getSlots(List<String> slotDefinitions) {
        final IntArrayList slots = new IntArrayList();
        if (slotDefinitions == null) return slots;

        for (String definition : slotDefinitions) {
            if (definition == null || definition.isBlank()) continue;
            final String trimmed = definition.trim();
            try {
                if (NumberUtils.isInt(trimmed)) {
                    slots.add(Integer.parseInt(trimmed));
                    continue;
                }
                final String[] range = trimmed.split("-", 2);
                if (range.length != 2) throw new NumberFormatException(trimmed);
                final int min = Integer.parseInt(range[0].trim());
                final int max = Integer.parseInt(range[1].trim());
                for (int slot = min; slot <= max; slot++) {
                    slots.add(slot);
                }
            } catch (NumberFormatException exception) {
                AxCalendar.getInstance().getLogger().warning("Invalid slot or day definition '" + definition + "', it was skipped");
            }
        }

        return slots;
    }

    public void setGui(BaseGui gui) {
        this.gui = gui;
        for (String str : file.getBackingDocument().getRoutesAsStrings(false)) createItem(str);
    }

    protected ItemStack buildItem(@NotNull String key) {
        return buildItem(key, Map.of());
    }

    protected ItemStack buildItem(@NotNull String key, Map<String, String> replacements) {
        final Section section = file.getSection(key);
        final ItemStack item = ItemBuilderUtil.newBuilder(section, replacements).get();
        if (section.getOptionalString("texture").isEmpty() && item.getItemMeta() instanceof SkullMeta skullMeta) {
            skullMeta.setOwningPlayer(player);
            item.setItemMeta(skullMeta);
        }
        return item;
    }

    protected void createItem(@NotNull String route) {
        createItem(route, event -> {}, Map.of());
    }

    protected void createItem(@NotNull String route, @Nullable GuiAction<InventoryClickEvent> action) {
        createItem(route, action, Map.of());
    }

    protected void createItem(@NotNull String route, @Nullable GuiAction<InventoryClickEvent> action, Map<String, String> replacements) {
        if (file.getString(route + ".slot") == null && file.getStringList(route + ".slot").isEmpty()) return;
        if (file.getString(route + ".material") == null && file.getString(route + ".type") == null) return;
        final List<String> slots = file.getBackingDocument().getStringList(route + ".slot");
        createItem(route, action, replacements, getSlots(slots.isEmpty() ? List.of(file.getString(route + ".slot")) : slots));
    }

    protected void createItem(@NotNull String route, @Nullable GuiAction<InventoryClickEvent> action, Map<String, String> replacements, IntArrayList slots) {
        final GuiItem guiItem = new GuiItem(buildItem(route, replacements), action);
        gui.setItem(slots, guiItem);
    }

    protected void createItem(@NotNull String route, @NotNull ItemStack item, @Nullable GuiAction<InventoryClickEvent> action) {
        if (file.getSection(route) == null) return;
        final GuiItem guiItem = new GuiItem(item, action);
        final List<String> slots = file.getBackingDocument().getStringList(route + ".slot");
        gui.setItem(getSlots(slots.isEmpty() ? List.of(file.getString(route + ".slot")) : slots), guiItem);
    }

    protected void extendLore(ItemStack item, String... lore) {
        final ItemMeta meta = item.getItemMeta();
        List<String> newLore = new ArrayList<>();
        if (meta.getLore() != null) newLore.addAll(meta.getLore());
        newLore.addAll(StringUtils.formatListToString(Arrays.asList(lore)));
        meta.setLore(newLore);
        item.setItemMeta(meta);
    }
}
