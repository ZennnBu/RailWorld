
package com.railworld;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class TrackBuilder {

    private static final int MAX_SCAN_BLOCKS = 20000;
    private static final int TRACK_WIDTH = 6;

    private static final Map<String, Map<Location, Material>> TRACKS =
            new HashMap<>();

    private static final Map<String, Set<Location>> ROUTES =
            new HashMap<>();

    private static JavaPlugin plugin;
    private static File dataFile;
    private static File routeFile;

    private TrackBuilder() {
    }

    public static void load(JavaPlugin instance) {
        plugin = instance;

        dataFile = new File(plugin.getDataFolder(), "tracks.yml");
        routeFile = new File(plugin.getDataFolder(), "routes.yml");

        TRACKS.clear();
        ROUTES.clear();

        loadOriginalBlocks();
        loadRoutes();
    }

    private static void loadOriginalBlocks() {
        if (!dataFile.exists()) return;

        YamlConfiguration config =
                YamlConfiguration.loadConfiguration(dataFile);

        for (String id : config.getKeys(false)) {
            World world = getWorld(config.getString(id + ".world"));
            if (world == null) continue;

            Map<Location, Material> originals = new HashMap<>();

            for (String entry : config.getStringList(id + ".blocks")) {
                String[] parts = entry.split(",");
                if (parts.length != 4) continue;

                try {
                    Location loc = new Location(
                            world,
                            Integer.parseInt(parts[0]),
                            Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2])
                    );

                    originals.put(loc, Material.valueOf(parts[3]));
                } catch (IllegalArgumentException ignored) {
                }
            }

            TRACKS.put(id, originals);
        }
    }

    private static void loadRoutes() {
        if (!routeFile.exists()) return;

        YamlConfiguration config =
                YamlConfiguration.loadConfiguration(routeFile);

        for (String id : config.getKeys(false)) {
            World world = getWorld(config.getString(id + ".world"));
            if (world == null) continue;

            Set<Location> blocks = new HashSet<>();

            for (String entry : config.getStringList(id + ".blocks")) {
                String[] parts = entry.split(",");
                if (parts.length != 3) continue;

                try {
                    blocks.add(new Location(
                            world,
                            Integer.parseInt(parts[0]),
                            Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2])
                    ));
                } catch (NumberFormatException ignored) {
                }
            }

            ROUTES.put(id, blocks);
        }
    }

    private static World getWorld(String worldId) {
        if (worldId == null || plugin == null) return null;

        try {
            UUID uuid = UUID.fromString(worldId);

            for (World world : plugin.getServer().getWorlds()) {
                if (world.getUID().equals(uuid)) return world;
            }
        } catch (IllegalArgumentException ignored) {
        }

        return null;
    }

    public static boolean scanTrack(Location start) {
        if (start == null || start.getWorld() == null) return false;

        Block startBlock = findIronBlock(start);
        if (startBlock == null) return false;

        Location startLocation = startBlock.getLocation();
        String id = getId(startLocation);

        if (ROUTES.containsKey(id)) return false;

        World world = startBlock.getWorld();
        int scanY = startBlock.getY();

        Set<Location> found = new HashSet<>();
        Queue<Location> queue = new ArrayDeque<>();

        queue.add(startLocation);

        int[][] directions = {
                {1, 0},
                {-1, 0},
                {0, 1},
                {0, -1}
        };

        while (!queue.isEmpty() && found.size() < MAX_SCAN_BLOCKS) {
            Location current = queue.poll();

            if (found.contains(current)) continue;

            Block block = current.getBlock();

            if (block.getType() != Material.IRON_BLOCK) continue;
            if (block.getY() != scanY) continue;

            found.add(current.clone());

            for (int[] direction : directions) {
                Location next = current.clone().add(
                        direction[0], 0, direction[1]
                );

                if (!found.contains(next)) {
                    queue.add(next);
                }
            }
        }

        if (found.isEmpty()) return false;

        ROUTES.put(id, found);
        saveRoutes();

        plugin.getLogger().info(
                "Scanned " + found.size() + " Iron Blocks."
        );

        return true;
    }

    private static Block findIronBlock(Location location) {
        Block block = location.getBlock();

        if (block.getType() == Material.IRON_BLOCK) {
            return block;
        }

        Block below = block.getRelative(0, -1, 0);

        if (below.getType() == Material.IRON_BLOCK) {
            return below;
        }

        return null;
    }

    public static Set<Location> getRouteBlocks(Location position) {
        if (position == null || position.getWorld() == null) {
            return Collections.emptySet();
        }

        for (Set<Location> route : ROUTES.values()) {
            for (Location block : route) {
                if (block.getWorld() == null
                        || !block.getWorld().equals(position.getWorld())) {
                    continue;
                }

                if (block.distanceSquared(position) <= 4) {
                    return Collections.unmodifiableSet(route);
                }
            }
        }

        return Collections.emptySet();
    }

    public static boolean isTrack(Location location) {
        return location != null
                && location.getWorld() != null
                && location.getBlock().getType() == Material.IRON_BLOCK;
    }

    public static boolean buildCircularTrack(Location center) {
        if (center == null || center.getWorld() == null) return false;

        String id = getId(center);
        if (TRACKS.containsKey(id)) return false;

        World world = center.getWorld();

        int cx = center.getBlockX();
        int cy = center.getBlockY();
        int cz = center.getBlockZ();

        Map<Location, Material> originals = new HashMap<>();

        int innerRadius = 20;
        int outerRadius = innerRadius + TRACK_WIDTH - 1;
        int steps = outerRadius * 24;

        for (int i = 0; i < steps; i++) {
            double angle = 2.0 * Math.PI * i / steps;

            for (int r = innerRadius; r <= outerRadius; r++) {
                int x = cx + (int) Math.round(Math.cos(angle) * r);
                int z = cz + (int) Math.round(Math.sin(angle) * r);

                saveAndPlace(
                        world, x, cy, z,
                        Material.IRON_BLOCK, originals
                );
            }
        }

        TRACKS.put(id, originals);
        saveTracks();

        return true;
    }

    public static boolean removeCircularTrack(Location center) {
        if (center == null || center.getWorld() == null) return false;

        String id = getId(center);
        Map<Location, Material> originals = TRACKS.remove(id);

        if (originals == null) return false;

        Set<Location> removedBlocks = originals.keySet();

        for (Map.Entry<Location, Material> entry : originals.entrySet()) {
            entry.getKey().getBlock().setType(entry.getValue(), false);
        }

        ROUTES.entrySet().removeIf(route ->
                route.getValue().stream().anyMatch(removedBlocks::contains)
        );

        saveTracks();
        saveRoutes();

        return true;
    }

    private static void saveAndPlace(
            World world,
            int x,
            int y,
            int z,
            Material material,
            Map<Location, Material> originals
    ) {
        Location location = new Location(world, x, y, z);
        Block block = location.getBlock();

        originals.putIfAbsent(location.clone(), block.getType());
        block.setType(material, false);
    }

    private static void saveTracks() {
        if (plugin == null) return;

        YamlConfiguration config = new YamlConfiguration();

        for (Map.Entry<String, Map<Location, Material>> track :
                TRACKS.entrySet()) {

            Map<Location, Material> blocks = track.getValue();
            if (blocks.isEmpty()) continue;

            World world = blocks.keySet().iterator().next().getWorld();
            if (world == null) continue;

            config.set(track.getKey() + ".world",
                    world.getUID().toString());

            List<String> saved = new ArrayList<>();

            for (Map.Entry<Location, Material> entry : blocks.entrySet()) {
                Location loc = entry.getKey();

                saved.add(
                        loc.getBlockX() + "," +
                        loc.getBlockY() + "," +
                        loc.getBlockZ() + "," +
                        entry.getValue().name()
                );
            }

            config.set(track.getKey() + ".blocks", saved);
        }

        try {
            plugin.getDataFolder().mkdirs();
            config.save(dataFile);
        } catch (IOException exception) {
            plugin.getLogger().severe(
                    "Could not save tracks: " + exception.getMessage()
            );
        }
    }

    private static void saveRoutes() {
        if (plugin == null) return;

        YamlConfiguration config = new YamlConfiguration();

        for (Map.Entry<String, Set<Location>> route : ROUTES.entrySet()) {
            Set<Location> blocks = route.getValue();
            if (blocks.isEmpty()) continue;

            World world = blocks.iterator().next().getWorld();
            if (world == null) continue;

            config.set(route.getKey() + ".world",
                    world.getUID().toString());

            List<String> saved = new ArrayList<>();

            for (Location loc : blocks) {
                saved.add(
                        loc.getBlockX() + "," +
                        loc.getBlockY() + "," +
                        loc.getBlockZ()
                );
            }

            config.set(route.getKey() + ".blocks", saved);
        }

        try {
            plugin.getDataFolder().mkdirs();
            config.save(routeFile);
        } catch (IOException exception) {
            plugin.getLogger().severe(
                    "Could not save routes: " + exception.getMessage()
            );
        }
    }

    private static String getId(Location location) {
        return location.getWorld().getUID() + ":" +
                location.getBlockX() + ":" +
                location.getBlockY() + ":" +
                location.getBlockZ();
    }
}
