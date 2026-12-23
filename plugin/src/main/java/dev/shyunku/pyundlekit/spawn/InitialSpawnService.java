package dev.shyunku.pyundlekit.spawn;

import java.io.File;
import java.io.IOException;
import java.util.EnumSet;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class InitialSpawnService {
    private static final int MAX_ATTEMPTS = 96;
    private static final Set<Material> UNSAFE_FLOOR = EnumSet.of(
        Material.LAVA,
        Material.MAGMA_BLOCK,
        Material.CACTUS,
        Material.CAMPFIRE,
        Material.SOUL_CAMPFIRE,
        Material.FIRE,
        Material.SOUL_FIRE,
        Material.SWEET_BERRY_BUSH,
        Material.POWDER_SNOW
    );
    private static final Set<Material> UNSAFE_SPACE = EnumSet.of(
        Material.LAVA,
        Material.CACTUS,
        Material.CAMPFIRE,
        Material.SOUL_CAMPFIRE,
        Material.FIRE,
        Material.SOUL_FIRE,
        Material.SWEET_BERRY_BUSH,
        Material.POWDER_SNOW
    );

    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration configuration;
    private final Random random = new Random();
    private final SpawnSlots slots;
    /** Spots picked for players whose safe ground is still being looked for, so two joins don't share one. */
    private final java.util.List<SpawnSlots.Spot> pending = new java.util.ArrayList<>();

    public InitialSpawnService(JavaPlugin plugin, SpawnSlots slots) {
        this.plugin = plugin;
        this.slots = slots;
        plugin.getDataFolder().mkdirs();
        this.file = new File(plugin.getDataFolder(), "spawn-points.yml");
        this.configuration = YamlConfiguration.loadConfiguration(file);
    }

    public Location getAssignedSpawn(String playerKey) {
        if (playerKey == null || playerKey.isBlank()) {
            return null;
        }

        String basePath = "players." + playerKey;
        String worldName = configuration.getString(basePath + ".world");
        if (worldName == null || worldName.isBlank()) {
            return null;
        }

        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return null;
        }

        return new Location(
            world,
            configuration.getDouble(basePath + ".x"),
            configuration.getDouble(basePath + ".y"),
            configuration.getDouble(basePath + ".z"),
            (float) configuration.getDouble(basePath + ".yaw"),
            (float) configuration.getDouble(basePath + ".pitch")
        );
    }

    /**
     * Whether the player has actually been placed at their assigned spawn. Records written before this
     * flag existed have no value and count as placed, so existing players are never moved again.
     */
    public boolean isApplied(String playerKey) {
        return configuration.getBoolean("players." + playerKey + ".applied", true);
    }

    public void markApplied(String playerKey) {
        String path = "players." + playerKey + ".applied";
        if (configuration.isSet("players." + playerKey) && !configuration.getBoolean(path, true)) {
            configuration.set(path, true);
            write();
        }
    }

    /**
     * Picks and stores a random safe spawn for the player if none is stored yet.
     * Candidate chunks are loaded asynchronously one at a time, so a far-away,
     * not-yet-generated area does not stall the main thread. The callback runs
     * on the main thread.
     */
    public void assignInitialSpawnIfAbsent(String playerKey, Consumer<Location> callback) {
        Location existing = getAssignedSpawn(playerKey);
        if (existing != null) {
            callback.accept(existing);
            return;
        }

        World world = Bukkit.getWorlds().stream()
            .filter(candidate -> candidate.getEnvironment() == World.Environment.NORMAL)
            .findFirst()
            .orElse(Bukkit.getWorlds().getFirst());
        Location worldSpawn = world.getSpawnLocation();
        SpawnSlots.Spot center = new SpawnSlots.Spot(worldSpawn.getBlockX(), worldSpawn.getBlockZ());
        java.util.List<SpawnSlots.Spot> spots = spotsOf(world, center);
        java.util.List<SpawnSlots.Spot> used = spawnsIn(world);
        used.addAll(pending);
        SpawnSlots.Spot target = slots.next(center, spots, used, random);
        pending.add(target);
        // The admin page shows this log and the admin plays too: spots stay in spawn-points.yml only.
        plugin.getLogger().info("First spawn target picked for " + playerKey + " (" + used.size() + " spawns so far)");
        tryCandidate(playerKey, world, worldSpawn, target, 0, location -> {
            pending.remove(target);
            callback.accept(location);
        });
    }

    /** The world's spots, drawn and stored the first time they are needed. */
    private java.util.List<SpawnSlots.Spot> spotsOf(World world, SpawnSlots.Spot center) {
        String path = "slots." + world.getName();
        java.util.List<SpawnSlots.Spot> spots = SpawnSlots.read(configuration.getStringList(path));
        if (spots.isEmpty()) {
            spots = slots.layout(center, random);
            configuration.set(path, SpawnSlots.write(spots));
            write();
            plugin.getLogger().info("Drew " + spots.size() + " first spawn spots for " + world.getName());
        }
        return spots;
    }

    /** Every first spawn already given out in this world. */
    private java.util.List<SpawnSlots.Spot> spawnsIn(World world) {
        java.util.List<SpawnSlots.Spot> spawns = new java.util.ArrayList<>();
        var players = configuration.getConfigurationSection("players");
        if (players == null) {
            return spawns;
        }
        for (String key : players.getKeys(false)) {
            String base = "players." + key;
            if (world.getName().equals(configuration.getString(base + ".world"))) {
                spawns.add(new SpawnSlots.Spot(configuration.getDouble(base + ".x"), configuration.getDouble(base + ".z")));
            }
        }
        return spawns;
    }

    /**
     * Blocking variant for the pre-join spawn event (which runs off the main thread): picks the spawn on
     * the main thread with async chunk loads and waits up to {@code timeoutMillis}. Null on timeout or error.
     */
    public Location assignBeforeJoin(String playerKey, long timeoutMillis) {
        java.util.concurrent.CompletableFuture<Location> result = new java.util.concurrent.CompletableFuture<>();
        Bukkit.getScheduler().runTask(plugin, () -> assignInitialSpawnIfAbsent(playerKey, result::complete));
        try {
            return result.get(timeoutMillis, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException exception) {
            plugin.getLogger().warning("Picking the first spawn took over " + timeoutMillis + " ms; teleporting after join instead");
            return null;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return null;
        } catch (java.util.concurrent.ExecutionException exception) {
            plugin.getLogger().warning("Picking the first spawn failed: " + exception.getMessage());
            return null;
        }
    }

    /**
     * Looks for safe ground (no water, lava or sea) at the target, then at random points around it in a
     * search circle that doubles every 16 misses (32 blocks up to 1024).
     */
    private void tryCandidate(String playerKey, World world, Location worldSpawn, SpawnSlots.Spot target, int attempt, Consumer<Location> callback) {
        if (attempt >= MAX_ATTEMPTS) {
            Location fallback = worldSpawn.clone().add(0.5D, 0D, 0.5D);
            fallback.setPitch(0F);
            save(playerKey, fallback);
            callback.accept(fallback);
            return;
        }

        double search = attempt == 0 ? 0 : Math.min(1024, 32 * Math.pow(2, attempt / 16));
        double angle = random.nextDouble() * Math.PI * 2D;
        double radius = Math.sqrt(random.nextDouble()) * search;
        int x = (int) Math.round(target.x() + Math.cos(angle) * radius);
        int z = (int) Math.round(target.z() + Math.sin(angle) * radius);

        world.getChunkAtAsync(x >> 4, z >> 4, true).thenAccept(chunk -> {
            Block highestBlock = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            Location candidate = new Location(world, x + 0.5D, highestBlock.getY() + 1D, z + 0.5D);
            candidate.setYaw(worldSpawn.getYaw());
            candidate.setPitch(0F);
            if (isSafe(candidate)) {
                save(playerKey, candidate);
                callback.accept(candidate);
                return;
            }

            tryCandidate(playerKey, world, worldSpawn, target, attempt + 1, callback);
        }).exceptionally(throwable -> {
            plugin.getLogger().warning("Failed to load spawn candidate chunk: " + throwable.getMessage());
            Bukkit.getScheduler().runTask(plugin, () -> tryCandidate(playerKey, world, worldSpawn, target, attempt + 1, callback));
            return null;
        });
    }

    /**
     * Where to stand when coming back to the personal spawn: the spot itself, or the nearest safe one when it was
     * built over or lava runs there now (up to 5 blocks aside, 3 down and 12 up, then the top of the column).
     */
    public static Location openSpot(Location spawn) {
        if (isOpen(spawn)) {
            return spawn;
        }
        for (int ring = 0; ring <= 5; ring++) {
            for (int step = 0; step <= 15; step++) {
                int dy = step == 0 ? 0 : step <= 6 ? (step % 2 == 1 ? (step + 1) / 2 : -step / 2) : step - 3;
                for (int dx = -ring; dx <= ring; dx++) {
                    for (int dz = -ring; dz <= ring; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                            continue;
                        }
                        Location near = spawn.clone().add(dx, dy, dz);
                        if (isSafe(near)) {
                            return near;
                        }
                    }
                }
            }
        }
        Block top = spawn.getWorld().getHighestBlockAt(spawn);
        Location above = spawn.clone();
        above.setY(top.getY() + 1D);
        return above;
    }

    /** Room to stand and nothing harmful; unlike isSafe the ground may be gone (vanilla does not check it either). */
    private static boolean isOpen(Location spot) {
        Block feet = spot.getBlock();
        Block head = feet.getRelative(org.bukkit.block.BlockFace.UP);
        return feet.isPassable() && head.isPassable() && !UNSAFE_SPACE.contains(feet.getType()) && !UNSAFE_SPACE.contains(head.getType());
    }

    private static boolean isSafe(Location candidate) {
        World world = candidate.getWorld();
        if (world == null) {
            return false;
        }

        if (candidate.getY() <= world.getMinHeight() + 1 || candidate.getY() >= world.getMaxHeight() - 2) {
            return false;
        }

        Block floor = candidate.clone().subtract(0D, 1D, 0D).getBlock();
        Block feet = candidate.getBlock();
        Block head = candidate.clone().add(0D, 1D, 0D).getBlock();

        if (!floor.getType().isSolid() || floor.isLiquid() || UNSAFE_FLOOR.contains(floor.getType())) {
            return false;
        }

        if (!feet.isPassable() || feet.isLiquid() || UNSAFE_SPACE.contains(feet.getType())) {
            return false;
        }

        if (!head.isPassable() || head.isLiquid() || UNSAFE_SPACE.contains(head.getType())) {
            return false;
        }

        return true;
    }

    private void save(String playerKey, Location location) {
        plugin.getDataFolder().mkdirs();
        String basePath = "players." + playerKey;
        configuration.set(basePath + ".world", location.getWorld() == null ? "world" : location.getWorld().getName());
        configuration.set(basePath + ".x", location.getX());
        configuration.set(basePath + ".y", location.getY());
        configuration.set(basePath + ".z", location.getZ());
        configuration.set(basePath + ".yaw", location.getYaw());
        configuration.set(basePath + ".pitch", location.getPitch());
        // not placed yet: the join that moves the player there sets it
        configuration.set(basePath + ".applied", false);
        write();
    }

    private void write() {
        try {
            configuration.save(file);
        } catch (IOException exception) {
            plugin.getLogger().warning("Failed to save initial spawn points: " + exception.getMessage());
        }
    }
}
