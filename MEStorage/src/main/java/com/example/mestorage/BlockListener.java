package com.example.mestorage;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Placing, breaking, using and protecting network blocks. */
public final class BlockListener implements Listener {
    private final NetworkManager manager;
    private final TerminalGui terminals;
    private final EncoderGui encoder;

    public BlockListener(NetworkManager manager, TerminalGui terminals, EncoderGui encoder) {
        this.manager = manager;
        this.terminals = terminals;
        this.encoder = encoder;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        ItemKind kind = MEItems.kindOf(event.getItemInHand());
        if (kind == null || kind.nodeType == null) return;

        NodeKey key = NodeKey.of(event.getBlockPlaced());
        Node node;
        if (kind.nodeType == NodeType.DRIVE) {
            node = new DriveNode(key);
        } else if (kind.nodeType == NodeType.PATTERN_PROVIDER) {
            node = new ProviderNode(key);
        } else if (kind.nodeType.isBus()) {
            node = new BusNode(key, kind.nodeType);
        } else {
            node = new Node(key, kind.nodeType);
        }
        manager.add(node);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Node node = manager.get(event.getBlock());
        if (node == null) return;
        event.setDropItems(false);
        boolean survival = event.getPlayer().getGameMode() != GameMode.CREATIVE;
        manager.destroy(node, survival);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) return;
        Block block = event.getClickedBlock();
        if (block == null) return;
        Node node = manager.get(block);
        if (node == null || node.type == NodeType.CABLE || node.type == NodeType.SUBNET_CABLE) return;

        Player player = event.getPlayer();
        // Sneak + a block in hand = build against it instead of opening it
        if (player.isSneaking() && !player.getInventory().getItemInMainHand().getType().isAir()) return;
        // Ports have no screen, so holding an ME block just places it (cables next to ports, etc.)
        if (node.type == NodeType.SUBNET_PORT) {
            ItemKind held = MEItems.kindOf(player.getInventory().getItemInMainHand());
            if (held != null && held.nodeType != null) return;
        }

        event.setCancelled(true);
        if (!player.hasPermission("mestorage.use")) {
            player.sendMessage(Text.plain("You can't use ME blocks.", NamedTextColor.RED));
            return;
        }
        if (node instanceof DriveNode drive) {
            player.openInventory(drive.inventory);
        } else if (node instanceof ProviderNode provider) {
            player.openInventory(provider.inventory);
        } else if (node instanceof BusNode bus) {
            FilterGui.open(player, bus);
        } else if (node.type == NodeType.TERMINAL) {
            terminals.open(player, node.key);
        } else if (node.type == NodeType.ENCODER) {
            encoder.open(player, node.key);
        } else if (node.type == NodeType.SUBNET_PORT) {
            player.sendMessage(Text.plain("Processing Port: machines touching it can be used by connected pattern providers.",
                    NamedTextColor.GRAY));
        }
    }

    // ------------------------------------------------------------- protection

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(manager::isNode);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(manager::isNode);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block block : event.getBlocks()) {
            if (manager.isNode(block)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block block : event.getBlocks()) {
            if (manager.isNode(block)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (manager.isNode(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    /** Custom items can't be used as ingredients in other recipes (that would destroy stored items). */
    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        for (ItemStack ingredient : event.getInventory().getMatrix()) {
            if (MEItems.isMEItem(ingredient)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (Settings.discoverRecipes) {
            event.getPlayer().discoverRecipes(MEItems.recipeKeys());
        }
    }
}
