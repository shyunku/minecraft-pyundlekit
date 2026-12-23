package dev.shyunku.pyundlekit.boss;

import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Furnace;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The boss uniques that do something (#36.11, owner 2026-12-21):
 * <ul>
 * <li>그레이브키퍼 등불: placed, natural hostile spawns within 32 blocks are halved (several lanterns count once)</li>
 * <li>잿불 화로: a furnace that needs no fuel, as fast as a blast furnace or smoker, and cooks what those cook too</li>
 * <li>공허 진주: an ender pearl that stays in the hand, 15 s cooldown</li>
 * </ul>
 * Placed lanterns and furnaces are kept in the chunk's data, so breaking one gives the boss item back.
 */
public final class BossBlocks implements Listener {
    private static final String LANTERN = "gravekeeper_lantern";
    private static final String FURNACE = "ember_furnace";
    public static final String PEARL = "void_pearl";
    private static final int LANTERN_RADIUS = 32;
    private static final double LANTERN_CUT = 0.5;
    private static final int PEARL_COOLDOWN = 300;
    private static final String EMBER_PREFIX = "ember_";

    private final JavaPlugin plugin;
    private final NamespacedKey key;
    /** Loaded placed blocks: world -> packed position -> item id. */
    private final Map<World, Map<Long, String>> loaded = new HashMap<>();

    public BossBlocks(JavaPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(OreItems.NS, "boss_blocks");
    }

    public void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                read(chunk);
            }
        }
        // the ember furnace never runs out
        Bukkit.getScheduler().runTaskTimer(plugin, this::stoke, 20L, 20L);
        emberRecipes();
    }

    /**
     * The ember furnace cooks everything a furnace, blast furnace or smoker cooks (owner 2026-12-21). Blasting and
     * smoking recipes whose input no furnace recipe takes (the meteor block) get a furnace copy that only ember
     * furnaces run.
     */
    private void emberRecipes() {
        List<org.bukkit.inventory.FurnaceRecipe> furnace = new ArrayList<>();
        List<org.bukkit.inventory.CookingRecipe<?>> others = new ArrayList<>();
        java.util.Iterator<org.bukkit.inventory.Recipe> it = Bukkit.recipeIterator();
        while (it.hasNext()) {
            org.bukkit.inventory.Recipe r = it.next();
            if (r instanceof org.bukkit.inventory.FurnaceRecipe f) {
                furnace.add(f);
            } else if (r instanceof org.bukkit.inventory.BlastingRecipe || r instanceof org.bukkit.inventory.SmokingRecipe) {
                others.add((org.bukkit.inventory.CookingRecipe<?>) r);
            }
        }
        int added = 0;
        for (org.bukkit.inventory.CookingRecipe<?> r : others) {
            List<ItemStack> samples = samples(r.getInputChoice());
            boolean covered = !samples.isEmpty() && samples.stream()
                .allMatch(sample -> furnace.stream().anyMatch(f -> f.getInputChoice().test(sample)));
            if (covered || samples.isEmpty()) {
                continue;
            }
            NamespacedKey k = new NamespacedKey(OreItems.NS, EMBER_PREFIX + r.getKey().getNamespace() + "_" + r.getKey().getKey());
            if (Bukkit.getRecipe(k) != null) {
                continue;
            }
            // blasting and smoking recipes hold furnace times (26.3); the ember furnace runs at double speed like those two
            org.bukkit.inventory.FurnaceRecipe copy = new org.bukkit.inventory.FurnaceRecipe(k, r.getResult(),
                r.getInputChoice(), r.getExperience(), r.getCookingTime());
            Bukkit.addRecipe(copy);
            added++;
        }
        if (added > 0) {
            plugin.getLogger().info("[boss] ember furnace recipes added: " + added);
        }
    }

    private static List<ItemStack> samples(org.bukkit.inventory.RecipeChoice choice) {
        List<ItemStack> out = new ArrayList<>();
        if (choice instanceof org.bukkit.inventory.RecipeChoice.ExactChoice e) {
            out.addAll(e.getChoices());
        } else if (choice instanceof org.bukkit.inventory.RecipeChoice.MaterialChoice m) {
            for (Material mat : m.getChoices()) {
                out.add(ItemStack.of(mat));
            }
        } else if (choice instanceof org.bukkit.inventory.RecipeChoice.PredicateChoice p) {
            out.add(p.getItemStack());
        }
        return out;
    }

    private static boolean emberOnly(org.bukkit.inventory.CookingRecipe<?> recipe) {
        return recipe != null && recipe.getKey().getNamespace().equals(OreItems.NS) && recipe.getKey().getKey().startsWith(EMBER_PREFIX);
    }

    /** Ember-only recipes do not run in other furnaces. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSmelt(org.bukkit.event.inventory.FurnaceSmeltEvent event) {
        if (emberOnly(event.getRecipe()) && !FURNACE.equals(at(event.getBlock()))) {
            event.setCancelled(true);
        }
    }

    // ---- chunk data ----

    private static long pack(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
    }

    private static long pack(Block b) {
        return pack(b.getX(), b.getY(), b.getZ());
    }

    private void read(Chunk chunk) {
        List<String> list = chunk.getPersistentDataContainer().get(key, PersistentDataType.LIST.strings());
        if (list == null || list.isEmpty()) {
            return;
        }
        Map<Long, String> map = loaded.computeIfAbsent(chunk.getWorld(), w -> new HashMap<>());
        for (String line : list) {
            String[] p = line.split(",");
            if (p.length == 4) {
                map.put(pack(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])), p[3]);
            }
        }
    }

    private void write(Chunk chunk) {
        List<String> list = new ArrayList<>();
        Map<Long, String> map = loaded.getOrDefault(chunk.getWorld(), Map.of());
        for (Map.Entry<Long, String> e : map.entrySet()) {
            int[] at = unpack(e.getKey());
            if (at[0] >> 4 == chunk.getX() && at[2] >> 4 == chunk.getZ()) {
                list.add(at[0] + "," + at[1] + "," + at[2] + "," + e.getValue());
            }
        }
        if (list.isEmpty()) {
            chunk.getPersistentDataContainer().remove(key);
        } else {
            chunk.getPersistentDataContainer().set(key, PersistentDataType.LIST.strings(), list);
        }
    }

    private static int[] unpack(long v) {
        int x = (int) (v >> 38);
        int z = (int) (v << 26 >> 38);
        int y = (int) (v << 52 >> 52);
        return new int[] {x, y, z};
    }

    private String at(Block b) {
        Map<Long, String> map = loaded.get(b.getWorld());
        return map == null ? null : map.get(pack(b));
    }

    private void put(Block b, String id) {
        loaded.computeIfAbsent(b.getWorld(), w -> new HashMap<>()).put(pack(b), id);
        write(b.getChunk());
    }

    private void remove(Block b) {
        Map<Long, String> map = loaded.get(b.getWorld());
        if (map != null && map.remove(pack(b)) != null) {
            write(b.getChunk());
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        read(event.getChunk());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        Map<Long, String> map = loaded.get(event.getWorld());
        if (map == null) {
            return;
        }
        Chunk c = event.getChunk();
        map.keySet().removeIf(v -> {
            int[] at = unpack(v);
            return at[0] >> 4 == c.getX() && at[2] >> 4 == c.getZ();
        });
    }

    // ---- placing and breaking ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        String id = OreItems.id(event.getItemInHand());
        Block block = event.getBlockPlaced();
        if (LANTERN.equals(id) || FURNACE.equals(id)) {
            put(block, id);
            if (block.getState(false) instanceof Furnace furnace) {
                furnace.setCookSpeedMultiplier(2.0);
            }
        } else if (at(block) != null) {
            remove(block);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        String id = at(event.getBlock());
        if (id == null) {
            return;
        }
        remove(event.getBlock());
        event.setDropItems(false);
        if (event.getPlayer().getGameMode() != org.bukkit.GameMode.CREATIVE) {
            ItemStack stack = item(id);
            if (stack != null) {
                Location l = event.getBlock().getLocation().add(0.5, 0.5, 0.5);
                l.getWorld().dropItemNaturally(l, stack);
            }
        }
    }

    /** Explosions leave them standing (they would drop the vanilla block, or nothing). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(b -> at(b) != null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(b -> at(b) != null);
    }

    /**
     * A lantern that falls off (its support broke, a piston, water) drops a vanilla soul lantern: swap it for ours.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        Item entity = event.getEntity();
        Material type = entity.getItemStack().getType();
        if (type != Material.SOUL_LANTERN && type != Material.FURNACE) {
            return;
        }
        Block block = entity.getLocation().getBlock();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Block b = block.getRelative(dx, dy, dz);
                    String id = at(b);
                    if (id != null && b.getType() != base(id) && OreItems.id(entity.getItemStack()) == null) {
                        remove(b);
                        ItemStack ours = item(id);
                        if (ours != null) {
                            entity.setItemStack(ours);
                        }
                        return;
                    }
                }
            }
        }
    }

    private static Material base(String id) {
        return LANTERN.equals(id) ? Material.SOUL_LANTERN : Material.FURNACE;
    }

    private static ItemStack item(String id) {
        if (LANTERN.equals(id)) {
            return BossItems.gravekeeperLantern();
        }
        return FURNACE.equals(id) ? BossItems.emberFurnace() : null;
    }

    // ---- the lantern ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL || !(event.getEntity() instanceof Enemy)) {
            return;
        }
        Map<Long, String> map = loaded.get(event.getLocation().getWorld());
        if (map == null || map.isEmpty()) {
            return;
        }
        Location l = event.getLocation();
        double r2 = (double) LANTERN_RADIUS * LANTERN_RADIUS;
        for (Map.Entry<Long, String> e : map.entrySet()) {
            if (!LANTERN.equals(e.getValue())) {
                continue;
            }
            int[] at = unpack(e.getKey());
            double dx = at[0] + 0.5 - l.getX();
            double dy = at[1] + 0.5 - l.getY();
            double dz = at[2] + 0.5 - l.getZ();
            if (dx * dx + dy * dy + dz * dz <= r2) {
                // overlapping lanterns still count once
                if (ThreadLocalRandom.current().nextDouble() < LANTERN_CUT) {
                    event.setCancelled(true);
                }
                return;
            }
        }
    }

    // ---- the furnace ----

    private void stoke() {
        for (Map.Entry<World, Map<Long, String>> w : loaded.entrySet()) {
            Set<Long> gone = new HashSet<>();
            for (Map.Entry<Long, String> e : w.getValue().entrySet()) {
                if (!FURNACE.equals(e.getValue())) {
                    continue;
                }
                int[] at = unpack(e.getKey());
                Block b = w.getKey().getBlockAt(at[0], at[1], at[2]);
                if (!(b.getState(false) instanceof Furnace furnace)) {
                    gone.add(e.getKey());
                    continue;
                }
                // blast furnace / smoker speed (owner 2026-12-21)
                if (furnace.getCookSpeedMultiplier() != 2.0) {
                    furnace.setCookSpeedMultiplier(2.0);
                }
                if (furnace.getBurnTime() < 100) {
                    // burns as if fed; a lit furnace with nothing to smelt just stays lit
                    furnace.setBurnTime((short) 400);
                }
            }
            for (Long v : gone) {
                int[] at = unpack(v);
                remove(w.getKey().getBlockAt(at[0], at[1], at[2]));
            }
        }
    }

    /** Boss items are no fuel; an ordinary furnace does not burn fuel on an ember-only input. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(FurnaceBurnEvent event) {
        if (OreItems.id(event.getFuel()) != null) {
            event.setCancelled(true);
            return;
        }
        // blast furnaces and smokers light only for their own recipes, such as the meteor block
        if (event.getBlock().getType() == Material.FURNACE && !FURNACE.equals(at(event.getBlock()))
            && event.getBlock().getState(false) instanceof Furnace furnace) {
            ItemStack input = furnace.getInventory().getSmelting();
            if (input != null && !input.isEmpty() && emberOnlyInput(input)) {
                event.setCancelled(true);
            }
        }
    }

    private static boolean emberOnlyInput(ItemStack input) {
        boolean ember = false;
        java.util.Iterator<org.bukkit.inventory.Recipe> it = Bukkit.recipeIterator();
        while (it.hasNext()) {
            if (it.next() instanceof org.bukkit.inventory.FurnaceRecipe f && f.getInputChoice().test(input)) {
                if (!emberOnly(f)) {
                    return false;
                }
                ember = true;
            }
        }
        return ember;
    }

    // ---- the pearl ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLaunch(PlayerLaunchProjectileEvent event) {
        if (!(event.getProjectile() instanceof EnderPearl) || !PEARL.equals(OreItems.id(event.getItemStack()))) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (event.getPlayer().hasCooldown(stack)) {
            event.setCancelled(true);
            return;
        }
        event.setShouldConsume(false);
        event.getPlayer().setCooldown(stack, PEARL_COOLDOWN);
        // vanilla sets its own one-second cooldown after this event: put ours back on top
        Bukkit.getScheduler().runTask(plugin, () -> event.getPlayer().setCooldown(stack, PEARL_COOLDOWN - 1));
    }
}
