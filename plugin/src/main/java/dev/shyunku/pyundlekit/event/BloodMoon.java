package dev.shyunku.pyundlekit.event;

import dev.shyunku.pyundlekit.PyundleKitPlugin;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.SpawnCategory;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Blood moon (#39.4, owner 2026-12-20 / 12-22): some nights of the overworld, dusk to dawn. Elites are more common
 * (see {@link #eliteFactor}), twice as many monsters may be around and they spawn twice as fast (#66), hostile mobs hit harder and give more XP, and nobody can sleep. None before someone has
 * been to the Nether; then the chance starts at 4% and rises 2% with every night without one. A day with a meteor has
 * no blood moon, but the chance still rises. The red sky, the moon and the timer are drawn by the client mod.
 */
final class BloodMoon implements Listener {
    /** Set by the elite mobs when somebody first enters the Nether. */
    private static final NamespacedKey NETHER = new NamespacedKey(OreItems.NS, "elite_nether_seen");
    /** Set by them once elites really appear, which can be a few days later. */
    private static final NamespacedKey ELITES = new NamespacedKey(OreItems.NS, "elite_ready");
    private static final int FIGHT_TICKS = 200;

    private final PyundleKitPlugin plugin;
    private final EventService service;
    private final EventSettings settings;
    private final EventState state;
    /** When each player last fought (server tick), so the big title does not cover a fight. */
    private final Map<UUID, Integer> fought = new HashMap<>();
    /** Damage players did to hostile mobs this night. */
    private final Map<UUID, Double> dealt = new HashMap<>();
    /** While our own extra monsters appear, so that they do not bring more. */
    private boolean adding;

    BloodMoon(PyundleKitPlugin plugin, EventService service, EventSettings settings, EventState state) {
        this.plugin = plugin;
        this.service = service;
        this.settings = settings;
        this.state = state;
    }

    boolean active(World world) {
        return state.bloodActive && world.equals(service.world());
    }

    double eliteFactor(World world) {
        return active(world) ? settings.eliteFactor() : 1;
    }

    boolean unlocked() {
        return service.world().getPersistentDataContainer().has(NETHER);
    }

    /** After the saved state is loaded: a blood moon that was up when the server stopped goes on. */
    void enable() {
        crowd(state.bloodActive);
    }

    void disable() {
        crowd(false);
    }

    /** Raises how many monsters may be around each player tonight, or puts the usual limit back (#66). */
    private void crowd(boolean on) {
        World world = service.world();
        world.setSpawnLimit(SpawnCategory.MONSTER, -1); // back to the server's own setting
        int usual = world.getSpawnLimit(SpawnCategory.MONSTER);
        int now = on ? EventRules.spawnLimit(usual, settings.limitFactor()) : usual;
        if (now != usual) {
            world.setSpawnLimit(SpawnCategory.MONSTER, now);
            plugin.getLogger().info("blood moon: monster limit " + usual + " -> " + now);
        }
    }

    /** Every second: draws the night at dusk, and ends a blood moon at dawn. */
    void second() {
        World world = service.world();
        long now = world.getFullTime();
        if (state.bloodActive) {
            if (!EventRules.night(now)) {
                stop(true);
                return;
            }
            for (Player p : world.getPlayers()) {
                // nobody can sleep tonight, so the night does not count towards phantoms
                p.setStatistic(Statistic.TIME_SINCE_REST, Math.max(0, p.getStatistic(Statistic.TIME_SINCE_REST) - 20));
            }
            return;
        }
        long day = EventRules.day(now);
        if (!settings.bloodMoon() || state.bloodDay == day || !EventRules.rollTime(now) || !unlocked() || service.awake().isEmpty()) {
            return;
        }
        state.bloodDay = day;
        boolean happens = !state.meteorToday && ThreadLocalRandom.current().nextDouble() < state.bloodChance;
        plugin.getLogger().info(String.format("blood moon: day %d, chance %.0f%%%s -> %s", day, state.bloodChance * 100,
            state.meteorToday ? " (meteor day)" : "", happens ? "yes" : "no"));
        state.bloodChance = EventRules.nextBloodChance(state.bloodChance, happens, settings.bloodBase(), settings.bloodStep());
        if (happens) {
            start();
        }
        state.save();
    }

    void start() {
        if (state.bloodActive) {
            return;
        }
        state.bloodActive = true;
        crowd(true);
        World world = service.world();
        // a clear sky, so the moon can be seen
        world.setStorm(false);
        world.setThundering(false);
        world.setClearWeatherDuration((int) (EventRules.NIGHT_END - EventRules.timeOfDay(world.getFullTime()) + 1200));
        Bukkit.broadcast(Component.text("[시스템] 블러드문이 떴습니다. 아침까지 잠들 수 없고 "
            + (world.getPersistentDataContainer().has(ELITES) ? "강화 몹이 더 자주 나옵니다." : "몹이 더 강해집니다."), NamedTextColor.RED));
        Title title = Title.title(Component.text("블러드문", NamedTextColor.DARK_RED), Component.text("아침까지 잠들 수 없습니다", NamedTextColor.GRAY),
            Title.Times.times(Duration.ofMillis(500), Duration.ofMillis(3500), Duration.ofMillis(1000)));
        for (Player p : world.getPlayers()) {
            if (p.isSleeping()) {
                p.wakeup(false);
            }
            p.playSound(p, "pyundlekit:event.blood_moon", SoundCategory.AMBIENT, 1f, 1f);
            if (!fighting(p)) {
                p.showTitle(title);
            }
        }
        service.syncBlood();
        state.save();
        service.log().bloodStarted();
    }

    /** dawn: the night is over; otherwise an admin ended it. */
    void stop(boolean dawn) {
        if (!state.bloodActive) {
            return;
        }
        state.bloodActive = false;
        crowd(false);
        dealt.clear();
        Bukkit.broadcast(Component.text(dawn ? "[시스템] 날이 밝아 블러드문이 졌습니다." : "[시스템] 블러드문이 사라졌습니다.", NamedTextColor.GRAY));
        service.syncBlood();
        state.save();
        service.log().bloodEnded(dawn);
    }

    private boolean fighting(Player p) {
        Integer at = fought.get(p.getUniqueId());
        return at != null && Bukkit.getCurrentTick() - at < FIGHT_TICKS;
    }

    private static LivingEntity attacker(EntityDamageByEntityEvent event) {
        Entity by = event.getDamageSource().getCausingEntity();
        return by instanceof LivingEntity l ? l : event.getDamager() instanceof LivingEntity l ? l : null;
    }

    private static boolean hostile(Entity e) {
        return e instanceof Enemy && !(e instanceof Boss);
    }

    /**
     * The higher spawn rate (#66, owner 2026-12-23): a monster that spawned naturally brings another of its kind to the same
     * place a tick later. It counts as a natural spawn, so the limit per player holds and it can become an elite.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (adding || event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL || !active(event.getEntity().getWorld()) || !hostile(event.getEntity())) {
            return;
        }
        int more = EventRules.extraSpawns(settings.spawnFactor(), ThreadLocalRandom.current().nextDouble());
        if (more <= 0) {
            return;
        }
        Location at = event.getLocation();
        EntityType type = event.getEntityType();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!active(at.getWorld()) || !at.isChunkLoaded()) {
                return;
            }
            adding = true;
            try {
                for (int i = 0; i < more; i++) {
                    at.getWorld().spawnEntity(at, type, CreatureSpawnEvent.SpawnReason.NATURAL);
                }
            } finally {
                adding = false;
            }
        });
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player p && active(p.getWorld()) && hostile(attacker(event))) {
            event.setDamage(event.getDamage() * settings.damageFactor());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFight(EntityDamageByEntityEvent event) {
        LivingEntity by = attacker(event);
        if (event.getEntity() instanceof Player hurt && by != null && by != hurt) {
            fought.put(hurt.getUniqueId(), Bukkit.getCurrentTick());
        }
        if (by instanceof Player p && event.getEntity() != p && (event.getEntity() instanceof Player || event.getEntity() instanceof Enemy)) {
            fought.put(p.getUniqueId(), Bukkit.getCurrentTick());
            if (hostile(event.getEntity()) && active(p.getWorld())) {
                dealt.merge(event.getEntity().getUniqueId(), event.getFinalDamage(), Double::sum);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity e = event.getEntity();
        Double byPlayers = dealt.remove(e.getUniqueId());
        AttributeInstance max = e.getAttribute(Attribute.MAX_HEALTH);
        if (byPlayers == null || !active(e.getWorld()) || e.getKiller() == null || max == null || byPlayers < max.getValue() * 0.5) {
            return;
        }
        event.setDroppedExp((int) Math.round(event.getDroppedExp() * settings.xpFactor()));
    }

    /** The bed still becomes the respawn point (the game sets that before it asks); only sleeping is refused. */
    @EventHandler(priority = EventPriority.LOW)
    public void onBed(PlayerBedEnterEvent event) {
        Player p = event.getPlayer();
        if (!active(p.getWorld())) {
            return;
        }
        switch (event.getBedEnterResult()) {
            case OK, NOT_POSSIBLE_NOW, NOT_SAFE -> {
                event.setCancelled(true);
                // a moment later, over the game's own reason
                Bukkit.getScheduler().runTask(plugin, () -> p.sendActionBar(Component.text("블러드문이 떠 있는 동안은 잠들 수 없습니다", NamedTextColor.RED)));
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        fought.remove(event.getPlayer().getUniqueId());
    }
}
