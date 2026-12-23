package dev.shyunku.pyundlekit.food;

import dev.shyunku.pyundlekit.ore.OreBlocks;
import dev.shyunku.pyundlekit.ore.OreItems;
import dev.shyunku.pyundlekit.thirst.ThirstService;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Lightable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;

/**
 * The cooking pot block (#44). It lives in a bottom petrified oak slab (never seen in survival) that the
 * client mod draws as a pot. Its inventory is a 27-slot chest view; the client mod draws it as the pot
 * screen (PotScreen), and these slot numbers must match it. Pots are kept in their chunk's data.
 */
public final class CookingPots implements Listener {
    public static final String TITLE = "조리 냄비";
    public static final int[] INGREDIENTS = {1, 2, 3};
    public static final int HEAT = 11;
    public static final int PROGRESS = 13;
    public static final int RESULT = 16;
    public static final int GAUGE = 19;
    public static final int WATER = 20;
    public static final int CONTAINER = 23;
    /** Used-up buckets and bottles come out here (take only). */
    public static final int EMPTIES = 24;
    private static final Set<Integer> FUNCTIONAL = Set.of(1, 2, 3, RESULT, WATER, CONTAINER, EMPTIES);
    private static final String KEY_PREFIX = "pot_";

    private final JavaPlugin plugin;
    private final FoodSettings settings;
    private final FoodItems items;
    private final ThirstService thirst;
    private final BlockData carrier = Bukkit.createBlockData("minecraft:petrified_oak_slab[type=bottom,waterlogged=false]");
    /** The same pot drawn with short legs reaching down onto a campfire below (a top petrified oak slab). */
    private final BlockData lifted = Bukkit.createBlockData("minecraft:petrified_oak_slab[type=top,waterlogged=false]");
    private final Map<String, Pot> pots = new HashMap<>();
    private long tick;
    /** Tick each player last placed a pot (or kept holding the button after), so placing does not open it. */
    private final Map<java.util.UUID, Long> justPlaced = new HashMap<>();

    public CookingPots(JavaPlugin plugin, FoodSettings settings, FoodItems items, ThirstService thirst, OreBlocks blocks) {
        this.plugin = plugin;
        this.settings = settings;
        this.items = items;
        this.thirst = thirst;
        // pickaxe block like a cauldron; this class drops the pot itself
        blocks.register(new OreBlocks.Spec(FoodItems.POT, carrier, 2f, 0, null, false));
        blocks.register(new OreBlocks.Spec(FoodItems.POT + "_lifted", lifted, 2f, 0, null, false));
    }

    // ---------------------------------------------------------------- pot state

    public final class Pot implements InventoryHolder {
        final World world;
        final int x;
        final int y;
        final int z;
        final Inventory inventory;
        int water;
        int progress;
        String cooking;
        int made;
        double xp;

        Pot(Block block) {
            this.world = block.getWorld();
            this.x = block.getX();
            this.y = block.getY();
            this.z = block.getZ();
            this.inventory = Bukkit.createInventory(this, 27, Component.text(TITLE));
            for (int i = 0; i < 27; i++) {
                if (!FUNCTIONAL.contains(i)) {
                    inventory.setItem(i, filler());
                }
            }
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        Block block() {
            return world.getBlockAt(x, y, z);
        }

        Location center() {
            return new Location(world, x + 0.5, y + 0.6, z + 0.5);
        }

        ItemStack slot(int i) {
            ItemStack s = inventory.getItem(i);
            return s == null || s.getType().isAir() ? null : s;
        }
    }

    private static String key(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private static NamespacedKey dataKey(int x, int y, int z) {
        return new NamespacedKey(OreItems.NS, KEY_PREFIX + (x & 15) + "_" + y + "_" + (z & 15));
    }

    public boolean isPot(Block block) {
        if (block.getType() != Material.PETRIFIED_OAK_SLAB) {
            return false;
        }
        BlockData data = block.getBlockData();
        return data.equals(carrier) || data.equals(lifted);
    }

    /** Legs over a campfire, flat on anything else. */
    private BlockData carrierFor(Block block) {
        Material below = block.getRelative(BlockFace.DOWN).getType();
        return below == Material.CAMPFIRE || below == Material.SOUL_CAMPFIRE ? lifted : carrier;
    }

    public Pot pot(Block block) {
        Pot pot = pots.get(key(block));
        if (pot == null && isPot(block)) {
            pot = new Pot(block);
            pots.put(key(block), pot);
        }
        return pot;
    }

    public void place(Block block) {
        block.setBlockData(carrierFor(block), false);
        pot(block);
    }

    public int loadedCount() {
        return pots.size();
    }

    // ---------------------------------------------------------------- saving

    private void save(Pot pot) {
        PersistentDataContainer chunk = pot.world.getChunkAt(pot.x >> 4, pot.z >> 4).getPersistentDataContainer();
        PersistentDataContainer data = chunk.getAdapterContext().newPersistentDataContainer();
        ItemStack[] stored = new ItemStack[FUNCTIONAL.size()];
        int i = 0;
        for (int slot : new int[] {1, 2, 3, RESULT, WATER, CONTAINER, EMPTIES}) {
            ItemStack s = pot.slot(slot);
            stored[i++] = s == null ? ItemStack.empty() : s;
        }
        data.set(new NamespacedKey(OreItems.NS, "items"), PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(stored));
        data.set(new NamespacedKey(OreItems.NS, "water"), PersistentDataType.INTEGER, pot.water);
        data.set(new NamespacedKey(OreItems.NS, "progress"), PersistentDataType.INTEGER, pot.progress);
        data.set(new NamespacedKey(OreItems.NS, "made"), PersistentDataType.INTEGER, pot.made);
        data.set(new NamespacedKey(OreItems.NS, "xp"), PersistentDataType.DOUBLE, pot.xp);
        chunk.set(dataKey(pot.x, pot.y, pot.z), PersistentDataType.TAG_CONTAINER, data);
    }

    private void load(Chunk chunk) {
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        for (NamespacedKey k : new ArrayList<>(pdc.getKeys())) {
            if (!k.getNamespace().equals(OreItems.NS) || !k.getKey().startsWith(KEY_PREFIX)) {
                continue;
            }
            String[] parts = k.getKey().substring(KEY_PREFIX.length()).split("_");
            if (parts.length != 3) {
                continue;
            }
            Block block = chunk.getBlock(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
            if (!isPot(block)) {
                pdc.remove(k);
                continue;
            }
            PersistentDataContainer data = pdc.get(k, PersistentDataType.TAG_CONTAINER);
            Pot pot = pot(block);
            if (data == null || pot == null) {
                continue;
            }
            byte[] bytes = data.get(new NamespacedKey(OreItems.NS, "items"), PersistentDataType.BYTE_ARRAY);
            if (bytes != null) {
                ItemStack[] stored = ItemStack.deserializeItemsFromBytes(bytes);
                int[] slots = {1, 2, 3, RESULT, WATER, CONTAINER, EMPTIES};
                for (int i = 0; i < slots.length && i < stored.length; i++) {
                    pot.inventory.setItem(slots[i], stored[i] == null || stored[i].getType().isAir() ? null : stored[i]);
                }
            }
            pot.water = data.getOrDefault(new NamespacedKey(OreItems.NS, "water"), PersistentDataType.INTEGER, 0);
            pot.progress = data.getOrDefault(new NamespacedKey(OreItems.NS, "progress"), PersistentDataType.INTEGER, 0);
            pot.made = data.getOrDefault(new NamespacedKey(OreItems.NS, "made"), PersistentDataType.INTEGER, 0);
            pot.xp = data.getOrDefault(new NamespacedKey(OreItems.NS, "xp"), PersistentDataType.DOUBLE, 0D);
        }
    }

    public void enable() {
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                load(chunk);
            }
        }
    }

    public void saveAll() {
        for (Pot pot : pots.values()) {
            if (pot.world.isChunkLoaded(pot.x >> 4, pot.z >> 4)) {
                save(pot);
            }
        }
    }

    public void shutdown() {
        for (Pot pot : pots.values()) {
            for (HumanEntity viewer : new ArrayList<>(pot.inventory.getViewers())) {
                viewer.closeInventory();
            }
        }
        saveAll();
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        load(event.getChunk());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        Chunk chunk = event.getChunk();
        pots.values().removeIf(pot -> {
            if (pot.world.equals(chunk.getWorld()) && pot.x >> 4 == chunk.getX() && pot.z >> 4 == chunk.getZ()) {
                for (HumanEntity viewer : new ArrayList<>(pot.inventory.getViewers())) {
                    viewer.closeInventory();
                }
                save(pot);
                return true;
            }
            return false;
        });
    }

    // ---------------------------------------------------------------- cooking

    public void tick() {
        tick++;
        boolean hopperTick = settings.hopper && tick % 8 == 0;
        for (Pot pot : new ArrayList<>(pots.values())) {
            if (!pot.world.isChunkLoaded(pot.x >> 4, pot.z >> 4)) {
                continue;
            }
            if (!isPot(pot.block())) {
                for (HumanEntity viewer : new ArrayList<>(pot.inventory.getViewers())) {
                    viewer.closeInventory();
                }
                pots.remove(key(pot.block()));
                continue;
            }
            if (tick % 10 == 0) {
                // like a vanilla container: the screen closes when its viewer walks away or is in another world
                Location c = pot.center();
                for (HumanEntity viewer : new ArrayList<>(pot.inventory.getViewers())) {
                    if (!viewer.getWorld().equals(pot.world) || viewer.getLocation().distanceSquared(c) > 64) {
                        viewer.closeInventory();
                    }
                }
                Block block = pot.block();
                BlockData want = carrierFor(block);
                if (!block.getBlockData().equals(want)) {
                    block.setBlockData(want, false);
                }
            }
            step(pot);
            if (hopperTick) {
                hoppers(pot);
            }
            if (!pot.inventory.getViewers().isEmpty() && tick % 2 == 0) {
                display(pot);
            }
        }
        if (tick % (20 * 60) == 0) {
            saveAll();
        }
    }

    public boolean hot(Pot pot) {
        Block below = pot.block().getRelative(BlockFace.DOWN);
        if (!settings.heat.contains(below.getType())) {
            return false;
        }
        return !(below.getBlockData() instanceof Lightable light) || light.isLit();
    }

    /** One tick of a pot: fill water from the water slot, then cook. */
    void step(Pot pot) {
        fillWater(pot);
        if (pot.slot(RESULT) == null) {
            pot.made = 0;
        }
        FoodSettings.Def recipe = pot.made >= settings.batch ? null : match(pot);
        if (recipe == null) {
            bakeStep(pot);
            return;
        }
        if (!recipe.id().equals(pot.cooking)) {
            pot.progress = 0;
            pot.cooking = recipe.id();
        }
        if (!hot(pot)) {
            return;
        }
        pot.progress++;
        if (tick % 40 == 0) {
            pot.world.spawnParticle(org.bukkit.Particle.BUBBLE_POP, pot.center().add(0, 0.1, 0), 3, 0.2, 0, 0.2, 0);
        }
        if (pot.progress >= Math.max(1, Math.round(recipe.seconds() * 20))) {
            cook(pot, recipe);
            pot.progress = 0;
        }
    }

    private static final String BAKE = "bake:";
    /** The first ingredient slot holding a raw item whose cooked form fits the result slot. */
    private int bakeSlot(Pot pot) {
        if (!settings.bake) {
            return -1;
        }
        for (int slot : INGREDIENTS) {
            ItemStack s = pot.slot(slot);
            if (s == null) {
                continue;
            }
            Material to = settings.bakes.get(s.getType());
            if (to != null && OreItems.id(s) == null && fits(pot, to)) {
                return slot;
            }
        }
        return -1;
    }

    private boolean fits(Pot pot, Material to) {
        ItemStack r = pot.slot(RESULT);
        return r == null || (r.isSimilar(new ItemStack(to)) && r.getAmount() < r.getMaxStackSize());
    }

    private void bakeStep(Pot pot) {
        int slot = bakeSlot(pot);
        if (slot < 0) {
            pot.progress = 0;
            pot.cooking = null;
            return;
        }
        String id = BAKE + pot.slot(slot).getType().name();
        if (!id.equals(pot.cooking)) {
            pot.progress = 0;
            pot.cooking = id;
        }
        if (!hot(pot)) {
            return;
        }
        pot.progress++;
        if (tick % 40 == 0) {
            pot.world.spawnParticle(org.bukkit.Particle.SMOKE, pot.center().add(0, 0.2, 0), 2, 0.15, 0, 0.15, 0);
        }
        if (pot.progress < Math.max(1, Math.round(settings.bakeSeconds * 20))) {
            return;
        }
        pot.progress = 0;
        ItemStack raw = pot.slot(slot);
        Material to = settings.bakes.get(raw.getType());
        double xp = settings.bakeXp.getOrDefault(raw.getType(), 0.0);
        raw.setAmount(raw.getAmount() - 1);
        pot.inventory.setItem(slot, raw.getAmount() <= 0 ? null : raw);
        ItemStack result = pot.slot(RESULT);
        if (result == null) {
            pot.inventory.setItem(RESULT, new ItemStack(to));
        } else {
            result.setAmount(result.getAmount() + 1);
            pot.inventory.setItem(RESULT, result);
        }
        pot.xp += xp;
        pot.world.playSound(pot.center(), Sound.BLOCK_SMOKER_SMOKE, SoundCategory.BLOCKS, 0.5f, 1.2f);
    }

    private void fillWater(Pot pot) {
        ItemStack in = pot.slot(WATER);
        if (in == null) {
            return;
        }
        if (in.getType() == Material.WATER_BUCKET && pot.water + settings.bucketUses <= settings.waterMax && fitsEmpties(pot, Material.BUCKET)) {
            pot.water += settings.bucketUses;
            takeOne(pot, WATER, in);
            addEmpty(pot, new ItemStack(Material.BUCKET));
            pot.world.playSound(pot.center(), Sound.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 0.6f, 1f);
        } else if (isWaterBottle(in) && pot.water + settings.bottleUses <= settings.waterMax && fitsEmpties(pot, Material.GLASS_BOTTLE)) {
            pot.water += settings.bottleUses;
            takeOne(pot, WATER, in);
            addEmpty(pot, new ItemStack(Material.GLASS_BOTTLE));
            pot.world.playSound(pot.center(), Sound.ITEM_BOTTLE_EMPTY, SoundCategory.BLOCKS, 0.6f, 1f);
        }
    }

    boolean isWaterBottle(ItemStack s) {
        return s != null && s.getType() == Material.POTION && (ThirstService.isPlainWater(s) || thirst.isBoiled(s));
    }

    boolean isWaterInput(ItemStack s) {
        return s != null && (s.getType() == Material.WATER_BUCKET || isWaterBottle(s));
    }

    boolean isContainerInput(ItemStack s) {
        return s != null && OreItems.id(s) == null
            && (s.getType() == Material.BOWL || s.getType() == Material.GLASS_BOTTLE || thirst.isBoiled(s));
    }

    /** The pot dish the slots make right now (ingredients, container, water and room for the result), or null. */
    public FoodSettings.Def match(Pot pot) {
        ItemStack[] ing = new ItemStack[INGREDIENTS.length];
        for (int i = 0; i < ing.length; i++) {
            ing[i] = pot.slot(INGREDIENTS[i]);
        }
        for (FoodSettings.Def def : settings.foods.values()) {
            if (def.where() != FoodSettings.Where.POT || assign(def, ing) == null) {
                continue;
            }
            if (def.water() && pot.water < 1) {
                continue;
            }
            if (!hasContainer(pot, def)) {
                continue;
            }
            ItemStack result = pot.slot(RESULT);
            if (result != null && (!result.isSimilar(items.create(def, 1)) || result.getAmount() + def.count() > result.getMaxStackSize())) {
                continue;
            }
            return def;
        }
        return null;
    }

    private boolean hasContainer(Pot pot, FoodSettings.Def def) {
        ItemStack c = pot.slot(CONTAINER);
        return switch (def.container()) {
            case NONE -> true;
            case BOWL -> c != null && c.getType() == Material.BOWL && OreItems.id(c) == null && c.getAmount() >= def.count();
            case BOTTLE -> c != null && c.getType() == Material.GLASS_BOTTLE && OreItems.id(c) == null && c.getAmount() >= def.count();
            case BOILED_WATER -> c != null && thirst.isBoiled(c) && c.getAmount() >= def.count();
        };
    }

    /**
     * What the ingredient slots take: anything some pot recipe uses (food or not: mushrooms, sugar, eggs ...) and the
     * raw items the pot bakes. Built from the config each time, so it follows recipe changes.
     */
    boolean isIngredientInput(ItemStack s) {
        if (s == null || s.getType().isAir()) {
            return false;
        }
        if (settings.bake && OreItems.id(s) == null && settings.bakes.containsKey(s.getType())) {
            return true;
        }
        for (FoodSettings.Def def : settings.foods.values()) {
            if (def.where() == FoodSettings.Where.POT) {
                for (FoodSettings.Ingredient ing : def.ingredients()) {
                    if (kindMatches(ing, s)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    boolean matches(FoodSettings.Ingredient ing, ItemStack s) {
        return s != null && s.getAmount() >= ing.count() && kindMatches(ing, s);
    }

    private boolean kindMatches(FoodSettings.Ingredient ing, ItemStack s) {
        if (ing.ourId() != null) {
            return ing.ourId().equals(OreItems.id(s));
        }
        if (OreItems.id(s) != null) {
            return false;
        }
        if (ing.boiledWater()) {
            return thirst.isBoiled(s);
        }
        return ing.materials().contains(s.getType()) && !thirst.isBoiled(s);
    }

    /** Which slot each ingredient takes (every filled slot used once), or null when they do not fit. */
    int[] assign(FoodSettings.Def def, ItemStack[] slots) {
        List<FoodSettings.Ingredient> need = def.ingredients();
        int filled = 0;
        for (ItemStack s : slots) {
            if (s != null) {
                filled++;
            }
        }
        if (filled != need.size()) {
            return null;
        }
        int[] pick = new int[need.size()];
        return search(need, slots, 0, new boolean[slots.length], pick) ? pick : null;
    }

    private boolean search(List<FoodSettings.Ingredient> need, ItemStack[] slots, int n, boolean[] used, int[] pick) {
        if (n == need.size()) {
            return true;
        }
        for (int i = 0; i < slots.length; i++) {
            if (!used[i] && matches(need.get(n), slots[i])) {
                used[i] = true;
                pick[n] = i;
                if (search(need, slots, n + 1, used, pick)) {
                    return true;
                }
                used[i] = false;
            }
        }
        return false;
    }

    private void cook(Pot pot, FoodSettings.Def def) {
        ItemStack[] ing = new ItemStack[INGREDIENTS.length];
        for (int i = 0; i < ing.length; i++) {
            ing[i] = pot.slot(INGREDIENTS[i]);
        }
        int[] pick = assign(def, ing);
        if (pick == null) {
            return;
        }
        List<ItemStack> leftovers = new ArrayList<>();
        for (int n = 0; n < pick.length; n++) {
            int slot = INGREDIENTS[pick[n]];
            ItemStack s = ing[pick[n]];
            Material remain = s.getType().getCraftingRemainingItem();
            int count = def.ingredients().get(n).count();
            s.setAmount(s.getAmount() - count);
            pot.inventory.setItem(slot, s.getAmount() <= 0 ? null : s);
            if (remain != null) {
                leftovers.add(new ItemStack(remain, count));
            }
        }
        if (def.container() != FoodSettings.Container.NONE) {
            ItemStack c = pot.slot(CONTAINER);
            c.setAmount(c.getAmount() - def.count());
            pot.inventory.setItem(CONTAINER, c.getAmount() <= 0 ? null : c);
        }
        if (def.water()) {
            pot.water--;
        }
        ItemStack result = pot.slot(RESULT);
        if (result == null) {
            pot.inventory.setItem(RESULT, items.create(def, def.count()));
        } else {
            result.setAmount(result.getAmount() + def.count());
            pot.inventory.setItem(RESULT, result);
        }
        leftovers.forEach(s -> addEmpty(pot, s));
        pot.made++;
        pot.xp += settings.potXp;
        pot.world.playSound(pot.center(), Sound.BLOCK_BREWING_STAND_BREW, SoundCategory.BLOCKS, 0.5f, 1.2f);
    }

    private static void takeOne(Pot pot, int slot, ItemStack in) {
        in.setAmount(in.getAmount() - 1);
        pot.inventory.setItem(slot, in.getAmount() <= 0 ? null : in);
    }

    private boolean fitsEmpties(Pot pot, Material type) {
        ItemStack e = pot.slot(EMPTIES);
        return e == null || (e.isSimilar(new ItemStack(type)) && e.getAmount() < e.getMaxStackSize());
    }

    /** Used-up buckets and bottles into the empties slot; popped out on top only if that is full of something else. */
    private void addEmpty(Pot pot, ItemStack stack) {
        ItemStack e = pot.slot(EMPTIES);
        if (e == null) {
            pot.inventory.setItem(EMPTIES, stack);
            return;
        }
        if (e.isSimilar(stack)) {
            int room = e.getMaxStackSize() - e.getAmount();
            int move = Math.min(room, stack.getAmount());
            e.setAmount(e.getAmount() + move);
            pot.inventory.setItem(EMPTIES, e);
            stack.setAmount(stack.getAmount() - move);
        }
        if (stack.getAmount() > 0) {
            pot.world.dropItem(pot.center().add(0, 0.5, 0), stack);
        }
    }

    private void releaseXp(Pot pot, Location at) {
        int whole = (int) Math.floor(pot.xp);
        if (ThreadLocalRandom.current().nextDouble() < pot.xp - whole) {
            whole++;
        }
        pot.xp = 0;
        final int amount = whole;
        if (amount > 0) {
            pot.world.spawn(at, ExperienceOrb.class, orb -> orb.setExperience(amount));
        }
    }

    // ---------------------------------------------------------------- the screen

    private static ItemStack filler() {
        ItemStack s = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        s.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        return s;
    }

    private void display(Pot pot) {
        FoodSettings.Def recipe = pot.cooking == null ? null : settings.foods.get(pot.cooking);
        Material baking = pot.cooking != null && pot.cooking.startsWith(BAKE) ? Material.matchMaterial(pot.cooking.substring(BAKE.length())) : null;
        boolean hot = hot(pot);
        double seconds = recipe != null ? recipe.seconds() : settings.bakeSeconds;
        float frac = recipe == null && baking == null ? 0f : Math.min(1f, pot.progress / (float) Math.max(1, Math.round(seconds * 20)));
        ItemStack heat = new ItemStack(hot ? Material.BLAZE_POWDER : Material.GRAY_DYE);
        heat.setData(DataComponentTypes.ITEM_NAME, Component.text(hot ? "열원 있음" : "열원 없음 (모닥불·불·마그마 블록 위에 놓기)"));
        set(pot, HEAT, heat);
        ItemStack progress = new ItemStack(Material.PAPER);
        Component what;
        if (recipe != null) {
            what = Component.text(recipe.name() + " " + Math.round(frac * 100) + "%");
        } else if (baking != null && settings.bakes.get(baking) != null) {
            what = Component.translatable(settings.bakes.get(baking).translationKey())
                .append(Component.text(" 굽는 중 " + Math.round(frac * 100) + "%"));
        } else {
            what = Component.text("만들 수 있는 요리 없음");
        }
        progress.setData(DataComponentTypes.ITEM_NAME, what);
        progress.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData()
            .addFloat(frac).addFloat(pot.water).addFloat(settings.waterMax).addFlag(hot).build());
        set(pot, PROGRESS, progress);
        ItemStack gauge = new ItemStack(pot.water > 0 ? Material.WATER_BUCKET : Material.BUCKET);
        gauge.setData(DataComponentTypes.ITEM_NAME, Component.text("남은 물 " + pot.water + "/" + settings.waterMax));
        gauge.setData(DataComponentTypes.LORE, io.papermc.paper.datacomponent.item.ItemLore.lore(List.of(
            Component.text("물 양동이 1개 = " + settings.bucketUses + "번, 물병 1개 = " + settings.bottleUses + "번", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false))));
        set(pot, GAUGE, gauge);
    }

    private static void set(Pot pot, int slot, ItemStack stack) {
        ItemStack old = pot.inventory.getItem(slot);
        if (old == null || !old.equals(stack)) {
            pot.inventory.setItem(slot, stack);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null || event.getHand() != EquipmentSlot.HAND) {
            if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getHand() == EquipmentSlot.OFF_HAND
                && event.getClickedBlock() != null && isPot(event.getClickedBlock()) && !event.getPlayer().isSneaking()) {
                event.setCancelled(true);
            }
            return;
        }
        Player player = event.getPlayer();
        Block clicked = event.getClickedBlock();
        ItemStack hand = event.getItem();
        if (isPot(clicked) && (!player.isSneaking() || hand == null || hand.getType().isAir())) {
            event.setCancelled(true);
            Long placedAt = justPlaced.get(player.getUniqueId());
            if (placedAt != null && tick - placedAt < 8) {
                justPlaced.put(player.getUniqueId(), tick); // still holding the button from placing it
                return;
            }
            Pot pot = pot(clicked);
            display(pot);
            player.openInventory(pot.inventory);
            return;
        }
        if (hand != null && items.isPot(hand)) {
            // like any block in hand: a chest, door or button is used first unless sneaking
            if (!player.isSneaking() && OreBlocks.usedFirst(clicked) && event.useInteractedBlock() != Event.Result.DENY) {
                event.setUseItemInHand(Event.Result.DENY);
                return;
            }
            if (!OreBlocks.canBuild(player)) {
                return;
            }
            event.setCancelled(true);
            placeFromHand(event, player, clicked, hand);
        }
    }

    private void placeFromHand(PlayerInteractEvent event, Player player, Block clicked, ItemStack hand) {
        Block target = clicked.isReplaceable() ? clicked : clicked.getRelative(event.getBlockFace());
        if (!target.isReplaceable() || target.getY() < target.getWorld().getMinHeight() || target.getY() >= target.getWorld().getMaxHeight()) {
            return;
        }
        for (Entity entity : target.getWorld().getNearbyEntities(BoundingBox.of(target))) {
            if (!(entity instanceof Item) && entity.isValid() && !entity.isDead() && !(entity instanceof Player p && p.getGameMode() == GameMode.SPECTATOR)) {
                return;
            }
        }
        BlockState before = target.getState();
        target.setBlockData(carrierFor(target), false);
        BlockPlaceEvent placeEvent = new BlockPlaceEvent(target, before, clicked, hand, player, true, EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(placeEvent);
        if (placeEvent.isCancelled() || !placeEvent.canBuild()) {
            before.update(true, false);
            return;
        }
        pot(target);
        justPlaced.put(player.getUniqueId(), tick);
        if (player.getGameMode() != GameMode.CREATIVE) {
            hand.setAmount(hand.getAmount() - 1);
        }
        player.swingHand(EquipmentSlot.HAND);
        target.getWorld().playSound(target.getLocation().add(0.5, 0.5, 0.5), Sound.BLOCK_METAL_PLACE, SoundCategory.BLOCKS, 1f, 0.9f);
    }

    /**
     * Everything works as in a vanilla container (clicks outside the window, drops, double-click collect, number
     * keys, creative clone and so on); only these are stopped: touching the hidden filler slots, putting anything
     * into the result or empties slot, and putting the wrong thing into the water or bowl slot. Shift-click from
     * the player's inventory is routed by hand, since vanilla would fill the first free chest slot.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Pot pot)) {
            return;
        }
        int raw = event.getRawSlot();
        InventoryAction action = event.getAction();
        if (action == InventoryAction.COLLECT_TO_CURSOR) {
            ItemStack r = pot.slot(RESULT);
            if (r != null && r.isSimilar(event.getCursor())) {
                Location at = event.getWhoClicked().getLocation();
                Bukkit.getScheduler().runTask(plugin, () -> releaseXp(pot, at));
            }
            return;
        }
        if (raw < 0) {
            return; // outside the window: vanilla drop
        }
        if (raw >= 27) {
            if (event.isShiftClick() && action == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                event.setCancelled(true);
                ItemStack moving = event.getCurrentItem();
                if (moving != null && !moving.getType().isAir()) {
                    ItemStack rest = route(pot, moving, true, true);
                    if (rest != null && rest.getAmount() == moving.getAmount()) {
                        rest = acrossInventory(event.getWhoClicked().getInventory(), event.getSlot(), rest);
                    }
                    event.setCurrentItem(rest);
                }
            }
            return;
        }
        if (!FUNCTIONAL.contains(raw)) {
            event.setCancelled(true);
            return;
        }
        ItemStack cursor = event.getCursor();
        boolean placing = cursor != null && !cursor.getType().isAir() && switch (action) {
            case PLACE_ALL, PLACE_ONE, PLACE_SOME, SWAP_WITH_CURSOR -> true;
            default -> false;
        };
        ItemStack hotbar = action == InventoryAction.HOTBAR_SWAP && event.getHotbarButton() >= 0
            ? event.getWhoClicked().getInventory().getItem(event.getHotbarButton()) : null;
        if (hotbar != null && !hotbar.getType().isAir()) {
            placing = true;
            cursor = hotbar;
        }
        if (action == InventoryAction.HOTBAR_SWAP && event.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND) {
            ItemStack off = event.getWhoClicked().getInventory().getItemInOffHand();
            if (!off.getType().isAir()) {
                placing = true;
                cursor = off;
            }
        }
        boolean ingredientSlot = raw == 1 || raw == 2 || raw == 3;
        if (placing && (raw == RESULT || raw == EMPTIES || (ingredientSlot && !isIngredientInput(cursor)) || (raw == WATER && !isWaterInput(cursor)) || (raw == CONTAINER && !isContainerInput(cursor)))) {
            event.setCancelled(true);
            return;
        }
        if (action == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            // like the furnace: main inventory from the top first, then the hotbar (a chest would go hotbar-last-first)
            event.setCancelled(true);
            ItemStack moving = event.getCurrentItem();
            if (moving == null || moving.getType().isAir()) {
                return;
            }
            ItemStack rest = intoPlayer(event.getWhoClicked().getInventory(), moving);
            pot.inventory.setItem(raw, rest);
            if (raw == RESULT && (rest == null || rest.getAmount() < moving.getAmount())) {
                Location at = event.getWhoClicked().getLocation();
                Bukkit.getScheduler().runTask(plugin, () -> releaseXp(pot, at));
            }
            return;
        }
        if (raw == RESULT && pot.slot(RESULT) != null) {
            Location at = event.getWhoClicked().getLocation();
            Bukkit.getScheduler().runTask(plugin, () -> releaseXp(pot, at));
        }
    }

    /** Furnace order for shift-click out: merge into main inventory then hotbar, then the first empty slot the same way. */
    private static ItemStack intoPlayer(org.bukkit.inventory.PlayerInventory inv, ItemStack moving) {
        int[] order = new int[36];
        for (int i = 0; i < 27; i++) {
            order[i] = 9 + i;
        }
        for (int i = 0; i < 9; i++) {
            order[27 + i] = i;
        }
        ItemStack rest = moving.clone();
        for (int i : order) {
            ItemStack s = inv.getItem(i);
            if (rest.getAmount() > 0 && s != null && s.isSimilar(rest) && s.getAmount() < s.getMaxStackSize()) {
                int n = Math.min(s.getMaxStackSize() - s.getAmount(), rest.getAmount());
                s.setAmount(s.getAmount() + n);
                rest.setAmount(rest.getAmount() - n);
            }
        }
        for (int i : order) {
            ItemStack s = inv.getItem(i);
            if (rest.getAmount() > 0 && (s == null || s.getType().isAir())) {
                inv.setItem(i, rest.clone());
                rest.setAmount(0);
            }
        }
        return rest.getAmount() <= 0 ? null : rest;
    }

    /** Vanilla shift-click when the container takes nothing: hotbar to main inventory and back. */
    private static ItemStack acrossInventory(org.bukkit.inventory.PlayerInventory inv, int from, ItemStack moving) {
        int start = from < 9 ? 9 : 0;
        int end = from < 9 ? 36 : 9;
        ItemStack rest = moving.clone();
        for (int pass = 0; pass < 2 && rest.getAmount() > 0; pass++) {
            for (int i = start; i < end && rest.getAmount() > 0; i++) {
                ItemStack s = inv.getItem(i);
                if (pass == 0 && s != null && s.isSimilar(rest) && s.getAmount() < s.getMaxStackSize()) {
                    int n = Math.min(s.getMaxStackSize() - s.getAmount(), rest.getAmount());
                    s.setAmount(s.getAmount() + n);
                    rest.setAmount(rest.getAmount() - n);
                } else if (pass == 1 && (s == null || s.getType().isAir())) {
                    inv.setItem(i, rest.clone());
                    rest.setAmount(0);
                }
            }
        }
        return rest.getAmount() <= 0 ? null : rest;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Pot)) {
            return;
        }
        ItemStack dragged = event.getOldCursor();
        for (int raw : event.getRawSlots()) {
            if (raw >= 27) {
                continue;
            }
            boolean ok = ((raw == 1 || raw == 2 || raw == 3) && isIngredientInput(dragged))
                || (raw == WATER && isWaterInput(dragged)) || (raw == CONTAINER && isContainerInput(dragged));
            if (!ok) {
                event.setCancelled(true);
                return;
            }
        }
    }

    /**
     * Shift-click and hoppers: water to the water slot, bowls and bottles to the container slot, the rest to the
     * ingredient slots (merging first). Returns what did not fit.
     */
    ItemStack route(Pot pot, ItemStack moving, boolean toIngredients, boolean toSide) {
        if (toSide && isWaterInput(moving)) {
            return into(pot, new int[] {WATER}, moving);
        }
        if (toSide && isContainerInput(moving)) {
            return into(pot, new int[] {CONTAINER}, moving);
        }
        if (toIngredients && isIngredientInput(moving)) {
            return into(pot, INGREDIENTS, moving);
        }
        return moving;
    }

    private ItemStack into(Pot pot, int[] slots, ItemStack moving) {
        ItemStack rest = moving.clone();
        for (int slot : slots) {
            ItemStack s = pot.slot(slot);
            if (s != null && s.isSimilar(rest) && s.getAmount() < s.getMaxStackSize()) {
                int n = Math.min(s.getMaxStackSize() - s.getAmount(), rest.getAmount());
                s.setAmount(s.getAmount() + n);
                pot.inventory.setItem(slot, s);
                rest.setAmount(rest.getAmount() - n);
                if (rest.getAmount() <= 0) {
                    return null;
                }
            }
        }
        for (int slot : slots) {
            if (pot.slot(slot) == null) {
                pot.inventory.setItem(slot, rest);
                return null;
            }
        }
        return rest;
    }

    // ---------------------------------------------------------------- hoppers

    private void hoppers(Pot pot) {
        Block block = pot.block();
        Block above = block.getRelative(BlockFace.UP);
        if (above.getType() == Material.HOPPER) {
            push(pot, above, true, false);
        }
        for (BlockFace face : new BlockFace[] {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            Block side = block.getRelative(face);
            if (side.getType() == Material.HOPPER && side.getBlockData() instanceof org.bukkit.block.data.type.Hopper h
                && h.getFacing() == face.getOppositeFace()) {
                push(pot, side, false, true);
            }
        }
        Block below = block.getRelative(BlockFace.DOWN);
        if (below.getType() == Material.HOPPER && below.getBlockData() instanceof org.bukkit.block.data.type.Hopper h && h.isEnabled()) {
            if (below.getState(false) instanceof org.bukkit.block.Hopper hopper) {
                pull(pot, hopper.getInventory());
            }
        } else if (pot.slot(RESULT) != null || pot.slot(EMPTIES) != null) {
            // a hopper minecart on the rail below, like under a furnace
            for (org.bukkit.entity.minecart.HopperMinecart cart : below.getWorld().getNearbyEntitiesByType(
                org.bukkit.entity.minecart.HopperMinecart.class, below.getLocation().add(0.5, 0.5, 0.5), 0.5)) {
                if (cart.isEnabled() && cart.getLocation().getBlock().equals(below)) {
                    pull(pot, cart.getInventory());
                }
            }
        }
    }

    private void push(Pot pot, Block hopperBlock, boolean ingredients, boolean side) {
        if (!(hopperBlock.getBlockData() instanceof org.bukkit.block.data.type.Hopper h) || !h.isEnabled()
            || (ingredients && h.getFacing() != BlockFace.DOWN)) {
            return;
        }
        if (!(hopperBlock.getState(false) instanceof org.bukkit.block.Hopper hopper)) {
            return;
        }
        Inventory from = hopper.getInventory();
        for (int i = 0; i < from.getSize(); i++) {
            ItemStack s = from.getItem(i);
            if (s == null || s.getType().isAir()) {
                continue;
            }
            ItemStack one = s.clone();
            one.setAmount(1);
            if (route(pot, one, ingredients, side) == null) {
                s.setAmount(s.getAmount() - 1);
                from.setItem(i, s.getAmount() <= 0 ? null : s);
                return;
            }
        }
    }

    private void pull(Pot pot, Inventory to) {
        int[] order = {RESULT, EMPTIES, WATER};
        for (int slot : order) {
            ItemStack s = pot.slot(slot);
            if (s == null || (slot == WATER && isWaterInput(s))) {
                continue;
            }
            ItemStack one = s.clone();
            one.setAmount(1);
            if (to.addItem(one).isEmpty()) {
                s.setAmount(s.getAmount() - 1);
                pot.inventory.setItem(slot, s.getAmount() <= 0 ? null : s);
                return;
            }
        }
    }

    // ---------------------------------------------------------------- the block

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!isPot(block)) {
            return;
        }
        Pot pot = pot(block);
        Location at = block.getLocation().add(0.5, 0.5, 0.5);
        for (HumanEntity viewer : new ArrayList<>(pot.inventory.getViewers())) {
            viewer.closeInventory();
        }
        for (int slot : FUNCTIONAL) {
            ItemStack s = pot.slot(slot);
            if (s != null) {
                block.getWorld().dropItemNaturally(at, s);
            }
        }
        releaseXp(pot, at);
        Player player = event.getPlayer();
        if (player.getGameMode() != GameMode.CREATIVE && OreItems.pickaxeTier(player.getInventory().getItemInMainHand()) >= 0) {
            block.getWorld().dropItemNaturally(at, items.pot(1));
        }
        pots.remove(key(block));
        block.getChunk().getPersistentDataContainer().remove(dataKey(block.getX(), block.getY(), block.getZ()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(this::isPot)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(this::isPot)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent event) {
        if (isPot(event.getBlockClicked()) || isPot(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        if (event.getItem().getType() == Material.WATER_BUCKET
            && event.getBlock().getBlockData() instanceof org.bukkit.block.data.Directional d
            && isPot(event.getBlock().getRelative(d.getFacing()))) {
            event.setCancelled(true);
        }
    }

    /** For the selftest: run ticks on one pot right away. */
    void runTicks(Pot pot, int n) {
        for (int i = 0; i < n; i++) {
            tick++;
            step(pot);
        }
    }
}
