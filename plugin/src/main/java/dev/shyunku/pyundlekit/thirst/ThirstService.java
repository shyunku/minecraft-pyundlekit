package dev.shyunku.pyundlekit.thirst;

import dev.shyunku.pyundlekit.PyundleKitPlugin;
import dev.shyunku.pyundlekit.achievement.AchievementService;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.UseRemainder;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

/**
 * Thirst (0~20) that drains with activity like hunger, but faster. Standing still costs nothing.
 * Natural regeneration is taken over from vanilla (game rule off) so it can depend on thirst.
 * The value is stored on the player and sent to the client mod, which draws it above the hunger bar.
 */
public final class ThirstService implements Listener {
    public static final String STAT_ZERO = "thirst_zero";
    public static final String STAT_DEATH = "thirst_death";
    public static final String STAT_OASIS = "thirst_oasis";
    public static final String STAT_RAIN = "thirst_rain";

    private static final Set<String> HOT_BIOMES = Set.of("desert", "badlands", "eroded_badlands", "wooded_badlands");
    private static final int OASIS_SECONDS = 60 * 60;
    private static final int SYNC_INTERVAL_TICKS = 100;
    /** Ticks after a use click in which another click still counts as the same held press (it repeats every 4). */
    private static final int PRESS_GAP = 10;
    private static final int OFF_HAND_SLOT = 40;

    private final PyundleKitPlugin plugin;
    private final ThirstSettings settings;
    private final NamespacedKey thirstKey;
    private final NamespacedKey exhaustionKey;
    private final NamespacedKey protectKey;
    private final NamespacedKey oasisKey;
    private final NamespacedKey boiledKey;
    private final NamespacedKey starterKey;
    private final NamespacedKey recipeKey;
    private final Map<UUID, State> states = new HashMap<>();
    private long tick;

    private static final class State {
        int thirst = ThirstSettings.MAX;
        double exhaustion;
        int protectSeconds;
        int oasisSeconds;
        int regenTimer;
        int zeroTimer;
        int rainTimer;
        long handReadyAt;
        long pressUsedUntil;
        /** The bag slot where bottles from the stack in pileHand started a new pile, or -1. */
        int pileSlot = -1;
        int pileHand = -1;
        boolean bottlePending;
        int sent = -1;
        int sentRelief = -1;
        Location last;
    }

    public ThirstService(PyundleKitPlugin plugin, ThirstSettings settings) {
        this.plugin = plugin;
        this.settings = settings;
        this.thirstKey = new NamespacedKey(plugin, "thirst");
        this.exhaustionKey = new NamespacedKey(plugin, "thirst_exhaustion");
        this.protectKey = new NamespacedKey(plugin, "thirst_protect");
        this.oasisKey = new NamespacedKey(plugin, "thirst_oasis");
        this.boiledKey = new NamespacedKey(plugin, "boiled_water");
        this.starterKey = new NamespacedKey(plugin, "thirst_starter");
        this.recipeKey = new NamespacedKey(plugin, "boiled_water");
    }

    public boolean isEnabled() {
        return settings.enabled;
    }

    public void start() {
        if (!settings.enabled) {
            return;
        }
        for (World world : Bukkit.getWorlds()) {
            world.setGameRule(GameRules.NATURAL_HEALTH_REGENERATION, false);
        }
        Bukkit.addRecipe(new FurnaceRecipe(recipeKey, boiledWater(1),
            // any water bottle, whatever name an anvil gave it (vanilla furnaces do not mind names either)
            RecipeChoice.predicateChoice(item -> isPlainWater(item) && !isBoiled(item), plainWaterBottle()), 0.1F, 120));
        for (Player player : Bukkit.getOnlinePlayers()) {
            load(player);
            player.discoverRecipe(recipeKey);
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void stop() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            save(player);
        }
        if (settings.enabled) {
            Bukkit.removeRecipe(recipeKey);
        }
    }

    public int getThirst(Player player) {
        State state = states.get(player.getUniqueId());
        return state == null ? ThirstSettings.MAX : state.thirst;
    }

    /** Admin/test: set the thirst value directly. */
    public void setThirst(Player player, int value) {
        State state = state(player);
        state.thirst = clamp(value);
        state.exhaustion = 0;
        save(player);
        sync(player, state, true);
    }

    /** Thirst change of our own foods (#44), or null for anything else. */
    private java.util.function.Function<ItemStack, Double> customThirst;

    public void setCustomThirst(java.util.function.Function<ItemStack, Double> customThirst) {
        this.customThirst = customThirst;
    }

    /** Food sickness (#44): with this chance, the sick effect at level I, as in the water tier table. True when it hit. */
    public boolean rollSick(Player player, double chance) {
        if (chance <= 0 || settings.sickEffect == null || !active(player) || ThreadLocalRandom.current().nextDouble() >= chance) {
            return false;
        }
        player.addPotionEffect(new PotionEffect(settings.sickEffect, settings.sickSeconds * 20, 0));
        player.sendActionBar(Component.text("배탈 (I)", NamedTextColor.YELLOW));
        return true;
    }

    /** Seconds left of the starter half drain (갈증 완화). */
    public int getRelief(Player player) {
        return state(player).protectSeconds;
    }

    /** Admin/test: set the seconds left of the starter half drain. */
    public void setRelief(Player player, int seconds) {
        State state = state(player);
        state.protectSeconds = Math.max(0, seconds);
        save(player);
        sync(player, state, true);
    }

    // ---------------------------------------------------------------- events

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        if (settings.enabled) {
            event.getWorld().setGameRule(GameRules.NATURAL_HEALTH_REGENERATION, false);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!settings.enabled) {
            return;
        }
        Player player = event.getPlayer();
        State state = load(player);
        player.discoverRecipe(recipeKey);
        if (!player.hasPlayedBefore()) {
            state.protectSeconds = settings.protectMinutes * 60;
            save(player);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        save(event.getPlayer());
        states.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        State state = states.get(event.getPlayer().getUniqueId());
        if (state != null && event.getRespawnReason() == PlayerRespawnEvent.RespawnReason.END_PORTAL) {
            // coming back from the End is no death: thirst stays, as hunger does
            state.sent = -1;
        } else if (state != null) {
            state.thirst = ThirstSettings.MAX;
            state.exhaustion = 0;
            state.zeroTimer = 0;
            state.regenTimer = 0;
            save(event.getPlayer());
            state.sent = -1;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        DamageSource source = event.getDamageSource();
        if (source != null && source.getDamageType() == DamageType.DRY_OUT && states.containsKey(event.getPlayer().getUniqueId())) {
            mark(event.getPlayer(), STAT_DEATH);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExhaustion(EntityExhaustionEvent event) {
        if (!(event.getEntity() instanceof Player player) || !active(player)) {
            return;
        }
        double amount = event.getExhaustion();
        switch (event.getExhaustionReason()) {
            case SPRINT, JUMP_SPRINT -> drain(player, amount * settings.sprintWeight);
            case JUMP, SWIM, WALK_UNDERWATER, WALK_ON_WATER, BLOCK_MINED, ATTACK, DAMAGED -> drain(player, amount);
            default -> {
                // Walking and sneaking are measured in tick(). Regeneration costs hunger only, no thirst (#87).
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        debug(player, "consume " + event.getItem().getType() + " active=" + active(player));
        if (!active(player)) {
            return;
        }
        pressUsed(player);
        ItemStack item = event.getItem();
        if (leavesBottle(item)) {
            gatherBottles(player, event.getHand());
        }
        Double custom = customThirst == null ? null : customThirst.apply(item);
        if (custom != null) {
            eat(player, custom);
            return;
        }
        if (item.getType() == Material.POTION) {
            if (isBoiled(item)) {
                change(player, settings.boiledWater);
            } else if (isPlainWater(item)) {
                change(player, settings.waterBottle);
                maybeSick(player, 1.0D);
            } else if (isEffectlessPotion(item)) {
                change(player, settings.plainPotion);
            } else {
                change(player, settings.effectPotion);
            }
            return;
        }
        Integer drink = settings.drinks.get(item.getType());
        if (drink != null) {
            change(player, drink);
            return;
        }
        Double food = settings.foods.get(item.getType());
        if (food != null) {
            eat(player, food);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND
            || (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_AIR)) {
            return;
        }
        Player player = event.getPlayer();
        if (!active(player)) {
            return;
        }
        if (event.getItem() != null || Tag.ITEMS_BOATS.isTagged(player.getInventory().getItemInOffHand().getType())
            || tick <= state(player).pressUsedUntil) {
            pressUsed(player);
            return;
        }
        if (tryHandDrink(player)) {
            event.setCancelled(true);
        }
    }

    /** A bottle is about to be filled (water or cauldron): put it into the player's stack right after, not at the next second. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onFillBottle(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (event.getMaterial() == Material.GLASS_BOTTLE && event.getAction().isRightClick() && active(player)) {
            gatherBottles(player, event.getHand());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (active(event.getPlayer())) {
            pressUsed(event.getPlayer());
        }
    }

    /**
     * A held use key clicks again every 4 ticks. When a press placed or boarded a boat or ate the last food, the
     * clicks that follow come with an empty hand: they must not drink. The client mod's own message is not held
     * back, it already waits for a new press.
     */
    private void pressUsed(Player player) {
        state(player).pressUsedUntil = tick + PRESS_GAP;
    }

    /** Empty hand on a water block. Also called for the client mod's "drink" message (deep water sends no click). */
    public boolean tryHandDrink(Player player) {
        debug(player, "hand drink try main=" + player.getInventory().getItemInMainHand().getType());
        if (!active(player) || settings.handDrink <= 0) {
            return false;
        }
        State state = state(player);
        if (!player.getInventory().getItemInMainHand().getType().isAir() || state.thirst >= ThirstSettings.MAX || tick < state.handReadyAt) {
            return false;
        }
        var hit = player.rayTraceBlocks(4.5D, FluidCollisionMode.SOURCE_ONLY);
        debug(player, "hand drink hit=" + (hit == null ? null : hit.getHitBlock()));
        if (hit == null || hit.getHitBlock() == null || hit.getHitBlock().getType() != Material.WATER) {
            return false;
        }
        state.handReadyAt = tick + 16;
        player.swingMainHand();
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_GENERIC_DRINK, 0.6F, 1.0F);
        change(player, settings.handDrink);
        maybeSick(player, settings.handSickScale);
        return true;
    }

    // ---------------------------------------------------------------- tick

    private void tick() {
        tick++;
        boolean second = tick % 20 == 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!active(player)) {
                State state = states.get(player.getUniqueId());
                if (state != null) {
                    state.last = null;
                    if (second) {
                        sync(player, state, false);
                    }
                }
                continue;
            }
            State state = state(player);
            measureWalking(player, state);
            regenerate(player, state);
            dehydrate(player, state);
            if (second) {
                everySecond(player, state);
            }
        }
    }

    private void measureWalking(Player player, State state) {
        Location now = player.getLocation();
        Location last = state.last;
        state.last = now;
        if (last == null || last.getWorld() != now.getWorld()) {
            return;
        }
        double dx = now.getX() - last.getX();
        double dz = now.getZ() - last.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance <= 0.001D || distance > 1.0D) {
            return;
        }
        if (!player.isOnGround() || player.isSprinting() || player.isSwimming() || player.isInWater()
            || player.isInsideVehicle() || player.isGliding() || player.isFlying()) {
            return;
        }
        double perMeter = player.isSneaking() ? settings.sneakPerMeter : settings.walkPerMeter;
        drain(player, perMeter * distance);
    }

    /** Vanilla FoodData regeneration, with the interval taken from the hunger x thirst table. */
    private void regenerate(Player player, State state) {
        double max = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
        if (player.isDead() || player.getHealth() <= 0 || player.getHealth() >= max) {
            state.regenTimer = 0;
            return;
        }
        int food = player.getFoodLevel();
        float saturation = player.getSaturation();
        int row = food >= 20 && saturation > 0 ? 2 : food >= 18 ? 1 : 0;
        double seconds = settings.regenSeconds[row][settings.band(state.thirst)];
        if (seconds <= 0) {
            state.regenTimer = 0;
            return;
        }
        state.regenTimer++;
        if (row == 2 && seconds <= 0.5D) {
            if (state.regenTimer >= 10) {
                state.regenTimer = 0;
                float spent = Math.min(saturation, 6.0F);
                heal(player, state, spent / 6.0D, spent);
            }
            return;
        }
        if (state.regenTimer >= Math.max(1, Math.round(seconds * 20))) {
            state.regenTimer = 0;
            heal(player, state, 1.0D, 6.0F);
        }
    }

    private void heal(Player player, State state, double hp, float hungerExhaustion) {
        double before = player.getHealth();
        player.heal(hp, EntityRegainHealthEvent.RegainReason.SATIATED);
        // This runs from the scheduler, before the entity tick. The client only blinks the hearts when the
        // health packet raises its health, but the entity data sync would deliver the new value first, so
        // send the health packet right away, as vanilla regeneration (inside the player tick) does.
        if (player.getHealth() > before) {
            player.sendHealthUpdate();
        }
        player.setExhaustion(player.getExhaustion() + hungerExhaustion);
    }

    private void dehydrate(Player player, State state) {
        if (state.thirst > 0) {
            state.zeroTimer = 0;
            return;
        }
        if (++state.zeroTimer >= settings.zeroDamageSeconds * 20) {
            state.zeroTimer = 0;
            player.damage(1.0D, DamageSource.builder(DamageType.DRY_OUT).build());
        }
    }

    private void everySecond(Player player, State state) {
        if (state.protectSeconds > 0) {
            state.protectSeconds--;
        }
        if (isHotBiome(player) && state.thirst > 0) {
            if (++state.oasisSeconds >= OASIS_SECONDS) {
                mark(player, STAT_OASIS);
            }
        }
        if (settings.rainDrink > 0 && player.isInRain() && player.getLocation().getPitch() <= -60F && state.thirst < ThirstSettings.MAX) {
            state.rainTimer++;
            if (state.rainTimer >= settings.rainSeconds) {
                state.rainTimer = 0;
                int gained = change(player, settings.rainDrink);
                AchievementService achievements = plugin.getAchievementService();
                if (gained > 0 && achievements != null) {
                    achievements.addStat(player, STAT_RAIN, gained);
                }
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_GENERIC_DRINK, 0.4F, 1.3F);
            }
        } else {
            state.rainTimer = 0;
        }
        normalizeWater(player, -1);
        if (tick % SYNC_INTERVAL_TICKS == 0) {
            save(player);
        }
        sync(player, state, tick % SYNC_INTERVAL_TICKS == 0);
    }

    // ---------------------------------------------------------------- core

    private void debug(Player player, String message) {
        if (settings.debug) {
            plugin.getLogger().info("[thirst] " + player.getName() + " " + message + " thirst=" + getThirst(player));
        }
    }

    private boolean active(Player player) {
        if (!settings.enabled || player.isDead()) {
            return false;
        }
        GameMode mode = player.getGameMode();
        return (mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE) && plugin.isRegisteredPlayer(player);
    }

    /** Extra drain from other systems (the Ember Lord's arena: x5). Set by the boss service. */
    public static java.util.function.ToDoubleFunction<Player> extraMultiplier = p -> 1.0D;

    private void drain(Player player, double amount) {
        if (amount <= 0) {
            return;
        }
        State state = state(player);
        double multiplier = biomeMultiplier(player);
        if (state.protectSeconds > 0) {
            multiplier *= 0.5D;
        }
        multiplier *= extraMultiplier.applyAsDouble(player);
        spend(player, state, amount * multiplier);
    }

    private void spend(Player player, State state, double amount) {
        state.exhaustion += amount;
        int lost = points(state.exhaustion, settings.exhaustionPerPoint);
        state.exhaustion -= lost * settings.exhaustionPerPoint;
        if (lost > 0) {
            change(player, -lost);
        }
    }

    /** Whole thirst points in so much exhaustion; two halves are one in spite of rounding. */
    static int points(double exhaustion, double perPoint) {
        return (int) Math.floor(exhaustion / perPoint + 1e-9);
    }

    /** What a food does to the thirst. Dry food may cost half a point: that goes into the exhaustion, so two of them cost one. */
    private void eat(Player player, double delta) {
        if (delta > 0) {
            change(player, (int) Math.round(delta));
        } else if (delta < 0) {
            spend(player, state(player), -delta * settings.exhaustionPerPoint);
        }
    }

    /** Returns how much thirst actually changed. */
    private int change(Player player, int delta) {
        State state = state(player);
        int before = state.thirst;
        state.thirst = clamp(before + delta);
        if (state.thirst == 0 && before > 0) {
            state.oasisSeconds = 0;
            mark(player, STAT_ZERO);
        }
        if (state.thirst != before) {
            sync(player, state, false);
        }
        return state.thirst - before;
    }

    /**
     * One roll against the tier table (scaled for hand drinking); at most one tier hits.
     * addPotionEffect follows the vanilla rule: a stronger effect wins, the same level only refreshes the time.
     */
    private void maybeSick(Player player, double scale) {
        if (scale <= 0 || settings.sickEffect == null) {
            return;
        }
        scale = sickScale(scale, player.getWorld().getEnvironment() == World.Environment.NETHER, settings.netherSickScale);
        double roll = ThreadLocalRandom.current().nextDouble();
        double cumulative = 0;
        for (int tier = 0; tier < settings.sickTierChances.length; tier++) {
            cumulative += settings.sickTierChances[tier] * scale;
            if (roll < cumulative) {
                player.addPotionEffect(new PotionEffect(settings.sickEffect, settings.sickSeconds * 20, tier));
                player.sendActionBar(Component.text("배탈 (" + roman(tier + 1) + ") 물은 끓여 마시자", NamedTextColor.YELLOW));
                return;
            }
        }
    }

    /** Water is hot in the Nether: every sick chance is scaled by netherScale there. */
    static double sickScale(double scale, boolean inNether, double netherScale) {
        return inNether ? scale * Math.max(0D, netherScale) : scale;
    }

    private static String roman(int n) {
        String[] numerals = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 1 && n <= numerals.length ? numerals[n - 1] : String.valueOf(n);
    }

    private double biomeMultiplier(Player player) {
        if (player.getWorld().getEnvironment() == World.Environment.NETHER) {
            return settings.netherMultiplier;
        }
        return isHotBiome(player) ? settings.hotBiomeMultiplier : 1.0D;
    }

    private boolean isHotBiome(Player player) {
        if (player.getWorld().getEnvironment() != World.Environment.NORMAL) {
            return false;
        }
        return HOT_BIOMES.contains(player.getLocation().getBlock().getBiome().getKey().getKey());
    }

    private void mark(Player player, String stat) {
        AchievementService achievements = plugin.getAchievementService();
        if (achievements != null) {
            achievements.markStat(player, stat);
        }
    }

    private void sync(Player player, State state, boolean force) {
        // the relief countdown is resent every 10 s (and when it ends) so the client's clock never drifts far
        boolean relief = state.protectSeconds % 10 == 0 && state.protectSeconds != state.sentRelief;
        if (!force && state.sent == state.thirst && !relief) {
            return;
        }
        if (plugin.getMenuChannel() != null
            && plugin.getMenuChannel().sendThirst(player, active(player) ? state.thirst : -1, state.protectSeconds)) {
            state.sent = state.thirst;
            state.sentRelief = state.protectSeconds;
        }
    }

    private State state(Player player) {
        State state = states.get(player.getUniqueId());
        return state != null ? state : load(player);
    }

    private State load(Player player) {
        State state = new State();
        PersistentDataContainer data = player.getPersistentDataContainer();
        state.thirst = clamp(data.getOrDefault(thirstKey, PersistentDataType.INTEGER, ThirstSettings.MAX));
        state.exhaustion = data.getOrDefault(exhaustionKey, PersistentDataType.DOUBLE, 0.0D);
        state.protectSeconds = data.getOrDefault(protectKey, PersistentDataType.INTEGER, 0);
        state.oasisSeconds = data.getOrDefault(oasisKey, PersistentDataType.INTEGER, 0);
        states.put(player.getUniqueId(), state);
        return state;
    }

    private void save(Player player) {
        State state = states.get(player.getUniqueId());
        if (state == null) {
            return;
        }
        PersistentDataContainer data = player.getPersistentDataContainer();
        data.set(thirstKey, PersistentDataType.INTEGER, state.thirst);
        data.set(exhaustionKey, PersistentDataType.DOUBLE, state.exhaustion);
        data.set(protectKey, PersistentDataType.INTEGER, state.protectSeconds);
        data.set(oasisKey, PersistentDataType.INTEGER, state.oasisSeconds);
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(ThirstSettings.MAX, value));
    }

    // ---------------------------------------------------------------- items

    /**
     * Called once the new player has been moved to their personal spawn. Gives boiled water
     * (no stomach upset) exactly once per player, tracked in the player's data.
     */
    public void giveStarterWater(Player player) {
        if (!settings.enabled || !player.isOnline() || settings.starterBottles <= 0) {
            return;
        }
        var data = player.getPersistentDataContainer();
        if (data.has(starterKey, PersistentDataType.BYTE)) {
            return;
        }
        data.set(starterKey, PersistentDataType.BYTE, (byte) 1);
        Map<Integer, ItemStack> left = player.getInventory().addItem(boiledWater(settings.starterBottles));
        left.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
        player.sendMessage(Component.text("목마를 때 마시라고 끓인 물 " + settings.starterBottles + "개를 받았습니다.", NamedTextColor.AQUA));
    }

    public boolean isBoiled(ItemStack item) {
        return item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(boiledKey, PersistentDataType.BYTE);
    }

    public static boolean isPlainWater(ItemStack item) {
        return item.getType() == Material.POTION && item.getItemMeta() instanceof PotionMeta meta
            && meta.hasBasePotionType() && meta.getBasePotionType() == PotionType.WATER && !meta.hasCustomEffects();
    }

    /** Awkward, mundane and thick potions: brewed but without any effect. */
    private static boolean isEffectlessPotion(ItemStack item) {
        if (!(item.getItemMeta() instanceof PotionMeta meta) || meta.hasCustomEffects()) {
            return false;
        }
        PotionType base = meta.hasBasePotionType() ? meta.getBasePotionType() : null;
        return base == PotionType.AWKWARD || base == PotionType.MUNDANE || base == PotionType.THICK;
    }

    private static ItemStack plainWaterBottle() {
        ItemStack item = new ItemStack(Material.POTION);
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        meta.setBasePotionType(PotionType.WATER);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack waterBottle(int amount) {
        ItemStack item = plainWaterBottle();
        ItemMeta meta = item.getItemMeta();
        meta.setMaxStackSize(settings.waterStackSize);
        item.setItemMeta(meta);
        item.setAmount(amount);
        return item;
    }

    public ItemStack boiledWater(int amount) {
        ItemStack item = plainWaterBottle();
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        meta.setMaxStackSize(settings.waterStackSize);
        meta.setColor(Color.fromRGB(0x9FE4FF));
        // Potion names come from potion_contents and hide item_name, so use a (non-italic) custom name.
        meta.customName(Component.text("끓인 물").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        // no lore: like vanilla items, only the name shows
        meta.getPersistentDataContainer().set(boiledKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        item.setAmount(amount);
        return item;
    }

    /**
     * Water bottles stack up to waterStackSize: tag new ones and move them into the stacks the player already has.
     * Only water: other potions keep their own stack size. The new ones move, the stacks stay where they are.
     * The bottle in the slot keep (-1: none) stays too, gatherLast decides about it.
     */
    private void normalizeWater(Player player, int keep) {
        PlayerInventory inventory = player.getInventory();
        Set<Integer> fresh = new LinkedHashSet<>();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || !(isPlainWater(item) || isBoiled(item))) {
                continue;
            }
            ItemMeta meta = item.getItemMeta();
            if (!meta.hasMaxStackSize() || meta.getMaxStackSize() != settings.waterStackSize) {
                meta.setMaxStackSize(settings.waterStackSize);
                item.setItemMeta(meta);
                inventory.setItem(slot, item);
                fresh.add(slot);
            }
        }
        for (int slot : fresh) {
            if (slot != OFF_HAND_SLOT && slot != keep) {
                moveToPiles(inventory, slot);
            }
        }
    }

    /** Drinks that stack and leave a glass bottle: water, boiled water, our own drinks, honey. */
    private static boolean leavesBottle(ItemStack item) {
        UseRemainder remainder = item.getData(DataComponentTypes.USE_REMAINDER);
        return item.getMaxStackSize() > 1 && remainder != null && remainder.transformInto().getType() == Material.GLASS_BOTTLE;
    }

    /**
     * A bottle of the held stack is about to be filled or drunk. The game puts the result into the bag, but leaves
     * the last one in the hand, apart from the others: right after it, gather them in one slot (#91).
     */
    private void gatherBottles(Player player, EquipmentSlot hand) {
        State state = state(player);
        PlayerInventory inventory = player.getInventory();
        int held = hand == EquipmentSlot.OFF_HAND ? OFF_HAND_SLOT : inventory.getHeldItemSlot();
        ItemStack used = inventory.getItem(held);
        if (state.bottlePending || used == null) {
            return;
        }
        state.bottlePending = true;
        ItemStack before = used.clone();
        Set<Integer> empty = new HashSet<>();
        for (int slot = 0; slot < 36; slot++) {
            if (inventory.getItem(slot) == null) {
                empty.add(slot);
            }
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            state.bottlePending = false;
            if (!player.isOnline() || !active(player)) {
                return;
            }
            boolean last = before.getAmount() == 1;
            normalizeWater(player, last ? held : -1);
            if (last) {
                ItemStack now = inventory.getItem(held);
                if (now != null && !now.isSimilar(before)) {
                    gatherLast(inventory, state, held);
                }
                return;
            }
            for (int slot : empty) {
                ItemStack item = inventory.getItem(slot);
                if (item != null && item.getAmount() == 1 && (item.getType() == Material.GLASS_BOTTLE || isPlainWater(item))) {
                    state.pileSlot = slot;
                    state.pileHand = held;
                }
            }
        });
    }

    /** The last bottle: a pile this stack started comes to the hand, otherwise the bottle goes to a pile from before. */
    private void gatherLast(PlayerInventory inventory, State state, int held) {
        if (state.pileHand == held) {
            state.pileHand = -1;
            if (moveBottles(inventory, state.pileSlot, held)) {
                return;
            }
        }
        moveToPiles(inventory, held);
    }

    /** Onto the same bottles elsewhere, in the game's own order: the off hand, then the slots from the left. */
    private static void moveToPiles(PlayerInventory inventory, int slot) {
        moveBottles(inventory, slot, OFF_HAND_SLOT);
        for (int other = 0; other < 36; other++) {
            moveBottles(inventory, slot, other);
        }
    }

    /** Moves as many bottles as fit from one slot onto the same bottles in another; false when none could move. */
    private static boolean moveBottles(PlayerInventory inventory, int from, int to) {
        ItemStack item = inventory.getItem(from);
        ItemStack into = inventory.getItem(to);
        if (from == to || item == null || into == null || !into.isSimilar(item)) {
            return false;
        }
        int moved = Math.min(into.getMaxStackSize() - into.getAmount(), item.getAmount());
        if (moved <= 0) {
            return false;
        }
        into.setAmount(into.getAmount() + moved);
        item.setAmount(item.getAmount() - moved);
        inventory.setItem(to, into);
        inventory.setItem(from, item.getAmount() > 0 ? item : null);
        return true;
    }
}
