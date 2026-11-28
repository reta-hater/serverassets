package com.example.mestorage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public final class FilterGui {
    private FilterGui() {}

    public static void open(Player player, BusNode bus) {
        FilterHolder holder = new FilterHolder(bus.key);
        String title = bus.type == NodeType.IMPORT_BUS ? "Import Filter (empty = everything)" : "Export Filter";
        holder.inventory = Bukkit.createInventory(holder, BusNode.FILTER_SIZE, Text.plain(title, NamedTextColor.DARK_GRAY));
        render(holder.inventory, bus);
        player.openInventory(holder.inventory);
    }

    /** Empty slots show a placeholder, because Bedrock sends nothing when you tap a truly empty slot. */
    public static void render(Inventory inventory, BusNode bus) {
        for (int i = 0; i < BusNode.FILTER_SIZE; i++) {
            ItemStack ghost = bus.filter[i];
            inventory.setItem(i, ghost == null ? placeholder() : icon(ghost));
        }
    }

    private static ItemStack placeholder() {
        ItemStack stack = new ItemStack(Material.LIGHT_GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Text.plain("Empty slot", NamedTextColor.GRAY));
        meta.lore(List.of(Text.plain("Click to pick an item", NamedTextColor.GRAY)));
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemStack icon(ItemStack ghost) {
        ItemStack icon = ghost.clone();
        ItemMeta meta = icon.getItemMeta();
        if (meta != null) {
            List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            lore.add(Component.empty());
            lore.add(Text.plain("Click to remove", NamedTextColor.DARK_GRAY));
            meta.lore(lore);
            icon.setItemMeta(meta);
        }
        return icon;
    }
}
