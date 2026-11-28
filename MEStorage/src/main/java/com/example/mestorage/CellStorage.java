package com.example.mestorage;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The contents of one storage cell. The data lives inside the cell ItemStack itself
 * (persistent data container), so cells can be carried around and moved between drives.
 * Instances returned by {@link #load} are copies: changes only stick after {@link #writeTo}.
 */
public final class CellStorage {

    /** Decoded cells by id, so we don't re-parse every item on every operation. */
    private static final Map<String, CellStorage> CACHE = new LinkedHashMap<>(128, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CellStorage> eldest) {
            return size() > 2048;
        }
    };

    private final String id;
    private final Map<ItemKey, Long> items = new LinkedHashMap<>();
    private long capacity;
    private long used;
    /** Serialized form that matches the item's stored data; null for a never-written empty cell. */
    private byte[] raw;

    private CellStorage(String id) {
        this.id = id;
    }

    /** Reads the cell in the given slot, or returns null if the slot doesn't hold a storage cell. */
    public static CellStorage load(Inventory inventory, int slot) {
        ItemStack item = inventory.getItem(slot);
        ItemKind kind = MEItems.kindOf(item);
        if (kind == null || !kind.isCell()) return null;

        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String id = pdc.get(Keys.CELL_ID, PersistentDataType.STRING);
        byte[] data = pdc.get(Keys.CELL_DATA, PersistentDataType.BYTE_ARRAY);
        if (id == null) {
            // Fresh cell: give it a unique id the first time it is used
            id = UUID.randomUUID().toString();
            pdc.set(Keys.CELL_ID, PersistentDataType.STRING, id);
            item.setItemMeta(meta);
            inventory.setItem(slot, item);
        }

        CellStorage master = CACHE.get(id);
        if (master == null || !sameData(master.raw, data)) {
            master = decode(id, data);
            CACHE.put(id, master);
        }
        CellStorage cell = master.copy();
        cell.capacity = Settings.capacity(kind);
        return cell;
    }

    private static boolean sameData(byte[] a, byte[] b) {
        if (a == null || a.length == 0) return b == null || b.length == 0;
        return b != null && Arrays.equals(a, b);
    }

    private static CellStorage decode(String id, byte[] data) {
        CellStorage cell = new CellStorage(id);
        cell.raw = data;
        if (data == null || data.length == 0) return cell;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            in.readInt(); // format version
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                byte[] bytes = new byte[in.readInt()];
                in.readFully(bytes);
                long amount = in.readLong();
                ItemKey key = ItemKey.fromBytes(bytes);
                if (key != null && amount > 0) {
                    cell.items.merge(key, amount, Long::sum);
                    cell.used += amount;
                }
            }
        } catch (IOException ex) {
            // keep whatever was readable
        }
        return cell;
    }

    private byte[] encode() {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bos)) {
            out.writeInt(1);
            out.writeInt(items.size());
            for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
                byte[] bytes = entry.getKey().bytes();
                out.writeInt(bytes.length);
                out.write(bytes);
                out.writeLong(entry.getValue());
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return bos.toByteArray();
    }

    private CellStorage copy() {
        CellStorage c = new CellStorage(id);
        c.items.putAll(items);
        c.capacity = capacity;
        c.used = used;
        c.raw = raw;
        return c;
    }

    /** Writes this cell's contents (and an updated tooltip) into the item. */
    public void writeTo(ItemStack item) {
        byte[] data = encode();
        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(Keys.CELL_ID, PersistentDataType.STRING, id);
        pdc.set(Keys.CELL_DATA, PersistentDataType.BYTE_ARRAY, data);
        meta.lore(MEItems.cellLore(used, capacity, items.size()));
        item.setItemMeta(meta);
        this.raw = data;
        CACHE.put(id, copy());
    }

    public boolean has(ItemKey key) {
        return items.containsKey(key);
    }

    /** Stores up to {@code amount} items; returns how many were accepted. */
    public int insert(ItemKey key, int amount) {
        if (amount <= 0) return 0;
        if (!items.containsKey(key) && items.size() >= Settings.maxTypes) return 0;
        long space = capacity - used;
        if (space <= 0) return 0;
        int accepted = (int) Math.min(space, (long) amount);
        items.merge(key, (long) accepted, Long::sum);
        used += accepted;
        return accepted;
    }

    /** Removes up to {@code amount} items; returns how many were removed. */
    public int extract(ItemKey key, int amount) {
        Long have = items.get(key);
        if (have == null || amount <= 0) return 0;
        int taken = (int) Math.min(have, (long) amount);
        if (taken >= have) {
            items.remove(key);
        } else {
            items.put(key, have - taken);
        }
        used -= taken;
        return taken;
    }

    public Map<ItemKey, Long> contents() {
        return Collections.unmodifiableMap(items);
    }

    public long used() {
        return used;
    }

    public long capacity() {
        return capacity;
    }

    public int types() {
        return items.size();
    }
}
