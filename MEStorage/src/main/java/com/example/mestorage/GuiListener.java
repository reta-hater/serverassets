package com.example.mestorage;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/** Handles every click inside the plugin's inventories. */
public final class GuiListener implements Listener {
    private final MEStoragePlugin plugin;
    private final NetworkManager manager;
    private final TerminalGui terminals;
    private final EncoderGui encoder;
    private final CraftGui craftGui;
    private final JobsGui jobsGui;
    private final PickerGui picker;
    /** Players who clicked "Search" and whose next chat message is the search text. */
    private final Map<UUID, NodeKey> pendingSearch = new ConcurrentHashMap<>();

    public GuiListener(MEStoragePlugin plugin, NetworkManager manager, TerminalGui terminals,
                       EncoderGui encoder, CraftGui craftGui, JobsGui jobsGui, PickerGui picker) {
        this.plugin = plugin;
        this.manager = manager;
        this.terminals = terminals;
        this.encoder = encoder;
        this.craftGui = craftGui;
        this.jobsGui = jobsGui;
        this.picker = picker;
    }

    // ------------------------------------------------------------------ dispatch

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (top.getType() != InventoryType.CHEST) return;
        InventoryHolder holder = top.getHolder();

        if (holder instanceof TerminalHolder terminal) {
            if (affectsTop(event)) event.setCancelled(true);
            terminalClick(event, terminal);
        } else if (holder instanceof FilterHolder filter) {
            if (affectsTop(event)) event.setCancelled(true);
            filterClick(event, filter);
        } else if (holder instanceof DriveNode.DriveHolder) {
            slotClick(event, GuiListener::isSingleCell);
        } else if (holder instanceof ProviderNode.ProviderHolder) {
            slotClick(event, GuiListener::isSinglePattern);
        } else if (holder instanceof EncoderHolder encoderHolder) {
            if (affectsTop(event)) event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player && basicClick(event.getClick())) {
                encoder.click(event, encoderHolder, player);
            }
        } else if (holder instanceof CraftHolder craftHolder) {
            if (affectsTop(event)) event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player && basicClick(event.getClick())) {
                craftGui.click(event, craftHolder, player);
            }
        } else if (holder instanceof JobsHolder jobsHolder) {
            if (affectsTop(event)) event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player && basicClick(event.getClick())) {
                jobsGui.click(event, jobsHolder, player);
            }
        } else if (holder instanceof PickerHolder pickerHolder) {
            if (affectsTop(event)) event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player && basicClick(event.getClick())) {
                picker.click(event, pickerHolder, player);
            }
        } else if (holder instanceof SlotTestHolder) {
            if (affectsTop(event)) event.setCancelled(true);
        } else if (holder instanceof SlotEditorHolder editorHolder) {
            if (affectsTop(event)) event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player && basicClick(event.getClick())) {
                encoder.editorClick(event, editorHolder, player);
            }
        }
    }

    private static boolean basicClick(ClickType click) {
        return click == ClickType.LEFT || click == ClickType.RIGHT
                || click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT;
    }

    /**
     * Whether a click can move items into or out of the plugin's inventory (the top one). Clicks that
     * only rearrange the player's own inventory are left alone, so picking up a stack and placing it
     * (or right-clicking to place one at a time) works like normal.
     */
    private static boolean affectsTop(InventoryClickEvent event) {
        int rawSlot = event.getRawSlot();
        if (rawSlot >= 0 && rawSlot < event.getView().getTopInventory().getSize()) return true;
        ClickType click = event.getClick();
        InventoryAction action = event.getAction();
        return click.isShiftClick() || click == ClickType.DOUBLE_CLICK
                || action == InventoryAction.MOVE_TO_OTHER_INVENTORY
                || action == InventoryAction.COLLECT_TO_CURSOR;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (top.getType() != InventoryType.CHEST) return;
        InventoryHolder holder = top.getHolder();
        boolean ours = holder instanceof TerminalHolder || holder instanceof FilterHolder
                || holder instanceof EncoderHolder || holder instanceof CraftHolder || holder instanceof JobsHolder
                || holder instanceof PickerHolder || holder instanceof SlotEditorHolder || holder instanceof SlotTestHolder
                || holder instanceof DriveNode.DriveHolder || holder instanceof ProviderNode.ProviderHolder;
        if (!ours) return;
        // Dragging across your own inventory is fine; anything touching our slots is not
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < top.getSize()) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (top.getType() != InventoryType.CHEST) return;
        if (!(event.getPlayer() instanceof Player player)) return;
        InventoryHolder holder = top.getHolder();
        if (holder instanceof TerminalHolder terminal) {
            terminals.closed(player, terminal);
        } else if (holder instanceof JobsHolder jobs) {
            jobsGui.closed(player, jobs);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pendingSearch.remove(event.getPlayer().getUniqueId());
        terminals.forget(event.getPlayer());
        jobsGui.forget(event.getPlayer());
    }

    // ------------------------------------------------------------------ terminal

    private void terminalClick(InventoryClickEvent event, TerminalHolder holder) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Network network = manager.networkOf(holder.node);
        if (network == null) {
            player.closeInventory();
            return;
        }

        int rawSlot = event.getRawSlot();
        if (rawSlot < 0) return;
        boolean inTop = rawSlot < event.getView().getTopInventory().getSize();
        ClickType click = event.getClick();
        boolean supported = click == ClickType.LEFT || click == ClickType.RIGHT
                || click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT;
        if (!supported) return;

        // Shift-click an item in the player's own inventory -> store it
        if (!inTop) {
            if (click.isShiftClick()) {
                ItemStack current = event.getCurrentItem();
                if (current != null && !current.getType().isAir()) {
                    event.setCurrentItem(network.insertStack(current.clone()));
                }
                terminals.refresh(holder);
            }
            return;
        }

        int slot = event.getSlot();
        if (slot >= TerminalGui.ITEM_SLOTS) {
            boolean keepOpen = control(player, holder, slot);
            if (keepOpen) terminals.refresh(holder);
            return;
        }

        ItemStack cursor = event.getCursor();
        boolean hasCursor = cursor != null && !cursor.getType().isAir();
        ItemKey key = slot < holder.slotKeys.size() ? holder.slotKeys.get(slot) : null;

        // Craftable view: clicking an item opens the crafting request screen
        if (holder.prefs.craftable && !hasCursor) {
            if (key != null) {
                Bukkit.getScheduler().runTask(plugin, () -> craftGui.open(player, holder.node, key));
            }
            return;
        }

        // The server puts the cursor back after a cancelled click, so anything that changes the
        // cursor has to happen one tick later (see depositCursor / takeToCursor).
        if (hasCursor && !click.isShiftClick()) {
            depositCursor(player, holder, click == ClickType.RIGHT);
            return;
        }

        if (key == null) return;
        int max = key.maxStack();
        boolean half = click == ClickType.RIGHT || click == ClickType.SHIFT_RIGHT;
        int amount = half ? Math.max(1, max / 2) : max;

        if (click.isShiftClick()) {
            ItemStack taken = network.extractStack(key, amount);
            if (taken != null) giveToPlayer(player, network, taken);
            terminals.refresh(holder);
            Bukkit.getScheduler().runTask(plugin, player::updateInventory);
        } else {
            takeToCursor(player, holder, key, amount);
        }
    }

    private boolean isViewing(Player player, TerminalHolder holder) {
        return player.isOnline() && holder.inventory.getViewers().contains(player);
    }

    /** Stores the item on the player's cursor (all of it, or just one). */
    private void depositCursor(Player player, TerminalHolder holder, boolean onlyOne) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!isViewing(player, holder)) return;
            Network network = manager.networkOf(holder.node);
            ItemStack cursor = player.getItemOnCursor();
            if (network == null || cursor.getType().isAir()) return;

            ItemStack toInsert = cursor.clone();
            if (onlyOne) toInsert.setAmount(1);
            ItemStack left = network.insertStack(toInsert);
            int remaining = cursor.getAmount() - toInsert.getAmount() + (left == null ? 0 : left.getAmount());
            if (remaining <= 0) {
                player.setItemOnCursor(null);
            } else {
                ItemStack rest = cursor.clone();
                rest.setAmount(remaining);
                player.setItemOnCursor(rest);
            }
            terminals.refresh(holder);
            player.updateInventory();
        });
    }

    /** Takes items out of the network onto the player's (empty) cursor. */
    private void takeToCursor(Player player, TerminalHolder holder, ItemKey key, int amount) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!isViewing(player, holder)) return;
            Network network = manager.networkOf(holder.node);
            if (network == null || !player.getItemOnCursor().getType().isAir()) return;

            ItemStack taken = network.extractStack(key, amount);
            if (taken != null) player.setItemOnCursor(taken);
            terminals.refresh(holder);
            player.updateInventory();
        });
    }

    /** Returns false if the terminal was closed (so it must not be refreshed). */
    private boolean control(Player player, TerminalHolder holder, int slot) {
        switch (slot) {
            case TerminalGui.SLOT_PREV -> holder.page--;
            case TerminalGui.SLOT_NEXT -> holder.page++;
            case TerminalGui.SLOT_SORT ->
                    holder.prefs.sort = holder.prefs.sort == SortMode.AMOUNT ? SortMode.NAME : SortMode.AMOUNT;
            case TerminalGui.SLOT_CLEAR -> holder.prefs.search = "";
            case TerminalGui.SLOT_CRAFTABLE -> {
                holder.prefs.craftable = !holder.prefs.craftable;
                holder.page = 0;
            }
            case TerminalGui.SLOT_JOBS -> {
                Bukkit.getScheduler().runTask(plugin, () -> jobsGui.open(player, holder.node));
                return false;
            }
            case TerminalGui.SLOT_SEARCH -> {
                pendingSearch.put(player.getUniqueId(), holder.node);
                player.closeInventory();
                player.sendMessage(Text.plain("Type what you want to search for in chat (or 'cancel').", NamedTextColor.AQUA));
                return false;
            }
            default -> { }
        }
        return true;
    }

    private void giveToPlayer(Player player, Network network, ItemStack stack) {
        for (ItemStack leftover : player.getInventory().addItem(stack).values()) {
            ItemStack back = network.insertStack(leftover);
            if (back != null) {
                player.getWorld().dropItemNaturally(player.getLocation(), back);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        NodeKey node = pendingSearch.remove(id);
        if (node == null) return;
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(id);
            if (player == null) return;
            if (!text.equalsIgnoreCase("cancel")) {
                terminals.prefs(player).search = text;
            }
            if (manager.get(node) != null) {
                terminals.open(player, node);
            }
        });
    }

    // ------------------------------------------------------------------ bus filter

    private void filterClick(InventoryClickEvent event, FilterHolder holder) {
        if (!(manager.get(holder.node) instanceof BusNode bus)) {
            event.getWhoClicked().closeInventory();
            return;
        }
        int rawSlot = event.getRawSlot();
        if (rawSlot < 0) return;
        ClickType click = event.getClick();
        int topSize = event.getView().getTopInventory().getSize();

        if (rawSlot < topSize) {
            ItemStack cursor = event.getCursor();
            boolean hasCursor = cursor != null && !cursor.getType().isAir();
            if (hasCursor && click == ClickType.LEFT) {
                ItemStack ghost = cursor.clone();
                ghost.setAmount(1);
                bus.filter[rawSlot] = ghost;
            } else if (!hasCursor && bus.filter[rawSlot] == null) {
                // Plain tap on an empty slot: pick an item from the player's inventory
                if (event.getWhoClicked() instanceof Player player) {
                    openFilterPicker(player, bus, rawSlot);
                }
                return;
            } else if (click == ClickType.RIGHT || !hasCursor) {
                bus.filter[rawSlot] = null;
            }
        } else if (click.isShiftClick()) {
            ItemStack current = event.getCurrentItem();
            if (current != null && !current.getType().isAir() && !MEItems.isCell(current)) {
                ItemStack ghost = current.clone();
                ghost.setAmount(1);
                boolean duplicate = false;
                int free = -1;
                for (int i = 0; i < BusNode.FILTER_SIZE; i++) {
                    if (bus.filter[i] == null) {
                        if (free < 0) free = i;
                    } else if (bus.filter[i].isSimilar(ghost)) {
                        duplicate = true;
                    }
                }
                if (!duplicate && free >= 0) bus.filter[free] = ghost;
            }
        } else {
            return; // plain clicks in your own inventory are left alone
        }
        FilterGui.render(holder.inventory, bus);
        manager.markDirty();
    }

    private void openFilterPicker(Player player, BusNode bus, int slot) {
        NodeKey busKey = bus.key;
        Bukkit.getScheduler().runTask(plugin, () -> picker.open(player, new PickerTarget() {
            @Override
            public boolean filled() {
                return bus.filter[slot] != null;
            }

            @Override
            public void set(ItemKey key) {
                bus.filter[slot] = key.stack(1);
                manager.markDirty();
            }

            @Override
            public void clear() {
                bus.filter[slot] = null;
                manager.markDirty();
            }

            @Override
            public void back(Player p) {
                if (manager.get(busKey) instanceof BusNode current) {
                    FilterGui.open(p, current);
                }
            }
        }));
    }

    // ------------------------------------------------------------------ drive / provider slots

    /** Inventories that only accept certain items (cells in drives, patterns in providers). */
    private void slotClick(InventoryClickEvent event, Predicate<ItemStack> allowed) {
        int rawSlot = event.getRawSlot();
        if (rawSlot < 0) return;
        boolean inTop = rawSlot < event.getView().getTopInventory().getSize();
        ClickType click = event.getClick();
        HumanEntity who = event.getWhoClicked();

        if (!inTop) {
            if (click.isShiftClick()) {
                ItemStack current = event.getCurrentItem();
                if (current != null && !current.getType().isAir() && !allowed.test(current)) {
                    event.setCancelled(true);
                }
            } else if (click == ClickType.DOUBLE_CLICK || event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
                event.setCancelled(true);
            }
        } else {
            switch (click) {
                case LEFT, RIGHT -> {
                    ItemStack cursor = event.getCursor();
                    if (cursor != null && !cursor.getType().isAir() && !allowed.test(cursor)) {
                        event.setCancelled(true);
                    }
                }
                case SHIFT_LEFT, SHIFT_RIGHT, DROP, CONTROL_DROP -> { } // taking things out is fine
                case NUMBER_KEY -> {
                    ItemStack hotbar = who.getInventory().getItem(event.getHotbarButton());
                    if (hotbar != null && !hotbar.getType().isAir() && !allowed.test(hotbar)) {
                        event.setCancelled(true);
                    }
                }
                case SWAP_OFFHAND -> {
                    ItemStack offhand = who.getInventory().getItemInOffHand();
                    if (!offhand.getType().isAir() && !allowed.test(offhand)) {
                        event.setCancelled(true);
                    }
                }
                default -> event.setCancelled(true);
            }
        }
        if (!event.isCancelled()) {
            Bukkit.getScheduler().runTask(plugin, manager::markDirty);
        }
    }

    private static boolean isSingleCell(ItemStack stack) {
        return MEItems.isCell(stack) && stack.getAmount() == 1;
    }

    private static boolean isSinglePattern(ItemStack stack) {
        return MEItems.isEncodedPattern(stack) && stack.getAmount() == 1;
    }
}
