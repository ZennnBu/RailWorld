
package com.railworld;

import org.bukkit.*;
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
    private final Map<UUID, List<Location>> routes = new HashMap<>();
    private final Map<UUID, Double> progress = new HashMap<>();
    private final Map<UUID, List<ModelPart>> models = new HashMap<>();

    private static final double TRAIN_SPEED = 1.25;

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

        getConfig().addDefault("train.speed", TRAIN_SPEED);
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

        Bukkit.getScheduler().runTaskTimer(
                this, this::moveTrains, 1L, 1L
        );

        getLogger().info("RailWorld enabled!");
    }

    private void createTrainModel(Minecart cart) {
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

        // WHEELS
        for (int z : new int[]{1, 3, 5, 7}) {
            add(parts, -2, 0, z, Material.BLACK_CONCRETE);
            add(parts, 2, 0, z, Material.BLACK_CONCRETE);
        }

        // THREE COACHES
        createFreightCoach(parts, -4);
        createFreightCoach(parts, -11);
        createFreightCoach(parts, -18);
    }

    private void createFreightCoach(List<ModelPart> parts, int front) {
        int rear = front - 5;

        box(parts, -1, 0, rear, 1, 0, front,
                Material.SPRUCE_PLANKS);

        box(parts, -1, -1, rear, 1, -1, front,
                Material.BLACK_CONCRETE);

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

    private void add(List<ModelPart> parts,
                     double x, double y, double z,
                     Material material) {
        parts.add(new ModelPart(x, y, z, material));
    }

    private void box(List<ModelPart> parts,
                     int minX, int minY, int minZ,
                     int maxX, int maxY, int maxZ,
                     Material material) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    add(parts, x, y, z, material);
                }
            }
        }
    }

    /*
     * CENTRE-LINE EXTRACTION
     */
    private List<Location> createCentreLine(Set<Location> blocks) {
        if (blocks.isEmpty()) return Collections.emptyList();

        World world = blocks.iterator().next().getWorld();

        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        int y = blocks.iterator().next().getBlockY();

        for (Location loc : blocks) {
            minX = Math.min(minX, loc.getBlockX());
            maxX = Math.max(maxX, loc.getBlockX());
            minZ = Math.min(minZ, loc.getBlockZ());
            maxZ = Math.max(maxZ, loc.getBlockZ());
        }

        int width = maxX - minX + 3;
        int height = maxZ - minZ + 3;

        if ((long) width * height > 2000000L) {
            return Collections.emptyList();
        }

        boolean[][] image = new boolean[width][height];

        for (Location loc : blocks) {
            image[loc.getBlockX() - minX + 1]
                 [loc.getBlockZ() - minZ + 1] = true;
        }

        boolean changed;

        do {
            changed = false;

            for (int phase = 0; phase < 2; phase++) {
                List<int[]> remove = new ArrayList<>();

                for (int x = 1; x < width - 1; x++) {
                    for (int z = 1; z < height - 1; z++) {
                        if (!image[x][z]) continue;

                        boolean[] p = {
                            image[x][z - 1],
                            image[x + 1][z - 1],
                            image[x + 1][z],
                            image[x + 1][z + 1],
                            image[x][z + 1],
                            image[x - 1][z + 1],
                            image[x - 1][z],
                            image[x - 1][z - 1]
                        };

                        int count = 0;
                        int transitions = 0;

                        for (boolean value : p) {
                            if (value) count++;
                        }

                        for (int i = 0; i < 8; i++) {
                            if (!p[i] && p[(i + 1) % 8]) {
                                transitions++;
                            }
                        }

                        if (count < 2 || count > 6 || transitions != 1) {
                            continue;
                        }

                        boolean a;
                        boolean b;

                        if (phase == 0) {
                            a = !(p[0] && p[2] && p[4]);
                            b = !(p[2] && p[4] && p[6]);
                        } else {
                            a = !(p[0] && p[2] && p[6]);
                            b = !(p[0] && p[4] && p[6]);
                        }

                        if (a && b) remove.add(new int[]{x, z});
                    }
                }

                for (int[] point : remove) {
                    image[point[0]][point[1]] = false;
                }

                if (!remove.isEmpty()) changed = true;
            }
        } while (changed);

        Set<String> skeleton = new HashSet<>();

        for (int x = 1; x < width - 1; x++) {
            for (int z = 1; z < height - 1; z++) {
                if (image[x][z]) skeleton.add(x + ":" + z);
            }
        }

        if (skeleton.size() < 2) return Collections.emptyList();

        String start = null;

        for (String point : skeleton) {
            int[] p = parsePoint(point);

            if (countNeighbours(skeleton, p[0], p[1]) == 1) {
                start = point;
                break;
            }
        }

        if (start == null) start = skeleton.iterator().next();

        List<Location> result = new ArrayList<>();
        Set<String> visited = new HashSet<>();

        int[] current = parsePoint(start);
        int previousX = Integer.MIN_VALUE;
        int previousZ = Integer.MIN_VALUE;

        while (current != null) {
            String key = current[0] + ":" + current[1];

            if (!visited.add(key)) break;

            result.add(new Location(
                    world,
                    minX + current[0] - 0.5,
                    y + 1.05,
                    minZ + current[1] - 0.5
            ));

            int[] next = null;
            double bestScore = -Double.MAX_VALUE;

            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;

                    int nx = current[0] + dx;
                    int nz = current[1] + dz;
                    String nextKey = nx + ":" + nz;

                    if (!skeleton.contains(nextKey) || visited.contains(nextKey)) {
                        continue;
                    }

                    double score = 0;

                    if (previousX != Integer.MIN_VALUE) {
                        score = (current[0] - previousX) * dx
                              + (current[1] - previousZ) * dz;
                    }

                    if (next == null || score > bestScore) {
                        bestScore = score;
                        next = new int[]{nx, nz};
                    }
                }
            }

            previousX = current[0];
            previousZ = current[1];
            current = next;
        }

        if (result.size() < 3) return Collections.emptyList();

        return addClosingCurve(result);
    }

    /*
     * AUTOMATIC CLOSING CURVE
     */
    private List<Location> addClosingCurve(List<Location> path) {
        if (path.size() < 3) return path;

        Location start = path.get(0);
        Location second = path.get(1);
        Location end = path.get(path.size() - 1);
        Location previous = path.get(path.size() - 2);

        if (start.getWorld() == null
                || !start.getWorld().equals(end.getWorld())) {
            return path;
        }

        Vector startTangent = second.toVector()
                .subtract(start.toVector()).setY(0);

        Vector endTangent = end.toVector()
                .subtract(previous.toVector()).setY(0);

        double distance = start.distance(end);

        if (distance < 2
                || startTangent.lengthSquared() < 0.001
                || endTangent.lengthSquared() < 0.001) {
            return path;
        }

        startTangent.normalize();
        endTangent.normalize();

        double handle = Math.min(distance * 0.35, 12.0);
        int steps = Math.max(8,
                Math.min(200, (int) Math.ceil(distance)));

        Vector p0 = end.toVector();
        Vector p1 = p0.clone().add(
                endTangent.clone().multiply(handle));

        Vector p3 = start.toVector();
        Vector p2 = p3.clone().subtract(
                startTangent.clone().multiply(handle));

        for (int i = 1; i < steps; i++) {
            double t = (double) i / steps;
            double u = 1.0 - t;

            Vector point = p0.clone().multiply(u * u * u)
                    .add(p1.clone().multiply(3 * u * u * t))
                    .add(p2.clone().multiply(3 * u * t * t))
                    .add(p3.clone().multiply(t * t * t));

            path.add(new Location(
                    end.getWorld(),
                    point.getX(),
                    point.getY(),
                    point.getZ()
            ));
        }

        return path;
    }

    private int[] parsePoint(String value) {
        String[] parts = value.split(":");

        return new int[]{
                Integer.parseInt(parts[0]),
                Integer.parseInt(parts[1])
        };
    }

    private int countNeighbours(Set<String> points, int x, int z) {
        int count = 0;

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;

                if (points.contains((x + dx) + ":" + (z + dz))) {
                    count++;
                }
            }
        }

        return count;
    }

    private void spawnTrain(Player player) {
        Set<Location> scanned =
                TrackBuilder.getRouteBlocks(player.getLocation());

        if (scanned.isEmpty()) {
            player.sendMessage("§cNo scanned track found nearby!");
            player.sendMessage(
                    "§eStand on your Iron Block track and use /rail track scan first."
            );
            return;
        }

        List<Location> path = createCentreLine(scanned);

        if (path.size() < 2) {
            player.sendMessage(
                    "§cCould not calculate a usable track centre-line!"
            );
            return;
        }

        Location spawn = path.get(0).clone();

        Minecart cart = player.getWorld().spawn(
                spawn, Minecart.class
        );

        cart.setPersistent(true);
        cart.setInvulnerable(true);
        cart.setGravity(false);
        cart.setSlowWhenEmpty(false);
        cart.setVelocity(new Vector(0, 0, 0));

        cart.getPersistentDataContainer().set(
                trainKey, PersistentDataType.BYTE, (byte) 1
        );

        UUID id = cart.getUniqueId();

        trains.put(id, cart);
        routes.put(id, path);
        progress.put(id, 0.0);

        createTrainModel(cart);

        player.sendMessage("§aRailWorld train spawned!");
        player.sendMessage(
                "§eCentre-line route loaded: " + path.size() + " points."
        );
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

    private void moveTrains() {
        Iterator<Map.Entry<UUID, Minecart>> iterator =
                trains.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<UUID, Minecart> entry = iterator.next();

            UUID id = entry.getKey();
            Minecart cart = entry.getValue();

            if (cart == null || !cart.isValid()) {
                removeModel(id);
                routes.remove(id);
                progress.remove(id);
                iterator.remove();
                continue;
            }

            List<Location> path = routes.get(id);
            if (path == null || path.size() < 2) continue;

            double speed = getConfig().getDouble(
                    "train.speed", TRAIN_SPEED
            );

            if (!Double.isFinite(speed) || speed <= 0) {
                speed = TRAIN_SPEED;
            }

            double totalLength = 0.0;

            for (int i = 0; i < path.size(); i++) {
                Location from = path.get(i);
                Location to = path.get((i + 1) % path.size());

                if (from.getWorld() == null
                        || !from.getWorld().equals(to.getWorld())) {
                    totalLength = 0.0;
                    break;
                }

                totalLength += from.distance(to);
            }

            if (totalLength <= 0.0001) continue;

            double currentDistance =
                    (progress.getOrDefault(id, 0.0) + speed)
                            % totalLength;

            double remaining = currentDistance;
            Location target = null;
            Vector direction = new Vector(0, 0, 1);

            for (int i = 0; i < path.size(); i++) {
                Location from = path.get(i);
                Location to = path.get((i + 1) % path.size());

                double segmentLength = from.distance(to);
                if (segmentLength <= 0.0001) continue;

                if (remaining <= segmentLength) {
                    double fraction = remaining / segmentLength;

                    Vector segment = to.toVector()
                            .subtract(from.toVector());

                    target = from.clone().add(
                            segment.clone().multiply(fraction)
                    );

                    direction = segment.normalize();
                    break;
                }

                remaining -= segmentLength;
            }

            if (target == null) {
                target = path.get(0).clone();

                Location next = path.get(1);

                direction = next.toVector()
                        .subtract(target.toVector())
                        .normalize();
            }

            cart.teleport(target);
            cart.setVelocity(new Vector(0, 0, 0));

            progress.put(id, currentDistance);
            updateTrainModel(cart, direction);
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
        sender.sendMessage("§e/rail track scan");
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
            if (args.length >= 2
                    && args[1].equalsIgnoreCase("scan")) {

                boolean scanned =
                        TrackBuilder.scanTrack(player.getLocation());

                if (scanned) {
                    player.sendMessage("§aIron Block track scanned!");
                    player.sendMessage("§eNow use /rail spawn.");
                } else {
                    player.sendMessage(
                            "§cNo new connected Iron Block track found!"
                    );
                }

                return true;
            }

            player.sendMessage("§e/rail track scan");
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
                    routes.remove(id);
                    progress.remove(id);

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

        for (Minecart cart : trains.values()) {
            if (cart != null && cart.isValid()) {
                cart.remove();
            }
        }

        trains.clear();
        routes.clear();
        progress.clear();
    }
}
