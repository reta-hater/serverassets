package com.example.mestorage;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Holds encoded patterns. Processing patterns push their inputs into machines touching this block. */
public final class ProviderNode extends Node {
    public static final int SLOTS = 9;

    public final Inventory inventory;

    public ProviderNode(NodeKey key) {
        super(key, NodeType.PATTERN_PROVIDER);
        ProviderHolder holder = new ProviderHolder();
        this.inventory = Bukkit.createInventory(holder, SLOTS, Text.plain("ME Pattern Provider", NamedTextColor.DARK_GRAY));
        holder.inventory = this.inventory;
    }

    /** The pattern in this slot, or null if it is empty or not an encoded pattern. */
    public Pattern pattern(int slot) {
        return Pattern.fromItem(inventory.getItem(slot));
    }

    public static final class ProviderHolder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
