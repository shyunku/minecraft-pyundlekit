package dev.shyunku.pyundlekit.event;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.generator.structure.GeneratedStructure;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;

/**
 * Finds where a meteor may land: a random place around a player, on fairly level natural ground, away from people,
 * their homes and villages, never on water or on anything a player built (owner 2026-12-22). A place with no player
 * blocks in a wide area around it is taken at once; when there is none, the one with the fewest. Tries places the world
 * has already generated first and only then new ones. One place per half second, chunks loaded in the background.
 */
final class SiteFinder {
    private static final int OLD_TRIES = 60;
    private static final int NEW_TRIES = 15;
    /** Room around the middle that must be natural. */
    private static final int CLEAR = 11;
    private static final int LOADED = 16;
    private static final int HOME = 160;
    /** Player blocks are counted this far around a place. */
    private static final int WIDE = 40;
    /** One hour of somebody being near: a place people live at or often pass. */
    private static final long LIVED_IN = 72000;
    private static final int RING = 5;

    private final Plugin plugin;
    private final NaturalGround ground;
    private final int min;
    private final int max;
    /** Why places were refused, for the log. */
    private final java.util.Map<String, Integer> refused = new java.util.TreeMap<>();
    /** The best place that has player blocks in its wide area: {x, z, how many}. */
    private int[] best;

    SiteFinder(Plugin plugin, NaturalGround ground, int min, int max) {
        this.plugin = plugin;
        this.ground = ground;
        this.min = min;
        this.max = Math.max(min + 1, max);
    }

    /** done gets the top ground block of the place, or null when nothing fits. */
    void find(Location around, Consumer<Block> done) {
        attempt(around, 0, done);
    }

    java.util.Map<String, Integer> refused() {
        return refused;
    }

    private void attempt(Location around, int n, Consumer<Block> done) {
        World w = around.getWorld();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (; n < OLD_TRIES + NEW_TRIES; n++) {
            double a = r.nextDouble() * Math.PI * 2;
            double d = Math.sqrt(min * (double) min + r.nextDouble() * (max * (double) max - min * (double) min));
            int x = around.getBlockX() + (int) Math.round(Math.cos(a) * d);
            int z = around.getBlockZ() + (int) Math.round(Math.sin(a) * d);
            boolean fresh = n >= OLD_TRIES;
            if (!fresh && !generated(w, x, z)) {
                refused.merge("new", 1, Integer::sum);
                continue;
            }
            if (!w.getWorldBorder().isInside(new Location(w, x, 64, z))) {
                continue;
            }
            int next = n + 1;
            load(plugin, w, x, z, fresh).thenAccept(ok -> Bukkit.getScheduler().runTask(plugin, () -> {
                String why = check(w, x, z);
                ring(x, z).forEach(c -> w.removePluginChunkTicket(c[0], c[1], plugin));
                if (why != null) {
                    refuse(why, w, x, z, around, next, done);
                    return;
                }
                countPlaced(w, x, z, placed -> {
                    if (placed == 0) {
                        done.accept(w.getBlockAt(x, NaturalGround.top(w, x, z), z)); // the middle stays held for the fall
                        return;
                    }
                    if (best == null || placed < best[2]) {
                        best = new int[] {x, z, placed};
                    }
                    refuse("built nearby", w, x, z, around, next, done);
                });
            }));
            return;
        }
        if (best == null) {
            done.accept(null);
            return;
        }
        int x = best[0];
        int z = best[1];
        load(plugin, w, x, z, false).thenAccept(ok -> Bukkit.getScheduler().runTask(plugin, () -> {
            boolean good = check(w, x, z) == null;
            ring(x, z).forEach(c -> w.removePluginChunkTicket(c[0], c[1], plugin));
            if (!good) {
                hold(plugin, w, x, z, false);
            }
            done.accept(good ? w.getBlockAt(x, NaturalGround.top(w, x, z), z) : null);
        }));
    }

    private void refuse(String why, World w, int x, int z, Location around, int next, Consumer<Block> done) {
        hold(plugin, w, x, z, false);
        refused.merge(why, 1, Integer::sum);
        Bukkit.getScheduler().runTaskLater(plugin, () -> attempt(around, next, done), 10L);
    }

    /** Counts the player blocks in the wide area; chunks nobody has been to yet have none. */
    private void countPlaced(World w, int x, int z, java.util.function.IntConsumer then) {
        List<int[]> outer = new ArrayList<>();
        List<CompletableFuture<Void>> all = new ArrayList<>();
        for (int cx = x - WIDE >> 4; cx <= x + WIDE >> 4; cx++) {
            for (int cz = z - WIDE >> 4; cz <= z + WIDE >> 4; cz++) {
                boolean middle = cx >= x - LOADED >> 4 && cx <= x + LOADED >> 4 && cz >= z - LOADED >> 4 && cz <= z + LOADED >> 4;
                if (!middle && w.isChunkGenerated(cx, cz)) {
                    outer.add(new int[] {cx, cz});
                    all.add(held(plugin, w, cx, cz, false));
                }
            }
        }
        CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).thenAccept(ok -> Bukkit.getScheduler().runTask(plugin, () -> {
            int placed = ground.placedNear(w, x, z, WIDE, NaturalGround.top(w, x, z) - 20);
            outer.forEach(c -> w.removePluginChunkTicket(c[0], c[1], plugin));
            then.accept(placed);
        }));
    }

    private static boolean generated(World w, int x, int z) {
        for (int cx = x - LOADED >> 4; cx <= x + LOADED >> 4; cx++) {
            for (int cz = z - LOADED >> 4; cz <= z + LOADED >> 4; cz++) {
                if (!w.isChunkGenerated(cx, cz)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Keeps the chunks around the place loaded, or lets them go. */
    static void hold(Plugin plugin, World w, int x, int z, boolean on) {
        for (int cx = x - LOADED >> 4; cx <= x + LOADED >> 4; cx++) {
            for (int cz = z - LOADED >> 4; cz <= z + LOADED >> 4; cz++) {
                if (on) {
                    w.addPluginChunkTicket(cx, cz, plugin);
                } else {
                    w.removePluginChunkTicket(cx, cz, plugin);
                }
            }
        }
    }

    /**
     * Loads the chunks around the place, and the already generated ones of the ring further out. Each is held as soon
     * as it is there: nobody is near, so the server would drop it again before the others have come.
     */
    static CompletableFuture<Void> load(Plugin plugin, World w, int x, int z, boolean generate) {
        List<CompletableFuture<Void>> all = new ArrayList<>();
        for (int cx = x - LOADED >> 4; cx <= x + LOADED >> 4; cx++) {
            for (int cz = z - LOADED >> 4; cz <= z + LOADED >> 4; cz++) {
                all.add(held(plugin, w, cx, cz, generate));
            }
        }
        for (int[] c : ring(x, z)) {
            if (w.isChunkGenerated(c[0], c[1])) {
                all.add(held(plugin, w, c[0], c[1], false));
            }
        }
        return CompletableFuture.allOf(all.toArray(CompletableFuture[]::new));
    }

    private static CompletableFuture<Void> held(Plugin plugin, World w, int cx, int cz, boolean generate) {
        return w.getChunkAtAsync(cx, cz, generate).thenAccept(chunk -> {
            if (chunk != null) {
                chunk.addPluginChunkTicket(plugin);
            }
        });
    }

    private static List<int[]> ring(int x, int z) {
        List<int[]> list = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    list.add(new int[] {(x >> 4) + dx * RING, (z >> 4) + dz * RING});
                }
            }
        }
        return list;
    }

    /** null when a meteor may land here, else a short reason. */
    private String check(World w, int x, int z) {
        if (!w.isChunkLoaded(x >> 4, z >> 4)) {
            return "chunk";
        }
        if (w.getChunkAt(x >> 4, z >> 4).getInhabitedTime() > LIVED_IN) {
            return "lived";
        }
        for (int[] c : ring(x, z)) {
            if (w.isChunkLoaded(c[0], c[1]) && w.getChunkAt(c[0], c[1]).getInhabitedTime() > LIVED_IN) {
                return "lived";
            }
        }
        int y = NaturalGround.top(w, x, z);
        if (y < 50 || y > 200) {
            return "height";
        }
        String biome = w.getBiome(x, y, z).getKey().getKey();
        if (biome.contains("ocean") || biome.contains("river") || biome.contains("beach") || biome.contains("shore")
            || biome.contains("mushroom") || biome.contains("ice")) {
            return "biome";
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld().equals(w) && flat(p.getLocation(), x, z) < 32) {
                return "player";
            }
            Location home = p.getRespawnLocation(false);
            if (home != null && w.equals(home.getWorld()) && flat(home, x, z) < HOME) {
                return "home";
            }
        }
        if (flat(w.getSpawnLocation(), x, z) < HOME) {
            return "spawn";
        }
        int low = y;
        int high = y;
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * i / 8;
            int r = i % 2 == 0 ? 9 : 5;
            int t = NaturalGround.top(w, x + (int) Math.round(Math.cos(a) * r), z + (int) Math.round(Math.sin(a) * r));
            low = Math.min(low, t);
            high = Math.max(high, t);
        }
        if (high - low > 4 || Math.abs(high - y) > 3 || Math.abs(low - y) > 3) {
            return "slope";
        }
        if (ground.placedNear(w, x, z, LOADED, y - 12) > 0) {
            return "built";
        }
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * i / 8;
            int sx = x + (int) Math.round(Math.cos(a) * 15);
            int sz = z + (int) Math.round(Math.sin(a) * 15);
            if (w.getBlockAt(sx, NaturalGround.top(w, sx, sz), sz).isLiquid()) {
                return "water";
            }
        }
        for (int dx = -CLEAR; dx <= CLEAR; dx++) {
            for (int dz = -CLEAR; dz <= CLEAR; dz++) {
                for (int dy = -7; dy <= 9; dy++) {
                    Block b = w.getBlockAt(x + dx, y + dy, z + dz);
                    Material m = b.getType();
                    if (m == Material.WATER || m == Material.LAVA) {
                        return "water";
                    }
                    if (!ground.free(b)) {
                        return "built";
                    }
                }
            }
        }
        for (int cx = x - LOADED >> 4; cx <= x + LOADED >> 4; cx++) {
            for (int cz = z - LOADED >> 4; cz <= z + LOADED >> 4; cz++) {
                for (GeneratedStructure s : w.getChunkAt(cx, cz).getStructures()) {
                    BoundingBox box = s.getBoundingBox().clone().expand(32, 0, 32);
                    if (box.getMaxY() > y - 8 && x >= box.getMinX() && x <= box.getMaxX() && z >= box.getMinZ() && z <= box.getMaxZ()) {
                        return "structure";
                    }
                }
            }
        }
        return null;
    }

    private static double flat(Location l, int x, int z) {
        return Math.hypot(l.getX() - x, l.getZ() - z);
    }
}
