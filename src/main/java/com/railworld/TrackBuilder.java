
package com.railworld;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.*;

public final class TrackBuilder {

    private static final int TRACK_WIDTH = 6;
    private static final int TRACK_RADIUS = 20;

    private static final Map<String, Map<Location, Material>> TRACKS =
        new HashMap<>();

    private TrackBuilder() {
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
                int x = cx + (int) Math.round(Math.cos(angle) * r);
                int z = cz + (int) Math.round(Math.sin(angle) * r);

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
        return true;
    }

    public static boolean removeCircularTrack(Location center) {
        if (center == null || center.getWorld() == null) {
            return false;
        }

        String id = getId(center);
        Map<Location, Material> originalBlocks = TRACKS.remove(id);

        if (originalBlocks == null) {
            return false;
        }

        for (Map.Entry<Location, Material> entry :
                originalBlocks.entrySet()) {

            entry.getKey().getBlock().setType(
                entry.getValue(), false
            );
        }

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

    private static String getId(Location location) {
        return location.getWorld().getUID() + ":"
            + location.getBlockX() + ":"
            + location.getBlockY() + ":"
            + location.getBlockZ();
    }
}
