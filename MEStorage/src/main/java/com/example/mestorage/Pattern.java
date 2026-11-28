package com.example.mestorage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * An encoded recipe. A crafting pattern is done virtually by the network; a processing pattern
 * pushes its inputs into a machine next to a pattern provider and waits for the outputs to arrive.
 */
public final class Pattern {

    /** An item type and how many of it. */
    public record Part(ItemKey key, int amount) {}

    private static final Map<Integer, Pattern> CACHE = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Pattern> eldest) {
            return size() > 512;
        }
    };

    public final boolean processing;
    public final List<Part> inputs;
    public final List<Part> outputs;
    private byte[] raw;

    public Pattern(boolean processing, List<Part> inputs, List<Part> outputs) {
        this.processing = processing;
        this.inputs = List.copyOf(inputs);
        this.outputs = List.copyOf(outputs);
    }

    /** How many of the given item one craft produces. */
    public int outputAmount(ItemKey key) {
        int total = 0;
        for (Part part : outputs) {
            if (part.key().equals(key)) total += part.amount();
        }
        return total;
    }

    // ------------------------------------------------------------ item <-> pattern

    /** Reads the pattern from an encoded pattern item; null for anything else. */
    public static Pattern fromItem(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) return null;
        byte[] data = stack.getItemMeta().getPersistentDataContainer().get(Keys.PATTERN_DATA, PersistentDataType.BYTE_ARRAY);
        if (data == null) return null;
        int hash = Arrays.hashCode(data);
        Pattern cached = CACHE.get(hash);
        if (cached != null && Arrays.equals(cached.raw, data)) return cached;
        Pattern pattern = decode(data);
        if (pattern != null) CACHE.put(hash, pattern);
        return pattern;
    }

    /** A new encoded pattern item. */
    public ItemStack toItem() {
        ItemStack item = MEItems.create(ItemKind.PATTERN, 1);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.plain(processing ? "Processing Pattern" : "Crafting Pattern", NamedTextColor.GOLD));
        List<Component> lore = new ArrayList<>();
        lore.add(Text.plain("Inputs:", NamedTextColor.GRAY));
        for (Part part : inputs) {
            lore.add(Text.plain(" " + part.amount() + "x " + part.key().label(), NamedTextColor.WHITE));
        }
        lore.add(Text.plain("Outputs:", NamedTextColor.GRAY));
        for (Part part : outputs) {
            lore.add(Text.plain(" " + part.amount() + "x " + part.key().label(), NamedTextColor.WHITE));
        }
        meta.lore(lore);
        meta.setMaxStackSize(1);
        meta.getPersistentDataContainer().set(Keys.PATTERN_DATA, PersistentDataType.BYTE_ARRAY, encode());
        item.setItemMeta(meta);
        return item;
    }

    // ------------------------------------------------------------ serialization

    public byte[] encode() {
        if (raw == null) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bos)) {
                out.writeBoolean(processing);
                writeParts(out, inputs);
                writeParts(out, outputs);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
            raw = bos.toByteArray();
        }
        return raw;
    }

    private static void writeParts(DataOutputStream out, List<Part> parts) throws IOException {
        out.writeInt(parts.size());
        for (Part part : parts) {
            byte[] bytes = part.key().bytes();
            out.writeInt(bytes.length);
            out.write(bytes);
            out.writeInt(part.amount());
        }
    }

    private static List<Part> readParts(DataInputStream in) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > 64) throw new IOException("bad part count");
        List<Part> parts = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int length = in.readInt();
            if (length < 0 || length > (1 << 20)) throw new IOException("bad item size");
            byte[] bytes = new byte[length];
            in.readFully(bytes);
            int amount = in.readInt();
            ItemKey key = ItemKey.fromBytes(bytes);
            if (key == null || amount <= 0) throw new IOException("bad item");
            parts.add(new Part(key, amount));
        }
        return parts;
    }

    public static Pattern decode(byte[] data) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            boolean processing = in.readBoolean();
            List<Part> inputs = readParts(in);
            List<Part> outputs = readParts(in);
            if (inputs.isEmpty() || outputs.isEmpty()) return null;
            Pattern pattern = new Pattern(processing, inputs, outputs);
            pattern.raw = data;
            return pattern;
        } catch (IOException ex) {
            return null;
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Pattern other && processing == other.processing
                && inputs.equals(other.inputs) && outputs.equals(other.outputs);
    }

    @Override
    public int hashCode() {
        return Objects.hash(processing, inputs, outputs);
    }
}
