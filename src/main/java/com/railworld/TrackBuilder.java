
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

    private static final int TRACK_WIDTH = 6;
    private static final int TRACK_RADIUS = 20;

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

        if (!dataFile.exists()) {
            return;
        }

        YamlConfiguration config =
                YamlConfiguration.loadConfiguration(dataFile);

        for (String id : config.getKeys(false)) {
            String worldId = config.getString(id + ".world");

            if (worldId == null) continue;

            World world = null;

            UUID uuid;

            try {
                uuid = UUID.fromString(worldId);
            } catch (IllegalArgumentException exception) {
                continue;
            }

            for (World loadedWorld : plugin.getServer().getWorlds()) {
                if (loadedWorld.getUID().equals(uuid)) {
                    world = loadedWorld;
                    break;
                }
            }

            if (world == null) continue;

            Map<Location, Material> originalBlocks = new HashMap<>();

            for (String entry :
                    config.getStringList(id + ".blocks")) {

                String[] parts = entry.split(",");

                if (parts.length != 4) continue;

                try {
                    int x = Integer.parseInt(parts[0]);
                    int y = Integer.parseInt(parts[1]);
                    int z = Integer.parseInt(parts[2]);

                    Material material = Material.valueOf(parts[3]);

                    Location location =
                            new Location(world, x, y, z);

                    originalBlocks.put(location, material);

                } catch (IllegalArgumentException ignored) {
                    plugin.getLogger().warning(
                            "Skipped invalid saved track block: " + entry
                    );
                }
            }

            TRACKS.put(id, originalBlocks);
        }

        plugin.getLogger().info(
                "Loaded " + TRACKS.size() + " saved tracks."
        );
    }

    public static boolean buildCircularTrack(Location center) {
        if (center == null || center.getWorld() == null) {
            return false;
        }

        World world = center.getWorld();

        int cx = center.getBlockX();
        int cy = center.getBlockY();
        int cz = center.getBlockZ();

        String id = getId(center);

        if (TRACKS.containsKey(id)) {
            return false;
        }

        Map<Location, Material> originalBlocks = new HashMap<>();

        int innerRadius = TRACK_RADIUS;
        int outerRadius = TRACK_RADIUS + TRACK_WIDTH;
        int steps = outerRadius * 24;

        for (int i = 0; i < steps; i++) {
            double angle = 2.0 * Math.PI * i / steps;

            for (int r = innerRadius; r <= outerRadius; r++) {
                int x = cx + (int) Math.round(
                        Math.cos(angle) * r
                );

                int z = cz + (int) Math.round(
                        Math.sin(angle) * r
                );

                saveAndPlace(
                        world, x, cy, z,
                        Material.IRON_BLOCK,
                        originalBlocks
                );
            }

            if (i % 3 == 0) {
                int middleRadius =
                        innerRadius + TRACK_WIDTH / 2;

                int x = cx + (int) Math.round(
                        Math.cos(angle) * middleRadius
                );

                int z = cz + (int) Math.round(
                        Math.sin(angle) * middleRadius
                );

                saveAndPlace(
                        world, x, cy - 1, z,
                        Material.DARK_OAK_PLANKS,
                        originalBlocks
                );
            }
        }

        TRACKS.put(id, originalBlocks);
        saveTracks();

        return true;
    }

    public static boolean removeCircularTrack(Location center) {
        if (center == null || center.getWorld() == null) {
            return false;
        }

        String id = getId(center);

        Map<Location, Material> originalBlocks =
                TRACKS.get(id);

        if (originalBlocks == null) {
            return false;
        }

        for (Map.Entry<Location, Material> entry :
                originalBlocks.entrySet()) {

            entry.getKey().getBlock().setType(
                    entry.getValue(), false
            );
        }

        TRACKS.remove(id);
        saveTracks();

        return true;
    }

    private static void saveAndPlace(
            World world,
            int x,
            int y,
            int z,
            Material material,
            Map<Location, Material> originalBlocks
    ) {
        Location location = new Location(world, x, y, z);
        Block block = location.getBlock();

        originalBlocks.putIfAbsent(
                location.clone(),
                block.getType()
        );

        block.setType(material, false);
    }

    private static void saveTracks() {
        if (plugin == null || dataFile == null) {
            return;
        }

        YamlConfiguration config = new YamlConfiguration();

        for (Map.Entry<String, Map<Location, Material>> track :
                TRACKS.entrySet()) {

            String id = track.getKey();

            Map<Location, Material> blocks = track.getValue();

            if (blocks.isEmpty()) continue;

            World world = blocks.keySet().iterator().next().getWorld();

            if (world == null) continue;

            config.set(id + ".world", world.getUID().toString());

            List<String> savedBlocks = new ArrayList<>();

            for (Map.Entry<Location, Material> block :
                    blocks.entrySet()) {

                Location location = block.getKey();

                savedBlocks.add(
                        location.getBlockX() + ","
                        + location.getBlockY() + ","
                        + location.getBlockZ() + ","
                        + block.getValue().name()
                );
            }

            config.set(id + ".blocks", savedBlocks);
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
}
