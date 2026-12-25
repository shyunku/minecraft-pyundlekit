package dev.shyunku.pyundlekit.boss;

import dev.shyunku.pyundlekit.social.ItemCodec;
import dev.shyunku.pyundlekit.social.SocialService;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.ClickCallback;
import dev.shyunku.pyundlekit.party.PartyService;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Egg;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Boss fights (#36.5): using a summon seal, the running fights, rewards for each player who took part (kept for
 * players who are offline), giving the seal back on a reset, and admin commands.
 * The rules follow docs/tasks/0036.md 3.1.
 */
public final class BossService implements Listener {
    /** Damage the bosses never take (docs 3.1 immunities). */
    static final Set<EntityDamageEvent.DamageCause> IMMUNE = EnumSet.of(
        EntityDamageEvent.DamageCause.FALL, EntityDamageEvent.DamageCause.SUFFOCATION, EntityDamageEvent.DamageCause.DROWNING,
        EntityDamageEvent.DamageCause.CRAMMING, EntityDamageEvent.DamageCause.CONTACT, EntityDamageEvent.DamageCause.LAVA,
        EntityDamageEvent.DamageCause.HOT_FLOOR, EntityDamageEvent.DamageCause.FIRE, EntityDamageEvent.DamageCause.FIRE_TICK,
        EntityDamageEvent.DamageCause.CAMPFIRE, EntityDamageEvent.DamageCause.POISON, EntityDamageEvent.DamageCause.WITHER,
        EntityDamageEvent.DamageCause.MAGIC, EntityDamageEvent.DamageCause.FREEZE, EntityDamageEvent.DamageCause.LIGHTNING,
        EntityDamageEvent.DamageCause.FLY_INTO_WALL, EntityDamageEvent.DamageCause.DRYOUT, EntityDamageEvent.DamageCause.STARVATION,
        EntityDamageEvent.DamageCause.WORLD_BORDER);

    private final JavaPlugin plugin;
    private BossSettings settings;
    private final ArenaEntry entry;
    private final Map<UUID, BossFight> fights = new HashMap<>();
    private final Map<UUID, BossFight> byEntity = new HashMap<>();
    private final Set<Location> rituals = new HashSet<>();
    private final Map<UUID, Long> lastInput = new HashMap<>();
    private final PartyService parties;
    private final ArenaWorld arenaWorld;
    private final List<BossArena> arenas = new ArrayList<>();
    /** Players our own code is moving right now (teleports out of or into the arena world are blocked otherwise). */
    private final Set<UUID> moving = new HashSet<>();
    /**
     * Players on the way into the arena (countdown, loading screen, the move, a rejoin): no damage and no boss
     * attention. -1 waits for the client to say the world loaded, then it lasts {@link #SHIELD_AFTER_LOAD} ticks more.
     */
    private final java.util.Map<UUID, Integer> shield = new java.util.HashMap<>();
    private static final int SHIELD_AFTER_LOAD = 60;
    private static final int SHIELD_MAX_WAIT = 600;
    private final File dataFile;
    private final YamlConfiguration data;
    private BossRewards rewards;
    private final BossBlocks blocks;
    private final EliteMobs elites;

    public BossService(JavaPlugin plugin, PartyService parties) {
        this.plugin = plugin;
        this.parties = parties;
        this.arenaWorld = new ArenaWorld(plugin);
        // the Ember Lord's arena dries you out five times as fast
        dev.shyunku.pyundlekit.thirst.ThirstService.extraMultiplier = p -> {
            BossArena arena = arenaOf(p);
            return arena != null && arena.kind == BossKind.EMBER_LORD && arena.fighting() ? 5.0 : 1.0;
        };
        this.settings = BossSettings.load(plugin.getConfig());
        this.rewards = loadRewards();
        this.blocks = new BossBlocks(plugin);
        this.elites = new EliteMobs(plugin);
        this.entry = new ArenaEntry(plugin, () -> settings, this::enter);
        this.dataFile = new File(plugin.getDataFolder(), "boss-data.yml");
        this.data = YamlConfiguration.loadConfiguration(dataFile);
        // the reward cooldown is gone (owner 2026-12-21): drop what it left behind
        if (data.contains("cooldown")) {
            data.set("cooldown", null);
        }
    }

    private DragonBoost dragon;

    public void enable() {
        returnOpenSeals();
        arenaWorld.enable();
        blocks.enable();
        new SealRecipes(plugin).enable(settings.sealTempRecipes);
        dragon = new DragonBoost(plugin);
        dragon.speeds(settings.dragonSpeed, settings.dragonEnragedSpeed);
        dragon.enable();
        elites.enable();
        new WitherBoost(plugin).enable();
        plugin.getServer().getPluginManager().registerEvents(new StrongerMobs(), plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        ModelResend.register(plugin);
        // rewards that did not fit go in as soon as there is room
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (data.contains("pending." + p.getUniqueId()) && p.getInventory().firstEmpty() >= 0) {
                    deliverPending(p);
                }
            }
        }, 100L, 100L);
        for (Player p : Bukkit.getOnlinePlayers()) {
            lastInput.put(p.getUniqueId(), System.currentTimeMillis());
            deliverPending(p);
        }
    }

    /** Server stop or plugin disable: bosses are not saved; every seal goes back. */
    public void disable() {
        for (BossArena arena : new ArrayList<>(arenas)) {
            arena.close(BossFight.End.SHUTDOWN);
        }
        for (BossFight fight : new ArrayList<>(fights.values())) {
            fight.end(BossFight.End.SHUTDOWN);
        }
        save();
        elites.disable();
        dragon.disable();
    }

    public BossSettings settings() {
        return settings;
    }

    /** Pressed a key or moved the view within the last {@code seconds}. */
    boolean activeWithin(Player p, int seconds) {
        Long at = lastInput.get(p.getUniqueId());
        return at != null && System.currentTimeMillis() - at <= seconds * 1000L;
    }

    // ---- summoning ----

    @EventHandler(priority = EventPriority.HIGH)
    public void onUseSeal(PlayerInteractEvent event) {
        if (event.getItem() == null || (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_AIR)) {
            return;
        }
        BossKind kind = BossItems.sealKind(event.getItem());
        if (kind == null) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (settings.arenaEntry) {
            askEntry(player, kind);
            return;
        }
        if (event.getClickedBlock() == null) {
            return;
        }
        Block clicked = event.getClickedBlock();
        Location center = clicked.getLocation().add(0.5, 1, 0.5);
        String why = whyNot(kind, center);
        if (why != null) {
            player.sendActionBar(Component.text(why, NamedTextColor.RED));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 1f, 0.6f);
            return;
        }
        ItemStack hand = event.getHand() == EquipmentSlot.OFF_HAND
            ? player.getInventory().getItemInOffHand() : player.getInventory().getItemInMainHand();
        ItemStack seal = hand.asOne();
        hand.subtract(1);
        ritual(kind, center, player.getUniqueId(), seal);
    }

    /** Null when the seal may be used here, else the reason (shown on the action bar). */
    private String whyNot(BossKind kind, Location center) {
        if (!settings.enabled) {
            return "보스 소환이 꺼져 있습니다.";
        }
        if (fights.size() + rituals.size() >= settings.maxActiveFights) {
            return "이미 다른 보스와 싸우는 중입니다. 끝난 뒤에 부르세요.";
        }
        World world = center.getWorld();
        if (world.getDifficulty() == Difficulty.PEACEFUL || world.getDifficulty() == Difficulty.EASY) {
            return "난이도가 보통 이상일 때만 부를 수 있습니다.";
        }
        String place = kind.place().apply(center);
        if (place != null) {
            return place;
        }
        if (world.getEnvironment() == World.Environment.NORMAL
            && BossFight.horizontal(center, world.getSpawnLocation()) < settings.minSpawnDistance) {
            return "월드 스폰에서 " + (int) settings.minSpawnDistance + "칸 넘게 떨어진 곳에서 부르세요.";
        }
        return floorProblem(center);
    }

    /**
     * Arena floor: in a circle of floorRadius, 70% of the floor solid, at most 20% water or lava, and the space above
     * mostly open (docs 3.1).
     */
    private String floorProblem(Location center) {
        World world = center.getWorld();
        int r = settings.floorRadius;
        int cx = center.getBlockX();
        int cy = center.getBlockY();
        int cz = center.getBlockZ();
        int cells = 0;
        int solid = 0;
        int liquid = 0;
        int air = 0;
        int above = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) {
                    continue;
                }
                cells++;
                Block floor = world.getBlockAt(cx + dx, cy - 1, cz + dz);
                if (floor.isLiquid() || world.getBlockAt(cx + dx, cy, cz + dz).isLiquid()) {
                    liquid++;
                } else if (floor.getType().isSolid()) {
                    solid++;
                }
                for (int dy = 0; dy < settings.clearHeight; dy++) {
                    above++;
                    if (!world.getBlockAt(cx + dx, cy + dy, cz + dz).getType().isSolid()) {
                        air++;
                    }
                }
            }
        }
        if (liquid > cells * settings.floorLiquidShare) {
            return "물이나 용암이 너무 많습니다.";
        }
        if (solid < cells * settings.floorSolidShare) {
            return "바닥이 평평하고 단단한 넓은 곳(지름 " + (2 * r + 1) + "칸)에서 부르세요.";
        }
        if (air < above * settings.clearShare) {
            return "위가 트인 곳에서 부르세요(바닥 위 " + settings.clearHeight + "칸).";
        }
        return null;
    }

    /** 5 s of lightning (no fire, no damage) and particles, then the boss. */
    private void ritual(BossKind kind, Location center, UUID summoner, ItemStack seal) {
        rituals.add(center);
        World world = center.getWorld();
        world.strikeLightningEffect(center);
        for (Player p : world.getPlayers()) {
            if (BossFight.horizontal(p.getLocation(), center) <= settings.barRadius) {
                p.sendMessage(Component.text(kind.subject() + " 깨어나고 있습니다...", NamedTextColor.DARK_PURPLE));
            }
        }
        final int[] t = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            t[0] += 10;
            world.spawnParticle(Particle.SOUL, center, 20, 1.5, 0.3, 1.5, 0.02);
            if (t[0] % 40 == 0) {
                world.strikeLightningEffect(center.clone().add(ThreadLocalRandom.current().nextDouble(-4, 4), 0,
                    ThreadLocalRandom.current().nextDouble(-4, 4)));
            }
            if (t[0] < settings.ritualTicks) {
                return;
            }
            task.cancel();
            rituals.remove(center);
            world.strikeLightningEffect(center);
            if (startFight(kind, center, summoner, seal) == null) {
                giveSeal(summoner, seal);
            }
        }, 10L, 10L);
    }

    // ---- the arena (#36 plan 3) ----

    /** Null when this player may take a party (or themselves) into an arena now. */
    private String whyNotEnter(Player player, List<Player> who) {
        if (!settings.enabled) {
            return "보스 소환이 꺼져 있습니다.";
        }
        if (arenaWorld.world() == null) {
            return "보스 아레나를 쓸 수 없습니다.";
        }
        if (arenaOf(player) != null || ArenaWorld.is(player.getWorld())) {
            return "이미 아레나에 있습니다.";
        }
        PartyService.Party party = parties == null ? null : parties.partyOf(player.getUniqueId());
        if (party != null && !party.leader().equals(player.getUniqueId())) {
            return "파티장만 아레나에 들어갈 수 있습니다.";
        }
        for (Player p : who) {
            if (arenaOf(p) != null) {
                return nameOf(plugin, p.getUniqueId()) + "님이 이미 다른 아레나에 있습니다.";
            }
        }
        return null;
    }

    /** The leader and every party member online, or the player alone. */
    private List<Player> entrants(Player player) {
        PartyService.Party party = parties == null ? null : parties.partyOf(player.getUniqueId());
        if (party == null) {
            return List.of(player);
        }
        List<Player> list = new ArrayList<>();
        for (Player p : party.online()) {
            if (!p.isDead()) {
                list.add(p);
            }
        }
        return list;
    }

    /** Asks first (window or chat, then the party's ready check); the seal is taken only when the party goes. */
    private void askEntry(Player player, BossKind kind) {
        String why = whyNotEnter(player, entrants(player));
        if (why != null) {
            player.sendActionBar(Component.text(why, NamedTextColor.RED));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 1f, 0.6f);
            return;
        }
        if (parties != null) {
            parties.used(player.getUniqueId());
        }
        entry.ask(player, kind, entrants(player));
    }

    /** An answer from the entry or ready window (menu channel "arena"). */
    public void answerEntry(Player player, com.google.gson.JsonObject payload) {
        entry.answer(player, payload);
    }

    private void enter(Player player, BossKind kind, List<UUID> asked) {
        List<Player> who = ArenaEntry.asked(entrants(player), asked);
        String why = whyNotEnter(player, who);
        if (why != null) {
            player.sendMessage(Component.text(why, NamedTextColor.RED));
            return;
        }
        ItemStack seal = takeSeal(player, kind);
        if (seal == null) {
            player.sendMessage(Component.text(kind.label() + " 인장이 없습니다.", NamedTextColor.RED));
            return;
        }
        BossArena arena = new BossArena(plugin, this, arenaWorld, kind, player.getUniqueId(), seal, who);
        arenas.add(arena);
        data.set("openSeal." + arena.slot + ".who", player.getUniqueId().toString());
        data.set("openSeal." + arena.slot + ".item", ItemCodec.encode(seal));
        save();
        SocialService.save(player); // the seal is out of the bag there too, or a crash would give two
        arena.open();
        plugin.getLogger().info("[boss] arena #" + arena.slot + " " + kind.id() + " opened by " + player.getName() + " for " + who.size());
    }

    /** One seal of this kind out of the inventory (the main hand first). */
    private static ItemStack takeSeal(Player player, BossKind kind) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (kind.equals(BossItems.sealKind(hand))) {
            ItemStack one = hand.asOne();
            hand.subtract(1);
            return one;
        }
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && kind.equals(BossItems.sealKind(stack))) {
                ItemStack one = stack.asOne();
                stack.subtract(1);
                return one;
            }
        }
        return null;
    }

    /** Admin: open an arena without a seal (nothing comes back on a reset). */
    private BossArena openArena(Player player, BossKind kind) {
        BossArena arena = new BossArena(plugin, this, arenaWorld, kind, player.getUniqueId(), null, entrants(player));
        arenas.add(arena);
        arena.open();
        return arena;
    }

    BossFight startArenaFight(BossArena arena) {
        BossFight fight = new BossFight(plugin, this, arena.kind, arena.center, arena.leader, arena.seal, arena);
        if (!fight.start()) {
            return null;
        }
        fights.put(fight.id, fight);
        byEntity.put(fight.entity().getUniqueId(), fight);
        return fight;
    }

    public EliteMobs elites() {
        return elites;
    }

    /** /boss leave, /보스 나가기 and the client's arenaLeave: out of the arena run the player is in. */
    public void leaveArena(Player p, boolean confirmed) {
        BossArena arena = arenaOf(p);
        if (arena == null) {
            p.sendMessage(Component.text("보스 아레나 안에서만 쓸 수 있습니다.", NamedTextColor.GRAY));
            return;
        }
        arena.leave(p, confirmed);
    }

    BossArena arenaOf(Player p) {
        for (BossArena arena : arenas) {
            if (arena.has(p.getUniqueId())) {
                return arena;
            }
        }
        return null;
    }

    private BossArena arenaAt(Location at) {
        if (!ArenaWorld.is(at.getWorld())) {
            return null;
        }
        for (BossArena arena : arenas) {
            if (BossFight.horizontal(at, arena.center) <= settings.arenaRadius() + 8) {
                return arena;
            }
        }
        return null;
    }

    /** The open arenas for the admin page (#52): boss, players, state (opening, fight, done) and the time left. */
    public com.google.gson.JsonArray arenasJson() {
        com.google.gson.JsonArray list = new com.google.gson.JsonArray();
        for (BossArena arena : arenas) {
            com.google.gson.JsonObject m = new com.google.gson.JsonObject();
            m.addProperty("boss", arena.kind.label());
            m.addProperty("state", arena.state().name().toLowerCase(java.util.Locale.ROOT));
            m.addProperty("left", arena.timeLeft());
            com.google.gson.JsonArray people = new com.google.gson.JsonArray();
            arena.names().forEach(people::add);
            m.add("people", people);
            list.add(m);
        }
        return list;
    }

    void closeArena(BossArena arena) {
        arenas.remove(arena);
        if (data.contains("openSeal." + arena.slot)) {
            data.set("openSeal." + arena.slot, null);
            save();
        }
    }

    /** Seals of the runs that were open when the server died (a normal stop gives them back itself). */
    private void returnOpenSeals() {
        ConfigurationSection open = data.getConfigurationSection("openSeal");
        if (open == null) {
            return;
        }
        data.set("openSeal", null);
        for (String slot : open.getKeys(false)) {
            try {
                addPending(UUID.fromString(open.getString(slot + ".who", "")), List.of(ItemCodec.decode(open.getString(slot + ".item"))), 0);
                plugin.getLogger().info("[boss] the server died during a run: its seal goes back to " + open.getString(slot + ".who"));
            } catch (RuntimeException e) {
                plugin.getLogger().warning("[boss] could not give back the seal of a run: " + e.getMessage());
            }
        }
        save();
    }

    /** The registered name, as on the other screens; the account name for those who have none. */
    static String nameOf(JavaPlugin plugin, UUID id) {
        if (plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit && kit.getSocialService() != null) {
            return kit.getSocialService().nameOf(id.toString());
        }
        String name = Bukkit.getOfflinePlayer(id).getName();
        return name == null ? "?" : name;
    }

    void returnSeal(UUID who, ItemStack seal) {
        if (who != null && seal != null) {
            giveSeal(who, seal);
        }
    }

    /** Where the player stood before the arena (kept in boss-data.yml so a restart still sends them back). */
    void saveOrigin(Player p) {
        if (!data.contains("origin." + p.getUniqueId())) {
            data.set("origin." + p.getUniqueId(), p.getLocation());
            save();
        }
    }

    /** Back to where they came from (or the main world's spawn). */
    void sendHome(Player p) {
        String key = "origin." + p.getUniqueId();
        Location home = data.getLocation(key);
        boolean away = data.contains(key);
        if (home == null || home.getWorld() == null) {
            home = Bukkit.getWorlds().getFirst().getSpawnLocation();
        }
        data.set(key, null);
        save();
        if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
            p.setGameMode(org.bukkit.GameMode.SURVIVAL);
        }
        p.setInvulnerable(false);
        if (!away && !ArenaWorld.is(p.getWorld())) {
            return; // closed during the countdown: they never left their place
        }
        p.setFireTicks(0);
        p.setFallDistance(0);
        teleport(p, home);
    }

    /** Untouchable until the client has loaded the world, then for 3 s more (30 s at most if it never says so). */
    void shield(Player p) {
        UUID id = p.getUniqueId();
        shield.put(id, -1);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Integer v = shield.get(id);
            if (v != null && v < 0) {
                shield.put(id, Bukkit.getCurrentTick() + SHIELD_AFTER_LOAD);
            }
        }, SHIELD_MAX_WAIT);
    }

    void unshield(Player p) {
        shield.remove(p.getUniqueId());
    }

    public boolean shielded(Player p) {
        Integer v = shield.get(p.getUniqueId());
        if (v == null) {
            return false;
        }
        if (v >= 0 && Bukkit.getCurrentTick() >= v) {
            shield.remove(p.getUniqueId());
            return false;
        }
        return true;
    }

    @EventHandler
    public void onClientLoaded(io.papermc.paper.event.player.PlayerClientLoadedWorldEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Integer v = shield.get(id);
        if (v != null && v < 0 && ArenaWorld.is(event.getPlayer().getWorld())) {
            shield.put(id, Bukkit.getCurrentTick() + SHIELD_AFTER_LOAD);
        }
    }

    /** Hits during the way in are dropped quietly, before armour effects (no clang). */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onShieldedHurt(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && shielded(p)) {
            event.setCancelled(true);
        }
    }

    void teleport(Player p, Location to) {
        moving.add(p.getUniqueId());
        try {
            p.teleport(to);
        } finally {
            moving.remove(p.getUniqueId());
        }
    }

    private BossFight startFight(BossKind kind, Location center, UUID summoner, ItemStack seal) {
        BossFight fight = new BossFight(plugin, this, kind, center, summoner, seal);
        if (!fight.start()) {
            return null;
        }
        fights.put(fight.id, fight);
        byEntity.put(fight.entity().getUniqueId(), fight);
        fight.broadcast(Component.text(kind.subject() + " 나타났습니다!", NamedTextColor.RED));
        return fight;
    }

    /** Called once by the fight when it ends. */
    void onEnded(BossFight fight, BossFight.End end) {
        fights.remove(fight.id);
        if (fight.entity() != null) {
            byEntity.remove(fight.entity().getUniqueId());
        }
        if (fight.arena != null) {
            data.set("openSeal." + fight.arena.slot, null); // spent, or given back below
        }
        switch (end) {
            case KILLED -> reward(fight);
            case RESET, SHUTDOWN -> {
                if (fight.seal != null && fight.summoner != null) {
                    giveSeal(fight.summoner, fight.seal);
                }
            }
            case LEFT -> {
            }
        }
        save();
        if (plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit && kit.getEventLog() != null) {
            kit.getEventLog().boss(fight.kind.label(), fight.seconds(),
                end == BossFight.End.KILLED ? "killed" : end == BossFight.End.LEFT ? "failed" : "closed",
                fight.arena != null ? fight.arena.names() : fight.contributors().stream().map(p -> p.name).toList());
        }
        if (fight.arena != null) {
            fight.arena.onFightEnded(end);
        }
    }

    // ---- rewards ----

    private void reward(BossFight fight) {
        List<BossFight.Part> winners = fight.contributors();
        StringJoiner names = new StringJoiner(", ");
        for (BossFight.Part part : winners) {
            names.add(part.name);
        }
        Bukkit.broadcast(Component.text(fight.kind.object() + " 쓰러뜨렸습니다!" + (winners.isEmpty() ? "" : " 참가: " + names),
            NamedTextColor.GOLD));
        // no reward cooldown any more (owner 2026-12-21): every kill rewards every contributor
        for (BossFight.Part part : winners) {
            String key = part.id.toString();
            Player p = Bukkit.getPlayer(part.id);
            List<String> first = data.getStringList("firstKill." + key);
            boolean firstKill = !first.contains(fight.kind.id());
            if (firstKill) {
                first.add(fight.kind.id());
                data.set("firstKill." + key, first);
            }
            BossRewards.Table table = rewards.table(fight.kind);
            List<ItemStack> items = new ArrayList<>();
            if (firstKill) {
                items.add(BossItems.trophy(fight.kind));
            }
            // the unique item: 25% every kill, the first one included (owner 2026-12-21)
            if (ThreadLocalRandom.current().nextDouble() < table.unique()) {
                items.add(BossItems.unique(fight.kind));
            }
            List<ItemStack> legendary = new ArrayList<>();
            for (BossRewards.Draw d : rewards.draw(fight.kind)) {
                items.add(d.stack());
                if (d.tier() == 2) {
                    legendary.add(d.stack());
                }
            }
            int xp = table.xp();
            fight.log("reward %s: %d items, %d xp%s", part.name, items.size(), xp, firstKill ? ", first kill" : "");
            for (ItemStack stack : legendary) {
                Component got = Component.text(part.name + "님이 ", NamedTextColor.GOLD)
                    .append(stack.effectiveName().color(NamedTextColor.LIGHT_PURPLE))
                    .append(Component.text((stack.getAmount() > 1 ? " " + stack.getAmount() + "개" : "") + "를 얻었습니다! (" + fight.kind.label() + " 전설 보상)", NamedTextColor.GOLD));
                Bukkit.broadcast(got);
            }
            if (p != null && !p.isDead()) {
                give(p, items);
                p.giveExp(xp);
                SocialService.save(p); // the first kill is on record now: its trophy must not be lost in a crash
            } else {
                addPending(part.id, items, xp);
            }
        }
        for (BossFight.Part part : fight.parts()) {
            if (!part.contributor && !part.gaveUp) {
                Player p = Bukkit.getPlayer(part.id);
                if (p != null) {
                    p.sendMessage(Component.text("참가 조건(피해 5% 또는 경기장 안 30초)을 채우지 못해 보상이 없습니다.", NamedTextColor.GRAY));
                }
            }
        }
    }

    private void giveSeal(UUID who, ItemStack seal) {
        Player p = Bukkit.getPlayer(who);
        if (p != null && !p.isDead()) {
            give(p, List.of(seal));
            SocialService.save(p);
            p.sendMessage(Component.text("소환 인장을 돌려받았습니다.", NamedTextColor.GRAY));
        } else {
            addPending(who, List.of(seal), 0);
        }
    }

    /** What players threw down in an arena, back to each of them (kept for those who are away or dead). */
    void returnThrown(Map<UUID, List<ItemStack>> thrown) {
        thrown.forEach((who, items) -> {
            Player p = Bukkit.getPlayer(who);
            if (p != null && !p.isDead()) {
                p.sendMessage(Component.text("아레나 바닥에 둔 물건을 돌려받았습니다.", NamedTextColor.GRAY));
                give(p, items);
                SocialService.save(p);
            } else {
                addPending(who, items, 0);
            }
        });
    }

    private void addPending(UUID who, List<ItemStack> items, int xp) {
        String key = who.toString();
        List<String> list = new ArrayList<>(data.getStringList("pending." + key + ".items"));
        for (ItemStack stack : items) {
            list.add(ItemCodec.encode(stack));
        }
        data.set("pending." + key + ".items", list);
        data.set("pending." + key + ".xp", data.getInt("pending." + key + ".xp", 0) + xp);
        save();
    }

    /**
     * What is kept for the player goes into the bag, and both files are written at once: a crash before the next
     * autosave would lose it otherwise. Not on the death screen, where the experience would be gone.
     */
    private void deliverPending(Player p) {
        String key = "pending." + p.getUniqueId();
        if (!data.contains(key) || p.isDead()) {
            return;
        }
        List<ItemStack> items = new ArrayList<>();
        for (String text : data.getStringList(key + ".items")) {
            try {
                items.add(ItemCodec.decode(text));
            } catch (RuntimeException e) {
                plugin.getLogger().warning("[boss] could not read a pending item for " + p.getName() + ": " + e.getMessage());
            }
        }
        int xp = data.getInt(key + ".xp", 0);
        data.set(key, null);
        if (xp > 0) {
            p.giveExp(xp);
        }
        int before = items.stream().mapToInt(ItemStack::getAmount).sum();
        List<ItemStack> left = fit(p, items);
        int after = left.stream().mapToInt(ItemStack::getAmount).sum();
        if (after < before) {
            p.sendMessage(Component.text("보관 중이던 물건을 가방에 넣었습니다." + (left.isEmpty() ? "" : " (아직 " + left.size() + "칸 분량 남음)"),
                NamedTextColor.GREEN));
        }
        if (left.isEmpty()) {
            save();
        } else {
            keep(p.getUniqueId(), left);
        }
        SocialService.save(p);
    }

    /**
     * Into the bag; what does not fit is kept and goes in once there is room (owner 2026-12-21: rewards were lost
     * when the arena world was cleared).
     */
    private void give(Player p, List<ItemStack> items) {
        if (items.isEmpty()) {
            return;
        }
        List<ItemStack> left = fit(p, items);
        if (!left.isEmpty()) {
            keep(p.getUniqueId(), left);
            p.sendMessage(Component.text("가방이 꽉 차서 물건 " + left.size() + "칸 분량을 보관합니다. 빈칸이 생기면 바로 넣어 드립니다.",
                NamedTextColor.YELLOW));
        }
    }

    private static List<ItemStack> fit(Player p, List<ItemStack> items) {
        return new ArrayList<>(p.getInventory().addItem(items.stream().map(ItemStack::clone).toArray(ItemStack[]::new)).values());
    }

    private void keep(UUID who, List<ItemStack> items) {
        addPending(who, items, 0);
    }

    private BossRewards loadRewards() {
        return new BossRewards(plugin.getConfig().getConfigurationSection("bosses.reward"), this::ourItem, plugin.getLogger());
    }

    /** One of our items by id (ores, foods, guns, boss items), or null. */
    private ItemStack ourItem(String id, int count) {
        return ((dev.shyunku.pyundlekit.PyundleKitPlugin) plugin).items().one(id, count);
    }

    private void save() {
        try {
            data.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("[boss] could not save boss-data.yml: " + e.getMessage());
        }
    }

    // ---- the boss entity ----

    /** Whether one of our bosses is fighting where this player is. */
    public boolean nearFight(Player player) {
        for (BossFight fight : fights.values()) {
            if (fight.center.getWorld().equals(player.getWorld()) && BossFight.horizontal(player.getLocation(), fight.center) <= settings.barRadius) {
                return true;
            }
        }
        return false;
    }

    private BossFight fightOf(Entity entity) {
        return entity == null ? null : byEntity.get(entity.getUniqueId());
    }

    /**
     * Swings that reach the boss model but miss the small husk inside it still hit the boss, with the usual
     * reach measured to the model's surface. A swing that meets the husk itself is left to vanilla.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwingAtModel(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND
            || (event.getAction() != Action.LEFT_CLICK_AIR && event.getAction() != Action.LEFT_CLICK_BLOCK)) {
            return;
        }
        Player player = event.getPlayer();
        if (byEntity.isEmpty() || player.getGameMode() == org.bukkit.GameMode.SPECTATOR
            || dev.shyunku.pyundlekit.gun.GunItems.isPistol(player.getInventory().getItemInMainHand())) {
            return;
        }
        var range = player.getAttribute(org.bukkit.attribute.Attribute.ENTITY_INTERACTION_RANGE);
        double reach = range == null ? 3 : range.getValue();
        org.bukkit.Location eye = player.getEyeLocation();
        org.bukkit.util.Vector dir = eye.getDirection();
        var block = player.getWorld().rayTraceBlocks(eye, dir, reach, org.bukkit.FluidCollisionMode.NEVER, true);
        if (block != null) {
            reach = block.getHitPosition().distance(eye.toVector());
        }
        BossHitBoxes.Hit hit = BossHitBoxes.trace(player.getWorld(), eye.toVector(), dir, reach, e -> false);
        if (hit == null) {
            return;
        }
        // the husk's own box is what vanilla aims at; a swing that meets it is already an attack
        var real = hit.body().getBoundingBox().rayTrace(eye.toVector(), dir, reach);
        if (real != null || hit.body().getBoundingBox().contains(eye.toVector())) {
            return;
        }
        player.attack(hit.body());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBossDamaged(EntityDamageEvent event) {
        BossFight fight = fightOf(event.getEntity());
        if (fight != null) {
            fight.onDamage(event);
        }
    }

    /** No single boss hit takes more than playerHitCapShare of a player's max health (after armor). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerHitByBoss(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || fightOf(event.getDamageSource().getCausingEntity()) == null) {
            return;
        }
        double max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
        double cap = max * settings.playerHitCapShare;
        double finalDamage = event.getFinalDamage();
        if (settings.playerHitCapShare < 1.0 && finalDamage > cap && finalDamage > 0) {
            event.setDamage(event.getDamage() * cap / finalDamage);
        }
    }

    static boolean isHarmlessProjectile(Projectile projectile) {
        return projectile instanceof Snowball || projectile instanceof Egg || projectile instanceof ThrownPotion
            || projectile instanceof EnderPearl;
    }

    @EventHandler
    public void onBossDeath(EntityDeathEvent event) {
        if (event.getEntity().getScoreboardTags().contains(BossFight.TAG)) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        if (fightOf(event.getEntity()) != null && event.getAction() != EntityPotionEffectEvent.Action.REMOVED
            && event.getAction() != EntityPotionEffectEvent.Action.CLEARED) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCombust(EntityCombustEvent event) {
        // clones too: a burning shadow would give away which one is the real boss
        if (fightOf(event.getEntity()) != null || event.getEntity().getScoreboardTags().contains(VoidHunterBrain.CLONE_TAG)
            || BossHitBoxes.isModelPart(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (fightOf(event.getEntity()) != null) {
            event.setCancelled(true); // a husk would turn into a zombie under water
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMount(EntityMountEvent event) {
        if (fightOf(event.getEntity()) != null || fightOf(event.getMount()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onLeash(PlayerLeashEntityEvent event) {
        if (fightOf(event.getEntity()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractBoss(PlayerInteractEntityEvent event) {
        if (fightOf(event.getRightClicked()) != null) {
            event.setCancelled(true); // name tags, leads, buckets...
        }
    }

    // ---- players ----

    /**
     * Our own death line for boss kills (the piercing hits would otherwise read as a warden's sonic boom). Runs before
     * the plugin's HIGHEST handler, which swaps the account name for the registered name.
     */
    /**
     * A death in the arena world does not happen: nothing drops, the death line still goes out, and the arena run
     * takes a life and puts the player in spectator mode (#36 plan 3). Runs last so the death line is final.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArenaDeath(PlayerDeathEvent event) {
        Player p = event.getPlayer();
        if (!ArenaWorld.is(p.getWorld())) {
            return;
        }
        Component line = event.deathMessage();
        event.setCancelled(true);
        if (line != null) {
            Bukkit.broadcast(line);
        }
        BossArena arena = arenaOf(p);
        if (arena != null) {
            arena.onDeath(p);
        } else {
            p.setHealth(1);
            sendHome(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        keepOnVoidDeath(event);
        BossFight fight = fightOf(event.getDamageSource().getCausingEntity());
        if (fight == null) {
            return;
        }
        String name = nameOf(plugin, event.getPlayer().getUniqueId());
        String line = switch (fight.kind.id()) {
            case "gravekeeper" -> name + "님이 센티넬에게 묻혔습니다";
            case "ember_lord" -> name + "님이 네더 타이탄에게 불타 쓰러졌습니다";
            case "void_hunter" -> name + "님이 엔더 리퍼에게 사냥당했습니다";
            default -> name + "님이 " + fight.kind.label() + "에게 당했습니다";
        };
        event.deathMessage(Component.text(line));
    }

    /** Falling into the void near a Void Hunter arena keeps the items and levels (docs/tasks/0036.md 3.5). */
    private void keepOnVoidDeath(PlayerDeathEvent event) {
        Player p = event.getPlayer();
        if (p.getLastDamageCause() == null
            || p.getLastDamageCause().getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.VOID) {
            return;
        }
        for (BossFight fight : fights.values()) {
            if (fight.kind == BossKind.VOID_HUNTER && fight.center.getWorld().equals(p.getWorld())
                && BossFight.horizontal(p.getLocation(), fight.center) <= settings.arenaRadius + 24) {
                event.setKeepInventory(true);
                event.getDrops().clear();
                event.setKeepLevel(true);
                event.setDroppedExp(0);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        lastInput.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        lastInput.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        lastInput.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
        Player joined = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!joined.isOnline()) {
                return;
            }
            BossArena arena = arenaOf(joined);
            if (arena != null) {
                arena.onJoin(joined);
            } else if (ArenaWorld.is(joined.getWorld()) || data.contains("origin." + joined.getUniqueId())) {
                // the run ended (or the server restarted) while they were away
                sendHome(joined);
            }
        }, 5L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (event.getPlayer().isOnline()) {
                deliverPending(event.getPlayer());
            }
        }, 40L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastInput.remove(event.getPlayer().getUniqueId());
        entry.onQuit(event.getPlayer());
        BossArena arena = arenaOf(event.getPlayer());
        if (arena != null) {
            arena.onQuit(event.getPlayer());
        }
    }

    // ---- arena world rules (#36 plan 3) ----

    @EventHandler(ignoreCancelled = true)
    public void onArenaBreak(org.bukkit.event.block.BlockBreakEvent event) {
        if (ArenaWorld.is(event.getBlock().getWorld()) && !bypass(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArenaPlace(org.bukkit.event.block.BlockPlaceEvent event) {
        if (ArenaWorld.is(event.getBlock().getWorld()) && !bypass(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** Boats, minecarts, armour stands and the like. */
    @EventHandler(ignoreCancelled = true)
    public void onArenaEntityPlace(org.bukkit.event.entity.EntityPlaceEvent event) {
        if (ArenaWorld.is(event.getEntity().getWorld()) && (event.getPlayer() == null || !bypass(event.getPlayer()))) {
            event.setCancelled(true);
        }
    }

    /** Item frames and paintings. */
    @EventHandler(ignoreCancelled = true)
    public void onArenaHang(org.bukkit.event.hanging.HangingPlaceEvent event) {
        if (ArenaWorld.is(event.getEntity().getWorld()) && (event.getPlayer() == null || !bypass(event.getPlayer()))) {
            event.setCancelled(true);
        }
    }

    /** What a player throws down goes back to them when the arena closes. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArenaDrop(org.bukkit.event.player.PlayerDropItemEvent event) {
        if (ArenaWorld.is(event.getPlayer().getWorld())) {
            arenaWorld.thrown(event.getItemDrop(), event.getPlayer().getUniqueId());
        }
    }

    /** A loyal trident that finds its thrower down (a spectator) turns into an item. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArenaTridentDrop(org.bukkit.event.entity.EntityDropItemEvent event) {
        if (event.getEntity() instanceof org.bukkit.entity.Trident trident && ArenaWorld.is(trident.getWorld())
            && trident.getOwnerUniqueId() != null) {
            arenaWorld.thrown(event.getItemDrop(), trident.getOwnerUniqueId());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArenaBucket(org.bukkit.event.player.PlayerBucketEmptyEvent event) {
        if (ArenaWorld.is(event.getBlock().getWorld()) && !bypass(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArenaBucketFill(org.bukkit.event.player.PlayerBucketFillEvent event) {
        if (ArenaWorld.is(event.getBlock().getWorld()) && !bypass(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArenaExplode(org.bukkit.event.entity.EntityExplodeEvent event) {
        if (ArenaWorld.is(event.getLocation().getWorld())) {
            event.blockList().clear();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArenaBlockExplode(org.bukkit.event.block.BlockExplodeEvent event) {
        if (ArenaWorld.is(event.getBlock().getWorld())) {
            event.blockList().clear();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArenaBlockChange(org.bukkit.event.entity.EntityChangeBlockEvent event) {
        if (ArenaWorld.is(event.getBlock().getWorld()) && !(event.getEntity() instanceof org.bukkit.entity.FallingBlock)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArenaBurn(org.bukkit.event.block.BlockIgniteEvent event) {
        if (ArenaWorld.is(event.getBlock().getWorld()) && event.getCause() != org.bukkit.event.block.BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL) {
            event.setCancelled(true);
        }
    }

    /** Only what the plugin spawns itself (the boss, its minions, model parts). */
    @EventHandler(ignoreCancelled = true)
    public void onArenaSpawn(org.bukkit.event.entity.CreatureSpawnEvent event) {
        if (ArenaWorld.is(event.getLocation().getWorld())
            && event.getSpawnReason() != org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM
            && event.getSpawnReason() != org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.COMMAND) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArenaGlide(org.bukkit.event.entity.EntityToggleGlideEvent event) {
        if (event.isGliding() && event.getEntity() instanceof Player p && ArenaWorld.is(p.getWorld())) {
            event.setCancelled(true);
            p.sendActionBar(Component.text("아레나에서는 겉날개를 쓸 수 없습니다.", NamedTextColor.RED));
        }
    }

    /** Nobody walks in or out except through the plugin (pearls inside are fine). */
    @EventHandler(ignoreCancelled = true)
    public void onArenaTeleport(org.bukkit.event.player.PlayerTeleportEvent event) {
        Player p = event.getPlayer();
        if (moving.contains(p.getUniqueId()) || bypass(p)) {
            return;
        }
        boolean from = ArenaWorld.is(event.getFrom().getWorld());
        boolean to = event.getTo() != null && ArenaWorld.is(event.getTo().getWorld());
        if (from != to) {
            event.setCancelled(true);
            return;
        }
        if (from && p.getGameMode() != org.bukkit.GameMode.SPECTATOR) {
            BossArena arena = arenaOf(p);
            if (arena != null && BossFight.horizontal(event.getTo(), arena.center) > settings.arenaRadius()) {
                event.setCancelled(true);
            }
        }
    }

    /** Spectators stay near their arena. */
    @EventHandler(ignoreCancelled = true)
    public void onArenaWander(PlayerMoveEvent event) {
        Player p = event.getPlayer();
        if (p.getGameMode() != org.bukkit.GameMode.SPECTATOR || !ArenaWorld.is(p.getWorld()) || bypass(p)) {
            return;
        }
        BossArena arena = arenaOf(p);
        Location to = event.getTo();
        if (arena != null && (BossFight.horizontal(to, arena.center) > settings.arenaRadius() + 6
            || to.getY() < ArenaWorld.FLOOR_Y - 4 || to.getY() > ArenaWorld.FLOOR_Y + settings.arenaHeight + 4)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArenaPortal(org.bukkit.event.player.PlayerPortalEvent event) {
        if (ArenaWorld.is(event.getFrom().getWorld())) {
            event.setCancelled(true);
        }
    }

    /** Ops in creative may build in the arena world (to look at it). */
    private static boolean bypass(Player p) {
        return p.isOp() && p.getGameMode() == org.bukkit.GameMode.CREATIVE;
    }

    // ---- admin ----

    /** /pyundle boss ... */
    public boolean command(CommandSender sender, String[] args) {
        String sub = args.length >= 2 ? args[1].toLowerCase() : "";
        switch (sub) {
            case "seal" -> {
                BossKind kind = args.length >= 3 ? BossKind.of(args[2]) : null;
                int n = args.length >= 4 ? Integer.parseInt(args[3]) : 1;
                Player target = args.length >= 5 ? Bukkit.getPlayerExact(args[4]) : sender instanceof Player p ? p : null;
                if (kind == null || target == null) {
                    sender.sendMessage(Component.text("/pyundle boss seal <gravekeeper|ember_lord|void_hunter> [개수] [플레이어]", NamedTextColor.RED));
                    return true;
                }
                ItemStack seal = BossItems.seal(kind);
                seal.setAmount(Math.max(1, Math.min(16, n)));
                give(target, List.of(seal));
                sender.sendMessage(Component.text(target.getName() + "에게 " + kind.label() + " 인장 " + seal.getAmount() + "개", NamedTextColor.GREEN));
            }
            case "summon" -> {
                BossKind kind = args.length >= 3 ? BossKind.of(args[2]) : null;
                Location at = null;
                if (args.length >= 8) {
                    World world = Bukkit.getWorld(args[7]);
                    if (world != null) {
                        at = new Location(world, Double.parseDouble(args[4]), Double.parseDouble(args[5]), Double.parseDouble(args[6]));
                    }
                } else if (sender instanceof Player p) {
                    at = p.getLocation().add(p.getLocation().getDirection().setY(0).normalize().multiply(8));
                    at.setY(p.getLocation().getY());
                }
                if (kind == null || at == null) {
                    sender.sendMessage(Component.text("/pyundle boss summon <gravekeeper|ember_lord|void_hunter> [인원] [x y z 월드] (장소 조건 무시)", NamedTextColor.RED));
                    return true;
                }
                BossFight fight = startFight(kind, at, null, null);
                if (fight == null) {
                    sender.sendMessage(Component.text("소환 실패 (모델 없음?)", NamedTextColor.RED));
                    return true;
                }
                if (args.length >= 4 && Integer.parseInt(args[3]) > 0) {
                    fight.forcePlayers(Math.max(1, Integer.parseInt(args[3])));
                }
                sender.sendMessage(Component.text(fight.info(), NamedTextColor.GREEN));
            }
            case "enter" -> {
                BossKind kind = args.length >= 3 ? BossKind.of(args[2]) : null;
                Player target = args.length >= 4 ? Bukkit.getPlayerExact(args[3]) : sender instanceof Player p ? p : null;
                if (kind == null || target == null) {
                    sender.sendMessage(Component.text("/pyundle boss enter <gravekeeper|ember_lord|void_hunter> [파티장] (인장 없이 아레나)", NamedTextColor.RED));
                    return true;
                }
                String why = whyNotEnter(target, entrants(target));
                if (why != null) {
                    sender.sendMessage(Component.text(why, NamedTextColor.RED));
                    return true;
                }
                BossArena arena = openArena(target, kind);
                sender.sendMessage(Component.text("아레나 #" + arena.slot + " 열림: " + arena.info(), NamedTextColor.GREEN));
            }
            case "arenas" -> {
                if (arenas.isEmpty()) {
                    sender.sendMessage(Component.text("열린 아레나 없음", NamedTextColor.GRAY));
                }
                for (BossArena arena : arenas) {
                    sender.sendMessage(Component.text(arena.info(), NamedTextColor.YELLOW));
                }
            }
            case "close" -> {
                int n = arenas.size();
                for (BossArena arena : new ArrayList<>(arenas)) {
                    arena.close(BossFight.End.RESET);
                }
                sender.sendMessage(Component.text("아레나 " + n + "개 닫음 (인장 반환)", NamedTextColor.YELLOW));
            }
            case "info" -> {
                if (fights.isEmpty()) {
                    sender.sendMessage(Component.text("진행 중인 보스 없음", NamedTextColor.GRAY));
                }
                for (BossFight fight : fights.values()) {
                    sender.sendMessage(Component.text(fight.info(), NamedTextColor.YELLOW));
                    for (BossFight.Part part : fight.parts()) {
                        sender.sendMessage(Component.text(String.format(" - %s 피해 %.0f, 경기장 %d초%s", part.name, part.damage,
                            part.activeSeconds, part.gaveUp ? ", 포기" : part.contributor ? ", 참가" : ""), NamedTextColor.GRAY));
                    }
                }
            }
            case "health" -> {
                double percent = args.length >= 3 ? Double.parseDouble(args[2]) : 100;
                for (BossFight fight : fights.values()) {
                    fight.setHealthShare(percent / 100.0);
                    sender.sendMessage(Component.text(fight.info(), NamedTextColor.YELLOW));
                }
            }
            case "skill" -> {
                String name = args.length >= 3 ? args[2] : "";
                if (fights.isEmpty()) {
                    sender.sendMessage(Component.text("엔더 드래곤: " + (dragon.force(name) ? name + " 씀" : "드래곤이나 싸우는 사람이 없거나 없는 스킬입니다 (dive, rain, laser)"),
                        NamedTextColor.YELLOW));
                }
                for (BossFight fight : fights.values()) {
                    sender.sendMessage(Component.text(fight.kind.label() + ": " + (fight.brain().force(name) && endGrace(fight) ? name + " 다음에 씀" : "없는 스킬: " + name),
                        NamedTextColor.YELLOW));
                }
            }
            case "reset" -> {
                int n = fights.size();
                for (BossFight fight : new ArrayList<>(fights.values())) {
                    fight.end(BossFight.End.RESET);
                }
                sender.sendMessage(Component.text("보스 " + n + "마리 리셋 (인장 반환)", NamedTextColor.YELLOW));
            }
            case "reload" -> {
                plugin.reloadConfig();
                settings = BossSettings.load(plugin.getConfig());
                rewards = loadRewards();
                dragon.speeds(settings.dragonSpeed, settings.dragonEnragedSpeed);
                sender.sendMessage(Component.text("보스 설정을 다시 불러왔습니다(진행 중인 전투는 다음 전투부터).", NamedTextColor.GREEN));
            }
            case "elite" -> {
                if (!(sender instanceof Player p) || args.length < 3 || EliteMobs.type(args[2]) == null) {
                    sender.sendMessage(Component.text("/pyundle boss elite <" + String.join("|", EliteMobs.kinds()) + ">", NamedTextColor.YELLOW));
                    return true;
                }
                elites.spawn(p.getLocation().add(p.getLocation().getDirection().setY(0).normalize().multiply(4)), args[2]);
                sender.sendMessage(Component.text("강화 몹 소환: " + args[2], NamedTextColor.GREEN));
            }
            case "kit" -> {
                Player target = args.length >= 3 ? Bukkit.getPlayerExact(args[2]) : sender instanceof Player p ? p : null;
                if (target == null) {
                    sender.sendMessage(Component.text("대상 플레이어가 없습니다.", NamedTextColor.RED));
                    return true;
                }
                sender.sendMessage(Component.text(BossTestKit.give(plugin, target), NamedTextColor.GREEN));
            }
            default -> sender.sendMessage(Component.text(
                "/pyundle boss <seal|enter|arenas|close|summon|info|health <퍼센트>|reset|reload|kit [플레이어]>", NamedTextColor.YELLOW));
        }
        return true;
    }

    private static boolean endGrace(BossFight fight) {
        fight.endGrace();
        return true;
    }

}
