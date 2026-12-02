
package com.railworld;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.*;

public final class RailWorld extends JavaPlugin implements Listener {

    private final Map<UUID, Minecart> trains = new HashMap<>();
    private final Map<UUID, Vector> directions = new HashMap<>();
    private final Map<UUID, List<BlockDisplay>> carriages = new HashMap<>();

    private NamespacedKey trainKey;
    private NamespacedKey displayKey;

    @Override
    public void onEnable() {
        trainKey = new NamespacedKey(this, "train");
        displayKey = new NamespacedKey(this, "train_display");

        getConfig().addDefault("train.speed", 0.40);
        getConfig().addDefault("protection.radius", 5);
        getConfig().options().copyDefaults(true);
        saveConfig();

        getServer().getPluginManager().registerEvents(this, this);

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof BlockDisplay display &&
                    display.getPersistentDataContainer().has(
                        displayKey, PersistentDataType.BYTE)) {
                    display.remove();
                }

                if (entity instanceof Minecart cart &&
                    cart.getPersistentDataContainer().has(
                        trainKey, PersistentDataType.BYTE)) {

                    trains.put(cart.getUniqueId(), cart);

                    Vector direction = cart.getVelocity().clone();
                    direction.setY(0);

                    if (direction.lengthSquared() < 0.001) {
                        direction = new Vector(0, 0, 1);
                    }

                    directions.put(cart.getUniqueId(),
                        direction.normalize());

                    createCarriage(cart);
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
            player.sendMessage("§cStand on a railway track first!");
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
        cart.setMaxSpeed(getConfig().getDouble(
            "train.speed", 0.40
        ));

        cart.getPersistentDataContainer().set(
            trainKey, PersistentDataType.BYTE, (byte) 1
        );

        cart.setVelocity(direction.clone().multiply(
            getConfig().getDouble("train.speed", 0.40)
        ));

        UUID id = cart.getUniqueId();

        trains.put(id, cart);
        directions.put(id, direction);

        createCarriage(cart);

        player.sendMessage("§aRailWorld train spawned!");
        player.sendMessage("§eEntrance doors are permanently open!");
    }

    private void createCarriage(Minecart cart) {
        UUID id = cart.getUniqueId();

        removeCarriage(id);

        List<BlockDisplay> parts = new ArrayList<>();
        carriages.put(id, parts);

        Vector direction = directions.getOrDefault(
            id, new Vector(0, 0, 1)
        );

        Vector right = new Vector(
            -direction.getZ(), 0, direction.getX()
        );

        Location base = cart.getLocation();

        // Side walls: middle gaps remain open.
        for (int side : new int[]{-1, 1}) {
            for (double z : new double[]{-1, 1}) {
                addDisplay(parts, base, right, direction,
                    side, 0, z, Material.LIGHT_GRAY_CONCRETE);
            }
        }

        // Front and rear walls.
        for (double z : new double[]{-2, 2}) {
            for (int x : new int[]{-1, 0, 1}) {
                addDisplay(parts, base, right, direction,
                    x, 0, z, Material.IRON_BLOCK);
            }
        }

        // Roof.
        for (int x : new int[]{-1, 0, 1}) {
            for (double z : new double[]{-1, 0, 1}) {
                addDisplay(parts, base, right, direction,
                    x, 2, z, Material.LIGHT_GRAY_CONCRETE);
            }
        }
    }

    private void addDisplay(
        List<BlockDisplay> parts,
        Location base,
        Vector right,
        Vector direction,
        double x,
        double y,
        double z,
        Material material
    ) {
        Location location = base.clone()
            .add(right.clone().multiply(x))
            .add(0, y, 0)
            .add(direction.clone().multiply(z));

        BlockDisplay display = base.getWorld().spawn(
            location, BlockDisplay.class
        );

        display.setBlock(Bukkit.createBlockData(material));
        display.setGravity(false);
        display.setInvulnerable(true);
        display.setPersistent(true);

        display.getPersistentDataContainer().set(
            displayKey, PersistentDataType.BYTE, (byte) 1
        );

        parts.add(display);
    }

    private void updateCarriage(
        Minecart cart,
        Vector direction
    ) {
        List<BlockDisplay> parts =
            carriages.get(cart.getUniqueId());

        if (parts == null || parts.isEmpty()) {
            createCarriage(cart);
            return;
        }

        Vector right = new Vector(
            -direction.getZ(), 0, direction.getX()
        );

        Location base = cart.getLocation();

        int index = 0;

        for (int side : new int[]{-1, 1}) {
            for (double z : new double[]{-1, 1}) {
                teleportPart(parts, index++, base, right,
                    direction, side, 0, z);
            }
        }

        for (double z : new double[]{-2, 2}) {
            for (int x : new int[]{-1, 0, 1}) {
                teleportPart(parts, index++, base, right,
                    direction, x, 0, z);
            }
        }

        for (int x : new int[]{-1, 0, 1}) {
            for (double z : new double[]{-1, 0, 1}) {
                teleportPart(parts, index++, base, right,
                    direction, x, 2, z);
            }
        }
    }

    private void teleportPart(
        List<BlockDisplay> parts,
        int index,
        Location base,
        Vector right,
        Vector direction,
        double x,
        double y,
        double z
    ) {
        if (index >= parts.size()) return;

        BlockDisplay display = parts.get(index);

        if (!display.isValid()) return;

        Location location = base.clone()
            .add(right.clone().multiply(x))
            .add(0, y, 0)
            .add(direction.clone().multiply(z));

        display.teleport(location);
    }

    private void removeCarriage(UUID id) {
        List<BlockDisplay> parts = carriages.remove(id);

        if (parts == null) return;

        for (BlockDisplay display : parts) {
            if (display != null && display.isValid()) {
                display.remove();
            }
        }
    }

    private void removeTrain(Player player) {
        Minecart nearest = null;
        double distance = Double.MAX_VALUE;

        for (Minecart cart : trains.values()) {
            if (!cart.isValid()) continue;
            if (!cart.getWorld().equals(player.getWorld())) continue;

            double d = cart.getLocation().distanceSquared(
                player.getLocation()
            );

            if (d < distance) {
                distance = d;
                nearest = cart;
            }
        }

        if (nearest == null) {
            player.sendMessage("§cNo train found!");
            return;
        }

        UUID id = nearest.getUniqueId();

        removeCarriage(id);
        nearest.remove();

        trains.remove(id);
        directions.remove(id);

        player.sendMessage("§aTrain removed!");
    }

    private void moveTrains() {
        Iterator<Map.Entry<UUID, Minecart>> iterator =
            trains.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<UUID, Minecart> entry = iterator.next();

            UUID id = entry.getKey();
            Minecart cart = entry.getValue();

            if (cart == null || !cart.isValid()) {
                removeCarriage(id);
                directions.remove(id);
                iterator.remove();
                continue;
            }

            double speed = getConfig().getDouble(
                "train.speed", 0.40
            );

            cart.setMaxSpeed(speed);

            Vector direction = cart.getVelocity().clone();
            direction.setY(0);

            if (direction.lengthSquared() > 0.001) {
                direction.normalize();
                directions.put(id, direction.clone());
            } else {
                direction = directions.getOrDefault(
                    id, new Vector(0, 0, 1)
                );
            }

            Block rail = findRail(cart.getLocation());

            if (rail != null) {
                double currentSpeed = cart.getVelocity().length();

                if (currentSpeed < speed * 0.70) {
                    cart.setVelocity(
                        direction.clone().multiply(speed)
                    );
                }
            }

            updateCarriage(cart, direction);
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
            sender.sendMessage("§6RailWorld Commands:");
            sender.sendMessage("§e/rail spawn");
            sender.sendMessage("§e/rail remove");
            sender.sendMessage("§e/rail info");
            sender.sendMessage("§e/rail reload");
            return true;
        }

        if (args[0].equalsIgnoreCase("info")) {
            sender.sendMessage(
                "§aActive trains: " + trains.size()
            );
            return true;
        }

        if (!sender.hasPermission("railworld.admin")) {
            sender.sendMessage("§cNo permission!");
            return true;
        }

        if (args[0].equalsIgnoreCase("spawn")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Players only!");
                return true;
            }

            spawnTrain(player);
            return true;
        }

        if (args[0].equalsIgnoreCase("remove")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Players only!");
                return true;
            }

            removeTrain(player);
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            sender.sendMessage("§aRailWorld config reloaded!");
            return true;
        }

        sender.sendMessage("§cUnknown command!");
        return true;
    }
    }
