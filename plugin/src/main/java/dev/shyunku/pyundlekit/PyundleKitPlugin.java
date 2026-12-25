package dev.shyunku.pyundlekit;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.achievement.AchievementListener;
import dev.shyunku.pyundlekit.achievement.ExtraAchievements;
import dev.shyunku.pyundlekit.achievement.PlacedBlocks;
import dev.shyunku.pyundlekit.achievement.VoiceChatAchievements;
import dev.shyunku.pyundlekit.achievement.AchievementRepository;
import dev.shyunku.pyundlekit.achievement.AchievementService;
import dev.shyunku.pyundlekit.achievement.LeaderboardService;
import dev.shyunku.pyundlekit.achievement.TitleDefs;
import dev.shyunku.pyundlekit.achievement.TitleService;
import dev.shyunku.pyundlekit.backend.BackendApiClient;
import dev.shyunku.pyundlekit.backend.BackendApiClient.OnlinePlayerPayload;
import dev.shyunku.pyundlekit.backend.BackendApiClient.ServerActionResponse;
import dev.shyunku.pyundlekit.backend.PlayerActionResponse;
import dev.shyunku.pyundlekit.member.MemberDirectory;
import dev.shyunku.pyundlekit.menu.MenuChannel;
import dev.shyunku.pyundlekit.server.ServerSettingsService;
import dev.shyunku.pyundlekit.server.ServerStateSnapshot;
import dev.shyunku.pyundlekit.spawn.InitialSpawnService;
import dev.shyunku.pyundlekit.thirst.ThirstService;
import dev.shyunku.pyundlekit.thirst.ThirstSettings;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class PyundleKitPlugin extends JavaPlugin implements Listener {
    private static final String ADMIN_PERMISSION = "pyundlekit.admin";
    private final Set<UUID> adminPlayers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, String> registeredNames = new ConcurrentHashMap<>();
    private final Gson gson = new Gson();
    private BackendApiClient backendApiClient;
    private MemberDirectory memberDirectory;
    private AchievementRepository achievementRepository;
    private AchievementService achievementService;
    private TitleService titleService;
    private LeaderboardService leaderboardService;
    private InitialSpawnService initialSpawnService;
    private MenuChannel menuChannel;
    private dev.shyunku.pyundlekit.social.SocialRepository socialRepository;
    private dev.shyunku.pyundlekit.social.SocialService socialService;
    private dev.shyunku.pyundlekit.boss.BossTime bossTime = new dev.shyunku.pyundlekit.boss.BossTime(null);
    private dev.shyunku.pyundlekit.social.TradeService tradeService;
    private dev.shyunku.pyundlekit.social.MarketService marketService;
    private ThirstService thirstService;
    private Runnable bossTestShutdown;
    private dev.shyunku.pyundlekit.boss.BossService bossService;
    private dev.shyunku.pyundlekit.party.PartyService partyService;
    private dev.shyunku.pyundlekit.ore.OreService oreService;
    private dev.shyunku.pyundlekit.food.FoodService foodService;
    private dev.shyunku.pyundlekit.gun.GunService gunService;
    private dev.shyunku.pyundlekit.event.EventService eventService;
    private dev.shyunku.pyundlekit.event.EventLog eventLog;
    private ServerSettingsService serverSettingsService;
    private dev.shyunku.pyundlekit.server.EmptyServerPause emptyServerPause;
    private volatile ServerStateSnapshot lastServerStateSnapshot;
    private String kickReason;
    private NamespacedKey menuItemKey;

    /** One tool under /pyundle test: the words it takes (none for a tool without any) and what runs it. */
    private record TestCommand(List<String> words, java.util.function.BiConsumer<CommandSender, String[]> run) {
    }

    private final Map<String, TestCommand> testCommands = new java.util.LinkedHashMap<>();

    /**
     * Puts a tool of a local test server under /pyundle test (owner 2026-12-23: no test commands of their own). Call it
     * while plugins are being enabled. The live server registers none, so it has no "test" at all.
     */
    public void addTestCommand(String name, List<String> words, java.util.function.BiConsumer<CommandSender, String[]> run) {
        testCommands.put(name, new TestCommand(words, run));
    }

    private List<String> testPaths() {
        List<String> paths = new java.util.ArrayList<>();
        testCommands.forEach((name, c) -> {
            paths.add("test " + name);
            c.words().forEach(w -> paths.add("test " + name + " " + w));
        });
        return paths;
    }

    /** Without the "pyundlekit:" twin the server makes of every command in the suggestions. */
    @EventHandler
    public void onCommandSend(org.bukkit.event.player.PlayerCommandSendEvent event) {
        event.getCommands().removeIf(c -> c.startsWith("pyundlekit:"));
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        // the wiki's crafting grids read this file (#58); written once every recipe is in
        getServer().getScheduler().runTaskLater(this, () -> {
            try {
                new RecipeExport(this).write();
            } catch (java.io.IOException e) {
                getLogger().warning("recipes.json: " + e.getMessage());
            }
        }, 100L);
        // /pyundle through Brigadier: argument names show above the chat input; the old handler does the work
        getLifecycleManager().registerEventHandler(io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents.COMMANDS,
            event -> event.registrar().register(PyundleBrigadier.tree(ADMIN_PERMISSION,
                new PyundleTab(() -> foodService != null ? foodService.foodIds() : List.of(), items::ids),
                (src, args) -> onCommand(src.getSender(), null, "pyundle", args), testPaths()).build(), "Pyundle admin commands."));
        // /boss leave (= /보스 나가기) for everyone: out of the boss arena at once
        getLifecycleManager().registerEventHandler(io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents.COMMANDS,
            event -> {
                for (String[] words : new String[][] {{"boss", "leave", "confirm"}, {"보스", "나가기", "확인"}}) {
                    event.registrar().register(io.papermc.paper.command.brigadier.Commands.literal(words[0])
                        .then(io.papermc.paper.command.brigadier.Commands.literal(words[1])
                            .executes(ctx -> leaveCommand(ctx.getSource(), false))
                            .then(io.papermc.paper.command.brigadier.Commands.literal(words[2])
                                .executes(ctx -> leaveCommand(ctx.getSource(), true))))
                        .build(), "Leave the boss arena.");
                }
            });
        this.backendApiClient = new BackendApiClient(
            getConfig().getBoolean("backend.enabled", false),
            getConfig().getString("backend.baseUrl", "http://127.0.0.1:19135")
        );
        this.memberDirectory = new MemberDirectory(this);
        this.kickReason = getConfig().getString("kickReason", "관리자에 의해 퇴장되었습니다.");
        this.menuItemKey = new NamespacedKey(this, "menu_item");
        this.initialSpawnService = new InitialSpawnService(this, new dev.shyunku.pyundlekit.spawn.SpawnSlots(
            getConfig().getDouble("spawn.radius", 3000),
            getConfig().getInt("spawn.slots", 8),
            getConfig().getDouble("spawn.slotDistance", 1500),
            getConfig().getDouble("spawn.minDistance", 300),
            getConfig().getDouble("spawn.maxRadius", 0)
        ));
        initializeAchievements();
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(new OfflineMembers(), this);
        dev.shyunku.pyundlekit.achievement.OreFoodAchievements oreFoodAchievements = null;
        PlacedBlocks placedBlocks = null;
        if (achievementService != null) {
            placedBlocks = new PlacedBlocks(this);
            getServer().getPluginManager().registerEvents(placedBlocks, this);
            getServer().getPluginManager().registerEvents(new AchievementListener(this, achievementService, placedBlocks), this);
            ExtraAchievements extraAchievements = new ExtraAchievements(this, achievementService, placedBlocks);
            getServer().getPluginManager().registerEvents(extraAchievements, this);
            oreFoodAchievements = new dev.shyunku.pyundlekit.achievement.OreFoodAchievements(this, achievementService, placedBlocks);
            getServer().getPluginManager().registerEvents(oreFoodAchievements, this);
            Bukkit.getScheduler().runTaskTimer(this, extraAchievements::tick, 20L, 20L);
            VoiceChatAchievements.tryRegister(this, achievementService);
            Bukkit.getScheduler().runTaskTimer(this, achievementService::tickMinute, 20L * 60L, 20L * 60L);
            Bukkit.getScheduler().runTaskTimer(this, achievementService::tickLight, 1L, 1L);
        }
        if (leaderboardService != null) {
            Bukkit.getScheduler().runTaskTimer(this, leaderboardService::refreshAll, 20L, 20L);
        }
        emptyServerPause = new dev.shyunku.pyundlekit.server.EmptyServerPause(this, getConfig().getBoolean("pauseWhenEmpty", true));
        getServer().getPluginManager().registerEvents(emptyServerPause, this);
        emptyServerPause.start();
        thirstService = new ThirstService(this, ThirstSettings.load(getConfig()));
        getServer().getPluginManager().registerEvents(thirstService, this);
        thirstService.start();
        oreService = new dev.shyunku.pyundlekit.ore.OreService(this);
        oreService.watchEffects(oreFoodAchievements);
        oreService.enable();
        foodService = new dev.shyunku.pyundlekit.food.FoodService(this, thirstService, oreService.blocks());
        if (oreFoodAchievements != null) {
            foodService.onSick(oreFoodAchievements::sick);
        }
        foodService.enable();
        gunService = new dev.shyunku.pyundlekit.gun.GunService(this);
        gunService.enable();
        Bukkit.getScheduler().runTaskTimer(this, this::refreshRegisteredPlayerUtilities, 20L, 20L);
        disableAdvancementMessages();
        initializeSocial();
        eventLog = new dev.shyunku.pyundlekit.event.EventLog(socialRepository, getLogger());
        enableBossTest();
        enableBosses();
        bossTime = new dev.shyunku.pyundlekit.boss.BossTime(bossService);
        getServer().getPluginManager().registerEvents(bossTime, this);
        eventService = new dev.shyunku.pyundlekit.event.EventService(this, oreService.blocks(), achievementService, placedBlocks);
        eventService.enable();
        if (bossService != null) {
            bossService.elites().often(eventService::eliteFactor);
            bossService.elites().easeFarmGuard(eventService::bloodMoonIn);
        }
        if (backendApiClient.isEnabled()) {
            Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::pollPendingPlayerActions, 20L, 10L);
            Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::pollPendingServerActions, 20L, 10L);
            Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::syncOnlinePlayerSnapshot, 20L, 20L);
            Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::syncServerStateSnapshot, 20L, 40L);
        }

        // Players already online after a reload are treated as freshly joined.
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            registerPlayer(onlinePlayer);
        }
    }

    private void initializeSocial() {
        ZoneId zoneId = ZoneId.of(getConfig().getString("achievementTimezone", "Asia/Seoul"));
        try {
            socialRepository = new dev.shyunku.pyundlekit.social.SocialRepository(getDataFolder().toPath().resolve("social.sqlite3"));
            socialService = new dev.shyunku.pyundlekit.social.SocialService(this, socialRepository, zoneId);
            tradeService = new dev.shyunku.pyundlekit.social.TradeService(this, socialService);
            marketService = new dev.shyunku.pyundlekit.social.MarketService(this, socialService);
            getServer().getPluginManager().registerEvents(socialService, this);
            getServer().getPluginManager().registerEvents(tradeService, this);
            getServer().getPluginManager().registerEvents(marketService.window(), this);
            socialService.start();
            tradeService.start();
            marketService.start();
        } catch (SQLException exception) {
            getLogger().warning("Failed to initialize social repository: " + exception.getMessage());
        }
    }

    // Boss motion test menu (/pyundle test bossmenu): local test servers only (dev.bossTest), needs BetterModel.
    private void enableBossTest() {
        if (!getConfig().getBoolean("dev.bossTest", false)) {
            return;
        }
        if (!getServer().getPluginManager().isPluginEnabled("BetterModel")) {
            getLogger().warning("dev.bossTest is on but BetterModel is not loaded; /pyundle test bossmenu is not registered.");
            return;
        }
        bossTestShutdown = dev.shyunku.pyundlekit.boss.BossTestMenu.enable(this);
    }

    // Boss fights (#36.5): summon seals, shared fight rules, rewards. The bosses are BetterModel models.
    private void enableBosses() {
        if (!getServer().getPluginManager().isPluginEnabled("BetterModel")) {
            getLogger().warning("BetterModel is not loaded; boss fights are off.");
            return;
        }
        partyService = new dev.shyunku.pyundlekit.party.PartyService(this);
        partyService.enable();
        partyService.friendCheck((a, b) -> {
            if (socialService == null) {
                return true;
            }
            try {
                return socialService.repository().areFriends(a.toString(), b.toString());
            } catch (java.sql.SQLException exception) {
                getLogger().warning("Friend check failed: " + exception.getMessage());
                return false;
            }
        });
        partyService.names(id -> socialService == null ? String.valueOf(Bukkit.getOfflinePlayer(id).getName()) : socialService.nameOf(id.toString()));
        partyService.onChange(() -> {
            if (menuChannel != null) {
                menuChannel.menuChangedForAll();
            }
        });
        bossService = new dev.shyunku.pyundlekit.boss.BossService(this, partyService);
        bossService.enable();
    }

    /** Whether this player is in a boss fight now. */
    public boolean inBossFight(Player player) {
        return bossTime.fighting(player);
    }

    private int leaveCommand(io.papermc.paper.command.brigadier.CommandSourceStack src, boolean confirmed) {
        if (src.getSender() instanceof Player p && bossService != null) {
            bossService.leaveArena(p, confirmed);
        }
        return com.mojang.brigadier.Command.SINGLE_SUCCESS;
    }

    public dev.shyunku.pyundlekit.event.EventLog getEventLog() {
        return eventLog;
    }

    public dev.shyunku.pyundlekit.boss.BossService getBossService() {
        return bossService;
    }

    public dev.shyunku.pyundlekit.party.PartyService getPartyService() {
        return partyService;
    }

    public dev.shyunku.pyundlekit.social.SocialService getSocialService() {
        return socialService;
    }

    public dev.shyunku.pyundlekit.social.TradeService getTradeService() {
        return tradeService;
    }

    public dev.shyunku.pyundlekit.social.MarketService getMarketService() {
        return marketService;
    }

    public boolean isMenuItemPublic(ItemStack itemStack) {
        return isMenuItem(itemStack);
    }

    @Override
    public void onDisable() {
        if (eventService != null) {
            eventService.disable();
        }
        if (bossService != null) {
            bossService.disable();
        }
        if (partyService != null) {
            partyService.disable();
        }
        if (bossTestShutdown != null) {
            bossTestShutdown.run();
        }
        if (emptyServerPause != null) {
            emptyServerPause.stop();
        }
        if (socialService != null) {
            socialService.shutdown();
        }
        if (tradeService != null) {
            tradeService.shutdown();
        }
        if (marketService != null) {
            marketService.window().shutdown();
        }
        if (socialRepository != null) {
            socialRepository.close();
        }
        if (foodService != null) {
            foodService.shutdown();
        }
        if (thirstService != null) {
            thirstService.stop();
        }
        if (achievementService != null) {
            achievementService.shutdown();
        }
        if (achievementRepository != null) {
            achievementRepository.close();
        }
        if (leaderboardService != null) {
            for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                leaderboardService.clear(onlinePlayer);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        event.joinMessage(null);
        boolean firstJoin = !player.hasPlayedBefore();

        // The vanilla whitelist already decided who may join; everyone here is a member.
        registerPlayer(player);
        if (menuChannel != null) {
            menuChannel.scheduleModCheck(player);
        }
        announceRegisteredJoin(player, getTrackedPlayerName(player), firstJoin);
        if (menuChannel != null) {
            menuChannel.menuChangedForAll();
        }
        notifyBackendPlayerEvent("join", player);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        event.quitMessage(null);
        String registeredName = registeredNames.get(player.getUniqueId());

        if (registeredName != null && !registeredName.isBlank()) {
            int remainingRegisteredPlayers = Math.max(registeredNames.size() - 1, 0);
            announceRegisteredQuit(player, registeredName, remainingRegisteredPlayers);
        }

        notifyBackendPlayerEvent("quit", player);
        registeredNames.remove(player.getUniqueId());
        adminPlayers.remove(player.getUniqueId());
        if (menuChannel != null) {
            menuChannel.forget(player);
            menuChannel.menuChangedForAll();
        }
        if (leaderboardService != null) {
            leaderboardService.clear(player);
        }
        if (titleService != null) {
            titleService.quit(player);
        }
        scheduleOnlinePlayerSnapshotSync(2L);
    }

    /** Open menus show where online players and friends are. */
    @EventHandler
    public void onChangedWorld(org.bukkit.event.player.PlayerChangedWorldEvent event) {
        if (menuChannel != null) {
            menuChannel.menuChangedForAll();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAdvancementDone(PlayerAdvancementDoneEvent event) {
        event.message(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!isRegisteredPlayer(player)
            || event.getHand() != EquipmentSlot.HAND
            || !isMenuItem(event.getItem())) {
            return;
        }

        // the old hotbar menu star is gone (2026-12-21): take any left over away
        event.setCancelled(true);
        Bukkit.getScheduler().runTask(this, () -> ensureMenuItem(player));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }


        if (!isRegisteredPlayer(player)) {
            return;
        }

        if (isMenuItem(event.getCurrentItem()) || isMenuItem(event.getCursor())) {
            event.setCancelled(true);
            return;
        }

        PlayerInventory inventory = player.getInventory();
        if (event.getHotbarButton() >= 0 && isMenuItem(inventory.getItem(event.getHotbarButton()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }


        if (isRegisteredPlayer(player) && sanitizeContainerMenuItems(event.getInventory())) {
            Bukkit.getScheduler().runTask(this, () -> ensureMenuItem(player));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {

        if (isMenuItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
            Bukkit.getScheduler().runTask(this, () -> ensureMenuItem(event.getPlayer()));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        if (!isRegisteredPlayer(player)) {
            return;
        }

        if (isMenuItem(event.getOldCursor())) {
            event.setCancelled(true);
            return;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }


        if (isRegisteredPlayer(player) && sanitizeContainerMenuItems(event.getInventory())) {
            Bukkit.getScheduler().runTask(this, () -> ensureMenuItem(player));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryMoveItem(InventoryMoveItemEvent event) {

        if (isMenuItem(event.getItem())) {
            event.setCancelled(true);
            sanitizeContainerMenuItems(event.getSource());
            sanitizeContainerMenuItems(event.getDestination());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSwapHandItems(PlayerSwapHandItemsEvent event) {
        if (isMenuItem(event.getMainHandItem()) || isMenuItem(event.getOffHandItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        event.getDrops().removeIf(this::isMenuItem);
        if (!isRegisteredPlayer(player)) {
            return;
        }

        String registeredName = registeredNames.get(player.getUniqueId());
        if (registeredName == null || registeredName.isBlank() || registeredName.equals(player.getName())) {
            return;
        }

        Component originalMessage = event.deathMessage();
        if (originalMessage == null) {
            return;
        }

        event.deathMessage(replaceRegisteredNameInComponent(originalMessage, player, registeredName));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        if (!isRegisteredPlayer(event.getPlayer())) {
            return;
        }

        if (initialSpawnService != null && !event.isBedSpawn() && !event.isAnchorSpawn()) {
            Location initialSpawn = initialSpawnService.getAssignedSpawn(getPlayerKey(event.getPlayer()));
            if (initialSpawn != null) {
                event.setRespawnLocation(InitialSpawnService.openSpot(initialSpawn));
            }
        }

        Bukkit.getScheduler().runTaskLater(this, () -> ensureMenuItem(event.getPlayer()), 1L);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            return List.of();
        }
        return new PyundleTab(() -> foodService != null ? foodService.foodIds() : List.of(), items::ids).complete(args);
    }

    /** /pyundle give &lt;id&gt; [amount] [player]: any item of ours by its id (owner 2026-12-21). */
    private boolean giveCommand(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("/pyundle give <id> [개수] [플레이어]", NamedTextColor.YELLOW));
            return true;
        }
        Player target = args.length >= 4 ? Bukkit.getPlayerExact(args[3]) : sender instanceof Player p ? p : null;
        if (target == null) {
            sender.sendMessage(Component.text("대상 플레이어가 없습니다.", NamedTextColor.RED));
            return true;
        }
        int n;
        try {
            n = args.length >= 3 ? Math.max(1, Math.min(6400, Integer.parseInt(args[2]))) : 1;
        } catch (NumberFormatException e) {
            sender.sendMessage(Component.text("개수는 숫자로 적어 주세요.", NamedTextColor.RED));
            return true;
        }
        List<ItemStack> stacks = items.create(args[1], n);
        if (stacks.isEmpty()) {
            sender.sendMessage(Component.text("없는 아이템: " + args[1], NamedTextColor.RED));
            return true;
        }
        target.getInventory().addItem(stacks.toArray(ItemStack[]::new)).values()
            .forEach(left -> target.getWorld().dropItem(target.getLocation(), left));
        sender.sendMessage(Component.text(target.getName() + "에게 pyundlekit:" + args[1].replaceFirst("^pyundlekit:", "") + " " + n + "개를 줬습니다.",
            NamedTextColor.GREEN));
        return true;
    }

    /** By account name: joined before, or on the whitelist but never joined (not in the name cache yet). */
    private static OfflinePlayer knownPlayer(String name) {
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        return cached != null ? cached : Bukkit.getWhitelistedPlayers().stream()
            .filter(candidate -> name.equalsIgnoreCase(candidate.getName()))
            .findFirst()
            .orElse(null);
    }

    /** /pyundle title &lt;player&gt; &lt;id|none&gt;: takes a title off or puts one on; one the player does not own comes off at the next join. */
    private boolean titleCommand(CommandSender sender, String name, String id) {
        TitleDefs.Title title = TitleDefs.of(id);
        if (title == null && !id.equalsIgnoreCase("none")) {
            sender.sendMessage(Component.text("없는 칭호: " + id, NamedTextColor.RED));
            return true;
        }
        OfflinePlayer target = knownPlayer(name);
        try {
            if (target == null || !titleService.force(target.getUniqueId().toString(), target.getPlayer(), title)) {
                sender.sendMessage(Component.text("접속 기록이 없는 플레이어입니다: " + name, NamedTextColor.RED));
                return true;
            }
        } catch (SQLException exception) {
            sender.sendMessage(Component.text("칭호를 바꾸지 못했습니다: " + exception.getMessage(), NamedTextColor.RED));
            return true;
        }
        if (menuChannel != null) {
            menuChannel.menuChanged(target.getPlayer());
        }
        sender.sendMessage(Component.text(name + (title == null ? "의 칭호를 뗐습니다." : "의 칭호: " + title.name()), NamedTextColor.GREEN));
        return true;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            sender.sendMessage(Component.text("권한이 없습니다.", NamedTextColor.RED));
            return true;
        }

        if (args.length >= 2 && args[0].equalsIgnoreCase("test") && testCommands.get(args[1]) != null) {
            testCommands.get(args[1]).run().accept(sender, java.util.Arrays.copyOfRange(args, 2, args.length));
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("give")) {
            return giveCommand(sender, args);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("recipes")) {
            try {
                java.io.File out = new RecipeExport(this).write();
                sender.sendMessage(Component.text("조합법 내보냄: " + out.getPath(), NamedTextColor.GREEN));
            } catch (java.io.IOException e) {
                sender.sendMessage(Component.text("조합법 내보내기 실패: " + e.getMessage(), NamedTextColor.RED));
            }
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("food") && foodService != null) {
            return foodService.command(sender, args);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("gun") && gunService != null) {
            return gunService.command(sender, args);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("boss") && bossService != null) {
            return bossService.command(sender, args);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("ore") && oreService != null) {
            return oreService.command(sender, args);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("event") && eventService != null) {
            return eventService.command(sender, args);
        }

        if (args.length >= 3 && args[0].equalsIgnoreCase("title") && titleService != null) {
            return titleCommand(sender, args[1], args[2]);
        }

        if (args.length >= 1 && args[0].equalsIgnoreCase("reload")) {
            memberDirectory.reload();
            for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                applyRegisteredIdentity(onlinePlayer);
            }
            sender.sendMessage(Component.text("members.yml을 다시 불러왔습니다.", NamedTextColor.GREEN));
            return true;
        }

        if (args.length >= 3 && args[0].equalsIgnoreCase("name")) {
            OfflinePlayer target = knownPlayer(args[1]);
            if (target == null) {
                sender.sendMessage(Component.text("접속 기록이 없는 플레이어입니다: " + args[1], NamedTextColor.RED));
                return true;
            }

            String displayName = String.join(" ", Arrays.copyOfRange(args, 2, args.length)).trim();
            if (displayName.equalsIgnoreCase("reset")) {
                memberDirectory.clearDisplayName(target.getUniqueId());
                sender.sendMessage(Component.text(args[1] + "의 표시 이름을 초기화했습니다.", NamedTextColor.GREEN));
            } else {
                memberDirectory.setDisplayName(target.getUniqueId(), target.getName(), displayName);
                sender.sendMessage(Component.text(args[1] + "의 표시 이름을 " + displayName + "(으)로 바꿨습니다.", NamedTextColor.GREEN));
            }

            Player onlineTarget = target.getPlayer();
            if (onlineTarget != null) {
                applyRegisteredIdentity(onlineTarget);
            }
            return true;
        }

        if (args.length >= 2 && args[0].equalsIgnoreCase("thirst") && thirstService != null) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(Component.text("접속 중이 아닌 플레이어입니다: " + args[1], NamedTextColor.RED));
                return true;
            }
            if (args.length >= 3) {
                try {
                    thirstService.setThirst(target, Integer.parseInt(args[2]));
                } catch (NumberFormatException exception) {
                    sender.sendMessage(Component.text("숫자를 입력하세요: " + args[2], NamedTextColor.RED));
                    return true;
                }
            }
            sender.sendMessage(Component.text(args[1] + "의 갈증: " + thirstService.getThirst(target) + "/20", NamedTextColor.AQUA));
            return true;
        }

        if (args.length >= 2 && args[0].equalsIgnoreCase("relief") && thirstService != null) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(Component.text("접속 중이 아닌 플레이어입니다: " + args[1], NamedTextColor.RED));
                return true;
            }
            if (args.length >= 3) {
                try {
                    thirstService.setRelief(target, Integer.parseInt(args[2]));
                } catch (NumberFormatException exception) {
                    sender.sendMessage(Component.text("초를 숫자로 입력하세요: " + args[2], NamedTextColor.RED));
                    return true;
                }
            }
            sender.sendMessage(Component.text(args[1] + "의 갈증 완화: " + thirstService.getRelief(target) + "초 남음", NamedTextColor.AQUA));
            return true;
        }

        sender.sendMessage(Component.text("/" + label + " name <플레이어> <표시 이름|reset>", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/" + label + " relief <플레이어> [초]", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/" + label + " thirst <플레이어> [0~20]", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/" + label + " title <플레이어> <칭호 id|none>", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/" + label + " reload", NamedTextColor.YELLOW));
        return true;
    }

    private void registerPlayer(Player player) {
        applyRegisteredIdentity(player);
        syncAdministrativeState(player);
        if (achievementService != null) {
            achievementService.handleAuthenticatedJoin(player);
        }
        if (titleService != null) {
            titleService.join(player);
        }
        scheduleInitialSpawnAssignment(player);
        grantRegisteredPlayerUtilities(player);
        scheduleOnlinePlayerSnapshotSync(2L);
    }

    /** Client setting check from the menu's settings tab; true when unknown. */
    public boolean wantsAlert(Player player, String key) {
        return menuChannel == null || menuChannel.wants(player, key);
    }

    private void announceRegisteredJoin(Player player, String playerName, boolean firstJoin) {
        Component coloredName = Component.text(playerName, NamedTextColor.AQUA);
        Component countMessage = createRegisteredCountSuffix(registeredNames.size());
        Component broadcastMessage = Component.empty()
            .append(coloredName)
            .append(Component.text("님이 접속했습니다."))
            .append(countMessage);
        Component selfMessage = Component.empty()
            .append(coloredName)
            .append(Component.text("님으로 접속했습니다."))
            .append(countMessage);

        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (onlinePlayer.getUniqueId().equals(player.getUniqueId()) || !wantsAlert(onlinePlayer, "joinQuit")) {
                continue;
            }

            onlinePlayer.sendMessage(broadcastMessage);
        }

        player.sendMessage(selfMessage);
        // every join: how to open the menu (the key the player bound, Tab by default)
        player.sendMessage(Component.empty()
            .append(Component.text("[시스템]", NamedTextColor.RED, TextDecoration.BOLD))
            .append(Component.text(" ", NamedTextColor.WHITE))
            .append(Component.keybind("key.pyundlekit.open_menu", NamedTextColor.GOLD, TextDecoration.BOLD))
            .append(Component.text(" 키로 편들 메뉴를 열 수 있습니다.", NamedTextColor.WHITE)));
        if (firstJoin) {
            player.sendMessage(Component.empty()
                .append(Component.text("[시스템]", NamedTextColor.RED, TextDecoration.BOLD))
                .append(Component.text(" 편들 메뉴의 ", NamedTextColor.WHITE))
                .append(Component.text("서버 소개", NamedTextColor.GOLD, TextDecoration.BOLD))
                .append(Component.text(" / ", NamedTextColor.WHITE))
                .append(Component.text("이용 수칙", NamedTextColor.RED, TextDecoration.BOLD))
                .append(Component.text("을 꼭 읽어주세요.", NamedTextColor.WHITE)));
        }
    }

    private void announceRegisteredQuit(Player player, String playerName, int remainingRegisteredPlayers) {
        Component message = Component.empty()
            .append(Component.text(playerName, NamedTextColor.AQUA))
            .append(Component.text("님이 나갔습니다."))
            .append(createRegisteredCountSuffix(remainingRegisteredPlayers));

        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (onlinePlayer.getUniqueId().equals(player.getUniqueId()) || !wantsAlert(onlinePlayer, "joinQuit")) {
                continue;
            }

            onlinePlayer.sendMessage(message);
        }
    }

    private Component createRegisteredCountSuffix(int onlineRegisteredPlayers) {
        int total = Math.max(Bukkit.getWhitelistedPlayers().size(), onlineRegisteredPlayers);
        return Component.text(" (" + onlineRegisteredPlayers + "/" + total + "명)", NamedTextColor.GOLD);
    }

    private void notifyBackendPlayerEvent(String type, Player player) {
        if (!backendApiClient.isEnabled()) {
            return;
        }

        String playerName = getTrackedPlayerName(player);
        String playerKey = getPlayerKey(player);
        String profileName = player.getName();
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                backendApiClient.notifyPlayerEvent(type, playerName, playerKey, profileName);
            } catch (IOException | InterruptedException exception) {
                getLogger().warning("Failed to notify player " + type + " event: " + exception.getMessage());
            }
        });
    }

    private void pollPendingPlayerActions() {
        try {
            List<PlayerActionResponse> actions = backendApiClient.pullPendingPlayerActions();
            if (actions.isEmpty()) {
                return;
            }

            Bukkit.getScheduler().runTask(this, () -> applyPendingPlayerActions(actions));
        } catch (IOException | InterruptedException exception) {
            getLogger().warning("Failed to poll pending player actions: " + exception.getMessage());
        }
    }

    private void pollPendingServerActions() {
        try {
            List<ServerActionResponse> actions = backendApiClient.pullPendingServerActions();
            if (actions.isEmpty()) {
                return;
            }

            Bukkit.getScheduler().runTask(this, () -> applyPendingServerActions(actions));
        } catch (IOException | InterruptedException exception) {
            getLogger().warning("Failed to poll pending server actions: " + exception.getMessage());
        }
    }

    private void syncOnlinePlayerSnapshot() {
        if (!backendApiClient.isEnabled()) {
            return;
        }

        try {
            List<OnlinePlayerPayload> items = Bukkit.getOnlinePlayers().stream()
                .map(player -> {
                    Location location = player.getLocation();
                    return new OnlinePlayerPayload(
                        getTrackedPlayerName(player),
                        getPlayerKey(player),
                        player.getName(),
                        location.getWorld() == null ? "world" : location.getWorld().getName(),
                        location.getX(),
                        location.getY(),
                        location.getZ(),
                        player.getHealth(),
                        player.getFoodLevel()
                    );
                })
                .toList();

            backendApiClient.syncOnlinePlayers(items);
        } catch (IOException | InterruptedException exception) {
            getLogger().warning("Failed to sync online player snapshot: " + exception.getMessage());
        }
    }

    private void scheduleOnlinePlayerSnapshotSync(long delayTicks) {
        if (backendApiClient.isEnabled()) {
            Bukkit.getScheduler().runTaskLaterAsynchronously(this, this::syncOnlinePlayerSnapshot, delayTicks);
        }
    }

    /** New players already placed at their random spawn before entering the world. */
    private final java.util.Set<java.util.UUID> placedBeforeJoin = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * A new player enters the world at their random spawn directly, so nobody sees them at the world spawn
     * and then jump. The client stays on the terrain loading screen meanwhile. Runs off the main thread.
     */
    @EventHandler
    public void onSpawnLocation(io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent event) {
        if (initialSpawnService == null || !event.isNewPlayer()) {
            return;
        }
        java.util.UUID id = event.getConnection().getProfile().getId();
        if (id == null) {
            return;
        }
        long started = System.nanoTime();
        Location spawn = initialSpawnService.assignBeforeJoin(id.toString(), FIRST_SPAWN_TIMEOUT_MILLIS);
        if (spawn != null) {
            event.setSpawnLocation(spawn);
            placedBeforeJoin.add(id);
            getLogger().info("First spawn for " + event.getConnection().getProfile().getName() + " picked in "
                + (System.nanoTime() - started) / 1_000_000 + " ms");
        }
    }

    /** Several first joins at once make new terrain for each: the players keep the loading screen that long. */
    private static final long FIRST_SPAWN_TIMEOUT_MILLIS = 120_000L;

    private void scheduleInitialSpawnAssignment(Player player) {
        if (initialSpawnService == null) {
            return;
        }

        String playerKey = getPlayerKey(player);
        Location assigned = initialSpawnService.getAssignedSpawn(playerKey);
        if (placedBeforeJoin.remove(player.getUniqueId()) && assigned != null) {
            // already standing there: only the respawn point and the starter water are left
            initialSpawnService.markApplied(playerKey);
            player.setRespawnLocation(assigned, true);
            if (thirstService != null) {
                thirstService.giveStarterWater(player);
            }
            return;
        }
        // A stored spawn the player was never moved to (they left or were kicked before the move) is applied
        // on this join instead; once applied it is never applied again.
        if (assigned != null && initialSpawnService.isApplied(playerKey)) {
            return;
        }

        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!player.isOnline()) {
                return;
            }

            initialSpawnService.assignInitialSpawnIfAbsent(playerKey, assignedSpawn -> {
                if (!player.isOnline()) {
                    return;
                }

                player.teleportAsync(assignedSpawn).thenAccept(moved -> Bukkit.getScheduler().runTask(this, () -> {
                    if (!moved) {
                        getLogger().warning("Could not move " + player.getName() + " to their first spawn; trying again next join");
                        return;
                    }
                    initialSpawnService.markApplied(playerKey);
                    getLogger().info("Moved " + player.getName() + " to their first spawn after join");
                    if (thirstService != null) {
                        thirstService.giveStarterWater(player);
                    }
                }));
                player.setRespawnLocation(assignedSpawn, true);
            });
        }, 1L);
    }

    private void syncServerStateSnapshot() {
        if (serverSettingsService == null || !backendApiClient.isEnabled()) {
            return;
        }

        try {
            ServerStateSnapshot snapshot = serverSettingsService.snapshot();
            announceExternalServerStateChanges(snapshot);
            backendApiClient.syncServerState(new BackendApiClient.ServerStatePayload(
                snapshot.difficulty(),
                snapshot.booleanGamerules(),
                snapshot.integerGamerules()
            ));
            lastServerStateSnapshot = snapshot;
        } catch (IOException | InterruptedException exception) {
            getLogger().warning("Failed to sync server state snapshot: " + exception.getMessage());
        }
    }

    private void applyPendingPlayerActions(List<PlayerActionResponse> actions) {
        for (PlayerActionResponse action : actions) {
            switch (action.actionType()) {
                case "kick" -> kickMatchingPlayer(action);
                case "sync_admin" -> applyAdministrativeAction(action);
                case "sync_display_name" -> reloadMatchingIdentity(action);
                default -> {
                }
            }
        }
    }

    private void applyPendingServerActions(List<ServerActionResponse> actions) {
        if (serverSettingsService == null) {
            return;
        }

        for (ServerActionResponse action : actions) {
            Bukkit.getScheduler().runTask(this, () -> {
                try {
                    JsonObject payload = gson.fromJson(action.payload(), JsonObject.class);
                    switch (action.actionType()) {
                        case "broadcast_notice" -> serverSettingsService.broadcastSystemNotice(payload.get("message").getAsString());
                        case "set_difficulty" -> serverSettingsService.applyDifficulty(payload.get("difficulty").getAsString());
                        case "set_gamerule" -> {
                            String key = payload.get("key").getAsString();
                            if (payload.get("value").getAsJsonPrimitive().isBoolean()) {
                                serverSettingsService.applyBooleanSetting(key, payload.get("value").getAsBoolean());
                            } else {
                                serverSettingsService.applyIntegerSetting(key, payload.get("value").getAsInt());
                            }
                        }
                        case "execute_command" -> {
                            String requestId = payload.get("requestId").getAsString();
                            String command = payload.get("command").getAsString();
                            ServerSettingsService.CommandExecutionResult result =
                                serverSettingsService.executeConsoleCommand(command);
                            Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
                                try {
                                    backendApiClient.notifyCommandExecutionResult(
                                        requestId,
                                        command,
                                        result.success(),
                                        result.message()
                                    );
                                } catch (IOException | InterruptedException exception) {
                                    getLogger().warning("Failed to notify command result: " + exception.getMessage());
                                }
                            });
                        }
                        default -> {
                        }
                    }
                } catch (Exception exception) {
                    getLogger().warning("Failed to apply server action: " + exception.getMessage());
                }
            });
        }

        Bukkit.getScheduler().runTaskLaterAsynchronously(this, this::syncServerStateSnapshot, 2L);
    }

    private void applyAdministrativeAction(PlayerActionResponse action) {
        boolean enabled = Boolean.TRUE.equals(action.adminEnabled());
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (!matchesPlayerActionTarget(onlinePlayer, action)) {
                continue;
            }

            if (onlinePlayer.isOp() != enabled) {
                onlinePlayer.setOp(enabled);
            }
            syncAdministrativeState(onlinePlayer);
            onlinePlayer.sendMessage(Component.text(enabled ? "관리자로 등록되었습니다." : "관리자 등록이 해제되었습니다."));
        }
    }

    private void reloadMatchingIdentity(PlayerActionResponse action) {
        memberDirectory.reload();
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (matchesPlayerActionTarget(onlinePlayer, action)) {
                applyRegisteredIdentity(onlinePlayer);
            }
        }
    }

    private void kickMatchingPlayer(PlayerActionResponse action) {
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (!matchesPlayerActionTarget(onlinePlayer, action)) {
                continue;
            }

            onlinePlayer.kick(Component.text(action.reason() == null ? kickReason : action.reason()));
        }
    }

    private boolean matchesPlayerActionTarget(Player onlinePlayer, PlayerActionResponse action) {
        boolean matchesUuid = action.uuid() != null && action.uuid().equalsIgnoreCase(getPlayerKey(onlinePlayer));
        boolean matchesPlayerName = action.playerName() != null && onlinePlayer.getName().equalsIgnoreCase(action.playerName());
        return matchesUuid || matchesPlayerName;
    }

    private void applyRegisteredIdentity(Player player) {
        String displayName = memberDirectory.getDisplayName(player.getUniqueId());
        String resolvedName = displayName == null ? player.getName() : displayName;
        registeredNames.put(player.getUniqueId(), resolvedName);
        Component displayComponent = Component.text(resolvedName, NamedTextColor.AQUA);
        player.displayName(displayComponent);
        player.playerListName(displayComponent);
    }

    private void syncAdministrativeState(Player player) {
        if (player.isOp() || player.hasPermission(ADMIN_PERMISSION)) {
            adminPlayers.add(player.getUniqueId());
        } else {
            adminPlayers.remove(player.getUniqueId());
        }
    }

    @SuppressWarnings("deprecation")
    private void disableAdvancementMessages() {
        for (World world : Bukkit.getWorlds()) {
            world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        }
    }

    public boolean isAchievementEligible(Player player) {
        return isRegisteredPlayer(player) && player.getGameMode() == GameMode.SURVIVAL;
    }

    public boolean isRegisteredPlayer(Player player) {
        return player != null && player.isOnline() && registeredNames.containsKey(player.getUniqueId());
    }

    public String getPlayerKey(Player player) {
        return player.getUniqueId().toString();
    }

    public String getTrackedPlayerName(Player player) {
        return registeredNames.getOrDefault(player.getUniqueId(), player.getName());
    }

    /**
     * Returns the custom display name when it differs from the profile name,
     * otherwise null. Used for the name tag prefix.
     */
    public String getRegisteredDisplayName(Player player) {
        String registeredName = registeredNames.get(player.getUniqueId());
        return registeredName == null || registeredName.equals(player.getName()) ? null : registeredName;
    }

    public boolean isAdminPlayer(Player player) {
        return player != null && isRegisteredPlayer(player) && adminPlayers.contains(player.getUniqueId());
    }

    public BackendApiClient getBackendApiClient() {
        return backendApiClient;
    }

    public MemberDirectory getMemberDirectory() {
        return memberDirectory;
    }

    public TitleService getTitleService() {
        return titleService;
    }

    public AchievementService getAchievementService() {
        return achievementService;
    }

    public MenuChannel getMenuChannel() {
        return menuChannel;
    }

    private final PyundleItems items = new PyundleItems(this);

    public PyundleItems items() {
        return items;
    }

    public dev.shyunku.pyundlekit.ore.OreService getOreService() {
        return oreService;
    }

    public dev.shyunku.pyundlekit.food.FoodService getFoodService() {
        return foodService;
    }

    public dev.shyunku.pyundlekit.gun.GunService getGunService() {
        return gunService;
    }

    public ThirstService getThirstService() {
        return thirstService;
    }

    public ServerSettingsService getServerSettingsService() {
        return serverSettingsService;
    }

    public dev.shyunku.pyundlekit.server.EmptyServerPause getEmptyServerPause() {
        return emptyServerPause;
    }

    public void syncServerStateSnapshotPublic() {
        syncServerStateSnapshot();
    }

    public void refreshServerStateSnapshotBaseline() {
        if (serverSettingsService == null) {
            return;
        }

        lastServerStateSnapshot = serverSettingsService.snapshot();
    }

    private void announceExternalServerStateChanges(ServerStateSnapshot currentSnapshot) {
        if (serverSettingsService == null) {
            return;
        }

        ServerStateSnapshot previousSnapshot = lastServerStateSnapshot;
        if (previousSnapshot == null) {
            return;
        }

        if (!previousSnapshot.difficulty().equals(currentSnapshot.difficulty())) {
            serverSettingsService.announceDifficultyChange(currentSnapshot.difficulty());
        }

        for (Map.Entry<String, Boolean> entry : currentSnapshot.booleanGamerules().entrySet()) {
            Boolean previousValue = previousSnapshot.booleanGamerules().get(entry.getKey());
            if (previousValue != null && previousValue.booleanValue() != entry.getValue().booleanValue()) {
                serverSettingsService.announceGameruleChange(entry.getKey(), entry.getValue() ? "ON" : "OFF");
            }
        }

        for (Map.Entry<String, Integer> entry : currentSnapshot.integerGamerules().entrySet()) {
            Integer previousValue = previousSnapshot.integerGamerules().get(entry.getKey());
            if (previousValue != null && previousValue.intValue() != entry.getValue().intValue()) {
                serverSettingsService.announceGameruleChange(entry.getKey(), Integer.toString(entry.getValue()));
            }
        }
    }

    private Component replaceRegisteredNameInComponent(Component original, Player player, String registeredName) {
        Component replacement = Component.text(registeredName, NamedTextColor.AQUA);
        return original.replaceText(builder -> builder.matchLiteral(player.getName()).replacement(replacement));
    }

    private void initializeAchievements() {
        Path databasePath = getDataFolder().toPath().resolve(getConfig().getString("achievementDatabase", "achievements.sqlite3"));
        ZoneId zoneId = ZoneId.of(getConfig().getString("achievementTimezone", "Asia/Seoul"));

        try {
            achievementRepository = new AchievementRepository(databasePath);
            achievementService = new AchievementService(this, achievementRepository, zoneId);
            leaderboardService = new LeaderboardService(this, achievementRepository);
            titleService = new TitleService(this, achievementRepository);
            serverSettingsService = new ServerSettingsService(this);
            lastServerStateSnapshot = serverSettingsService.snapshot();
            menuChannel = new MenuChannel(this, achievementRepository, zoneId);
            menuChannel.register();
            Bukkit.getScheduler().runTaskTimerAsynchronously(this, () -> {
                try {
                    achievementRepository.flush();
                } catch (SQLException exception) {
                    getLogger().warning("Failed to save achievement records, trying again in a second: " + exception.getMessage());
                }
            }, 20L, 20L);
        } catch (SQLException exception) {
            getLogger().warning("Failed to initialize achievement repository: " + exception.getMessage());
        }
    }

    private void refreshRegisteredPlayerUtilities() {
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (isRegisteredPlayer(onlinePlayer)) {
                ensureMenuItem(onlinePlayer);
                continue;
            }

            if (leaderboardService != null) {
                leaderboardService.clear(onlinePlayer);
            }
        }
    }

    private void grantRegisteredPlayerUtilities(Player player) {
        ensureMenuItem(player);
        if (leaderboardService != null) {
            leaderboardService.refresh(player);
        }
    }

    /**
     * The hotbar menu star (slot 9) was removed on 2026-12-21: the menu opens with its key (Tab by default), told on
     * every join. This takes away any star a player still carries.
     */
    private void ensureMenuItem(Player player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (isMenuItem(inventory.getItem(slot))) {
                inventory.clear(slot);
            }
        }
        if (isMenuItem(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    private boolean isMenuItem(ItemStack itemStack) {
        if (itemStack == null || itemStack.getType().isAir()) {
            return false;
        }

        ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta == null) {
            return false;
        }

        Byte marker = itemMeta.getPersistentDataContainer().get(menuItemKey, PersistentDataType.BYTE);
        return marker != null && marker == (byte) 1;
    }

    private boolean sanitizeContainerMenuItems(Inventory inventory) {
        if (inventory == null || inventory instanceof PlayerInventory) {
            return false;
        }

        boolean removed = false;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (!isMenuItem(inventory.getItem(slot))) {
                continue;
            }

            inventory.clear(slot);
            removed = true;
        }

        return removed;
    }
}
