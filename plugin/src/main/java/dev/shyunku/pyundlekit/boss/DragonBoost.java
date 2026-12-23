package dev.shyunku.pyundlekit.boss;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.ComplexEntityPart;
import org.bukkit.entity.DragonFireball;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import io.papermc.paper.datacomponent.DataComponentTypes;
import dev.shyunku.pyundlekit.ore.OreItems;

/**
 * The stronger Ender Dragon (#36 4.1, owner 2026-12-19 / 12-21 / 12-23): 500 health and 2 armour with the +50% per player as virtual
 * health (damage it takes is divided), its damage x2.5, and seven extra patterns: crystal regrowth at 50% and 25%,
 * dive slam, fireball rain, wing storm on the portal, enraged endermen under 30%, creeping breath under 25%, and a
 * sweeping laser from 50% (two beams under 25%). On death it scatters dragon scales around the portal, one per
 * player who took part (at least two), for whoever picks them up. Scales also mend elytra on an anvil.
 */
public final class DragonBoost implements Listener {
    private static final double HEALTH = 500;
    private static final double ARMOR = 2;
    private static final double PER_PLAYER = 0.5;
    private static final double DAMAGE = 2.5;
    private static final double ARENA = 160;

    private final JavaPlugin plugin;
    private UUID dragonId;
    private double multiplier = 1;
    private final Set<UUID> part = new HashSet<>();
    private boolean regrew50;
    private boolean regrew25;
    private long nextSkill;
    private long nextWing;
    private long tick;
    /** Laser state: crystals that draw the beams, the sweep's start and end points. */
    private final List<Laser> lasers = new ArrayList<>();

    private record Laser(String id, Location from, Location to, long start, long end) {
    }
    private int laserShot;
    /** The turn toward the first beam's target while it charges: the yaw it had and the yaw it ends with. */
    private float turnFrom;
    private float turnTo;
    private final DragonFire fire = new DragonFire();
    /** The dive now: where from, onto which spot, and the tick it lands. */
    private Dive dive;

    private record Dive(Location from, Location spot, long start, long end) {
    }

    private static final int DIVE_TICKS = 30;
    /** After it lands, the dragon still flies off right over whoever it hit. */
    private static final int LEAVE_TICKS = 40;
    private long noPushUntil;
    private Location lastAt;

    public DragonBoost(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getPluginManager().registerEvents(fire, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 1L);
    }

    public void disable() {
        fire.clear();
    }

    // ---- finding and boosting the dragon ----

    private EnderDragon dragon() {
        for (World world : Bukkit.getWorlds()) {
            if (world.getEnvironment() != World.Environment.THE_END || world.getEnderDragonBattle() == null) {
                continue;
            }
            EnderDragon d = world.getEnderDragonBattle().getEnderDragon();
            if (d != null && d.isValid()) {
                return d;
            }
        }
        return null;
    }

    private void boost(EnderDragon d) {
        if (d.getUniqueId().equals(dragonId)) {
            return;
        }
        dragonId = d.getUniqueId();
        multiplier = 1;
        part.clear();
        regrew50 = false;
        regrew25 = false;
        nextSkill = tick + 340;
        var armor = d.getAttribute(Attribute.ARMOR);
        if (armor != null) {
            armor.setBaseValue(ARMOR);
        }
        var max = d.getAttribute(Attribute.MAX_HEALTH);
        // also one that got more health from an older version
        if (max != null && max.getBaseValue() != HEALTH) {
            double share = d.getHealth() / max.getBaseValue();
            max.setBaseValue(HEALTH);
            d.setHealth(HEALTH * share);
        }
    }

    private List<Player> fighters(World world) {
        List<Player> out = new ArrayList<>();
        for (Player p : world.getPlayers()) {
            if ((p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE) && !p.isDead()
                && Math.hypot(p.getX(), p.getZ()) < ARENA) {
                out.add(p);
            }
        }
        return out;
    }

    private double share(EnderDragon d) {
        var max = d.getAttribute(Attribute.MAX_HEALTH);
        return max == null ? 1 : d.getHealth() / max.getValue();
    }

    private void tick() {
        tick++;
        fire.tick();
        EnderDragon d = dragon();
        if (d == null || d.getPhase() == EnderDragon.Phase.DYING) {
            clearLasers();
            return;
        }
        boost(d);
        World world = d.getWorld();
        List<Player> fighters = fighters(world);
        for (Player p : fighters) {
            part.add(p.getUniqueId());
        }
        // health grows with the players who joined, never shrinks
        multiplier = Math.max(multiplier, 1 + PER_PLAYER * Math.max(0, part.size() - 1));
        double share = share(d);
        if (!regrew50 && share <= 0.5) {
            regrew50 = true;
            regrow(world, 2);
        }
        if (!regrew25 && share <= 0.25) {
            regrew25 = true;
            regrow(world, 2);
        }
        boolean busy = dive != null || !lasers.isEmpty();
        diving(d, fighters);
        lasers(d, fighters);
        if (busy && dive == null && lasers.isEmpty() && d.getPhase() == EnderDragon.Phase.HOVER) {
            // hovering never ends by itself
            d.setPhase(EnderDragon.Phase.CIRCLING);
        }
        speed(d, share);
        if (share < 0.3 && tick % 85 == 0) {
            enrageEndermen(world, fighters);
        }
        if (share < 0.25 && tick % 2 == 0) {
            creepBreath(world, fighters);
        }
        boolean onPortal = d.getPhase() == EnderDragon.Phase.LAND_ON_PORTAL || d.getPhase() == EnderDragon.Phase.BREATH_ATTACK
            || d.getPhase() == EnderDragon.Phase.SEARCH_FOR_BREATH_ATTACK_TARGET || d.getPhase() == EnderDragon.Phase.ROAR_BEFORE_ATTACK;
        if (onPortal && tick >= nextWing) {
            nextWing = tick + 136;
            wingStorm(d, fighters);
        }
        if (fighters.isEmpty() || tick < nextSkill) {
            return;
        }
        use(SKILLS.get(ThreadLocalRandom.current().nextInt(share <= 0.5 ? 3 : 2)), d, fighters, share);
    }

    private static final List<String> SKILLS = List.of("dive", "rain", "laser");

    private void use(String skill, EnderDragon d, List<Player> fighters, double share) {
        // 12.75-21.25 s; every wait of its skills is 15% shorter since owner 2026-12-23
        nextSkill = tick + 255 + ThreadLocalRandom.current().nextInt(170);
        switch (skill) {
            case "dive" -> dive(d, fighters.get(ThreadLocalRandom.current().nextInt(fighters.size())));
            case "rain" -> fireballRain(d.getWorld(), fighters);
            default -> startLaser(d, fighters, share <= 0.25 ? 2 : 1);
        }
    }

    /** Admin (/pyundle boss skill): uses this skill now. False without a dragon, a fighter or such a skill. */
    boolean force(String skill) {
        EnderDragon d = dragon();
        List<Player> fighters = d == null ? List.of() : fighters(d.getWorld());
        if (fighters.isEmpty() || !SKILLS.contains(skill)) {
            return false;
        }
        use(skill, d, fighters, share(d));
        return true;
    }

    /**
     * Flies faster than vanilla: +25%, +50% when enraged under 25% (config bosses.dragon.speed / enragedSpeed). The
     * dragon's flight is phase code, not an attribute, so each tick its place, heading and velocity go on by that share
     * of what they just changed: the same path, only faster. Pushing the place alone made its turns too wide, and it
     * drifted off the island.
     */
    private void speed(EnderDragon d, double share) {
        Location now = place(d);
        Vector velocity = d.getVelocity();
        EnderDragon.Phase phase = d.getPhase();
        boolean flying = phase == EnderDragon.Phase.CIRCLING || phase == EnderDragon.Phase.STRAFING
            || phase == EnderDragon.Phase.CHARGE_PLAYER || phase == EnderDragon.Phase.FLY_TO_PORTAL
            || phase == EnderDragon.Phase.LEAVE_PORTAL;
        if (flying && lastAt != null && lastAt.getWorld() == now.getWorld()) {
            Vector step = now.toVector().subtract(lastAt.toVector());
            double bonus = share < 0.25 ? enragedSpeed : speedBonus;
            // over the edge and going on outward: at its own speed, out of the ticking chunks it would hang still
            boolean leaving = Math.hypot(now.getX(), now.getZ()) > ORBIT && now.getX() * step.getX() + now.getZ() * step.getZ() > 0;
            if (bonus > 0 && !leaving && step.lengthSquared() > 0.0001 && step.lengthSquared() < 9) {
                Location to = now.clone().add(step.multiply(bonus));
                double turn = Math.IEEEremainder(now.getYaw() - lastAt.getYaw(), 360);
                to.setYaw((float) (now.getYaw() + turn * bonus));
                velocity.add(velocity.clone().subtract(lastVelocity).multiply(bonus));
                // a teleport stops it, so its velocity goes back in: without that the dragon crawled
                d.teleport(to);
                d.setVelocity(velocity);
                now = to;
            }
            if (Math.hypot(now.getX(), now.getZ()) > RIM && now.getX() * velocity.getX() + now.getZ() * velocity.getZ() > 0) {
                // slower it turns sooner; after a skill it can come this far out
                velocity.setX(velocity.getX() * 0.9).setZ(velocity.getZ() * 0.9);
                d.setVelocity(velocity);
            }
        }
        lastAt = now;
        lastVelocity = velocity;
    }

    private Vector lastVelocity = new Vector();

    /** The outer ring of the vanilla flight path. */
    private static final double ORBIT = 70;
    private static final double RIM = 90;

    private double speedBonus = 0.25;
    private double enragedSpeed = 0.5;

    public void speeds(double normal, double enraged) {
        this.speedBonus = Math.max(0, normal);
        this.enragedSpeed = Math.max(0, enraged);
    }

    // ---- health and damage ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDragonHurt(EntityDamageEvent event) {
        if (event.getEntity() instanceof EnderDragon d && d.getUniqueId().equals(dragonId) && multiplier > 1) {
            event.setDamage(event.getDamage() / multiplier);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDragonHits(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Entity damager = event.getDamager();
        boolean fromDragon = damager instanceof EnderDragon || damager instanceof ComplexEntityPart part && part.getParent() instanceof EnderDragon;
        if (!fromDragon && damager instanceof AreaEffectCloud cloud) {
            ProjectileSource src = cloud.getSource();
            fromDragon = src instanceof EnderDragon;
        }
        if (!fromDragon && damager instanceof DragonFireball) {
            fromDragon = true;
        }
        if (fromDragon) {
            event.setDamage(event.getDamage() * DAMAGE);
        }
    }

    // ---- patterns ----

    /** Two broken crystals come back on their pillars (vanilla spike positions). */
    private void regrow(World world, int count) {
        List<Location> empty = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            int x = (int) Math.floor(42.0 * Math.cos(2.0 * (-Math.PI + (Math.PI / 10.0) * i)));
            int z = (int) Math.floor(42.0 * Math.sin(2.0 * (-Math.PI + (Math.PI / 10.0) * i)));
            Block top = world.getHighestBlockAt(x, z);
            Location at = top.getLocation().add(0.5, 1, 0.5);
            if (top.getType() == Material.FIRE) {
                at = top.getLocation().add(0.5, 0, 0.5);
            }
            if (world.getNearbyEntities(at, 3, 4, 3, e -> e instanceof EnderCrystal).isEmpty()) {
                empty.add(at);
            }
        }
        java.util.Collections.shuffle(empty);
        for (int i = 0; i < Math.min(count, empty.size()); i++) {
            Location at = empty.get(i);
            at.getBlock().setType(Material.AIR);
            world.spawn(at, EnderCrystal.class, c -> c.setShowingBottom(true));
            world.strikeLightningEffect(at);
        }
        if (!empty.isEmpty()) {
            say(world, "엔드 수정이 다시 자라났습니다!");
        }
    }

    /**
     * A purple circle under the target for 1.5 s while the dragon comes down on it, then a shockwave throws everyone up.
     * The vanilla charge needs a target the API cannot set (it gives up at once), so the dragon is flown down here.
     */
    private void dive(EnderDragon d, Player target) {
        Location spot = target.getLocation().clone();
        spot.setY(target.getWorld().getHighestBlockYAt(spot) + 1);
        d.setPhase(EnderDragon.Phase.HOVER);
        d.getWorld().playSound(d.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 5f, 1.2f);
        dive = new Dive(d.getLocation(), spot, tick, tick + DIVE_TICKS);
        noPushUntil = tick + DIVE_TICKS + LEAVE_TICKS;
    }

    /**
     * Vanilla wings push harder the closer a player is to the dragon's middle, up to 12 blocks a tick. A dive comes
     * down exactly there and threw people 30-70 blocks, off the island; only the shockwave is meant to throw them.
     */
    @EventHandler(ignoreCancelled = true)
    public void onWingPush(io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent event) {
        if (tick < noPushUntil && event.getPushedBy() instanceof EnderDragon && event.getEntity() instanceof Player) {
            event.setCancelled(true);
        }
    }

    private void diving(EnderDragon d, List<Player> fighters) {
        if (dive == null) {
            return;
        }
        Location spot = dive.spot();
        double p = Math.min(1, (tick - dive.start()) / (double) (dive.end() - dive.start()));
        if ((tick - dive.start()) % 3 == 0) {
            ring(spot, 6, Color.fromRGB(0xB04CFF), p);
        }
        // slow at first, then down onto the spot; it stops just above the ground
        Vector way = spot.toVector().setY(spot.getY() + 1.5).subtract(dive.from().toVector());
        Location to = dive.from().clone().add(way.clone().multiply(p * p));
        if (way.clone().setY(0).lengthSquared() > 0.01) {
            // the dragon's head is on the side its yaw points away from
            to.setDirection(way.clone().setY(0).multiply(-1));
        }
        to.setPitch(d.getLocation().getPitch());
        // not by velocity: a hovering dragon does not move, it would all come out at once when it flies on
        d.teleport(to);
        if (p < 1) {
            return;
        }
        dive = null;
        World w = spot.getWorld();
        w.playSound(spot, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.6f);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, spot, 2);
        for (Player hurt : fighters) {
            double dist = hurt.getLocation().distance(spot);
            if (dist <= 6) {
                // onDragonHits multiplies it like every other hit of the dragon
                hurt.damage(14 * (1 - dist / 12), DamageSource.builder(DamageType.MOB_ATTACK).withDirectEntity(d).withCausingEntity(d).build());
                Vector push = hurt.getLocation().toVector().subtract(spot.toVector()).setY(0);
                hurt.setVelocity((push.lengthSquared() > 1e-4 ? push.normalize().multiply(0.6) : new Vector()).setY(1.1));
            }
        }
    }

    /** 6-8 fireballs fall from the sky onto marked circles 1.5 s later; each leaves breath behind (vanilla). */
    private void fireballRain(World world, List<Player> fighters) {
        int n = 6 + ThreadLocalRandom.current().nextInt(3);
        for (int i = 0; i < n; i++) {
            Player near = fighters.get(ThreadLocalRandom.current().nextInt(fighters.size()));
            Location spot = near.getLocation().clone().add(ThreadLocalRandom.current().nextDouble(-8, 8), 0,
                ThreadLocalRandom.current().nextDouble(-8, 8));
            spot.setY(world.getHighestBlockYAt(spot) + 1);
            for (int t = 0; t < 30; t += 5) {
                int at = t;
                Bukkit.getScheduler().runTaskLater(plugin, () -> ring(spot, 2.5, Color.fromRGB(0xD050FF), at / 30.0), t);
            }
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Location sky = spot.clone().add(0, 14, 0);
                world.spawn(sky, DragonFireball.class, f -> {
                    f.setDirection(new Vector(0, -1, 0));
                    f.setVelocity(new Vector(0, -1.6, 0));
                    EnderDragon d = dragon();
                    if (d != null) {
                        f.setShooter(d);
                    }
                });
            }, 30L);
        }
    }

    /** While on the portal, the dragon beats its wings and pushes everyone near toward the edge. */
    private void wingStorm(EnderDragon d, List<Player> fighters) {
        Location c = d.getLocation();
        c.getWorld().playSound(c, Sound.ENTITY_ENDER_DRAGON_FLAP, 3f, 0.6f);
        c.getWorld().spawnParticle(Particle.CLOUD, c, 80, 4, 1, 4, 0.2);
        for (Player p : fighters) {
            Vector away = p.getLocation().toVector().subtract(c.toVector()).setY(0);
            double dist = away.length();
            if (dist < 14 && dist > 0.01) {
                p.setVelocity(away.normalize().multiply(1.6 * (1 - dist / 20)).setY(0.4));
            }
        }
    }

    private void enrageEndermen(World world, List<Player> fighters) {
        for (Player p : fighters) {
            for (Entity e : world.getNearbyEntities(p.getLocation(), 32, 16, 32, e -> e instanceof Enderman)) {
                Enderman man = (Enderman) e;
                if (man.getTarget() == null) {
                    man.setTarget(p);
                }
            }
        }
    }

    /** Under 25% the breath clouds crawl toward the nearest player. */
    private void creepBreath(World world, List<Player> fighters) {
        if (fighters.isEmpty()) {
            return;
        }
        for (AreaEffectCloud cloud : world.getEntitiesByClass(AreaEffectCloud.class)) {
            if (!(cloud.getSource() instanceof EnderDragon)) {
                continue;
            }
            Player near = null;
            double best = 24 * 24;
            for (Player p : fighters) {
                double ds = p.getLocation().distanceSquared(cloud.getLocation());
                if (ds < best) {
                    best = ds;
                    near = p;
                }
            }
            if (near != null) {
                Vector step = near.getLocation().toVector().subtract(cloud.getLocation().toVector()).setY(0);
                if (step.lengthSquared() > 0.25) {
                    cloud.teleport(cloud.getLocation().add(step.normalize().multiply(0.1)));
                }
            }
        }
    }

    // ---- the laser ----

    private void startLaser(EnderDragon d, List<Player> fighters, int beams) {
        d.setPhase(EnderDragon.Phase.HOVER);
        World w = d.getWorld();
        say(w, "드래곤이 숨을 모읍니다... 기둥 뒤로 숨으세요!");
        for (int b = 0; b < beams; b++) {
            Player target = fighters.get(ThreadLocalRandom.current().nextInt(fighters.size()));
            Location tl = target.getLocation();
            if (b == 0) {
                // its yaw points away from its head
                turnFrom = d.getBodyYaw();
                turnTo = tl.clone().setDirection(d.getLocation().toVector().subtract(tl.toVector()).setY(0)).getYaw();
            }
            Vector side = new Vector(-(tl.getZ() - d.getZ()), 0, tl.getX() - d.getX()).normalize().multiply(10);
            if (b == 1) {
                side.multiply(-1);
            }
            Location from = tl.clone().add(side);
            Location to = tl.clone().subtract(side);
            from.setY(w.getHighestBlockYAt(from) + 0.5);
            to.setY(w.getHighestBlockYAt(to) + 0.5);
            long start = tick + LASER_CHARGE;
            lasers.add(new Laser("dragon_laser_" + (laserShot++), from, to, start, start + 50));
        }
    }

    /** Where it is and which way it flies: getLocation() has the yaw of its head, which hardly ever changes. */
    private static Location place(EnderDragon d) {
        Location at = d.getLocation();
        at.setYaw(d.getBodyYaw());
        return at;
    }

    private static final int LASER_CHARGE = 30;
    /** It has turned by then; the client shows the turn a few ticks later. */
    private static final int LASER_TURN = 20;

    /**
     * The mouth of a hovering dragon: its neck bends down then (7.5 degrees more each of the five pieces, the head 45),
     * which puts the open jaw 6.5 blocks ahead, a little over its feet.
     */
    private Location mouth(EnderDragon d) {
        Vector dir = place(d).getDirection().setY(0).normalize().multiply(-6.5);
        return d.getLocation().add(dir).add(0, 0.2, 0);
    }

    /** Turns toward the target while it charges, so that the beam does not go back through its own body. */
    private void turn(EnderDragon d, Laser l) {
        double p = Math.min(1, (tick - (l.start() - LASER_CHARGE)) / (double) LASER_TURN);
        Location to = d.getLocation();
        to.setYaw((float) (turnFrom + Math.IEEEremainder(turnTo - turnFrom, 360) * p * p * (3 - 2 * p)));
        // as in the dive: a hovering dragon does not move or turn by itself
        d.teleport(to);
    }

    private void lasers(EnderDragon d, List<Player> fighters) {
        if (!lasers.isEmpty() && tick < lasers.getFirst().start()) {
            turn(d, lasers.getFirst());
        }
        var it = lasers.iterator();
        while (it.hasNext()) {
            Laser l = it.next();
            if (tick > l.end()) {
                it.remove();
                continue;
            }
            Location head = mouth(d);
            if (tick < l.start()) {
                // charging: particles gather at the mouth, a thin line points where the sweep starts
                head.getWorld().spawnParticle(Particle.DUST, head, 6, 0.6, 0.6, 0.6, 0, new Particle.DustOptions(Color.fromRGB(0xB04CFF), 1.6f));
                beam(d.getWorld(), l.id() + "_aim", head, l.from(), 0.08f);
                continue;
            }
            double p = (tick - l.start()) / (double) (l.end() - l.start());
            Location point = l.from().clone().add(l.to().toVector().subtract(l.from().toVector()).multiply(p));
            // the purple beam is drawn by the client mod (BossLaser), like the Ember Lord's gaze
            beam(d.getWorld(), l.id(), head, point, 1.2f);
            Location ground = ground(point);
            if (ground != null) {
                fire.light(ground);
                if (tick % 10 == 0) {
                    laserBreath(d, ground);
                }
            }
            if (tick % 5 != 0) {
                continue;
            }
            Vector dir = point.toVector().subtract(head.toVector());
            double len = dir.length();
            dir.normalize();
            for (Player pl : fighters) {
                // within 1.2 of the beam line and not behind a block
                Vector rel = pl.getLocation().add(0, 1, 0).toVector().subtract(head.toVector());
                double along = rel.dot(dir);
                if (along < 0 || along > len + 1) {
                    continue;
                }
                double off = rel.clone().subtract(dir.clone().multiply(along)).length();
                if (off > 1.2) {
                    continue;
                }
                RayTraceResult hit = head.getWorld().rayTraceBlocks(head, dir, along, org.bukkit.FluidCollisionMode.NEVER, true);
                if (hit != null && hit.getHitBlock() != null) {
                    continue;
                }
                // onDragonHits multiplies it like every other hit of the dragon
                pl.damage(2.5, DamageSource.builder(DamageType.MAGIC).withDirectEntity(d).withCausingEntity(d).build());
            }
        }
    }

    /** The ground under this point of the sweep; null over the edge and at a pillar, whose top is far above. */
    private static Location ground(Location point) {
        Location at = point.clone();
        // flames do not count as ground
        at.setY(point.getWorld().getHighestBlockYAt(point, HeightMap.MOTION_BLOCKING) + 1);
        return Math.abs(at.getY() - point.getY()) > 4 ? null : at;
    }

    /**
     * What the beam leaves besides the fire (owner 2026-12-23): after half a second, 2 s of the breath that the sitting
     * dragon breathes out, as strong as that one (onDragonHits).
     */
    private static void laserBreath(EnderDragon d, Location ground) {
        ground.getWorld().spawn(ground, AreaEffectCloud.class, c -> {
            c.setRadius(1.5f);
            c.setWaitTime(10);
            c.setDuration(40);
            c.setParticle(Particle.DRAGON_BREATH, 1f);
            c.addCustomEffect(new PotionEffect(PotionEffectType.INSTANT_DAMAGE, 1, 0), true);
            c.setSource(d);
        });
    }

    private void clearLasers() {
        dive = null;
        lasers.clear();
    }

    private void beam(World w, String id, Location from, Location to, float width) {
        if (!(plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit) || kit.getMenuChannel() == null) {
            return;
        }
        com.google.gson.JsonObject m = new com.google.gson.JsonObject();
        m.addProperty("t", "bossFx");
        m.addProperty("a", "laser");
        m.addProperty("id", id);
        m.addProperty("x1", from.getX());
        m.addProperty("y1", from.getY());
        m.addProperty("z1", from.getZ());
        m.addProperty("x2", to.getX());
        m.addProperty("y2", to.getY());
        m.addProperty("z2", to.getZ());
        m.addProperty("width", width);
        m.addProperty("color", 0xB04CFF);
        m.addProperty("ticks", 3);
        for (Player p : w.getPlayers()) {
            if (Math.hypot(p.getX(), p.getZ()) < ARENA + 40) {
                kit.getMenuChannel().sendRaw(p, m);
            }
        }
    }

    // ---- death: scattered scales ----

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof EnderDragon d) || d.getWorld().getEnvironment() != World.Environment.THE_END) {
            return;
        }
        clearLasers();
        World w = d.getWorld();
        int n = Math.max(2, Math.max(part.size(), fighters(w).size()));
        Location portal = w.getEnderDragonBattle() != null && w.getEnderDragonBattle().getEndPortalLocation() != null
            ? w.getEnderDragonBattle().getEndPortalLocation() : new Location(w, 0, w.getHighestBlockYAt(0, 0), 0);
        // the scales land around the exit portal, outside it (an item that falls in would be teleported)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (int i = 0; i < n; i++) {
                double a = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                double r = 3.5 + ThreadLocalRandom.current().nextDouble(2.5);
                Location at = portal.clone().add(0.5 + Math.cos(a) * r, 0, 0.5 + Math.sin(a) * r);
                at.setY(w.getHighestBlockYAt(at) + 1.2);
                w.dropItem(at, EliteItems.create(EliteItems.DRAGON_SCALE, 1), item -> {
                    item.setVelocity(new Vector(0, 0.2, 0));
                    item.setUnlimitedLifetime(true);
                    item.setGlowing(true);
                });
            }
            say(w, "드래곤 비늘 " + n + "개가 포탈 주변에 흩어졌습니다.");
        }, 220L);
        part.clear();
        dragonId = null;
    }

    // ---- elytra repair ----

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAnvil(PrepareAnvilEvent event) {
        ItemStack left = event.getInventory().getFirstItem();
        ItemStack right = event.getInventory().getSecondItem();
        if (left == null || left.getType() != Material.ELYTRA || right == null
            || !EliteItems.DRAGON_SCALE.equals(OreItems.id(right))) {
            return;
        }
        Integer damage = left.getData(DataComponentTypes.DAMAGE);
        Integer max = left.getData(DataComponentTypes.MAX_DAMAGE);
        if (damage == null || damage <= 0 || max == null) {
            event.setResult(null);
            return;
        }
        int per = Math.max(1, max / 4);
        int count = Math.min(right.getAmount(), (damage + per - 1) / per);
        ItemStack result = left.clone();
        result.setData(DataComponentTypes.DAMAGE, Math.max(0, damage - count * per));
        int prior = left.getItemMeta() instanceof Repairable r ? r.getRepairCost() : 0;
        result.editMeta(Repairable.class, r -> r.setRepairCost(prior * 2 + 1));
        event.setResult(result);
        event.getView().setRepairCost(prior + count);
        event.getView().setRepairItemCountCost(count);
    }

    private static void ring(Location c, double radius, Color color, double fill) {
        World w = c.getWorld();
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.4f);
        int n = (int) (radius * 10);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            w.spawnParticle(Particle.DUST, c.clone().add(Math.cos(a) * radius, 0.1, Math.sin(a) * radius), 1, 0, 0, 0, 0, dust);
        }
        double inner = radius * fill;
        for (int i = 0; i < n / 2; i++) {
            double a = Math.PI * 2 * i / (n / 2.0);
            w.spawnParticle(Particle.DUST, c.clone().add(Math.cos(a) * inner, 0.1, Math.sin(a) * inner), 1, 0, 0, 0, 0, dust);
        }
    }

    private static void say(World w, String text) {
        for (Player p : w.getPlayers()) {
            p.sendActionBar(net.kyori.adventure.text.Component.text(text, net.kyori.adventure.text.format.NamedTextColor.LIGHT_PURPLE));
        }
    }
}
