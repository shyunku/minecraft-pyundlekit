package dev.shyunku.pyundlekit.achievement;

import dev.shyunku.pyundlekit.PyundleKitPlugin;
import dev.shyunku.pyundlekit.ore.OreEffects;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.util.ArrayDeque;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.Arrays;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Biome;
import org.bukkit.GameRule;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.RespawnAnchor;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Strider;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

public final class AchievementService {
    private static final Duration TRAVEL_SCORE_ACTIVITY_WINDOW = Duration.ofSeconds(30L);
    private static final long TRAVEL_SCORE_BLOCKS_PER_POINT = 80L;
    private static final Duration PVP_REPEAT_WINDOW = Duration.ofMinutes(5L);
    private static final Duration AFK_ACHIEVEMENT_TIME = Duration.ofMinutes(30L);
    /** Idle gaps up to this long still count as active time for "하루종일". */
    private static final Duration ACTIVE_IDLE_GRACE = Duration.ofMinutes(1L);
    private static final int LOOK_TICKS = 20 * 30;
    private static final Set<Material> COAL_ORES = Set.of(Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE);
    private static final Set<Material> COPPER_ORES = Set.of(Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE);
    private static final Set<Material> REDSTONE_ORES = Set.of(Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE);
    private static final Set<Material> LAPIS_ORES = Set.of(Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE);
    private static final Set<Material> IRON_ORES = Set.of(Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE);
    private static final Set<Material> GOLD_ORES = Set.of(Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE, Material.NETHER_GOLD_ORE);
    private static final Set<Material> DIAMOND_ORES = Set.of(Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE);
    private static final Set<Material> EMERALD_ORES = Set.of(Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE);
    private static final Set<Material> LOG_BLOCKS = Set.of(
        Material.OAK_LOG, Material.SPRUCE_LOG, Material.BIRCH_LOG, Material.JUNGLE_LOG,
        Material.ACACIA_LOG, Material.DARK_OAK_LOG, Material.MANGROVE_LOG, Material.CHERRY_LOG,
        Material.PALE_OAK_LOG, Material.POPLAR_LOG, Material.CRIMSON_STEM, Material.WARPED_STEM
    );
    private static final Set<Material> COOKED_FOODS = Set.of(
        Material.COOKED_BEEF, Material.COOKED_PORKCHOP, Material.COOKED_CHICKEN,
        Material.COOKED_MUTTON, Material.COOKED_RABBIT, Material.COOKED_COD,
        Material.COOKED_SALMON, Material.BAKED_POTATO, Material.DRIED_KELP
    );
    private static final Set<String> COW_TYPES = Set.of("COW", "MOOSHROOM");
    private static final Set<String> SNOW_BIOME_KEYS = Set.of(
        "snowy_plains",
        "ice_spikes",
        "snowy_taiga",
        "snowy_slopes",
        "frozen_peaks",
        "jagged_peaks",
        "grove"
    );
    private static final Set<Material> IRON_ARMOR = Set.of(
        Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS
    );
    private static final Set<Material> DIAMOND_ARMOR = Set.of(
        Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS
    );
    private static final Set<Material> NETHERITE_ARMOR = Set.of(
        Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS
    );
    private static final Set<Material> MOB_HEADS = Set.of(
        Material.SKELETON_SKULL, Material.WITHER_SKELETON_SKULL, Material.ZOMBIE_HEAD,
        Material.CREEPER_HEAD, Material.PIGLIN_HEAD, Material.DRAGON_HEAD, Material.PLAYER_HEAD
    );
    private static final Set<EntityType> PASSIVE_MOBS = Set.of(
        EntityType.CHICKEN, EntityType.COW, EntityType.MOOSHROOM, EntityType.PIG, EntityType.SHEEP,
        EntityType.RABBIT, EntityType.SQUID, EntityType.GLOW_SQUID, EntityType.COD, EntityType.SALMON,
        EntityType.TROPICAL_FISH, EntityType.PUFFERFISH, EntityType.AXOLOTL, EntityType.FROG,
        EntityType.SNIFFER, EntityType.ARMADILLO
    );
    private static final Set<Material> SHOVELS = Set.of(
        Material.WOODEN_SHOVEL, Material.STONE_SHOVEL, Material.IRON_SHOVEL,
        Material.GOLDEN_SHOVEL, Material.DIAMOND_SHOVEL, Material.NETHERITE_SHOVEL
    );
    private static final Set<Material> AXES = Set.of(
        Material.WOODEN_AXE, Material.STONE_AXE, Material.IRON_AXE,
        Material.GOLDEN_AXE, Material.DIAMOND_AXE, Material.NETHERITE_AXE
    );
    private static final Set<Material> PICKAXES = Set.of(
        Material.WOODEN_PICKAXE, Material.STONE_PICKAXE, Material.IRON_PICKAXE,
        Material.GOLDEN_PICKAXE, Material.DIAMOND_PICKAXE, Material.NETHERITE_PICKAXE
    );
    private static final Set<Material> HOES = Set.of(
        Material.WOODEN_HOE, Material.STONE_HOE, Material.IRON_HOE,
        Material.GOLDEN_HOE, Material.DIAMOND_HOE, Material.NETHERITE_HOE
    );
    private static final Set<Material> ANVIL_MATERIALS = Set.of(
        Material.ANVIL, Material.CHIPPED_ANVIL, Material.DAMAGED_ANVIL
    );
    private static final Set<Material> SUFFOCATION_HEAD_BLOCKS = Set.of(
        Material.GRAVEL, Material.SAND, Material.RED_SAND
    );

    private final PyundleKitPlugin plugin;
    private final AchievementRepository repository;
    private final ZoneId activityZoneId;
    private final Map<UUID, SessionState> sessions = new ConcurrentHashMap<>();
    private final Map<String, Deque<Instant>> recentJoinTimes = new ConcurrentHashMap<>();
    private final Map<String, Instant> recentPvpVictims = new ConcurrentHashMap<>();

    public AchievementService(PyundleKitPlugin plugin, AchievementRepository repository, ZoneId activityZoneId) {
        this.plugin = plugin;
        this.repository = repository;
        this.activityZoneId = activityZoneId;

        try {
            int adjustedPlayers = repository.applyBlockBreakScoreRebalance(Instant.now());
            if (adjustedPlayers > 0) {
                plugin.getLogger().info("Applied block break score rebalance v3 to " + adjustedPlayers + " players.");
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to apply block break score rebalance v3: " + exception.getMessage());
        }

        try {
            int retired = repository.retireRemovedAchievements(AchievementDefs.DEFS.keySet());
            if (retired > 0) {
                plugin.getLogger().info("Retired " + retired + " unlocks of removed achievements.");
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to retire removed achievements: " + exception.getMessage());
        }
    }

    public void handleAuthenticatedJoin(Player player) {
        if (!plugin.isAchievementEligible(player)) {
            return;
        }

        String playerKey = plugin.getPlayerKey(player);
        String playerName = plugin.getTrackedPlayerName(player);
        Instant now = Instant.now();
        LocalDate today = now.atZone(activityZoneId).toLocalDate();
        boolean firstJoin = false;

        try {
            PlayerAchievementProfile profile = repository.loadProfile(playerKey);
            if (profile == null) {
                repository.createProfile(playerKey, playerName, now, today);
                profile = repository.loadProfile(playerKey);
                firstJoin = true;
            } else {
                updateLoginStats(player, profile, playerName, now, today);
            }

            if (profile == null) {
                profile = repository.loadProfile(playerKey);
            }

            if (profile != null) {
                long playtimeAtSessionStart = repository.getStat(playerKey, "playtime");
                sessions.put(
                    player.getUniqueId(),
                    new SessionState(
                        playerKey,
                        playerName,
                        profile.firstJoinedAt(),
                        now,
                        profile.lastDeathAt(),
                        playtimeAtSessionStart,
                        profile.lastDeathWorld(),
                        profile.lastDeathX(),
                        profile.lastDeathY(),
                        profile.lastDeathZ()
                    )
                );
                SessionState newSession = sessions.get(player.getUniqueId());
                evaluateTimeBasedMilestones(player, newSession, now);
                if (newSession != null) {
                    recordTimeWindowPresence(player, newSession, now);
                }
                scanInventoryMilestones(player);
                scanArmorMilestones(player);
                recordLoginPatterns(player, newSession, now);
                if (player.getFireTicks() > 0) {
                    setStatMax(player, newSession.playerKey, newSession.playerName, "log_in_on_fire", 1L, now);
                }
            }

        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to initialize achievement profile: " + exception.getMessage());
        }
    }

    public void handleQuit(Player player) {
        SessionState session = sessions.remove(player.getUniqueId());
        if (session == null) {
            return;
        }

        flushPendingTravel(player, session, Instant.now());

        try {
            if (session.lastDamageAt != null && Duration.between(session.lastDamageAt, Instant.now()).getSeconds() <= 5) {
                incrementStat(player, session.playerKey, session.playerName, "coward_count", 1L, Instant.now());
            }
            if (!player.isOnGround()) {
                incrementStat(player, session.playerKey, session.playerName, "logout_in_air", 1L, Instant.now());
            }
            if (isInLava(player.getLocation())) {
                setStatMax(player, session.playerKey, session.playerName, "log_out_in_lava", 1L, Instant.now());
            }

            repository.updateQuitState(session.playerKey, session.playerName, Instant.now());
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to save player quit profile: " + exception.getMessage());
        }
    }

    public void recordRecentDamage(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session != null) {
            session.lastDamageAt = Instant.now();
            session.lastActivityAt = session.lastDamageAt;
        }
    }

    public void recordBlockBreak(Player player, Block block, boolean harvestedCrop, boolean nearLava) {
        recordBlockBreak(player, block, harvestedCrop, nearLava, false);
    }

    /** placedByPlayer: the block was put there by a player, so it does not count as mined, chopped or broken. */
    public void recordBlockBreak(Player player, Block block, boolean harvestedCrop, boolean nearLava, boolean placedByPlayer) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        Material material = block.getType();
        boolean natural = !placedByPlayer;
        long blockBreakValue = natural ? incrementStat(player, session.playerKey, session.playerName, "block_break", 1L, now) : 0L;

        if (natural && COAL_ORES.contains(material)) {
            incrementStat(player, session.playerKey, session.playerName, "coal_mine", 1L, now);
        }
        if (natural && COPPER_ORES.contains(material)) {
            incrementStat(player, session.playerKey, session.playerName, "copper_mine", 1L, now);
        }
        if (natural && REDSTONE_ORES.contains(material)) {
            incrementStat(player, session.playerKey, session.playerName, "redstone_mine", 1L, now);
        }
        if (natural && LAPIS_ORES.contains(material)) {
            incrementStat(player, session.playerKey, session.playerName, "lapis_mine", 1L, now);
        }
        if (natural && IRON_ORES.contains(material)) {
            incrementStat(player, session.playerKey, session.playerName, "iron_mine", 1L, now);
        }
        if (natural && GOLD_ORES.contains(material)) {
            incrementStat(player, session.playerKey, session.playerName, "gold_mine", 1L, now);
        }
        if (natural && DIAMOND_ORES.contains(material)) {
            incrementStat(player, session.playerKey, session.playerName, "diamond_mine", 1L, now);
            if (nearLava) {
                setStatMax(player, session.playerKey, session.playerName, "lava_diamond", 1L, now);
            }
        }
        if (natural && EMERALD_ORES.contains(material)) {
            incrementStat(player, session.playerKey, session.playerName, "emerald_mine", 1L, now);
        }
        if (natural && material == Material.ANCIENT_DEBRIS) {
            incrementStat(player, session.playerKey, session.playerName, "netherite_mine", 1L, now);
        }
        if (natural && LOG_BLOCKS.contains(material)) {
            incrementStat(player, session.playerKey, session.playerName, "wood_chop", 1L, now);
        }
        if (harvestedCrop) {
            incrementStat(player, session.playerKey, session.playerName, "farm_harvest", 1L, now);
        }
        if (isWrongToolBreak(block, player.getInventory().getItemInMainHand())) {
            incrementStat(player, session.playerKey, session.playerName, "wrong_tool", 1L, now);
        }
        if (isRainShovelBreak(player, material)) {
            incrementStat(player, session.playerKey, session.playerName, "shovel_while_rain", 1L, now);
        }
        trackStraightDownBreak(session, player, block);
        trackPlaceBreakPattern(player, session, block, false, now);

        awardBlockBreakScore(player, session, material, harvestedCrop, now);
        if (natural && blockBreakValue % 2L == 0L) {
            addGameplayScore(player, session, 1L, now);
        }
    }

    public void recordCook(Player player, Material itemType, int amount) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || amount <= 0 || !COOKED_FOODS.contains(itemType)) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "cook_count", amount, now);
        addGameplayScore(player, session, 3, now);
    }

    /**
     * Taken by hand out of a cooking pot, or jerky out of a smoker (#49 B6). Baked food and jerky are cooking
     * (cook_count); a pot's own dishes count separately (#46), a full stack in one go for "한 솥 가득".
     */
    public void recordCookTaken(Player player, ItemStack taken, int amount, boolean pot) {
        if (taken == null || amount <= 0) {
            return;
        }
        if (OreItems.id(taken) == null) {
            recordCook(player, taken.getType(), amount);
        } else if (!pot) {
            recordCook(player, amount);
        } else {
            addStat(player, "pot_dish", amount);
            if (amount >= taken.getMaxStackSize()) {
                markStat(player, "pot_batch");
            }
        }
    }

    public void recordCook(Player player, int amount) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || amount <= 0) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "cook_count", amount, now);
        addGameplayScore(player, session, 3, now);
    }

    public void recordMobKill(Player player, Entity victim, boolean rangedKill) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "mob_kill", 1L, now);

        String victimType = victim.getType().name();
        if (victimType.equals("ENDER_DRAGON")) {
            incrementStat(player, session.playerKey, session.playerName, "dragon_kill", 1L, now);
        }
        if (victimType.equals("WITHER")) {
            incrementStat(player, session.playerKey, session.playerName, "wither_kill", 1L, now);
        }
        switch (victimType) {
            case "CHICKEN" -> incrementStat(player, session.playerKey, session.playerName, "chicken_kill", 1L, now);
            case "CREEPER" -> incrementStat(player, session.playerKey, session.playerName, "creeper_kill", 1L, now);
            case "ENDERMAN" -> incrementStat(player, session.playerKey, session.playerName, "enderman_kill", 1L, now);
            case "GHAST" -> incrementStat(player, session.playerKey, session.playerName, "ghast_kill", 1L, now);
            case "ELDER_GUARDIAN" -> incrementStat(player, session.playerKey, session.playerName, "elder_guardian_kill", 1L, now);
            case "WARDEN" -> setStatMax(player, session.playerKey, session.playerName, "warden_kill", 1L, now);
            default -> {
                if (COW_TYPES.contains(victimType)) {
                    incrementStat(player, session.playerKey, session.playerName, "cow_kill", 1L, now);
                }
            }
        }
        if (rangedKill) {
            incrementStat(player, session.playerKey, session.playerName, "bow_kill", 1L, now);
        }
        if (isBareHand(player)) {
            incrementStat(player, session.playerKey, session.playerName, "bare_hand_kill", 1L, now);
        }
        if (player.getHealth() <= 2.0D) {
            setStatMax(player, session.playerKey, session.playerName, "beast_heart", 1L, now);
        }
        if ((victimType.equals("ENDER_DRAGON") || victimType.equals("WITHER")) && isAtFullHealth(player)) {
            setStatMax(player, session.playerKey, session.playerName, "zero_damage_boss", 1L, now);
        }
        if (PASSIVE_MOBS.contains(victim.getType())) {
            long passiveKills = incrementStat(player, session.playerKey, session.playerName, "passive_kill", 1L, now);
            evaluatePassiveHunter(player, session, passiveKills, now);
        }
        if (player.isInWater()) {
            incrementStat(player, session.playerKey, session.playerName, "kill_in_water", 1L, now);
        }

        int baseScore = switch (victimType) {
            case "ENDER_DRAGON", "WITHER" -> 500;
            default -> 5;
        };
        addGameplayScore(player, session, baseScore, now);
        if (rangedKill) {
            addGameplayScore(player, session, 10, now);
        }
        if (isBareHand(player)) {
            addGameplayScore(player, session, 15, now);
        }
    }

    public void recordMobKill(Player player, Entity victim, boolean rangedKill, boolean criticalKill) {
        recordMobKill(player, victim, rangedKill);
        if (criticalKill) {
            recordCriticalHit(player);
        }
    }

    public void recordPlayerKill(Player player, Player victim) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        String repeatKey = session.playerKey + ">" + plugin.getPlayerKey(victim);
        Instant previousKill = recentPvpVictims.put(repeatKey, now);
        if (previousKill != null && Duration.between(previousKill, now).compareTo(PVP_REPEAT_WINDOW) < 0) {
            // Same victim again within 5 minutes: kill-trading between friends earns nothing.
            return;
        }
        incrementStat(player, session.playerKey, session.playerName, "pvp_kill", 1L, now);

        session.recentPvpKillTimes.addLast(now);
        while (!session.recentPvpKillTimes.isEmpty()
            && Duration.between(session.recentPvpKillTimes.peekFirst(), now).toMinutes() >= 10L) {
            session.recentPvpKillTimes.removeFirst();
        }
        if (session.recentPvpKillTimes.size() >= 5) {
            setStatMax(player, session.playerKey, session.playerName, "pvp_pentakill", 1L, now);
        }

        SessionState victimSession = sessions.get(victim.getUniqueId());
        if (victimSession != null) {
            victimSession.lastKilledByPlayerKey = session.playerKey;
            victimSession.lastKilledByAt = now;
        }

        String victimKey = plugin.getPlayerKey(victim);
        if (session.lastKilledByPlayerKey != null
            && session.lastKilledByPlayerKey.equals(victimKey)
            && session.lastKilledByAt != null
            && Duration.between(session.lastKilledByAt, now).toMinutes() < 10L) {
            setStatMax(player, session.playerKey, session.playerName, "pvp_revenge", 1L, now);
        }

        addGameplayScore(player, session, 50, now);
    }

    public void recordWitness(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "murder_witness", 1L, now);
    }

    public void recordPlayerDeath(
        Player player,
        boolean emptyInventory,
        boolean fullInventory,
        boolean nearSpawn,
        boolean lonely,
        boolean noobDeath,
        boolean killedByMob
    ) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "death_count", 1L, now);

        if (player.getLastDamageCause() != null) {
            switch (player.getLastDamageCause().getCause()) {
                case FALL -> incrementStat(player, session.playerKey, session.playerName, "death_fall", 1L, now);
                case DROWNING -> incrementStat(player, session.playerKey, session.playerName, "death_drown", 1L, now);
                case FIRE, FIRE_TICK -> incrementStat(player, session.playerKey, session.playerName, "death_fire", 1L, now);
                case LAVA -> incrementStat(player, session.playerKey, session.playerName, "death_lava", 1L, now);
                case BLOCK_EXPLOSION, ENTITY_EXPLOSION -> incrementStat(player, session.playerKey, session.playerName, "death_explode", 1L, now);
                case CONTACT -> incrementStat(player, session.playerKey, session.playerName, "death_cactus", 1L, now);
                case STARVATION -> incrementStat(player, session.playerKey, session.playerName, "death_starve", 1L, now);
                case VOID -> incrementStat(player, session.playerKey, session.playerName, "death_void", 1L, now);
                case MAGIC, POISON, WITHER -> incrementStat(player, session.playerKey, session.playerName, "death_magic", 1L, now);
                case LIGHTNING -> setStatMax(player, session.playerKey, session.playerName, "death_lightning", 1L, now);
                default -> {
                }
            }
        }

        if (killedByMob) {
            incrementStat(player, session.playerKey, session.playerName, "death_mob", 1L, now);
        }
        if (emptyInventory) {
            setStatMax(player, session.playerKey, session.playerName, "beggar_death", 1L, now);
        }
        Boolean keepInventory = player.getWorld().getGameRuleValue(GameRule.KEEP_INVENTORY);
        if (fullInventory && (keepInventory == null || !keepInventory)) {
            setStatMax(player, session.playerKey, session.playerName, "full_inv_death", 1L, now);
        }
        if (player.getLevel() >= 30) {
            setStatMax(player, session.playerKey, session.playerName, "lv30_death", 1L, now);
        }
        if (isNearOwnRespawnPoint(player)) {
            setStatMax(player, session.playerKey, session.playerName, "spawn_death", 1L, now);
        }
        if (lonely) {
            setStatMax(player, session.playerKey, session.playerName, "lonely_death", 1L, now);
        }
        if (noobDeath) {
            setStatMax(player, session.playerKey, session.playerName, "noob_death", 1L, now);
        }
        if (isNearBed(player.getLocation(), 2)) {
            setStatMax(player, session.playerKey, session.playerName, "die_in_bed", 1L, now);
        }
        if (player.getLastDamageCause() != null && player.getLastDamageCause().getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.FALL
            && player.getFallDistance() >= 300.0F) {
            setStatMax(player, session.playerKey, session.playerName, "fall_300", 1L, now);
        }
        if (wasKilledByOwnTnt(player)) {
            setStatMax(player, session.playerKey, session.playerName, "tnt_self_death", 1L, now);
        }
        if (isBabyMobDeath(player)) {
            setStatMax(player, session.playerKey, session.playerName, "killed_by_baby", 1L, now);
        }
        if (isSameSpotDeath(player, session)) {
            setStatMax(player, session.playerKey, session.playerName, "same_spot_death", 1L, now);
        }
        if (wasKilledByFallingAnvil(player)) {
            setStatMax(player, session.playerKey, session.playerName, "killed_by_falling_anvil", 1L, now);
        }
        if (isHeadSuffocationDeath(player)) {
            setStatMax(player, session.playerKey, session.playerName, "gravel_head", 1L, now);
        }
        if (isStraightDownDeath(player, session)) {
            setStatMax(player, session.playerKey, session.playerName, "dig_straight_down", 1L, now);
        }
        if (isInventoryOpenDeath(session)) {
            setStatMax(player, session.playerKey, session.playerName, "open_inventory_death", 1L, now);
        }
        if (isStarveWithFood(player)) {
            setStatMax(player, session.playerKey, session.playerName, "starve_full_inv", 1L, now);
        }
        if (session.lastChatAt != null && Duration.between(session.lastChatAt, now).toSeconds() <= 3L) {
            setStatMax(player, session.playerKey, session.playerName, "talk_during_death", 1L, now);
        }

        session.lastDeathAt = now;
        session.inventoryOpen = false;
        if (player.getWorld() != null) {
            session.lastDeathWorld = player.getWorld().getUID().toString();
            session.lastDeathX = player.getLocation().getBlockX();
            session.lastDeathY = player.getLocation().getBlockY();
            session.lastDeathZ = player.getLocation().getBlockZ();
        }
        session.recentPvpKillTimes.clear();
        session.straightDownBreakCount = 0;

        try {
            repository.updateDeathState(
                session.playerKey,
                session.playerName,
                now,
                session.lastDeathWorld,
                session.lastDeathX == null ? player.getLocation().getBlockX() : session.lastDeathX,
                session.lastDeathY == null ? player.getLocation().getBlockY() : session.lastDeathY,
                session.lastDeathZ == null ? player.getLocation().getBlockZ() : session.lastDeathZ
            );
            long currentPlaytime = repository.getStat(session.playerKey, "playtime");
            repository.setStatMax(session.playerKey, "playtime_at_death", currentPlaytime, now);
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to update death profile: " + exception.getMessage());
        }
    }

    public void recordTravel(Player player, Location from, Location to) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || to == null || from.getWorld() == null || to.getWorld() == null) {
            return;
        }

        trackMovementState(player, session, from, to, Instant.now());

        if (!from.getWorld().getUID().equals(to.getWorld().getUID())) {
            recordWorldVisit(player, to.getWorld());
            inspectLocationMilestones(player, session, to);
            return;
        }

        double distance = from.distance(to);
        if (distance <= 0D || distance > 10D) {
            inspectLocationMilestones(player, session, to);
            return;
        }

        session.travelRemainder += distance;
        long wholeBlocks = (long) Math.floor(session.travelRemainder);
        if (wholeBlocks > 0) {
            session.travelRemainder -= wholeBlocks;
            session.pendingTravelBlocks += wholeBlocks;
            if (Duration.between(session.lastActivityAt, Instant.now()).compareTo(TRAVEL_SCORE_ACTIVITY_WINDOW) <= 0) {
                session.pendingTravelScoreBlocks += wholeBlocks;
            }
            switch (to.getWorld().getEnvironment()) {
                case NETHER -> session.pendingNetherBlocks += wholeBlocks;
                case THE_END -> session.pendingEndBlocks += wholeBlocks;
                default -> {
                }
            }

            Entity vehicle = player.getVehicle();
            if (vehicle instanceof Boat) {
                session.pendingBoatBlocks += wholeBlocks;
            } else if (vehicle instanceof Minecart) {
                session.pendingMinecartBlocks += wholeBlocks;
            } else if (vehicle instanceof AbstractHorse
                && (vehicle.getType().name().equals("HORSE")
                || vehicle.getType().name().equals("DONKEY")
                || vehicle.getType().name().equals("MULE"))) {
                session.pendingHorseBlocks += wholeBlocks;
            } else if (vehicle instanceof Strider strider && isOnLava(strider.getLocation())) {
                session.pendingStriderBlocks += wholeBlocks;
            }
            if (session.pendingTravelBlocks >= 10L) {
                flushPendingTravel(player, session, Instant.now());
            }
        }

        inspectLocationMilestones(player, session, to);
    }

    public void recordWorldVisit(Player player, World world) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        markActivity(session, Instant.now());
        if (world.getEnvironment() == World.Environment.NETHER) {
            setStatMax(player, session.playerKey, session.playerName, "nether_visit", 1L, Instant.now());
        }
        if (world.getEnvironment() == World.Environment.THE_END) {
            setStatMax(player, session.playerKey, session.playerName, "end_visit", 1L, Instant.now());
        }

        inspectLocationMilestones(player, session, player.getLocation());
    }

    public void recordJump(Player player, int delta) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || delta <= 0) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "jump_count", delta, now);
    }

    public void recordSneakState(Player player, boolean sneaking) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);

        if (sneaking) {
            if (hasNearbyOtherPlayer(player, 5.0D)) {
                session.lastSneakStartedAt = now;
            } else {
                session.lastSneakStartedAt = null;
            }
        } else if (session.lastSneakStartedAt != null
            && Duration.between(session.lastSneakStartedAt, now).toMillis() <= 3000L
            && hasNearbyOtherPlayer(player, 5.0D)) {
            session.sneakGreetingCycles.addLast(now);
            pruneOlderThan(session.sneakGreetingCycles, now, Duration.ofSeconds(3));
            if (session.sneakGreetingCycles.size() >= 5) {
                setStatMax(player, session.playerKey, session.playerName, "sneak_unsnek", 1L, now);
            }
            session.lastSneakStartedAt = null;
        } else if (!sneaking) {
            session.lastSneakStartedAt = null;
        }

        if (!sneaking) {
            if (session.sneakTaskId != null) {
                Bukkit.getScheduler().cancelTask(session.sneakTaskId);
                session.sneakTaskId = null;
            }
            return;
        }

        if (session.sneakTaskId != null) {
            Bukkit.getScheduler().cancelTask(session.sneakTaskId);
        }

        session.sneakTaskId = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            session.sneakTaskId = null;
            if (player.isOnline() && player.isSneaking() && plugin.isAchievementEligible(player)) {
                setStatMax(player, session.playerKey, session.playerName, "sneak_30s", 1L, Instant.now());
            }
        }, 20L * 30L).getTaskId();
    }

    public void recordGlide(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        setStatMax(player, session.playerKey, session.playerName, "superman", 1L, now);
    }

    public void recordFullInventoryDrop(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        int emptyCount = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType().isAir()) {
                emptyCount++;
            }
        }
        if (emptyCount == 1) {
            setStatMax(player, session.playerKey, session.playerName, "full_inv_drop", 1L, now);
        }
    }

    public void recordMerchantTrade(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "trade_count", 1L, now);
    }

    public void recordCriticalHit(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "crit_kill", 1L, now);
        addGameplayScore(player, session, 2, now);
    }

    public void recordFishingSuccess(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        addGameplayScore(player, session, 5, now);
    }

    public void recordAnimalBreed(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "breed_count", 1L, now);
        addGameplayScore(player, session, 3, now);
    }

    public void recordEnchant(Player player) {
        recordEnchant(player, 0, Map.of());
    }

    public void recordAnvilUse(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "anvil_use", 1L, now);
        addGameplayScore(player, session, 5, now);
    }

    public void recordLevelGain(Player player, int gainedLevels) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || gainedLevels <= 0) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        addGameplayScore(player, session, gainedLevels * 2L, now);
    }

    public void recordInventoryOpen(Player player, org.bukkit.event.inventory.InventoryType inventoryType) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        session.inventoryOpen = inventoryType != org.bukkit.event.inventory.InventoryType.CRAFTING
            && inventoryType != org.bukkit.event.inventory.InventoryType.PLAYER;
    }

    public void recordInventoryClose(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session != null) {
            session.inventoryOpen = false;
            markActivity(session, Instant.now());
        }
    }

    public void recordBedEnter(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        session.bedEnteredAt = Instant.now();
        if (player.getWorld().getTime() >= 13000L && player.getWorld().getTime() <= 23000L) {
            session.currentNightIndex = player.getWorld().getFullTime() / 24000L;
            session.sleptThisNight = true;
        }
        markActivity(session, session.bedEnteredAt);
    }

    public void recordBedLeave(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || session.bedEnteredAt == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        if (Duration.between(session.bedEnteredAt, now).toSeconds() >= 1
            && player.getWorld().getTime() < 1000L) {
            incrementStat(player, session.playerKey, session.playerName, "bed_sleep", 1L, now);
            addGameplayScore(player, session, 5, now);
        }
        session.bedEnteredAt = null;
    }

    public void recordBedRejected(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "bed_rejected", 1L, now);
    }

    public void recordNameTagUse(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        addGameplayScore(player, session, 10, now);
    }

    public void recordHotbarSwap(Player player, int slot) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || slot < 0 || slot > 8) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        if (session.hotbarWindowStartedAt == null || Duration.between(session.hotbarWindowStartedAt, now).toMillis() > 1000L) {
            session.hotbarWindowStartedAt = now;
            session.visitedHotbarSlots.clear();
        }
        session.visitedHotbarSlots.add(slot);
        if (session.visitedHotbarSlots.size() == 9) {
            setStatMax(player, session.playerKey, session.playerName, "swap_hotbar", 1L, now);
        }
    }

    public void recordPortalUse(Player player, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        if (cause != org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.NETHER_PORTAL
            && cause != org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.END_PORTAL) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "portal_use", 1L, now);
    }

    public void scanInventoryMilestones(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        boolean foundMap = false;
        boolean foundCompass = false;
        boolean foundLodestoneCompass = false;

        for (ItemStack itemStack : player.getInventory().getContents()) {
            if (itemStack == null || itemStack.getType().isAir()) {
                continue;
            }

            if (itemStack.getType() == Material.MAP || itemStack.getType() == Material.FILLED_MAP) {
                foundMap = true;
            }
            if (itemStack.getType() == Material.COMPASS) {
                foundCompass = true;
                if (itemStack.hasItemMeta()
                    && itemStack.getItemMeta() instanceof CompassMeta compassMeta
                    && compassMeta.hasLodestone()) {
                    foundLodestoneCompass = true;
                }
            }
        }

        ItemStack offHand = player.getInventory().getItemInOffHand();
        if (offHand != null && !offHand.getType().isAir()) {
            if (offHand.getType() == Material.MAP || offHand.getType() == Material.FILLED_MAP) {
                foundMap = true;
            }
            if (offHand.getType() == Material.COMPASS) {
                foundCompass = true;
                if (offHand.hasItemMeta()
                    && offHand.getItemMeta() instanceof CompassMeta compassMeta
                    && compassMeta.hasLodestone()) {
                    foundLodestoneCompass = true;
                }
            }
        }

        if (foundMap) {
            setStatMax(player, session.playerKey, session.playerName, "map_use", 1L, now);
        }
        if (foundCompass) {
            setStatMax(player, session.playerKey, session.playerName, "compass_use", 1L, now);
        }
        if (foundLodestoneCompass) {
            setStatMax(player, session.playerKey, session.playerName, "lodestone", 1L, now);
        }
    }

    public void recordBookWrite(Player player, BookMeta bookMeta) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || bookMeta == null || !bookMeta.hasTitle()) {
            return;
        }

        boolean hasWrittenContent = false;
        for (String page : bookMeta.getPages()) {
            if (page != null && !page.isBlank()) {
                hasWrittenContent = true;
                break;
            }
        }
        if (!hasWrittenContent) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        setStatMax(player, session.playerKey, session.playerName, "book_write", 1L, now);
    }

    public void recordBlockPlace(Player player, Block block) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || block == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        trackPlaceBreakPattern(player, session, block, true, now);
    }

    public void recordDoorInteract(Player player, Block block) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || block == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        session.doorSpamTimes.addLast(now);
        pruneOlderThan(session.doorSpamTimes, now, Duration.ofMinutes(1));
        if (session.doorSpamTimes.size() >= 20) {
            setStatMax(player, session.playerKey, session.playerName, "door_spam", 1L, now);
        }
    }

    public void recordRespawn(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || session.lastDeathAt == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        if (Duration.between(session.lastDeathAt, now).toSeconds() >= 30L) {
            setStatMax(player, session.playerKey, session.playerName, "respawn_slow", 1L, now);
        }
    }

    public void recordChat(Player player, String message) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        session.lastChatAt = now;

        String normalized = normalizeChatMessage(message);
        if (normalized.isEmpty()) {
            return;
        }
        if (normalized.equals(session.lastChatMessage)) {
            session.consecutiveSameMessageCount++;
        } else {
            session.lastChatMessage = normalized;
            session.consecutiveSameMessageCount = 1;
        }
        if (session.consecutiveSameMessageCount >= 5) {
            setStatMax(player, session.playerKey, session.playerName, "same_message", 1L, now);
        }

        if (Bukkit.getOnlinePlayers().size() == 1) {
            incrementStat(player, session.playerKey, session.playerName, "talk_to_self", 1L, now);
        }
    }

    public void recordRenameItem(Player player, ItemStack baseItem, ItemStack resultItem) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || baseItem == null || resultItem == null
            || !resultItem.hasItemMeta() || !resultItem.getItemMeta().hasDisplayName()) {
            return;
        }

        Component resultName = resultItem.getItemMeta().displayName();
        Component baseName = baseItem.hasItemMeta() ? baseItem.getItemMeta().displayName() : null;
        if (resultName == null) {
            return;
        }
        if (resultItem.getType() == baseItem.getType() && resultName.equals(baseName)) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        setStatMax(player, session.playerKey, session.playerName, "rename_item", 1L, now);
    }

    public void recordNetherBedAttempt(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || player.getWorld().getEnvironment() != World.Environment.NETHER) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        setStatMax(player, session.playerKey, session.playerName, "sleep_in_nether", 1L, now);
    }

    public void recordRespawnAnchorUse(Player player, Block block, ItemStack usedItem) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || block == null || block.getType() != Material.RESPAWN_ANCHOR) {
            return;
        }
        if (player.getWorld().getEnvironment() != World.Environment.NETHER) {
            return;
        }

        boolean charged = usedItem != null && usedItem.getType() == Material.GLOWSTONE;
        boolean setSpawn = block.getBlockData() instanceof RespawnAnchor respawnAnchor && respawnAnchor.getCharges() > 0;
        if (!charged && !setSpawn) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        setStatMax(player, session.playerKey, session.playerName, "respawn_anchor", 1L, now);
    }

    public void scanArmorMilestones(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        ItemStack helmet = player.getInventory().getHelmet();
        ItemStack chestplate = player.getInventory().getChestplate();
        ItemStack leggings = player.getInventory().getLeggings();
        ItemStack boots = player.getInventory().getBoots();
        ItemStack[] armor = {helmet, chestplate, leggings, boots};

        trackHelmetSwap(player, session, helmet, now);

        boolean anyArmor = Arrays.stream(armor).anyMatch(item -> item != null && !item.getType().isAir());
        boolean fullArmor = Arrays.stream(armor).allMatch(this::isArmorPiece);
        boolean fullIron = helmet != null && chestplate != null && leggings != null && boots != null
            && IRON_ARMOR.contains(helmet.getType()) && IRON_ARMOR.contains(chestplate.getType())
            && IRON_ARMOR.contains(leggings.getType()) && IRON_ARMOR.contains(boots.getType());
        boolean fullDiamond = helmet != null && chestplate != null && leggings != null && boots != null
            && DIAMOND_ARMOR.contains(helmet.getType()) && DIAMOND_ARMOR.contains(chestplate.getType())
            && DIAMOND_ARMOR.contains(leggings.getType()) && DIAMOND_ARMOR.contains(boots.getType());
        boolean fullNetherite = helmet != null && chestplate != null && leggings != null && boots != null
            && NETHERITE_ARMOR.contains(helmet.getType()) && NETHERITE_ARMOR.contains(chestplate.getType())
            && NETHERITE_ARMOR.contains(leggings.getType()) && NETHERITE_ARMOR.contains(boots.getType())
            && Arrays.stream(armor).allMatch(item -> OreItems.id(item) == null); // adamantite/astrite sit on netherite bases
        boolean fullEnchantArmor = fullArmor && Arrays.stream(armor).allMatch(this::hasAnyEnchant);
        boolean lowDurability = Arrays.stream(armor).anyMatch(this::isArmorLowDurability);

        if (anyArmor) {
            setStatMax(player, session.playerKey, session.playerName, "armor_equip", 1L, now);
        }
        if (fullArmor) {
            setStatMax(player, session.playerKey, session.playerName, "full_armor", 1L, now);
        }
        if (fullIron) {
            setStatMax(player, session.playerKey, session.playerName, "full_iron_armor", 1L, now);
        }
        if (fullDiamond) {
            setStatMax(player, session.playerKey, session.playerName, "full_diamond_armor", 1L, now);
        }
        if (fullNetherite) {
            setStatMax(player, session.playerKey, session.playerName, "full_netherite_armor", 1L, now);
        }
        if (OreEffects.fullSet(player, OreItems.Mat.ADAMANTITE)) {
            setStatMax(player, session.playerKey, session.playerName, "full_adamantite_armor", 1L, now);
        }
        if (OreEffects.fullSet(player, OreItems.Mat.ASTRITE)) {
            setStatMax(player, session.playerKey, session.playerName, "full_astrite_armor", 1L, now);
        }
        if (fullEnchantArmor) {
            setStatMax(player, session.playerKey, session.playerName, "full_enchant_armor", 1L, now);
        }
        if (lowDurability) {
            setStatMax(player, session.playerKey, session.playerName, "armor_durability", 1L, now);
        }
        if (helmet != null && helmet.getType() == Material.CARVED_PUMPKIN) {
            setStatMax(player, session.playerKey, session.playerName, "pumpkin_head", 1L, now);
        }
        if (helmet != null && helmet.getType() == Material.TURTLE_HELMET) {
            setStatMax(player, session.playerKey, session.playerName, "turtle_helmet", 1L, now);
        }
        if (helmet != null && MOB_HEADS.contains(helmet.getType())) {
            setStatMax(player, session.playerKey, session.playerName, "mob_head", 1L, now);
        }
    }

    public void recordConsume(Player player, ItemStack item) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || item == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        trackUniqueFood(player, session, item, now);
        switch (item.getType()) {
            case MILK_BUCKET -> incrementStat(player, session.playerKey, session.playerName, "milk_drink", 1L, now);
            case BREAD -> incrementStat(player, session.playerKey, session.playerName, "bread_eat", 1L, now);
            case APPLE -> incrementStat(player, session.playerKey, session.playerName, "apple_eat", 1L, now);
            case GOLDEN_APPLE -> incrementStat(player, session.playerKey, session.playerName, "golden_apple_eat", 1L, now);
            case ENCHANTED_GOLDEN_APPLE -> incrementStat(player, session.playerKey, session.playerName, "enchanted_apple_eat", 1L, now);
            case ROTTEN_FLESH -> incrementStat(player, session.playerKey, session.playerName, "rotten_flesh_eat", 1L, now);
            case SPIDER_EYE -> incrementStat(player, session.playerKey, session.playerName, "spider_eye_eat", 1L, now);
            default -> {
            }
        }
    }

    public void recordTame(Player player, Entity entity) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        if (entity instanceof Wolf) {
            setStatMax(player, session.playerKey, session.playerName, "tame_wolf", 1L, now);
        }
        if (entity instanceof Cat) {
            setStatMax(player, session.playerKey, session.playerName, "tame_cat", 1L, now);
        }
    }

    public void recordAnimalHurt(Player player, Entity victim) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || !(victim instanceof Tameable tameable) || !tameable.isTamed()) {
            return;
        }
        if (!(victim instanceof Wolf) && !(victim instanceof Cat)) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "animal_hater", 1L, now);
    }

    public void recordCureVillager(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        setStatMax(player, session.playerKey, session.playerName, "cure_villager", 1L, now);
    }

    public void recordProjectileLaunch(Player player, Projectile projectile) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || projectile == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        switch (projectile.getType()) {
            case SNOWBALL -> incrementStat(player, session.playerKey, session.playerName, "snowball_throw", 1L, now);
            case TRIDENT -> incrementStat(player, session.playerKey, session.playerName, "trident_throw", 1L, now);
            case EGG -> incrementStat(player, session.playerKey, session.playerName, "egg_throw", 1L, now);
            default -> {
            }
        }
    }

    public void recordDiamondDrop(Player player, ItemStack droppedItem) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || droppedItem == null || droppedItem.getType() != Material.DIAMOND) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        setStatMax(player, session.playerKey, session.playerName, "throw_away_diamond", 1L, now);
    }

    public void recordShootBow(Player player, ItemStack bow) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || bow == null || bow.getType() != Material.CROSSBOW) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "crossbow_fire", 1L, now);
    }

    public void recordEnchant(Player player, int expLevelCost, Map<Enchantment, Integer> enchants) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "enchant_count", 1L, now);
        if (expLevelCost >= 30) {
            setStatMax(player, session.playerKey, session.playerName, "enchant_lv30", 1L, now);
        }
        inspectEnchantMap(player, session, enchants, now);
        addGameplayScore(player, session, 10, now);
    }

    public void inspectEnchantedItem(Player player, ItemStack itemStack) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || itemStack == null || itemStack.getType().isAir()) {
            return;
        }

        Instant now = Instant.now();
        Map<Enchantment, Integer> enchantments = getAllEnchantments(itemStack);
        if (enchantments.isEmpty()) {
            return;
        }

        markActivity(session, now);
        inspectEnchantMap(player, session, enchantments, now);
    }

    public void recordAnvilEnchant(Player player, ItemStack baseItem, ItemStack resultItem) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || resultItem == null || resultItem.getType().isAir()) {
            return;
        }

        Map<Enchantment, Integer> enchantments = getAllEnchantments(resultItem);
        if (enchantments.isEmpty()) {
            return;
        }
        if (enchantments.equals(getAllEnchantments(baseItem))) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "enchant_count", 1L, now);
        inspectEnchantMap(player, session, enchantments, now);
    }

    public void recordGrindstoneUse(Player player, ItemStack inputA, ItemStack inputB, ItemStack result) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null || result == null || result.getType().isAir()) {
            return;
        }
        if (!hasAnyEnchant(inputA) && !hasAnyEnchant(inputB)) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "grindstone_use", 1L, now);
    }

    public void recordCreeperExplosionHit(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "creeper_explode", 1L, now);
    }

    public void recordCreeperPointBlankSurvival(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "pet_creeper", 1L, now);
    }

    public void recordArrowSelfHit(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        setStatMax(player, session.playerKey, session.playerName, "arrow_self_hit", 1L, now);
    }

    public void recordHitWhileEating(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "hit_while_eating", 1L, now);
    }

    public void recordShieldBlock(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "shield_block", 1L, now);
    }

    public void recordPassiveTntKill(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        setStatMax(player, session.playerKey, session.playerName, "kill_passive_with_tnt", 1L, now);
    }

    public void recordKillOwnPet(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        setStatMax(player, session.playerKey, session.playerName, "kill_own_pet", 1L, now);
    }

    public boolean isPassiveMob(Entity entity) {
        return entity != null && PASSIVE_MOBS.contains(entity.getType());
    }

    public void recordTotemUse(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "totem_use", 1L, now);
    }

    public void recordSculkSensorTrigger(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        incrementStat(player, session.playerKey, session.playerName, "sculk_sensor", 1L, now);
    }

    public void recordWardenEncounter(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Instant now = Instant.now();
        markActivity(session, now);
        setStatMax(player, session.playerKey, session.playerName, "warden_encounter", 1L, now);
    }

    public void tickMinute() {
        Instant now = Instant.now();
        java.util.List<Player> eligiblePlayers = new java.util.ArrayList<>(Bukkit.getOnlinePlayers().stream()
            .filter(plugin::isAchievementEligible)
            .toList());

        for (Player player : eligiblePlayers) {
            if (!plugin.isAchievementEligible(player)) {
                continue;
            }

            SessionState session = sessions.get(player.getUniqueId());
            if (session == null) {
                continue;
            }

            incrementStat(player, session.playerKey, session.playerName, "playtime", 60L, now);
            Duration idle = Duration.between(session.lastActivityAt, now);
            if (idle.compareTo(ACTIVE_IDLE_GRACE) <= 0) {
                session.activeSeconds += 60L;
            }
            if (idle.compareTo(AFK_ACHIEVEMENT_TIME) >= 0) {
                setStatMax(player, session.playerKey, session.playerName, "afk_5min", 1L, now);
            }

            ZonedDateTime current = now.atZone(activityZoneId);
            int hour = current.getHour();
            // Per-day playtime for the client menu's 7-day chart.
            incrementStat(player, session.playerKey, session.playerName, "playtime_day:" + current.toLocalDate(), 60L, now);
            recordTimeWindowPresence(player, session, now);

            if (session.activeSeconds >= 24L * 3600L) {
                setStatMax(player, session.playerKey, session.playerName, "cruise_24h", 1L, now);
            }

            long worldTime = player.getWorld().getTime();
            if (worldTime >= 13000L && worldTime <= 23000L) {
                incrementStat(player, session.playerKey, session.playerName, "night_play", 60L, now);
                long nightIndex = player.getWorld().getFullTime() / 24000L;
                if (session.currentNightIndex == null || session.currentNightIndex.longValue() != nightIndex) {
                    session.currentNightIndex = nightIndex;
                    session.sleptThisNight = false;
                    session.noSleepCountedThisNight = false;
                }
            } else if (session.currentNightIndex != null && !session.noSleepCountedThisNight && worldTime < 1000L) {
                if (!session.sleptThisNight) {
                    incrementStat(player, session.playerKey, session.playerName, "no_sleep_count", 1L, now);
                }
                session.noSleepCountedThisNight = true;
            }

            evaluateTimeBasedMilestones(player, session, now);
        }

        updateBuddyTimes(eligiblePlayers, now);
    }

    public void tickLight() {
        for (Map.Entry<UUID, SessionState> entry : sessions.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !plugin.isAchievementEligible(player)) {
                continue;
            }

            SessionState session = entry.getValue();
            Instant now = Instant.now();
            int lightLevel = player.getLocation().getBlock().getLightLevel();
            if (lightLevel <= 3) {
                session.lowLightTicks++;
                if (session.lowLightTicks >= 20 * 60 * 5) {
                    setStatMax(player, session.playerKey, session.playerName, "dark_child", 1L, now);
                }
            } else {
                session.lowLightTicks = 0;
            }

            if (player.getLocation().getPitch() <= -80.0F) {
                session.lookUpTicks++;
                if (session.lookUpTicks >= LOOK_TICKS) {
                    setStatMax(player, session.playerKey, session.playerName, "look_up_5min", 1L, now);
                }
            } else {
                session.lookUpTicks = 0;
            }

            if (player.getLocation().getPitch() >= 80.0F) {
                session.lookDownTicks++;
                if (session.lookDownTicks >= LOOK_TICKS) {
                    setStatMax(player, session.playerKey, session.playerName, "look_down_5min", 1L, now);
                }
            } else {
                session.lookDownTicks = 0;
            }

            if (isPlayerStandingStill(session, player.getLocation())) {
                if (player.getWorld().hasStorm() && isOpenToSky(player.getLocation())) {
                    session.standRainTicks++;
                    if (session.standRainTicks >= 20 * 60 * 5) {
                        setStatMax(player, session.playerKey, session.playerName, "stand_rain", 1L, now);
                    }
                } else {
                    session.standRainTicks = 0;
                }

                Block targetBlock = player.getTargetBlockExact(1, FluidCollisionMode.NEVER);
                if (targetBlock != null && targetBlock.getType().isSolid()) {
                    session.stareAtWallTicks++;
                    if (session.stareAtWallTicks >= 20 * 60 * 5) {
                        setStatMax(player, session.playerKey, session.playerName, "stare_at_wall", 1L, now);
                    }
                } else {
                    session.stareAtWallTicks = 0;
                }
            } else {
                session.standRainTicks = 0;
                session.stareAtWallTicks = 0;
            }

            Entity targetEntity = player.getTargetEntity(16);
            if (targetEntity instanceof Player targetPlayer
                && !targetPlayer.getUniqueId().equals(player.getUniqueId())
                && plugin.isAchievementEligible(targetPlayer)) {
                session.starePlayerTicks++;
                if (session.starePlayerTicks >= 20 * 60 * 3) {
                    setStatMax(player, session.playerKey, session.playerName, "afk_stare_player", 1L, now);
                }
            } else {
                session.starePlayerTicks = 0;
            }
        }
    }

    // ---- API for ExtraAchievements (0.2 review additions) ----

    /** True while the player has an achievement session (eligible and joined). */
    public boolean isTracked(Player player) {
        return sessions.containsKey(player.getUniqueId());
    }

    public void addStat(Player player, String statKey, long delta) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session != null && delta > 0L) {
            Instant now = Instant.now();
            markActivity(session, now);
            incrementStat(player, session.playerKey, session.playerName, statKey, delta, now);
        }
    }

    /** Raises the stat to value (never lowers it). */
    public void raiseStat(Player player, String statKey, long value) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session != null) {
            setStatMax(player, session.playerKey, session.playerName, statKey, value, Instant.now());
        }
    }

    /** One-off achievements: sets the stat to 1. */
    public void markStat(Player player, String statKey) {
        raiseStat(player, statKey, 1L);
    }

    /** Overwrites a stat without unlocking anything (for streak counters that reset). */
    public void putStat(Player player, String statKey, long value) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }
        try {
            long current = repository.getStat(session.playerKey, statKey);
            repository.addStat(session.playerKey, statKey, value - current, Instant.now());
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to put stat " + statKey + ": " + exception.getMessage());
        }
    }

    public long getStat(Player player, String statKey) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return 0L;
        }
        try {
            return repository.getStat(session.playerKey, statKey);
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to read stat " + statKey + ": " + exception.getMessage());
            return 0L;
        }
    }

    /**
     * Counts a member of a set once: the first time (marker key "set:&lt;set&gt;:&lt;member&gt;") it raises
     * counterKey by one. Returns true when the member was new.
     */
    public boolean addToSet(Player player, String set, String member, String counterKey) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return false;
        }
        String markerKey = "set:" + set + ":" + member;
        try {
            if (repository.hasStat(session.playerKey, markerKey)) {
                return false;
            }
            Instant now = Instant.now();
            repository.setStatMax(session.playerKey, markerKey, 1L, now);
            incrementStat(player, session.playerKey, session.playerName, counterKey, 1L, now);
            return true;
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to update set " + set + ": " + exception.getMessage());
            return false;
        }
    }

    public int countStatsByPrefix(Player player, String prefix) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return 0;
        }
        try {
            return repository.countStatsByPrefix(session.playerKey, prefix);
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to count stats " + prefix + ": " + exception.getMessage());
            return 0;
        }
    }

    public boolean hasSetMember(Player player, String set, String member) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return false;
        }
        try {
            return repository.hasStat(session.playerKey, "set:" + set + ":" + member);
        } catch (SQLException exception) {
            return false;
        }
    }

    public Instant getLastActivity(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        return session == null ? null : session.lastActivityAt;
    }

    public Instant getFirstJoinedAt(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        return session == null ? null : session.firstJoinedAt;
    }

    public String getSessionPlayerKey(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        return session == null ? null : session.playerKey;
    }

    public ZoneId getActivityZoneId() {
        return activityZoneId;
    }

    /** Greeter: meeting a member on the day they first joined. Counted once per new member. */
    public void recordGreet(Player greeter, Player newcomer) {
        SessionState newcomerSession = sessions.get(newcomer.getUniqueId());
        if (newcomerSession == null || newcomerSession.firstJoinedAt == null) {
            return;
        }
        LocalDate today = LocalDate.now(activityZoneId);
        if (!newcomerSession.firstJoinedAt.atZone(activityZoneId).toLocalDate().equals(today)) {
            return;
        }
        addToSet(greeter, "greeted", newcomerSession.playerKey, "greeter_count");
    }

    public void shutdown() {
        for (Map.Entry<UUID, SessionState> entry : sessions.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null) {
                flushPendingTravel(player, entry.getValue(), Instant.now());
            }
        }
        sessions.clear();
    }

    public boolean isNoobDeath(Player player) {
        SessionState session = sessions.get(player.getUniqueId());
        if (session == null) {
            return false;
        }

        long sessionPlaytime = Duration.between(session.sessionStartedAt, Instant.now()).toSeconds();
        return session.playtimeAtSessionStart + sessionPlaytime <= 180L;
    }

    private void updateLoginStats(
        Player player,
        PlayerAchievementProfile profile,
        String playerName,
        Instant now,
        LocalDate today
    ) throws SQLException {
        Instant reference = profile.lastQuitAt() != null ? profile.lastQuitAt() : profile.lastJoinedAt();
        if (reference != null) {
            Duration gap = Duration.between(reference, now);
            if (!gap.isNegative()) {
                long gapDays = gap.toDays();
                if (gapDays >= 14L) {
                    incrementStat(player, profile.playerKey(), playerName, "comeback_14d", 1L, now);
                } else if (gapDays >= 7L) {
                    incrementStat(player, profile.playerKey(), playerName, "comeback_7d", 1L, now);
                } else if (gapDays >= 3L) {
                    incrementStat(player, profile.playerKey(), playerName, "comeback_3d", 1L, now);
                }
            }
        }

        int consecutiveDays = calculateConsecutiveDays(profile.lastSeenDate(), today, profile.consecutiveDays());
        repository.updateJoinState(profile.playerKey(), playerName, now, today, consecutiveDays);
        setStatMax(player, profile.playerKey(), playerName, "consecutive_days", consecutiveDays, now);
    }

    private void recordTimeWindowPresence(Player player, SessionState session, Instant now) {
        ZonedDateTime current = now.atZone(activityZoneId);
        LocalDate date = current.toLocalDate();
        int hour = current.getHour();

        if (hour >= 0 && hour < 4) {
            if (!session.nightOwlCounted) {
                markDailyWindowStat(player, session, "night_owl_day:" + date, "night_owl_count", now);
                session.nightOwlCounted = true;
            }
        } else {
            session.nightOwlCounted = false;
        }

        if (hour >= 6 && hour < 8) {
            if (!session.earlyBirdCounted) {
                markDailyWindowStat(player, session, "early_bird_day:" + date, "early_bird_count", now);
                session.earlyBirdCounted = true;
            }
        } else {
            session.earlyBirdCounted = false;
        }
    }

    private void markDailyWindowStat(Player player, SessionState session, String markerKey, String statKey, Instant now) {
        try {
            if (repository.getStat(session.playerKey, markerKey) > 0L) {
                return;
            }

            repository.setStatMax(session.playerKey, markerKey, 1L, now);
            incrementStat(player, session.playerKey, session.playerName, statKey, 1L, now);
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to update time-window stat " + statKey + ": " + exception.getMessage());
        }
    }

    private int calculateConsecutiveDays(LocalDate lastSeenDate, LocalDate today, int currentValue) {
        if (lastSeenDate == null) {
            return 1;
        }
        if (lastSeenDate.equals(today)) {
            return Math.max(currentValue, 1);
        }
        if (lastSeenDate.plusDays(1L).equals(today)) {
            return Math.max(currentValue + 1, 1);
        }
        return 1;
    }

    private void inspectLocationMilestones(Player player, SessionState session, Location location) {
        Instant now = Instant.now();
        int y = location.getBlockY();
        setStatMax(player, session.playerKey, session.playerName, "highest_y", y, now);
        setStatMin(player, session.playerKey, session.playerName, "lowest_y", y, now);
        if (y <= 0) {
            setStatMax(player, session.playerKey, session.playerName, "depth_y0", 1L, now);
        }
        if (y <= -50) {
            setStatMax(player, session.playerKey, session.playerName, "depth_y-50", 1L, now);
        }
        if (y <= -64) {
            setStatMax(player, session.playerKey, session.playerName, "depth_y-64", 1L, now);
        }
        if (y >= 256) {
            setStatMax(player, session.playerKey, session.playerName, "height_y256", 1L, now);
        }
        if (y >= 320) {
            setStatMax(player, session.playerKey, session.playerName, "height_y320", 1L, now);
        }

        if (location.getWorld() == null) {
            return;
        }

        Biome biome = location.getWorld().getBiome(location.getBlockX(), location.getBlockY(), location.getBlockZ());
        NamespacedKey biomeKey = biome.getKey();
        String biomeName = biomeKey.getKey();

        if (!biomeName.equals(session.lastBiomeKey)) {
            session.lastBiomeKey = biomeName;
            awardUniqueExplorationScore(player, session, "biome_seen:" + biomeName, 50, now);
        }

        switch (biomeName) {
            case "desert" -> setStatMax(player, session.playerKey, session.playerName, "biome_desert", 1L, now);
            case "jungle", "sparse_jungle", "bamboo_jungle" -> setStatMax(player, session.playerKey, session.playerName, "biome_jungle", 1L, now);
            case "mushroom_fields" -> setStatMax(player, session.playerKey, session.playerName, "biome_mushroom", 1L, now);
            case "mangrove_swamp" -> setStatMax(player, session.playerKey, session.playerName, "biome_mangrove", 1L, now);
            case "cherry_grove" -> setStatMax(player, session.playerKey, session.playerName, "biome_cherry", 1L, now);
            case "deep_ocean", "deep_cold_ocean", "deep_frozen_ocean", "deep_lukewarm_ocean" ->
                setStatMax(player, session.playerKey, session.playerName, "biome_deep_ocean", 1L, now);
            default -> {
                if (SNOW_BIOME_KEYS.contains(biomeName)) {
                    setStatMax(player, session.playerKey, session.playerName, "biome_snow", 1L, now);
                }
            }
        }
    }

    private void evaluateTimeBasedMilestones(Player player, SessionState session, Instant now) {
        try {
            long playtime = repository.getStat(session.playerKey, "playtime");
            long playtimeAtDeath = repository.getStat(session.playerKey, "playtime_at_death");
            if (playtime - playtimeAtDeath >= 604800L) {
                setStatMax(player, session.playerKey, session.playerName, "no_death_week", 1L, now);
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to evaluate time-based milestones: " + exception.getMessage());
        }
    }

    private void updateBuddyTimes(java.util.List<Player> eligiblePlayers, Instant now) {
        for (int leftIndex = 0; leftIndex < eligiblePlayers.size(); leftIndex++) {
            Player left = eligiblePlayers.get(leftIndex);
            SessionState leftSession = sessions.get(left.getUniqueId());
            if (leftSession == null) {
                continue;
            }

            for (int rightIndex = leftIndex + 1; rightIndex < eligiblePlayers.size(); rightIndex++) {
                Player right = eligiblePlayers.get(rightIndex);
                SessionState rightSession = sessions.get(right.getUniqueId());
                if (rightSession == null) {
                    continue;
                }

                updateBuddyTimeForPlayer(left, leftSession, rightSession.playerKey, now);
                updateBuddyTimeForPlayer(right, rightSession, leftSession.playerKey, now);
            }
        }
    }

    private void updateBuddyTimeForPlayer(Player player, SessionState session, String partnerKey, Instant now) {
        try {
            long sharedSeconds = repository.addStat(session.playerKey, "buddy:" + partnerKey, 60L, now);
            setStatMax(player, session.playerKey, session.playerName, "buddy_time_max", sharedSeconds, now);
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to update buddy time: " + exception.getMessage());
        }
    }

    private void recordLoginPatterns(Player player, SessionState session, Instant now) {
        Deque<Instant> history = recentJoinTimes.computeIfAbsent(session.playerKey, ignored -> new ArrayDeque<>());
        history.addLast(now);
        pruneOlderThan(history, now, Duration.ofMinutes(1));
        if (history.size() >= 3) {
            setStatMax(player, session.playerKey, session.playerName, "login_logout_fast", 1L, now);
        }
    }

    private void evaluatePassiveHunter(Player player, SessionState session, long passiveKills, Instant now) {
        try {
            long nonPassiveKills = Math.max(0L, repository.getStat(session.playerKey, "mob_kill") - passiveKills);
            if (passiveKills >= 50L && passiveKills >= nonPassiveKills * 5L) {
                setStatMax(player, session.playerKey, session.playerName, "attack_passive", 1L, now);
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to evaluate passive kill ratio: " + exception.getMessage());
        }
    }

    private void trackUniqueFood(Player player, SessionState session, ItemStack item, Instant now) {
        Material material = item.getType();
        // our dishes count too, each as its own kind (#46 decision 4, #49 B5)
        var food = plugin.getFoodService() == null ? null : plugin.getFoodService().items();
        var def = food == null ? null : food.def(item);
        String markerKey;
        if (def != null) {
            markerKey = "food_seen:pyundlekit_" + def.id();
        } else if (material != null && material.isEdible()) {
            markerKey = "food_seen:" + material.name().toLowerCase(Locale.ROOT);
        } else {
            return;
        }
        try {
            if (repository.getStat(session.playerKey, markerKey) > 0L) {
                return;
            }

            repository.setStatMax(session.playerKey, markerKey, 1L, now);
            incrementStat(player, session.playerKey, session.playerName, "unique_food_eat", 1L, now);
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to track unique food: " + exception.getMessage());
        }
    }

    private void trackStraightDownBreak(SessionState session, Player player, Block block) {
        Location location = player.getLocation();
        boolean sameColumn = block.getX() == location.getBlockX() && block.getZ() == location.getBlockZ();
        boolean directlyBelow = block.getY() == location.getBlockY() - 1;
        if (sameColumn && directlyBelow) {
            session.straightDownBreakCount++;
        } else {
            session.straightDownBreakCount = 0;
        }
    }

    private void trackPlaceBreakPattern(Player player, SessionState session, Block block, boolean placed, Instant now) {
        String blockKey = toBlockKey(block);
        if (placed) {
            if (session.pendingPlacedBlockKey != null) {
                session.placeBreakStreak = 0;
            }
            session.pendingPlacedBlockKey = blockKey;
            return;
        }

        if (session.pendingPlacedBlockKey == null || !session.pendingPlacedBlockKey.equals(blockKey)) {
            session.placeBreakStreak = 0;
            session.pendingPlacedBlockKey = null;
            return;
        }

        session.pendingPlacedBlockKey = null;
        if (blockKey.equals(session.lastPlaceBreakCycleKey)) {
            session.placeBreakStreak++;
        } else {
            session.lastPlaceBreakCycleKey = blockKey;
            session.placeBreakStreak = 1;
        }
        if (session.placeBreakStreak >= 10) {
            setStatMax(player, session.playerKey, session.playerName, "place_break_same", 1L, now);
        }
    }

    private String toBlockKey(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private void markActivity(SessionState session, Instant now) {
        session.lastActivityAt = now;
    }

    private void pruneOlderThan(Deque<Instant> deque, Instant now, Duration window) {
        while (!deque.isEmpty() && Duration.between(deque.peekFirst(), now).compareTo(window) > 0) {
            deque.removeFirst();
        }
    }

    private boolean isRainShovelBreak(Player player, Material brokenBlockType) {
        ItemStack heldItem = player.getInventory().getItemInMainHand();
        return SHOVELS.contains(heldItem.getType())
            && player.getWorld().hasStorm()
            && isOpenToSky(player.getLocation())
            && brokenBlockType.isBlock();
    }

    private boolean isWrongToolBreak(Block block, ItemStack heldItem) {
        Material blockType = block.getType();
        Material heldType = heldItem == null ? Material.AIR : heldItem.getType();

        if (heldType != Material.AIR) {
            return false;
        }

        if (Tag.MINEABLE_PICKAXE.isTagged(blockType)) {
            return true;
        }
        if (Tag.MINEABLE_AXE.isTagged(blockType)) {
            return true;
        }
        if (Tag.MINEABLE_SHOVEL.isTagged(blockType)) {
            return true;
        }
        if (Tag.MINEABLE_HOE.isTagged(blockType)) {
            return true;
        }
        return false;
    }

    private boolean isOpenToSky(Location location) {
        return location.getWorld() != null && location.getBlock().getLightFromSky() >= 12;
    }

    private boolean isPlayerStandingStill(SessionState session, Location location) {
        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();
        boolean same = session.lastStationaryBlockX != null
            && session.lastStationaryBlockX == x
            && session.lastStationaryBlockY == y
            && session.lastStationaryBlockZ == z;
        session.lastStationaryBlockX = x;
        session.lastStationaryBlockY = y;
        session.lastStationaryBlockZ = z;
        return same;
    }

    private boolean isFacingSolidBlock(Location location, Player player) {
        Block facing = location.getBlock().getRelative(player.getFacing());
        return facing.getType().isSolid();
    }

    private boolean isOnLava(Location location) {
        return location.getWorld() != null
            && (location.getBlock().getType() == Material.LAVA
            || location.getBlock().getRelative(0, -1, 0).getType() == Material.LAVA);
    }

    private boolean isInLava(Location location) {
        return location.getWorld() != null
            && (location.getBlock().getType() == Material.LAVA
            || location.clone().add(0, 1, 0).getBlock().getType() == Material.LAVA);
    }

    private boolean sameItemType(ItemStack left, ItemStack right) {
        Material leftType = left == null ? Material.AIR : left.getType();
        Material rightType = right == null ? Material.AIR : right.getType();
        return leftType == rightType;
    }

    private void trackHelmetSwap(Player player, SessionState session, ItemStack helmet, Instant now) {
        Material currentType = helmet == null ? Material.AIR : helmet.getType();
        if (session.lastObservedHelmetType == null) {
            session.lastObservedHelmetType = currentType;
            return;
        }
        if (session.lastObservedHelmetType == currentType) {
            return;
        }

        session.lastObservedHelmetType = currentType;
        session.helmetSwapTimes.addLast(now);
        pruneOlderThan(session.helmetSwapTimes, now, Duration.ofMinutes(1));
        if (session.helmetSwapTimes.size() >= 10) {
            setStatMax(player, session.playerKey, session.playerName, "helmet_swap", 1L, now);
        }
    }

    private boolean hasNearbyOtherPlayer(Player player, double radius) {
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (onlinePlayer.getUniqueId().equals(player.getUniqueId())) {
                continue;
            }
            if (!plugin.isAchievementEligible(onlinePlayer)) {
                continue;
            }
            if (!onlinePlayer.getWorld().getUID().equals(player.getWorld().getUID())) {
                continue;
            }
            if (onlinePlayer.getLocation().distance(player.getLocation()) <= radius) {
                return true;
            }
        }
        return false;
    }

    private String normalizeChatMessage(String message) {
        if (message == null) {
            return "";
        }
        return message.trim().replaceAll("\\s+", " ");
    }

    private void trackMovementState(Player player, SessionState session, Location from, Location to, Instant now) {
        boolean positionChanged = from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ();
        double yawDelta = signedAngleDelta(from.getYaw(), to.getYaw());
        double pitchDelta = Math.abs(to.getPitch() - from.getPitch());
        double horizontalDistance = Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ());

        if (Math.abs(yawDelta) > 0.1D || pitchDelta > 0.1D) {
            markActivity(session, now);
        }

        if (player.isSprinting()
            && horizontalDistance < 0.02D
            && isFacingSolidBlock(to, player)
            && (session.lastSprintIntoWallAt == null || Duration.between(session.lastSprintIntoWallAt, now).toMillis() >= 250L)) {
            session.lastSprintIntoWallAt = now;
            incrementStat(player, session.playerKey, session.playerName, "sprint_into_wall", 1L, now);
        }

        if (Math.abs(yawDelta) > 0.1D) {
            if (session.lastRotationAt != null && Duration.between(session.lastRotationAt, now).toSeconds() > 2L) {
                session.accumulatedYawRotation = 0D;
                session.lastYawSign = 0;
            }
            int currentSign = yawDelta > 0 ? 1 : -1;
            if (session.lastYawSign != 0 && session.lastYawSign != currentSign) {
                session.accumulatedYawRotation = 0D;
            }
            session.lastYawSign = currentSign;
            session.accumulatedYawRotation += Math.abs(yawDelta);
            session.lastRotationAt = now;
            if (session.accumulatedYawRotation >= 1440D) {
                setStatMax(player, session.playerKey, session.playerName, "dizzy", 1L, now);
            }
        } else if (session.lastRotationAt != null && Duration.between(session.lastRotationAt, now).toSeconds() > 2L) {
            session.accumulatedYawRotation = 0D;
            session.lastYawSign = 0;
        }

        if (positionChanged && to.getWorld() != null) {
            Chunk chunk = to.getChunk();
            String chunkKey = to.getWorld().getUID() + ":" + chunk.getX() + ":" + chunk.getZ();
            if (!chunkKey.equals(session.lastChunkKey)) {
                session.lastChunkKey = chunkKey;
            }
        }
    }

    private double signedAngleDelta(float fromYaw, float toYaw) {
        double delta = (toYaw - fromYaw) % 360D;
        if (delta > 180D) delta -= 360D;
        if (delta < -180D) delta += 360D;
        return delta;
    }

    private void flushPendingTravel(Player player, SessionState session, Instant now) {
        if (session.pendingTravelBlocks <= 0L) {
            return;
        }

        incrementStat(player, session.playerKey, session.playerName, "travel_distance", session.pendingTravelBlocks, now);
        if (session.pendingNetherBlocks > 0L) {
            incrementStat(player, session.playerKey, session.playerName, "nether_distance", session.pendingNetherBlocks, now);
            session.pendingNetherBlocks = 0L;
        }
        if (session.pendingEndBlocks > 0L) {
            incrementStat(player, session.playerKey, session.playerName, "end_distance", session.pendingEndBlocks, now);
            session.pendingEndBlocks = 0L;
        }
        if (session.pendingBoatBlocks > 0L) {
            incrementStat(player, session.playerKey, session.playerName, "boat_distance", session.pendingBoatBlocks, now);
            session.pendingBoatBlocks = 0L;
        }
        if (session.pendingHorseBlocks > 0L) {
            incrementStat(player, session.playerKey, session.playerName, "horse_distance", session.pendingHorseBlocks, now);
            session.pendingHorseBlocks = 0L;
        }
        if (session.pendingMinecartBlocks > 0L) {
            incrementStat(player, session.playerKey, session.playerName, "minecart_distance", session.pendingMinecartBlocks, now);
            session.pendingMinecartBlocks = 0L;
        }
        if (session.pendingStriderBlocks > 0L) {
            incrementStat(player, session.playerKey, session.playerName, "strider_lava_distance", session.pendingStriderBlocks, now);
            session.pendingStriderBlocks = 0L;
        }
        session.travelScoreRemainder += session.pendingTravelScoreBlocks;
        long awardedUnits = session.travelScoreRemainder / TRAVEL_SCORE_BLOCKS_PER_POINT;
        if (awardedUnits > 0) {
            session.travelScoreRemainder -= awardedUnits * TRAVEL_SCORE_BLOCKS_PER_POINT;
            addGameplayScore(player, session, awardedUnits, now);
        }
        session.pendingTravelBlocks = 0L;
        session.pendingTravelScoreBlocks = 0L;
    }

    private void awardBlockBreakScore(Player player, SessionState session, Material material, boolean harvestedCrop, Instant now) {
        long points;
        if (material == Material.ANCIENT_DEBRIS) {
            points = 49;
        } else if (DIAMOND_ORES.contains(material)) {
            points = 19;
        } else if (GOLD_ORES.contains(material)
            || REDSTONE_ORES.contains(material)
            || LAPIS_ORES.contains(material)
            || EMERALD_ORES.contains(material)) {
            points = 7;
        } else if (IRON_ORES.contains(material)) {
            points = 4;
        } else if (COAL_ORES.contains(material) || COPPER_ORES.contains(material)) {
            points = 2;
        } else if (harvestedCrop) {
            points = 1;
        } else {
            points = 0;
        }

        addGameplayScore(player, session, points, now);
    }

    private void awardUniqueExplorationScore(Player player, SessionState session, String markerKey, long points, Instant now) {
        try {
            if (repository.getStat(session.playerKey, markerKey) > 0L) {
                return;
            }
            repository.setStatMax(session.playerKey, markerKey, 1L, now);
            addGameplayScore(player, session, points, now);
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to mark exploration score " + markerKey + ": " + exception.getMessage());
        }
    }

    private void addGameplayScore(Player player, SessionState session, long points, Instant now) {
        // Activity points were abolished in 0.2: only achievement points count now.
    }

    private long incrementStat(Player player, String playerKey, String playerName, String statKey, long delta, Instant now) {
        try {
            long nextValue = repository.addStat(playerKey, statKey, delta, now);
            evaluateAchievements(player, playerKey, playerName, statKey, nextValue, now);
            return nextValue;
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to increment stat " + statKey + ": " + exception.getMessage());
            return 0L;
        }
    }

    private long setStatMax(Player player, String playerKey, String playerName, String statKey, long value, Instant now) {
        try {
            long nextValue = repository.setStatMax(playerKey, statKey, value, now);
            evaluateAchievements(player, playerKey, playerName, statKey, nextValue, now);
            return nextValue;
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to update stat " + statKey + ": " + exception.getMessage());
            return 0L;
        }
    }

    private long setStatMin(Player player, String playerKey, String playerName, String statKey, long value, Instant now) {
        try {
            long nextValue = repository.setStatMin(playerKey, statKey, value, now);
            evaluateAchievements(player, playerKey, playerName, statKey, nextValue, now);
            return nextValue;
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to update min stat " + statKey + ": " + exception.getMessage());
            return 0L;
        }
    }

    private void evaluateAchievements(
        Player player,
        String playerKey,
        String playerName,
        String statKey,
        long currentValue,
        Instant now
    ) throws SQLException {
        for (AchievementDef definition : AchievementDefs.getByStatKey(statKey)) {
            if (currentValue < definition.threshold()) {
                continue;
            }

            AchievementUnlockResult unlockResult = repository.unlockAchievement(playerKey, playerName, definition, currentValue, now);
            if (unlockResult == null) {
                continue;
            }

            announceUnlock(player, unlockResult);
            notifyAchievementUpdate(unlockResult.definition().id());
            repository.addStat(playerKey, "score", unlockResult.awardedPoints(), now);
            // open menus show my count, rank and score, the achievement list and everyone's ranking
            if (plugin.getMenuChannel() != null) {
                plugin.getMenuChannel().menuChangedForAll();
            }

            int unlockedCount = repository.getUnlockedCountForAll(playerKey);
            if (unlockedCount >= AchievementDefs.getAllAchievementsRequiredCount()) {
                long allValue = repository.setStatMax(playerKey, "all_achievements", 1L, now);
                if (!AchievementDefs.ALL_ACHIEVEMENTS_ID.equals(definition.id())) {
                    evaluateAchievements(player, playerKey, playerName, "all_achievements", allValue, now);
                }
            }
        }
    }

    private void announceUnlock(Player player, AchievementUnlockResult result) {
        Component achievementName = Component.text(result.definition().name(), NamedTextColor.GREEN);
        dev.shyunku.pyundlekit.menu.MenuChannel menu = plugin.getMenuChannel();
        boolean toast = menu != null && menu.showsAchievementToast(player);
        TitleDefs.Title title = TitleDefs.of(result.definition().id());

        if (result.firstUnlock()) {
            Component playerName = Component.text(plugin.getTrackedPlayerName(player), NamedTextColor.GOLD);
            Component message = Component.empty()
                .append(playerName)
                .append(Component.text("님이 ", NamedTextColor.WHITE))
                .append(achievementName)
                .append(Component.text(" 업적을 ", NamedTextColor.WHITE))
                .append(Component.text("최초로 달성", NamedTextColor.AQUA))
                .append(Component.text("했습니다!", NamedTextColor.WHITE));

            // Server-wide announcement. Without the toast the player gets their own chat line below instead.
            for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                boolean self = onlinePlayer.equals(player);
                if (self ? toast : plugin.wantsAlert(onlinePlayer, "achievement")) {
                    onlinePlayer.sendMessage(message);
                }
            }
        }

        if (toast) {
            // The client shows a card at the top right (or its own chat line if the player turned the card off).
            com.google.gson.JsonObject payload = new com.google.gson.JsonObject();
            payload.addProperty("t", "achievement");
            payload.addProperty("icon", AchievementIcons.iconFor(result.definition()));
            payload.addProperty("name", result.definition().name());
            payload.addProperty("order", result.order());
            payload.addProperty("first", result.firstUnlock());
            if (title != null) {
                payload.addProperty("title", title.name());
                payload.addProperty("titleColor", title.color());
            }
            menu.sendRaw(player, payload);
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0F, result.firstUnlock() ? 1.2F : 1.0F);
            return;
        }

        // Personal line with the unlock order; no points in game (they are for the admin page only).
        Component order = result.firstUnlock()
            ? Component.text("최초", NamedTextColor.GOLD, TextDecoration.BOLD)
            : Component.text(result.order() + "번째", NamedTextColor.WHITE);
        player.sendMessage(Component.empty()
            .append(Component.text("[", NamedTextColor.WHITE))
            .append(achievementName)
            .append(Component.text("] 업적을 서버에서 ", NamedTextColor.WHITE))
            .append(order)
            .append(Component.text("로 달성했습니다!", NamedTextColor.WHITE)));
        if (title != null) {
            player.sendMessage(Component.text("칭호 획득: ", NamedTextColor.GRAY)
                .append(Component.text(title.name(), net.kyori.adventure.text.format.TextColor.color(title.color()))));
        }

        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0F, result.firstUnlock() ? 1.2F : 1.0F);
    }

    private boolean isBareHand(Player player) {
        ItemStack itemInMainHand = player.getInventory().getItemInMainHand();
        return itemInMainHand.getType().isAir();
    }

    private boolean isAtFullHealth(Player player) {
        if (player.getAttribute(Attribute.MAX_HEALTH) == null) {
            return false;
        }
        double maxHealth = player.getAttribute(Attribute.MAX_HEALTH).getValue();
        return player.getHealth() >= maxHealth - 0.01D;
    }

    private boolean wasKilledByOwnTnt(Player player) {
        if (!(player.getLastDamageCause() instanceof org.bukkit.event.entity.EntityDamageByEntityEvent damageByEntityEvent)) {
            return false;
        }
        if (!(damageByEntityEvent.getDamager() instanceof org.bukkit.entity.TNTPrimed primedTnt)) {
            return false;
        }
        return primedTnt.getSource() instanceof Player sourcePlayer
            && sourcePlayer.getUniqueId().equals(player.getUniqueId());
    }

    private boolean wasKilledByFallingAnvil(Player player) {
        if (!(player.getLastDamageCause() instanceof org.bukkit.event.entity.EntityDamageByEntityEvent damageByEntityEvent)) {
            return false;
        }
        if (!(damageByEntityEvent.getDamager() instanceof FallingBlock fallingBlock)) {
            return false;
        }
        return ANVIL_MATERIALS.contains(fallingBlock.getBlockData().getMaterial());
    }

    private boolean isBabyMobDeath(Player player) {
        if (!(player.getLastDamageCause() instanceof org.bukkit.event.entity.EntityDamageByEntityEvent damageByEntityEvent)) {
            return false;
        }

        Entity damager = damageByEntityEvent.getDamager();
        if (damager instanceof org.bukkit.entity.Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
            damager = shooter;
        }

        if (damager instanceof org.bukkit.entity.Zombie zombie) {
            return zombie.isBaby();
        }
        if (damager instanceof org.bukkit.entity.Piglin piglin) {
            return piglin.isBaby();
        }
        return false;
    }

    private boolean isHeadSuffocationDeath(Player player) {
        if (player.getLastDamageCause() == null
            || player.getLastDamageCause().getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.SUFFOCATION) {
            return false;
        }
        Material headBlock = player.getLocation().clone().add(0, 1, 0).getBlock().getType();
        return SUFFOCATION_HEAD_BLOCKS.contains(headBlock);
    }

    private boolean isStraightDownDeath(Player player, SessionState session) {
        if (player.getLastDamageCause() == null) {
            return false;
        }
        return session.straightDownBreakCount >= 3
            && (player.getLastDamageCause().getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.LAVA
            || player.getLastDamageCause().getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.VOID);
    }

    private boolean isNearOwnRespawnPoint(Player player) {
        Location respawn = player.getPotentialRespawnLocation();
        Location location = player.getLocation();
        return respawn != null
            && respawn.getWorld() != null
            && respawn.getWorld().equals(location.getWorld())
            && respawn.distanceSquared(location) <= 10.0D * 10.0D;
    }

    private boolean isInventoryOpenDeath(SessionState session) {
        return session.inventoryOpen;
    }

    private boolean isStarveWithFood(Player player) {
        if (player.getLastDamageCause() == null
            || player.getLastDamageCause().getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.STARVATION) {
            return false;
        }

        for (ItemStack itemStack : player.getInventory().getContents()) {
            if (itemStack != null && itemStack.getType().isEdible()) {
                return true;
            }
        }
        return false;
    }

    private boolean isSameSpotDeath(Player player, SessionState session) {
        if (player.getWorld() == null
            || session.lastDeathWorld == null
            || session.lastDeathX == null
            || session.lastDeathY == null
            || session.lastDeathZ == null) {
            return false;
        }

        if (!session.lastDeathWorld.equals(player.getWorld().getUID().toString())) {
            return false;
        }

        Location previous = new Location(
            player.getWorld(),
            session.lastDeathX + 0.5D,
            session.lastDeathY + 0.5D,
            session.lastDeathZ + 0.5D
        );
        return previous.distance(player.getLocation()) <= 5.0D;
    }

    private void notifyAchievementUpdate(String achievementId) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                plugin.getBackendApiClient().notifyAchievementUpdated(achievementId);
            } catch (Exception exception) {
                plugin.getLogger().warning("Failed to notify achievement update: " + exception.getMessage());
            }
        });
    }

    public boolean isHarvestableCrop(Block block) {
        if (block.getBlockData() instanceof Ageable ageable) {
            return ageable.getAge() >= ageable.getMaximumAge();
        }

        return switch (block.getType()) {
            case SUGAR_CANE, CACTUS, BAMBOO, KELP, KELP_PLANT, PUMPKIN, MELON -> true;
            default -> false;
        };
    }

    public boolean isNearLava(Block block, int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    Material nearbyType = block.getRelative(x, y, z).getType();
                    if (nearbyType == Material.LAVA) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public boolean isInventoryEmpty(Player player) {
        return Arrays.stream(player.getInventory().getContents()).allMatch(this::isAirOrNull)
            && Arrays.stream(player.getInventory().getArmorContents()).allMatch(this::isAirOrNull)
            && isAirOrNull(player.getInventory().getItemInOffHand());
    }

    private boolean isArmorPiece(ItemStack itemStack) {
        if (itemStack == null || itemStack.getType().isAir()) {
            return false;
        }
        return switch (itemStack.getType()) {
            case LEATHER_HELMET, LEATHER_CHESTPLATE, LEATHER_LEGGINGS, LEATHER_BOOTS,
                CHAINMAIL_HELMET, CHAINMAIL_CHESTPLATE, CHAINMAIL_LEGGINGS, CHAINMAIL_BOOTS,
                IRON_HELMET, IRON_CHESTPLATE, IRON_LEGGINGS, IRON_BOOTS,
                GOLDEN_HELMET, GOLDEN_CHESTPLATE, GOLDEN_LEGGINGS, GOLDEN_BOOTS,
                DIAMOND_HELMET, DIAMOND_CHESTPLATE, DIAMOND_LEGGINGS, DIAMOND_BOOTS,
                NETHERITE_HELMET, NETHERITE_CHESTPLATE, NETHERITE_LEGGINGS, NETHERITE_BOOTS,
                TURTLE_HELMET, ELYTRA -> true;
            default -> false;
        };
    }

    private boolean isArmorLowDurability(ItemStack itemStack) {
        if (itemStack == null || itemStack.getType().isAir() || !(itemStack.getItemMeta() instanceof Damageable damageable)) {
            return false;
        }
        return itemStack.getType().getMaxDurability() > 0
            && itemStack.getType().getMaxDurability() - damageable.getDamage() <= 10;
    }

    private boolean hasAnyEnchant(ItemStack itemStack) {
        return !getAllEnchantments(itemStack).isEmpty();
    }

    private Map<Enchantment, Integer> getAllEnchantments(ItemStack itemStack) {
        if (itemStack == null || itemStack.getType().isAir()) {
            return Map.of();
        }

        Map<Enchantment, Integer> enchantments = new java.util.LinkedHashMap<>(itemStack.getEnchantments());
        if (itemStack.hasItemMeta() && itemStack.getItemMeta() instanceof EnchantmentStorageMeta storageMeta) {
            enchantments.putAll(storageMeta.getStoredEnchants());
        }
        return enchantments;
    }

    private void inspectEnchantMap(
        Player player,
        SessionState session,
        Map<Enchantment, Integer> enchantments,
        Instant now
    ) {
        if (enchantments.isEmpty()) {
            return;
        }

        Integer silkTouch = enchantments.get(Enchantment.SILK_TOUCH);
        if (silkTouch != null && silkTouch >= 1) {
            setStatMax(player, session.playerKey, session.playerName, "silk_touch", 1L, now);
        }
        Integer fortune = enchantments.get(Enchantment.FORTUNE);
        if (fortune != null && fortune >= 3) {
            setStatMax(player, session.playerKey, session.playerName, "fortune_3", 1L, now);
        }
        Integer mending = enchantments.get(Enchantment.MENDING);
        if (mending != null && mending >= 1) {
            setStatMax(player, session.playerKey, session.playerName, "mending", 1L, now);
        }
        Integer sharpness = enchantments.get(Enchantment.SHARPNESS);
        if (sharpness != null && sharpness >= 5) {
            setStatMax(player, session.playerKey, session.playerName, "sharpness_5", 1L, now);
        }
        Integer protection = enchantments.get(Enchantment.PROTECTION);
        if (protection != null && protection >= 4) {
            setStatMax(player, session.playerKey, session.playerName, "protection_4", 1L, now);
        }
    }

    private boolean isNearBed(Location location, int radius) {
        if (location.getWorld() == null) {
            return false;
        }
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    Material nearby = location.getBlock().getRelative(x, y, z).getType();
                    if (nearby.name().endsWith("_BED")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean isAirOrNull(ItemStack itemStack) {
        return itemStack == null || itemStack.getType().isAir();
    }

    private static final class SessionState {
        private final String playerKey;
        private final String playerName;
        private final Instant firstJoinedAt;
        private final Instant sessionStartedAt;
        private final long playtimeAtSessionStart;
        private Instant lastActivityAt;
        private Instant lastDeathAt;
        private String lastDeathWorld;
        private Integer lastDeathX;
        private Integer lastDeathY;
        private Integer lastDeathZ;
        private Instant lastDamageAt;
        private Instant lastRotationAt;
        private Instant lastSprintIntoWallAt;
        private Instant bedEnteredAt;
        private Instant lastChatAt;
        private Instant hotbarWindowStartedAt;
        private Instant lastSneakStartedAt;
        private Instant lastKilledByAt;
        private String lastKilledByPlayerKey;
        private String lastChunkKey;
        private String lastBiomeKey;
        private String pendingPlacedBlockKey;
        private String lastPlaceBreakCycleKey;
        private String lastChatMessage;
        private Material lastObservedHelmetType;
        private long travelScoreRemainder;
        private double travelRemainder;
        private double accumulatedYawRotation;
        private long pendingTravelBlocks;
        private long pendingTravelScoreBlocks;
        private long pendingNetherBlocks;
        private long pendingEndBlocks;
        private long pendingBoatBlocks;
        private long pendingHorseBlocks;
        private long pendingMinecartBlocks;
        private long pendingStriderBlocks;
        private int lastYawSign;
        private int lowLightTicks;
        private int lookUpTicks;
        private long activeSeconds;
        private int lookDownTicks;
        private int standRainTicks;
        private int stareAtWallTicks;
        private int starePlayerTicks;
        private int placeBreakStreak;
        private int straightDownBreakCount;
        private int consecutiveSameMessageCount;
        private Integer lastStationaryBlockX;
        private Integer lastStationaryBlockY;
        private Integer lastStationaryBlockZ;
        private boolean inventoryOpen;
        private boolean nightOwlCounted;
        private boolean earlyBirdCounted;
        private boolean sleptThisNight;
        private boolean noSleepCountedThisNight;
        private Long currentNightIndex;
        private Integer sneakTaskId;
        private final Deque<Instant> recentPvpKillTimes = new ArrayDeque<>();
        private final Deque<Instant> doorSpamTimes = new ArrayDeque<>();
        private final Deque<Instant> helmetSwapTimes = new ArrayDeque<>();
        private final Deque<Instant> sneakGreetingCycles = new ArrayDeque<>();
        private final Set<Integer> visitedHotbarSlots = new HashSet<>();

        private SessionState(
            String playerKey,
            String playerName,
            Instant firstJoinedAt,
            Instant sessionStartedAt,
            Instant lastDeathAt,
            long playtimeAtSessionStart,
            String lastDeathWorld,
            Integer lastDeathX,
            Integer lastDeathY,
            Integer lastDeathZ
        ) {
            this.playerKey = playerKey;
            this.playerName = playerName;
            this.firstJoinedAt = firstJoinedAt;
            this.sessionStartedAt = sessionStartedAt;
            this.playtimeAtSessionStart = playtimeAtSessionStart;
            this.lastActivityAt = sessionStartedAt;
            this.lastDeathAt = lastDeathAt;
            this.lastDeathWorld = lastDeathWorld;
            this.lastDeathX = lastDeathX;
            this.lastDeathY = lastDeathY;
            this.lastDeathZ = lastDeathZ;
        }
    }
}
