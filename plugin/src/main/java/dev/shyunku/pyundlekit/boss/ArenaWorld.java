package dev.shyunku.pyundlekit.boss;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * The boss arena world (#36 plan 3): a nether-type world (lava flows fast) with nothing in it, wiped at every start.
 * Each fight gets a slot far from the others; its round arena (floor, wall, roof, lights) is built when the fight
 * opens and cleared when it closes, a few thousand blocks per tick.
 */
public final class ArenaWorld {

    /** Share of magma in the Ember Lord floor, set from the settings before each build. */
    double magmaShare = 0.35;
    public static final String NAME = "pyundle_boss";
    /** Slot centres are this far apart on the x axis. */
    private static final int SLOT_SPACING = 1024;
    public static final int FLOOR_Y = 64;
    private static final int BLOCKS_PER_TICK = 4000;

    /** Builds nothing: every chunk is empty air. */
    private static final class Empty extends ChunkGenerator {
    }

    private final JavaPlugin plugin;
    private World world;
    private final Set<Integer> used = new HashSet<>();
    /** On an item lying in the arena: the player who threw it down. */
    private final NamespacedKey thrownBy;

    public ArenaWorld(JavaPlugin plugin) {
        this.plugin = plugin;
        this.thrownBy = new NamespacedKey(plugin, "arena_thrown_by");
    }

    /** Deletes what the last run left and makes the world again. */
    public void enable() {
        if (Bukkit.getWorld(NAME) == null) {
            // a custom world lives under the main world's dimensions folder (older layouts: next to it)
            File main = Bukkit.getWorlds().getFirst().getWorldFolder();
            for (File folder : new File[] {new File(main, "dimensions/minecraft/" + NAME), new File(Bukkit.getWorldContainer(), NAME)}) {
                if (folder.exists()) {
                    deleteTree(folder.toPath());
                }
            }
        }
        world = new WorldCreator(NAME).environment(World.Environment.NETHER).generator(new Empty())
            .generateStructures(false).createWorld();
        if (world != null) {
            world.setKeepSpawnInMemory(false);
            world.setAutoSave(false);
            world.setDifficulty(Bukkit.getWorlds().getFirst().getDifficulty());
            world.setGameRule(GameRule.KEEP_INVENTORY, true);
            world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
            world.setGameRule(GameRule.DO_FIRE_TICK, false);
            world.setGameRule(GameRule.MOB_GRIEFING, false);
            world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
            world.setGameRule(GameRule.DO_IMMEDIATE_RESPAWN, true);
            world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
            plugin.getLogger().info("[boss] arena world ready at " + world.getWorldFolder());
        }
    }

    public World world() {
        return world;
    }

    public static boolean is(World w) {
        return w != null && NAME.equals(w.getName());
    }

    /** Lowest free slot number. */
    public int claim() {
        int slot = 0;
        while (used.contains(slot)) {
            slot++;
        }
        used.add(slot);
        return slot;
    }

    public Location center(int slot) {
        return new Location(world, slot * SLOT_SPACING + 0.5, FLOOR_Y, 0.5);
    }

    /** Builds the arena of this boss in the slot; runs done when the last block is placed. */
    public BukkitTask build(int slot, BossKind kind, int radius, int height, Runnable done) {
        Location c = center(slot);
        int cx = c.getBlockX();
        int cz = c.getBlockZ();
        holdChunks(cx, cz, radius + 2, true);
        Style style = Style.of(kind);
        paintBiome(cx, cz, radius + 8, height, style.biome);
        Random random = new Random(slot * 31L + kind.id().hashCode());
        List<int[]> pools = new ArrayList<>();
        if (style.lavaPools > 0) {
            while (pools.size() < style.lavaPools) {
                double angle = random.nextDouble() * Math.PI * 2;
                double r = radius * (0.3 + 0.5 * random.nextDouble());
                int[] p = {(int) Math.round(Math.cos(angle) * r), (int) Math.round(Math.sin(angle) * r), 2 + random.nextInt(2)};
                boolean far = true;
                for (int[] q : pools) {
                    far &= Math.hypot(p[0] - q[0], p[1] - q[1]) > 10;
                }
                if (far) {
                    pools.add(p);
                }
            }
        }
        // one column per step: floor (two thick), wall or air, roof
        List<int[]> columns = new ArrayList<>();
        int r1 = radius + 1;
        for (int dx = -r1; dx <= r1; dx++) {
            for (int dz = -r1; dz <= r1; dz++) {
                if (dx * dx + dz * dz <= (r1 + 0.5) * (r1 + 0.5)) {
                    columns.add(new int[] {dx, dz});
                }
            }
        }
        int[] next = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int budget = BLOCKS_PER_TICK;
            while (budget > 0 && next[0] < columns.size()) {
                int[] col = columns.get(next[0]++);
                int dx = col[0];
                int dz = col[1];
                double d = Math.sqrt(dx * dx + dz * dz);
                boolean wall = d > radius + 0.5;
                int x = cx + dx;
                int z = cz + dz;
                set(x, FLOOR_Y - 2, z, style.under);
                Material top = style.floor(random, magmaShare);
                for (int[] p : pools) {
                    if (Math.hypot(dx - p[0], dz - p[1]) <= p[2]) {
                        top = Material.LAVA;
                    }
                }
                set(x, FLOOR_Y - 1, z, wall ? style.wall : top);
                for (int y = FLOOR_Y; y < FLOOR_Y + height; y++) {
                    set(x, y, z, wall ? style.wall : Material.AIR);
                }
                set(x, FLOOR_Y + height, z, style.wall);
                if (!wall && Math.floorMod(dx, 8) == 0 && Math.floorMod(dz, 8) == 0) {
                    set(x, FLOOR_Y + height - 1, z, Material.LIGHT);
                }
                budget -= height + 3;
            }
            if (next[0] >= columns.size()) {
                task[0].cancel();
                done.run();
            }
        }, 1L, 1L);
        return task[0];
    }

    /**
     * Remembers who threw an item down, so it goes back to them when the arena closes. Until then it lies where it is:
     * no lava, blast or five minutes take it, and it stays apart from other players' items (items that never age do not merge).
     */
    void thrown(Item item, UUID by) {
        item.getPersistentDataContainer().set(thrownBy, PersistentDataType.STRING, by.toString());
        item.setUnlimitedLifetime(true);
        item.setInvulnerable(true);
    }

    /** Takes out of the slot what players threw down and nobody picked up (tridents too), by who threw it. */
    Map<UUID, List<ItemStack>> takeThrown(int slot, int radius, int height) {
        Map<UUID, List<ItemStack>> found = new LinkedHashMap<>();
        for (Entity e : inSlot(slot, radius, height)) {
            UUID by = null;
            ItemStack stack = null;
            if (e instanceof Item item) {
                String id = item.getPersistentDataContainer().get(thrownBy, PersistentDataType.STRING);
                by = id == null ? null : UUID.fromString(id);
                stack = item.getItemStack();
            } else if (e instanceof Trident trident && trident.getPickupStatus() == AbstractArrow.PickupStatus.ALLOWED) {
                by = trident.getOwnerUniqueId();
                stack = trident.getItemStack();
            }
            if (by != null) {
                e.remove();
                found.computeIfAbsent(by, k -> new ArrayList<>()).add(stack);
            }
        }
        return found;
    }

    private Collection<Entity> inSlot(int slot, int radius, int height) {
        return world.getNearbyEntities(center(slot), radius + 5, height + 8, radius + 5);
    }

    /** Clears the slot's blocks and anything left in it, then frees the slot. */
    public void clear(int slot, int radius, int height) {
        Location c = center(slot);
        int cx = c.getBlockX();
        int cz = c.getBlockZ();
        int r1 = radius + 1;
        for (Entity e : inSlot(slot, radius, height)) {
            if (!(e instanceof Player)) {
                e.remove();
            }
        }
        if (!plugin.isEnabled()) {
            return; // the server stops: no more tasks, and the next start makes the world again
        }
        int[] dx = {-r1};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int budget = BLOCKS_PER_TICK;
            while (budget > 0 && dx[0] <= r1) {
                for (int dz = -r1; dz <= r1; dz++) {
                    for (int y = FLOOR_Y - 3; y <= FLOOR_Y + height + 1; y++) {
                        Block b = world.getBlockAt(cx + dx[0], y, cz + dz);
                        if (!b.getType().isAir()) {
                            b.setType(Material.AIR, false);
                        }
                    }
                }
                budget -= (2 * r1 + 1) * (height + 5);
                dx[0]++;
            }
            if (dx[0] > r1) {
                task[0].cancel();
                holdChunks(cx, cz, radius + 2, false);
                used.remove(slot);
            }
        }, 1L, 1L);
    }

    /**
     * Gives the whole arena one biome. The empty nether generator still picks vanilla nether biomes by position, so a
     * slot could mix nether wastes (red fog) with basalt deltas (grey fog, ash) and the sky changed colour as players
     * moved. Biomes are stored per 4x4x4 cell, so one call per cell is enough.
     */
    private void paintBiome(int cx, int cz, int r, int height, Biome biome) {
        for (int x = cx - r; x <= cx + r; x += 4) {
            for (int z = cz - r; z <= cz + r; z += 4) {
                for (int y = FLOOR_Y - 8; y <= FLOOR_Y + height + 8; y += 4) {
                    world.setBiome(x, y, z, biome);
                }
            }
        }
    }

    private void set(int x, int y, int z, Material type) {
        Block b = world.getBlockAt(x, y, z);
        if (b.getType() != type) {
            b.setType(type, false);
        }
    }

    private void holdChunks(int cx, int cz, int r, boolean hold) {
        for (int x = (cx - r) >> 4; x <= (cx + r) >> 4; x++) {
            for (int z = (cz - r) >> 4; z <= (cz + r) >> 4; z++) {
                if (hold) {
                    world.addPluginChunkTicket(x, z, plugin);
                } else {
                    world.removePluginChunkTicket(x, z, plugin);
                }
            }
        }
    }

    private static void deleteTree(Path root) {
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // best effort; the arenas are rebuilt anyway
                }
            });
        } catch (IOException ignored) {
            // nothing to delete
        }
    }

    /**
     * Blocks and biome of each boss's arena (plan 3: dirt; magma and netherrack with lava pools; end stone). The biome
     * sets the fog and sky colour: soul sand valley (teal), nether wastes (red), the end (dim purple).
     */
    private record Style(Material[] floor, Material under, Material wall, int lavaPools, Biome biome) {
        static Style of(BossKind kind) {
            return switch (kind.id()) {
                case "ember_lord" -> new Style(new Material[] {Material.MAGMA_BLOCK, Material.NETHERRACK}, Material.NETHERRACK,
                    Material.BLACKSTONE, 6, Biome.NETHER_WASTES);
                case "void_hunter" -> new Style(new Material[] {Material.END_STONE}, Material.END_STONE, Material.OBSIDIAN, 0, Biome.THE_END);
                default -> new Style(new Material[] {Material.DIRT}, Material.DIRT, Material.DEEPSLATE, 0, Biome.SOUL_SAND_VALLEY);
            };
        }

        /** With two floor blocks the first one (magma) takes {@code firstShare} of the floor. */
        Material floor(Random random, double firstShare) {
            if (floor.length == 2) {
                return random.nextDouble() < firstShare ? floor[0] : floor[1];
            }
            return floor[random.nextInt(floor.length)];
        }
    }
}
