package dev.shyunku.pyundlekit.boss;

import dev.shyunku.pyundlekit.social.ItemCodec;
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
 * players who are offline), the 20-hour reward cooldown, giving the seal back on a reset, and admin commands.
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
    private final Map<UUID, BossFight> fights = new HashMap<>();
    private final Map<UUID, BossFight> byEntity = new HashMap<>();
    private final Set<Location> rituals = new HashSet<>();
    private final Map<UUID, Long> lastInput = new HashMap<>();
    private final File dataFile;
    private final YamlConfiguration data;

    public BossService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.settings = BossSettings.load(plugin.getConfig());
        this.dataFile = new File(plugin.getDataFolder(), "boss-data.yml");
        this.data = YamlConfiguration.loadConfiguration(dataFile);
    }

    public void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (Player p : Bukkit.getOnlinePlayers()) {
            lastInput.put(p.getUniqueId(), System.currentTimeMillis());
            deliverPending(p);
        }
    }

    /** Server stop or plugin disable: bosses are not saved; every seal goes back. */
    public void disable() {
        for (BossFight fight : new ArrayList<>(fights.values())) {
            fight.end(BossFight.End.SHUTDOWN);
        }
        save();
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
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null || event.getItem() == null) {
            return;
        }
        BossKind kind = BossItems.sealKind(event.getItem());
        if (kind == null) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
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
                p.sendMessage(Component.text(kind.label() + "가 깨어나고 있습니다...", NamedTextColor.DARK_PURPLE));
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

    private BossFight startFight(BossKind kind, Location center, UUID summoner, ItemStack seal) {
        BossFight fight = new BossFight(plugin, this, kind, center, summoner, seal);
        if (!fight.start()) {
            return null;
        }
        fights.put(fight.id, fight);
        byEntity.put(fight.entity().getUniqueId(), fight);
        fight.broadcast(Component.text(kind.label() + "가 나타났습니다!", NamedTextColor.RED));
        return fight;
    }

    /** Called once by the fight when it ends. */
    void onEnded(BossFight fight, BossFight.End end) {
        fights.remove(fight.id);
        if (fight.entity() != null) {
            byEntity.remove(fight.entity().getUniqueId());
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
    }

    // ---- rewards ----

    private void reward(BossFight fight) {
        List<BossFight.Part> winners = fight.contributors();
        StringJoiner names = new StringJoiner(", ");
        for (BossFight.Part part : winners) {
            names.add(part.name);
        }
        Bukkit.broadcast(Component.text(fight.kind.label() + "를 쓰러뜨렸습니다!" + (winners.isEmpty() ? "" : " 참가: " + names),
            NamedTextColor.GOLD));
        long now = System.currentTimeMillis();
        long cooldown = settings.rewardCooldownHours * 3600_000L;
        for (BossFight.Part part : winners) {
            String key = part.id.toString();
            long until = data.getLong("cooldown." + key, 0);
            Player p = Bukkit.getPlayer(part.id);
            if (until > now) {
                if (p != null) {
                    long hours = Math.max(1, (until - now + 3599_999L) / 3600_000L);
                    p.sendMessage(Component.text("보스 보상은 " + hours + "시간 뒤에 다시 받을 수 있습니다.", NamedTextColor.GRAY));
                }
                continue;
            }
            data.set("cooldown." + key, now + cooldown);
            List<String> first = data.getStringList("firstKill." + key);
            boolean firstKill = !first.contains(fight.kind.id());
            if (firstKill) {
                first.add(fight.kind.id());
                data.set("firstKill." + key, first);
            }
            List<ItemStack> items = drops(fight.kind, firstKill);
            int xp = xp(fight.kind);
            fight.log("reward %s: %d items, %d xp%s", part.name, items.size(), xp, firstKill ? ", first kill" : "");
            if (p != null && p.getWorld() == fight.center.getWorld()) {
                dropFor(p, items);
                p.giveExp(xp);
            } else {
                addPending(part.id, items, xp);
            }
        }
        for (BossFight.Part part : fight.parts()) {
            if (!part.contributor) {
                Player p = Bukkit.getPlayer(part.id);
                if (p != null) {
                    p.sendMessage(Component.text("참가 조건(피해 5% 또는 경기장 안 30초)을 채우지 못해 보상이 없습니다.", NamedTextColor.GRAY));
                }
            }
        }
    }

    /** Items for one player (docs 3.1 / 3.3; numbers marked as proposals in the Gravekeeper design). */
    private static List<ItemStack> drops(BossKind kind, boolean firstKill) {
        List<ItemStack> items = new ArrayList<>();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (firstKill) {
            items.add(BossItems.trophy(kind));
        }
        if (kind == BossKind.GRAVEKEEPER) {
            if (firstKill || random.nextDouble() < 0.25) {
                items.add(BossItems.gravekeeperLantern());
            }
            items.add(new ItemStack(Material.SOUL_SOIL, 8 + random.nextInt(9)));
        }
        return items;
    }

    private static int xp(BossKind kind) {
        if (kind == BossKind.GRAVEKEEPER) {
            return 1000;
        }
        return kind == BossKind.EMBER_LORD ? 1500 : 2500;
    }

    /** At the player's feet; only they can pick it up, it stays 10 minutes. */
    private void dropFor(Player p, List<ItemStack> items) {
        for (ItemStack stack : items) {
            Item item = p.getWorld().dropItem(p.getLocation(), stack, i -> {
                i.setOwner(p.getUniqueId());
                i.setCanMobPickup(false);
                i.setUnlimitedLifetime(true);
                i.setPickupDelay(10);
            });
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (item.isValid()) {
                    item.remove();
                }
            }, settings.rewardDespawnSeconds * 20L);
        }
    }

    private void giveSeal(UUID who, ItemStack seal) {
        Player p = Bukkit.getPlayer(who);
        if (p != null) {
            give(p, List.of(seal));
            p.sendMessage(Component.text("소환 인장을 돌려받았습니다.", NamedTextColor.GRAY));
        } else {
            addPending(who, List.of(seal), 0);
        }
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

    private void deliverPending(Player p) {
        String key = "pending." + p.getUniqueId();
        if (!data.contains(key)) {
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
        save();
        give(p, items);
        if (xp > 0) {
            p.giveExp(xp);
        }
    }

    private static void give(Player p, List<ItemStack> items) {
        if (items.isEmpty()) {
            return;
        }
        p.getInventory().addItem(items.toArray(ItemStack[]::new)).values()
            .forEach(left -> p.getWorld().dropItem(p.getLocation(), left, i -> i.setOwner(p.getUniqueId())));
    }

    private void save() {
        try {
            data.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("[boss] could not save boss-data.yml: " + e.getMessage());
        }
    }

    // ---- the boss entity ----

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
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        keepOnVoidDeath(event);
        BossFight fight = fightOf(event.getDamageSource().getCausingEntity());
        if (fight == null) {
            return;
        }
        String name = event.getPlayer().getName();
        String line = switch (fight.kind.id()) {
            case "gravekeeper" -> name + "님이 무덤지기에게 묻혔습니다";
            case "ember_lord" -> name + "님이 잿불 군주에게 불타 쓰러졌습니다";
            case "void_hunter" -> name + "님이 공허의 사냥꾼에게 사냥당했습니다";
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
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (event.getPlayer().isOnline()) {
                deliverPending(event.getPlayer());
            }
        }, 40L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastInput.remove(event.getPlayer().getUniqueId());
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
            case "info" -> {
                if (fights.isEmpty()) {
                    sender.sendMessage(Component.text("진행 중인 보스 없음", NamedTextColor.GRAY));
                }
                for (BossFight fight : fights.values()) {
                    sender.sendMessage(Component.text(fight.info(), NamedTextColor.YELLOW));
                    for (BossFight.Part part : fight.parts()) {
                        sender.sendMessage(Component.text(String.format(" - %s 피해 %.0f, 경기장 %d초%s", part.name, part.damage,
                            part.activeSeconds, part.contributor ? ", 참가" : ""), NamedTextColor.GRAY));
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
                sender.sendMessage(Component.text("보스 설정을 다시 불러왔습니다(진행 중인 전투는 다음 전투부터).", NamedTextColor.GREEN));
            }
            case "kit" -> {
                Player target = args.length >= 3 ? Bukkit.getPlayerExact(args[2]) : sender instanceof Player p ? p : null;
                if (target == null) {
                    sender.sendMessage(Component.text("대상 플레이어가 없습니다.", NamedTextColor.RED));
                    return true;
                }
                sender.sendMessage(Component.text(BossTestKit.give(plugin, target), NamedTextColor.GREEN));
            }
            case "cooldown" -> {
                Player target = args.length >= 3 ? Bukkit.getPlayerExact(args[2]) : sender instanceof Player p ? p : null;
                if (target != null) {
                    data.set("cooldown." + target.getUniqueId(), null);
                    save();
                    sender.sendMessage(Component.text(target.getName() + " 보스 보상 대기 초기화", NamedTextColor.GREEN));
                }
            }
            default -> sender.sendMessage(Component.text(
                "/pyundle boss <seal|summon|info|health <퍼센트>|reset|reload|cooldown [플레이어]|kit [플레이어]>", NamedTextColor.YELLOW));
        }
        return true;
    }
}
