package com.example.mestorage;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.HumanEntity;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Registry of every network block, connectivity lookups and saving/loading. */
public final class NetworkManager {
    private final MEStoragePlugin plugin;
    private final File file;
    private final Map<NodeKey, Node> nodes = new HashMap<>();
    private final Map<NodeKey, Network> cache = new HashMap<>();
    private final Map<NodeKey, Set<NodeKey>> subnetCache = new HashMap<>();
    private boolean dirty;
    private Network.InsertListener insertListener;

    public NetworkManager(MEStoragePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "network.yml");
        DriveNode.onChange = this::markDirty;
    }

    // ------------------------------------------------------------ registry

    public void setInsertListener(Network.InsertListener listener) {
        this.insertListener = listener;
    }

    public Node get(NodeKey key) {
        return nodes.get(key);
    }

    public Node get(Block block) {
        return nodes.get(NodeKey.of(block));
    }

    public boolean isNode(Block block) {
        return nodes.containsKey(NodeKey.of(block));
    }

    public Collection<Node> all() {
        return nodes.values();
    }

    public void add(Node node) {
        nodes.put(node.key, node);
        cache.clear();
        subnetCache.clear();
        dirty = true;
    }

    public void markDirty() {
        dirty = true;
    }

    /**
     * Removes a node. Cells inside a drive are always dropped; the block's own item only if requested.
     */
    public void destroy(Node node, boolean dropItem) {
        nodes.remove(node.key);
        cache.clear();
        subnetCache.clear();
        dirty = true;

        Location loc = node.key.center();
        if (node instanceof DriveNode drive) {
            for (HumanEntity viewer : new ArrayList<>(drive.inventory.getViewers())) {
                viewer.closeInventory();
            }
            for (int slot = 0; slot < DriveNode.SLOTS; slot++) {
                ItemStack item = drive.inventory.getItem(slot);
                if (item != null && !item.getType().isAir() && loc != null) {
                    loc.getWorld().dropItemNaturally(loc, item);
                }
            }
            drive.inventory.clear();
        }
        if (node instanceof ProviderNode provider) {
            for (HumanEntity viewer : new ArrayList<>(provider.inventory.getViewers())) {
                viewer.closeInventory();
            }
            for (int slot = 0; slot < ProviderNode.SLOTS; slot++) {
                ItemStack item = provider.inventory.getItem(slot);
                if (item != null && !item.getType().isAir() && loc != null) {
                    loc.getWorld().dropItemNaturally(loc, item);
                }
            }
            provider.inventory.clear();
        }
        if (dropItem && loc != null) {
            ItemKind kind = ItemKind.forNode(node.type);
            if (kind != null) {
                loc.getWorld().dropItemNaturally(loc, MEItems.create(kind, 1));
            }
        }
    }

    /** Drops nodes whose block was removed by something else (WorldEdit, commands...). */
    public void validate() {
        for (Node node : new ArrayList<>(nodes.values())) {
            World world = Bukkit.getWorld(node.key.world());
            if (world == null) continue;
            if (!world.isChunkLoaded(node.key.x() >> 4, node.key.z() >> 4)) continue;
            Block block = world.getBlockAt(node.key.x(), node.key.y(), node.key.z());
            if (block.getType() != node.type.material) {
                if (node.type == NodeType.CABLE && block.getType() == Material.LIGHTNING_ROD) {
                    // Cables used to be lightning rods: convert old ones instead of dropping them from the network
                    block.setType(Material.IRON_BARS);
                } else if (node.type == NodeType.SUBNET_PORT
                        && (block.getType() == Material.RAW_GOLD_BLOCK || block.getType() == Material.TINTED_GLASS
                        || block.getType() == Material.OBSERVER)) {
                    // Processing ports used to be other blocks in earlier versions
                    block.setType(Material.COMPOSTER);
                } else {
                    destroy(node, false);
                }
            }
        }
    }

    // ------------------------------------------------------------ networks

    /** The network the given node belongs to, or null if it isn't registered. */
    public Network networkOf(NodeKey start) {
        Node startNode = nodes.get(start);
        if (startNode == null || startNode.type.isSubnet()) return null;
        Network cached = cache.get(start);
        if (cached != null) return cached;

        Set<NodeKey> seen = new HashSet<>();
        ArrayDeque<NodeKey> queue = new ArrayDeque<>();
        List<DriveNode> drives = new ArrayList<>();
        List<ProviderNode> providers = new ArrayList<>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            NodeKey current = queue.poll();
            Node node = nodes.get(current);
            if (node instanceof DriveNode drive) {
                drives.add(drive);
            } else if (node instanceof ProviderNode provider) {
                providers.add(provider);
            }
            for (NodeKey neighbor : current.neighbors()) {
                Node next = nodes.get(neighbor);
                // Processing subnets are separate: the storage network never spreads into them
                if (next != null && !next.type.isSubnet() && seen.add(neighbor)) {
                    queue.add(neighbor);
                }
            }
        }
        drives.sort(Comparator.comparingInt((DriveNode d) -> d.key.x())
                .thenComparingInt(d -> d.key.y())
                .thenComparingInt(d -> d.key.z()));

        providers.sort(Comparator.comparingInt((ProviderNode d) -> d.key.x())
                .thenComparingInt(d -> d.key.y())
                .thenComparingInt(d -> d.key.z()));

        Network network = new Network(seen, drives, providers, insertListener);
        for (NodeKey key : seen) {
            cache.put(key, network);
        }
        return network;
    }

    /**
     * The processing ports reachable through a subnet from a block (normally a pattern provider).
     * Only subnet blocks (processing cables and ports) are followed.
     */
    public Set<NodeKey> subnetPorts(NodeKey origin) {
        Set<NodeKey> cached = subnetCache.get(origin);
        if (cached != null) return cached;

        Set<NodeKey> ports = new HashSet<>();
        Set<NodeKey> seen = new HashSet<>();
        ArrayDeque<NodeKey> queue = new ArrayDeque<>();
        for (NodeKey neighbor : origin.neighbors()) {
            Node node = nodes.get(neighbor);
            if (node != null && node.type.isSubnet() && seen.add(neighbor)) {
                queue.add(neighbor);
            }
        }
        while (!queue.isEmpty() && seen.size() <= 4096) {
            NodeKey current = queue.poll();
            Node node = nodes.get(current);
            if (node != null && node.type == NodeType.SUBNET_PORT) {
                ports.add(current);
            }
            for (NodeKey neighbor : current.neighbors()) {
                Node next = nodes.get(neighbor);
                if (next != null && next.type.isSubnet() && seen.add(neighbor)) {
                    queue.add(neighbor);
                }
            }
        }
        subnetCache.put(origin, ports);
        return ports;
    }

    // ------------------------------------------------------------ persistence

    public void saveIfDirty() {
        if (dirty) save();
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Node node : nodes.values()) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("world", node.key.world().toString());
            map.put("x", node.key.x());
            map.put("y", node.key.y());
            map.put("z", node.key.z());
            map.put("type", node.type.name());
            if (node instanceof DriveNode drive) {
                List<String> cells = new ArrayList<>();
                for (int slot = 0; slot < DriveNode.SLOTS; slot++) {
                    cells.add(encode(drive.inventory.getItem(slot)));
                }
                map.put("cells", cells);
            } else if (node instanceof ProviderNode provider) {
                List<String> patterns = new ArrayList<>();
                for (int slot = 0; slot < ProviderNode.SLOTS; slot++) {
                    patterns.add(encode(provider.inventory.getItem(slot)));
                }
                map.put("patterns", patterns);
            } else if (node instanceof BusNode bus) {
                List<String> filter = new ArrayList<>();
                for (ItemStack stack : bus.filter) {
                    filter.add(encode(stack));
                }
                map.put("filter", filter);
            }
            list.add(map);
        }
        yaml.set("nodes", list);
        try {
            plugin.getDataFolder().mkdirs();
            File tmp = new File(plugin.getDataFolder(), "network.yml.tmp");
            yaml.save(tmp);
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save network data: " + ex.getMessage());
        }
    }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        int loaded = 0;
        for (Map<?, ?> map : yaml.getMapList("nodes")) {
            try {
                UUID world = UUID.fromString(String.valueOf(map.get("world")));
                NodeKey key = new NodeKey(world,
                        ((Number) map.get("x")).intValue(),
                        ((Number) map.get("y")).intValue(),
                        ((Number) map.get("z")).intValue());
                NodeType type = NodeType.valueOf(String.valueOf(map.get("type")));

                Node node;
                if (type == NodeType.DRIVE) {
                    DriveNode drive = new DriveNode(key);
                    if (map.get("cells") instanceof List<?> cells) {
                        for (int i = 0; i < Math.min(cells.size(), DriveNode.SLOTS); i++) {
                            ItemStack item = decode(cells.get(i));
                            if (item != null) drive.inventory.setItem(i, item);
                        }
                    }
                    node = drive;
                } else if (type == NodeType.PATTERN_PROVIDER) {
                    ProviderNode provider = new ProviderNode(key);
                    if (map.get("patterns") instanceof List<?> patterns) {
                        for (int i = 0; i < Math.min(patterns.size(), ProviderNode.SLOTS); i++) {
                            ItemStack item = decode(patterns.get(i));
                            if (item != null) provider.inventory.setItem(i, item);
                        }
                    }
                    node = provider;
                } else if (type.isBus()) {
                    BusNode bus = new BusNode(key, type);
                    if (map.get("filter") instanceof List<?> filter) {
                        for (int i = 0; i < Math.min(filter.size(), BusNode.FILTER_SIZE); i++) {
                            bus.filter[i] = decode(filter.get(i));
                        }
                    }
                    node = bus;
                } else {
                    node = new Node(key, type);
                }
                nodes.put(key, node);
                loaded++;
            } catch (Exception ex) {
                plugin.getLogger().warning("Skipped a broken network entry: " + ex);
            }
        }
        cache.clear();
        subnetCache.clear();
        plugin.getLogger().info("Loaded " + loaded + " network block(s).");
    }

    private static String encode(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return "";
        return Base64.getEncoder().encodeToString(stack.serializeAsBytes());
    }

    private static ItemStack decode(Object value) {
        if (!(value instanceof String text) || text.isEmpty()) return null;
        try {
            return ItemStack.deserializeBytes(Base64.getDecoder().decode(text));
        } catch (Exception ex) {
            return null;
        }
    }
}
