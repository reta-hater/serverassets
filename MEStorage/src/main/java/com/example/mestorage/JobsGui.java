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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Shows the running crafting jobs of a network. Click a job to cancel it. */
public final class JobsGui {
    private static final int JOB_SLOTS = 45;
    private static final int BACK = 49;

    private final MEStoragePlugin plugin;
    private final NetworkManager manager;
    private final CraftingManager crafting;
    private final TerminalGui terminals;
    private final Map<UUID, JobsHolder> viewers = new HashMap<>();

    public JobsGui(MEStoragePlugin plugin, NetworkManager manager, CraftingManager crafting, TerminalGui terminals) {
        this.plugin = plugin;
        this.manager = manager;
        this.crafting = crafting;
        this.terminals = terminals;
    }

    public void open(Player player, NodeKey node) {
        JobsHolder holder = new JobsHolder(node);
        holder.inventory = Bukkit.createInventory(holder, 54, Text.plain("Crafting Jobs", NamedTextColor.DARK_GRAY));
        refresh(holder);
        player.openInventory(holder.inventory);
        viewers.put(player.getUniqueId(), holder);
    }

    public void closed(Player player, JobsHolder holder) {
        viewers.remove(player.getUniqueId(), holder);
    }

    public void forget(Player player) {
        viewers.remove(player.getUniqueId());
    }

    public void refreshAll() {
        for (Map.Entry<UUID, JobsHolder> entry : new ArrayList<>(viewers.entrySet())) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || player.getOpenInventory().getTopInventory().getHolder() != entry.getValue()) {
                viewers.remove(entry.getKey());
                continue;
            }
            refresh(entry.getValue());
        }
    }

    /** The event is already cancelled. */
    public void click(InventoryClickEvent event, JobsHolder holder, Player player) {
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= holder.inventory.getSize()) return;

        if (slot == BACK) {
            Bukkit.getScheduler().runTask(plugin, () -> terminals.open(player, holder.node));
            return;
        }
        if (slot < holder.shown.size()) {
            CraftingManager.Job job = holder.shown.get(slot);
            crafting.cancel(job);
            player.sendMessage(Text.plain("Cancelled crafting " + job.amount + "x " + job.target.label() + ".", NamedTextColor.YELLOW));
            refresh(holder);
        }
    }

    public void refresh(JobsHolder holder) {
        Inventory inventory = holder.inventory;
        Network network = manager.networkOf(holder.node);
        if (network == null) {
            for (HumanEntity viewer : new ArrayList<>(inventory.getViewers())) {
                viewer.closeInventory();
            }
            return;
        }

        inventory.clear();
        holder.shown.clear();
        List<CraftingManager.Job> jobs = crafting.jobsFor(network);
        for (int i = 0; i < Math.min(JOB_SLOTS, jobs.size()); i++) {
            CraftingManager.Job job = jobs.get(i);
            holder.shown.add(job);

            ItemStack icon = job.target.stack(1);
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                List<Component> lore = new ArrayList<>();
                lore.add(Text.plain("Crafting " + Text.num(job.amount) + "x", NamedTextColor.YELLOW));
                lore.add(Text.plain("Requested by " + job.ownerName, NamedTextColor.GRAY));
                lore.add(Text.plain("Progress: " + job.percent() + "%", NamedTextColor.GREEN));
                lore.add(Text.plain("Status: " + job.status(), NamedTextColor.GRAY));
                lore.add(Component.empty());
                lore.add(Text.plain("Click to cancel", NamedTextColor.RED));
                meta.lore(lore);
                icon.setItemMeta(meta);
            }
            inventory.setItem(i, icon);
        }

        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int slot = JOB_SLOTS; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, filler);
        }
        inventory.setItem(BACK, button(Material.ARROW, "Back to terminal"));
    }

    private static ItemStack button(Material material, String name) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Text.plain(name, NamedTextColor.WHITE));
        stack.setItemMeta(meta);
        return stack;
    }
}
