package com.example.mestorage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Pick how many of an item to craft, see what's missing, and start the job. */
public final class CraftGui {
    private static final int MINUS_64 = 9;
    private static final int MINUS_10 = 10;
    private static final int MINUS_1 = 11;
    private static final int ITEM = 13;
    private static final int PLUS_1 = 15;
    private static final int PLUS_10 = 16;
    private static final int PLUS_64 = 17;
    private static final int BACK = 18;
    private static final int START = 22;

    private final MEStoragePlugin plugin;
    private final NetworkManager manager;
    private final CraftingManager crafting;
    private final TerminalGui terminals;

    public CraftGui(MEStoragePlugin plugin, NetworkManager manager, CraftingManager crafting, TerminalGui terminals) {
        this.plugin = plugin;
        this.manager = manager;
        this.crafting = crafting;
        this.terminals = terminals;
    }

    public void open(Player player, NodeKey node, ItemKey key) {
        CraftHolder holder = new CraftHolder(node, key);
        holder.inventory = Bukkit.createInventory(holder, 27, Text.plain("Request Crafting", NamedTextColor.DARK_GRAY));
        render(holder);
        player.openInventory(holder.inventory);
    }

    /** The event is already cancelled. */
    public void click(InventoryClickEvent event, CraftHolder holder, Player player) {
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= holder.inventory.getSize()) return;

        switch (slot) {
            case MINUS_64 -> adjust(holder, -64);
            case MINUS_10 -> adjust(holder, -10);
            case MINUS_1 -> adjust(holder, -1);
            case PLUS_1 -> adjust(holder, 1);
            case PLUS_10 -> adjust(holder, 10);
            case PLUS_64 -> adjust(holder, 64);
            case BACK -> {
                Bukkit.getScheduler().runTask(plugin, () -> terminals.open(player, holder.node));
                return;
            }
            case START -> {
                start(player, holder);
                return;
            }
            default -> { }
        }
        render(holder);
    }

    private void adjust(CraftHolder holder, int delta) {
        holder.amount = Math.max(1, Math.min(Settings.maxCraftAmount, holder.amount + delta));
    }

    private void start(Player player, CraftHolder holder) {
        Network network = manager.networkOf(holder.node);
        if (network == null) {
            player.closeInventory();
            return;
        }
        CraftingManager.Plan plan = crafting.plan(network, holder.key, holder.amount);
        if (!plan.missing.isEmpty()) {
            player.sendMessage(Text.plain("Can't craft that yet. Missing:", NamedTextColor.RED));
            for (Map.Entry<ItemKey, Long> entry : plan.missing.entrySet()) {
                player.sendMessage(Text.plain(" " + Text.num(entry.getValue()) + "x " + entry.getKey().label(), NamedTextColor.GRAY));
            }
            render(holder);
            return;
        }
        crafting.start(player, holder.node, holder.key, holder.amount, plan);
        player.closeInventory();
        player.sendMessage(Text.plain("Crafting started: " + holder.amount + "x " + holder.key.label(), NamedTextColor.GREEN));
    }

    private void render(CraftHolder holder) {
        Inventory inventory = holder.inventory;
        Network network = manager.networkOf(holder.node);
        if (network == null) {
            for (HumanEntity viewer : new ArrayList<>(inventory.getViewers())) {
                viewer.closeInventory();
            }
            return;
        }

        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY);
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, filler);
        }
        inventory.setItem(MINUS_64, button(Material.RED_STAINED_GLASS_PANE, "-64", NamedTextColor.RED));
        inventory.setItem(MINUS_10, button(Material.RED_STAINED_GLASS_PANE, "-10", NamedTextColor.RED));
        inventory.setItem(MINUS_1, button(Material.RED_STAINED_GLASS_PANE, "-1", NamedTextColor.RED));
        inventory.setItem(PLUS_1, button(Material.LIME_STAINED_GLASS_PANE, "+1", NamedTextColor.GREEN));
        inventory.setItem(PLUS_10, button(Material.LIME_STAINED_GLASS_PANE, "+10", NamedTextColor.GREEN));
        inventory.setItem(PLUS_64, button(Material.LIME_STAINED_GLASS_PANE, "+64", NamedTextColor.GREEN));
        inventory.setItem(BACK, button(Material.ARROW, "Back", NamedTextColor.WHITE));

        ItemStack icon = holder.key.stack(1);
        ItemMeta meta = icon.getItemMeta();
        if (meta != null) {
            List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            lore.add(Component.empty());
            lore.add(Text.plain("Craft: " + Text.num(holder.amount), NamedTextColor.YELLOW));
            meta.lore(lore);
            icon.setItemMeta(meta);
        }
        inventory.setItem(ITEM, icon);

        CraftingManager.Plan plan = crafting.plan(network, holder.key, holder.amount);
        if (plan.missing.isEmpty()) {
            int crafts = 0;
            for (CraftingManager.Step step : plan.steps) {
                crafts += step.total;
            }
            inventory.setItem(START, button(Material.EMERALD_BLOCK, "Start crafting", NamedTextColor.GREEN,
                    "Patterns used: " + plan.steps.size(), "Total crafts: " + Text.num(crafts)));
        } else {
            List<String> lines = new ArrayList<>();
            lines.add("Missing:");
            int shown = 0;
            for (Map.Entry<ItemKey, Long> entry : plan.missing.entrySet()) {
                if (shown++ >= 6) {
                    lines.add("...and more");
                    break;
                }
                lines.add(" " + Text.num(entry.getValue()) + "x " + entry.getKey().label());
            }
            inventory.setItem(START, button(Material.BARRIER, "Can't craft yet", NamedTextColor.RED,
                    lines.toArray(new String[0])));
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
