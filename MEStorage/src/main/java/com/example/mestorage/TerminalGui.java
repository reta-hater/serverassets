package com.example.mestorage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Builds and refreshes the terminal inventory. Click handling lives in {@link GuiListener}. */
public final class TerminalGui {
    public static final int ITEM_SLOTS = 45;
    public static final int SLOT_PREV = 45;
    public static final int SLOT_SORT = 46;
    public static final int SLOT_SEARCH = 47;
    public static final int SLOT_CLEAR = 48;
    public static final int SLOT_INFO = 49;
    public static final int SLOT_CRAFTABLE = 50;
    public static final int SLOT_JOBS = 51;
    public static final int SLOT_NEXT = 53;

    private final NetworkManager manager;
    private final Map<UUID, TerminalPrefs> prefs = new HashMap<>();
    private final Map<UUID, TerminalHolder> viewers = new HashMap<>();

    public TerminalGui(NetworkManager manager) {
        this.manager = manager;
    }

    public TerminalPrefs prefs(Player player) {
        return prefs.computeIfAbsent(player.getUniqueId(), id -> new TerminalPrefs());
    }

    public void open(Player player, NodeKey node) {
        TerminalHolder holder = new TerminalHolder(node, prefs(player));
        holder.inventory = Bukkit.createInventory(holder, 54, Text.plain("ME Terminal", NamedTextColor.DARK_GRAY));
        refresh(holder);
        player.openInventory(holder.inventory);
        viewers.put(player.getUniqueId(), holder);
    }

    public void closed(Player player, TerminalHolder holder) {
        viewers.remove(player.getUniqueId(), holder);
    }

    public void forget(Player player) {
        viewers.remove(player.getUniqueId());
        prefs.remove(player.getUniqueId());
    }

    /** Called every second so open terminals follow changes made by buses and other players. */
    public void refreshAll() {
        for (Map.Entry<UUID, TerminalHolder> entry : new ArrayList<>(viewers.entrySet())) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || player.getOpenInventory().getTopInventory().getHolder() != entry.getValue()) {
                viewers.remove(entry.getKey());
                continue;
            }
            refresh(entry.getValue());
        }
    }

    public void refresh(TerminalHolder holder) {
        Inventory inventory = holder.inventory;
        Network network = manager.networkOf(holder.node);
        if (network == null) {
            for (HumanEntity viewer : new ArrayList<>(inventory.getViewers())) {
                viewer.closeInventory();
            }
            return;
        }

        String search = holder.prefs.search == null ? "" : holder.prefs.search.trim().toLowerCase(Locale.ROOT);
        String[] terms = search.isEmpty() ? new String[0] : search.split("\\s+");

        Map<ItemKey, Long> stored = network.snapshot();
        Map<ItemKey, Long> source = stored;
        boolean craftMode = holder.prefs.craftable;
        if (craftMode) {
            // Craftable view: every item some pattern can make, with how many are stored
            source = new LinkedHashMap<>();
            for (ItemKey key : network.craftables().keySet()) {
                source.put(key, stored.getOrDefault(key, 0L));
            }
        }

        List<Map.Entry<ItemKey, Long>> list = new ArrayList<>();
        for (Map.Entry<ItemKey, Long> entry : source.entrySet()) {
            if (matches(entry.getKey(), terms)) list.add(entry);
        }
        if (holder.prefs.sort == SortMode.AMOUNT) {
            list.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        } else {
            list.sort((a, b) -> a.getKey().searchName().compareTo(b.getKey().searchName()));
        }

        int pages = Math.max(1, (list.size() + ITEM_SLOTS - 1) / ITEM_SLOTS);
        holder.page = Math.max(0, Math.min(holder.page, pages - 1));

        inventory.clear();
        holder.slotKeys.clear();
        int from = holder.page * ITEM_SLOTS;
        int to = Math.min(list.size(), from + ITEM_SLOTS);
        for (int i = from; i < to; i++) {
            Map.Entry<ItemKey, Long> entry = list.get(i);
            inventory.setItem(i - from, display(entry.getKey(), entry.getValue(), craftMode));
            holder.slotKeys.add(entry.getKey());
        }

        ItemStack filler = control(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY);
        for (int slot = ITEM_SLOTS; slot < 54; slot++) {
            inventory.setItem(slot, filler);
        }
        String pageText = "Page " + (holder.page + 1) + " / " + pages;
        inventory.setItem(SLOT_PREV, control(Material.ARROW, "Previous page", NamedTextColor.WHITE, pageText));
        inventory.setItem(SLOT_NEXT, control(Material.ARROW, "Next page", NamedTextColor.WHITE, pageText));
        inventory.setItem(SLOT_SORT, control(Material.COMPARATOR,
                "Sort: " + (holder.prefs.sort == SortMode.AMOUNT ? "amount" : "name"),
                NamedTextColor.YELLOW, "Click to change"));
        inventory.setItem(SLOT_SEARCH, control(Material.OAK_SIGN, "Search", NamedTextColor.AQUA,
                search.isEmpty() ? "Click, then type in chat" : "Current: " + search));
        if (!search.isEmpty()) {
            inventory.setItem(SLOT_CLEAR, control(Material.BARRIER, "Clear search", NamedTextColor.RED));
        }
        inventory.setItem(SLOT_CRAFTABLE, control(Material.CRAFTING_TABLE,
                "View: " + (craftMode ? "craftable items" : "stored items"), NamedTextColor.GREEN,
                "Click to switch"));
        inventory.setItem(SLOT_JOBS, control(Material.CLOCK, "Crafting jobs", NamedTextColor.LIGHT_PURPLE,
                "Click to see running jobs"));
        long[] stats = network.stats();
        inventory.setItem(SLOT_INFO, control(Material.BOOK, "Network storage", NamedTextColor.GOLD,
                Text.num(stats[0]) + " / " + Text.num(stats[1]) + " items",
                stats[2] + " cell(s)"));
    }

    private static boolean matches(ItemKey key, String[] terms) {
        String name = key.searchName();
        for (String term : terms) {
            if (!name.contains(term)) return false;
        }
        return true;
    }

    /** The icon shown for an item: the item itself with the stored amount added to its tooltip. */
    private static ItemStack display(ItemKey key, long amount, boolean craftMode) {
        int shown = (int) Math.max(1L, Math.min(amount, (long) key.maxStack()));
        ItemStack stack = key.stack(shown);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            lore.add(Component.empty());
            lore.add(Text.plain("Stored: " + Text.num(amount), NamedTextColor.YELLOW));
            if (craftMode) {
                lore.add(Text.plain("Click to request crafting", NamedTextColor.GREEN));
            } else {
                lore.add(Text.plain("Click: take stack | Right: half | Shift: to inventory", NamedTextColor.DARK_GRAY));
            }
            meta.lore(lore);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static ItemStack control(Material material, String name, NamedTextColor color, String... lines) {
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
