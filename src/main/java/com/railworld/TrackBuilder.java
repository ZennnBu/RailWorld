
package com.railworld;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

public final class TrackBuilder {

    private static final int TRACK_WIDTH = 6;
    private static final int TRACK_RADIUS = 20;

    private TrackBuilder() {
    }

    public static void buildCircularTrack(Location center) {
        if (center == null || center.getWorld() == null) {
            return;
        }

        World world = center.getWorld();

        int centerX = center.getBlockX();
        int centerY = center.getBlockY();
        int centerZ = center.getBlockZ();

        int innerRadius = TRACK_RADIUS;
        int outerRadius = TRACK_RADIUS + TRACK_WIDTH;

        int steps = outerRadius * 24;

        for (int i = 0; i < steps; i++) {
            double angle = 2.0 * Math.PI * i / steps;

            for (int r = innerRadius; r <= outerRadius; r++) {
                int x = centerX + (int) Math.round(
                    Math.cos(angle) * r
                );

                int z = centerZ + (int) Math.round(
                    Math.sin(angle) * r
                );

                place(world, x, centerY, z,
                    Material.IRON_BLOCK);
            }

            if (i % 3 == 0) {
                int middleRadius =
                    innerRadius + TRACK_WIDTH / 2;

                int x = centerX + (int) Math.round(
                    Math.cos(angle) * middleRadius
                );

                int z = centerZ + (int) Math.round(
                    Math.sin(angle) * middleRadius
                );

                place(world, x, centerY - 1, z,
                    Material.DARK_OAK_PLANKS);
            }
        }
    }

    private static void place(
        World world,
        int x,
        int y,
        int z,
        Material material
    ) {
        Block block = world.getBlockAt(x, y, z);
        block.setType(material, false);
    }
}
