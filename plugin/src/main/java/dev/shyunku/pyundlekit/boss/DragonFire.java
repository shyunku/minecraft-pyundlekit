package dev.shyunku.pyundlekit.boss;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.EntityDamageEvent;

/**
 * The fire along the line the Ender Dragon's laser swept (#83.4, owner 2026-12-23). Every flame goes out by itself after
 * 3-5 s. It never spreads or burns blocks, and what lies on the ground (a dead player's things) does not burn in it.
 */
final class DragonFire implements Listener {
    private static final int MIN_TICKS = 60;
    private static final int MAX_TICKS = 100;
    /** How long a thing that was in the fire can still be burning. */
    private static final int AFTERGLOW = 200;

    private final Map<Block, Long> flames = new HashMap<>();
    private long tick;
    private long itemsSafeUntil;

    /** Sets the ground at this spot on fire, now and then a block next to it too. */
    void light(Location ground) {
        flame(ground.getBlock());
        if (ThreadLocalRandom.current().nextInt(3) == 0) {
            BlockFace[] sides = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
            flame(ground.getBlock().getRelative(sides[ThreadLocalRandom.current().nextInt(sides.length)]));
        }
    }

    private void flame(Block b) {
        Block below = b.getRelative(BlockFace.DOWN);
        // not on the exit portal, whose rim is bedrock
        if (!b.getType().isAir() || !below.getType().isOccluding() || below.getType() == Material.BEDROCK) {
            return;
        }
        b.setType(Material.FIRE);
        flames.put(b, tick + ThreadLocalRandom.current().nextInt(MIN_TICKS, MAX_TICKS + 1));
        itemsSafeUntil = tick + MAX_TICKS + AFTERGLOW;
    }

    void tick() {
        tick++;
        flames.entrySet().removeIf(e -> {
            Block b = e.getKey();
            if (b.getType() != Material.FIRE) {
                return true;
            }
            if (tick < e.getValue()) {
                return false;
            }
            out(b);
            return true;
        });
    }

    void clear() {
        flames.keySet().stream().filter(b -> b.getType() == Material.FIRE).forEach(DragonFire::out);
        flames.clear();
    }

    private static void out(Block b) {
        b.setType(Material.AIR);
        b.getWorld().spawnParticle(Particle.SMOKE, b.getLocation().add(0.5, 0.2, 0.5), 4, 0.2, 0.1, 0.2, 0.01);
    }

    private boolean ours(Block fire) {
        return fire != null && flames.containsKey(fire);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockIgniteEvent event) {
        if (event.getCause() == BlockIgniteEvent.IgniteCause.SPREAD && ours(event.getIgnitingBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (ours(event.getIgnitingBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onItemBurns(EntityDamageEvent event) {
        if (tick < itemsSafeUntil && event.getEntity() instanceof Item item
            && item.getWorld().getEnvironment() == World.Environment.THE_END
            && (event.getCause() == EntityDamageEvent.DamageCause.FIRE || event.getCause() == EntityDamageEvent.DamageCause.FIRE_TICK)) {
            event.setCancelled(true);
        }
    }
}
