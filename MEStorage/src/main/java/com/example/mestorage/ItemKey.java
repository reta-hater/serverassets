package com.example.mestorage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Locale;
import java.util.Objects;

/** An item "type" (material + all item data) with the amount stripped, used as a map key. */
public final class ItemKey {
    private final ItemStack proto;
    private final int hash;
    private byte[] bytes;
    private String searchName;

    private ItemKey(ItemStack proto) {
        this.proto = proto;
        this.hash = Objects.hash(proto.getType(), proto.hasItemMeta() ? proto.getItemMeta().hashCode() : 0);
    }

    public static ItemKey of(ItemStack stack) {
        ItemStack copy = stack.clone();
        copy.setAmount(1);
        return new ItemKey(copy);
    }

    /** Returns null if the data can't be read. */
    public static ItemKey fromBytes(byte[] data) {
        try {
            ItemStack stack = ItemStack.deserializeBytes(data);
            if (stack.getType().isAir()) return null;
            return of(stack);
        } catch (Exception ex) {
            return null;
        }
    }

    public ItemStack stack(int amount) {
        ItemStack copy = proto.clone();
        copy.setAmount(amount);
        return copy;
    }

    public boolean matches(ItemStack other) {
        return other != null && proto.isSimilar(other);
    }

    public int maxStack() {
        return Math.max(1, proto.getMaxStackSize());
    }

    public byte[] bytes() {
        if (bytes == null) {
            bytes = proto.serializeAsBytes();
        }
        return bytes;
    }

    /** Readable name such as "Iron Ingot". */
    public String label() {
        StringBuilder sb = new StringBuilder();
        for (String word : proto.getType().name().toLowerCase(Locale.ROOT).split("_")) {
            if (word.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return sb.toString();
    }

    public Material type() {
        return proto.getType();
    }

    /** Lower-case name used for searching: material name plus custom display name. */
    public String searchName() {
        if (searchName == null) {
            StringBuilder sb = new StringBuilder(proto.getType().name().toLowerCase(Locale.ROOT).replace('_', ' '));
            if (proto.hasItemMeta()) {
                ItemMeta meta = proto.getItemMeta();
                if (meta.hasDisplayName()) {
                    Component name = meta.displayName();
                    if (name != null) {
                        sb.append(' ').append(PlainTextComponentSerializer.plainText().serialize(name).toLowerCase(Locale.ROOT));
                    }
                }
            }
            searchName = sb.toString();
        }
        return searchName;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ItemKey other && hash == other.hash && proto.isSimilar(other.proto);
    }

    @Override
    public int hashCode() {
        return hash;
    }
}
