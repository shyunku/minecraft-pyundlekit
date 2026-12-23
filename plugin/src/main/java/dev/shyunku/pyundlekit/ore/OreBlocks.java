package dev.shyunku.pyundlekit.ore;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;

/**
 * Our blocks live in vanilla block states that never occur on their own (a double petrified oak slab,
 * mushroom blocks with every face off). The client mod draws those states as our blocks. The server
 * gives them our hardness, mining tier, drops and blast behaviour.
 *
 * <p>A vanilla mushroom block turns a face off when the same block touches it and never turns it back on, so a
 * player can make one with every face off (#49 B1). For the three mushroom carriers the state is therefore not
 * enough: the position must also be in {@link OreRegistry}. A vanilla mushroom block that ends up with every face
 * off gets one face turned back on, so it does not look like ours either. Our blocks cannot be pushed by pistons.
 */
public final class OreBlocks implements Listener {
    /** One of our blocks. minTier is the pickaxe tier needed for drops; ore blocks break in explosions without drops. */
    public record Spec(String id, BlockData carrier, float hardness, int minTier, String drop, boolean ore) {
    }

    private static final NamespacedKey SPEED_KEY = new NamespacedKey(OreItems.NS, "custom_block_speed");
    /** The heart of a fallen meteor (#39): one to three templates, netherite pickaxe or better. */
    public static final String CORE = "meteor_core";
    private static final BlockData REFERENCE = Material.OBSIDIAN.createBlockData(); // a plain pickaxe block
    private static final Set<Material> MUSHROOMS = EnumSet.of(Material.MUSHROOM_STEM, Material.BROWN_MUSHROOM_BLOCK, Material.RED_MUSHROOM_BLOCK);
    private static final BlockFace[] FACES = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    private final Map<String, Spec> byId = new HashMap<>();
    private final Map<UUID, Double> applied = new HashMap<>();
    private int oreDropMin = 2;
    private int oreDropMax = 4;
    private Plugin plugin;
    private boolean legacyScan;
    private Set<String> legacyExclude = new HashSet<>();
    private java.util.function.Predicate<Block> locked = b -> false;
    private java.util.function.IntSupplier coreDrops = () -> 1;

    /** How many items an ore drops (uniform, inclusive); Fortune does not change it. */
    public void setOreDrops(int min, int max) {
        this.oreDropMin = Math.max(1, min);
        this.oreDropMax = Math.max(this.oreDropMin, max);
    }

    public OreBlocks() {
        String off = "[north=false,east=false,south=false,west=false,up=false,down=false]";
        add(new Spec("adamantite_ore", Bukkit.createBlockData("minecraft:petrified_oak_slab[type=double,waterlogged=false]"), 50f, 4, "adamantite_fragment", true));
        add(new Spec("astrite_block", Bukkit.createBlockData("minecraft:mushroom_stem" + off), 50f, 3, "astrite_block", false));
        add(new Spec("adamantite_block", Bukkit.createBlockData("minecraft:brown_mushroom_block" + off), 50f, 3, "adamantite_block", false));
        add(new Spec("meteor_block", Bukkit.createBlockData("minecraft:red_mushroom_block" + off), 12f, 4, "meteor_block", false));
        add(new Spec(CORE, Bukkit.createBlockData("minecraft:red_mushroom_block[north=true,east=false,south=false,west=false,up=false,down=true]"),
            50f, 4, "astrite_upgrade_smithing_template", false));
    }

    /** Blocks of ours that cannot be mined for now (a meteor that is still too hot, #39). */
    public void lock(java.util.function.Predicate<Block> locked) {
        this.locked = locked;
    }

    /** How many templates a meteor core gives. */
    public void coreDrops(java.util.function.IntSupplier drops) {
        this.coreDrops = drops;
    }

    /**
     * Is the meteor core still here? Puts its block state back if a neighbour changed it (a vanilla mushroom block
     * moved next to it turns one face off).
     */
    public boolean keepCore(Block block) {
        if (block.getType() != Material.RED_MUSHROOM_BLOCK || !OreRegistry.has(block)) {
            return false;
        }
        BlockData core = byId.get(CORE).carrier();
        if (!block.getBlockData().equals(core)) {
            block.setBlockData(core, false);
        }
        return true;
    }

    private void add(Spec spec) {
        byId.put(spec.id(), spec);
    }

    /** A block of another feature (the cooking pot, #44) that wants our hardness; drop null = that feature drops it. */
    public void register(Spec spec) {
        add(spec);
    }

    public Spec spec(String id) {
        return byId.get(id);
    }

    /**
     * Turns on the registry checks. legacyScan: blocks placed before the registry existed are found once per chunk
     * when the chunk loads (positions in exclude, "world x y z", are made vanilla instead).
     */
    public void enable(Plugin plugin, boolean legacyScan, Set<String> exclude) {
        this.plugin = plugin;
        this.legacyScan = legacyScan;
        this.legacyExclude = exclude;
        for (org.bukkit.World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                scanLegacy(chunk);
            }
        }
    }

    /** Which of our blocks this is, if any. */
    public Spec at(Block block) {
        Spec spec = carrierSpec(block);
        if (spec != null && MUSHROOMS.contains(spec.carrier().getMaterial()) && !OreRegistry.has(block)) {
            return null;
        }
        return spec;
    }

    /** The spec whose block state this block has, without asking the registry. */
    private Spec carrierSpec(Block block) {
        Material type = block.getType();
        if (type != Material.PETRIFIED_OAK_SLAB && !MUSHROOMS.contains(type)) {
            return null;
        }
        BlockData data = block.getBlockData();
        for (Spec spec : byId.values()) {
            if (spec.carrier().equals(data)) {
                return spec;
            }
        }
        return null;
    }

    public void place(Block block, String id) {
        Spec spec = byId.get(id);
        block.setBlockData(spec.carrier(), false);
        if (MUSHROOMS.contains(spec.carrier().getMaterial())) {
            OreRegistry.add(block);
        }
    }

    /** Admin: marks the block as ours if it has one of our mushroom states. Returns the spec id, or null. */
    public String mark(Block block) {
        Spec spec = carrierSpec(block);
        if (spec == null || !MUSHROOMS.contains(spec.carrier().getMaterial())) {
            return null;
        }
        OreRegistry.add(block);
        return spec.id();
    }

    /** Admin: forgets the block and turns one face on, so it is a plain vanilla mushroom block. */
    public boolean unmark(Block block) {
        boolean had = OreRegistry.has(block);
        OreRegistry.remove(block);
        fixVanilla(block);
        return had;
    }

    // ---------- vanilla mushroom blocks ----------

    /** A vanilla mushroom block with every face off (or the two faces of the meteor core) looks like ours; turn one more face on. */
    private void fixVanilla(Block block) {
        if (!MUSHROOMS.contains(block.getType()) || !(block.getBlockData() instanceof MultipleFacing facing)
            || !facing.getFaces().isEmpty() && !facing.equals(byId.get(CORE).carrier()) || OreRegistry.has(block)) {
            return;
        }
        BlockFace pick = BlockFace.UP;
        for (BlockFace face : FACES) {
            if (!facing.hasFace(face) && block.getRelative(face).getType() != block.getType()) {
                pick = face;
                break;
            }
        }
        facing.setFace(pick, true);
        block.setBlockData(facing, false);
    }

    /** Next tick (after vanilla has updated the neighbours' faces), fixes the block and its six neighbours. */
    private void fixAround(Block block) {
        if (plugin == null) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            fixVanilla(block);
            for (BlockFace face : FACES) {
                fixVanilla(block.getRelative(face));
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnyPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        Spec spec = carrierSpec(block);
        if ((spec == null || !MUSHROOMS.contains(spec.carrier().getMaterial())) && OreRegistry.has(block)) {
            OreRegistry.remove(block); // something else now stands where one of ours was
        }
        if (MUSHROOMS.contains(block.getType())) {
            fixAround(block);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        piston(event.getBlocks(), event.getDirection(), event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        piston(event.getBlocks(), event.getDirection(), event);
    }

    /** Our blocks do not move; moved vanilla mushroom blocks are checked where they land. */
    private void piston(List<Block> moved, BlockFace direction, org.bukkit.event.Cancellable event) {
        for (Block block : moved) {
            if (at(block) != null) {
                event.setCancelled(true);
                return;
            }
        }
        for (Block block : moved) {
            if (MUSHROOMS.contains(block.getType())) {
                fixAround(block.getRelative(direction));
                fixAround(block.getRelative(direction.getOppositeFace()));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGrow(StructureGrowEvent event) {
        for (BlockState state : event.getBlocks()) {
            if (MUSHROOMS.contains(state.getType())) {
                fixAround(state.getBlock());
            }
        }
    }

    /** Withers and other mobs do not break our blocks (they would drop the vanilla carrier). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent event) {
        if (at(event.getBlock()) != null) {
            event.setCancelled(true);
        }
    }

    // ---------- blocks placed before the registry ----------

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (event.isNewChunk()) {
            OreRegistry.markScanned(event.getChunk());
            return;
        }
        scanLegacy(event.getChunk());
    }

    /** Admin: scans this chunk again with a fresh exclusion list. Returns how many blocks were registered. */
    public int rescan(Chunk chunk, Set<String> exclude) {
        this.legacyExclude = exclude;
        return scan(chunk);
    }

    /** Once per chunk: registers our mushroom states found in it, except the excluded positions (fixed to vanilla). */
    private void scanLegacy(Chunk chunk) {
        if (!legacyScan || OreRegistry.scanned(chunk)) {
            return;
        }
        scan(chunk);
    }

    private int scan(Chunk chunk) {
        int found = 0;
        int excluded = 0;
        for (Spec spec : byId.values()) {
            if (!MUSHROOMS.contains(spec.carrier().getMaterial()) || spec.id().equals(CORE) || !chunk.contains(spec.carrier())) {
                continue; // there was no core before the registry, only vanilla blocks in that state
            }
            ChunkSnapshot snap = chunk.getChunkSnapshot(false, false, false);
            org.bukkit.World world = chunk.getWorld();
            for (int y = world.getMinHeight(); y < world.getMaxHeight(); y++) {
                if (snap.isSectionEmpty((y - world.getMinHeight()) >> 4)) {
                    y |= 15;
                    continue;
                }
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        if (snap.getBlockType(x, y, z) != spec.carrier().getMaterial() || !snap.getBlockData(x, y, z).equals(spec.carrier())) {
                            continue;
                        }
                        Block block = chunk.getBlock(x, y, z);
                        if (legacyExclude.contains(world.getName() + " " + block.getX() + " " + block.getY() + " " + block.getZ())) {
                            fixVanilla(block);
                            excluded++;
                        } else {
                            OreRegistry.add(block);
                            found++;
                        }
                    }
                }
            }
        }
        OreRegistry.markScanned(chunk);
        if ((found > 0 || excluded > 0) && plugin != null) {
            plugin.getLogger().info("ore registry: a chunk of " + chunk.getWorld().getName() + " registered " + found + " old block(s), made " + excluded + " excluded block(s) vanilla");
        }
        return found;
    }

    // ---------- mining speed ----------

    /** Runs every tick: while a player looks at one of our blocks, scale their break speed to our hardness. */
    public void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            double mult = 1;
            if (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE) {
                AttributeInstance reach = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
                Block target = player.getTargetBlockExact((int) Math.ceil(reach == null ? 4.5 : reach.getValue()));
                Spec spec = target == null ? null : at(target);
                if (spec != null) {
                    mult = refusal(player, target, spec) != null ? 0 : multiplier(player, spec);
                }
            }
            apply(player, mult);
        }
    }

    double multiplier(Player player, Spec spec) {
        ItemStack item = player.getInventory().getItemInMainHand();
        AttributeInstance effAttr = player.getAttribute(Attribute.MINING_EFFICIENCY);
        double eff = effAttr == null ? 0 : effAttr.getValue();
        boolean ok = OreItems.pickaxeTier(item) >= spec.minTier();
        double want = withEfficiency(REFERENCE.getDestroySpeed(item, false), eff) / spec.hardness() / (ok ? 30 : 100);
        BlockData carrier = spec.carrier();
        double carrierHardness = carrier.getMaterial().getHardness();
        double have = withEfficiency(carrier.getDestroySpeed(item, false), eff) / carrierHardness / (carrier.isPreferredTool(item) ? 30 : 100);
        return have <= 0 ? 1 : want / have;
    }

    private static double withEfficiency(float speed, double eff) {
        return speed > 1 ? speed + eff : speed;
    }

    private void apply(Player player, double mult) {
        Double last = applied.get(player.getUniqueId());
        if (last != null && Math.abs(last - mult) < 1e-9) {
            return;
        }
        AttributeInstance attr = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (attr == null) {
            return;
        }
        attr.removeModifier(SPEED_KEY);
        if (Math.abs(mult - 1) > 1e-9) {
            attr.addTransientModifier(new AttributeModifier(SPEED_KEY, mult - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            applied.put(player.getUniqueId(), mult);
        } else {
            applied.remove(player.getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        AttributeInstance attr = event.getPlayer().getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (attr != null) {
            attr.removeModifier(SPEED_KEY);
        }
        applied.remove(event.getPlayer().getUniqueId());
    }

    // ---------- breaking ----------

    /** Why this player cannot mine this block now, or null. A core is never lost to a wrong tool. */
    private String refusal(Player player, Block block, Spec spec) {
        return locked.test(block) ? "아직 너무 뜨거워서 캘 수 없습니다"
            : spec.id().equals(CORE) && OreItems.pickaxeTier(player.getInventory().getItemInMainHand()) < spec.minTier()
                ? "네더라이트 곡괭이 이상으로만 캘 수 있습니다" : null;
    }

    private static void tell(Player player, String text) {
        player.sendActionBar(net.kyori.adventure.text.Component.text(text, net.kyori.adventure.text.format.NamedTextColor.RED));
    }

    /** Says so at the first hit: a refused block has no mining speed, so it would never come to the break. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(BlockDamageEvent event) {
        Spec spec = at(event.getBlock());
        String no = spec == null || event.getPlayer().getGameMode() == GameMode.CREATIVE ? null : refusal(event.getPlayer(), event.getBlock(), spec);
        if (no != null) {
            tell(event.getPlayer(), no);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Spec spec = at(event.getBlock());
        if (spec == null) {
            return;
        }
        Player player = event.getPlayer();
        if (player.getGameMode() != GameMode.CREATIVE) {
            String no = refusal(player, event.getBlock(), spec);
            if (no != null) {
                event.setCancelled(true);
                tell(player, no);
                return;
            }
        }
        event.setDropItems(false);
        event.setExpToDrop(0);
        if (player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        if (spec.drop() != null && OreItems.pickaxeTier(player.getInventory().getItemInMainHand()) >= spec.minTier()) {
            Block block = event.getBlock();
            block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), OreItems.create(spec.drop(), spec.ore()
                ? java.util.concurrent.ThreadLocalRandom.current().nextInt(oreDropMin, oreDropMax + 1) : spec.id().equals(CORE) ? coreDrops.getAsInt() : 1));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreakDone(BlockBreakEvent event) {
        OreRegistry.remove(event.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        explode(event.blockList());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        explode(event.blockList());
    }

    /** Ores break without drops; our metal blocks resist explosions like netherite blocks. */
    private void explode(List<Block> blocks) {
        for (Iterator<Block> it = blocks.iterator(); it.hasNext(); ) {
            Block block = it.next();
            Spec spec = at(block);
            if (spec == null) {
                continue;
            }
            it.remove();
            if (spec.ore()) {
                block.setType(Material.AIR, false);
            }
        }
    }

    // ---------- placing ----------

    /** Interactable for Bukkit, but a click with a plain block in hand does nothing to them, so vanilla places the block. */
    private static final Set<Material> PLACED_AGAINST = EnumSet.of(Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.COMPOSTER,
        Material.PUMPKIN, Material.TNT, Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE, Material.IRON_DOOR, Material.IRON_TRAPDOOR);

    static {
        for (org.bukkit.Tag<Material> tag : List.of(org.bukkit.Tag.FENCES, org.bukkit.Tag.CAULDRONS, org.bukkit.Tag.CANDLES, org.bukkit.Tag.BEEHIVES)) {
            PLACED_AGAINST.addAll(tag.getValues());
        }
    }

    /** Does a click on this block use it (open, press ...) before the block in hand is placed? */
    public static boolean usedFirst(Block clicked) {
        return clicked.getType().isInteractable() && !PLACED_AGAINST.contains(clicked.getType());
    }

    /** Adventure and spectator players place nothing, as in vanilla. */
    public static boolean canBuild(Player player) {
        return player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.CREATIVE;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null || event.getHand() == null) {
            return;
        }
        ItemStack item = event.getItem();
        OreItems.Def def = OreItems.def(item);
        if (def == null || def.kind() != OreItems.Kind.BLOCK || !byId.containsKey(def.id())) {
            return;
        }
        Player player = event.getPlayer();
        Block clicked = event.getClickedBlock();
        Spec on = at(clicked);
        if (!canBuild(player) || on != null && on.drop() == null && !player.isSneaking()) {
            return; // the cooking pot opens instead
        }
        if (!player.isSneaking() && usedFirst(clicked) && event.useInteractedBlock() != org.bukkit.event.Event.Result.DENY) {
            return; // open the chest, press the button, ...
        }
        event.setCancelled(true);
        Block target = clicked.isReplaceable() ? clicked : clicked.getRelative(event.getBlockFace());
        if (!target.isReplaceable() || target.getY() < target.getWorld().getMinHeight() || target.getY() >= target.getWorld().getMaxHeight()) {
            return;
        }
        BoundingBox box = BoundingBox.of(target);
        for (Entity entity : target.getWorld().getNearbyEntities(box)) {
            if (!(entity instanceof Item) && entity.isValid() && !entity.isDead() && !(entity instanceof Player p && p.getGameMode() == GameMode.SPECTATOR)) {
                return;
            }
        }
        BlockState before = target.getState();
        place(target, def.id());
        BlockPlaceEvent placeEvent = new BlockPlaceEvent(target, before, clicked, item, player, true, event.getHand());
        Bukkit.getPluginManager().callEvent(placeEvent);
        if (placeEvent.isCancelled() || !placeEvent.canBuild()) {
            OreRegistry.remove(target);
            before.update(true, false);
            return;
        }
        if (player.getGameMode() != GameMode.CREATIVE) {
            item.setAmount(item.getAmount() - 1);
        }
        player.swingHand(event.getHand() == EquipmentSlot.OFF_HAND ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND);
        target.getWorld().playSound(target.getLocation().add(0.5, 0.5, 0.5),
            def.id().equals("meteor_block") ? Sound.BLOCK_DEEPSLATE_PLACE : Sound.BLOCK_NETHERITE_BLOCK_PLACE, SoundCategory.BLOCKS, 1f, 0.8f);
    }
}
