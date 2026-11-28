package com.example.mestorage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Lets a player choose an item from their own inventory with simple taps: no holding an item on the cursor,
 * which Bedrock (Geyser) players can't do properly.
 */
public final class PickerGui {
    private static final int ITEM_SLOTS = 45;
    private static final int BACK = 49;
    private static final int CLEAR = 53;

    private final MEStoragePlugin plugin;

    public PickerGui(MEStoragePlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, PickerTarget target) {
        PickerHolder holder = new PickerHolder(target);
        holder.inventory = Bukkit.createInventory(holder, 54, Text.plain("Pick an item", NamedTextColor.DARK_GRAY));
        render(player, holder);
        player.openInventory(holder.inventory);
    }

    /** The event is already cancelled. */
    public void click(InventoryClickEvent event, PickerHolder holder, Player player) {
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= holder.inventory.getSize()) return;

        if (slot == BACK) {
            later(() -> holder.target.back(player));
        } else if (slot == CLEAR) {
            if (holder.target.filled()) {
                holder.target.clear();
                later(() -> holder.target.back(player));
            }
        } else if (slot < holder.shown.size()) {
            holder.target.set(holder.shown.get(slot));
            later(() -> holder.target.back(player));
        }
    }

    private void later(Runnable action) {
        Bukkit.getScheduler().runTask(plugin, action);
    }

    private void render(Player player, PickerHolder holder) {
        Inventory inventory = holder.inventory;
        inventory.clear();
        holder.shown.clear();

        // Every different item in the player's inventory, once
        Set<ItemKey> found = new LinkedHashSet<>();
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack == null || stack.getType().isAir() || MEItems.isCell(stack)) continue;
            found.add(ItemKey.of(stack));
        }
        int slot = 0;
        for (ItemKey key : found) {
            if (slot >= ITEM_SLOTS) break;
            ItemStack icon = key.stack(1);
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
                lore.add(Component.empty());
                lore.add(Text.plain("Click to use this item", NamedTextColor.GREEN));
                meta.lore(lore);
                icon.setItemMeta(meta);
            }
            inventory.setItem(slot++, icon);
            holder.shown.add(key);
        }

        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY);
        for (int i = ITEM_SLOTS; i < inventory.getSize(); i++) {
            inventory.setItem(i, filler);
        }
        if (found.isEmpty()) {
            inventory.setItem(22, button(Material.BARRIER, "Your inventory is empty", NamedTextColor.RED,
                    "Pick up the items you want first"));
        }
        inventory.setItem(BACK, button(Material.ARROW, "Back", NamedTextColor.WHITE));
        if (holder.target.filled()) {
            inventory.setItem(CLEAR, button(Material.BARRIER, "Clear this slot", NamedTextColor.RED));
        }
    }

    private static ItemStack button(Material material, String name, NamedTextColor color, String... lines) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Text.plain(name, color));
        if (lines.length > 0) {
            List<Component> lore = new ArrayList<>();
            for (String line : lines) {
                lore.add(Text.plain(line, NamedTextColor.GRAY));
            }
            meta.lore(lore);
        }
        stack.setItemMeta(meta);
        return stack;
    }
}
