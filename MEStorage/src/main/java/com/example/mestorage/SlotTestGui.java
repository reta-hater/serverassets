package com.example.mestorage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/**
 * Opens a screen where slot N holds an item named "Slot N (row, column)" with a stack size of N + 1, and each
 * row has its own colour. Open it as a Java player and as a Bedrock player and compare what you see.
 */
public final class SlotTestGui {
    private static final Material[] ROW_COLOURS = {
            Material.RED_STAINED_GLASS_PANE, Material.ORANGE_STAINED_GLASS_PANE, Material.YELLOW_STAINED_GLASS_PANE,
            Material.LIME_STAINED_GLASS_PANE, Material.CYAN_STAINED_GLASS_PANE, Material.BLUE_STAINED_GLASS_PANE
    };

    private SlotTestGui() {}

    public static void open(Player player, int size) {
        SlotTestHolder holder = new SlotTestHolder();
        holder.inventory = Bukkit.createInventory(holder, size,
                Text.plain("Slot test (" + size + " slots)", NamedTextColor.DARK_GRAY));
        for (int slot = 0; slot < size; slot++) {
            int row = slot / 9;
            int column = slot % 9;
            ItemStack stack = new ItemStack(ROW_COLOURS[Math.min(row, ROW_COLOURS.length - 1)], Math.min(64, slot + 1));
            ItemMeta meta = stack.getItemMeta();
            meta.displayName(Text.plain("Slot " + slot + " (row " + (row + 1) + ", column " + (column + 1) + ")",
                    NamedTextColor.WHITE));
            meta.lore(List.<Component>of(Text.plain("Java index " + slot + ", stack size " + (slot + 1), NamedTextColor.GRAY)));
            stack.setItemMeta(meta);
            holder.inventory.setItem(slot, stack);
        }
        player.openInventory(holder.inventory);
    }
}
