package dev.shyunku.pyundlekit.event;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.PyundleKitPlugin;
import dev.shyunku.pyundlekit.achievement.PlacedBlocks;
import dev.shyunku.pyundlekit.ore.OreBlocks;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Meteors (#39.6, owner 2026-12-20 / 12-22). From the first Ender Dragon killed on (owner 2026-12-23), once per game
 * day: 12% per player online (at most 60%), at a random time of that day, somewhere within 1,500 blocks of a player. Nobody is told where: it is seen and heard falling, chat
 * says only that one fell, and the crater smokes for 20 minutes (seen from about 500 blocks). For two minutes
 * everything in it is too hot to mine. The blocks and the core belong to whoever mines them first; the core gives one to
 * three astrite upgrade templates (60/30/10%). The fall and the smoke are drawn by the client mod.
 */
final class Meteors implements Listener {
    private static final int FALL_TICKS = 200;
    /** How steep it comes down, in degrees above the ground (owner 2026-12-23). */
    private static final double SLOPE_MIN = 30;
    private static final double SLOPE_MAX = 45;
    private static final int RETRY_SECONDS = 60;
    /** On the overworld, so a new world starts without meteors again. */
    private static final NamespacedKey DRAGON_SLAIN = new NamespacedKey(OreItems.NS, "meteor_dragon_slain");
    private static final double TIMER_RANGE = 10;
    private static final int SITE_CAP = 200;

    private final PyundleKitPlugin plugin;
    private final EventService service;
    private final EventSettings settings;
    private final EventState state;
    private final OreBlocks blocks;
    private final NaturalGround ground;
    /** A search or a fall is going on. */
    private boolean busy;
    private long retryAt;
    /** Craters that were still hot at the last look, to notice the moment they cool. */
    private final Set<Long> hot = new HashSet<>();
    private final Map<Long, TextDisplay> timers = new HashMap<>();
    private final Set<UUID> seesSmoke = new HashSet<>();
    private int effectTicks;

    Meteors(PyundleKitPlugin plugin, EventService service, EventSettings settings, EventState state, OreBlocks blocks, PlacedBlocks placed) {
        this.plugin = plugin;
        this.service = service;
        this.settings = settings;
        this.state = state;
        this.blocks = blocks;
        this.ground = new NaturalGround(blocks, placed);
    }

    void enable() {
        blocks.lock(this::tooHot);
        blocks.coreDrops(() -> EventRules.templates(settings.templates(), ThreadLocalRandom.current().nextDouble()));
        for (EventState.Site s : state.sites) {
            if (isHot(s)) {
                hot.add(s.id);
            }
        }
    }

    void disable() {
        timers.values().forEach(Entity::remove);
        timers.clear();
    }

    // ---- when ----

    boolean unlocked() {
        return service.world().getPersistentDataContainer().has(DRAGON_SLAIN);
    }

    /** Meteors begin once the Ender Dragon has been killed for the first time (owner 2026-12-23). */
    @EventHandler
    public void onDragon(EntityDeathEvent event) {
        if (event.getEntity() instanceof EnderDragon dragon && dragon.getWorld().getEnvironment() == World.Environment.THE_END) {
            service.world().getPersistentDataContainer().set(DRAGON_SLAIN, PersistentDataType.BYTE, (byte) 1);
        }
    }

    void second() {
        World w = service.world();
        long now = w.getFullTime();
        long day = EventRules.day(now);
        if (state.meteorAt > now + EventRules.DAY) {
            state.meteorAt = now + ThreadLocalRandom.current().nextLong(EventRules.DAY); // the clock was set back
        }
        if (settings.meteor() && unlocked() && state.meteorDay != day) {
            draw(now, day);
        }
        if (state.meteorAt >= 0 && now >= state.meteorAt && !busy && state.clock >= retryAt) {
            launch();
        }
        sites();
    }

    private void draw(long now, long day) {
        int players = service.awake().size();
        if (players == 0) {
            return;
        }
        double chance = EventRules.meteorChance(players, settings.meteorPerPlayer(), settings.meteorMax());
        boolean hit = ThreadLocalRandom.current().nextDouble() < chance;
        state.meteorDay = day;
        if (hit && state.meteorAt < 0) {
            state.meteorAt = now + ThreadLocalRandom.current().nextLong(Math.max(1, (day + 1) * EventRules.DAY - now));
        }
        state.meteorToday = state.meteorAt >= 0;
        // The admin page shows this log and the admin plays too: no times or places of meteors in it.
        plugin.getLogger().info(String.format("meteor: day %d, %d player(s), chance %.0f%% -> %s", day, players, chance * 100,
            state.meteorAt >= 0 ? "planned" : "no"));
        state.save();
    }

    private void launch() {
        List<Player> near = service.awake().stream().filter(p -> p.getWorld().equals(service.world())).toList();
        if (near.isEmpty()) {
            return; // everybody is in another world: wait for somebody to come back
        }
        search(near.get(ThreadLocalRandom.current().nextInt(near.size())).getLocation(), Bukkit.getConsoleSender(), true);
    }

    private void search(Location around, CommandSender tell, boolean planned) {
        busy = true;
        long begin = System.currentTimeMillis();
        SiteFinder finder = new SiteFinder(plugin, ground, settings.meteorMinDistance(), settings.meteorMaxDistance());
        finder.find(around, block -> {
            plugin.getLogger().info("meteor: place " + (block == null ? "not found" : "found")
                + " after " + (System.currentTimeMillis() - begin) + " ms, refused " + finder.refused());
            if (block == null) {
                busy = false;
                retryAt = state.clock + RETRY_SECONDS * 20L;
                tell.sendMessage(Component.text("운석이 떨어질 자리를 찾지 못했습니다.", NamedTextColor.RED));
                return;
            }
            fall(block, planned);
        });
    }

    // ---- the fall ----

    private void fall(Block at, boolean planned) {
        World w = at.getWorld();
        double angle = ThreadLocalRandom.current().nextDouble() * Math.PI * 2;
        JsonObject m = new JsonObject();
        m.addProperty("t", "event");
        m.addProperty("a", "fall");
        m.addProperty("x", at.getX() + 0.5);
        m.addProperty("y", at.getY());
        m.addProperty("z", at.getZ() + 0.5);
        m.addProperty("angle", angle);
        m.addProperty("slope", ThreadLocalRandom.current().nextDouble(SLOPE_MIN, SLOPE_MAX));
        m.addProperty("ticks", FALL_TICKS);
        m.addProperty("seed", ThreadLocalRandom.current().nextInt());
        w.getPlayers().forEach(p -> service.send(p, m));
        SiteFinder.hold(plugin, w, at.getX(), at.getZ(), true);
        Bukkit.getScheduler().runTaskLater(plugin, () -> land(at, planned), FALL_TICKS);
    }

    private void land(Block at, boolean planned) {
        World w = at.getWorld();
        Crater crater = new Crater(blocks, ground, at, settings, new Random());
        Block core = crater.core;
        EventState.Site site = new EventState.Site(state.nextId++, w.getName(), core.getX(), core.getY(), core.getZ(), state.clock, true, true);
        state.sites.add(site);
        hot.add(site.id);
        while (state.sites.size() > SITE_CAP) {
            state.sites.remove(0);
        }
        if (planned) {
            state.meteorAt = -1;
        }
        state.save();
        JsonObject m = new JsonObject();
        m.addProperty("t", "event");
        m.addProperty("a", "hit");
        m.addProperty("x", at.getX() + 0.5);
        m.addProperty("y", at.getY());
        m.addProperty("z", at.getZ() + 0.5);
        w.getPlayers().forEach(p -> service.send(p, m));
        Location middle = at.getLocation().add(0.5, 1, 0.5);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, middle, 6, 3, 1, 3, 0, null, true);
        w.spawnParticle(Particle.LAVA, middle, 80, 4, 1, 4, 0, null, true);
        w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, middle, 110, 5, 1, 5, 0.06, null, true);
        strike(middle);
        new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                if (!crater.step()) {
                    cancel();
                    busy = false;
                    smoke();
                    Bukkit.getScheduler().runTaskLater(plugin, () -> SiteFinder.hold(plugin, w, at.getX(), at.getZ(), false), 100L);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
        Bukkit.getScheduler().runTaskLater(plugin, () ->
            Bukkit.broadcast(Component.text("[시스템] 어딘가에 운석이 떨어졌습니다.", NamedTextColor.GOLD)), 40L);
        service.log().meteorLanded(site.id);
        plugin.getLogger().info("meteor: landed");
    }

    /** Whoever stands right there is hurt and thrown off. */
    private void strike(Location middle) {
        double hurt = settings.craterRadius() + 3;
        DamageSource source = DamageSource.builder(DamageType.EXPLOSION).withDamageLocation(middle).build();
        for (Entity e : middle.getWorld().getNearbyEntities(middle, hurt, hurt, hurt)) {
            double d = e.getLocation().distance(middle);
            if (d > hurt || !(e instanceof LivingEntity l) || !(e instanceof Player || e instanceof Enemy)) {
                continue;
            }
            l.damage(10, source);
            Vector away = e.getLocation().toVector().subtract(middle.toVector()).setY(0);
            away = away.lengthSquared() < 0.01 ? new Vector(0, 0, 0) : away.normalize().multiply(1.2);
            e.setVelocity(away.setY(0.8));
        }
    }

    // ---- craters ----

    private boolean isHot(EventState.Site s) {
        return state.clock - s.landed < settings.hotTicks();
    }

    /** Within the reach of this crater's fires. */
    private boolean burning(EventState.Site s, Block b) {
        int reach = settings.craterRadius() + Crater.FIRE_REACH + 2;
        return s.fires && s.world.equals(b.getWorld().getName()) && Math.abs(b.getX() - s.x) <= reach && Math.abs(b.getZ() - s.z) <= reach
            && Math.abs(b.getY() - s.y) <= 12;
    }

    private boolean burning(Block b) {
        for (EventState.Site s : state.sites) {
            if (burning(s, b)) {
                return true;
            }
        }
        return false;
    }

    /** Puts the crater's fires out; false while a part of it is not loaded. */
    private boolean putOut(EventState.Site s, World w) {
        int reach = settings.craterRadius() + Crater.FIRE_REACH + 1;
        for (int cx = s.x - reach >> 4; cx <= s.x + reach >> 4; cx++) {
            for (int cz = s.z - reach >> 4; cz <= s.z + reach >> 4; cz++) {
                if (w == null || !w.isChunkLoaded(cx, cz)) {
                    return false;
                }
            }
        }
        for (int x = s.x - reach; x <= s.x + reach; x++) {
            for (int z = s.z - reach; z <= s.z + reach; z++) {
                for (int y = s.y - 6; y <= s.y + 12; y++) {
                    Block b = w.getBlockAt(x, y, z);
                    if (b.getType() == Material.FIRE) {
                        b.setType(Material.AIR, false);
                    }
                }
            }
        }
        return true;
    }

    /** Whoever is in the crater before it has cooled burns, a little every second (owner 2026-12-22). */
    private void burn(EventState.Site s, World w) {
        Location middle = new Location(w, s.x + 0.5, s.y, s.z + 0.5);
        double r = settings.craterRadius() + 0.7;
        DamageSource source = DamageSource.builder(DamageType.IN_FIRE).withDamageLocation(middle).build();
        for (LivingEntity l : w.getNearbyLivingEntities(middle, r, 5, r)) {
            Location at = l.getLocation();
            if (!(l instanceof ArmorStand) && Math.hypot(at.getX() - middle.getX(), at.getZ() - middle.getZ()) <= r && at.getY() < s.y + 4) {
                l.damage(settings.hotDamage(), source);
            }
        }
    }

    private World world(EventState.Site s) {
        return Bukkit.getWorld(s.world);
    }

    private static boolean loaded(World w, EventState.Site s) {
        return w != null && w.isChunkLoaded(s.x >> 4, s.z >> 4);
    }

    /** Is this block of ours part of a crater that is still too hot? */
    private boolean tooHot(Block b) {
        for (EventState.Site s : state.sites) {
            if (isHot(s) && s.world.equals(b.getWorld().getName()) && Math.abs(b.getX() - s.x) <= 4 && Math.abs(b.getZ() - s.z) <= 4
                && Math.abs(b.getY() - s.y) <= 4) {
                return true;
            }
        }
        return false;
    }

    /** Every second: core still there, cooling, timers, and who sees the smoke. */
    private void sites() {
        boolean changed = false;
        for (var it = state.sites.iterator(); it.hasNext(); ) {
            EventState.Site s = it.next();
            World w = world(s);
            if (s.core && loaded(w, s) && !blocks.keepCore(w.getBlockAt(s.x, s.y, s.z))) {
                s.core = false; // taken away by a command or another plugin
                changed = true;
            }
            if (isHot(s) && settings.hotDamage() > 0 && loaded(w, s)) {
                burn(s, w);
            }
            if (!isHot(s) && hot.remove(s.id)) {
                cooled(s);
            }
            if (!isHot(s) && s.fires && putOut(s, w)) {
                s.fires = false;
                changed = true;
            }
            if (!s.core && !s.fires && EventRules.smoke(state.clock - s.landed, settings.smokeFullTicks(), settings.smokeTicks()) <= 0) {
                it.remove();
                changed = true;
            }
        }
        if (changed) {
            state.save();
        }
        timers();
        if (state.clock / 20 % 2 == 0) {
            smoke();
        }
    }

    private void cooled(EventState.Site s) {
        World w = world(s);
        if (!loaded(w, s)) {
            return;
        }
        Location at = new Location(w, s.x + 0.5, s.y + 0.5, s.z + 0.5);
        w.playSound(at, "pyundlekit:event.meteor_cool", SoundCategory.BLOCKS, 1.5f, 1f);
        w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at, 30, 1.6, 0.4, 1.6, 0.03);
        w.spawnParticle(Particle.CLOUD, at, 40, 1.8, 0.4, 1.8, 0.04);
    }

    /** The time left over the core, only for players close to it. */
    private void timers() {
        for (EventState.Site s : state.sites) {
            World w = world(s);
            TextDisplay t = timers.get(s.id);
            if (!isHot(s) || !s.core || !loaded(w, s)) {
                if (t != null) {
                    t.remove();
                    timers.remove(s.id);
                }
                continue;
            }
            Location at = new Location(w, s.x + 0.5, s.y + 1.55, s.z + 0.5);
            List<Player> close = w.getPlayers().stream().filter(p -> p.getLocation().distanceSquared(at) <= TIMER_RANGE * TIMER_RANGE).toList();
            if (t == null || !t.isValid()) {
                if (close.isEmpty()) {
                    continue;
                }
                t = w.spawn(at, TextDisplay.class, d -> {
                    d.setPersistent(false);
                    d.setVisibleByDefault(false);
                    d.setBillboard(Display.Billboard.CENTER);
                    d.setShadowed(true);
                    d.setBackgroundColor(Color.fromARGB(0));
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(2.2f), new Quaternionf()));
                });
                timers.put(s.id, t);
            }
            long left = Math.max(0, settings.hotTicks() - (state.clock - s.landed)) / 20;
            t.text(Component.text(left / 60 + ":" + (left % 60 < 10 ? "0" : "") + left % 60, TextColor.color(0xFFB02E)));
            for (Player p : w.getPlayers()) {
                if (close.contains(p)) {
                    p.showEntity(plugin, t);
                } else {
                    p.hideEntity(plugin, t);
                }
            }
        }
    }

    /** Every 4 ticks: flames and embers in the hot craters. */
    void effects() {
        effectTicks += 4;
        for (EventState.Site s : state.sites) {
            World w = world(s);
            if (!isHot(s) || !loaded(w, s)) {
                continue;
            }
            Location at = new Location(w, s.x + 0.5, s.y - 0.2, s.z + 0.5);
            double wide = settings.craterRadius() * 0.45;
            w.spawnParticle(Particle.FLAME, at, 8, wide * 0.6, 0.6, wide * 0.6, 0.008);
            w.spawnParticle(Particle.SMALL_FLAME, at, 14, wide * 0.7, 0.6, wide * 0.7, 0.006);
            // smoke out of the whole bowl
            w.spawnParticle(Particle.LARGE_SMOKE, at, 6, wide, 0.6, wide, 0.02);
            w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at, 2, wide, 0.4, wide, 0.012);
            if (effectTicks % 8 == 0) {
                w.spawnParticle(Particle.LAVA, at, 2, wide * 0.6, 0.2, wide * 0.6, 0);
            }
            if (effectTicks % 160 == 0) {
                w.playSound(at, "pyundlekit:event.meteor_hot", SoundCategory.BLOCKS, 1.2f, 1f);
            }
        }
    }

    /** Tells each client which smoking craters are near enough to be seen, and how old they are. */
    private void smoke() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            JsonArray list = new JsonArray();
            for (EventState.Site s : state.sites) {
                long age = state.clock - s.landed;
                if (!s.world.equals(p.getWorld().getName()) || EventRules.smoke(age, settings.smokeFullTicks(), settings.smokeTicks()) <= 0
                    || Math.hypot(p.getLocation().getX() - s.x, p.getLocation().getZ() - s.z) > settings.smokeRange()) {
                    continue;
                }
                JsonArray one = new JsonArray();
                one.add(s.id);
                one.add(s.x);
                one.add(s.y);
                one.add(s.z);
                one.add(age);
                list.add(one);
            }
            if (list.isEmpty() ? !seesSmoke.remove(p.getUniqueId()) : false) {
                continue;
            }
            if (!list.isEmpty()) {
                seesSmoke.add(p.getUniqueId());
            }
            JsonObject m = new JsonObject();
            m.addProperty("t", "event");
            m.addProperty("a", "smoke");
            m.addProperty("full", settings.smokeFullTicks());
            m.addProperty("total", settings.smokeTicks());
            m.addProperty("range", settings.smokeRange());
            m.add("list", list);
            service.send(p, m);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        seesSmoke.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block b = event.getBlock();
        for (EventState.Site s : state.sites) {
            if (s.core && s.x == b.getX() && s.y == b.getY() && s.z == b.getZ() && s.world.equals(b.getWorld().getName())) {
                s.core = false;
                state.save();
                Location at = b.getLocation().add(0.5, 0.5, 0.5);
                b.getWorld().playSound(at, "pyundlekit:event.meteor_core_break", SoundCategory.BLOCKS, 1.4f, 1f);
                b.getWorld().spawnParticle(Particle.WITCH, at, 40, 0.4, 0.4, 0.4, 0.1);
                b.getWorld().spawnParticle(Particle.END_ROD, at, 20, 0.2, 0.2, 0.2, 0.08);
                service.log().meteorMined(s.id);
                plugin.getLogger().info("meteor: core mined by " + event.getPlayer().getName());
                return;
            }
        }
    }

    // the crater's fires burn until it cools, and neither spread nor eat anything (no burnt forests or houses)

    @EventHandler(ignoreCancelled = true)
    public void onFade(BlockFadeEvent event) {
        if (event.getBlock().getType() == Material.FIRE && burning(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (event.getCause() == BlockIgniteEvent.IgniteCause.SPREAD && burning(event.getIgnitingBlock() == null ? event.getBlock() : event.getIgnitingBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (burning(event.getIgnitingBlock() == null ? event.getBlock() : event.getIgnitingBlock())) {
            event.setCancelled(true);
        }
    }

    /** A vanilla red mushroom block next to the core would change the core's block state (they are the same block). */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block b = event.getBlockPlaced();
        if (b.getType() != Material.RED_MUSHROOM_BLOCK || event.getPlayer().getGameMode() == GameMode.CREATIVE) {
            return;
        }
        for (EventState.Site s : state.sites) {
            if (s.core && s.world.equals(b.getWorld().getName()) && blocks.at(b) == null
                && Math.abs(b.getX() - s.x) + Math.abs(b.getY() - s.y) + Math.abs(b.getZ() - s.z) == 1) {
                event.setCancelled(true);
                return;
            }
        }
    }

    // ---- /pyundle event meteor ----

    private static boolean say(CommandSender to, String text, NamedTextColor color) {
        to.sendMessage(Component.text(text, color));
        return true;
    }

    boolean command(CommandSender sender, String action, String[] args) {
        switch (action) {
            case "now" -> {
                if (busy) {
                    return say(sender, "이미 운석이 떨어지는 중입니다.", NamedTextColor.RED);
                }
                if (args.length >= 5) {
                    int x;
                    int z;
                    try {
                        x = Integer.parseInt(args[3]);
                        z = Integer.parseInt(args[4]);
                    } catch (NumberFormatException e) {
                        return say(sender, "좌표를 숫자로 입력하세요.", NamedTextColor.RED);
                    }
                    busy = true;
                    World w = service.world();
                    SiteFinder.load(plugin, w, x, z, true).thenAccept(ok -> Bukkit.getScheduler().runTask(plugin, () ->
                        fall(w.getBlockAt(x, NaturalGround.top(w, x, z), z), false)));
                    return say(sender, "운석이 떨어집니다: " + x + " " + z, NamedTextColor.GREEN);
                }
                Player target = args.length >= 4 ? Bukkit.getPlayerExact(args[3]) : sender instanceof Player p ? p
                    : service.world().getPlayers().stream().findFirst().orElse(null);
                if (target == null || !target.getWorld().equals(service.world())) {
                    return say(sender, "오버월드에 있는 플레이어가 필요합니다.", NamedTextColor.RED);
                }
                search(target.getLocation(), sender, false);
                return say(sender, target.getName() + " 근처에서 떨어질 자리를 찾습니다.", NamedTextColor.GREEN);
            }
            case "list" -> list(sender);
            case "age" -> {
                // for checks: makes a crater this many seconds old
                try {
                    long id = Long.parseLong(args[3]);
                    long seconds = Long.parseLong(args[4]);
                    for (int i = 0; i < state.sites.size(); i++) {
                        EventState.Site s = state.sites.get(i);
                        if (s.id == id) {
                            state.sites.set(i, new EventState.Site(s.id, s.world, s.x, s.y, s.z, state.clock - seconds * 20, s.core, s.fires));
                            if (seconds * 20 < settings.hotTicks()) {
                                hot.add(id);
                            }
                            state.save();
                            return say(sender, "운석 " + id + ": " + seconds + "초 지난 것으로 바꿨습니다.", NamedTextColor.GREEN);
                        }
                    }
                    return say(sender, "없는 운석입니다: " + id, NamedTextColor.RED);
                } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
                    return say(sender, "/pyundle event meteor age <번호> <초>", NamedTextColor.YELLOW);
                }
            }
            default -> say(sender, "/pyundle event meteor now [플레이어 | x z] | list | age <번호> <초>", NamedTextColor.YELLOW);
        }
        return true;
    }

    boolean falling() {
        return busy;
    }

    void list(CommandSender sender) {
        if (state.sites.isEmpty()) {
            say(sender, "남아 있는 운석 없음", NamedTextColor.GRAY);
        }
        for (EventState.Site s : state.sites) {
            long age = state.clock - s.landed;
            say(sender, String.format("운석 %d: %s %d %d %d, %d초 지남%s, 핵 %s, 연기 %.0f%%", s.id, s.world, s.x, s.y, s.z, age / 20,
                isHot(s) ? " (뜨거움)" : "", s.core ? "있음" : "캐 감",
                100 * EventRules.smoke(age, settings.smokeFullTicks(), settings.smokeTicks())), NamedTextColor.GRAY);
        }
    }
}
