package dev.shyunku.pyundlekit.gun;

import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.boss.BossHitBoxes;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameEvent;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Allay;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowman;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Vehicle;
import org.bukkit.entity.Wither;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * The pistol (#35): left click fires (the client mod sends the trigger), right click held aims
 * (vanilla item use), R reloads. Hits are server hitscan; spread, cooldown and ammo are decided here
 * only, never by the client.
 */
public final class GunService implements Listener {
    private static final DamageType SHOT = DamageType.ARROW;

    private final JavaPlugin plugin;
    private final GunSettings settings;
    private final GunItems items;
    private final List<NamespacedKey> keys = new ArrayList<>();

    private final Set<UUID> triggerDown = new HashSet<>();
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<UUID, Integer> protectedUntil = new HashMap<>();
    /** True while our own shot deals its damage, so the melee guard leaves it alone. */
    private boolean shooting;

    private static final class State {
        int nextShotTick;
        int lastShotTick = -10_000;
        int streak;
        int reloadUntil = -1;
        int reloadSlot = -1;
        int lastEmptyNotice = -10_000;
        Location last;
        double speed;
    }

    public GunService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.settings = GunSettings.load(plugin.getConfig(), plugin.getLogger());
        this.items = new GunItems(settings);
    }

    public GunSettings settings() {
        return settings;
    }

    public GunItems items() {
        return items;
    }

    public void enable() {
        if (!settings.enabled) {
            return;
        }
        registerRecipes();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getPluginManager().registerEvents(new GunEnchants(items), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        Bukkit.getOnlinePlayers().forEach(p -> p.discoverRecipes(keys));
        Bukkit.getOnlinePlayers().forEach(this::sendConfig);
        plugin.getLogger().info("[gun] pistol " + settings.damage + " dmg / " + settings.cooldownTicks + "t, mag "
            + settings.magazine + ", reload " + settings.reloadTicks + "t, range " + settings.range);
    }

    // ---------------------------------------------------------------- recipes

    private NamespacedKey key(String name) {
        NamespacedKey key = new NamespacedKey(OreItems.NS, name);
        keys.add(key);
        return key;
    }

    private ShapedRecipe shaped(String name, ItemStack result, List<String> shape) {
        ShapedRecipe recipe = new ShapedRecipe(key(name), result);
        recipe.shape(shape.toArray(String[]::new));
        String all = String.join("", shape);
        Map<Character, RecipeChoice> legend = Map.of(
            'I', new RecipeChoice.MaterialChoice(Material.IRON_INGOT),
            'C', new RecipeChoice.MaterialChoice(Material.COPPER_INGOT),
            'K', new RecipeChoice.ExactChoice(items.part(1)),
            'M', new RecipeChoice.ExactChoice(items.cylinder(1)),
            'S', new RecipeChoice.MaterialChoice(Material.STICK),
            'A', new RecipeChoice.ExactChoice(OreItems.create("adamantite_fragment", 1)),
            'N', new RecipeChoice.MaterialChoice(Material.IRON_NUGGET),
            'F', new RecipeChoice.MaterialChoice(Material.FLINT_AND_STEEL),
            'W', new RecipeChoice.MaterialChoice(Tag.PLANKS));
        legend.forEach((c, choice) -> {
            if (all.indexOf(c) >= 0) {
                recipe.setIngredient(c, choice);
            }
        });
        return recipe;
    }

    private void registerRecipes() {
        for (ShapedRecipe recipe : List.of(shaped("pistol_part", items.part(1), settings.partShape),
            shaped("pistol_cylinder", items.cylinder(1), settings.cylinderShape),
            shaped("pistol", items.pistol(), settings.pistolShape))) {
            Bukkit.removeRecipe(recipe.getKey());
            Bukkit.addRecipe(recipe);
        }
        // one round per bullet: copper ingot + gunpowder + paper -> bullets (shapeless)
        ShapelessRecipe bullet = new ShapelessRecipe(key("bullet"), items.bullet(settings.bulletsPerCraft));
        bullet.addIngredient(Material.COPPER_INGOT);
        bullet.addIngredient(Material.GUNPOWDER);
        bullet.addIngredient(Material.PAPER);
        Bukkit.removeRecipe(bullet.getKey());
        Bukkit.addRecipe(bullet);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        player.discoverRecipes(keys);
        freshen(player.getInventory());
        // after the client mod has said hello
        Bukkit.getScheduler().runTaskLater(plugin, () -> sendConfig(player), 60L);
    }

    /** Pistols made before a damage or reload change keep the old numbers in their tooltip; write them again. */
    private void freshen(org.bukkit.inventory.Inventory inv) {
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (fresh(it)) {
                inv.setItem(i, it);
            }
        }
    }

    private boolean fresh(ItemStack it) {
        if (!GunItems.isPistol(it)) {
            return false;
        }
        var before = it.getData(io.papermc.paper.datacomponent.DataComponentTypes.LORE);
        items.refreshLore(it);
        return !java.util.Objects.equals(before, it.getData(io.papermc.paper.datacomponent.DataComponentTypes.LORE));
    }

    @EventHandler(ignoreCancelled = true)
    public void onOpenFreshen(org.bukkit.event.inventory.InventoryOpenEvent event) {
        freshen(event.getInventory());
        freshen(event.getPlayer().getInventory());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickupFreshen(org.bukkit.event.entity.EntityPickupItemEvent event) {
        ItemStack it = event.getItem().getItemStack();
        if (fresh(it)) {
            event.getItem().setItemStack(it);
        }
    }

    private void sendToClient(Player player, JsonObject msg) {
        if (player.isOnline() && plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit && kit.getMenuChannel() != null) {
            kit.getMenuChannel().sendRaw(player, msg);
        }
    }

    /** The numbers the client HUD needs to draw the crosshair, magazine and zoom like the server sees them. */
    private void sendConfig(Player player) {
        JsonObject msg = new JsonObject();
        msg.addProperty("t", "gunCfg");
        msg.addProperty("mag", settings.magazine);
        msg.addProperty("cooldown", settings.cooldownTicks);
        msg.addProperty("hip", settings.hipSpread);
        msg.addProperty("aim", settings.aimSpread);
        msg.addProperty("settle", settings.aimSettleTicks);
        msg.addProperty("move", settings.moveSpread);
        msg.addProperty("air", settings.airSpread);
        msg.addProperty("aimMove", settings.aimMoveSpread);
        msg.addProperty("moveAir", settings.moveAirSpread);
        msg.addProperty("glide", settings.glideSpread);
        msg.addProperty("perShot", settings.perShotSpread);
        msg.addProperty("perShotReset", settings.perShotResetTicks);
        msg.addProperty("zoom", settings.aimZoomPercent);
        sendToClient(player, msg);
    }

    private void sendReload(Player player, int ticks) {
        JsonObject msg = new JsonObject();
        msg.addProperty("t", "gunReload");
        msg.addProperty("ticks", ticks);
        sendToClient(player, msg);
    }

    // ---------------------------------------------------------------- input from the client mod

    /** {"t":"gun","a":"trigger","down":bool,"tap":bool} or {"t":"gun","a":"reload"}. */
    public void handle(Player player, JsonObject payload) {
        if (!settings.enabled || !payload.has("a")) {
            return;
        }
        switch (payload.get("a").getAsString()) {
            case "trigger" -> {
                boolean down = payload.has("down") && payload.get("down").getAsBoolean();
                boolean tap = payload.has("tap") && payload.get("tap").getAsBoolean();
                debug(player.getName() + " trigger down=" + down + " tap=" + tap + " t=" + Bukkit.getCurrentTick());
                if (down) {
                    triggerDown.add(player.getUniqueId());
                } else {
                    triggerDown.remove(player.getUniqueId());
                }
                // single shot: one click, one shot (holding does not keep firing)
                if (tap) {
                    tryFire(player, true);
                }
            }
            case "reload" -> startReload(player, true);
            default -> {
            }
        }
    }

    private void debug(String msg) {
        if (settings.debug) {
            plugin.getLogger().info("[gun] " + msg);
        }
    }

    private State state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), id -> new State());
    }

    private void tick() {
        int now = Bukkit.getCurrentTick();
        for (Player player : Bukkit.getOnlinePlayers()) {
            State st = states.get(player.getUniqueId());
            boolean holding = GunItems.isPistol(player.getInventory().getItemInMainHand());
            if (!holding && st == null) {
                continue;
            }
            st = state(player);
            Location here = player.getLocation();
            if (st.last != null && st.last.getWorld() == here.getWorld()) {
                double dx = here.getX() - st.last.getX();
                double dz = here.getZ() - st.last.getZ();
                st.speed = Math.sqrt(dx * dx + dz * dz);
            }
            st.last = here;
            if (st.reloadUntil >= 0 && now >= st.reloadUntil) {
                finishReload(player, st);
            }
        }
    }

    // ---------------------------------------------------------------- reload

    private int bulletsIn(PlayerInventory inv) {
        int n = 0;
        for (ItemStack s : inv.getStorageContents()) {
            if (GunItems.isBullet(s)) {
                n += s.getAmount();
            }
        }
        return n;
    }

    private void startReload(Player player, boolean tell) {
        PlayerInventory inv = player.getInventory();
        ItemStack gun = inv.getItemInMainHand();
        if (!GunItems.isPistol(gun)) {
            return;
        }
        State st = state(player);
        if (st.reloadUntil >= 0 || GunItems.loaded(gun) >= settings.magazine) {
            return;
        }
        if (bulletsIn(inv) <= 0) {
            if (tell) {
                noAmmo(player, st);
            }
            return;
        }
        int ticks = GunEnchants.reloadTicks(settings, gun);
        st.reloadSlot = inv.getHeldItemSlot();
        st.reloadUntil = Bukkit.getCurrentTick() + ticks;
        // the recording is 2 s with the closing click at about 1.3-1.5 s; a faster reload (Quick Charge) plays it faster
        // so the click still lands before the reload ends
        float speed = ticks >= 32 ? 1f : Math.min(2f, 32f / Math.max(1, ticks));
        player.getWorld().playSound(player.getLocation(), "pyundlekit:gun.reload", SoundCategory.PLAYERS, 1f, pitch() * speed);
        sendReload(player, ticks);
        if (ticks == 0) {
            finishReload(player, st);
        }
    }

    private void finishReload(Player player, State st) {
        stopReloadSound(player);
        int slot = st.reloadSlot;
        st.reloadUntil = -1;
        st.reloadSlot = -1;
        PlayerInventory inv = player.getInventory();
        if (slot != inv.getHeldItemSlot()) {
            return;
        }
        ItemStack gun = inv.getItem(slot);
        if (!GunItems.isPistol(gun)) {
            return;
        }
        int need = settings.magazine - Math.min(settings.magazine, GunItems.loaded(gun));
        int taken = 0;
        ItemStack[] storage = inv.getStorageContents();
        for (int i = 0; i < storage.length && taken < need; i++) {
            ItemStack s = storage[i];
            if (!GunItems.isBullet(s)) {
                continue;
            }
            int take = Math.min(need - taken, s.getAmount());
            s.setAmount(s.getAmount() - take);
            inv.setItem(i, s.getAmount() <= 0 ? null : s);
            taken += take;
        }
        if (taken <= 0) {
            return;
        }
        GunItems.setLoaded(gun, Math.min(settings.magazine, GunItems.loaded(gun)) + taken);
        inv.setItem(slot, gun);
    }

    /** Cuts the reload sound short (Quick Charge, a cancelled reload) for everyone who can hear it. */
    private static void stopReloadSound(Player player) {
        for (Player near : player.getWorld().getPlayers()) {
            if (near.getLocation().distanceSquared(player.getLocation()) <= 24 * 24) {
                near.stopSound("pyundlekit:gun.reload", SoundCategory.PLAYERS);
            }
        }
    }

    private static float pitch() {
        return 0.95f + java.util.concurrent.ThreadLocalRandom.current().nextFloat() * 0.1f;
    }

    private void cancelReload(Player player) {
        State st = states.get(player.getUniqueId());
        if (st != null && st.reloadUntil >= 0) {
            stopReloadSound(player);
            sendReload(player, 0);
            st.reloadUntil = -1;
            st.reloadSlot = -1;
        }
    }

    private void noAmmo(Player player, State st) {
        int now = Bukkit.getCurrentTick();
        if (now - st.lastEmptyNotice < 20) {
            return;
        }
        st.lastEmptyNotice = now;
        player.sendActionBar(Component.text("구리 탄환이 없습니다", NamedTextColor.RED));
        player.playSound(player.getLocation(), Sound.BLOCK_DISPENSER_FAIL, SoundCategory.PLAYERS, 0.6f, 1.6f);
    }

    // ---------------------------------------------------------------- firing

    /** Current spread (cone half-angle, degrees) for this player, as the server sees them. */
    public double spread(Player player) {
        State st = state(player);
        int now = Bukkit.getCurrentTick();
        boolean aiming = aiming(player);
        boolean moving = st.speed > 0.06;
        boolean air = !((Entity) player).isOnGround() && !player.isInsideVehicle();
        double base;
        if (player.isGliding()) {
            // elytra flight: allowed like a bow, but wild; aiming does not help (#35 decision 2026-12-20)
            base = settings.glideSpread;
        } else if (air) {
            base = moving ? settings.moveAirSpread : settings.airSpread;
        } else {
            double hip = moving ? settings.moveSpread : settings.hipSpread;
            base = hip;
            if (aiming) {
                double t = settings.aimSettleTicks <= 0 ? 1 : Math.min(1, player.getActiveItemUsedTime() / (double) settings.aimSettleTicks);
                base = hip + ((moving ? settings.aimMoveSpread : settings.aimSpread) - hip) * t;
            }
        }
        if (now - st.lastShotTick <= settings.perShotResetTicks) {
            base += settings.perShotSpread * st.streak;
        }
        if (player.hasPotionEffect(PotionEffectType.BLINDNESS) || player.hasPotionEffect(PotionEffectType.DARKNESS)) {
            base *= 2;
        }
        return Math.max(0, base);
    }

    public boolean aiming(Player player) {
        return player.hasActiveItem() && player.getActiveItemHand() == EquipmentSlot.HAND && GunItems.isPistol(player.getActiveItem());
    }

    private void tryFire(Player player, boolean fromClick) {
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        PlayerInventory inv = player.getInventory();
        ItemStack gun = inv.getItemInMainHand();
        if (!GunItems.isPistol(gun)) {
            return;
        }
        State st = state(player);
        int now = Bukkit.getCurrentTick();
        if (st.reloadUntil >= 0 || now < st.nextShotTick) {
            if (fromClick) {
                debug(player.getName() + " not ready: reload=" + st.reloadUntil + " next=" + st.nextShotTick + " now=" + now);
            }
            return;
        }
        if (player.isBlocking() || eyeInBlock(player)) {
            debug(player.getName() + " blocked: blocking/eye in block");
            return;
        }
        int loaded = Math.min(settings.magazine, GunItems.loaded(gun));
        if (loaded <= 0) {
            if (bulletsIn(inv) > 0) {
                startReload(player, false);
            } else if (fromClick) {
                noAmmo(player, st);
            }
            return;
        }
        double spread = spread(player);
        ItemStack fired = gun.clone();
        GunItems.setLoaded(gun, loaded - 1);
        inv.setItemInMainHand(gun);
        player.damageItemStack(EquipmentSlot.HAND, 1);

        st.streak = now - st.lastShotTick <= settings.perShotResetTicks ? st.streak + 1 : 1;
        st.lastShotTick = now;
        st.nextShotTick = now + settings.cooldownTicks;
        protectedUntil.remove(player.getUniqueId());

        shoot(player, spread, fired);
        if (loaded - 1 <= 0 && bulletsIn(inv) > 0) {
            // empty: start reloading right away, like holding R
            Bukkit.getScheduler().runTaskLater(plugin, () -> startReload(player, false), Math.max(1, settings.cooldownTicks / 2));
        }
    }

    private static boolean eyeInBlock(Player player) {
        Block block = player.getEyeLocation().getBlock();
        return block.getType().isOccluding();
    }

    static Vector cone(Vector dir, double degrees) {
        if (degrees <= 0) {
            return dir.clone();
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double theta = Math.toRadians(degrees) * Math.sqrt(r.nextDouble());
        double phi = r.nextDouble() * Math.PI * 2;
        Vector d = dir.clone().normalize();
        Vector a = Math.abs(d.getY()) < 0.99 ? new Vector(0, 1, 0) : new Vector(1, 0, 0);
        Vector u = d.getCrossProduct(a).normalize();
        Vector v = d.getCrossProduct(u).normalize();
        return d.multiply(Math.cos(theta))
            .add(u.multiply(Math.sin(theta) * Math.cos(phi)))
            .add(v.multiply(Math.sin(theta) * Math.sin(phi)))
            .normalize();
    }

    /** Shootable: takes the shot. Skipped ones (villagers, pets, named mobs, made golems) let it pass behind them. */
    /** What one shot meets: living targets in order (Piercing lets it go on), where each was hit, where it stopped. */
    record Trace(List<LivingEntity> targets, List<Vector> hitAt, Vector end, RayTraceResult last) {
    }

    Trace trace(World world, Location eye, Vector dir, double range, int pierce, Player player) {
        List<LivingEntity> targets = new ArrayList<>();
        List<Vector> hitAt = new ArrayList<>();
        Set<Entity> passed = new HashSet<>();
        Location from = eye.clone();
        double left = range;
        RayTraceResult hit;
        Vector end;
        while (true) {
            hit = world.rayTrace(from, dir, left, FluidCollisionMode.NEVER, true, 0.2,
                e -> !passed.contains(e) && !BossHitBoxes.isBody(e) && stops(player, e));
            // boss bodies are tiny husks under big models: test the model box instead (#36)
            double reach = hit == null ? left : hit.getHitPosition().distance(from.toVector());
            BossHitBoxes.Hit boss = BossHitBoxes.trace(world, from.toVector(), dir, reach, passed::contains);
            if (boss != null) {
                hit = new RayTraceResult(boss.at(), boss.body(), null);
            }
            if (hit == null) {
                end = from.toVector().add(dir.clone().multiply(left));
                break;
            }
            end = hit.getHitPosition();
            if (!(hit.getHitEntity() instanceof LivingEntity target) || target instanceof ArmorStand) {
                break;
            }
            targets.add(target);
            hitAt.add(end.clone());
            passed.add(target);
            if (targets.size() >= pierce) {
                break;
            }
            left -= end.distance(from.toVector());
            from = end.toLocation(world);
            if (left <= 0) {
                break;
            }
        }

        return new Trace(targets, hitAt, end, hit);
    }

    private boolean stops(Player shooter, Entity e) {
        if (e == shooter || e.isDead()) {
            return false;
        }
        if (e instanceof Player p) {
            return p.getGameMode() != GameMode.SPECTATOR;
        }
        if (e instanceof ArmorStand stand && stand.isInvisible()) {
            return false; // model hit boxes (BetterModel) and floating labels: the shot passes through
        }
        if (e instanceof ArmorStand || e instanceof Hanging || e instanceof Vehicle) {
            return true; // blocks the shot, takes nothing
        }
        if (!(e instanceof LivingEntity)) {
            return false;
        }
        return !skipped(e);
    }

    private static boolean skipped(Entity e) {
        if (e instanceof AbstractVillager || e instanceof Allay || e instanceof Snowman) {
            return true;
        }
        if (e instanceof Tameable t && t.isTamed()) {
            return true;
        }
        if (e instanceof IronGolem g && g.isPlayerCreated()) {
            return true;
        }
        return e.customName() != null && !(e instanceof Boss);
    }

    private void shoot(Player player, double spread, ItemStack gun) {
        World world = player.getWorld();
        Location eye = player.getEyeLocation();
        Vector dir = cone(eye.getDirection(), spread);
        double range = eye.getBlock().isLiquid() ? settings.underwaterRange : settings.range;
        // Piercing: the shot goes on through one more living target per level; blocks, armor stands, frames stop it
        int pierce = 1 + GunEnchants.level(gun, Enchantment.PIERCING);
        Trace tr = trace(world, eye, dir, range, pierce, player);
        List<LivingEntity> targets = tr.targets();
        List<Vector> hitAt = tr.hitAt();
        Vector end = tr.end();
        RayTraceResult hit = tr.last();
        RayTraceResult last = hit;
        debug(String.format("%s shot yaw=%.1f pitch=%.1f spread=%.2f aiming=%s hit=%s", player.getName(), eye.getYaw(), eye.getPitch(), spread, aiming(player),
            targets.isEmpty() ? (last == null ? "none" : last.getHitBlock() != null ? "block " + last.getHitBlock().getType() : String.valueOf(last.getHitEntity().getType()))
                : targets.stream().map(t -> t.getType() + "@" + t.getLocation().toVector()).toList().toString()));
        effects(player, eye, dir, end, last);
        world.sendGameEvent(player, GameEvent.PROJECTILE_SHOOT, eye.toVector());

        boolean hitAny = false;
        boolean killed = false;
        for (int i = 0; i < targets.size(); i++) {
            LivingEntity target = targets.get(i);
            if (damage(player, target, dir, gun, !BossHitBoxes.isBody(target) && headshot(target, hitAt.get(i)))) {
                hitAny = true;
                killed |= target.isDead() || target.getHealth() <= 0;
            }
        }
        if (hitAny) {
            // the client mod shows a white X on the crosshair (red when it killed)
            JsonObject msg = new JsonObject();
            msg.addProperty("t", "gunHit");
            msg.addProperty("kill", killed);
            sendToClient(player, msg);
        }
    }

    /** One target's share of a shot: Power raises the damage, Flame sets it on fire, Punch pushes it back. */
    private boolean damage(Player player, LivingEntity target, Vector dir, ItemStack gun, boolean head) {
        double amount = GunEnchants.damage(settings, gun);
        if (head) {
            amount *= settings.headshotMultiplier;
        }
        if (target instanceof Player victim) {
            Integer until = protectedUntil.get(victim.getUniqueId());
            if (until != null && Bukkit.getCurrentTick() < until) {
                return false;
            }
            amount *= settings.pvpMultiplier;
        }
        // vanilla bosses and ours (#49.4: the same boss tag as the astrite bonus and the achievements)
        if (target instanceof Boss || target.getScoreboardTags().contains(dev.shyunku.pyundlekit.ore.OreEffects.BOSS_TAG)) {
            amount *= settings.bossMultiplier;
        }
        if (target instanceof Wither wither && wither.getHealth() <= maxHealth(wither) / 2) {
            return false; // armored wither shrugs off shots, like arrows
        }
        if (amount <= 0) {
            return false;
        }
        shooting = true;
        try {
            target.damage(amount, DamageSource.builder(SHOT).withCausingEntity(player).withDirectEntity(player).build());
        } finally {
            shooting = false;
        }
        if (target.isDead()) {
            return true;
        }
        if (GunEnchants.level(gun, Enchantment.FLAME) > 0 && !(target instanceof org.bukkit.entity.Enderman)) {
            target.setFireTicks(Math.max(target.getFireTicks(), settings.flameTicks));
        }
        int punch = GunEnchants.level(gun, Enchantment.PUNCH);
        if (punch > 0) {
            var resist = target.getAttribute(org.bukkit.attribute.Attribute.KNOCKBACK_RESISTANCE);
            double scale = punch * settings.punchPerLevel * Math.max(0, 1 - (resist == null ? 0 : resist.getValue()));
            Vector flat = dir.clone().setY(0);
            if (scale > 0 && flat.lengthSquared() > 1e-6) {
                flat.normalize().multiply(scale);
                target.setVelocity(target.getVelocity().add(new Vector(flat.getX(), 0.1, flat.getZ())));
            }
        }
        return true;
    }

    /** The shot landed on the head: from the eyes up to the top of the hitbox (half a block below the eyes at most). */
    private static boolean headshot(LivingEntity target, Vector at) {
        double eyeY = target.getEyeLocation().getY();
        double top = target.getBoundingBox().getMaxY();
        double below = Math.min(0.5, Math.max(0.15, (top - eyeY) * 2));
        return at.getY() >= eyeY - below;
    }

    private static double maxHealth(LivingEntity e) {
        var attr = e.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        return attr == null ? 20 : attr.getValue();
    }

    private void effects(Player player, Location eye, Vector dir, Vector end, RayTraceResult hit) {
        World world = player.getWorld();
        Vector right = dir.clone().getCrossProduct(new Vector(0, 1, 0));
        if (right.lengthSquared() > 1e-6) {
            right.normalize();
        }
        Location muzzle = eye.clone().add(dir.clone().multiply(0.8)).add(right.multiply(0.25)).add(0, -0.15, 0);
        world.spawnParticle(Particle.SMOKE, muzzle, 4, 0.03, 0.03, 0.03, 0.01);
        world.spawnParticle(Particle.SMALL_FLAME, muzzle, 1, 0, 0, 0, 0);
        double length = end.distance(muzzle.toVector());
        Vector step = end.clone().subtract(muzzle.toVector()).normalize().multiply(2);
        Location p = muzzle.clone();
        for (int i = 0; i < 24 && i * 2 < length; i++) {
            p.add(step);
            world.spawnParticle(Particle.CRIT, p, 1, 0, 0, 0, 0);
        }
        Location at = end.toLocation(world);
        if (hit != null && hit.getHitBlock() != null) {
            world.spawnParticle(Particle.BLOCK, at, 5, 0.05, 0.05, 0.05, 0, hit.getHitBlock().getBlockData());
        } else if (hit != null && hit.getHitEntity() != null) {
            world.spawnParticle(Particle.CRIT, at, 4, 0.1, 0.1, 0.1, 0.1);
        }
        float volume = (float) Math.max(1, settings.soundRange / 16);
        world.playSound(eye, "pyundlekit:gun.shot", SoundCategory.PLAYERS, volume, pitch());
    }

    // ---------------------------------------------------------------- guards

    private static boolean holdingPistol(Entity e) {
        return e instanceof Player p && GunItems.isPistol(p.getInventory().getItemInMainHand());
    }

    /** Left click fires instead: no melee hits with the pistol (also for a client without the mod). */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent event) {
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (!shooting && (cause == EntityDamageEvent.DamageCause.ENTITY_ATTACK || cause == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK)
            && holdingPistol(event.getDamager())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHangingHit(HangingBreakByEntityEvent event) {
        if (holdingPistol(event.getRemover())) {
            event.setCancelled(true);
        }
    }

    /** Left click does not mine while holding the pistol. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDig(BlockDamageEvent event) {
        if (GunItems.isPistol(event.getItemInHand())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (holdingPistol(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** A pistol in the off hand does nothing (no aiming, no firing). */
    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.OFF_HAND
            && (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK)
            && GunItems.isPistol(event.getItem())) {
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        }
    }

    @EventHandler
    public void onHeld(PlayerItemHeldEvent event) {
        cancelReload(event.getPlayer());
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        cancelReload(event.getPlayer());
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (GunItems.isPistol(event.getItemDrop().getItemStack())) {
            cancelReload(event.getPlayer());
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        cancelReload(event.getPlayer());
        triggerDown.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        protectedUntil.put(event.getPlayer().getUniqueId(), Bukkit.getCurrentTick() + settings.respawnProtectTicks);
    }

    /** Whoever hits someone first gives up their respawn protection. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        Entity d = event.getDamager();
        Entity source = d instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Entity s ? s : d;
        if (source instanceof Player p) {
            protectedUntil.remove(p.getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        triggerDown.remove(id);
        states.remove(id);
        protectedUntil.remove(id);
    }

    // ---------------------------------------------------------------- command

    /** /pyundle gun give <pistol|bullet|all> [개수] [플레이어] | info [플레이어] */
    public boolean command(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("/pyundle gun give <pistol|pistol_part|pistol_cylinder|bullet|all> [개수] [플레이어] | info [플레이어]", NamedTextColor.YELLOW));
            return true;
        }
        switch (args[1].toLowerCase()) {
            case "give" -> {
                String what = args.length >= 3 ? args[2].toLowerCase() : "all";
                int n = args.length >= 4 ? Integer.parseInt(args[3]) : 1;
                Player target = args.length >= 5 ? Bukkit.getPlayerExact(args[4]) : sender instanceof Player p ? p : null;
                if (target == null) {
                    sender.sendMessage(Component.text("대상 플레이어가 없습니다.", NamedTextColor.RED));
                    return true;
                }
                List<ItemStack> give = new ArrayList<>();
                if (what.equals(GunItems.PISTOL) || what.equals("all")) {
                    for (int i = 0; i < (what.equals("all") ? 1 : n); i++) {
                        give.add(items.pistol());
                    }
                }
                if (what.equals(GunItems.PART)) {
                    give.add(items.part(n));
                }
                if (what.equals(GunItems.CYLINDER)) {
                    give.add(items.cylinder(n));
                }
                if (what.equals(GunItems.BULLET) || what.equals("all")) {
                    give.add(items.bullet(what.equals("all") ? 64 : n));
                }
                if (give.isEmpty()) {
                    sender.sendMessage(Component.text("없는 아이템: " + what, NamedTextColor.RED));
                    return true;
                }
                target.getInventory().addItem(give.toArray(ItemStack[]::new)).values()
                    .forEach(left -> target.getWorld().dropItem(target.getLocation(), left));
                sender.sendMessage(Component.text(target.getName() + "에게 지급: " + what, NamedTextColor.GREEN));
            }
            case "info" -> {
                Player target = args.length >= 3 ? Bukkit.getPlayerExact(args[2]) : sender instanceof Player p ? p : null;
                if (target == null) {
                    sender.sendMessage(Component.text("대상 플레이어가 없습니다.", NamedTextColor.RED));
                    return true;
                }
                ItemStack gun = target.getInventory().getItemInMainHand();
                State st = state(target);
                sender.sendMessage(Component.text(String.format("gun %s loaded=%d bullets=%d aiming=%s spread=%.2f reloading=%s",
                    target.getName(), GunItems.loaded(gun), bulletsIn(target.getInventory()), aiming(target), spread(target),
                    st.reloadUntil >= 0), NamedTextColor.YELLOW));
            }
            case "trace" -> {
                // /pyundle gun trace <world> <x> <y> <z> <yaw> <pitch>: where a shot from that eye would land (no damage)
                if (args.length < 8) {
                    sender.sendMessage(Component.text("/pyundle gun trace <월드> <x> <y> <z> <yaw> <pitch>", NamedTextColor.YELLOW));
                    return true;
                }
                World world = Bukkit.getWorld(args[2]);
                if (world == null) {
                    sender.sendMessage(Component.text("없는 월드: " + args[2], NamedTextColor.RED));
                    return true;
                }
                Location eye = new Location(world, Double.parseDouble(args[3]), Double.parseDouble(args[4]), Double.parseDouble(args[5]),
                    Float.parseFloat(args[6]), Float.parseFloat(args[7]));
                Trace tr = trace(world, eye, eye.getDirection(), settings.range, 1, null);
                String what = !tr.targets().isEmpty() ? tr.targets().get(0).getType() + " " + tr.targets().get(0).getScoreboardTags()
                    : tr.last() == null ? "none" : tr.last().getHitBlock() != null ? "block " + tr.last().getHitBlock().getType()
                    : String.valueOf(tr.last().getHitEntity().getType());
                sender.sendMessage(Component.text(String.format("trace -> %s at %.2f %.2f %.2f", what, tr.end().getX(), tr.end().getY(), tr.end().getZ()),
                    NamedTextColor.YELLOW));
            }
            default -> sender.sendMessage(Component.text("/pyundle gun give | info | trace", NamedTextColor.YELLOW));
        }
        return true;
    }
}
