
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

    private static final Map<String, Map<Location, Material>> TRACKS =
            new HashMap<>();

    private static JavaPlugin plugin;
    private static File dataFile;

    private TrackBuilder() {
    }

    public static void load(JavaPlugin instance) {
        plugin = instance;
        dataFile = new File(plugin.getDataFolder(), "tracks.yml");
        TRACKS.clear();

        if (!dataFile.exists()) return;

        YamlConfiguration config =
                YamlConfiguration.loadConfiguration(dataFile);

        for (String id : config.getKeys(false)) {
            String worldId = config.getString(id + ".world");
            if (worldId == null) continue;

            World world = null;

            try {
                UUID uuid = UUID.fromString(worldId);

                for (World loaded : plugin.getServer().getWorlds()) {
                    if (loaded.getUID().equals(uuid)) {
                        world = loaded;
                        break;
                    }
                }
            } catch (IllegalArgumentException ignored) {
                continue;
            }

            if (world == null) continue;

            Map<Location, Material> originals = new HashMap<>();

            for (String entry : config.getStringList(id + ".blocks")) {
                String[] parts = entry.split(",");
                if (parts.length != 4) continue;

                try {
                    Location location = new Location(
                            world,
                            Integer.parseInt(parts[0]),
                            Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2])
                    );

                    originals.put(
                            location,
                            Material.valueOf(parts[3])
                    );
                } catch (IllegalArgumentException ignored) {
                    plugin.getLogger().warning(
                            "Invalid saved track block: " + entry
                    );
                }
            }

            TRACKS.put(id, originals);
        }

        plugin.getLogger().info(
                "Loaded " + TRACKS.size() + " saved track sections."
        );
    }

    public static boolean buildCircularTrack(Location center) {
        if (center == null || center.getWorld() == null) {
            return false;
        }

        World world = center.getWorld();
        String id = getId(center);

        if (TRACKS.containsKey(id)) return false;

        Map<Location, Material> originals = new HashMap<>();

        int cx = center.getBlockX();
        int cy = center.getBlockY();
        int cz = center.getBlockZ();

        int innerRadius = 20;
        int outerRadius = 26;
        int steps = outerRadius * 24;

        for (int i = 0; i < steps; i++) {
            double angle = 2.0 * Math.PI * i / steps;

            for (int r = innerRadius; r <= outerRadius; r++) {
                int x = cx + (int) Math.round(Math.cos(angle) * r);
                int z = cz + (int) Math.round(Math.sin(angle) * r);

                saveAndPlace(
                        world, x, cy, z,
                        Material.IRON_BLOCK,
                        originals
                );
            }
        }

        TRACKS.put(id, originals);
        saveTracks();
        return true;
    }

    public static boolean removeCircularTrack(Location center) {
        if (center == null || center.getWorld() == null) {
            return false;
        }

        String id = getId(center);
        Map<Location, Material> originals = TRACKS.get(id);

        if (originals == null) return false;

        for (Map.Entry<Location, Material> entry : originals.entrySet()) {
            entry.getKey().getBlock().setType(entry.getValue(), false);
        }

        TRACKS.remove(id);
        saveTracks();
        return true;
    }

    /*
     * Returns connected iron track blocks around a position.
     * The train movement system will use these positions
     * to determine its next direction.
     */
    public static List<Location> getConnectedTrack(Location position) {
        List<Location> result = new ArrayList<>();

        if (position == null || position.getWorld() == null) {
            return result;
        }

        World world = position.getWorld();

        int x = position.getBlockX();
        int y = position.getBlockY();
        int z = position.getBlockZ();

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;

                Location candidate = new Location(
                        world, x + dx, y, z + dz
                );

                if (candidate.getBlock().getType() == Material.IRON_BLOCK) {
                    result.add(candidate);
                }
            }
        }

        return result;
    }

    public static boolean isTrack(Location location) {
        if (location == null || location.getWorld() == null) {
            return false;
        }

        return location.getBlock().getType() == Material.IRON_BLOCK;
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
        if (plugin == null || dataFile == null) return;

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

    private static String getId(Location location) {
        return location.getWorld().getUID() + ":" +
                location.getBlockX() + ":" +
                location.getBlockY() + ":" +
                location.getBlockZ();
    }
    }
