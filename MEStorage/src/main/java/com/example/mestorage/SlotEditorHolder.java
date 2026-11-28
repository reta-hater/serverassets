package com.example.mestorage;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** The small screen for changing one slot of the pattern encoder. */
public final class SlotEditorHolder implements InventoryHolder {
    public final EncoderHolder encoder;
    /** True for a processing-pattern output slot, false for an input slot. */
    public final boolean output;
    public final int index;
    public Inventory inventory;

    public SlotEditorHolder(EncoderHolder encoder, boolean output, int index) {
        this.encoder = encoder;
        this.output = output;
        this.index = index;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
