package dev.shyunku.pyundlekit.boss;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wither;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.entity.WitherSkull;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

/**
 * The stronger Wither (#36 4, owner 2026-12-19 / 12-21 / 12-23): 640 health (+50% per extra player, as virtual
 * health), 6 armour (vanilla 4), skulls that hit 1.2x as hard, and
 * under half health it calls 1-3 wither skeletons now and then and dashes at a player (a 15 hit on contact).
 * Drops stay vanilla (one nether star).
 */
public final class WitherBoost implements Listener {
    private static final double HEALTH = 640;
    private static final double ARMOR = 6;
    private static final double SKULL_DAMAGE = 1.2;
    private static final double PER_PLAYER = 0.5;
    private static final double RADIUS = 64;
    private static final double DASH_REACH = 24;

    private final JavaPlugin plugin;
    private final Map<UUID, State> withers = new HashMap<>();
    private long tick;

    private static final class State {
        final Set<UUID> part = new HashSet<>();
        double multiplier = 1;
        long nextCall;
        long nextDash;
        long dashUntil;
        Player dashTarget;
    }

    public WitherBoost(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (!(event.getEntity() instanceof Wither w)) {
            return;
        }
        var max = w.getAttribute(Attribute.MAX_HEALTH);
        if (max != null) {
            max.setBaseValue(HEALTH);
            w.setHealth(HEALTH);
        }
        var armor = w.getAttribute(Attribute.ARMOR);
        if (armor != null) {
            armor.setBaseValue(ARMOR);
        }
        watch(w);
    }

    private void watch(Wither w) {
        State st = new State();
        st.nextCall = tick + 200;
        st.nextDash = tick + 240;
        withers.put(w.getUniqueId(), st);
    }

    private void tick() {
        tick++;
        if (tick % 40 == 0) {
            // one that was here before a restart, or came back with its chunk
            for (World world : Bukkit.getWorlds()) {
                for (Wither w : world.getEntitiesByClass(Wither.class)) {
                    var max = w.getAttribute(Attribute.MAX_HEALTH);
                    if (!withers.containsKey(w.getUniqueId()) && !w.isDead() && max != null && max.getBaseValue() >= HEALTH) {
                        watch(w);
                    }
                }
            }
        }
        var it = withers.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (!(Bukkit.getEntity(e.getKey()) instanceof Wither w) || !w.isValid()) {
                it.remove();
                continue;
            }
            State st = e.getValue();
            for (Player p : w.getWorld().getPlayers()) {
                if ((p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)
                    && p.getLocation().distanceSquared(w.getLocation()) < RADIUS * RADIUS) {
                    st.part.add(p.getUniqueId());
                }
            }
            st.multiplier = Math.max(st.multiplier, 1 + PER_PLAYER * Math.max(0, st.part.size() - 1));
            var max = w.getAttribute(Attribute.MAX_HEALTH);
            double share = max == null ? 1 : w.getHealth() / max.getValue();
            if (share > 0.5) {
                continue;
            }
            if (tick >= st.nextCall) {
                st.nextCall = tick + 400;
                call(w);
            }
            Player target = st.dashTarget == null && tick >= st.nextDash ? dashTarget(w) : null;
            if (target != null) {
                st.nextDash = tick + 240;
                st.dashTarget = target;
                st.dashUntil = tick + 30;
                w.getWorld().playSound(w.getLocation(), Sound.ENTITY_WITHER_SHOOT, 2f, 0.5f);
            }
            if (st.dashTarget != null) {
                dash(w, st);
            }
        }
    }

    /** 1-3 wither skeletons, at most six around it. */
    private void call(Wither w) {
        long near = w.getWorld().getNearbyEntities(w.getLocation(), 24, 16, 24, x -> x instanceof WitherSkeleton).size();
        int n = (int) Math.min(6 - near, 1 + ThreadLocalRandom.current().nextInt(3));
        for (int i = 0; i < n; i++) {
            Location at = w.getLocation().clone().add(ThreadLocalRandom.current().nextDouble(-4, 4), 0, ThreadLocalRandom.current().nextDouble(-4, 4));
            at.setY(w.getWorld().getHighestBlockYAt(at) + 1);
            w.getWorld().spawn(at, WitherSkeleton.class, s -> s.addScoreboardTag("pyundle_wither_call"));
            w.getWorld().spawnParticle(Particle.SMOKE, at, 20, 0.3, 0.8, 0.3, 0.02);
        }
    }

    /** The player it is after, or the nearest one in reach: with animals around, its main head often follows those. */
    private static Player dashTarget(Wither w) {
        if (w.getTarget() instanceof Player p) {
            return p;
        }
        Player near = null;
        double best = DASH_REACH * DASH_REACH;
        for (Player p : w.getWorld().getPlayers()) {
            double ds = p.getLocation().distanceSquared(w.getLocation());
            if ((p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE) && !p.isDead() && ds < best) {
                best = ds;
                near = p;
            }
        }
        return near;
    }

    /** Flies straight at the target for up to 1.5 s; touching it hits for 15 and ends the dash. */
    private void dash(Wither w, State st) {
        Player t = st.dashTarget;
        if (!t.isValid() || t.isDead() || tick > st.dashUntil || t.getWorld() != w.getWorld()) {
            st.dashTarget = null;
            return;
        }
        Vector to = t.getLocation().add(0, 1, 0).toVector().subtract(w.getLocation().add(0, 1.5, 0).toVector());
        if (to.length() < 2.5) {
            t.damage(15, DamageSource.builder(DamageType.MOB_ATTACK).withDirectEntity(w).withCausingEntity(w).build());
            t.setVelocity(to.normalize().multiply(1.2).setY(0.5));
            st.dashTarget = null;
            return;
        }
        w.setVelocity(to.normalize().multiply(1.1));
        w.getWorld().spawnParticle(Particle.SMOKE, w.getLocation().add(0, 1.5, 0), 6, 0.4, 0.4, 0.4, 0);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        State st = withers.get(event.getEntity().getUniqueId());
        if (st != null && st.multiplier > 1) {
            event.setDamage(event.getDamage() / st.multiplier);
        }
    }

    /** A skull that hits; its small blast stays as in vanilla. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSkull(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof WitherSkull skull && skull.getShooter() instanceof Wither
            && event.getCause() != EntityDamageEvent.DamageCause.ENTITY_EXPLOSION) {
            event.setDamage(event.getDamage() * SKULL_DAMAGE);
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        withers.remove(event.getEntity().getUniqueId());
    }
}
