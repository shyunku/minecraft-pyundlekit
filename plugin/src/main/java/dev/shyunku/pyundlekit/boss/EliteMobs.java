package dev.shyunku.pyundlekit.boss;

import dev.shyunku.pyundlekit.ore.OreEffects;
import dev.shyunku.pyundlekit.ore.OreItems;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Blaze;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Drowned;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import com.destroystokyo.paper.entity.ai.VanillaGoal;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.SmallFireball;
import org.bukkit.entity.Spider;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.CreeperPowerEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

/**
 * Elite mobs (#36 2.1-2.3, owner 2026-12-19 / 12-21): six fixed variants, each with one clear strength, one clear
 * weakness and a tell before its dangerous move. 4% of natural spawns once the server is ready (someone has been
 * to the Nether and three game days passed), at most two within 32 blocks and 24 in all, only near a survival player.
 * A player kill with at least half its health from players: vanilla drops once more, XP x3, its seal material at
 * 30% and a good item at 5%. Their own looks (textures) come later; for now size and gear tell them apart.
 */
public final class EliteMobs implements Listener {
    public static final String BERSERKER = "berserker_zombie";
    public static final String BLAST = "blast_creeper";
    public static final String MARKSMAN = "marksman_skeleton";
    public static final String LEAPER = "leaping_spider";
    public static final String DEEP = "deep_drowned";
    public static final String FRENZY = "frenzy_blaze";

    private static final double CHANCE = 0.04;
    private final FarmGuard farmGuard = new FarmGuard();
    /** Share of the marksman's draws dropped (0: the vanilla rate; owner 2026-12-21 wanted elites faster). */
    private static final double SKIP_SHOT = 0;
    /** The longer rest after a frenzy volley (off since owner 2026-12-21 wanted elites faster). */
    private static final boolean BLAZE_REST = false;
    private static final int NEAR_CAP = 2;
    private static final int TOTAL_CAP = 24;
    private static final long READY_TICKS = 72000;

    private final JavaPlugin plugin;
    private final NamespacedKey kindKey;
    private final NamespacedKey netherKey;
    private final NamespacedKey readyKey;
    private final NamespacedKey modKey;
    private final Map<UUID, Double> playerDamage = new HashMap<>();
    private final Map<UUID, Long> lastHit = new HashMap<>();
    private final Map<UUID, Long> nextMove = new HashMap<>();
    private long tick;
    /** Blocks players placed in the last minute (the berserker only breaks those). */
    private final Map<Location, Long> placed = new HashMap<>();
    /** Berserker breaking: block -> zombie, with start and length. */
    private final Map<Location, Breaking> breaking = new HashMap<>();
    private final Map<UUID, Location> lastSpot = new HashMap<>();
    private final Map<UUID, Integer> volley = new HashMap<>();
    private final Map<UUID, Long> stillSince = new HashMap<>();
    private final BerserkerAi ai;
    private final EliteSight sight = new EliteSight(this);
    /** Local tests only (-Dpyundle.eliteTestTarget=true): berserkers chase any target, so a villager can stand in. */
    private static final boolean TEST_ANY_TARGET = Boolean.getBoolean("pyundle.eliteTestTarget");

    /** from: where the zombie stood when it started; it gives up once it walks off from there. */
    private record Breaking(UUID zombie, long start, long length, int id, Vector from) {
    }

    /** How many times more often elites appear in a world now (blood moon, #39). */
    private java.util.function.ToDoubleFunction<World> often = w -> 1;

    public void often(java.util.function.ToDoubleFunction<World> factor) {
        this.often = factor;
    }

    /** Where the mob-farm guard is weaker now (blood moon, #70). */
    private java.util.function.Predicate<World> easedGuard = w -> false;

    public void easeFarmGuard(java.util.function.Predicate<World> when) {
        this.easedGuard = when;
    }

    public EliteMobs(JavaPlugin plugin) {
        this.plugin = plugin;
        this.kindKey = new NamespacedKey(OreItems.NS, "elite");
        this.netherKey = new NamespacedKey(OreItems.NS, "elite_nether_seen");
        this.readyKey = new NamespacedKey(OreItems.NS, "elite_ready");
        this.modKey = new NamespacedKey(OreItems.NS, "elite_mod");
        this.ai = new BerserkerAi(plugin, this);
    }

    public void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        ai.enable();
        plugin.getServer().getPluginManager().registerEvents(sight, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 1L);
    }

    /** Puts back the dirt berserkers laid (server stop). */
    public void disable() {
        ai.disable();
    }

    long now() {
        return tick;
    }

    boolean placedRecently(org.bukkit.block.Block b) {
        Long when = placed.get(b.getLocation());
        return when != null && tick - when <= 1200;
    }

    /** Starts a berserker on a block: cracks over the given ticks, then it breaks and drops. */
    void startBreak(Zombie z, org.bukkit.block.Block b, long length) {
        Location key = b.getLocation();
        if (!breaking.containsKey(key)) {
            breaking.put(key, new Breaking(z.getUniqueId(), tick, length, ThreadLocalRandom.current().nextInt(), z.getLocation().toVector()));
        }
    }

    // ---- when they start ----

    private World main() {
        return Bukkit.getWorlds().get(0);
    }

    private boolean ready() {
        return main().getPersistentDataContainer().has(readyKey);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        if (event.getPlayer().getWorld().getEnvironment() == World.Environment.NETHER) {
            main().getPersistentDataContainer().set(netherKey, PersistentDataType.BYTE, (byte) 1);
        }
    }

    private void checkReady() {
        World w = main();
        if (ready() || !w.getPersistentDataContainer().has(netherKey) || w.getFullTime() < READY_TICKS) {
            return;
        }
        w.getPersistentDataContainer().set(readyKey, PersistentDataType.BYTE, (byte) 1);
        Bukkit.broadcast(Component.text("[시스템] 세상이 거칠어졌습니다. 이제부터 강화 몹이 나타납니다.", NamedTextColor.RED));
    }

    public static String kind(Entity e) {
        if (e == null) {
            return null;
        }
        return e.getPersistentDataContainer().get(new NamespacedKey(OreItems.NS, "elite"), PersistentDataType.STRING);
    }

    // ---- spawning ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL || !ready()) {
            return;
        }
        LivingEntity e = event.getEntity();
        String kind = switch (e.getType()) {
            case ZOMBIE -> BERSERKER;
            case CREEPER -> BLAST;
            case SKELETON -> MARKSMAN;
            case SPIDER -> LEAPER;
            case DROWNED -> DEEP;
            case BLAZE -> FRENZY;
            default -> null;
        };
        Location l = event.getLocation();
        UUID world = l.getWorld().getUID();
        int chunkX = l.getBlockX() >> 4;
        int chunkZ = l.getBlockZ() >> 4;
        double chance = CHANCE * farmGuard.factor(world, chunkX, chunkZ, tick, easedGuard.test(l.getWorld())) * often.applyAsDouble(l.getWorld());
        if (kind == null || ThreadLocalRandom.current().nextDouble() >= chance) {
            return;
        }
        boolean playerNear = false;
        for (Player p : l.getWorld().getPlayers()) {
            if ((p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)
                && p.getLocation().distanceSquared(l) <= 48 * 48) {
                playerNear = true;
                break;
            }
        }
        if (!playerNear || count(l.getWorld(), l, 32) >= NEAR_CAP || total() >= TOTAL_CAP) {
            return;
        }
        farmGuard.born(world, chunkX, chunkZ, tick);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (e.isValid()) {
                make(e, kind);
            }
        });
    }

    private int count(World w, Location l, double r) {
        int n = 0;
        for (Entity e : w.getNearbyEntities(l, r, r, r)) {
            if (kind(e) != null) {
                n++;
            }
        }
        return n;
    }

    private int total() {
        int n = 0;
        for (World w : Bukkit.getWorlds()) {
            for (LivingEntity e : w.getLivingEntities()) {
                if (kind(e) != null) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Turns a mob into an elite (also used by /pyundle elite for tests). */
    public void make(LivingEntity e, String kind) {
        e.getPersistentDataContainer().set(kindKey, PersistentDataType.STRING, kind);
        e.addScoreboardTag(OreEffects.ELITE_TAG);
        // players already seeing it (an admin spawn) get its look now; everyone else when it comes into view
        for (Player p : e.getTrackedBy()) {
            sendLook(p, e, kind);
        }
        EntityEquipment gear = e.getEquipment();
        if (gear != null) {
            gear.setHelmetDropChance(0);
            gear.setChestplateDropChance(0);
            gear.setLeggingsDropChance(0);
            gear.setBootsDropChance(0);
            gear.setItemInMainHandDropChance(0);
            gear.setItemInOffHandDropChance(0);
        }
        // elites are always grown (owner 2026-12-21): no baby zombies or drowned, no chicken jockeys
        if (e instanceof org.bukkit.entity.Ageable a && !a.isAdult()) {
            a.setAdult();
        }
        if (e.getVehicle() instanceof org.bukkit.entity.Chicken chicken) {
            e.leaveVehicle();
            chicken.remove();
        }
        // every elite has twice its vanilla health (owner 2026-12-22)
        switch (kind) {
            case BERSERKER -> {
                // vanilla size (owner 2026-12-21, was 1.1): 2.15 blocks tall it could not pass doors or 2-high tunnels;
                // its own skin tells it apart now
                scale(e, 1.0);
                // owner 2026-12-21 after testing: stronger all round (health, speed, swing)
                health(e, 40);
                mul(e, Attribute.MOVEMENT_SPEED, 1.5);
                mul(e, Attribute.ATTACK_DAMAGE, 1.5);
                set(e, Attribute.FOLLOW_RANGE, 16);
            }
            case BLAST -> {
                Creeper c = (Creeper) e;
                scale(e, 1.3);
                c.setExplosionRadius(5);
                // 1.75 s (owner 2026-12-23, vanilla 1.5 s); the size and the glow are the tell
                c.setMaxFuseTicks(35);
                health(e, 40);
                // 0.25 -> 0.28
                mul(e, Attribute.MOVEMENT_SPEED, 1.12);
            }
            case MARKSMAN -> {
                scale(e, 0.9);
                health(e, 40);
                mul(e, Attribute.MOVEMENT_SPEED, 1.2);
                // sees and shoots from 2.5x as far (owner 2026-12-21): 16 -> 40 blocks
                set(e, Attribute.FOLLOW_RANGE, 40);
                if (gear != null) {
                    ItemStack hood = ItemStack.of(Material.LEATHER_HELMET);
                    hood.editMeta(LeatherArmorMeta.class, m -> m.setColor(org.bukkit.Color.fromRGB(0x5A4632)));
                    gear.setHelmet(hood);
                    gear.setHelmetDropChance(0);
                }
            }
            case LEAPER -> {
                health(e, 32);
                mul(e, Attribute.MOVEMENT_SPEED, 1.2);
                mul(e, Attribute.ATTACK_DAMAGE, 1.5);
                // vanilla 16 (owner 2026-12-23)
                set(e, Attribute.FOLLOW_RANGE, 24);
            }
            case DEEP -> {
                if (gear != null) {
                    gear.setItemInMainHand(ItemStack.of(Material.TRIDENT));
                    gear.setItemInMainHandDropChance(0.085f);
                }
                health(e, 40);
                mul(e, Attribute.ATTACK_DAMAGE, 1.3);
            }
            case FRENZY -> {
                health(e, 40);
                // 0.23 -> 0.27 (owner 2026-12-23)
                mul(e, Attribute.MOVEMENT_SPEED, 0.27 / 0.23);
            }
            default -> {
            }
        }
    }

    private static void health(LivingEntity e, double h) {
        set(e, Attribute.MAX_HEALTH, h);
        e.setHealth(h);
    }

    private void scale(LivingEntity e, double s) {
        set(e, Attribute.SCALE, s);
    }

    private static void set(LivingEntity e, Attribute a, double v) {
        AttributeInstance inst = e.getAttribute(a);
        if (inst != null) {
            inst.setBaseValue(v);
        }
    }

    private void mul(LivingEntity e, Attribute a, double factor) {
        AttributeInstance inst = e.getAttribute(a);
        if (inst != null) {
            inst.removeModifier(modKey);
            inst.addModifier(new AttributeModifier(modKey, factor - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
        }
    }

    // ---- behaviour ----

    private void tick() {
        tick++;
        if (tick % 200 == 0) {
            checkReady();
            placed.values().removeIf(t -> tick - t > 1200);
        }
        breakTick();
        ai.tick(tick);
        if (tick % 5 != 0) {
            return;
        }
        for (World w : Bukkit.getWorlds()) {
            for (LivingEntity e : w.getLivingEntities()) {
                String kind = kind(e);
                if (kind == null) {
                    continue;
                }
                if (e instanceof Mob m && m.getTarget() != null) {
                    sight.track(m, kind, tick);
                }
                switch (kind) {
                    case MARKSMAN -> {
                        marksman((Skeleton) e);
                        keepRange((Skeleton) e);
                        widenBow((Skeleton) e);
                    }
                    case LEAPER -> leaper((Spider) e);
                    case DEEP -> deep((Drowned) e);
                    case BERSERKER -> berserker((Zombie) e);
                    case FRENZY -> lowFlight((Blaze) e);
                    default -> {
                    }
                }
            }
        }
    }

    private boolean due(Entity e) {
        return tick >= nextMove.getOrDefault(e.getUniqueId(), 0L);
    }

    private void later(Entity e, long ticks) {
        nextMove.put(e.getUniqueId(), tick + ticks);
    }

    /** Per skeleton and player: when each last rolled a dodge (2 s apart). */
    private final Map<String, Long> dodgeRolled = new HashMap<>();
    /** Each player's spot at the last 5-tick pass, to see who is closing in. */
    private final Map<UUID, Location> playerSpot = new HashMap<>();
    private long playerSpotAt = -1;

    /**
     * Dodging (owner 2026-12-21): a player within 32 blocks aiming at it (bow or crossbow drawn, or a pistol in hand,
     * eyes within 10 degrees of it) or one within 16 blocks closing in on it (faster than 2 blocks a second) rolls a
     * dodge at most every 2 s per player; 1 in 3 rolls dodges: a sidestep (about 1.25 s), a side jump, or running off
     * 8 blocks. The bow keeps working while it moves (it is not stopped). It never steps toward a drop, water or lava.
     */
    private void marksman(Skeleton s) {
        if (tick != playerSpotAt) {
            // once per pass: who moved how far toward what
            for (Player p : Bukkit.getOnlinePlayers()) {
                Location now = p.getLocation();
                Location was = playerSpot.put(p.getUniqueId(), now);
                if (was != null && was.getWorld() == now.getWorld()) {
                    p.setMetadata("pyundle_prev", new org.bukkit.metadata.FixedMetadataValue(plugin, was));
                }
            }
            playerSpotAt = tick;
        }
        if (!due(s) || !s.isOnGround()) {
            return;
        }
        for (Player p : s.getWorld().getPlayers()) {
            if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            double d2 = p.getLocation().distanceSquared(s.getLocation());
            if (d2 > 32 * 32) {
                continue;
            }
            boolean trigger = false;
            if (aiming(p) || "pistol".equals(OreItems.id(p.getInventory().getItemInMainHand()))) {
                Vector look = p.getEyeLocation().getDirection();
                Vector to = s.getLocation().add(0, 1, 0).toVector().subtract(p.getEyeLocation().toVector()).normalize();
                trigger = look.angle(to) <= Math.toRadians(10);
            }
            if (!trigger && d2 < 16 * 16 && p.hasMetadata("pyundle_prev")
                && p.getMetadata("pyundle_prev").get(0).value() instanceof Location prev && prev.getWorld() == s.getWorld()) {
                double closed = prev.distance(s.getLocation()) - Math.sqrt(d2);
                trigger = closed > 0.5; // over 5 ticks: faster than 2 blocks a second
            }
            if (!trigger) {
                continue;
            }
            String key = s.getUniqueId() + "/" + p.getUniqueId();
            if (tick - dodgeRolled.getOrDefault(key, -1000L) < 40) {
                continue;
            }
            dodgeRolled.put(key, tick);
            if (ThreadLocalRandom.current().nextDouble() >= 1 / 3.0) {
                continue;
            }
            dodge(s, p);
            return;
        }
    }

    private void dodge(Skeleton s, Player p) {
        Vector away = s.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
        if (away.lengthSquared() < 1e-4) {
            return;
        }
        away.normalize();
        Vector side = new Vector(-away.getZ(), 0, away.getX());
        if (ThreadLocalRandom.current().nextBoolean()) {
            side.multiply(-1);
        }
        if (!safeStep(s, side, 2.5)) {
            side.multiply(-1);
        }
        int pick = ThreadLocalRandom.current().nextInt(3);
        if (pick < 2 && !safeStep(s, side, 2.5)) {
            pick = 2;
        }
        s.getWorld().playSound(s.getLocation(), Sound.ENTITY_SKELETON_STEP, 1f, 1.4f);
        switch (pick) {
            case 0 -> {
                // sidestep, about 1.25 s
                later(s, 30);
                Vector v = side.clone().multiply(0.24);
                for (int i = 0; i < 25; i += 5) {
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (s.isValid() && s.isOnGround()) {
                            s.setVelocity(v.clone().setY(s.getVelocity().getY()));
                        }
                    }, i);
                }
            }
            case 1 -> {
                // side jump
                later(s, 30);
                s.setVelocity(side.clone().multiply(0.55).setY(0.42));
            }
            default -> {
                // run off 8 blocks
                Location to = s.getLocation().add(away.clone().multiply(8));
                if (safeStep(s, away, 2.5)) {
                    later(s, 40);
                    s.getPathfinder().moveTo(to, 1.3);
                }
            }
        }
    }

    /** Ground under the spot `blocks` away along dir (or one below it), feet and head clear, no water or lava. */
    private static boolean safeStep(LivingEntity e, Vector dir, double blocks) {
        for (double k = 1; k <= blocks; k += 0.75) {
            org.bukkit.block.Block feet = e.getLocation().add(dir.clone().multiply(k)).getBlock();
            if (!feet.isPassable() || !feet.getRelative(org.bukkit.block.BlockFace.UP).isPassable() || feet.isLiquid()) {
                return false;
            }
            org.bukkit.block.Block below = feet.getRelative(org.bukkit.block.BlockFace.DOWN);
            org.bukkit.block.Block below2 = below.getRelative(org.bukkit.block.BlockFace.DOWN);
            if (below.isLiquid() || below.getType() == Material.MAGMA_BLOCK || below.getType() == Material.CAMPFIRE
                || !below.getType().isSolid() && (below2.isLiquid() || !below2.getType().isSolid())) {
                return false;
            }
        }
        return true;
    }

    private static boolean aiming(Player p) {
        if (!p.isHandRaised()) {
            return false;
        }
        ItemStack hand = p.getActiveItem();
        Material m = hand.getType();
        return m == Material.BOW || m == Material.CROSSBOW || "pistol".equals(OreItems.id(hand));
    }

    /**
     * Every jump attack is the big one (owner 2026-12-21): the vanilla short leap goal is taken out, and 3-10.5 blocks
     * from its target it crouches 0.45 s with a hiss, then leaps in a high arc (about 3.5 blocks up) that lands on the
     * target; a hit slows for 1 s. 1.5 s from one crouch to the next, 0.5 s gap after landing (owner
     * 2026-12-23: the gap between attacks was too long). Held in place with slowness rather
     * than by switching the AI off, which made it lose its facing and turn away after the leap.
     */
    private void leaper(Spider s) {
        if (Bukkit.getMobGoals().hasGoal(s, VanillaGoal.LEAP_AT)) {
            Bukkit.getMobGoals().removeGoal(s, VanillaGoal.LEAP_AT);
        }
        if (TEST_ANY_TARGET && s.getTarget() == null) {
            for (Entity n : s.getNearbyEntities(16, 8, 16)) {
                if (n instanceof org.bukkit.entity.Villager v) {
                    s.setTarget(v);
                    break;
                }
            }
        }
        if (!due(s) || !s.isOnGround() || !(s.getTarget() instanceof LivingEntity target)
            || !(target instanceof Player || TEST_ANY_TARGET)) {
            return;
        }
        double d = target.getLocation().distance(s.getLocation());
        if (d < 3 || d > 10.5 || !s.hasLineOfSight(target)) {
            return;
        }
        later(s, 30);
        s.getWorld().playSound(s.getLocation(), Sound.ENTITY_SPIDER_AMBIENT, 1.2f, 0.6f);
        s.getWorld().spawnParticle(Particle.CRIT, s.getLocation().add(0, 0.5, 0), 10, 0.4, 0.2, 0.4, 0);
        // 9 + about 20 in the air: on the ground again for the 5-tick pass that starts the next one at 30
        hold(s, 9);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!s.isValid() || !target.isValid() || target.getWorld() != s.getWorld()) {
                return;
            }
            Vector v = target.getLocation().toVector().subtract(s.getLocation().toVector()).setY(0);
            double len = v.length();
            if (len < 0.1) {
                return;
            }
            face(s, v);
            // air drag 0.91 a tick over the 19 ticks in the air carries about 9.26x the start speed; aim half a block
            // past the target so a player standing still is landed on, not in front of (owner 2026-12-22)
            s.setVelocity(v.clone().normalize().multiply(Math.min(1.25, (len + 0.5) / 9.26)).setY(0.75));
            s.addScoreboardTag("pyundle_leaping");
            new BukkitRunnable() {
                int t;
                boolean hit;

                @Override
                public void run() {
                    t++;
                    if (!s.isValid() || !target.isValid() || target.getWorld() != s.getWorld()) {
                        s.removeScoreboardTag("pyundle_leaping");
                        cancel();
                        return;
                    }
                    // face the target every tick in the air: it used to turn and land back first
                    Vector to = target.getLocation().toVector().subtract(s.getLocation().toVector()).setY(0);
                    face(s, to);
                    s.lookAt(target);
                    if (t == 1 && to.lengthSquared() > 1e-4) {
                        // the take-off tick still has ground friction and loses about a fifth of the speed: set it
                        // again so the rest of the flight (about 8.9x with air drag) lands half a block past the target
                        Vector fly = s.getVelocity();
                        Vector flat = to.clone().normalize().multiply(Math.min(1.25, (to.length() + 0.5) / 8.9));
                        s.setVelocity(flat.setY(fly.getY()));
                    }
                    // the hit lands on contact, without waiting for the vanilla melee swing
                    if (!hit && s.getBoundingBox().expand(0.3).overlaps(target.getBoundingBox())) {
                        hit = true;
                        s.attack(target);
                    }
                    if ((t > 3 && s.isOnGround()) || t > 40) {
                        if (!hit && s.getLocation().distanceSquared(target.getLocation()) < 2.2 * 2.2) {
                            s.attack(target);
                        }
                        s.removeScoreboardTag("pyundle_leaping");
                        // the gap after landing, still looking at its target
                        hold(s, 10);
                        face(s, to);
                        cancel();
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
        }, 9L);
    }

    /** Keeps a mob in place without turning its AI off (heavy slowness, no particles or icon). */
    private static void hold(Mob m, int ticks) {
        m.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 9, false, false, false));
    }

    private static void face(Mob m, Vector flat) {
        if (flat.lengthSquared() < 1e-4) {
            return;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-flat.getX(), flat.getZ()));
        m.setRotation(yaw, 0);
        m.setBodyYaw(yaw);
    }

    /** Flies low: never more than 1.5 blocks over its target's feet, so it is easy to reach with a sword. */
    private void lowFlight(Blaze b) {
        if (b.getTarget() instanceof LivingEntity t && b.getY() > t.getY() + 1.5) {
            Vector v = b.getVelocity();
            b.setVelocity(v.setY(Math.min(v.getY(), -0.12)));
        }
    }

    /** 2.2x as fast in water, 20% slower on land. */
    private void deep(Drowned d) {
        mul(d, Attribute.MOVEMENT_SPEED, d.isInWater() ? 2.2 : 0.8);
    }

    /**
     * The tell: vanilla zombies already raise both arms before a hit (the puff over the head was taken out: it looked
     * like smoke, owner 2026-12-21). Blocked while chasing (still for over a second), it breaks a block in its way that
     * a player placed in the last minute, soft blocks only (dirt to planks and glass), 1.3-4 s with cracks, and the
     * block drops. With no path at all it gets out on its own (BerserkerAi).
     */
    private void berserker(Zombie z) {
        UUID id = z.getUniqueId();
        AttributeInstance size = z.getAttribute(Attribute.SCALE);
        if (size != null && size.getBaseValue() > 1.0) {
            // ones made at 1.1 before 2026-12-21
            size.setBaseValue(1.0);
        }
        LivingEntity t = z.getTarget();
        if (TEST_ANY_TARGET && tick % 40 == 0) {
            plugin.getLogger().info("[elite-ai] berserker target=" + t);
        }
        if (t == null && TEST_ANY_TARGET) {
            for (Entity n : z.getNearbyEntities(24, 12, 24)) {
                if (n instanceof org.bukkit.entity.Villager v) {
                    z.setTarget(v);
                    t = v;
                    break;
                }
            }
        }
        if (!(t instanceof Player) && !(TEST_ANY_TARGET && t != null) || t.getWorld() != z.getWorld()) {
            stillSince.remove(id);
            ai.forget(id);
            return;
        }
        Location here = z.getLocation();
        keepAttacking(z, t.getLocation().distanceSquared(here) < STAY_RANGE * STAY_RANGE && z.hasLineOfSight(t));
        Location before = lastSpot.put(id, here);
        if (before == null || before.getWorld() != here.getWorld() || before.distanceSquared(here) > 0.04
            || t.getLocation().distanceSquared(here) < 4) {
            stillSince.put(id, tick);
        }
        if (breakingBy(id)) {
            return;
        }
        long still = tick - stillSince.getOrDefault(id, tick);
        Boolean griefing = z.getWorld().getGameRuleValue(org.bukkit.GameRules.MOB_GRIEFING);
        boolean mayGrief = !Boolean.FALSE.equals(griefing) && !nearSpawn(here);
        if (still >= 20 && mayGrief && breakPlaced(z, here, t)) {
            return;
        }
        ai.step(z, t, tick, still, mayGrief);
    }

    private boolean breakPlaced(Zombie z, Location here, LivingEntity t) {
        Vector dir = t.getLocation().toVector().subtract(here.toVector()).setY(0);
        if (dir.lengthSquared() < 1e-4) {
            return false;
        }
        Location front = here.clone().add(dir.normalize().multiply(0.9));
        for (int dy = 0; dy <= 2; dy++) {
            org.bukkit.block.Block b = front.clone().add(0, dy, 0).getBlock();
            Location key = b.getLocation();
            Long when = placed.get(key);
            float hard = b.getType().getHardness();
            if (when == null || tick - when > 1200 || b.getType().isAir() || hard < 0 || hard > 2.0f
                || breaking.containsKey(key)) {
                continue;
            }
            // 1.3-4 s (owner 2026-12-21: 1.5x faster than 2-6 s)
            long length = Math.round((40 + 80 * Math.min(1, hard / 2.0)) / 1.5);
            breaking.put(key, new Breaking(z.getUniqueId(), tick, length, ThreadLocalRandom.current().nextInt(), z.getLocation().toVector()));
            return true;
        }
        return false;
    }

    private boolean breakingBy(UUID zombie) {
        for (Breaking b : breaking.values()) {
            if (b.zombie().equals(zombie)) {
                return true;
            }
        }
        return false;
    }

    private static boolean nearSpawn(Location l) {
        Location spawn = l.getWorld().getSpawnLocation();
        int r = Bukkit.getSpawnRadius();
        return l.getWorld().getEnvironment() == World.Environment.NORMAL && r > 0
            && Math.abs(l.getBlockX() - spawn.getBlockX()) <= r && Math.abs(l.getBlockZ() - spawn.getBlockZ()) <= r;
    }

    private void breakTick() {
        var it = breaking.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            Location at = e.getKey();
            Breaking b = e.getValue();
            Entity z = Bukkit.getEntity(b.zombie());
            // stops the moment it walks off, loses its target or the block goes (it used to keep cracking while
            // the zombie wandered within 4 blocks)
            boolean gone = !(z instanceof Zombie zz) || !zz.isValid() || zz.getTarget() == null
                || zz.getLocation().toVector().distanceSquared(b.from()) > 1.5 * 1.5
                || zz.getLocation().distanceSquared(at.clone().add(0.5, 0, 0.5)) > 16
                || at.getBlock().getType().isAir();
            float progress = gone ? 0 : Math.min(1f, (tick - b.start()) / (float) b.length());
            for (Player p : at.getWorld().getPlayers()) {
                if (p.getLocation().distanceSquared(at) < 32 * 32) {
                    p.sendBlockDamage(at, gone ? 0 : progress, b.id());
                }
            }
            if (gone) {
                it.remove();
                continue;
            }
            org.bukkit.block.Block block = at.getBlock();
            var g = block.getBlockData().getSoundGroup();
            boolean door = Tag.WOODEN_DOORS.isTagged(block.getType()) || Tag.WOODEN_TRAPDOORS.isTagged(block.getType());
            Location mid = at.clone().add(0.5, 0.5, 0.5);
            if (door) {
                // the vanilla zombie door bangs
                if ((tick - b.start()) % 10 == 0) {
                    at.getWorld().playSound(mid, Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, 0.8f, 0.9f);
                }
            } else if ((tick - b.start()) % 4 == 0) {
                // the block's own mining sound, as quiet as a player's (owner 2026-12-22: the door bang was too loud)
                at.getWorld().playSound(mid, g.getHitSound(), (g.getVolume() + 1) / 8f, g.getPitch() * 0.5f);
            }
            if (progress >= 1f) {
                if (door) {
                    at.getWorld().playSound(mid, Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, 1f, 1f);
                }
                // the block's own break sound and bits, played here: breakNaturally's effect gave no sound
                at.getWorld().playSound(mid, g.getBreakSound(), (g.getVolume() + 1) / 2f, g.getPitch() * 0.8f);
                at.getWorld().spawnParticle(Particle.BLOCK, mid, 30, 0.25, 0.25, 0.25, 0, block.getBlockData());
                if (ai.takeTemp(at)) {
                    // its own dirt drops nothing
                    block.setType(Material.AIR);
                } else {
                    block.breakNaturally();
                }
                placed.remove(at);
                it.remove();
            }
        }
    }

    // ---- seal materials made with the old tooltip (before 2026-12-22) ----

    private static void freshen(org.bukkit.inventory.Inventory inv) {
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack f = EliteItems.fresh(inv.getItem(i));
            if (f != null) {
                inv.setItem(i, f);
            }
        }
    }

    @EventHandler
    public void onJoinFreshen(org.bukkit.event.player.PlayerJoinEvent event) {
        freshen(event.getPlayer().getInventory());
    }

    @EventHandler(ignoreCancelled = true)
    public void onOpenFreshen(org.bukkit.event.inventory.InventoryOpenEvent event) {
        freshen(event.getInventory());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickupFreshen(org.bukkit.event.entity.EntityPickupItemEvent event) {
        ItemStack f = EliteItems.fresh(event.getItem().getItemStack());
        if (f != null) {
            event.getItem().setItemStack(f);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(org.bukkit.event.block.BlockPlaceEvent event) {
        placed.put(event.getBlockPlaced().getLocation(), tick);
    }

    /** 8-16 blocks: one closer than 8 backs off. */
    private void keepRange(Skeleton s) {
        if (!(s.getTarget() instanceof Player p) || tick % 10 != 0) {
            return;
        }
        Vector away = s.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
        double d = away.length();
        if (d < 8 && d > 0.01) {
            Location to = s.getLocation().add(away.normalize().multiply(6));
            s.getPathfinder().moveTo(to, 1.25);
        }
    }

    /** Shoots about 1.3x less often: some draws are dropped. */
    @EventHandler(ignoreCancelled = true)
    public void onShoot(org.bukkit.event.entity.EntityShootBowEvent event) {
        if (!MARKSMAN.equals(kind(event.getEntity()))) {
            return;
        }
        if (ThreadLocalRandom.current().nextDouble() < SKIP_SHOT) {
            event.setCancelled(true);
            return;
        }
        if (!(event.getEntity() instanceof Skeleton s) || !(s.getTarget() instanceof LivingEntity t)
            || !(event.getProjectile() instanceof org.bukkit.entity.AbstractArrow arrow)) {
            return;
        }
        // vanilla shoots at 1.6 and lifts by 0.2 x distance, which falls short well before 37 blocks; past 16
        // blocks the arrow flies faster (up to 3.0, a full player bow) and is aimed over the drop. Arrow damage
        // grows with speed, so the base damage is cut by the same ratio: a hit lands as hard as a vanilla one.
        Vector from = arrow.getLocation().toVector();
        Vector to = t.getLocation().toVector().add(new Vector(0, t.getHeight() * 0.33, 0));
        Vector d = to.clone().subtract(from);
        double flat = Math.hypot(d.getX(), d.getZ());
        if (flat <= 16) {
            return;
        }
        double speed = Math.min(3.0, flat * 0.1);
        // ticks in the air with 1% drag a tick, then the drop under 0.05 gravity over those ticks
        double ticks = Math.log(1 - flat * 0.01 / speed) / Math.log(0.99);
        if (Double.isNaN(ticks)) {
            ticks = flat / speed * 1.2;
        }
        double drop = 0.05 * ticks * ticks / 2 * 0.9;
        Vector aim = new Vector(d.getX(), d.getY() + drop, d.getZ()).normalize();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        aim.add(new Vector(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).multiply(0.008)).normalize();
        double was = arrow.getVelocity().length();
        arrow.setVelocity(aim.multiply(speed));
        if (was > 0) {
            arrow.setDamage(arrow.getDamage() * was / speed);
        }
    }

    // ---- hits ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        String kind = kind(damager);
        // elites do nothing to each other (owner 2026-12-23): a stray arrow or blast made them fight
        Entity from = damager instanceof Projectile shot && shot.getShooter() instanceof Entity shooter ? shooter : damager;
        if (kind(from) != null && kind(event.getEntity()) != null) {
            event.setCancelled(true);
            return;
        }
        if (BERSERKER.equals(kind)) {
            // a hit every 1.5 s (owner 2026-12-23; vanilla 1 s)
            long last = lastHit.getOrDefault(damager.getUniqueId(), -100L);
            if (tick - last < HIT_GAP - 1) {
                event.setCancelled(true);
                return;
            }
            lastHit.put(damager.getUniqueId(), tick);
            if (damager instanceof Zombie z) {
                nextSwing(z);
            }
        } else if (BLAST.equals(kind)) {
            // the bigger blast reaches further; at the same distance it hits at most about 1.2x a vanilla creeper
            event.setDamage(event.getDamage() * 0.72);
        } else if (MARKSMAN.equals(kind(from)) && damager instanceof org.bukkit.entity.AbstractArrow) {
            event.setDamage(event.getDamage() * ARROW_DAMAGE);
        } else if (FRENZY.equals(kind(from)) && damager instanceof SmallFireball) {
            event.setDamage(event.getDamage() * FIREBALL_DAMAGE);
        } else if (LEAPER.equals(kind) && damager.getScoreboardTags().contains("pyundle_leaping")
            && event.getEntity() instanceof Player p) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20, 1));
        }
        // how much of an elite's health players took
        if (kind(event.getEntity()) != null) {
            Player by = damager instanceof Player p ? p
                : damager instanceof Projectile pr && pr.getShooter() instanceof Player p2 ? p2 : null;
            if (by != null) {
                playerDamage.merge(event.getEntity().getUniqueId(), event.getFinalDamage(), Double::sum);
            }
        }
    }

    /** How much harder the marksman's arrow and the frenzied blaze's fireball hit than vanilla (owner 2026-12-23). */
    private static final double ARROW_DAMAGE = 1.2;
    private static final double FIREBALL_DAMAGE = 1.5;

    /** The frenzied blaze fires five instead of three: the first two shots get a twin a moment later. */
    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof SmallFireball ball) || !(ball.getShooter() instanceof Blaze blaze)
            || !FRENZY.equals(kind(blaze)) || ball.getScoreboardTags().contains("pyundle_twin")) {
            return;
        }
        Vector dir = ball.getVelocity();
        // a volley is three shots; after it the rest is 1.3x: the blaze loses its target for 1.5 s when it
        // would start the next one
        int shot = volley.merge(blaze.getUniqueId(), 1, Integer::sum);
        if (BLAZE_REST && shot >= 3) {
            volley.remove(blaze.getUniqueId());
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (blaze.isValid() && blaze.getTarget() instanceof LivingEntity target) {
                    blaze.setTarget(null);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (blaze.isValid() && target.isValid()) {
                            blaze.setTarget(target);
                        }
                    }, 30L);
                }
            }, 85L);
        }
        // shots of a volley closer together (owner 2026-12-23): vanilla waits 6 ticks for the next one
        Bukkit.getScheduler().runTaskLater(plugin, () -> hurryVolley(blaze), 1L);
        // shorter rest between volleys (owner 2026-12-21: cooldown -25%): after the third shot vanilla rests 100
        // ticks and charges 60 before the next shot; take 40 off the rest so 8 s between volleys becomes 6 s
        Bukkit.getScheduler().runTaskLater(plugin, () -> shortenBlazeRest(blaze), 7L);
        if (lastShot(blaze)) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!blaze.isValid()) {
                return;
            }
            Vector spread = dir.clone().add(new Vector(ThreadLocalRandom.current().nextGaussian() * 0.05, 0,
                ThreadLocalRandom.current().nextGaussian() * 0.05));
            blaze.launchProjectile(SmallFireball.class, spread, f -> f.addScoreboardTag("pyundle_twin"));
        }, VOLLEY_GAP / 2);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPower(CreeperPowerEvent event) {
        if (kind(event.getEntity()) != null) {
            event.setCancelled(true);
        }
    }

    // ---- client look (#36 plan 2.4): the client mod swaps the texture of mobs on this list ----

    @EventHandler
    public void onTrack(io.papermc.paper.event.player.PlayerTrackEntityEvent event) {
        String kind = kind(event.getEntity());
        if (kind != null) {
            sendLook(event.getPlayer(), event.getEntity(), kind);
        }
    }

    @EventHandler
    public void onUntrack(io.papermc.paper.event.player.PlayerUntrackEntityEvent event) {
        if (kind(event.getEntity()) != null) {
            sendLook(event.getPlayer(), event.getEntity(), "");
        }
    }

    /** {"t":"elite","id":entity id,"k":kind} ("" when it leaves view or stops being an elite). */
    private void sendLook(Player p, Entity e, String kind) {
        if (!(plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit) || kit.getMenuChannel() == null) {
            return;
        }
        com.google.gson.JsonObject m = new com.google.gson.JsonObject();
        m.addProperty("t", "elite");
        m.addProperty("id", e.getEntityId());
        m.addProperty("k", kind);
        kit.getMenuChannel().sendRaw(p, m);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (kind(event.getEntity()) == null) {
            return;
        }
        for (Entity e : event.getTransformedEntities()) {
            e.getPersistentDataContainer().remove(kindKey);
            e.removeScoreboardTag(OreEffects.ELITE_TAG);
            if (e instanceof LivingEntity le) {
                set(le, Attribute.SCALE, 1);
                for (Attribute a : List.of(Attribute.MOVEMENT_SPEED, Attribute.ATTACK_DAMAGE)) {
                    AttributeInstance inst = le.getAttribute(a);
                    if (inst != null) {
                        inst.removeModifier(modKey);
                    }
                }
            }
        }
    }

    /** No name tags or leads on elites. */
    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (kind(event.getRightClicked()) == null) {
            return;
        }
        Material m = event.getPlayer().getInventory().getItem(event.getHand()).getType();
        if (m == Material.NAME_TAG || m == Material.LEAD) {
            event.setCancelled(true);
        }
    }

    // ---- rewards ----

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity e = event.getEntity();
        String kind = kind(e);
        Double dealt = playerDamage.remove(e.getUniqueId());
        lastHit.remove(e.getUniqueId());
        volley.remove(e.getUniqueId());
        lastSpot.remove(e.getUniqueId());
        stillSince.remove(e.getUniqueId());
        ai.forget(e.getUniqueId());
        sight.forget(e.getUniqueId());
        nextMove.remove(e.getUniqueId());
        if (kind == null || e.getKiller() == null) {
            return;
        }
        AttributeInstance max = e.getAttribute(Attribute.MAX_HEALTH);
        if (dealt == null || max == null || dealt < max.getValue() * 0.5) {
            return;
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        List<ItemStack> extra = new ArrayList<>();
        for (ItemStack d : event.getDrops()) {
            if (d.getType() != Material.TRIDENT && OreItems.id(d) == null) {
                extra.add(d.clone());
            }
        }
        event.getDrops().addAll(extra);
        event.setDroppedExp(event.getDroppedExp() * 3);
        if (r.nextDouble() < 0.3) {
            event.getDrops().add(EliteItems.create(material(kind), 1));
        }
        if (r.nextDouble() < 0.05) {
            event.getDrops().add(bonus(r));
        }
    }

    private static final int BLAZE_REST_CUT = 40;
    /** Ticks between the blaze's own shots in a volley (vanilla 6); the twins fly halfway between. */
    private static final int VOLLEY_GAP = 4;
    /** The marksman's bow range: vanilla 15 blocks x2.5. */
    private static final float MARKSMAN_RANGE = 37.5f;
    private boolean goalsBroken;
    private java.lang.reflect.Field goalSelectorField;
    private java.lang.reflect.Field attackStays;
    private java.lang.reflect.Field swingTimer;
    /** Ticks between two hits of the berserker. */
    private static final int HIT_GAP = 30;
    /** Blocks within which a berserker that sees its target does not break off its attack. */
    private static final double STAY_RANGE = 4;

    /**
     * A vanilla goal object of this mob whose class name ends with the suffix, or null. Goals have no API for their
     * timers and ranges, so they are reached by reflection on the Mojang-mapped server; on the first failure this
     * logs once and turns itself off (the mob then plays vanilla).
     */
    private Object vanillaGoal(Mob mob, String suffix) {
        if (goalsBroken || !mob.isValid()) {
            return null;
        }
        try {
            Object handle = mob.getClass().getMethod("getHandle").invoke(mob);
            if (goalSelectorField == null) {
                for (Class<?> c = handle.getClass(); c != null && goalSelectorField == null; c = c.getSuperclass()) {
                    try {
                        goalSelectorField = c.getDeclaredField("goalSelector");
                    } catch (NoSuchFieldException ignored) {
                        // keep walking up
                    }
                }
                if (goalSelectorField == null) {
                    throw new NoSuchFieldException("goalSelector");
                }
                goalSelectorField.setAccessible(true);
            }
            Object selector = goalSelectorField.get(handle);
            for (Object wrapped : (Iterable<?>) selector.getClass().getMethod("getAvailableGoals").invoke(selector)) {
                Object goal = wrapped.getClass().getMethod("getGoal").invoke(wrapped);
                if (goal.getClass().getName().endsWith(suffix)) {
                    return goal;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            goalsBroken = true;
            plugin.getLogger().warning("elite goal tuning off: " + ex);
        }
        return null;
    }

    private java.lang.reflect.Field goalField(Object goal, String name) throws NoSuchFieldException {
        java.lang.reflect.Field f = goal.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    /** Whether the blaze is firing the third and last shot of its volley (vanilla counts 1 = charge, 2-4 = shots). */
    private boolean lastShot(Blaze blaze) {
        Object goal = vanillaGoal(blaze, "BlazeAttackGoal");
        if (goal == null) {
            return false;
        }
        try {
            return goalField(goal, "attackStep").getInt(goal) >= 4;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            goalsBroken = true;
            plugin.getLogger().warning("elite goal tuning off: " + ex);
            return false;
        }
    }

    /** One tick after a shot of a volley: the next one comes VOLLEY_GAP ticks after it. */
    private void hurryVolley(Blaze blaze) {
        Object goal = vanillaGoal(blaze, "BlazeAttackGoal");
        if (goal == null) {
            return;
        }
        try {
            java.lang.reflect.Field time = goalField(goal, "attackTime");
            int step = goalField(goal, "attackStep").getInt(goal);
            if (step >= 2 && step <= 4 && time.getInt(goal) > VOLLEY_GAP) {
                time.setInt(goal, VOLLEY_GAP);
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            goalsBroken = true;
            plugin.getLogger().warning("elite goal tuning off: " + ex);
        }
    }

    /** Cuts the vanilla blaze's rest right after a volley (step back to 0 with most of the 100-tick rest left). */
    private void shortenBlazeRest(Blaze blaze) {
        Object goal = vanillaGoal(blaze, "BlazeAttackGoal");
        if (goal == null) {
            return;
        }
        try {
            java.lang.reflect.Field step = goalField(goal, "attackStep");
            java.lang.reflect.Field time = goalField(goal, "attackTime");
            int t = time.getInt(goal);
            if (step.getInt(goal) == 0 && t > 100 - BLAZE_REST_CUT) {
                time.setInt(goal, Math.max(1, t - BLAZE_REST_CUT));
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            goalsBroken = true;
            plugin.getLogger().warning("elite goal tuning off: " + ex);
        }
    }

    /**
     * Close to its target and seeing it, the berserker stays in its attack (owner 2026-12-23: it wandered off between
     * hits). Vanilla ends a zombie's attack as soon as its path is walked, and at 1.5x speed it gets to the player's
     * spot before the next path, then stood or strolled off for a second or two. Further away vanilla's rule stays, so
     * digging, climbing and bridging (BerserkerAi) keep the walk to themselves.
     */
    private void keepAttacking(Zombie z, boolean close) {
        Object goal = vanillaGoal(z, "ZombieAttackGoal");
        if (goal == null) {
            return;
        }
        try {
            if (attackStays == null) {
                attackStays = goal.getClass().getSuperclass().getDeclaredField("followingTargetEvenIfNotSeen");
                attackStays.setAccessible(true);
            }
            if (attackStays.getBoolean(goal) != close) {
                attackStays.setBoolean(goal, close);
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            goalsBroken = true;
            plugin.getLogger().warning("elite goal tuning off: " + ex);
        }
    }

    /**
     * The berserker's next swing comes when its next hit may land. Vanilla swings every 20 ticks, so with a hit allowed
     * less often than that every second swing was empty and it really hit every 40.
     */
    private void nextSwing(Zombie z) {
        Object goal = vanillaGoal(z, "ZombieAttackGoal");
        if (goal == null) {
            return;
        }
        try {
            if (swingTimer == null) {
                swingTimer = goal.getClass().getSuperclass().getDeclaredField("ticksUntilNextAttack");
                swingTimer.setAccessible(true);
            }
            swingTimer.setInt(goal, HIT_GAP);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            goalsBroken = true;
            plugin.getLogger().warning("elite goal tuning off: " + ex);
        }
    }

    /** Widens the skeleton bow goal's range (a new goal object comes with every chunk load, so checked each pass). */
    private void widenBow(Skeleton s) {
        Object goal = vanillaGoal(s, "RangedBowAttackGoal");
        if (goal == null) {
            return;
        }
        try {
            java.lang.reflect.Field r = goalField(goal, "attackRadiusSqr");
            if (r.getFloat(goal) < MARKSMAN_RANGE * MARKSMAN_RANGE) {
                r.setFloat(goal, MARKSMAN_RANGE * MARKSMAN_RANGE);
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            goalsBroken = true;
            plugin.getLogger().warning("elite goal tuning off: " + ex);
        }
    }

    private static String material(String kind) {
        return switch (kind) {
            case BERSERKER -> EliteItems.ROTTEN_HEART;
            case BLAST -> EliteItems.UNSTABLE_GUNPOWDER;
            case MARKSMAN -> EliteItems.MARKSMAN_FEATHER;
            case LEAPER -> EliteItems.TOUGH_WEB;
            case DEEP -> EliteItems.DEEP_SCALE;
            default -> EliteItems.GLOWING_ROD;
        };
    }

    /**
     * 5%: diamond 1-2, a golden apple, emeralds 1-3, a nautilus shell, golden carrots 2-4 or an enchanted book below its
     * top level. Rare vanilla things rather than late-game ones (owner 2026-12-22: no adamantite, no xp bottles).
     */
    private static ItemStack bonus(ThreadLocalRandom r) {
        switch (r.nextInt(6)) {
            case 0 -> {
                return ItemStack.of(Material.DIAMOND, 1 + r.nextInt(2));
            }
            case 1 -> {
                return ItemStack.of(Material.GOLDEN_APPLE);
            }
            case 2 -> {
                return ItemStack.of(Material.EMERALD, 1 + r.nextInt(3));
            }
            case 3 -> {
                return ItemStack.of(Material.NAUTILUS_SHELL);
            }
            case 4 -> {
                return ItemStack.of(Material.GOLDEN_CARROT, 2 + r.nextInt(3));
            }
            default -> {
                List<Enchantment> all = new ArrayList<>();
                RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).forEach(all::add);
                all.removeIf(en -> en.getMaxLevel() < 2 || en.isCursed());
                Enchantment en = all.get(r.nextInt(all.size()));
                int level = 1 + r.nextInt(en.getMaxLevel() - 1);
                ItemStack book = ItemStack.of(Material.ENCHANTED_BOOK);
                book.editMeta(EnchantmentStorageMeta.class, m -> m.addStoredEnchant(en, level, true));
                return book;
            }
        }
    }

    public static List<String> kinds() {
        return List.of(BERSERKER, BLAST, MARKSMAN, LEAPER, DEEP, FRENZY);
    }

    public static EntityType type(String kind) {
        return switch (kind) {
            case BERSERKER -> EntityType.ZOMBIE;
            case BLAST -> EntityType.CREEPER;
            case MARKSMAN -> EntityType.SKELETON;
            case LEAPER -> EntityType.SPIDER;
            case DEEP -> EntityType.DROWNED;
            case FRENZY -> EntityType.BLAZE;
            default -> null;
        };
    }

    /** Admin test: spawn one at a location. */
    public LivingEntity spawn(Location at, String kind) {
        EntityType type = type(kind);
        if (type == null) {
            return null;
        }
        LivingEntity e = (LivingEntity) at.getWorld().spawnEntity(at, type, CreatureSpawnEvent.SpawnReason.COMMAND);
        make(e, kind);
        if (e instanceof Mob) {
            return e;
        }
        return e;
    }
}
