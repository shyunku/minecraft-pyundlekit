package dev.shyunku.pyundlekit.boss;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** Shared boss fight rules (#36.5), read from config.yml "bosses". Defaults follow docs/tasks/0036.md 3.1. */
public final class BossSettings {
    public boolean enabled = true;
    /** Seals take the party into the arena world (#36 plan 3); off = the old outdoor summon. */
    public boolean arenaEntry = true;
    /** Logs every hit the boss takes and every pattern it starts (local tests). */
    public boolean debug;
    public int maxActiveFights = 1;
    /** The vanilla effect for "the view goes dark" patterns (#36 test feedback): blindness or darkness. */
    public String visionEffect = "blindness";
    /** Share of magma blocks in the Ember Lord arena floor (the rest is netherrack). */
    public double emberMagmaShare = 0.35;
    // mobs a boss may have out at once (zombies, vexes; not clones), for each counted player
    public int minionsPerPlayer = 16;
    // damage the boss takes while it focuses (shows an attack area); 0.4 = 60% less
    public double focusTaken = 0.4;

    // summoning
    public int ritualTicks = 100;
    public double minSpawnDistance = 200;
    public int floorRadius = 10;
    public double floorSolidShare = 0.70;
    public double floorLiquidShare = 0.20;
    public int clearHeight = 6;
    public double clearShare = 0.90;

    // health: base x (1 + perPlayer x (players - 1))
    public double perPlayer = 0.6;
    public int countAfterTicks = 400;
    public double countRadius = 48;

    // arena
    public double arenaRadius = 30;

    // the arena world (#36 plan 3)
    public int arenaRoundRadius = 30;
    public int arenaHeight = 24;
    public int arenaLives = 3;
    public int[] arenaRespawnSeconds = {8, 16};
    public int arenaInvulnerableTicks = 60;
    public int arenaTimeLimitSeconds = 900;
    public int arenaCountdownSeconds = 5;
    public long arenaBossDelayTicks = 60;
    public int arenaExitSeconds = 30;
    public long arenaFailExitTicks = 100;

    public int arenaRadius() {
        return arenaRoundRadius;
    }
    public double returnHealShare = 0.03;
    public double abandonRadius = 64;
    public int abandonSeconds = 60;
    public double barRadius = 64;

    // damage taken
    public double hitCapShare = 0.02;
    /** One boss hit takes at most this share of the player's max health; 1.0 or more = no cap (owner, 2026-12-20). */
    public double playerHitCapShare = 1.0;
    public double rangedMultiplier = 0.7;
    public double explosionMultiplier = 0.3;
    public double mobMultiplier = 0.5;
    public double unreachableMultiplier = 0.25;
    public double unreachableDistance = 20;
    public double unreachableHeight = 5;
    public int pullCooldownTicks = 200;

    // time limit
    public int enrageSeconds = 600;
    public int leaveSeconds = 900;
    public double enrageDamage = 1.5;
    public double enrageSpeed = 1.2;

    // contribution and rewards
    public double contributeDamageShare = 0.05;
    public int contributeSeconds = 30;
    public int idleSeconds = 60;
    public int rewardDespawnSeconds = 600;
    /** Vanilla stand-ins for elite materials in seal recipes, until elite mobs drop them (#36.4). */
    public boolean sealTempRecipes = false;
    /** The stronger dragon flies this much faster (+25%), and this much when enraged under 25% (+50%). */
    public double dragonSpeed = 0.25;
    public double dragonEnragedSpeed = 0.5;

    /** Per boss: base health (1 player). */
    public final Map<String, Double> health = new HashMap<>(Map.of(
        "gravekeeper", 6000.0, "ember_lord", 9000.0, "void_hunter", 10000.0));

    public static BossSettings load(FileConfiguration config) {
        BossSettings s = new BossSettings();
        ConfigurationSection b = config.getConfigurationSection("bosses");
        if (b == null) {
            return s;
        }
        s.enabled = b.getBoolean("enabled", s.enabled);
        s.debug = b.getBoolean("debug", false);
        s.maxActiveFights = Math.max(1, b.getInt("maxActiveFights", s.maxActiveFights));
        s.visionEffect = b.getString("visionEffect", s.visionEffect);
        s.emberMagmaShare = Math.max(0, Math.min(1, b.getDouble("emberMagmaShare", s.emberMagmaShare)));
        s.minionsPerPlayer = Math.max(0, b.getInt("minionsPerPlayer", s.minionsPerPlayer));
        s.focusTaken = Math.max(0, b.getDouble("focusTaken", s.focusTaken));
        s.ritualTicks = (int) Math.round(b.getDouble("summon.ritualSeconds", s.ritualTicks / 20.0) * 20);
        s.minSpawnDistance = b.getDouble("summon.minSpawnDistance", s.minSpawnDistance);
        s.floorRadius = Math.max(1, b.getInt("summon.floorRadius", s.floorRadius));
        s.floorSolidShare = b.getDouble("summon.floorSolidShare", s.floorSolidShare);
        s.floorLiquidShare = b.getDouble("summon.floorLiquidShare", s.floorLiquidShare);
        s.clearHeight = Math.max(1, b.getInt("summon.clearHeight", s.clearHeight));
        s.clearShare = b.getDouble("summon.clearShare", s.clearShare);
        s.perPlayer = b.getDouble("health.perPlayer", s.perPlayer);
        s.countAfterTicks = (int) Math.round(b.getDouble("health.countAfterSeconds", s.countAfterTicks / 20.0) * 20);
        s.countRadius = b.getDouble("health.countRadius", s.countRadius);
        ConfigurationSection hp = b.getConfigurationSection("health.base");
        if (hp != null) {
            for (String key : hp.getKeys(false)) {
                s.health.put(key, hp.getDouble(key));
            }
        }
        s.arenaRadius = b.getDouble("arena.radius", s.arenaRadius);
        s.arenaEntry = b.getBoolean("arenaWorld.entry", s.arenaEntry);
        s.arenaRoundRadius = Math.max(15, b.getInt("arenaWorld.radius", s.arenaRoundRadius));
        s.arenaHeight = Math.max(8, b.getInt("arenaWorld.height", s.arenaHeight));
        s.arenaLives = Math.max(1, b.getInt("arenaWorld.lives", s.arenaLives));
        java.util.List<Integer> wait = b.getIntegerList("arenaWorld.respawnSeconds");
        if (!wait.isEmpty()) {
            s.arenaRespawnSeconds = wait.stream().mapToInt(Integer::intValue).toArray();
        }
        s.arenaInvulnerableTicks = (int) Math.round(b.getDouble("arenaWorld.invulnerableSeconds", s.arenaInvulnerableTicks / 20.0) * 20);
        s.arenaTimeLimitSeconds = b.getInt("arenaWorld.timeLimitSeconds", s.arenaTimeLimitSeconds);
        s.arenaCountdownSeconds = b.getInt("arenaWorld.countdownSeconds", s.arenaCountdownSeconds);
        s.arenaExitSeconds = b.getInt("arenaWorld.exitSeconds", s.arenaExitSeconds);
        s.returnHealShare = b.getDouble("arena.returnHealShare", s.returnHealShare);
        s.abandonRadius = b.getDouble("arena.abandonRadius", s.abandonRadius);
        s.abandonSeconds = Math.max(5, b.getInt("arena.abandonSeconds", s.abandonSeconds));
        s.barRadius = b.getDouble("arena.barRadius", s.barRadius);
        s.hitCapShare = b.getDouble("damage.hitCapShare", s.hitCapShare);
        s.playerHitCapShare = b.getDouble("damage.playerHitCapShare", s.playerHitCapShare);
        s.rangedMultiplier = b.getDouble("damage.ranged", s.rangedMultiplier);
        s.explosionMultiplier = b.getDouble("damage.explosion", s.explosionMultiplier);
        s.mobMultiplier = b.getDouble("damage.mob", s.mobMultiplier);
        s.unreachableMultiplier = b.getDouble("damage.unreachable", s.unreachableMultiplier);
        s.unreachableDistance = b.getDouble("damage.unreachableDistance", s.unreachableDistance);
        s.unreachableHeight = b.getDouble("damage.unreachableHeight", s.unreachableHeight);
        s.pullCooldownTicks = (int) Math.round(b.getDouble("damage.pullCooldownSeconds", s.pullCooldownTicks / 20.0) * 20);
        s.enrageSeconds = b.getInt("time.enrageSeconds", s.enrageSeconds);
        s.leaveSeconds = b.getInt("time.leaveSeconds", s.leaveSeconds);
        s.enrageDamage = b.getDouble("time.enrageDamage", s.enrageDamage);
        s.enrageSpeed = b.getDouble("time.enrageSpeed", s.enrageSpeed);
        s.contributeDamageShare = b.getDouble("reward.contributeDamageShare", s.contributeDamageShare);
        s.contributeSeconds = b.getInt("reward.contributeSeconds", s.contributeSeconds);
        s.idleSeconds = b.getInt("reward.idleSeconds", s.idleSeconds);
        s.rewardDespawnSeconds = b.getInt("reward.despawnSeconds", s.rewardDespawnSeconds);
        s.sealTempRecipes = b.getBoolean("seal.tempRecipes", s.sealTempRecipes);
        s.dragonSpeed = b.getDouble("dragon.speed", s.dragonSpeed);
        s.dragonEnragedSpeed = b.getDouble("dragon.enragedSpeed", s.dragonEnragedSpeed);
        return s;
    }

    public double baseHealth(String boss) {
        return health.getOrDefault(boss, 1000.0);
    }
}
