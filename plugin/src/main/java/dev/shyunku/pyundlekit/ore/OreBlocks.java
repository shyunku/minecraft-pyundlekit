package dev.shyunku.pyundlekit.ore;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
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
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;

/**
 * Our blocks live in vanilla block states that never occur on their own (a double petrified oak slab,
 * mushroom blocks with every face off). The client mod draws those states as our blocks. The server
 * gives them our hardness, mining tier, drops and blast behaviour.
 */
public final class OreBlocks implements Listener {
    /** One of our blocks. minTier is the pickaxe tier needed for drops; ore blocks break in explosions without drops. */
    public record Spec(String id, BlockData carrier, float hardness, int minTier, String drop, boolean ore) {
    }

    private static final NamespacedKey SPEED_KEY = new NamespacedKey(OreItems.NS, "custom_block_speed");
    private static final BlockData REFERENCE = Material.OBSIDIAN.createBlockData(); // a plain pickaxe block

    private final Map<String, Spec> byId = new HashMap<>();
    private final Map<UUID, Double> applied = new HashMap<>();
    private int oreDropMin = 2;
    private int oreDropMax = 4;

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

    /** Which of our blocks this is, if any. */
    public Spec at(Block block) {
        Material type = block.getType();
        if (type != Material.PETRIFIED_OAK_SLAB && type != Material.MUSHROOM_STEM
            && type != Material.BROWN_MUSHROOM_BLOCK && type != Material.RED_MUSHROOM_BLOCK) {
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
        block.setBlockData(byId.get(id).carrier(), false);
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
                    mult = multiplier(player, spec);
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

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Spec spec = at(event.getBlock());
        if (spec == null) {
            return;
        }
        event.setDropItems(false);
        event.setExpToDrop(0);
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        if (spec.drop() != null && OreItems.pickaxeTier(player.getInventory().getItemInMainHand()) >= spec.minTier()) {
            Block block = event.getBlock();
            block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), OreItems.create(spec.drop(), spec.ore()
                ? java.util.concurrent.ThreadLocalRandom.current().nextInt(oreDropMin, oreDropMax + 1) : 1));
        }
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
        if (!player.isSneaking() && clicked.getType().isInteractable() && event.useInteractedBlock() != org.bukkit.event.Event.Result.DENY) {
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
