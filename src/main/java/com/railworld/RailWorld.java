
package com.railworld;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.*;

public final class RailWorld extends JavaPlugin implements Listener {

    private NamespacedKey trainKey;
    private NamespacedKey displayKey;

    private final Map<UUID, Minecart> trains = new HashMap<>();
    private final Map<UUID, Vector> directions = new HashMap<>();
    private final Map<UUID, List<ModelPart>> models = new HashMap<>();

    private static class ModelPart {
        BlockDisplay display;
        final double x, y, z;
        final Material material;

        ModelPart(double x, double y, double z, Material material) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.material = material;
        }
    }

    @Override
    public void onEnable() {
        trainKey = new NamespacedKey(this, "train");
        displayKey = new NamespacedKey(this, "train_display");

        getConfig().addDefault("train.speed", 1.25);
        getConfig().addDefault("protection.radius", 5);
        getConfig().options().copyDefaults(true);
        saveConfig();

        TrackBuilder.load(this);

        getServer().getPluginManager().registerEvents(this, this);

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof BlockDisplay display
                        && display.getPersistentDataContainer().has(
                        displayKey, PersistentDataType.BYTE)) {
                    display.remove();
                }
            }
        }

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Minecart cart
                        && cart.getPersistentDataContainer().has(
                        trainKey, PersistentDataType.BYTE)) {

                    trains.put(cart.getUniqueId(), cart);

                    Vector direction = cart.getVelocity().clone().setY(0);

                    if (direction.lengthSquared() < 0.001) {
                        direction = new Vector(0, 0, 1);
                    }

                    direction.normalize();
                    directions.put(cart.getUniqueId(), direction);

                    createTrainModel(cart, direction);
                }
            }
        }

        Bukkit.getScheduler().runTaskTimer(
                this, this::moveTrains, 1L, 1L
        );

        getLogger().info("RailWorld enabled!");
    }

    private boolean isRail(Block block) {
        return block.getType().name().endsWith("_RAIL");
    }

    private Block findRail(Location location) {
        Block block = location.getBlock();

        if (isRail(block)) return block;

        Block below = block.getRelative(0, -1, 0);

        if (isRail(below)) return below;

        return null;
    }

    private void spawnTrain(Player player) {
        Block rail = findRail(player.getLocation());

        if (rail == null) {
            player.sendMessage("§cStand on a railway movement rail first!");
            return;
        }

        Location spawn = rail.getLocation().add(0.5, 0.1, 0.5);

        Minecart cart = player.getWorld().spawn(
                spawn, Minecart.class
        );

        Vector direction = player.getLocation()
                .getDirection().setY(0);

        if (direction.lengthSquared() < 0.001) {
            direction = new Vector(0, 0, 1);
        }

        direction.normalize();

        cart.setPersistent(true);
        cart.setInvulnerable(true);
        cart.setSlowWhenEmpty(false);
        cart.setMaxSpeed(getConfig().getDouble("train.speed", 1.25));

        cart.getPersistentDataContainer().set(
                trainKey, PersistentDataType.BYTE, (byte) 1
        );

        cart.setVelocity(direction.clone().multiply(
                getConfig().getDouble("train.speed", 1.25)
        ));

        trains.put(cart.getUniqueId(), cart);
        directions.put(cart.getUniqueId(), direction);

        createTrainModel(cart, direction);

        player.sendMessage("§aHuge RailWorld train spawned!");
        player.sendMessage("§eLocomotive + 3 freight coaches created!");
    }

    private void createTrainModel(Minecart cart, Vector direction) {
        UUID id = cart.getUniqueId();

        removeModel(id);

        List<ModelPart> parts = new ArrayList<>();
        models.put(id, parts);

        // LOCOMOTIVE
        box(parts, -1, 0, 0, 1, 1, 6, Material.BLUE_CONCRETE);
        box(parts, -1, 2, 0, 1, 2, 5, Material.YELLOW_CONCRETE);
        box(parts, -1, 1, 1, 1, 1, 6, Material.YELLOW_CONCRETE);

        // DRIVER CABIN
        box(parts, -1, 2, 0, 1, 3, 2, Material.BLUE_CONCRETE);

        add(parts, -1, 3, 0, Material.GLASS);
        add(parts, 1, 3, 0, Material.GLASS);
        add(parts, 0, 3, 2, Material.GLASS);

        box(parts, -1, 4, 0, 1, 4, 2, Material.YELLOW_CONCRETE);

        // ENGINE FRONT
        box(parts, -1, 0, 6, 1, 1, 6, Material.YELLOW_CONCRETE);

        add(parts, -1, 0, 7, Material.SEA_LANTERN);
        add(parts, 1, 0, 7, Material.SEA_LANTERN);
        add(parts, 0, 2, 6, Material.YELLOW_CONCRETE);

        // LOCOMOTIVE WHEELS
        for (int z : new int[]{1, 3, 5, 7}) {
            add(parts, -2, 0, z, Material.BLACK_CONCRETE);
            add(parts, 2, 0, z, Material.BLACK_CONCRETE);
        }

        // THREE FREIGHT COACHES
        createFreightCoach(parts, -4);
        createFreightCoach(parts, -11);
        createFreightCoach(parts, -18);

        updateTrainModel(cart, direction);
    }

    private void createFreightCoach(List<ModelPart> parts, int front) {
        int rear = front - 5;

        box(parts, -1, 0, rear, 1, 0, front,
                Material.SPRUCE_PLANKS);

        box(parts, -1, -1, rear, 1, -1, front,
                Material.BLACK_CONCRETE);

        // PERMANENT-OPEN SIDE ENTRANCES
        for (int z = rear + 1; z < front; z++) {
            for (int y = 1; y <= 3; y++) {
                if (z == rear + 3) continue;

                add(parts, -1, y, z, Material.BROWN_CONCRETE);
                add(parts, 1, y, z, Material.BROWN_CONCRETE);
            }
        }

        box(parts, -1, 1, rear, 1, 3, rear,
                Material.BROWN_CONCRETE);

        box(parts, -1, 1, front, 1, 3, front,
                Material.BROWN_CONCRETE);

        box(parts, -1, 4, rear, 1, 4, front,
                Material.SPRUCE_PLANKS);

        add(parts, -1, 5, rear + 1, Material.BROWN_CONCRETE);
        add(parts, 1, 5, rear + 1, Material.BROWN_CONCRETE);

        for (int z : new int[]{rear + 1, front - 1}) {
            add(parts, -2, -1, z, Material.BLACK_CONCRETE);
            add(parts, 2, -1, z, Material.BLACK_CONCRETE);
        }
    }

    private void add(
            List<ModelPart> parts,
            double x, double y, double z,
            Material material
    ) {
        parts.add(new ModelPart(x, y, z, material));
    }

    private void box(
            List<ModelPart> parts,
            int minX, int minY, int minZ,
            int maxX, int maxY, int maxZ,
            Material material
    ) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    add(parts, x, y, z, material);
                }
            }
        }
    }

    private void updateTrainModel(Minecart cart, Vector direction) {
        List<ModelPart> parts = models.get(cart.getUniqueId());

        if (parts == null) return;

        Vector forward = direction.clone().setY(0);

        if (forward.lengthSquared() < 0.001) {
            forward = new Vector(0, 0, 1);
        }

        forward.normalize();

        Vector right = new Vector(
                -forward.getZ(), 0, forward.getX()
        );

        Location base = cart.getLocation();

        for (ModelPart part : parts) {
            Location target = base.clone()
                    .add(right.clone().multiply(part.x))
                    .add(0, part.y, 0)
                    .add(forward.clone().multiply(part.z));

            if (part.display == null || !part.display.isValid()) {
                BlockDisplay display = cart.getWorld().spawn(
                        target, BlockDisplay.class
                );

                display.setBlock(Bukkit.createBlockData(part.material));
                display.setGravity(false);
                display.setInvulnerable(true);
                display.setPersistent(true);
                display.setViewRange(1.5f);

                display.getPersistentDataContainer().set(
                        displayKey, PersistentDataType.BYTE, (byte) 1
                );

                part.display = display;
            } else {
                part.display.teleport(target);
            }
        }
    }

    private void removeModel(UUID id) {
        List<ModelPart> parts = models.remove(id);

        if (parts == null) return;

        for (ModelPart part : parts) {
            if (part.display != null && part.display.isValid()) {
                part.display.remove();
            }
        }
    }

    private void moveTrains() {
        Iterator<Map.Entry<UUID, Minecart>> iterator =
                trains.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<UUID, Minecart> entry = iterator.next();

            UUID id = entry.getKey();
            Minecart cart = entry.getValue();

            if (cart == null || !cart.isValid()) {
                removeModel(id);
                directions.remove(id);
                iterator.remove();
                continue;
            }

            Vector direction = cart.getVelocity().clone().setY(0);

            if (direction.lengthSquared() > 0.001) {
                direction.normalize();
                directions.put(id, direction.clone());
            } else {
                direction = directions.getOrDefault(
                        id, new Vector(0, 0, 1)
                );
            }

            double speed = getConfig().getDouble(
                    "train.speed", 1.25
            );

            cart.setMaxSpeed(speed);

            if (findRail(cart.getLocation()) != null
                    && cart.getVelocity().length() < speed * 0.70) {
                cart.setVelocity(direction.clone().multiply(speed));
            }

            updateTrainModel(cart, direction);
        }
    }

    private boolean protectedLocation(Location location) {
        double radius = getConfig().getDouble(
                "protection.radius", 5
        );

        for (Minecart cart : trains.values()) {
            if (!cart.isValid()) continue;
            if (!cart.getWorld().equals(location.getWorld())) continue;

            if (cart.getLocation().distanceSquared(location)
                    <= radius * radius) {
                return true;
            }
        }

        return false;
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (event.getPlayer().hasPermission("railworld.admin")) return;

        if (protectedLocation(event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(
                    "§cRailway protection is active!"
            );
        }
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        if (event.getPlayer().hasPermission("railworld.admin")) return;

        if (protectedLocation(event.getBlockPlaced().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(
                    "§cRailway protection is active!"
            );
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;

        for (Minecart cart : trains.values()) {
            if (!cart.isValid()) continue;
            if (!cart.getWorld().equals(player.getWorld())) continue;

            if (cart.getLocation().distanceSquared(
                    player.getLocation()) <= 2.25) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onEntityExplosion(EntityExplodeEvent event) {
        event.blockList().removeIf(
                block -> protectedLocation(block.getLocation())
        );
    }

    @EventHandler
    public void onBlockExplosion(BlockExplodeEvent event) {
        event.blockList().removeIf(
                block -> protectedLocation(block.getLocation())
        );
    }

    private void showHelp(CommandSender sender) {
        sender.sendMessage("§6RailWorld Commands:");
        sender.sendMessage("§e/rail spawn");
        sender.sendMessage("§e/rail remove");
        sender.sendMessage("§e/rail info");
        sender.sendMessage("§e/rail reload");
        sender.sendMessage("§e/rail track create");
        sender.sendMessage("§e/rail track remove");
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        if (!command.getName().equalsIgnoreCase("rail")) {
            return false;
        }

        if (args.length == 0) {
            showHelp(sender);
            return true;
        }

        if (args[0].equalsIgnoreCase("info")) {
            sender.sendMessage("§aActive trains: " + trains.size());
            return true;
        }

        if (!sender.hasPermission("railworld.admin")) {
            sender.sendMessage("§cNo permission!");
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only!");
            return true;
        }

        if (args[0].equalsIgnoreCase("track")) {
            if (args.length < 2) {
                player.sendMessage("§e/rail track create");
                player.sendMessage("§e/rail track remove");
                return true;
            }

            Location center = player.getLocation().getBlock().getLocation();

            if (args[1].equalsIgnoreCase("create")) {
                boolean created = TrackBuilder.buildCircularTrack(center);

                if (created) {
                    player.sendMessage("§aCircular visual track created!");
                    player.sendMessage("§eFixed width: 6 blocks");
                } else {
                    player.sendMessage(
                            "§cA track already exists at this location!"
                    );
                }

                return true;
            }

            if (args[1].equalsIgnoreCase("remove")) {
                boolean removed = TrackBuilder.removeCircularTrack(center);

                if (removed) {
                    player.sendMessage("§aTrack removed!");
                } else {
                    player.sendMessage(
                            "§cNo tracked circle found at this location!"
                    );
                }

                return true;
            }

            player.sendMessage("§cUnknown track command!");
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "spawn" -> spawnTrain(player);

            case "remove" -> {
                Minecart nearest = null;
                double best = Double.MAX_VALUE;

                for (Minecart cart : trains.values()) {
                    if (!cart.isValid()) continue;
                    if (!cart.getWorld().equals(player.getWorld())) continue;

                    double distance = cart.getLocation()
                            .distanceSquared(player.getLocation());

                    if (distance < best) {
                        best = distance;
                        nearest = cart;
                    }
                }

                if (nearest == null) {
                    player.sendMessage("§cNo train found!");
                } else {
                    UUID id = nearest.getUniqueId();

                    removeModel(id);
                    nearest.remove();

                    trains.remove(id);
                    directions.remove(id);

                    player.sendMessage("§aTrain removed!");
                }
            }

            case "reload" -> {
                reloadConfig();
                player.sendMessage("§aRailWorld config reloaded!");
            }

            default -> showHelp(player);
        }

        return true;
    }

    @Override
    public void onDisable() {
        for (UUID id : new ArrayList<>(models.keySet())) {
            removeModel(id);
        }
    }
}
