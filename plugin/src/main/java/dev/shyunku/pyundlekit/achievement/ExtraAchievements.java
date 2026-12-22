package dev.shyunku.pyundlekit.achievement;

import dev.shyunku.pyundlekit.PyundleKitPlugin;
import dev.shyunku.pyundlekit.ore.OreItems;
import io.papermc.paper.event.block.BeaconActivatedEvent;
import io.papermc.paper.event.player.PlayerTradeEvent;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Beacon;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Jukebox;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Beehive;
import org.bukkit.block.data.type.Cake;
import org.bukkit.block.data.type.Vault;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.AbstractSkeleton;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Camel;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Snowman;
import org.bukkit.entity.Spider;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDispenseLootEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.EntityTameEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PiglinBarterEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.SmithItemEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerEggThrowEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemBreakEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.raid.RaidFinishEvent;
import org.bukkit.event.weather.LightningStrikeEvent;
import org.bukkit.generator.structure.GeneratedStructure;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;

/**
 * The achievements added in the 0.2 review (docs/designs/previous/achievements-review.html, round 1).
 * Kept apart from AchievementService: this class only decides when a stat moves and leaves
 * storing, unlocking and announcing to the service.
 */
public final class ExtraAchievements implements Listener {
    private static final Set<String> STRUCTURE_ACHIEVEMENTS = Set.of(
        "ancient_city", "stronghold", "mansion", "monument", "bastion_remnant", "end_city"
    );
    private static final Map<String, String> STRUCTURE_STATS = Map.of(
        "ancient_city", "ancient_city",
        "stronghold", "stronghold",
        "mansion", "woodland_mansion",
        "monument", "ocean_monument",
        "bastion_remnant", "bastion",
        "end_city", "end_city"
    );
    private static final Set<EntityType> BOSSES = Set.of(
        EntityType.WITHER, EntityType.ENDER_DRAGON, EntityType.WARDEN, EntityType.ELDER_GUARDIAN
    );
    private static final Set<Material> PICKAXES = Set.of(
        Material.WOODEN_PICKAXE, Material.STONE_PICKAXE, Material.COPPER_PICKAXE, Material.IRON_PICKAXE,
        Material.GOLDEN_PICKAXE, Material.DIAMOND_PICKAXE, Material.NETHERITE_PICKAXE
    );
    private static final Set<Material> GOLD_ARMOR = Set.of(
        Material.GOLDEN_HELMET, Material.GOLDEN_CHESTPLATE, Material.GOLDEN_LEGGINGS, Material.GOLDEN_BOOTS
    );
    private static final double MEET_DISTANCE = 10.0D;

    private final PyundleKitPlugin plugin;
    private final AchievementService service;
    private final PlacedBlocks placedBlocks;
    private final NamespacedKey ownerKey;
    private final NamespacedKey eggByKey;
    private final NamespacedKey jockeyKey;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();
    private final Map<String, UUID> brewingOpeners = new HashMap<>();
    private final Map<UUID, BrushTarget> brushTargets = new HashMap<>();
    private final Deque<EggHatch> eggHatches = new ArrayDeque<>();
    private final Map<UUID, Set<UUID>> bossDamagers = new HashMap<>();
    private final Map<UUID, Long> endBedClicks = new HashMap<>();
    private final Map<UUID, UUID> piglinFeeders = new HashMap<>();
    private final Map<String, CakeProgress> cakes = new HashMap<>();
    private int tickCount;

    public ExtraAchievements(PyundleKitPlugin plugin, AchievementService service, PlacedBlocks placedBlocks) {
        this.plugin = plugin;
        this.service = service;
        this.placedBlocks = placedBlocks;
        this.ownerKey = new NamespacedKey(plugin, "owner");
        this.eggByKey = new NamespacedKey(plugin, "egg_by");
        this.jockeyKey = new NamespacedKey(plugin, "jockey");
    }

    // ------------------------------------------------------------------ helpers

    private boolean ok(Player player) {
        return player != null && plugin.isAchievementEligible(player) && service.isTracked(player);
    }

    private State state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), ignored -> new State());
    }

    /** Marks a one-off achievement stat, skipping the database once it is known to be done. */
    private void mark(Player player, String statKey) {
        if (!ok(player)) {
            return;
        }
        State state = state(player);
        if (state.marked.add(statKey)) {
            service.markStat(player, statKey);
        }
    }

    private void add(Player player, String statKey, long delta) {
        if (ok(player) && delta > 0L) {
            service.addStat(player, statKey, delta);
        }
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    private static boolean within(Long at, long millis) {
        return at != null && now() - at <= millis;
    }

    private static String blockKey(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private Player nearestTracked(Location location, double radius) {
        Player best = null;
        double bestDistance = radius * radius;
        if (location.getWorld() == null) {
            return null;
        }
        for (Player player : location.getWorld().getPlayers()) {
            if (!ok(player)) {
                continue;
            }
            double distance = player.getLocation().distanceSquared(location);
            if (distance <= bestDistance) {
                bestDistance = distance;
                best = player;
            }
        }
        return best;
    }

    private static Entity damagerOf(EntityDamageEvent cause) {
        return cause instanceof EntityDamageByEntityEvent byEntity ? byEntity.getDamager() : null;
    }

    /** The damager, or the shooter of a projectile damager. */
    private static Entity sourceOf(Entity damager) {
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
            return shooter;
        }
        return damager;
    }

    private static Player playerSource(Entity damager) {
        return sourceOf(damager) instanceof Player player ? player : null;
    }

    private static String plain(Component component) {
        return component == null ? "" : PlainTextComponentSerializer.plainText().serialize(component);
    }

    // ------------------------------------------------------------------ periodic checks

    /** Runs every second. */
    public void tick() {
        tickCount++;
        List<Player> players = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (ok(player)) {
                players.add(player);
            }
        }

        for (Player player : players) {
            State state = state(player);
            trackDistances(player, state);
            trackSurvival(player, state);
            trackWardenChase(player, state);
            if (tickCount % 5 == 0) {
                checkSurroundings(player, state);
                scanInventory(player);
            }
            if (tickCount % 30 == 0) {
                checkSheep(player);
            }
            if (tickCount % 60 == 0) {
                minuteChecks(player, state);
            }
        }

        trackRevives(players);
        if (tickCount % 2 == 0) {
            checkMeetings(players);
        }
        if (tickCount % 30 == 0) {
            checkNeighbourBeds(players);
            pruneGlobalState();
        }
    }

    private void pruneGlobalState() {
        long cutoff = now() - 60_000L;
        brushTargets.values().removeIf(target -> target.at < cutoff);
        endBedClicks.values().removeIf(at -> at < cutoff);
        bossDamagers.keySet().removeIf(id -> Bukkit.getEntity(id) == null);
        piglinFeeders.keySet().removeIf(id -> Bukkit.getEntity(id) == null);
        cakes.values().removeIf(cake -> cake.at < now() - 600_000L);
        while (!eggHatches.isEmpty() && eggHatches.peekFirst().tick < Bukkit.getCurrentTick() - 40) {
            eggHatches.removeFirst();
        }
    }

    private void trackDistances(Player player, State state) {
        Location location = player.getLocation();
        Location last = state.lastLocation;
        state.lastLocation = location;
        if (last == null || last.getWorld() == null || !last.getWorld().equals(location.getWorld())) {
            return;
        }
        double moved = last.distance(location);
        if (moved <= 0.05D || moved > 80.0D) {
            return;
        }

        if (player.isGliding()) {
            state.glide += moved;
            if (state.glide >= 10.0D) {
                long whole = (long) state.glide;
                state.glide -= whole;
                add(player, "elytra_distance", whole);
            }
        }

        Entity vehicle = player.getVehicle();
        if (vehicle == null) {
            return;
        }
        List<Entity> passengers = vehicle.getPassengers();
        boolean driver = !passengers.isEmpty() && passengers.get(0).equals(player);
        if (driver && (vehicle instanceof Boat || vehicle instanceof Camel)
            && passengers.stream().anyMatch(other -> other instanceof Player && !other.equals(player))) {
            state.carry += moved;
            if (state.carry >= 10.0D) {
                long whole = (long) state.carry;
                state.carry -= whole;
                add(player, "carry_distance", whole);
            }
        }
        if (driver && vehicle instanceof Boat && !vehicle.isInWater()) {
            Material below = vehicle.getLocation().clone().subtract(0.0D, 0.3D, 0.0D).getBlock().getType();
            if (below != Material.WATER && below != Material.BUBBLE_COLUMN && below.isSolid()) {
                state.boatLand += moved;
                if (state.boatLand >= 10.0D) {
                    long whole = (long) state.boatLand;
                    state.boatLand -= whole;
                    add(player, "boat_land_distance", whole);
                }
            }
        }
    }

    private void trackSurvival(Player player, State state) {
        if (player.isDead()) {
            return;
        }

        if (state.lavaTouched && player.getFireTicks() <= 0 && !isInLava(player)) {
            state.lavaTouched = false;
            mark(player, "lava_escape");
        }

        if (state.halfHeartAt != null && now() - state.halfHeartAt >= 60_000L) {
            state.halfHeartAt = null;
            mark(player, "half_heart_escape");
        }

        if (player.getFoodLevel() <= 0) {
            if (++state.starvingSeconds >= 30) {
                mark(player, "starving_survive");
            }
        } else {
            state.starvingSeconds = 0;
        }

        if (state.clutchArmedAt != null) {
            long elapsed = now() - state.clutchArmedAt;
            if (elapsed > 6_000L) {
                state.clutchArmedAt = null;
            } else if (elapsed >= 300L && (player.isOnGround() || player.isInWater())) {
                state.clutchArmedAt = null;
                mark(player, "water_bucket_clutch");
            }
        }

        if (player.getWorld().getEnvironment() == World.Environment.NETHER) {
            if (++state.netherSeconds >= 30 * 60) {
                mark(player, "nether_lost");
            }
        } else {
            state.netherSeconds = 0;
        }

        trackNakedNight(player, state);
    }

    private static boolean isInLava(Player player) {
        Material feet = player.getLocation().getBlock().getType();
        Material eyes = player.getEyeLocation().getBlock().getType();
        return feet == Material.LAVA || eyes == Material.LAVA;
    }

    /** 알몸 캠핑: from dusk to dawn of one night, outdoors, no armor, not sleeping. */
    private void trackNakedNight(Player player, State state) {
        World world = player.getWorld();
        if (world.getEnvironment() != World.Environment.NORMAL) {
            state.nakedNight = null;
            return;
        }
        long time = world.getTime();
        long day = world.getFullTime() / 24000L;
        boolean night = time >= 13000L && time < 23000L;
        boolean exposed = !player.isSleeping() && hasNoArmor(player.getInventory())
            && world.getHighestBlockYAt(player.getLocation()) <= player.getLocation().getBlockY();

        if (night) {
            if (state.nakedNight == null && time < 13300L && exposed) {
                state.nakedNight = day;
            } else if (state.nakedNight != null && (!exposed || state.nakedNight != day)) {
                state.nakedNight = -1L;
            }
            return;
        }
        if (state.nakedNight != null && state.nakedNight >= 0L
            && ((time >= 23000L && state.nakedNight == day) || (time < 13000L && state.nakedNight == day - 1L))) {
            mark(player, "naked_night");
        }
        state.nakedNight = null;
    }

    private static boolean hasNoArmor(PlayerInventory inventory) {
        for (ItemStack armor : inventory.getArmorContents()) {
            if (armor != null && !armor.getType().isAir()) {
                return false;
            }
        }
        return true;
    }

    private void trackWardenChase(Player player, State state) {
        if (state.wardenId == null) {
            return;
        }
        Entity warden = Bukkit.getEntity(state.wardenId);
        long elapsed = now() - state.wardenChaseAt;
        if (warden == null || warden.isDead() || elapsed > 180_000L || state.wardenHit) {
            state.wardenId = null;
            return;
        }
        if (elapsed >= 3_000L && warden.getWorld().equals(player.getWorld())
            && warden.getLocation().distanceSquared(player.getLocation()) >= 30.0D * 30.0D) {
            state.wardenId = null;
            mark(player, "warden_escape");
        }
    }

    /** Every 5 seconds: structures, biomes, heights, distance from origin, dancing parrots. */
    private void checkSurroundings(Player player, State state) {
        Location location = player.getLocation();
        World world = location.getWorld();
        if (world == null) {
            return;
        }

        for (GeneratedStructure structure : location.getChunk().getStructures()) {
            String key = structure.getStructure().getKey().getKey();
            if (!STRUCTURE_ACHIEVEMENTS.contains(key)) {
                continue;
            }
            BoundingBox box = structure.getBoundingBox();
            if (box.contains(location.toVector())) {
                mark(player, STRUCTURE_STATS.get(key));
            }
        }

        String biome = location.getBlock().getBiome().getKey().getKey();
        if (state.seenBiomes.add(biome)) {
            service.addToSet(player, "biome", biome, "unique_biomes");
        }
        switch (biome) {
            case "pale_garden" -> mark(player, "pale_garden");
            case "badlands", "eroded_badlands", "wooded_badlands" -> mark(player, "biome_badlands");
            case "ice_spikes" -> mark(player, "biome_ice_spikes");
            default -> {
            }
        }

        if (world.getEnvironment() == World.Environment.NETHER && location.getY() >= 128.0D) {
            mark(player, "nether_roof");
        }
        if (AchievementRules.isFarFromOrigin(location.getX(), location.getZ(), 100_000.0D)) {
            mark(player, "far_lands");
        }

        for (Entity entity : player.getNearbyEntities(10.0D, 6.0D, 10.0D)) {
            if (entity instanceof Parrot parrot && parrot.isTamed() && parrot.isDancing()
                && parrot.getOwner() != null && parrot.getOwner().getUniqueId().equals(player.getUniqueId())) {
                mark(player, "parrot_dance");
                break;
            }
        }
    }

    private void scanInventory(Player player) {
        State state = state(player);
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null || item.getType().isAir()) {
                continue;
            }
            Material type = item.getType();
            switch (type) {
                case ELYTRA -> mark(player, "elytra_find");
                case HEAVY_CORE -> mark(player, "heavy_core");
                case DRAGON_EGG -> mark(player, "dragon_egg");
                default -> {
                    if (AchievementRules.isPotterySherd(type.name()) && state.seenSherds.add(type.name())) {
                        service.addToSet(player, "sherd", type.name(), "unique_sherds");
                    }
                }
            }
        }
    }

    private void checkSheep(Player player) {
        Set<DyeColor> colors = new HashSet<>();
        for (Entity entity : player.getNearbyEntities(32.0D, 16.0D, 32.0D)) {
            if (entity instanceof Sheep sheep && sheep.getColor() != null) {
                colors.add(sheep.getColor());
            }
        }
        if (colors.size() >= DyeColor.values().length) {
            mark(player, "sheep_rainbow");
        }
    }

    /** Every minute: days played, alone time, the first spawn, the respawn point. */
    private void minuteChecks(Player player, State state) {
        service.raiseStat(player, "unique_days", service.countStatsByPrefix(player, "playtime_day:"));

        if (service.getStat(player, "first_meet") <= 0L) {
            service.addStat(player, "alone_seconds", 60L);
            if (service.getStat(player, "alone_seconds") >= AchievementRules.ALONE_SECONDS) {
                mark(player, "spawn_alone_day1");
            }
        }

        Location location = player.getLocation();
        if (location.getWorld() != null && location.getWorld().getEnvironment() == World.Environment.NORMAL) {
            if (service.getStat(player, "first_spawn_set") <= 0L) {
                service.putStat(player, "first_spawn_x", location.getBlockX());
                service.putStat(player, "first_spawn_z", location.getBlockZ());
                service.putStat(player, "first_spawn_set", 1L);
            } else if (AchievementRules.isFarFromOrigin(service.getStat(player, "first_spawn_x"), service.getStat(player, "first_spawn_z"), 300.0D)
                && !AchievementRules.isFarFromOrigin(location.getX(), location.getZ(), 100.0D)) {
                mark(player, "find_home");
            }
        }

        Location respawn = player.getPotentialRespawnLocation();
        if (respawn == null || respawn.getWorld() == null) {
            service.putStat(player, "home_pos", 0L);
        } else {
            long position = Objects.hash(respawn.getWorld().getUID(), respawn.getBlockX(), respawn.getBlockY(), respawn.getBlockZ()) | 1L;
            long today = LocalDate.now(service.getActivityZoneId()).toEpochDay();
            if (service.getStat(player, "home_pos") != position) {
                service.putStat(player, "home_pos", position);
                service.putStat(player, "home_since", today);
            } else if (today - service.getStat(player, "home_since") >= 100L) {
                mark(player, "home_base_100d");
            }
        }
    }

    private void checkMeetings(List<Player> players) {
        for (int i = 0; i < players.size(); i++) {
            Player left = players.get(i);
            for (int j = i + 1; j < players.size(); j++) {
                Player right = players.get(j);
                if (!left.getWorld().equals(right.getWorld())
                    || left.getLocation().distanceSquared(right.getLocation()) > MEET_DISTANCE * MEET_DISTANCE) {
                    continue;
                }
                meet(left, right);
                meet(right, left);
            }
        }
    }

    private void meet(Player player, Player other) {
        State state = state(player);
        if (!state.met.add(other.getUniqueId())) {
            return;
        }
        mark(player, "first_meet");
        service.recordGreet(player, other);
        if (service.addToSet(player, "met", other.getUniqueId().toString(), "met_count")) {
            checkMetEveryone(player);
        }
    }

    private void checkMetEveryone(Player player) {
        Set<OfflinePlayer> members = Bukkit.getWhitelistedPlayers();
        if (members.size() < 2) {
            return;
        }
        for (OfflinePlayer member : members) {
            if (member.getUniqueId().equals(player.getUniqueId())) {
                continue;
            }
            if (!service.hasSetMember(player, "met", member.getUniqueId().toString())) {
                return;
            }
        }
        mark(player, "meet_all");
    }

    private void checkNeighbourBeds(List<Player> players) {
        for (int i = 0; i < players.size(); i++) {
            Location left = players.get(i).getPotentialRespawnLocation();
            if (left == null || left.getWorld() == null) {
                continue;
            }
            for (int j = i + 1; j < players.size(); j++) {
                Location right = players.get(j).getPotentialRespawnLocation();
                if (right != null && left.getWorld().equals(right.getWorld()) && left.distanceSquared(right) <= 8.0D * 8.0D) {
                    mark(players.get(i), "same_bed_area");
                    mark(players.get(j), "same_bed_area");
                }
            }
        }
    }

    /** 심폐소생술: stay within 5 blocks of a player at 3 HP or less, and both are alive 30 seconds later. */
    private void trackRevives(List<Player> players) {
        for (Player target : players) {
            if (target.isDead() || target.getHealth() > 3.0D) {
                continue;
            }
            for (Player helper : players) {
                if (!helper.equals(target) && helper.getWorld().equals(target.getWorld())
                    && helper.getLocation().distanceSquared(target.getLocation()) <= 5.0D * 5.0D) {
                    state(helper).revives.putIfAbsent(target.getUniqueId(), now());
                }
            }
        }
        for (Player helper : players) {
            Iterator<Map.Entry<UUID, Long>> iterator = state(helper).revives.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<UUID, Long> entry = iterator.next();
                Player target = Bukkit.getPlayer(entry.getKey());
                if (target == null || target.isDead() || helper.isDead()) {
                    iterator.remove();
                } else if (now() - entry.getValue() >= 30_000L) {
                    iterator.remove();
                    if (target.getWorld().equals(helper.getWorld())
                        && target.getLocation().distanceSquared(helper.getLocation()) <= 10.0D * 10.0D) {
                        mark(helper, "revive");
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ blocks

    /** HIGHEST so the placed-block mark is still there (AchievementListener clears it at MONITOR). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (!ok(player)) {
            return;
        }
        Block block = event.getBlock();
        boolean natural = !placedBlocks.isPlaced(block);
        Material type = block.getType();
        State state = state(player);
        state.lastNaturalBreak = natural ? blockKey(block) : null;

        if (type == Material.CREAKING_HEART) {
            mark(player, "creaking_heart");
            boolean creakingNearby = !block.getWorld().getNearbyEntities(block.getLocation(), 24.0D, 16.0D, 24.0D,
                entity -> entity.getType() == EntityType.CREAKING).isEmpty();
            if (creakingNearby && !within(state.lastCreakingHitAt, 60_000L)) {
                mark(player, "creaking_escape");
            }
        }
        if (!natural) {
            return;
        }
        switch (type) {
            case DEEPSLATE_DIAMOND_ORE -> add(player, "deepslate_diamond_mine", 1L);
            case NETHER_GOLD_ORE -> add(player, "nether_gold_mine", 1L);
            case NETHER_QUARTZ_ORE -> add(player, "quartz_mine", 1L);
            case AMETHYST_CLUSTER -> add(player, "amethyst_mine", 1L);
            case PUMPKIN -> add(player, "pumpkin_harvest", 1L);
            default -> {
            }
        }
        if (block.getY() < -50) {
            add(player, "deep_block_break", 1L);
        }
        if (block.getRelative(BlockFace.DOWN).getType() == Material.BEDROCK) {
            mark(player, "bedrock_touch");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        if (!ok(player) || !blockKey(event.getBlock()).equals(state(player).lastNaturalBreak)) {
            return;
        }
        Material broken = event.getBlockState().getType();
        int diamonds = 0;
        int flint = 0;
        for (Item item : event.getItems()) {
            ItemStack stack = item.getItemStack();
            if (stack.getType() == Material.DIAMOND) {
                diamonds += stack.getAmount();
            } else if (stack.getType() == Material.FLINT) {
                flint += stack.getAmount();
            }
        }
        if ((broken == Material.DIAMOND_ORE || broken == Material.DEEPSLATE_DIAMOND_ORE) && diamonds >= 4
            && player.getInventory().getItemInMainHand().getEnchantmentLevel(Enchantment.FORTUNE) >= 3) {
            mark(player, "fortune_jackpot");
        }
        if (broken == Material.GRAVEL && flint > 0) {
            add(player, "gravel_flint", flint);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (!ok(player)) {
            return;
        }
        Block block = event.getBlockPlaced();
        Material type = block.getType();
        if (type == Material.PISTON || type == Material.STICKY_PISTON) {
            add(player, "piston_place", 1L);
        }
        if (AchievementRules.isGlass(type.name())) {
            add(player, "glass_place", 1L);
        }
        if (type == Material.CRAFTER && block.getState() instanceof TileState tile) {
            tile.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, player.getUniqueId().toString());
            tile.update();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCrafterCraft(CrafterCraftEvent event) {
        if (!(event.getBlock().getState() instanceof TileState tile)) {
            return;
        }
        String owner = tile.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        if (owner == null) {
            return;
        }
        Player player = Bukkit.getPlayer(UUID.fromString(owner));
        add(player, "crafter_craft", event.getResult().getAmount());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLootDispense(BlockDispenseLootEvent event) {
        Player player = event.getPlayer();
        if (!ok(player) || event.getBlock().getType() != Material.VAULT) {
            return;
        }
        if (event.getBlock().getBlockData() instanceof Vault vault && vault.isOminous()) {
            mark(player, "ominous_vault");
        } else {
            mark(player, "trial_first");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBeaconActivated(BeaconActivatedEvent event) {
        Beacon beacon = event.getBeacon();
        Player player = nearestTracked(beacon.getLocation(), 16.0D);
        if (player != null) {
            markBeacon(player, beacon.getTier());
        }
    }

    private void markBeacon(Player player, int tier) {
        if (tier >= 1) {
            mark(player, "beacon");
        }
        if (tier >= 4) {
            mark(player, "beacon_max");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSignChange(SignChangeEvent event) {
        for (Component line : event.lines()) {
            if (!plain(line).isBlank()) {
                add(event.getPlayer(), "sign_write", 1L);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ interaction

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Block block = event.getClickedBlock();
        if (!ok(player) || block == null || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Material type = block.getType();
        ItemStack held = player.getInventory().getItemInMainHand();
        Material heldType = held.getType();

        if (type == Material.NOTE_BLOCK && (event.getAction() == Action.LEFT_CLICK_BLOCK || event.getAction() == Action.RIGHT_CLICK_BLOCK)) {
            add(player, "note_block_play", 1L);
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        if (Tag.BEDS.isTagged(type) && block.getWorld().getEnvironment() == World.Environment.THE_END) {
            endBedClicks.put(player.getUniqueId(), now());
        }
        if (heldType == Material.BRUSH && (type == Material.SUSPICIOUS_SAND || type == Material.SUSPICIOUS_GRAVEL)) {
            brushTargets.put(player.getUniqueId(), new BrushTarget(block.getLocation().add(0.5D, 0.5D, 0.5D), now()));
        }
        if (heldType == Material.HONEYCOMB && AchievementRules.isOxidizedCopper(type.name())) {
            mark(player, "copper_age");
        }
        if (heldType == Material.GLASS_BOTTLE && block.getBlockData() instanceof Beehive hive
            && hive.getHoneyLevel() >= hive.getMaximumHoneyLevel()) {
            add(player, "honey_bottle", 1L);
        }
        if (type == Material.BEACON && block.getState() instanceof Beacon beacon) {
            markBeacon(player, beacon.getTier());
        }
        if (type == Material.JUKEBOX && AchievementRules.isMusicDisc(heldType.name())
            && block.getState() instanceof Jukebox jukebox && !jukebox.hasRecord()) {
            String disc = heldType.name();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (block.getState() instanceof Jukebox after && after.hasRecord() && ok(player)) {
                    service.addToSet(player, "disc", disc, "unique_discs");
                }
            });
        }
        if (type == Material.CAKE && block.getBlockData() instanceof Cake cake && player.getFoodLevel() < 20) {
            trackCakeBite(player, block, cake.getBites());
        }
    }

    /** 생일 축하해 / 혼자 먹는 생일 케이크: one player eats all seven slices of a cake. */
    private void trackCakeBite(Player player, Block block, int bitesBefore) {
        String key = blockKey(block);
        Bukkit.getScheduler().runTask(plugin, () -> {
            boolean eaten = block.getType() == Material.AIR
                || (block.getBlockData() instanceof Cake after && after.getBites() > bitesBefore);
            if (!eaten || !ok(player)) {
                return;
            }
            CakeProgress progress = cakes.get(key);
            if (progress == null || !progress.player.equals(player.getUniqueId()) || progress.slices != bitesBefore) {
                progress = new CakeProgress(player.getUniqueId());
                progress.slices = bitesBefore == 0 ? 0 : -100;
                cakes.put(key, progress);
            }
            progress.slices++;
            progress.at = now();
            if (block.getType() == Material.AIR) {
                cakes.remove(key);
                if (progress.slices >= 7) {
                    mark(player, "cake");
                    boolean alone = player.getWorld().getPlayers().stream()
                        .noneMatch(other -> !other.equals(player) && other.getLocation().distanceSquared(player.getLocation()) <= 32.0D * 32.0D);
                    if (alone) {
                        mark(player, "eat_cake_alone");
                    }
                }
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        if (!ok(player)) {
            return;
        }
        Entity entity = event.getRightClicked();
        ItemStack held = event.getHand() == EquipmentSlot.OFF_HAND
            ? player.getInventory().getItemInOffHand()
            : player.getInventory().getItemInMainHand();
        Material heldType = held.getType();

        if (heldType == Material.NAME_TAG && held.hasItemMeta() && held.getItemMeta().hasDisplayName()) {
            String name = plain(held.getItemMeta().displayName());
            if (entity.getType() == EntityType.PIG && (name.equals("Dinnerbone") || name.equals("Grumm"))) {
                mark(player, "rename_pig_dinnerbone");
            }
            if (entity.getType() == EntityType.SHEEP && name.equals("jeb_")) {
                mark(player, "jeb_sheep");
            }
        }
        if (entity instanceof Wolf wolf && heldType == Material.WOLF_ARMOR && wolf.isTamed()
            && wolf.getOwner() != null && wolf.getOwner().getUniqueId().equals(player.getUniqueId())) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (wolf.getEquipment().getItem(EquipmentSlot.BODY).getType() == Material.WOLF_ARMOR) {
                    mark(player, "wolf_armor");
                }
            });
        }
        if (entity instanceof ItemFrame frame && heldType == Material.FILLED_MAP && frame.getItem().getType().isAir()) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (frame.isValid() && frame.getItem().getType() == Material.FILLED_MAP) {
                    add(player, "map_frame", 1L);
                }
            });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMount(EntityMountEvent event) {
        if (!(event.getEntity() instanceof Player player) || !ok(player)) {
            return;
        }
        Entity mount = event.getMount();
        if (mount.getType() == EntityType.HAPPY_GHAST) {
            mark(player, "happy_ghast");
        }
        if (mount instanceof Camel camel) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                List<Player> riders = camel.getPassengers().stream()
                    .filter(Player.class::isInstance).map(Player.class::cast).toList();
                if (riders.size() >= 2) {
                    riders.forEach(rider -> mark(rider, "mount_camel"));
                }
            });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (event.getInventory().getType() == InventoryType.BREWING
            && event.getInventory().getLocation() != null
            && event.getPlayer() instanceof Player player) {
            brewingOpeners.put(blockKey(event.getInventory().getLocation().getBlock()), player.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBrew(BrewEvent event) {
        UUID opener = brewingOpeners.get(blockKey(event.getBlock()));
        Player player = opener == null ? null : Bukkit.getPlayer(opener);
        long potions = event.getResults().stream().filter(item -> item != null && !item.getType().isAir()).count();
        add(player, "brew_count", potions);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnvilTake(InventoryClickEvent event) {
        if (event.getInventory().getType() != InventoryType.ANVIL || event.getRawSlot() != 2
            || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        ItemStack result = event.getCurrentItem();
        if (result != null && result.hasItemMeta() && result.getItemMeta().hasDisplayName()
            && plain(result.getItemMeta().displayName()).contains("ㅋㅋㅋ")) {
            mark(player, "anvil_rename_shame");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSmith(SmithItemEvent event) {
        ItemStack result = event.getInventory().getResult();
        if (event.getWhoClicked() instanceof Player player && result != null && result.getType() == Material.NETHERITE_PICKAXE
            && OreItems.id(result) == null) {
            mark(player, "netherite_tool");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (event.getWhoClicked() instanceof Player player && event.getRecipe().getResult().getType() == Material.RECOVERY_COMPASS) {
            mark(player, "lost_compass");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemBreak(PlayerItemBreakEvent event) {
        if (PICKAXES.contains(event.getBrokenItem().getType())) {
            add(event.getPlayer(), "pickaxe_break", 1L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBedEnter(PlayerBedEnterEvent event) {
        if (event.getBedEnterResult() != PlayerBedEnterEvent.BedEnterResult.OK) {
            return;
        }
        Block bed = event.getBed();
        int flowers = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (Tag.FLOWERS.isTagged(bed.getRelative(dx, dy, dz).getType())) {
                        flowers++;
                    }
                }
            }
        }
        if (flowers >= 4) {
            mark(event.getPlayer(), "sleep_on_flowers");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        Player player = event.getPlayer();
        if (ok(player) && event.getBucket() == Material.WATER_BUCKET && player.getFallDistance() >= 20.0F) {
            state(player).clutchArmedAt = now();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.ENDER_PEARL && ok(event.getPlayer())) {
            state(event.getPlayer()).pearlAt = now();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        State state = states.get(event.getPlayer().getUniqueId());
        if (state == null || state.windJumpUntil < now() || event.getTo() == null) {
            return;
        }
        if (event.getTo().getY() - state.windJumpStartY >= 10.0D) {
            state.windJumpUntil = 0L;
            mark(event.getPlayer(), "wind_charge_jump");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        states.remove(event.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ items

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        Item item = event.getItem();
        ItemStack stack = item.getItemStack();
        UUID thrower = item.getThrower();

        if (event.getEntity().getType() == EntityType.PIGLIN && thrower != null && stack.getType() == Material.GOLD_INGOT) {
            piglinFeeders.put(event.getEntity().getUniqueId(), thrower);
            return;
        }
        if (!(event.getEntity() instanceof Player player) || !ok(player)) {
            return;
        }

        if (thrower != null && !thrower.equals(player.getUniqueId())) {
            Player giver = Bukkit.getPlayer(thrower);
            if (ok(giver)) {
                add(giver, "give_item", 1L);
                if (stack.getType() == Material.DIAMOND) {
                    mark(giver, "give_diamond");
                }
            }
        }
        if (thrower == null && stack.getType() == Material.ARMADILLO_SCUTE) {
            add(player, "armadillo_scute", stack.getAmount());
        }

        State state = state(player);
        if (state.deathLocation != null && within(state.deathAt, 5 * 60_000L)
            && item.getWorld().equals(state.deathLocation.getWorld())
            && item.getLocation().distanceSquared(state.deathLocation) <= 8.0D * 8.0D) {
            mark(player, "first_death_items");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        if (brushTargets.isEmpty()) {
            return;
        }
        Location location = event.getLocation();
        Iterator<Map.Entry<UUID, BrushTarget>> iterator = brushTargets.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, BrushTarget> entry = iterator.next();
            BrushTarget target = entry.getValue();
            if (now() - target.at > 20_000L || !Objects.equals(target.location.getWorld(), location.getWorld())) {
                continue;
            }
            if (target.location.distanceSquared(location) <= 1.5D * 1.5D) {
                iterator.remove();
                mark(Bukkit.getPlayer(entry.getKey()), "archaeology");
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        if (!ok(player)) {
            return;
        }
        Material type = event.getItem().getType();
        switch (type) {
            case SUSPICIOUS_STEW -> mark(player, "suspicious_stew");
            case PUFFERFISH -> mark(player, "pufferfish");
            default -> {
            }
        }
        AchievementRules.FoodKind kind;
        var food = plugin.getFoodService() == null ? null : plugin.getFoodService().items();
        var def = food == null ? null : food.def(event.getItem());
        if (def != null) {
            // our dishes are netherite scrap underneath, so they used to be skipped (#49 B5)
            kind = AchievementRules.foodKind(def, food::def);
        } else if (type.isEdible()) {
            kind = AchievementRules.foodKind(type.name());
        } else {
            return;
        }
        long[] streaks = AchievementRules.nextFoodStreaks(
            service.getStat(player, "vegetarian_streak_now"),
            service.getStat(player, "carnivore_streak_now"),
            kind
        );
        service.putStat(player, "vegetarian_streak_now", streaks[0]);
        service.putStat(player, "carnivore_streak_now", streaks[1]);
        service.raiseStat(player, "vegetarian_streak", streaks[0]);
        service.raiseStat(player, "carnivore_streak", streaks[1]);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        Player player = event.getPlayer();
        if (!ok(player) || event.getState() != PlayerFishEvent.State.CAUGHT_FISH || !(event.getCaught() instanceof Item caught)) {
            return;
        }
        ItemStack stack = caught.getItemStack();
        add(player, "fish_catch", 1L);
        switch (AchievementRules.fishingCatch(stack.getType().name(), !stack.getEnchantments().isEmpty())) {
            case TREASURE -> mark(player, "fish_treasure");
            case JUNK -> add(player, "fish_junk", 1L);
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent event) {
        Player player = event.getPlayer();
        if (!ok(player)) {
            return;
        }
        if (event.getVillager() instanceof WanderingTrader) {
            add(player, "wandering_trade", 1L);
        }
        ItemStack result = event.getTrade().getResult();
        if (event.getVillager() instanceof Villager villager
            && villager.getProfession() == Villager.Profession.LIBRARIAN
            && result.getItemMeta() instanceof EnchantmentStorageMeta book
            && book.hasStoredEnchant(Enchantment.MENDING)) {
            mark(player, "librarian");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBarter(PiglinBarterEvent event) {
        UUID feeder = piglinFeeders.remove(event.getEntity().getUniqueId());
        if (feeder != null) {
            add(Bukkit.getPlayer(feeder), "barter_piglin", 1L);
        }
    }

    // ------------------------------------------------------------------ entities

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEggThrow(PlayerEggThrowEvent event) {
        if (event.isHatching() && ok(event.getPlayer())) {
            eggHatches.addLast(new EggHatch(event.getEgg().getLocation(), event.getPlayer().getUniqueId(), Bukkit.getCurrentTick()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        Entity entity = event.getEntity();
        Location location = event.getLocation();
        switch (event.getSpawnReason()) {
            case EGG -> {
                for (EggHatch hatch : eggHatches) {
                    if (Bukkit.getCurrentTick() - hatch.tick <= 2 && Objects.equals(hatch.location.getWorld(), location.getWorld())
                        && hatch.location.distanceSquared(location) <= 3.0D * 3.0D) {
                        entity.getPersistentDataContainer().set(eggByKey, PersistentDataType.STRING, hatch.player.toString());
                        break;
                    }
                }
            }
            case BUILD_SNOWMAN -> add(nearestTracked(location, 8.0D), "snow_golem_build", 1L);
            case BUILD_IRONGOLEM -> mark(nearestTracked(location, 8.0D), "iron_golem_build");
            case BUILD_COPPERGOLEM -> mark(nearestTracked(location, 8.0D), "copper_golem");
            case REHYDRATION -> mark(nearestTracked(location, 16.0D), "dried_ghast");
            case SPAWNER_EGG, COMMAND, CUSTOM, BREEDING -> {
            }
            default -> {
                if (entity.getType() == EntityType.SNIFFER && entity instanceof Ageable ageable && !ageable.isAdult()) {
                    mark(nearestTracked(location, 16.0D), "sniffer");
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (!(event.getBreeder() instanceof Player player) || !ok(player)) {
            return;
        }
        service.addToSet(player, "breed", event.getEntity().getType().name(), "unique_breeds");
        if (event.getEntity() instanceof org.bukkit.entity.Axolotl axolotl && axolotl.getVariant() == org.bukkit.entity.Axolotl.Variant.BLUE) {
            mark(player, "blue_axolotl");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTame(EntityTameEvent event) {
        if (!(event.getOwner() instanceof Player player) || event.getEntity().getType() != EntityType.HORSE
            || !(event.getEntity() instanceof AbstractHorse horse)) {
            return;
        }
        AttributeInstance speed = horse.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null && AchievementRules.isFastHorse(speed.getBaseValue())) {
            mark(player, "horse_stats");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent event) {
        if (event.getEntity().getType() == EntityType.TNT_MINECART && event.getPlayer() != null) {
            event.getEntity().getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, event.getPlayer().getUniqueId().toString());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        if (event.getEntityType() != EntityType.TNT_MINECART || event.blockList().isEmpty()) {
            return;
        }
        String owner = event.getEntity().getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        if (owner != null) {
            mark(Bukkit.getPlayer(UUID.fromString(owner)), "tnt_minecart");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        Projectile projectile = event.getEntity();
        if (projectile.getType() == EntityType.WIND_CHARGE && projectile.getShooter() instanceof Player player && ok(player)) {
            Location hit = projectile.getLocation();
            if (hit.getWorld() != null && hit.getWorld().equals(player.getWorld()) && hit.distanceSquared(player.getLocation()) <= 4.0D * 4.0D) {
                State state = state(player);
                state.windJumpStartY = player.getLocation().getY();
                state.windJumpUntil = now() + 4_000L;
            }
        }
        if (projectile.getShooter() instanceof Snowman && event.getHitEntity() instanceof Player victim && ok(victim)) {
            state(victim).lastSnowGolemAt = now();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (event.getEntityType() == EntityType.WARDEN && event.getTarget() instanceof Player player && ok(player)) {
            State state = state(player);
            if (state.wardenId == null) {
                state.wardenId = event.getEntity().getUniqueId();
                state.wardenChaseAt = now();
                state.wardenHit = false;
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player player) || !ok(player)) {
            return;
        }
        PotionEffect effect = event.getNewEffect();
        PotionEffect old = event.getOldEffect();
        if ((effect != null && effect.getType().equals(PotionEffectType.LEVITATION))
            || (old != null && old.getType().equals(PotionEffectType.LEVITATION))) {
            state(player).levitationAt = now();
        }
        if (effect == null) {
            return;
        }
        PotionEffectType type = effect.getType();
        if (type.equals(PotionEffectType.STRENGTH) && effect.getAmplifier() >= 1 && event.getCause() == EntityPotionEffectEvent.Cause.POTION_DRINK) {
            mark(player, "brew_strong");
        }
        if (type.equals(PotionEffectType.HERO_OF_THE_VILLAGE)) {
            mark(player, "hero_village");
        }
        if (event.getCause() == EntityPotionEffectEvent.Cause.CONDUIT) {
            mark(player, "conduit");
        }
        if (event.getCause() == EntityPotionEffectEvent.Cause.BEACON) {
            mark(player, "beacon");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onResurrect(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player) || !ok(player)) {
            return;
        }
        Deque<Long> totems = state(player).totems;
        totems.addLast(now());
        while (totems.size() > 2) {
            totems.removeFirst();
        }
        if (totems.size() == 2 && totems.peekLast() - totems.peekFirst() <= 60_000L) {
            mark(player, "totem_chain");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRaidFinish(RaidFinishEvent event) {
        for (Player winner : event.getWinners()) {
            add(winner, "raid_win", 1L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLightning(LightningStrikeEvent event) {
        if (event.getCause() == LightningStrikeEvent.Cause.TRIDENT) {
            mark(event.getLightning().getCausingPlayer(), "trident_lightning");
        }
    }

    /** LOWEST: before the service marks the hit as activity, so AFK time is still visible. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamageEarly(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !ok(player)) {
            return;
        }
        Instant lastActivity = service.getLastActivity(player);
        State state = state(player);
        if (lastActivity != null && Duration.between(lastActivity, Instant.now()).toMinutes() >= 5L) {
            state.afkHitAt = now();
        } else if (!within(state.afkHitAt, 60_000L)) {
            state.afkHitAt = null;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity victim = event.getEntity();
        Entity damager = event instanceof EntityDamageByEntityEvent byEntity ? byEntity.getDamager() : null;

        if (damager != null) {
            Player attacker = playerSource(damager);
            if (attacker != null && ok(attacker) && BOSSES.contains(victim.getType())) {
                bossDamagers.computeIfAbsent(victim.getUniqueId(), ignored -> new HashSet<>()).add(attacker.getUniqueId());
            }
            if (attacker != null && damager == attacker && victim instanceof LivingEntity living && !(victim instanceof Player)) {
                tagJockey(living);
                checkMaceSmash(attacker, living, event.getFinalDamage());
            }
            if (attacker != null && ok(attacker) && victim instanceof LivingEntity living && !(victim instanceof Player)) {
                checkOneShot(attacker, living, event);
            }
        }

        if (!(victim instanceof Player player) || !ok(player)) {
            return;
        }
        State state = state(player);
        double after = player.getHealth() - event.getFinalDamage();
        if (after > 0.0D && after <= 1.0D && state.halfHeartAt == null) {
            state.halfHeartAt = now();
        }
        if (event.getCause() == DamageCause.LAVA) {
            state.lavaTouched = true;
        }
        if (event.getCause() == DamageCause.FALL) {
            state.clutchArmedAt = null;
        }
        if (damager == null) {
            return;
        }
        Entity source = sourceOf(damager);
        switch (source.getType()) {
            case BEE -> add(player, "bee_sting", 1L);
            case PUFFERFISH -> state.lastPufferAt = now();
            case GOAT -> state.lastGoatAt = now();
            case SNOW_GOLEM -> state.lastSnowGolemAt = now();
            case CREAKING -> state.lastCreakingHitAt = now();
            case WARDEN -> state.wardenHit = true;
            default -> {
            }
        }
        if (source instanceof Wolf wolf && wolf.isTamed() && wolf.getOwner() != null
            && wolf.getOwner().getUniqueId().equals(player.getUniqueId())) {
            mark(player, "killed_by_own_wolf");
        }
    }

    private void checkMaceSmash(Player attacker, LivingEntity victim, double finalDamage) {
        if (attacker.getInventory().getItemInMainHand().getType() != Material.MACE || attacker.getFallDistance() < 5.0F) {
            return;
        }
        AttributeInstance maxHealth = victim.getAttribute(Attribute.MAX_HEALTH);
        boolean fullHealth = maxHealth == null || victim.getHealth() >= maxHealth.getValue() - 0.01D;
        if (fullHealth && finalDamage >= victim.getHealth()) {
            mark(attacker, "mace_smash");
        }
    }

    /** One hit (melee, arrow, trident, pistol) kills a mob of 20+ max health from full health. Bosses keep a fake health. */
    private void checkOneShot(Player attacker, LivingEntity victim, EntityDamageEvent event) {
        DamageCause cause = event.getCause();
        if (cause != DamageCause.ENTITY_ATTACK && cause != DamageCause.ENTITY_SWEEP_ATTACK && cause != DamageCause.PROJECTILE) {
            return;
        }
        if (victim.getScoreboardTags().contains("pyundle_boss") || victim.getScoreboardTags().contains("pyundle_boss_clone")) {
            return;
        }
        AttributeInstance maxHealth = victim.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null || maxHealth.getValue() < 20.0D) {
            return;
        }
        if (victim.getHealth() >= maxHealth.getValue() - 0.01D && event.getFinalDamage() >= victim.getHealth()) {
            mark(attacker, "one_shot");
        }
    }

    /** Tags both halves of a spider or chicken jockey when a player hits either of them. */
    private void tagJockey(LivingEntity entity) {
        Entity vehicle = entity.getVehicle();
        if (entity instanceof AbstractSkeleton && vehicle instanceof Spider spider) {
            tagPair("spider:" + spider.getUniqueId(), entity, spider);
        } else if (entity instanceof Spider spider) {
            spider.getPassengers().stream().filter(AbstractSkeleton.class::isInstance).findFirst()
                .ifPresent(rider -> tagPair("spider:" + spider.getUniqueId(), rider, spider));
        } else if (entity instanceof Zombie && vehicle instanceof Chicken chicken) {
            tagPair("chicken:" + chicken.getUniqueId(), entity, chicken);
        } else if (entity instanceof Chicken chicken) {
            chicken.getPassengers().stream().filter(Zombie.class::isInstance).findFirst()
                .ifPresent(rider -> tagPair("chicken:" + chicken.getUniqueId(), rider, chicken));
        }
    }

    private void tagPair(String pairId, Entity rider, Entity mount) {
        rider.getPersistentDataContainer().set(jockeyKey, PersistentDataType.STRING, pairId + ":rider");
        mount.getPersistentDataContainer().set(jockeyKey, PersistentDataType.STRING, pairId + ":mount");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity instanceof Player) {
            return;
        }
        EntityType type = entity.getType();
        EntityDamageEvent lastCause = entity.getLastDamageCause();

        if (BOSSES.contains(type)) {
            Set<UUID> damagers = bossDamagers.remove(entity.getUniqueId());
            if (damagers != null && damagers.size() >= 2) {
                damagers.forEach(id -> mark(Bukkit.getPlayer(id), "co_boss"));
            }
        }
        if (type == EntityType.ENDER_DRAGON && lastCause != null && lastCause.getCause() == DamageCause.BLOCK_EXPLOSION) {
            for (Map.Entry<UUID, Long> click : endBedClicks.entrySet()) {
                if (now() - click.getValue() <= 5_000L) {
                    mark(Bukkit.getPlayer(click.getKey()), "kill_dragon_with_bed");
                }
            }
        }

        Player killer = entity.getKiller();
        if (!ok(killer)) {
            return;
        }
        Entity damager = damagerOf(lastCause);
        switch (type) {
            case BREEZE -> add(killer, "breeze_kill", 1L);
            case BOGGED -> add(killer, "bogged_kill", 1L);
            case SHULKER -> add(killer, "shulker_kill", 1L);
            case PHANTOM -> add(killer, "phantom_kill", 1L);
            case WITCH -> add(killer, "witch_kill", 1L);
            case SLIME -> add(killer, "slime_kill", 1L);
            case BLAZE -> add(killer, "blaze_kill", 1L);
            case PIGLIN_BRUTE -> mark(killer, "piglin_brute");
            case RAVAGER -> mark(killer, "ravager");
            case EVOKER -> mark(killer, "evoker_fang");
            case DROWNED -> {
                if (event.getDrops().stream().anyMatch(item -> item.getType() == Material.TRIDENT)) {
                    mark(killer, "drowned_trident");
                }
            }
            case WITHER_SKELETON -> add(killer, "wither_skull_drop", event.getDrops().stream()
                .filter(item -> item.getType() == Material.WITHER_SKELETON_SKULL).mapToLong(ItemStack::getAmount).sum());
            case CREEPER -> {
                if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter && shooter.equals(killer)) {
                    add(killer, "creeper_bow_kill", 1L);
                }
            }
            case CHICKEN -> {
                String eggBy = entity.getPersistentDataContainer().get(eggByKey, PersistentDataType.STRING);
                if (killer.getUniqueId().toString().equals(eggBy)) {
                    mark(killer, "chicken_kill_by_egg");
                }
            }
            default -> {
            }
        }
        if (BOSSES.contains(type) && killer.getHealth() <= 1.0D) {
            mark(killer, "one_hp_win");
        }
        if (damager instanceof Wolf wolf && wolf.isTamed() && wolf.getOwner() != null
            && wolf.getOwner().getUniqueId().equals(killer.getUniqueId())) {
            add(killer, "pet_assist_kill", 1L);
        }
        if (damager == killer && AchievementRules.isFishItem(killer.getInventory().getItemInMainHand().getType().name())) {
            mark(killer, "kill_with_fish");
        }

        tagJockey(entity);
        String jockey = entity.getPersistentDataContainer().get(jockeyKey, PersistentDataType.STRING);
        if (jockey != null) {
            State state = state(killer);
            state.jockeyKills.add(jockey);
            String pair = jockey.substring(0, jockey.lastIndexOf(':'));
            if (pair.startsWith("chicken:") && jockey.endsWith(":rider")) {
                mark(killer, "chicken_jockey");
            }
            if (pair.startsWith("spider:") && state.jockeyKills.contains(pair + ":rider") && state.jockeyKills.contains(pair + ":mount")) {
                mark(killer, "spider_jockey");
            }
        }
    }

    /** HIGHEST: runs before the service's MONITOR death handler resets anything. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (!ok(player)) {
            return;
        }
        State state = state(player);
        EntityDamageEvent cause = player.getLastDamageCause();
        DamageCause reason = cause == null ? null : cause.getCause();
        Entity damager = damagerOf(cause);
        Entity source = damager == null ? null : sourceOf(damager);
        boolean fall = reason == DamageCause.FALL || reason == DamageCause.VOID || reason == DamageCause.LAVA;

        if (reason == DamageCause.DROWNING && (player.getLocation().getBlock().getType() == Material.WATER_CAULDRON
            || player.getEyeLocation().getBlock().getType() == Material.WATER_CAULDRON)) {
            mark(player, "drown_in_cauldron");
        }
        if (source != null && source.getType() == EntityType.BEE) {
            mark(player, "killed_by_bee_swarm");
        }
        if ((source != null && source.getType() == EntityType.PUFFERFISH) || within(state.lastPufferAt, 15_000L)) {
            mark(player, "killed_by_pufferfish");
        }
        if (damager != null && (damager.getType() == EntityType.LLAMA_SPIT || (source != null && source.getType() == EntityType.LLAMA))) {
            mark(player, "killed_by_llama");
        }
        if ((source != null && source.getType() == EntityType.GOAT) || (fall && within(state.lastGoatAt, 10_000L))) {
            mark(player, "killed_by_goat");
        }
        if (reason == DamageCause.FALLING_BLOCK && damager instanceof FallingBlock falling
            && falling.getBlockData().getMaterial() == Material.POINTED_DRIPSTONE) {
            mark(player, "killed_by_dripstone");
        }
        if ((cause instanceof EntityDamageByBlockEvent byBlock && byBlock.getDamager() != null
            && byBlock.getDamager().getType() == Material.SWEET_BERRY_BUSH)
            || (reason == DamageCause.CONTACT && player.getLocation().getBlock().getType() == Material.SWEET_BERRY_BUSH)) {
            mark(player, "killed_by_sweet_berry");
        }
        if (fall && within(state.lastSnowGolemAt, 10_000L)) {
            mark(player, "killed_by_snowman");
        }
        if (reason == DamageCause.FALL && (player.hasPotionEffect(PotionEffectType.LEVITATION) || within(state.levitationAt, 10_000L))) {
            mark(player, "levitation_fall");
        }
        if (reason == DamageCause.VOID && within(state.pearlAt, 10_000L)) {
            mark(player, "ender_pearl_void");
        }
        if (reason == DamageCause.FREEZE) {
            mark(player, "powder_snow");
        }
        if (source != null && source.getType() == EntityType.PIGLIN
            && player.getWorld().getEnvironment() == World.Environment.NETHER
            && java.util.Arrays.stream(player.getInventory().getArmorContents())
                .noneMatch(armor -> armor != null && GOLD_ARMOR.contains(armor.getType()))) {
            mark(player, "piglin_angry_gold");
        }
        if (source instanceof Monster && within(state.afkHitAt, 60_000L)) {
            mark(player, "afk_fall_in_hole");
        }
        if (VoiceChatAchievements.spokeWithin(player.getUniqueId(), 3_000L)) {
            mark(player, "voice_scream_death");
        }

        // Survival streaks end with the death.
        state.lavaTouched = false;
        state.halfHeartAt = null;
        state.starvingSeconds = 0;
        state.netherSeconds = 0;
        state.nakedNight = null;
        state.clutchArmedAt = null;
        state.wardenId = null;
        state.deathLocation = player.getLocation();
        state.deathAt = now();
        for (State other : states.values()) {
            other.revives.remove(player.getUniqueId());
        }
        if (service.getStat(player, "first_meet") <= 0L) {
            service.putStat(player, "alone_seconds", 0L);
        }
    }

    // ------------------------------------------------------------------ state

    private static final class State {
        private final Set<String> marked = new HashSet<>();
        private final Set<String> seenBiomes = new HashSet<>();
        private final Set<String> seenSherds = new HashSet<>();
        private final Set<UUID> met = new HashSet<>();
        private final Set<String> jockeyKills = new HashSet<>();
        private final Map<UUID, Long> revives = new HashMap<>();
        private final Deque<Long> totems = new ArrayDeque<>();
        private Location lastLocation;
        private double glide;
        private double carry;
        private double boatLand;
        private String lastNaturalBreak;
        private Long lastCreakingHitAt;
        private Long lastPufferAt;
        private Long lastGoatAt;
        private Long lastSnowGolemAt;
        private Long levitationAt;
        private Long pearlAt;
        private Long halfHeartAt;
        private Long clutchArmedAt;
        private Long afkHitAt;
        private Long nakedNight;
        private boolean lavaTouched;
        private int starvingSeconds;
        private int netherSeconds;
        private double windJumpStartY;
        private long windJumpUntil;
        private UUID wardenId;
        private long wardenChaseAt;
        private boolean wardenHit;
        private Location deathLocation;
        private Long deathAt;
    }

    private record BrushTarget(Location location, long at) {
    }

    private record EggHatch(Location location, UUID player, int tick) {
    }

    private static final class CakeProgress {
        private final UUID player;
        private int slices;
        private long at = System.currentTimeMillis();

        private CakeProgress(UUID player) {
            this.player = player;
        }
    }
}
