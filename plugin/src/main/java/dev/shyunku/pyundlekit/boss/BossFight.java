package dev.shyunku.pyundlekit.boss;

import com.destroystokyo.paper.entity.Pathfinder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.tracker.EntityTracker;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Husk;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/**
 * One running boss fight (#36.5): the boss entity and its model, virtual health that grows with the number of players,
 * the arena, the boss bar, who took part, the time limit, and how the fight ends. The pattern logic is the
 * {@link BossBrain}; the summon, rewards and events are in {@link BossService}.
 */
public final class BossFight {
    public static final String TAG = "pyundle_boss";
    /** Real health of the boss entity. The fight's health is virtual; the entity is healed back after every hit. */
    private static final double ENTITY_HEALTH = 1000;

    public enum End { KILLED, RESET, LEFT, SHUTDOWN }

    /** What one player has done in this fight. */
    public static final class Part {
        public final UUID id;
        public String name;
        public double damage;
        public int activeSeconds;
        public boolean contributor;
        /** Gave up in the arena: no reward, whatever they did before (owner 2026-12-23). */
        public boolean gaveUp;

        /** Gets a reward when the boss falls. */
        boolean rewarded() {
            return contributor && !gaveUp;
        }

        Part(UUID id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private final JavaPlugin plugin;
    private final BossService service;
    private final BossSettings settings;
    public final BossKind kind;
    public final UUID id = UUID.randomUUID();
    public final Location center;
    /** Who used the seal (gets it back on a reset), and the seal itself. */
    public final UUID summoner;
    public final ItemStack seal;
    /** The arena run this fight belongs to, or null for a fight out in the world (admin summon). */
    public final BossArena arena;

    private Husk entity;
    private EntityTracker tracker;
    private BossBrain brain;
    private final BossBar bar;
    private final Set<UUID> barViewers = new HashSet<>();
    private final Map<UUID, Part> parts = new LinkedHashMap<>();
    /** Players the health is scaled for. */
    private final Set<UUID> counted = new HashSet<>();
    private final Map<UUID, Integer> pullReady = new HashMap<>();
    private final List<long[]> chunkTickets = new ArrayList<>();
    private BukkitTask task;

    private final double baseHealth;
    private double maxHealth;
    private double health;
    private int ticks;
    private int lonelySeconds;
    private boolean scaled;
    private boolean enraged;
    private boolean ended;
    private int nextIdleSound;

    BossFight(JavaPlugin plugin, BossService service, BossKind kind, Location center, UUID summoner, ItemStack seal) {
        this(plugin, service, kind, center, summoner, seal, null);
    }

    BossFight(JavaPlugin plugin, BossService service, BossKind kind, Location center, UUID summoner, ItemStack seal,
              BossArena arena) {
        this.arena = arena;
        this.plugin = plugin;
        this.service = service;
        this.settings = service.settings();
        this.kind = kind;
        this.center = center.clone();
        this.summoner = summoner;
        this.seal = seal;
        this.baseHealth = settings.baseHealth(kind.id());
        this.maxHealth = baseHealth;
        this.health = baseHealth;
        this.bar = BossBar.bossBar(Component.text(kind.label()), 1f, kind.color(), BossBar.Overlay.NOTCHED_10);
    }

    // ---- start and end ----

    /** Spawns the boss. False when its model is missing (nothing is left behind then). */
    boolean start() {
        World world = center.getWorld();
        entity = world.spawn(center, Husk.class, h -> {
            h.addScoreboardTag(TAG);
            h.addScoreboardTag(BossHitBoxes.KIND_TAG + kind.id());
            h.setSilent(true);
            h.setVisualFire(net.kyori.adventure.util.TriState.FALSE);
            h.setPersistent(false);
            h.setRemoveWhenFarAway(false);
            h.setShouldBurnInDay(false);
            h.setAdult();
            h.setCanPickupItems(false);
            h.getEquipment().clear();
            setBase(h, Attribute.MAX_HEALTH, ENTITY_HEALTH);
            h.setHealth(ENTITY_HEALTH);
            setBase(h, Attribute.KNOCKBACK_RESISTANCE, 1.0);
            setBase(h, Attribute.FOLLOW_RANGE, 64);
            setBase(h, Attribute.ATTACK_DAMAGE, 0);
            setBase(h, Attribute.MOVEMENT_SPEED, attributeFor(kind.moveSpeed()));
        });
        Bukkit.getMobGoals().removeAllGoals(entity);
        tracker = BetterModel.model(kind.id()).map(r -> r.getOrCreate(BukkitAdapter.adapt(entity))).orElse(null);
        if (tracker == null) {
            plugin.getLogger().warning("[boss] BetterModel model not found: " + kind.id());
            entity.remove();
            return false;
        }
        int cx = center.getBlockX() >> 4;
        int cz = center.getBlockZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                world.addPluginChunkTicket(cx + dx, cz + dz, plugin);
                chunkTickets.add(new long[] {cx + dx, cz + dz});
            }
        }
        scaleFor(playersWithin(settings.countRadius));
        brain = kind.brain().apply(this);
        nextIdleSound = 20 * (8 + ThreadLocalRandom.current().nextInt(8));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        log("start at %d %d %d, health %.0f", center.getBlockX(), center.getBlockY(), center.getBlockZ(), maxHealth);
        return true;
    }

    /** Ends the fight once. The service hands out rewards (KILLED) or the seal (RESET, SHUTDOWN). */
    void end(End end) {
        if (ended) {
            if (end == End.SHUTDOWN && deathFinish != null) {
                // the server stops while the death animation plays: hand out the rewards now
                Runnable finish = deathFinish;
                deathFinish = null;
                finish.run();
            }
            return;
        }
        ended = true;
        log("end %s after %ds, health %.0f/%.0f", end, ticks / 20, health, maxHealth);
        if (task != null) {
            task.cancel();
        }
        if (brain != null) {
            brain.onEnd(end);
        }
        for (UUID viewer : barViewers) {
            Player p = Bukkit.getPlayer(viewer);
            if (p != null) {
                p.hideBossBar(bar);
            }
        }
        barViewers.clear();
        if (end == End.KILLED && entity != null && entity.isValid() && plugin.isEnabled() && tracker != null && !tracker.isClosed()) {
            // play the death animation, then particles, then the model goes away and the rewards come (#36)
            entity.setAI(false);
            entity.addScoreboardTag(BossHitBoxes.DEAD_TAG);
            for (String name : List.of("idle", "walk")) {
                tracker.stopAnimation(name);
            }
            tracker.animate("death", AnimationModifier.builder().type(AnimationIterator.Type.HOLD_ON_LAST).start(2).end(0).build());
            // the ender dragon's death roar while the body breaks up (#36)
            entity.getWorld().playSound(entity.getLocation(), org.bukkit.Sound.ENTITY_ENDER_DRAGON_DEATH, SoundCategory.HOSTILE, 2.0f, 1.0f);
            long length = Math.round(deathSeconds() * 20);
            int rayStart = (int) Math.max(1, length + 4 - RAY_TICKS);
            deathFinish = () -> {
                deathParticles(true);
                deathBlast();
                removeEntity();
                releaseChunks();
                service.onEnded(this, End.KILLED);
            };
            BukkitTask[] fx = new BukkitTask[1];
            int[] tick = {0};
            fx[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                tick[0]++;
                if (deathFinish == null) {
                    fx[0].cancel();
                    return;
                }
                if (tick[0] >= length + 4) {
                    fx[0].cancel();
                    Runnable finish = deathFinish;
                    deathFinish = null;
                    finish.run();
                    return;
                }
                if (tick[0] == rayStart) {
                    sendRays((int) (length + 4 - rayStart));
                }
                if (tick[0] >= rayStart) {
                    glowStep((tick[0] - rayStart) / (double) Math.max(1, length + 4 - rayStart));
                }
                if (tick[0] % 2 == 0 && tick[0] >= length * 0.6) {
                    deathParticles(false);
                }
            }, 1L, 1L);
            return;
        }
        removeEntity();
        releaseChunks();
        service.onEnded(this, end);
    }

    private void releaseChunks() {
        for (long[] c : chunkTickets) {
            center.getWorld().removePluginChunkTicket((int) c[0], (int) c[1], plugin);
        }
        chunkTickets.clear();
    }

    /** Set while the death animation plays: removes the model and hands out the rewards. */
    private Runnable deathFinish;

    private double deathSeconds() {
        return switch (kind.id()) {
            case "ember_lord" -> 3.2;
            case "void_hunter" -> 2.6;
            default -> 3.0;
        };
    }

    /** Wisps while the body goes still, a burst when it goes away. */
    /** How long the death rays grow before the model bursts (#36 plan 3). */
    private static final int RAY_TICKS = 50;

    /** Colour of this boss's death rays and burst. */
    private int rayColor() {
        return kind.mood();
    }

    private long lastBlocked;

    /** A hit during focus: nothing gets through; a clang and a few sparks say so. */
    private void blocked(Location at, Player hitter) {
        Location spot = at != null ? at : entity.getLocation().add(0, kind.hitHeight() * 0.6, 0)
            .add(hitter.getLocation().toVector().subtract(entity.getLocation().toVector()).setY(0).normalize().multiply(0.8));
        spot.getWorld().spawnParticle(org.bukkit.Particle.CRIT, spot, 8, 0.2, 0.2, 0.2, 0.15);
        long now = System.currentTimeMillis();
        if (settings.debug) {
            log("focus cut a hit by %s", hitter.getName());
        }
        if (now - lastBlocked >= 150) {
            lastBlocked = now;
            // softer now: focus cuts the damage (60%) instead of stopping it
            spot.getWorld().playSound(spot, "pyundlekit:boss.cm_focus_block", SoundCategory.HOSTILE, 0.45f,
                0.95f + ThreadLocalRandom.current().nextFloat() * 0.1f);
        }
    }

    /**
     * Client mod effects for everyone in the arena (#36 plan 3): attack areas on the ground, screen shake and the
     * narrowed view. See the client's BossFx for the message.
     */
    public void fx(com.google.gson.JsonObject message) {
        if (entity == null || !(plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit) || kit.getMenuChannel() == null) {
            return;
        }
        message.addProperty("t", "bossFx");
        fxCue(message);
        for (Player p : center.getWorld().getPlayers()) {
            if (horizontal(p.getLocation(), center) <= arenaRadius() + 40) {
                kit.getMenuChannel().sendRaw(p, message);
            }
        }
    }

    /** A client mod effect for one player only (the bleed icon). */
    public void fxTo(Player p, com.google.gson.JsonObject message) {
        if (!(plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit) || kit.getMenuChannel() == null) {
            return;
        }
        message.addProperty("t", "bossFx");
        kit.getMenuChannel().sendRaw(p, message);
    }

    private int lastTelegraph = -100;

    /** The shared sounds that go with an effect: an attack area, a big shake, the view narrowing. */
    private void fxCue(com.google.gson.JsonObject m) {
        String a = m.has("a") ? m.get("a").getAsString() : "";
        switch (a) {
            case "area" -> {
                if (m.has("kill") && m.get("kill").getAsBoolean()) {
                    cue("instakill_warn");
                } else if (ticks - lastTelegraph >= 10) {
                    // nine sweeps in a row get one warning, not nine
                    cue("telegraph");
                }
                lastTelegraph = ticks;
            }
            case "shake" -> {
                if (m.has("power") && m.get("power").getAsDouble() >= 0.6) {
                    cue("quake");
                }
            }
            case "vignette" -> {
                if (m.has("ticks") && m.get("ticks").getAsInt() > 0) {
                    cue("vision_close");
                }
            }
            default -> {
            }
        }
    }

    /** Players with the client mod draw rays out of the body (smaller than the dragon's). */
    private void sendRays(int ticks) {
        if (entity == null || !(plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit) || kit.getMenuChannel() == null) {
            return;
        }
        Location at = entity.getLocation().add(0, kind.hitHeight() * 0.55, 0);
        com.google.gson.JsonObject m = new com.google.gson.JsonObject();
        m.addProperty("t", "bossRays");
        m.addProperty("x", at.getX());
        m.addProperty("y", at.getY());
        m.addProperty("z", at.getZ());
        m.addProperty("color", rayColor());
        m.addProperty("size", kind.hitHeight() * 1.1);
        m.addProperty("ticks", ticks);
        for (Player p : at.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(at) <= 160 * 160) {
                kit.getMenuChannel().sendRaw(p, m);
            }
        }
    }

    /** The body lights up and turns the ray colour while the rays grow (0 to 1). */
    private void glowStep(double t) {
        if (tracker == null || tracker.isClosed()) {
            return;
        }
        int c = rayColor();
        double k = Math.min(1, t * 1.2);
        int r = (int) Math.round(255 + (((c >> 16) & 0xFF) - 255) * k);
        int g = (int) Math.round(255 + (((c >> 8) & 0xFF) - 255) * k);
        int b = (int) Math.round(255 + ((c & 0xFF) - 255) * k);
        tracker.update(kr.toxicity.model.api.tracker.TrackerUpdateAction.composite(
            kr.toxicity.model.api.tracker.TrackerUpdateAction.brightness(15, 15),
            kr.toxicity.model.api.tracker.TrackerUpdateAction.tint((r << 16) | (g << 8) | b)));
    }

    /** The model bursts: a harmless explosion and a ring of the ray colour. */
    private void deathBlast() {
        if (entity == null || !entity.isValid()) {
            return;
        }
        World world = entity.getWorld();
        Location mid = entity.getLocation().add(0, kind.hitHeight() * 0.5, 0);
        world.spawnParticle(org.bukkit.Particle.EXPLOSION_EMITTER, mid, 2, 0.5, 0.5, 0.5, 0);
        world.playSound(mid, org.bukkit.Sound.ENTITY_GENERIC_EXPLODE, org.bukkit.SoundCategory.HOSTILE, 3f, 0.7f);
        int c = rayColor();
        org.bukkit.Particle.DustOptions dust = new org.bukkit.Particle.DustOptions(org.bukkit.Color.fromRGB(c), 2.2f);
        world.spawnParticle(org.bukkit.Particle.DUST, mid, 160, kind.hitWidth() * 0.6, kind.hitHeight() * 0.4, kind.hitWidth() * 0.6, 0, dust);
        world.spawnParticle(org.bukkit.Particle.FLASH, mid, 1, 0, 0, 0, 0, org.bukkit.Color.fromRGB(c));
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48;
            Location ring = mid.clone().add(Math.cos(a) * 3, 0, Math.sin(a) * 3);
            world.spawnParticle(org.bukkit.Particle.DUST, ring, 2, 0.1, 0.1, 0.1, 0, dust);
        }
    }

    private void deathParticles(boolean burst) {
        if (entity == null || !entity.isValid()) {
            return;
        }
        World world = entity.getWorld();
        double w = kind.hitWidth() / 2;
        Location at = entity.getLocation().add(0, burst ? 0.6 : 0.4, 0);
        int n = burst ? 40 : 4;
        switch (kind.id()) {
            case "ember_lord" -> {
                world.spawnParticle(org.bukkit.Particle.LARGE_SMOKE, at, n, w * 0.6, 0.5, w * 0.6, 0.02);
                world.spawnParticle(org.bukkit.Particle.LAVA, at, burst ? 16 : 1, w * 0.5, 0.3, w * 0.5, 0);
                if (burst) {
                    world.spawnParticle(org.bukkit.Particle.FLAME, at, 30, w * 0.5, 0.4, w * 0.5, 0.04);
                }
            }
            case "void_hunter" -> {
                org.bukkit.Particle.DustOptions purple = new org.bukkit.Particle.DustOptions(org.bukkit.Color.fromRGB(150, 60, 220), 1.4f);
                Location mid = entity.getLocation().add(0, 1.0, 0);
                world.spawnParticle(org.bukkit.Particle.DUST, mid, burst ? 80 : 14, 0.5, 0.7, 0.5, 0, purple);
                world.spawnParticle(org.bukkit.Particle.REVERSE_PORTAL, mid, burst ? 60 : 8, 0.4, 0.6, 0.4, 0.05);
            }
            default -> {
                world.spawnParticle(org.bukkit.Particle.SOUL, at, burst ? 24 : 2, w, 0.3, w * 2, 0.02);
                world.spawnParticle(org.bukkit.Particle.SMOKE, at, n, w, 0.3, w * 2, 0.01);
            }
        }
    }

    private void removeEntity() {
        if (tracker != null && !tracker.isClosed()) {
            tracker.close();
        }
        if (entity != null) {
            entity.remove();
        }
    }

    // ---- every tick ----

    private static final int GRACE = 160;
    private static final int GRACE_AFTER_HIT = 60;
    /** The boss starts its patterns at this tick (see tick()). */
    private int graceUntil = GRACE;

    /** A test command wants a skill now: no waiting out the opening grace. */
    public void endGrace() {
        graceUntil = Math.min(graceUntil, ticks);
    }

    private void tick() {
        if (ended) {
            return;
        }
        if (entity == null || !entity.isValid() || entity.isDead()) {
            // chunk unloaded, difficulty set to peaceful, removed by a command: treat as a reset
            end(End.RESET);
            return;
        }
        ticks++;
        BossHitBoxes.douse(entity); // fire can reach the body through the model hit box, past the combust cancel
        // owner 2026-12-21: no attacks for the first 8 s, or from 3 s after someone first hits it
        if (ticks >= graceUntil) {
            brain.tick();
        }
        if (ended) {
            return;
        }
        if (ticks >= nextIdleSound) {
            if (!brain.busy()) {
                playSound("idle");
            }
            nextIdleSound = ticks + 20 * (8 + ThreadLocalRandom.current().nextInt(8));
        }
        if (ticks % 20 == 0) {
            second();
        }
    }

    private void second() {
        int seconds = ticks / 20;
        // back to the middle when pushed or lured out
        if (horizontal(entity.getLocation(), center) > arenaRadius()) {
            entity.getPathfinder().stopPathfinding();
            entity.teleport(center);
            heal(maxHealth * settings.returnHealShare);
            log("pulled back to the middle");
        }
        // presence (idle time does not count) and leaving
        boolean anyone = false;
        for (Player p : center.getWorld().getPlayers()) {
            if (!fighting(p)) {
                continue;
            }
            double d = horizontal(p.getLocation(), center);
            if (d <= settings.abandonRadius) {
                anyone = true;
            }
            if (d <= arenaRadius() && service.activeWithin(p, settings.idleSeconds)) {
                Part part = part(p);
                part.activeSeconds++;
                checkContributor(part);
            }
        }
        if (arena != null) {
            // the arena run keeps its own time limit and wipe check
            updateBar();
            return;
        }
        lonelySeconds = anyone ? 0 : lonelySeconds + 1;
        if (lonelySeconds >= settings.abandonSeconds) {
            broadcast(Component.text(kind.subject() + " 주변에 아무도 없어 사라졌습니다. 인장은 소환한 사람에게 돌아갑니다.", NamedTextColor.GRAY));
            end(End.RESET);
            return;
        }
        // health is set for the players here 20 s after the summon
        if (!scaled && ticks >= settings.countAfterTicks) {
            scaled = true;
            scaleFor(playersWithin(settings.countRadius));
        }
        if (!enraged && seconds >= settings.enrageSeconds) {
            enraged = true;
            AttributeInstance speed = entity.getAttribute(Attribute.MOVEMENT_SPEED);
            if (speed != null) {
                speed.setBaseValue(attributeFor(kind.moveSpeed()) * settings.enrageSpeed);
            }
        }
        if (seconds >= settings.leaveSeconds) {
            broadcast(Component.text(kind.subject() + " 지쳐 떠났습니다. 인장은 돌아오지 않습니다.", NamedTextColor.GRAY));
            end(End.LEFT);
            return;
        }
        updateBar();
    }

    // ---- health ----

    /** Max health for these players: base x (1 + perPlayer x (n - 1)); current health keeps its share. */
    private void scaleFor(List<Player> players) {
        for (Player p : players) {
            counted.add(p.getUniqueId());
        }
        double next = baseHealth * (1 + settings.perPlayer * (Math.max(1, counted.size()) - 1));
        if (next > maxHealth) {
            health = health * next / maxHealth;
            maxHealth = next;
            log("health for %d players: %.0f/%.0f", counted.size(), health, maxHealth);
        }
        updateBar();
    }

    private void checkContributor(Part part) {
        if (part.contributor) {
            return;
        }
        if (part.damage >= maxHealth * settings.contributeDamageShare || part.activeSeconds >= settings.contributeSeconds) {
            part.contributor = true;
            log("%s takes part", part.name);
            // someone new joined after the count: more health, same share left
            if (scaled && !counted.contains(part.id)) {
                Player p = Bukkit.getPlayer(part.id);
                if (p != null) {
                    scaleFor(List.of(p));
                }
            }
        }
    }

    public void heal(double amount) {
        health = Math.min(maxHealth, health + amount);
        updateBar();
    }

    /**
     * The shared damage rules (docs/tasks/0036.md 3.1): immunities, explosions x0.3, ranged x0.7, mobs x0.5,
     * out-of-reach players x0.25 and pulled down, a cap of 2% per hit. The entity itself is healed back; the fight
     * loses the result. Runs at HIGHEST, after the Astrite bonus (HIGH).
     */
    void onDamage(EntityDamageEvent event) {
        if (ended) {
            event.setCancelled(true);
            return;
        }
        if (BossService.IMMUNE.contains(event.getCause())) {
            event.setCancelled(true);
            return;
        }
        if (event instanceof EntityDamageByEntityEvent first) {
            Entity damager = first.getDamager();
            Player hitter = damager instanceof Player p ? p
                : damager instanceof Projectile pr && !BossService.isHarmlessProjectile(pr) && pr.getShooter() instanceof Player s ? s : null;
            if (hitter != null) {
                boolean shot = damager instanceof Projectile || pistolShot(event);
                brain.onAnyHit(hitter, damager instanceof Projectile pr ? pr.getLocation() : null, shot);
                if (brain.focusing()) {
                    blocked(damager instanceof Projectile pr ? pr.getLocation() : null, hitter);
                }
            }
        }
        if (brain.invulnerable()) {
            event.setCancelled(true);
            return;
        }
        double amount = event.getDamage();
        Player attacker = null;
        boolean ranged = false;
        if (event instanceof EntityDamageByEntityEvent by) {
            Entity damager = by.getDamager();
            if (damager instanceof Projectile projectile) {
                if (BossService.isHarmlessProjectile(projectile)) {
                    event.setCancelled(true);
                    return;
                }
                ranged = true;
                if (projectile.getShooter() instanceof Player shooter) {
                    attacker = shooter;
                }
            } else if (damager instanceof Player p) {
                attacker = p;
                ranged = pistolShot(event);
            } else if (damager instanceof LivingEntity) {
                amount *= settings.mobMultiplier;
            }
        }
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION || cause == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION) {
            amount *= settings.explosionMultiplier;
        }
        if (ranged) {
            amount *= arena != null ? 1 : settings.rangedMultiplier;
            if (attacker != null) {
                Location at = event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Projectile pr ? pr.getLocation() : null;
                brain.onRangedHit(attacker, at);
            }
        }
        if (brain.focusing()) {
            amount *= settings.focusTaken;
        }
        if (attacker != null) {
            Location at = event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Projectile pr ? pr.getLocation() : null;
            amount *= brain.damageMultiplier(attacker, at, ranged);
            if (amount <= 0) {
                // the brain takes nothing from this hit (the Void Hunter dodges shots)
                event.setCancelled(true);
                return;
            }
        }
        if (arena == null && attacker != null && unreachable(attacker)) {
            amount *= settings.unreachableMultiplier;
            pull(attacker);
        }
        amount = Math.min(amount, maxHealth * settings.hitCapShare);
        // several hits in one tick must not kill the real entity before it is healed back
        event.setDamage(Math.min(amount, Math.max(0, entity.getHealth() - 1)));
        // the model blinks red; the real entity gets its health back next tick
        tracker.damageTint();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (entity != null && entity.isValid()) {
                entity.setHealth(ENTITY_HEALTH);
            }
        });
        if (attacker != null) {
            Part part = part(attacker);
            part.damage += amount;
            checkContributor(part);
        }
        hurtSound();
        health -= amount;
        if (settings.debug) {
            log("hit %.1f (%s%s) -> %.0f/%.0f", amount, cause, attacker == null ? "" : " by " + attacker.getName(), health, maxHealth);
        }
        brain.onHurt(amount);
        if (ticks < graceUntil) {
            graceUntil = Math.min(graceUntil, ticks + GRACE_AFTER_HIT);
        }
        if (health <= 0) {
            health = 0;
            updateBar();
            playSound("death");
            end(End.KILLED);
        } else {
            updateBar();
        }
    }

    /** A pistol shot (#35): arrow damage dealt by the player itself, which the server reports as a melee attack. */
    private static boolean pistolShot(EntityDamageEvent event) {
        return event.getDamageSource().getDamageType() == DamageType.ARROW;
    }

    /** Too far away, or high above and the boss has no way up (docs 3.1). */
    private boolean unreachable(Player p) {
        Location at = p.getLocation();
        Location boss = entity.getLocation();
        if (horizontal(at, boss) > settings.unreachableDistance) {
            return true;
        }
        if (at.getY() - boss.getY() > settings.unreachableHeight) {
            Pathfinder.PathResult path = entity.getPathfinder().findPath(p);
            return path == null || !path.canReachFinalPoint();
        }
        return false;
    }

    /** Drags a player who hits from out of reach back toward the boss (every 10 s at most). */
    private void pull(Player p) {
        int ready = pullReady.getOrDefault(p.getUniqueId(), 0);
        if (ticks < ready) {
            return;
        }
        pullReady.put(p.getUniqueId(), ticks + settings.pullCooldownTicks);
        Vector toward = entity.getLocation().toVector().subtract(p.getLocation().toVector());
        toward.setY(0);
        if (toward.lengthSquared() > 1e-6) {
            toward.normalize().multiply(1.6);
        }
        p.setVelocity(toward.setY(0.35));
        log("pulled %s", p.getName());
    }

    // ---- what the brain uses ----

    public BossBrain brain() {
        return brain;
    }

    public Husk entity() {
        return entity;
    }

    public EntityTracker tracker() {
        return tracker;
    }

    public JavaPlugin plugin() {
        return plugin;
    }

    /** How many summoned mobs the boss may have out at once: minionsPerPlayer for each counted player. */
    public int minionCap() {
        return settings.minionsPerPlayer * Math.max(1, counted.size());
    }

    public int ticks() {
        return ticks;
    }

    /** Health now and at most, for the arena HUD. */
    public double health() {
        return health;
    }

    public double maxHealth() {
        return maxHealth;
    }

    public double healthShare() {
        return maxHealth <= 0 ? 0 : health / maxHealth;
    }

    public boolean enraged() {
        return enraged;
    }

    public double arenaRadius() {
        return arena != null ? settings.arenaRadius() : settings.arenaRadius;
    }

    public boolean ended() {
        return ended;
    }

    int seconds() {
        return ticks / 20;
    }

    /** Players who can be targeted: alive, survival or adventure, inside the arena. */
    public List<Player> targets() {
        List<Player> list = new ArrayList<>();
        for (Player p : center.getWorld().getPlayers()) {
            if (fighting(p) && !service.shielded(p) && horizontal(p.getLocation(), center) <= arenaRadius() + 4) {
                list.add(p);
            }
        }
        return list;
    }

    public Player nearestTarget() {
        Player best = null;
        double bestD = Double.MAX_VALUE;
        for (Player p : targets()) {
            double d = p.getLocation().distanceSquared(entity.getLocation());
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    /**
     * Ordinary hit: armor and Protection apply. Enrage adds 50%. The amounts in the brains are for Normal difficulty;
     * mob attacks are scaled by difficulty (Hard x1.5), so that is divided out here.
     */
    public void meleeHit(Player p, double amount) {
        double dealt = amount * (enraged ? settings.enrageDamage : 1);
        if (p.getWorld().getDifficulty() == org.bukkit.Difficulty.HARD) {
            dealt /= 1.5;
        }
        // each pattern hits a player once; the vanilla hurt cooldown would swallow a second hit in the same tick
        p.setNoDamageTicks(0);
        p.damage(dealt, DamageSource.builder(DamageType.MOB_ATTACK).withCausingEntity(entity).withDirectEntity(entity).build());
        log("hit %s melee %.1f -> health %.1f", p.getName(), dealt, p.getHealth());
    }

    /** Piercing hit: goes through armor and Protection (the sonic boom damage type). Enrage adds 50%. */
    public void pierceHit(Player p, double amount) {
        double dealt = amount * (enraged ? settings.enrageDamage : 1);
        if (p.getWorld().getDifficulty() == org.bukkit.Difficulty.HARD) {
            // sonic boom damage scales with difficulty always: hard would add 50% to every fixed number
            dealt /= 1.5;
        }
        p.setNoDamageTicks(0);
        p.damage(dealt, DamageSource.builder(DamageType.SONIC_BOOM).withCausingEntity(entity).withDirectEntity(entity).build());
        log("hit %s pierce %.1f -> health %.1f", p.getName(), dealt, p.getHealth());
    }

    /** Pattern cooldowns get shorter by this when enraged (not by the shared rules; brains may use it). */
    public double paceScale() {
        return enraged ? 0.75 : 1.0;
    }

    public boolean animate(String name, AnimationIterator.Type type, float speed) {
        return tracker.animate(name, AnimationModifier.builder().type(type).speed(speed).start(2).end(2).build());
    }

    public void stopAnimation(String name) {
        tracker.stopAnimation(name);
    }

    /** boss.&lt;prefix&gt;_&lt;name&gt;: the client picks one of its variants (1-4 files), pitch 0.9-1.1. */
    public void playSound(String name) {
        playSound(name, entity.getLocation(), 0.9f + ThreadLocalRandom.current().nextFloat() * 0.2f);
    }

    public void playSound(String name, Location at, float pitch) {
        playSound(name, at, pitch, 2.0f);
    }

    public void playSound(String name, Location at, float pitch, float volume) {
        at.getWorld().playSound(at, "pyundlekit:boss." + kind.sound() + "_" + name, SoundCategory.HOSTILE, volume, pitch);
    }

    /** Darkens a player's view for this long with the configured vanilla effect (0 = clear it now). */
    public void darken(Player p, int ticks) {
        org.bukkit.potion.PotionEffectType type = "darkness".equalsIgnoreCase(settings.visionEffect)
            ? org.bukkit.potion.PotionEffectType.DARKNESS : org.bukkit.potion.PotionEffectType.BLINDNESS;
        p.removePotionEffect(org.bukkit.potion.PotionEffectType.DARKNESS);
        p.removePotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS);
        if (ticks > 0) {
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(type, ticks, 0, false, false, true));
        }
    }

    /** A shared cue (boss.cm_&lt;name&gt;) for everyone in the arena, played where each of them stands. */
    public void cue(String name) {
        for (Player p : center.getWorld().getPlayers()) {
            if (horizontal(p.getLocation(), center) <= arenaRadius() + 40) {
                p.playSound(p.getLocation(), "pyundlekit:boss.cm_" + name, SoundCategory.HOSTILE, 1.0f, 1.0f);
            }
        }
    }

    private long lastHurtSound;

    private void hurtSound() {
        long now = System.currentTimeMillis();
        if (now - lastHurtSound >= 250) {
            lastHurtSound = now;
            playSound("hurt");
        }
    }

    public void log(String format, Object... args) {
        plugin.getLogger().info("[boss " + kind.id() + "] " + String.format(Locale.ROOT, format, args));
    }

    // ---- shared helpers ----

    public List<Part> parts() {
        return new ArrayList<>(parts.values());
    }

    /** A player gives up: nothing for them when the boss falls. */
    void giveUp(Player p) {
        part(p).gaveUp = true;
    }

    /** Who gets a reward: took part and did not give up. */
    public List<Part> contributors() {
        List<Part> list = new ArrayList<>();
        for (Part p : parts.values()) {
            if (p.rewarded()) {
                list.add(p);
            }
        }
        return list;
    }

    private Part part(Player p) {
        Part part = parts.computeIfAbsent(p.getUniqueId(), id -> new Part(id, p.getName()));
        part.name = p.getName();
        return part;
    }

    private List<Player> playersWithin(double radius) {
        List<Player> list = new ArrayList<>();
        for (Player p : center.getWorld().getPlayers()) {
            if (fighting(p) && horizontal(p.getLocation(), center) <= radius) {
                list.add(p);
            }
        }
        return list;
    }

    static boolean fighting(Player p) {
        return !p.isDead() && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE);
    }

    private void updateBar() {
        if (entity == null) {
            return;
        }
        String phase = brain == null ? null : brain.phase();
        int percent = (int) Math.ceil(healthShare() * 100);
        String left = arena == null ? null : arena.timeLeft();
        bar.name(Component.text(kind.label() + (phase == null ? "" : " · " + phase) + (enraged ? " · 격노" : "") + " · " + percent + "%"
            + (left == null ? "" : " · " + left)));
        bar.progress((float) Math.max(0, Math.min(1, healthShare())));
        Set<UUID> now = new HashSet<>();
        Location boss = entity.getLocation();
        for (Player p : boss.getWorld().getPlayers()) {
            // players with the client mod see the arena HUD's own bar instead
            boolean ownBar = arena != null && plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit
                && kit.getMenuChannel() != null && kit.getMenuChannel().hasMod(p);
            if (!ownBar && !p.isDead() && horizontal(p.getLocation(), boss) <= settings.barRadius) {
                now.add(p.getUniqueId());
                if (barViewers.add(p.getUniqueId())) {
                    p.showBossBar(bar);
                }
            }
        }
        for (UUID viewer : new ArrayList<>(barViewers)) {
            if (!now.contains(viewer)) {
                barViewers.remove(viewer);
                Player p = Bukkit.getPlayer(viewer);
                if (p != null) {
                    p.hideBossBar(bar);
                }
            }
        }
    }

    /** Message to everyone near the arena and everyone who took part. */
    public void broadcast(Component message) {
        Set<UUID> sent = new HashSet<>();
        for (Player p : center.getWorld().getPlayers()) {
            if (horizontal(p.getLocation(), center) <= settings.barRadius) {
                p.sendMessage(message);
                sent.add(p.getUniqueId());
            }
        }
        for (Part part : parts.values()) {
            Player p = Bukkit.getPlayer(part.id);
            if (p != null && sent.add(p.getUniqueId())) {
                p.sendMessage(message);
            }
        }
    }

    public String info() {
        return String.format(Locale.ROOT, "%s %d,%d,%d  %.0f/%.0f (%d%%)  %ds%s  인원 %d  참가 %d/%d",
            kind.label(), center.getBlockX(), center.getBlockY(), center.getBlockZ(), health, maxHealth,
            (int) Math.ceil(healthShare() * 100), ticks / 20, enraged ? " 격노" : "", counted.size(),
            contributors().size(), parts.size());
    }

    /** Admin: health as if this many players were counted (no later count). */
    void forcePlayers(int n) {
        scaled = true;
        double share = healthShare();
        maxHealth = baseHealth * (1 + settings.perPlayer * (n - 1));
        health = maxHealth * share;
        for (int i = counted.size(); i < n; i++) {
            counted.add(UUID.randomUUID());
        }
        updateBar();
    }

    /** Admin: set the remaining health share (0-1). */
    void setHealthShare(double share) {
        health = Math.max(1, maxHealth * Math.max(0, Math.min(1, share)));
        updateBar();
    }

    public static double horizontal(Location a, Location b) {
        if (a.getWorld() != b.getWorld()) {
            return Double.MAX_VALUE;
        }
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Movement-speed attribute for a ground speed in blocks/s (measured: about 43 blocks/s per 1.0). */
    static double attributeFor(double blocksPerSecond) {
        return blocksPerSecond / 43.17;
    }

    private static void setBase(LivingEntity e, Attribute attribute, double value) {
        AttributeInstance a = e.getAttribute(attribute);
        if (a != null) {
            a.setBaseValue(value);
        }
    }
}
