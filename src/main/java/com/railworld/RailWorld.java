
package com.railworld;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class RailWorld extends JavaPlugin implements Listener {

    private final Map<UUID, Minecart> trains = new HashMap<>();
    private final Map<UUID, Vector> directions = new HashMap<>();
    private NamespacedKey trainKey;

    @Override
    public void onEnable() {
        trainKey = new NamespacedKey(this, "railworld_train");

        getConfig().addDefault("train.speed", 0.45);
        getConfig().addDefault("protection.radius", 5);
        getConfig().options().copyDefaults(true);
        saveConfig();

        getServer().getPluginManager().registerEvents(this, this);

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Minecart cart &&
                    cart.getPersistentDataContainer().has(
                        trainKey, PersistentDataType.BYTE)) {
                    trains.put(cart.getUniqueId(), cart);
                    directions.put(cart.getUniqueId(),
                        cart.getVelocity().clone());
                }
            }
        }

        Bukkit.getScheduler().runTaskTimer(this, this::moveTrains, 1L, 1L);

        getLogger().info("RailWorld enabled!");
    }

    @Override
    public void onDisable() {
        getLogger().info("RailWorld disabled.");
    }

    private boolean isRail(Block block) {
        return block.getType().name().endsWith("_RAIL");
    }

    private void spawnTrain(Player player) {
        Location location = player.getLocation();
        Block rail = location.getBlock();

        if (!isRail(rail)) {
            rail = rail.getRelative(0, -1, 0);
        }

        if (!isRail(rail)) {
            player.sendMessage("§cStand on a railway track first!");
            return;
        }

        Location spawn = rail.getLocation().add(0.5, 0.1, 0.5);
        Minecart cart = player.getWorld().spawn(spawn, Minecart.class);

        Vector direction = player.getLocation().getDirection()
            .setY(0).normalize();

        if (direction.lengthSquared() < 0.01) {
            direction = new Vector(0, 0, 1);
        }

        cart.setPersistent(true);
        cart.setInvulnerable(true);
        cart.setSlowWhenEmpty(false);
        cart.setMaxSpeed(getConfig().getDouble("train.speed", 0.45));
        cart.getPersistentDataContainer().set(
            trainKey, PersistentDataType.BYTE, (byte) 1);

        cart.setVelocity(direction.multiply(
            getConfig().getDouble("train.speed", 0.45)));

        trains.put(cart.getUniqueId(), cart);
        directions.put(cart.getUniqueId(), direction);

        player.sendMessage("§aRailWorld train spawned!");
    }

    private void removeTrain(Player player) {
        Minecart nearest = null;
        double distance = Double.MAX_VALUE;

        for (Minecart cart : trains.values()) {
            if (!cart.getWorld().equals(player.getWorld())) continue;

            double d = cart.getLocation().distanceSquared(
                player.getLocation());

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
            Minecart cart = entry.getValue();

            if (cart == null || !cart.isValid()) {
                directions.remove(entry.getKey());
                iterator.remove();
                continue;
            }

            Block rail = cart.getLocation().getBlock();

            if (!isRail(rail)) {
                rail = rail.getRelative(0, -1, 0);
            }

            if (!isRail(rail)) {
                continue;
            }

            double speed = getConfig().getDouble("train.speed", 0.45);
            Vector velocity = cart.getVelocity();

            Vector direction = velocity.clone();
            direction.setY(0);

            if (direction.lengthSquared() > 0.001) {
                direction.normalize();
                directions.put(entry.getKey(), direction.clone());
            } else {
                direction = directions.getOrDefault(
                    entry.getKey(), new Vector(0, 0, 1));
            }

            cart.setMaxSpeed(speed);

            if (velocity.length() < speed) {
                cart.setVelocity(direction.multiply(speed));
            }
        }
    }

    private boolean protectedLocation(Location location) {
        double radius = getConfig().getDouble(
            "protection.radius", 5);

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
        if (protectedLocation(event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(
                "§cRailway protection is active!");
        }
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        if (protectedLocation(event.getBlockPlaced().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(
                "§cRailway protection is active!");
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
            block -> protectedLocation(block.getLocation()));
    }

    @EventHandler
    public void onBlockExplosion(BlockExplodeEvent event) {
        event.blockList().removeIf(
            block -> protectedLocation(block.getLocation()));
    }

    @Override
    public boolean onCommand(
        CommandSender sender,
        Command command,
        String label,
        String[] args
    ) {
        if (!command.getName().equalsIgnoreCase("rail")) return false;

        if (args.length == 0) {
            sender.sendMessage("§6RailWorld Commands:");
            sender.sendMessage("§e/rail spawn");
            sender.sendMessage("§e/rail remove");
            sender.sendMessage("§e/rail info");
            sender.sendMessage("§e/rail reload");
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
                  
