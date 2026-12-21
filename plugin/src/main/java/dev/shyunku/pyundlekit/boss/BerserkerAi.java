package dev.shyunku.pyundlekit.boss;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/**
 * Smarter chasing for berserker zombies (#36.4, owner 2026-12-21): when there is no walking path to the target it
 * breaks wooden doors and trapdoors in the way, climbs ladders and vines, digs out through soft natural ground (or
 * blocks a player placed in the last minute) in steps, stacks dirt under itself to reach a target above, and lays dirt
 * over 1-3 block gaps. Nothing of this happens with mobGriefing off or in spawn protection, except climbing.
 * Its path counts wooden doors as a way through, so it goes round to a door and breaks it rather than dig a wall.
 * Picking and keeping a target is EliteSight, shared by every elite.
 * Dirt it lays goes back to what was there (air or water) after 30 s; the list is kept on disk so a crash or a
 * restart cleans it up too.
 */
final class BerserkerAi implements Listener {
    /** Ground it may dig through: soft natural blocks (owner 2026-12-21). */
    private static final Set<Material> SOFT = EnumSet.of(Material.DIRT, Material.GRASS_BLOCK, Material.COARSE_DIRT,
        Material.ROOTED_DIRT, Material.PODZOL, Material.MYCELIUM, Material.MUD, Material.CLAY, Material.GRAVEL,
        Material.SAND, Material.RED_SAND, Material.SNOW_BLOCK, Material.SNOW, Material.MOSS_BLOCK, Material.NETHERRACK,
        Material.SOUL_SAND, Material.SOUL_SOIL, Material.CRIMSON_NYLIUM, Material.WARPED_NYLIUM);
    /** Natural stone, only with bosses.elite.digStone (off: owner chose soft ground only). */
    private static final Set<Material> STONE = EnumSet.of(Material.STONE, Material.DEEPSLATE, Material.TUFF,
        Material.GRANITE, Material.DIORITE, Material.ANDESITE, Material.CALCITE, Material.DRIPSTONE_BLOCK,
        Material.END_STONE);
    private static final long TEMP_TICKS = 600;
    private static final long STUCK_TICKS = 60;
    private static final long GIVE_UP_TICKS = 200;
    /** Local tests (-Dpyundle.eliteTestTarget=true): logs each berserker's state every 2 s. */
    private static final boolean DEBUG = Boolean.getBoolean("pyundle.eliteTestTarget");

    private record Temp(long until, String was) {
    }

    private final JavaPlugin plugin;
    private final EliteMobs owner;
    private final Path tempFile;
    private final Map<UUID, Long> reachAt = new HashMap<>();
    private final Map<UUID, Boolean> reach = new HashMap<>();
    private final Map<UUID, Location> climb = new HashMap<>();
    private final Set<UUID> onLadder = new HashSet<>();
    private final Map<UUID, Long> digging = new HashMap<>();
    private final Map<UUID, Long> restUntil = new HashMap<>();
    private final Map<Location, Temp> temp = new HashMap<>();
    private boolean dirty;

    BerserkerAi(JavaPlugin plugin, EliteMobs owner) {
        this.plugin = plugin;
        this.owner = owner;
        this.tempFile = plugin.getDataFolder().toPath().resolve("elite-temp-blocks.txt");
    }

    void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        // dirt left over from a crash or a stop that skipped disable()
        Bukkit.getScheduler().runTask(plugin, this::restoreFromDisk);
    }

    void disable() {
        for (Map.Entry<Location, Temp> e : temp.entrySet()) {
            restore(e.getKey(), e.getValue());
        }
        temp.clear();
        try {
            Files.deleteIfExists(tempFile);
        } catch (IOException ignored) {
            // next start restores from it again; harmless
        }
    }

    void forget(UUID id) {
        reachAt.remove(id);
        reach.remove(id);
        climb.remove(id);
        onLadder.remove(id);
        digging.remove(id);
    }

    // ---- every tick ----

    void tick(long tick) {
        climbTick();
        if (tick % 20 == 0) {
            Iterator<Map.Entry<Location, Temp>> it = temp.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Location, Temp> e = it.next();
                Location at = e.getKey();
                if (tick >= e.getValue().until() && at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) {
                    restore(at, e.getValue());
                    it.remove();
                    dirty = true;
                }
            }
        }
        if (dirty && tick % 100 == 0) {
            save();
        }
    }

    /** On a ladder or vine with the target above: climb at ladder speed; at the top, step off toward the target. */
    private void climbTick() {
        Iterator<Map.Entry<UUID, Location>> it = climb.entrySet().iterator();
        while (it.hasNext()) {
            UUID id = it.next().getKey();
            Entity e = Bukkit.getEntity(id);
            if (!(e instanceof Zombie z) || !z.isValid() || !(z.getTarget() instanceof LivingEntity t)) {
                it.remove();
                onLadder.remove(id);
                continue;
            }
            Block at = z.getLocation().getBlock();
            if (Tag.CLIMBABLE.isTagged(at.getType()) && t.getY() > z.getY() - 0.1) {
                onLadder.add(id);
                Vector v = z.getVelocity();
                v.setX((at.getX() + 0.5 - z.getX()) * 0.2);
                v.setZ((at.getZ() + 0.5 - z.getZ()) * 0.2);
                v.setY(0.2);
                z.setVelocity(v);
            } else if (onLadder.remove(id)) {
                // off the top: up a little more, then over the edge toward the target
                Vector off = t.getLocation().toVector().subtract(z.getLocation().toVector()).setY(0);
                z.setVelocity(new Vector(0, 0.3, 0));
                if (off.lengthSquared() > 1e-4) {
                    BlockFace f = face(off);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (z.isValid()) {
                            z.setVelocity(new Vector(f.getModX() * 0.3, Math.max(0, z.getVelocity().getY()), f.getModZ() * 0.3));
                        }
                    }, 3L);
                }
                it.remove();
            }
        }
    }

    // ---- every 5 ticks, from EliteMobs.berserker ----

    /**
     * One decision for a berserker chasing t. still: ticks it has hardly moved; mayGrief: mobGriefing on and outside
     * spawn protection.
     */
    void step(Zombie z, LivingEntity t, long tick, long still, boolean mayGrief) {
        UUID id = z.getUniqueId();
        // doors count as a way through, so it heads for the door (and breaks it) rather than dig a wall
        if (!z.canBreakDoors()) {
            z.setCanBreakDoors(true);
        }
        var pf = z.getPathfinder();
        if (!pf.canOpenDoors() || !pf.canPassDoors()) {
            pf.setCanOpenDoors(true);
            pf.setCanPassDoors(true);
        }
        Location here = z.getLocation();
        Vector flat = t.getLocation().toVector().subtract(here.toVector()).setY(0);
        double up = t.getY() - here.getY();
        if (flat.lengthSquared() < 1.5 && Math.abs(up) < 1.5) {
            forget(id);
            return;
        }
        BlockFace face = face(flat);
        if (DEBUG && tick % 40 == 0) {
            plugin.getLogger().info("[elite-ai] " + z.getLocation().toVector() + " up=" + up + " still=" + still
                + " reach=" + reach.get(id) + " dig=" + digging.get(id) + " climb=" + climb.get(id) + " grief=" + mayGrief);
        }
        int h = (int) Math.ceil(z.getHeight() - 1e-3);
        Block feet = here.getBlock();
        // D: wooden doors and trapdoors in the way, always (vanilla only on hard)
        if (still >= 20 && mayGrief) {
            Block door = doorInWay(feet, face, h, up);
            if (door != null) {
                owner.startBreak(z, door, 80);
                return;
            }
        }
        if (reachable(z, t, tick) && still < STUCK_TICKS) {
            digging.remove(id);
            climb.remove(id);
            return;
        }
        // C: a ladder or vine column that goes up toward the target
        if (up >= 2) {
            Location c = climb.get(id);
            if (c == null && tick % 20 == 0) {
                c = findClimb(here, t.getY());
                if (c != null) {
                    climb.put(id, c);
                }
            }
            if (c != null) {
                if (!Tag.CLIMBABLE.isTagged(c.getBlock().getType())) {
                    climb.remove(id);
                } else if (!onLadder.contains(id)) {
                    z.getPathfinder().moveTo(c.clone().add(0.5, 0, 0.5), 1.0);
                }
                return;
            }
        } else {
            climb.remove(id);
        }
        if (!mayGrief || tick < restUntil.getOrDefault(id, 0L)) {
            return;
        }
        Long last = digging.get(id);
        if (last == null) {
            if (still < STUCK_TICKS) {
                return;
            }
            digging.put(id, tick);
        } else if (tick - last > GIVE_UP_TICKS) {
            // nothing worked for 10 s: rest as long, then try again
            digging.remove(id);
            restUntil.put(id, tick + GIVE_UP_TICKS);
            return;
        }
        if (!z.isOnGround() && !z.isInWater()) {
            return;
        }
        if (act(z, t, feet, face, h, up) || act(z, t, feet, side(flat, face), h, up)) {
            digging.put(id, tick);
        }
    }

    private boolean act(Zombie z, LivingEntity t, Block feet, BlockFace face, int h, double up) {
        Block front = feet.getRelative(face);
        // E: a 1-3 block gap ahead (air or water under the next block, ground again within 4)
        if (up > -2 && clear(front, 0, h) && bridgeGap(feet, face)) {
            place(front.getRelative(BlockFace.DOWN), z);
            z.getPathfinder().moveTo(front.getLocation().add(0.5, 0, 0.5), 1.0);
            return true;
        }
        if (up >= 1.5) {
            // A: a step up toward the target: room over its own head, then the next column up to head height
            List<Block> plan = new ArrayList<>();
            plan.add(feet.getRelative(BlockFace.UP, h));
            for (int dy = h; dy >= 1; dy--) {
                plan.add(front.getRelative(BlockFace.UP, dy));
            }
            Block next = firstSolid(plan);
            if (next == null && solid(front)) {
                hop(z, face);
                return true;
            }
            if (next != null && diggable(next)) {
                owner.startBreak(z, next, digTicks(next));
                return true;
            }
            // B: open air ahead or rock in the way: stack dirt under itself
            if (clear(feet, h, h) && replaceable(feet)) {
                pillar(z, feet);
                return true;
            }
            return false;
        }
        List<Block> plan = new ArrayList<>();
        for (int dy = h - 1; dy >= 0; dy--) {
            plan.add(front.getRelative(BlockFace.UP, dy));
        }
        if (up <= -2) {
            plan.add(front.getRelative(BlockFace.DOWN));
        }
        Block next = firstSolid(plan);
        if (next == null) {
            z.getPathfinder().moveTo(front.getLocation().add(0.5, 0, 0.5), 1.0);
            return false;
        }
        if (diggable(next)) {
            owner.startBreak(z, next, digTicks(next));
            return true;
        }
        return false;
    }

    /** Up onto the step ahead: jump first, push forward once it clears the step's edge. */
    private void hop(Zombie z, BlockFace face) {
        z.setVelocity(new Vector(0, 0.42, 0));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (z.isValid()) {
                z.setVelocity(new Vector(face.getModX() * 0.3, Math.max(0, z.getVelocity().getY()), face.getModZ() * 0.3));
            }
        }, 4L);
    }

    private void pillar(Zombie z, Block feet) {
        z.setVelocity(new Vector(0, 0.42, 0));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (z.isValid() && z.getY() >= feet.getY() + 1.0 && replaceable(feet)) {
                place(feet, z);
            }
        }, 6L);
    }

    private boolean bridgeGap(Block feet, BlockFace face) {
        if (solid(feet.getRelative(face).getRelative(BlockFace.DOWN))) {
            return false;
        }
        if (!replaceable(feet.getRelative(face).getRelative(BlockFace.DOWN))) {
            return false;
        }
        for (int k = 2; k <= 4; k++) {
            if (solid(feet.getRelative(face, k).getRelative(BlockFace.DOWN))) {
                return true;
            }
        }
        return false;
    }

    private Block doorInWay(Block feet, BlockFace face, int h, double up) {
        Block front = feet.getRelative(face);
        for (int dy = 0; dy < h; dy++) {
            Block b = front.getRelative(BlockFace.UP, dy);
            if (Tag.WOODEN_DOORS.isTagged(b.getType()) || Tag.WOODEN_TRAPDOORS.isTagged(b.getType())) {
                return b;
            }
        }
        if (up >= 1.5) {
            Block over = feet.getRelative(BlockFace.UP, h);
            if (Tag.WOODEN_TRAPDOORS.isTagged(over.getType())) {
                return over;
            }
        }
        return null;
    }

    private Location findClimb(Location here, double targetY) {
        World w = here.getWorld();
        int bx = here.getBlockX();
        int by = here.getBlockY();
        int bz = here.getBlockZ();
        Location best = null;
        double bestD = Double.MAX_VALUE;
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    Block b = w.getBlockAt(bx + dx, by + dy, bz + dz);
                    if (!Tag.CLIMBABLE.isTagged(b.getType()) || Tag.CLIMBABLE.isTagged(b.getRelative(BlockFace.DOWN).getType())) {
                        continue;
                    }
                    int top = b.getY();
                    while (top - b.getY() < 64 && Tag.CLIMBABLE.isTagged(w.getBlockAt(b.getX(), top + 1, b.getZ()).getType())) {
                        top++;
                    }
                    if (top + 2 < targetY) {
                        continue;
                    }
                    double d = dx * dx + dz * dz + dy * dy;
                    if (d < bestD) {
                        bestD = d;
                        best = b.getLocation();
                    }
                }
            }
        }
        return best;
    }

    private boolean reachable(Zombie z, LivingEntity t, long tick) {
        UUID id = z.getUniqueId();
        Long at = reachAt.get(id);
        if (at == null || tick - at >= 20) {
            var path = z.getPathfinder().findPath(t);
            reach.put(id, path != null && path.canReachFinalPoint());
            reachAt.put(id, tick);
        }
        return reach.getOrDefault(id, true);
    }

    // ---- blocks ----

    private boolean diggable(Block b) {
        Material m = b.getType();
        if (SOFT.contains(m) || owner.placedRecently(b) && m.getHardness() >= 0 && m.getHardness() <= 2.0f) {
            return true;
        }
        return STONE.contains(m) && plugin.getConfig().getBoolean("bosses.elite.digStone", false);
    }

    private static long digTicks(Block b) {
        // 1-2 s, softer ground faster
        float hard = b.getType().getHardness();
        return Math.round(20 + 20 * Math.min(1, Math.max(0, hard) / 1.5));
    }

    private static boolean solid(Block b) {
        return b.getType().isSolid();
    }

    private static boolean clear(Block base, int from, int to) {
        for (int dy = from; dy <= to; dy++) {
            if (!base.getRelative(BlockFace.UP, dy).isPassable()) {
                return false;
            }
        }
        return true;
    }

    private static Block firstSolid(List<Block> plan) {
        for (Block b : plan) {
            if (!b.isPassable()) {
                return b;
            }
        }
        return null;
    }

    private static boolean replaceable(Block b) {
        Material m = b.getType();
        return m == Material.AIR || m == Material.CAVE_AIR || m == Material.WATER;
    }

    private void place(Block b, Zombie z) {
        if (!replaceable(b)) {
            return;
        }
        for (Entity e : b.getWorld().getNearbyEntities(BoundingBox.of(b))) {
            if (e instanceof LivingEntity && !e.equals(z)) {
                return;
            }
        }
        Location key = b.getLocation();
        temp.putIfAbsent(key, new Temp(owner.now() + TEMP_TICKS, b.getBlockData().getAsString()));
        b.setType(Material.DIRT, false);
        b.getWorld().playSound(key, Sound.BLOCK_GRAVEL_PLACE, 1f, 0.9f);
        dirty = true;
    }

    private static void restore(Location at, Temp t) {
        Block b = at.getBlock();
        if (b.getType() != Material.DIRT) {
            return;
        }
        try {
            BlockData was = Bukkit.createBlockData(t.was());
            b.setBlockData(was, false);
        } catch (IllegalArgumentException ex) {
            b.setType(Material.AIR, false);
        }
    }

    /** True (and forgotten) when the block is a berserker's dirt, so whoever breaks it gets nothing. */
    boolean takeTemp(Location at) {
        if (temp.remove(at) != null) {
            dirty = true;
            return true;
        }
        return false;
    }

    /** A player mining the zombie's dirt gets nothing (no free dirt). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (temp.remove(event.getBlock().getLocation()) != null) {
            event.setDropItems(false);
            dirty = true;
        }
    }

    // ---- disk ----

    private void save() {
        dirty = false;
        List<String> lines = new ArrayList<>();
        for (Map.Entry<Location, Temp> e : temp.entrySet()) {
            Location l = e.getKey();
            lines.add(l.getWorld().getName() + "\t" + l.getBlockX() + "\t" + l.getBlockY() + "\t" + l.getBlockZ()
                + "\t" + e.getValue().was());
        }
        try {
            if (lines.isEmpty()) {
                Files.deleteIfExists(tempFile);
            } else {
                Files.createDirectories(tempFile.getParent());
                Files.write(tempFile, lines, StandardCharsets.UTF_8);
            }
        } catch (IOException ex) {
            plugin.getLogger().warning("elite temp blocks not saved: " + ex);
        }
    }

    private void restoreFromDisk() {
        if (!Files.exists(tempFile)) {
            return;
        }
        int n = 0;
        try {
            for (String line : Files.readAllLines(tempFile, StandardCharsets.UTF_8)) {
                String[] p = line.split("\t", 5);
                World w = p.length == 5 ? Bukkit.getWorld(p[0]) : null;
                if (w == null) {
                    continue;
                }
                restore(new Location(w, Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])),
                    new Temp(0, p[4]));
                n++;
            }
            Files.deleteIfExists(tempFile);
        } catch (IOException | RuntimeException ex) {
            plugin.getLogger().warning("elite temp blocks not restored: " + ex);
        }
        if (n > 0) {
            plugin.getLogger().info("[elite] restored " + n + " dirt blocks berserkers left");
        }
    }

    private static BlockFace face(Vector flat) {
        if (Math.abs(flat.getX()) >= Math.abs(flat.getZ())) {
            return flat.getX() >= 0 ? BlockFace.EAST : BlockFace.WEST;
        }
        return flat.getZ() >= 0 ? BlockFace.SOUTH : BlockFace.NORTH;
    }

    /** The other axis toward the target (when the straight way is blocked by something it may not dig). */
    private static BlockFace side(Vector flat, BlockFace main) {
        if (main == BlockFace.EAST || main == BlockFace.WEST) {
            return flat.getZ() >= 0 ? BlockFace.SOUTH : BlockFace.NORTH;
        }
        return flat.getX() >= 0 ? BlockFace.EAST : BlockFace.WEST;
    }
}
