package dev.shyunku.pyundlekit.achievement;

import dev.shyunku.pyundlekit.PyundleKitPlugin;
import dev.shyunku.pyundlekit.food.FoodItems;
import dev.shyunku.pyundlekit.food.FoodSettings;
import dev.shyunku.pyundlekit.ore.OreBlocks;
import dev.shyunku.pyundlekit.ore.OreEffects;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Keyed;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.SmithItemEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Achievements of the new ores (#34) and foods (#44), decided in #46. Dishes taken out of a pot are counted by
 * AchievementListener.onCookTake and full armor sets by AchievementService.scanArmorMilestones.
 */
public final class OreFoodAchievements implements Listener, OreEffects.Watcher {
    private static final Set<String> HOT_BIOMES = Set.of("desert", "badlands", "eroded_badlands", "wooded_badlands");
    private static final int GUARDS_PER_MINUTE = 5;
    private static final int COURSE_DISHES = 5;
    private static final int LAVA_SEA_BLOCKS = 5;
    private static final double LONG_FALL = 30.0D;

    private final PyundleKitPlugin plugin;
    private final AchievementService service;
    private final PlacedBlocks placedBlocks;
    private final ZoneId zone;
    private final Map<UUID, State> states = new HashMap<>();

    public OreFoodAchievements(PyundleKitPlugin plugin, AchievementService service, PlacedBlocks placedBlocks) {
        this.plugin = plugin;
        this.service = service;
        this.placedBlocks = placedBlocks;
        this.zone = ZoneId.of(plugin.getConfig().getString("achievementTimezone", "Asia/Seoul"));
    }

    private boolean ok(Player player) {
        return plugin.isAchievementEligible(player) && service.isTracked(player);
    }

    private State state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), ignored -> new State());
    }

    /** One-off achievements; the database is skipped once it is known to be done. */
    private void mark(Player player, String statKey) {
        if (ok(player) && state(player).marked.add(statKey)) {
            service.markStat(player, statKey);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        states.remove(event.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ mining and making

    /** HIGHEST so the placed-block mark and our block registry are still there (both are cleared at MONITOR). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        OreBlocks.Spec spec = plugin.getOreService().blocks().at(block);
        if (spec == null || !ok(player) || placedBlocks.isPlaced(block)) {
            return;
        }
        String stat = switch (spec.id()) {
            case "adamantite_ore" -> "adamantite_mine";
            case "meteor_block" -> "meteor_mine";
            default -> null;
        };
        if (stat == null) {
            return;
        }
        int tier = OreItems.pickaxeTier(player.getInventory().getItemInMainHand());
        if (tier >= spec.minTier()) {
            service.addStat(player, stat, 1L);
        } else if (tier >= 0) {
            mark(player, "ore_no_drop");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        FoodItems foods = foods();
        if (foods != null && foods.isPot(event.getItemInHand())) {
            mark(event.getPlayer(), "pot_place");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        String id = OreItems.id(event.getCurrentItem());
        if (id == null || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getRecipe() instanceof Keyed recipe && recipe.getKey().getKey().contains("_from_")) {
            return; // taking a block apart is not making ingots
        }
        switch (id) {
            case "adamantite_ingot", "astrite_ingot", "adamantite_block", "astrite_block" -> mark(player, id);
            case "adamantite_pickaxe" -> mark(player, "adamantite_tool");
            case "astrite_upgrade_smithing_template" -> mark(player, "astrite_template_copy");
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSmith(SmithItemEvent event) {
        OreItems.Def made = OreItems.def(event.getInventory().getResult());
        if (made != null && made.mat() == OreItems.Mat.ASTRITE
            && (made.kind() == OreItems.Kind.TOOL || made.kind() == OreItems.Kind.ARMOR)
            && event.getWhoClicked() instanceof Player player) {
            mark(player, "astrite_smith");
        }
    }

    // ------------------------------------------------------------------ set and weapon effects

    /** At most 5 a minute from the same attacker, so a mob kept in a cage is slow going. */
    @Override
    public void guarded(Player player, LivingEntity attacker) {
        if (!ok(player)) {
            return;
        }
        long now = System.currentTimeMillis();
        Map<UUID, Deque<Long>> guards = state(player).guards;
        if (guards.size() > 64) {
            guards.values().removeIf(times -> times.isEmpty() || now - times.peekLast() >= 60_000L);
        }
        if (AchievementRules.allow(guards.computeIfAbsent(attacker.getUniqueId(), ignored -> new ArrayDeque<>()),
            now, 60_000L, GUARDS_PER_MINUTE)) {
            service.addStat(player, "adamantite_guard", 1L);
        }
    }

    /** Not while away: no key, look or swing for a minute. Being hit does not count as being there. */
    @Override
    public void reflectKill(Player wearer, LivingEntity mob) {
        if (ok(wearer) && System.currentTimeMillis() - state(wearer).inputAt < 60_000L) {
            service.addStat(wearer, "astrite_reflect_kill", 1L);
        }
    }

    /** Counted in whole health points; the rest is kept for the next hit. */
    @Override
    public void healed(Player player, double health) {
        if (!ok(player)) {
            return;
        }
        State state = state(player);
        state.healed += health;
        long whole = (long) state.healed;
        if (whole > 0L) {
            state.healed -= whole;
            service.addStat(player, "astrite_heal", whole);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.hasChangedOrientation()) {
            state(event.getPlayer()).inputAt = System.currentTimeMillis();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInput(PlayerInputEvent event) {
        state(event.getPlayer()).inputAt = System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerAnimationEvent event) {
        state(event.getPlayer()).inputAt = System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() == DamageCause.FALL && event.getEntity() instanceof Player player
            && player.getFallDistance() >= LONG_FALL && event.getFinalDamage() < player.getHealth()
            && OreEffects.fullSet(player, OreItems.Mat.ASTRITE)) {
            mark(player, "astrite_fall");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        EntityDamageEvent cause = player.getLastDamageCause();
        if (cause == null || cause.getCause() != DamageCause.LAVA || !ok(player)
            || player.getWorld().getEnvironment() != World.Environment.NETHER) {
            return;
        }
        OreBlocks blocks = plugin.getOreService().blocks();
        Block at = player.getLocation().getBlock();
        for (int dx = -LAVA_SEA_BLOCKS; dx <= LAVA_SEA_BLOCKS; dx++) {
            for (int dy = -LAVA_SEA_BLOCKS; dy <= LAVA_SEA_BLOCKS; dy++) {
                for (int dz = -LAVA_SEA_BLOCKS; dz <= LAVA_SEA_BLOCKS; dz++) {
                    Block block = at.getRelative(dx, dy, dz);
                    OreBlocks.Spec spec = blocks.at(block);
                    if (spec != null && spec.id().equals("adamantite_ore") && !placedBlocks.isPlaced(block)) {
                        mark(player, "lava_sea_death");
                        return;
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ food

    private FoodItems foods() {
        return plugin.getFoodService() == null ? null : plugin.getFoodService().items();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        FoodItems foods = foods();
        ItemStack item = event.getItem();
        FoodSettings.Def dish = foods == null ? null : foods.def(item);
        if (dish == null || !ok(player)) {
            return;
        }
        service.addToSet(player, "dish", dish.id(), "unique_dish_eat");
        course(player, dish.id());
        switch (dish.id()) {
            case "jerky" -> service.addStat(player, "jerky_eat", 1L);
            case "iced_water" -> {
                if (HOT_BIOMES.contains(player.getLocation().getBlock().getBiome().getKey().getKey())) {
                    service.addStat(player, "iced_water_hot", 1L);
                }
            }
            case "nether_mushroom_hotpot" -> {
                if (player.getFireTicks() > 0) {
                    mark(player, "hotpot_on_fire");
                }
            }
            case "fish_soup" -> {
                if (player.isUnderWater()) {
                    mark(player, "fish_soup_underwater");
                }
            }
            default -> {
            }
        }
    }

    /** 풀코스: only the current day is kept, as the date and one bit per dish. */
    private void course(Player player, String dish) {
        int index = List.copyOf(plugin.getFoodService().foodIds()).indexOf(dish);
        if (index < 0 || index >= 63 || state(player).marked.contains("full_course")) {
            return;
        }
        if (service.getStat(player, "full_course") > 0L) {
            state(player).marked.add("full_course");
            return;
        }
        long today = Long.parseLong(LocalDate.now(zone).format(DateTimeFormatter.BASIC_ISO_DATE));
        long mask = AchievementRules.nextCourse(service.getStat(player, "dish_day_date"), service.getStat(player, "dish_day_mask"), today, index);
        service.putStat(player, "dish_day_date", today);
        service.putStat(player, "dish_day_mask", mask);
        if (Long.bitCount(mask) >= COURSE_DISHES) {
            mark(player, "full_course");
        }
    }

    /** From FoodService when one of our foods really made the player sick. */
    public void sick(Player player, String food) {
        if (food.equals("cactus_juice")) {
            mark(player, "cactus_sick");
        }
    }

    private static final class State {
        private final Set<String> marked = new HashSet<>();
        private final Map<UUID, Deque<Long>> guards = new HashMap<>();
        private double healed;
        private long inputAt = System.currentTimeMillis();
    }
}
