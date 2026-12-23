package dev.shyunku.pyundlekit.achievement;

import dev.shyunku.pyundlekit.PyundleKitPlugin;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockReceiveGameEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityTameEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerBedLeaveEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerEditBookEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerLevelChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerStatisticIncrementEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.Statistic;

public final class AchievementListener implements Listener {
    private final PyundleKitPlugin plugin;
    private final AchievementService achievementService;
    private final PlacedBlocks placedBlocks;
    /** Pots and smokers whose result slot was clicked this tick and is compared in the next one. */
    private final java.util.Set<org.bukkit.inventory.Inventory> cookTakes = new java.util.HashSet<>();

    public AchievementListener(PyundleKitPlugin plugin, AchievementService achievementService, PlacedBlocks placedBlocks) {
        this.plugin = plugin;
        this.achievementService = achievementService;
        this.placedBlocks = placedBlocks;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        boolean placedByPlayer = placedBlocks.isPlaced(event.getBlock());
        boolean column = PlacedBlocks.COLUMN_PLANTS.contains(event.getBlock().getType());
        int harvested = column ? takeColumn(event.getBlock()) : 0;
        if (placedByPlayer) {
            placedBlocks.clear(event.getBlock());
        }
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        // a pumpkin or melon set down and broken again is not a harvest; other crops are planted and have to grow
        if (!column && achievementService.isHarvestableCrop(event.getBlock())
            && !(placedByPlayer && !(event.getBlock().getBlockData() instanceof org.bukkit.block.data.Ageable))) {
            harvested = 1;
        }
        boolean nearLava = achievementService.isNearLava(event.getBlock(), 3);
        achievementService.recordBlockBreak(event.getPlayer(), event.getBlock(), harvested, nearLava, placedByPlayer);
    }

    /**
     * Sugar cane, cactus, bamboo and kelp: how many of this block and the ones above it, which fall with it, grew by
     * themselves. The placed marks of the falling ones go, so what grows there next counts.
     */
    private int takeColumn(Block block) {
        int grown = 0;
        for (Block part = block; PlacedBlocks.COLUMN_PLANTS.contains(part.getType()); part = part.getRelative(BlockFace.UP)) {
            if (placedBlocks.isPlaced(part)) {
                placedBlocks.clear(part);
            } else {
                grown++;
            }
        }
        return grown;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        achievementService.recordBlockPlace(event.getPlayer(), event.getBlockPlaced());
    }

    /**
     * Cooking by hand out of a cooking pot's result slot or jerky out of a smoker (#49 B6): the slot is looked at before
     * the click (LOWEST, since the pot moves shift-clicked items itself at HIGH) and compared a tick later, so every way
     * of taking (click, shift, number key, drop, double click) counts what actually left it, once for all clicks of that
     * tick. Hoppers do not click, so automation does not count (#46 decision 2).
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCookTake(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }
        org.bukkit.inventory.Inventory top = event.getView().getTopInventory();
        int slot;
        boolean pot = top.getHolder(false) instanceof dev.shyunku.pyundlekit.food.CookingPots.Pot;
        if (pot) {
            slot = dev.shyunku.pyundlekit.food.CookingPots.RESULT;
        } else if (top.getType() == InventoryType.SMOKER) {
            slot = 2;
        } else {
            return;
        }
        if (event.getRawSlot() != slot && event.getAction() != org.bukkit.event.inventory.InventoryAction.COLLECT_TO_CURSOR) {
            return;
        }
        org.bukkit.inventory.ItemStack before = top.getItem(slot);
        if (before == null || before.getType().isAir()) {
            return;
        }
        // in the smoker only our jerky (vanilla results go by FurnaceExtractEvent)
        if (!pot && !"jerky".equals(dev.shyunku.pyundlekit.ore.OreItems.id(before))) {
            return;
        }
        if (!cookTakes.add(top)) {
            return;
        }
        org.bukkit.inventory.ItemStack was = before.clone();
        Bukkit.getScheduler().runTask(plugin, () -> {
            cookTakes.remove(top);
            org.bukkit.inventory.ItemStack after = top.getItem(slot);
            int left = after != null && after.isSimilar(was) ? after.getAmount() : 0;
            achievementService.recordCookTaken(player, was, was.getAmount() - left, pot);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFurnaceExtract(FurnaceExtractEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        achievementService.recordCook(event.getPlayer(), event.getItemType(), event.getItemAmount());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Player)
            && event.getEntity().getLastDamageCause() instanceof EntityDamageByEntityEvent damageByEntityEvent
            && damageByEntityEvent.getDamager() instanceof org.bukkit.entity.TNTPrimed primedTnt
            && primedTnt.getSource() instanceof Player sourcePlayer
            && plugin.isAchievementEligible(sourcePlayer)
            && achievementService.isPassiveMob(event.getEntity())) {
            achievementService.recordPassiveTntKill(sourcePlayer);
        }

        if (event.getEntity() instanceof org.bukkit.entity.Tameable tameable
            && tameable.isTamed()
            && tameable.getOwner() instanceof Player owner
            && event.getEntity().getKiller() instanceof Player killer
            && owner.getUniqueId().equals(killer.getUniqueId())
            && plugin.isAchievementEligible(killer)) {
            achievementService.recordKillOwnPet(killer);
        }

        Player killer = event.getEntity().getKiller();
        if (killer != null && plugin.isAchievementEligible(killer) && !(event.getEntity() instanceof Player)) {
            boolean rangedKill = false;

            if (event.getEntity().getLastDamageCause() instanceof EntityDamageByEntityEvent damageByEntityEvent) {
                rangedKill = damageByEntityEvent.getDamager() instanceof AbstractArrow arrow
                    && !(arrow instanceof Trident)
                    && arrow.getShooter() instanceof Player shootingPlayer
                    && shootingPlayer.getUniqueId().equals(killer.getUniqueId());
            }

            achievementService.recordMobKill(killer, event.getEntity(), rangedKill);
        }

        if (event.getEntity() instanceof Player victim) {
            if (victim.getKiller() != null && plugin.isAchievementEligible(victim.getKiller())) {
                achievementService.recordPlayerKill(victim.getKiller(), victim);
            }

            boolean emptyInventory = achievementService.isInventoryEmpty(victim);
            boolean fullInventory = victim.getInventory().firstEmpty() == -1;
            boolean nearSpawn = isNearSpawn(victim.getLocation());
            boolean lonely = isLonely(victim);
            boolean noobDeath = achievementService.isNoobDeath(victim);
            boolean killedByMob = isKilledByMob(victim);

            achievementService.recordPlayerDeath(
                victim,
                emptyInventory,
                fullInventory,
                nearSpawn,
                lonely,
                noobDeath,
                killedByMob
            );

            for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                if (onlinePlayer.getUniqueId().equals(victim.getUniqueId())) {
                    continue;
                }
                if (!plugin.isAchievementEligible(onlinePlayer)) {
                    continue;
                }
                if (!onlinePlayer.getWorld().getUID().equals(victim.getWorld().getUID())) {
                    continue;
                }
                if (onlinePlayer.getLocation().distance(victim.getLocation()) <= 20.0D) {
                    achievementService.recordWitness(onlinePlayer);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer()) || event.getTo() == null) {
            return;
        }

        achievementService.recordTravel(event.getPlayer(), event.getFrom(), event.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        achievementService.recordWorldVisit(event.getPlayer(), event.getPlayer().getWorld());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStatisticIncrement(PlayerStatisticIncrementEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        if (event.getStatistic() == Statistic.JUMP) {
            achievementService.recordJump(event.getPlayer(), event.getNewValue() - event.getPreviousValue());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onToggleSneak(PlayerToggleSneakEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        achievementService.recordSneakState(event.getPlayer(), event.isSneaking());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onToggleGlide(EntityToggleGlideEvent event) {
        if (!(event.getEntity() instanceof Player player) || !event.isGliding() || !plugin.isAchievementEligible(player)) {
            return;
        }

        achievementService.recordGlide(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        achievementService.recordFullInventoryDrop(event.getPlayer());
        achievementService.recordDiamondDrop(event.getPlayer(), event.getItemDrop().getItemStack());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }

        achievementService.recordInventoryOpen(player, event.getInventory().getType());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }

        achievementService.recordInventoryClose(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMerchantTrade(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }

        if (event.getView().getTopInventory().getType() == InventoryType.ANVIL && event.getRawSlot() == 2) {
            ItemStack result = event.getCurrentItem();
            if (result != null && !result.getType().isAir()) {
                achievementService.recordAnvilUse(player);
                ItemStack baseItem = event.getView().getTopInventory().getItem(0);
                achievementService.recordRenameItem(player, baseItem, result);
                achievementService.recordAnvilEnchant(player, baseItem, result);
            }
        }

        if (event.getView().getTopInventory().getType() == InventoryType.GRINDSTONE && event.getRawSlot() == 2) {
            ItemStack result = event.getCurrentItem();
            if (result != null && !result.getType().isAir()) {
                ItemStack inputA = event.getView().getTopInventory().getItem(0);
                ItemStack inputB = event.getView().getTopInventory().getItem(1);
                achievementService.recordGrindstoneUse(player, inputA, inputB, result);
            }
        }

        Bukkit.getScheduler().runTask(plugin, () -> achievementService.scanInventoryMilestones(player));
        Bukkit.getScheduler().runTask(plugin, () -> achievementService.scanArmorMilestones(player));

        if (!(event.getView().getTopInventory() instanceof MerchantInventory merchantInventory)) {
            return;
        }

        if (event.getRawSlot() != 2) {
            return;
        }

        ItemStack resultItem = merchantInventory.getSelectedRecipe() != null
            ? merchantInventory.getSelectedRecipe().getResult()
            : event.getCurrentItem();
        if (resultItem != null && resultItem.getAmount() > 0) {
            achievementService.recordMerchantTrade(player);
            achievementService.inspectEnchantedItem(player, resultItem);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> achievementService.scanInventoryMilestones(player));
        Bukkit.getScheduler().runTask(plugin, () -> achievementService.scanArmorMilestones(player));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCriticalHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }

        if (player.getFallDistance() > 0.0F && !player.isOnGround()) {
            achievementService.recordCriticalHit(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player attackingPlayer && plugin.isAchievementEligible(attackingPlayer)) {
            achievementService.recordAnimalHurt(attackingPlayer, event.getEntity());
        }

        if (!(event.getEntity() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }

        Entity damager = event.getDamager();
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
            damager = shooter;
        }

        if (damager.getType().name().equals("CREEPER")
            && event.getCause() == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION) {
            achievementService.recordCreeperExplosionHit(player);
        }

        if (event.getDamager() instanceof AbstractArrow arrow
            && !(arrow instanceof Trident)
            && arrow.getShooter() instanceof Player shooter
            && shooter.getUniqueId().equals(player.getUniqueId())) {
            achievementService.recordArrowSelfHit(player);
        }

        try {
            if (player.isBlocking()
                && event.getDamage(EntityDamageEvent.DamageModifier.BLOCKING) < 0.0D) {
                achievementService.recordShieldBlock(player);
            }
        } catch (IllegalArgumentException ignored) {
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH) {
            achievementService.recordFishingSuccess(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (!(event.getBreeder() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }

        achievementService.recordAnimalBreed(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        if (!plugin.isAchievementEligible(event.getEnchanter())) {
            return;
        }

        achievementService.recordEnchant(event.getEnchanter(), event.getExpLevelCost(), event.getEnchantsToAdd());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLevelChange(PlayerLevelChangeEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        int gained = event.getNewLevel() - event.getOldLevel();
        if (gained > 0) {
            achievementService.recordLevelGain(event.getPlayer(), gained);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBedEnter(PlayerBedEnterEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer()) || event.useBed() == org.bukkit.event.Event.Result.DENY) {
            return; // DENY: another feature refused the bed (blood moon), so it was neither used nor too early
        }

        if (event.getBedEnterResult() == PlayerBedEnterEvent.BedEnterResult.NOT_POSSIBLE_NOW) {
            achievementService.recordBedRejected(event.getPlayer());
            return;
        }
        achievementService.recordBedEnter(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) {
            return;
        }

        Material blockType = event.getClickedBlock().getType();
        if (blockType.name().endsWith("_DOOR")) {
            achievementService.recordDoorInteract(event.getPlayer(), event.getClickedBlock());
        }
        if (event.getPlayer().getWorld().getEnvironment() == org.bukkit.World.Environment.NETHER
            && blockType.name().endsWith("_BED")) {
            achievementService.recordNetherBedAttempt(event.getPlayer());
        }

        if (blockType == Material.RESPAWN_ANCHOR) {
            achievementService.recordRespawnAnchorUse(event.getPlayer(), event.getClickedBlock(), event.getItem());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBedLeave(PlayerBedLeaveEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        achievementService.recordBedLeave(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        achievementService.recordConsume(event.getPlayer(), event.getItem());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onNameTagUse(PlayerInteractEntityEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        ItemStack item = event.getPlayer().getInventory().getItem(event.getHand());
        if (item == null || item.getType() != org.bukkit.Material.NAME_TAG) {
            return;
        }
        if (!item.hasItemMeta() || !item.getItemMeta().hasDisplayName()) {
            return;
        }

        achievementService.recordNameTagUse(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemHeld(PlayerItemHeldEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        achievementService.recordHotbarSwap(event.getPlayer(), event.getNewSlot());
        Bukkit.getScheduler().runTask(plugin, () -> achievementService.scanInventoryMilestones(event.getPlayer()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBookSign(PlayerEditBookEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        if (event.isSigning()) {
            achievementService.recordBookWrite(event.getPlayer(), event.getNewBookMeta());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        if (event.getCause() == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL
            || event.getCause() == PlayerTeleportEvent.TeleportCause.END_PORTAL) {
            achievementService.recordPortalUse(event.getPlayer(), event.getCause());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && plugin.isAchievementEligible(player)) {
            achievementService.recordRecentDamage(player);
            if (player.isHandRaised() && player.getActiveItem() != null && player.getActiveItem().getType().isEdible()) {
                achievementService.recordHitWhileEating(player);
            }
            Bukkit.getScheduler().runTask(plugin, () -> achievementService.scanArmorMilestones(player));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTotemUse(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }

        achievementService.recordTotemUse(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWardenTarget(EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }
        if (!event.getEntity().getType().name().equals("WARDEN")) {
            return;
        }

        achievementService.recordWardenEncounter(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSculkSensor(BlockReceiveGameEvent event) {
        if (event.getBlock().getType() != Material.SCULK_SENSOR) {
            return;
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!plugin.isAchievementEligible(player)) {
                continue;
            }
            if (!player.getWorld().getUID().equals(event.getBlock().getWorld().getUID())) {
                continue;
            }
            if (player.getLocation().distance(event.getBlock().getLocation()) <= 10.0D) {
                achievementService.recordSculkSensorTrigger(player);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        achievementService.handleQuit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        achievementService.recordRespawn(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTame(EntityTameEvent event) {
        if (!(event.getOwner() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }

        achievementService.recordTame(player, event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVillagerCure(EntityTransformEvent event) {
        if (event.getTransformReason() != EntityTransformEvent.TransformReason.CURED) {
            return;
        }
        if (!event.getEntityType().name().equals("ZOMBIE_VILLAGER")) {
            return;
        }
        if (!(event.getEntity() instanceof org.bukkit.entity.ZombieVillager zombieVillager)) {
            return;
        }
        if (!(zombieVillager.getConversionPlayer() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }

        achievementService.recordCureVillager(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }

        achievementService.recordProjectileLaunch(player, event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShootBow(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || !plugin.isAchievementEligible(player)) {
            return;
        }

        achievementService.recordShootBow(player, event.getBow());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        if (!(event.getEntity() instanceof Creeper creeper)) {
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!plugin.isAchievementEligible(player)) {
                    continue;
                }
                if (!player.getWorld().getUID().equals(creeper.getWorld().getUID())) {
                    continue;
                }
                if (player.getHealth() <= 0.0D) {
                    continue;
                }
                if (player.getLocation().distance(event.getLocation()) <= 1.0D) {
                    achievementService.recordCreeperPointBlankSurvival(player);
                }
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!plugin.isAchievementEligible(event.getPlayer())) {
            return;
        }

        String plainMessage = PlainTextComponentSerializer.plainText().serialize(event.message());
        Bukkit.getScheduler().runTask(plugin, () -> achievementService.recordChat(event.getPlayer(), plainMessage));
    }

    private boolean isNearSpawn(Location location) {
        Location spawnLocation = location.getWorld() == null ? null : location.getWorld().getSpawnLocation();
        return spawnLocation != null && spawnLocation.distance(location) <= 10.0D;
    }

    private boolean isLonely(Player victim) {
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (onlinePlayer.getUniqueId().equals(victim.getUniqueId())) {
                continue;
            }
            if (!onlinePlayer.getWorld().getUID().equals(victim.getWorld().getUID())) {
                continue;
            }
            if (onlinePlayer.getLocation().distance(victim.getLocation()) <= 20.0D) {
                return false;
            }
        }
        return true;
    }

    private boolean isKilledByMob(Player victim) {
        EntityDamageEvent damageEvent = victim.getLastDamageCause();
        if (!(damageEvent instanceof EntityDamageByEntityEvent damageByEntityEvent)) {
            return false;
        }

        Entity damager = damageByEntityEvent.getDamager();
        if (damager instanceof Projectile projectile) {
            return !(projectile.getShooter() instanceof Player);
        }

        return !(damager instanceof Player);
    }
}
