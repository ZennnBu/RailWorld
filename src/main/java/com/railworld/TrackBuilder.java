
package com.railworld;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

public final class TrackBuilder {

    private TrackBuilder() {
    }

    public static void buildCircularTrack(
            Location center,
            int radius
    ) {
        if (center == null || center.getWorld() == null) {
            return;
        }

        if (radius < 5) {
            throw new IllegalArgumentException(
                "Track radius must be at least 5 blocks."
            );
        }

        World world = center.getWorld();

        int centerX = center.getBlockX();
        int centerY = center.getBlockY();
        int centerZ = center.getBlockZ();

        int outerRadius = radius + 1;
        int innerRadius = radius - 1;

        int steps = radius * 24;

        for (int i = 0; i < steps; i++) {

            double angle = (2.0 * Math.PI * i) / steps;

            double x = Math.cos(angle);
            double z = Math.sin(angle);

            int outerX = centerX + (int) Math.round(
                x * outerRadius
            );

            int outerZ = centerZ + (int) Math.round(
                z * outerRadius
            );

            int innerX = centerX + (int) Math.round(
                x * innerRadius
            );

            int innerZ = centerZ + (int) Math.round(
                z * innerRadius
            );

            place(
                world,
                outerX,
                centerY,
                outerZ,
                Material.IRON_BLOCK
            );

            place(
                world,
                innerX,
                centerY,
                innerZ,
                Material.IRON_BLOCK
            );

            if (i % 3 == 0) {
                int sleeperX = centerX + (int) Math.round(
                    x * radius
                );

                int sleeperZ = centerZ + (int) Math.round(
                    z * radius
                );

                place(
                    world,
                    sleeperX,
                    centerY - 1,
                    sleeperZ,
                    Material.DARK_OAK_PLANKS
                );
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
