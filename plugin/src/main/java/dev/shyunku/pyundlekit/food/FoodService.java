package dev.shyunku.pyundlekit.food;

import dev.shyunku.pyundlekit.ore.OreBlocks;
import dev.shyunku.pyundlekit.ore.OreItems;
import dev.shyunku.pyundlekit.thirst.ThirstService;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.CampfireRecipe;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.SmokingRecipe;
import org.bukkit.plugin.java.JavaPlugin;

/** The new foods and the cooking pot (#44): items, recipes, eating, and /pyundle food. */
public final class FoodService implements Listener {
    private final JavaPlugin plugin;
    private final ThirstService thirst;
    private final FoodSettings settings;
    private final FoodItems items;
    private final CookingPots pots;
    private final List<NamespacedKey> keys = new ArrayList<>();
    private java.util.function.BiConsumer<Player, String> onSick;

    public FoodService(JavaPlugin plugin, ThirstService thirst, OreBlocks blocks) {
        this.plugin = plugin;
        this.thirst = thirst;
        this.settings = FoodSettings.load(plugin.getConfig(), plugin.getLogger());
        this.items = new FoodItems(settings);
        this.pots = new CookingPots(plugin, settings, items, thirst, blocks);
    }

    public boolean enabled() {
        return settings.enabled;
    }

    /** Told who got sick from which of our foods (the achievements, #46). */
    public void onSick(java.util.function.BiConsumer<Player, String> listener) {
        this.onSick = listener;
    }

    public void enable() {
        if (!settings.enabled) {
            return;
        }
        registerRecipes();
        thirst.setCustomThirst(stack -> {
            FoodSettings.Def def = items.def(stack);
            return def == null ? null : def.thirst();
        });
        var pm = Bukkit.getPluginManager();
        pm.registerEvents(this, plugin);
        pm.registerEvents(pots, plugin);
        pots.enable();
        Bukkit.getScheduler().runTaskTimer(plugin, pots::tick, 1L, 1L);
        Bukkit.getOnlinePlayers().forEach(p -> p.discoverRecipes(keys));
        Bukkit.getOnlinePlayers().forEach(this::refresh);
        plugin.getLogger().info("[food] " + settings.foods.size() + " foods, " + keys.size() + " recipes");
    }

    public void shutdown() {
        if (settings.enabled) {
            pots.shutdown();
        }
    }

    // ---------------------------------------------------------------- recipes

    private NamespacedKey key(String name) {
        NamespacedKey key = new NamespacedKey(OreItems.NS, name);
        keys.add(key);
        return key;
    }

    private void add(Recipe recipe) {
        Bukkit.removeRecipe(((org.bukkit.Keyed) recipe).getKey());
        Bukkit.addRecipe(recipe);
    }

    private RecipeChoice choice(FoodSettings.Ingredient ing) {
        if (ing.ourId() != null) {
            return new RecipeChoice.ExactChoice(settings.foods.containsKey(ing.ourId()) ? items.create(ing.ourId(), 1) : OreItems.create(ing.ourId(), 1));
        }
        if (ing.boiledWater()) {
            return new RecipeChoice.ExactChoice(thirst.boiledWater(1));
        }
        return new RecipeChoice.MaterialChoice(new ArrayList<>(ing.materials()));
    }

    private void registerRecipes() {
        ShapedRecipe pot = new ShapedRecipe(key("cooking_pot"), items.pot(1));
        pot.shape(settings.potShape.toArray(String[]::new));
        String all = String.join("", settings.potShape);
        settings.potKey.forEach((c, m) -> {
            if (all.indexOf(c) >= 0) {
                pot.setIngredient(c, m);
            }
        });
        add(pot);
        for (FoodSettings.Def def : settings.foods.values()) {
            ItemStack out = items.create(def, def.count());
            switch (def.where()) {
                case CRAFT -> {
                    ShapelessRecipe r = new ShapelessRecipe(key(def.id()), out);
                    for (FoodSettings.Ingredient ing : def.ingredients()) {
                        for (int i = 0; i < ing.count(); i++) {
                            r.addIngredient(choice(ing));
                        }
                    }
                    add(r);
                }
                case SMOKER -> {
                    RecipeChoice in = choice(def.ingredients().get(0));
                    int ticks = (int) Math.max(1, Math.round(def.seconds() * 20));
                    // since 26.3 a smoker cooks at double speed, so its recipe holds the furnace time
                    add(new SmokingRecipe(key(def.id() + "_smoking"), out, in, def.xp(), ticks * 2));
                    add(new FurnaceRecipe(key(def.id() + "_smelting"), out, in, def.xp(), ticks * 2));
                    add(new CampfireRecipe(key(def.id() + "_campfire"), out, in, def.xp(), ticks * 6));
                }
                case POT -> {
                }
            }
        }
    }

    // ---------------------------------------------------------------- eating

    /** Food and boiled water made before the tooltip change still carry old lore lines; give them back as made now. */
    private org.bukkit.inventory.ItemStack fresh(org.bukkit.inventory.ItemStack s) {
        if (s == null || !s.hasData(io.papermc.paper.datacomponent.DataComponentTypes.LORE)) {
            return null;
        }
        FoodSettings.Def def = items.def(s);
        if (def != null) {
            return items.create(def, s.getAmount());
        }
        return thirst.isBoiled(s) ? thirst.boiledWater(s.getAmount()) : null;
    }

    private void refresh(org.bukkit.inventory.Inventory inv) {
        for (int i = 0; i < inv.getSize(); i++) {
            org.bukkit.inventory.ItemStack f = fresh(inv.getItem(i));
            if (f != null) {
                inv.setItem(i, f);
            }
        }
    }

    private void refresh(org.bukkit.entity.Player player) {
        refresh(player.getInventory());
    }

    @EventHandler(ignoreCancelled = true)
    public void onOpenOld(org.bukkit.event.inventory.InventoryOpenEvent event) {
        refresh(event.getInventory());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickupOld(org.bukkit.event.entity.EntityPickupItemEvent event) {
        org.bukkit.inventory.ItemStack f = fresh(event.getItem().getItemStack());
        if (f != null) {
            event.getItem().setItemStack(f);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        event.getPlayer().discoverRecipes(keys);
        refresh(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        FoodSettings.Def def = items.def(event.getItem());
        if (def == null) {
            return;
        }
        Player player = event.getPlayer();
        if (def.sick() > 0 && thirst.rollSick(player, def.sick()) && onSick != null) {
            onSick.accept(player, def.id());
        }
        if (def.thirstRelief() > 0 && thirst.getRelief(player) < def.thirstRelief()) {
            thirst.setRelief(player, def.thirstRelief());
        }
    }

    // ---------------------------------------------------------------- commands

    /** /pyundle food give <id|all|cooking_pot> [n] [player] | selftest */
    /** Food ids for /pyundle food give tab completion. */
    public FoodItems items() {
        return items;
    }

    public java.util.Collection<String> foodIds() {
        return settings.foods.keySet();
    }

    public boolean command(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("/pyundle food give <id|all> [개수] [플레이어] | selftest", NamedTextColor.YELLOW));
            return true;
        }
        switch (args[1].toLowerCase()) {
            case "give" -> {
                if (args.length < 3) {
                    sender.sendMessage(Component.text("아이템: cooking_pot, " + String.join(", ", settings.foods.keySet()) + ", all", NamedTextColor.YELLOW));
                    return true;
                }
                Player target = args.length >= 5 ? Bukkit.getPlayerExact(args[4]) : sender instanceof Player p ? p : null;
                if (target == null) {
                    sender.sendMessage(Component.text("대상 플레이어가 없습니다.", NamedTextColor.RED));
                    return true;
                }
                int n = args.length >= 4 ? Integer.parseInt(args[3]) : 1;
                List<ItemStack> give = new ArrayList<>();
                if (args[2].equalsIgnoreCase("all")) {
                    give.add(items.pot(1));
                    settings.foods.values().forEach(d -> give.add(items.create(d, n)));
                } else if (args[2].equalsIgnoreCase("boiled_water")) {
                    give.add(thirst.boiledWater(n));
                } else if (args[2].equalsIgnoreCase(FoodItems.POT)) {
                    give.add(items.pot(n));
                } else if (settings.foods.containsKey(args[2])) {
                    give.add(items.create(args[2], n));
                } else {
                    sender.sendMessage(Component.text("없는 아이템: " + args[2], NamedTextColor.RED));
                    return true;
                }
                give.forEach(s -> target.getInventory().addItem(s).values().forEach(rest -> target.getWorld().dropItem(target.getLocation(), rest)));
                sender.sendMessage(Component.text(target.getName() + "에게 " + args[2] + " " + n + "개를 줬습니다.", NamedTextColor.GREEN));
            }
            case "selftest" -> selftest(sender);
            default -> sender.sendMessage(Component.text("알 수 없는 명령입니다.", NamedTextColor.RED));
        }
        return true;
    }

    private void say(CommandSender sender, String text, boolean ok) {
        sender.sendMessage(Component.text("[food selftest] " + text, ok ? NamedTextColor.AQUA : NamedTextColor.RED));
    }

    private String name(ItemStack s) {
        if (s == null || s.getType().isAir()) {
            return "nothing";
        }
        String id = OreItems.id(s);
        return (id != null ? id : s.getType().getKey().getKey()) + " x" + s.getAmount();
    }

    private void selftest(CommandSender sender) {
        World world = Bukkit.getWorlds().get(0);
        say(sender, "foods " + settings.foods.size() + ", recipes " + keys.size() + ", missing "
            + keys.stream().filter(k -> Bukkit.getRecipe(k) == null).toList(), true);
        ItemStack B = new ItemStack(Material.BRICK);
        ItemStack C = new ItemStack(Material.CAULDRON);
        ItemStack I = new ItemStack(Material.IRON_INGOT);
        craft(sender, world, "cooking_pot", new ItemStack[] {null, null, null, B, C, B, null, I, null});
        craft(sender, world, "iced_water", new ItemStack[] {thirst.boiledWater(1), new ItemStack(Material.ICE), null, null, null, null, null, null, null});
        craft(sender, world, "iced_water from plain water (expect nothing)", new ItemStack[] {thirst.waterBottle(1), new ItemStack(Material.ICE), null, null, null, null, null, null, null});
        craft(sender, world, "cactus_juice", new ItemStack[] {new ItemStack(Material.GLASS_BOTTLE), new ItemStack(Material.CACTUS), new ItemStack(Material.CACTUS), null, null, null, null, null, null});
        craft(sender, world, "sandwich", new ItemStack[] {new ItemStack(Material.BREAD), new ItemStack(Material.COOKED_MUTTON), new ItemStack(Material.CARROT), null, null, null, null, null, null});
        if (settings.foods.containsKey("jerky")) {
            craft(sender, world, "field_ration", new ItemStack[] {new ItemStack(Material.GOLDEN_CARROT), items.create("jerky", 1), new ItemStack(Material.BREAD), null, null, null, null, null, null});
            var smoke = Bukkit.getRecipe(new NamespacedKey(OreItems.NS, "jerky_smoking"));
            say(sender, "jerky smoking -> " + (smoke == null ? "missing" : name(smoke.getResult())), smoke != null);
        }
        potTest(sender, world);
    }

    private void craft(CommandSender sender, World world, String what, ItemStack[] matrix) {
        ItemStack result;
        if (sender instanceof Player p) {
            result = Bukkit.craftItemResult(matrix, world, p).getResult();
        } else {
            Recipe recipe = Bukkit.getCraftingRecipe(matrix, world);
            result = recipe == null ? null : recipe.getResult();
            what += " (console)";
        }
        say(sender, what + " -> " + name(result), true);
    }

    /** Builds a pot over a campfire high above spawn, cooks a few dishes by running its ticks, then removes it. */
    private void potTest(CommandSender sender, World world) {
        Block base = world.getBlockAt(world.getSpawnLocation().getBlockX(), Math.min(world.getMaxHeight() - 3, 300), world.getSpawnLocation().getBlockZ());
        var oldBase = base.getBlockData();
        var oldPot = base.getRelative(0, 1, 0).getBlockData();
        base.setType(Material.CAMPFIRE, false);
        Block potBlock = base.getRelative(0, 1, 0);
        pots.place(potBlock);
        CookingPots.Pot pot = pots.pot(potBlock);
        try {
            say(sender, "hot over campfire: " + pots.hot(pot), pots.hot(pot));
            pot.inventory.setItem(CookingPots.WATER, new ItemStack(Material.WATER_BUCKET));
            pot.inventory.setItem(1, new ItemStack(Material.COOKED_BEEF, 3));
            pot.inventory.setItem(2, new ItemStack(Material.BAKED_POTATO, 3));
            pot.inventory.setItem(3, new ItemStack(Material.CARROT, 3));
            pot.inventory.setItem(CookingPots.CONTAINER, new ItemStack(Material.BOWL, 2));
            pots.runTicks(pot, 20 * 10 * 3 + 5);
            say(sender, "beef stew x3 needs 3 bowls, 2 given -> result " + name(pot.slot(CookingPots.RESULT))
                + ", water " + pot.water + ", water slot " + name(pot.slot(CookingPots.WATER)) + ", empties " + name(pot.slot(CookingPots.EMPTIES)) + ", beef left " + name(pot.slot(1)), true);
            for (int s : new int[] {1, 2, 3, CookingPots.RESULT, CookingPots.CONTAINER, CookingPots.EMPTIES}) {
                pot.inventory.setItem(s, null);
            }
            pot.inventory.setItem(1, new ItemStack(Material.MILK_BUCKET));
            pot.inventory.setItem(2, new ItemStack(Material.COCOA_BEANS));
            pot.inventory.setItem(3, new ItemStack(Material.SUGAR));
            pot.inventory.setItem(CookingPots.CONTAINER, new ItemStack(Material.GLASS_BOTTLE, 3));
            int water = pot.water;
            pots.runTicks(pot, 20 * 10 + 5);
            say(sender, "hot chocolate -> " + name(pot.slot(CookingPots.RESULT)) + ", milk slot " + name(pot.slot(1)) + ", empties " + name(pot.slot(CookingPots.EMPTIES))
                + ", water used " + (water - pot.water) + " (expect 0)", true);
            for (int s : new int[] {1, 2, 3, CookingPots.RESULT, CookingPots.CONTAINER, CookingPots.EMPTIES}) {
                pot.inventory.setItem(s, null);
            }
            pot.inventory.setItem(1, new ItemStack(Material.APPLE));
            pot.inventory.setItem(2, new ItemStack(Material.SWEET_BERRIES, 2));
            pot.inventory.setItem(CookingPots.CONTAINER, thirst.boiledWater(1));
            pots.runTicks(pot, 20 * 8 + 5);
            say(sender, "fruit juice -> " + name(pot.slot(CookingPots.RESULT)), true);
            pot.inventory.setItem(CookingPots.RESULT, null);
            base.setType(Material.STONE, false);
            pot.inventory.setItem(1, new ItemStack(Material.APPLE));
            pot.inventory.setItem(2, new ItemStack(Material.SWEET_BERRIES, 2));
            pot.inventory.setItem(CookingPots.CONTAINER, thirst.boiledWater(1));
            pots.runTicks(pot, 20 * 8 + 5);
            say(sender, "no heat -> " + name(pot.slot(CookingPots.RESULT)) + " (expect nothing)", pot.slot(CookingPots.RESULT) == null);
            say(sender, "pot xp stored " + pot.xp, true);
        } finally {
            for (int s = 0; s < 27; s++) {
                pot.inventory.setItem(s, null);
            }
            potBlock.setBlockData(oldPot, false);
            base.setBlockData(oldBase, false);
        }
    }
}
