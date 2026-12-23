package dev.shyunku.pyundlekit.ore;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldInitEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Wires up the new ores (#34) and the admin commands under /pyundle ore. */
public final class OreService implements Listener {
    private final JavaPlugin plugin;
    private final OreBlocks blocks = new OreBlocks();
    private final OreRecipes recipes;
    private final double chance;
    private OreEffects.Watcher watcher;

    public OreService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.chance = plugin.getConfig().getDouble("ores.adamantite.chance", 0.0046);
        var cfg = plugin.getConfig();
        this.recipes = new OreRecipes(cfg.getInt("ores.adamantite.fragmentsPerIngot", 9));
        blocks.setOreDrops(cfg.getInt("ores.adamantite.dropMin", 2), cfg.getInt("ores.adamantite.dropMax", 5));
    }

    public OreBlocks blocks() {
        return blocks;
    }

    /** Before enable(): who is told about set and weapon effects. */
    public void watchEffects(OreEffects.Watcher watcher) {
        this.watcher = watcher;
    }

    public void enable() {
        recipes.registerAll();
        var pm = Bukkit.getPluginManager();
        pm.registerEvents(this, plugin);
        pm.registerEvents(blocks, plugin);
        blocks.enable(plugin, plugin.getConfig().getBoolean("ores.legacyScan", true), legacyExclude());
        pm.registerEvents(new OreGuards(recipes.keys()), plugin);
        OreEffects effects = new OreEffects(plugin, watcher);
        pm.registerEvents(effects, plugin);
        Bukkit.getOnlinePlayers().forEach(effects::refresh);
        Bukkit.getScheduler().runTaskTimer(plugin, blocks::tick, 1L, 1L);
        for (World world : Bukkit.getWorlds()) {
            addGenerator(world);
        }
    }

    /** plugins/PyundleKit/ore-legacy-exclude.txt: "world x y z" per line, # for comments. */
    private java.util.Set<String> legacyExclude() {
        java.util.Set<String> out = new java.util.HashSet<>();
        java.io.File file = new java.io.File(plugin.getDataFolder(), "ore-legacy-exclude.txt");
        if (!file.isFile()) {
            return out;
        }
        try {
            for (String line : java.nio.file.Files.readAllLines(file.toPath())) {
                String t = line.trim().replaceAll("\\s+", " ");
                if (!t.isEmpty() && !t.startsWith("#")) {
                    out.add(t);
                }
            }
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("ore-legacy-exclude.txt: " + e.getMessage());
        }
        plugin.getLogger().info("ore registry: " + out.size() + " excluded position(s)");
        return out;
    }

    @EventHandler
    public void onWorldInit(WorldInitEvent event) {
        addGenerator(event.getWorld());
    }

    private void addGenerator(World world) {
        if (world.getEnvironment() == World.Environment.NETHER
            && world.getPopulators().stream().noneMatch(p -> p instanceof OreGen)) {
            world.getPopulators().add(new OreGen(blocks.spec("adamantite_ore").carrier(), chance));
        }
    }

    /** /pyundle ore give <id> [n] [player] | place <id> | count <radius> */
    public boolean command(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("/pyundle ore give <id> [개수] [플레이어] | place <id> | count <반경 청크> [중심 청크 x z]", NamedTextColor.YELLOW));
            return true;
        }
        switch (args[1].toLowerCase()) {
            case "give" -> {
                if (args.length < 3) {
                    sender.sendMessage(Component.text("아이템: " + String.join(", ", OreItems.defs().keySet()) + ", all", NamedTextColor.YELLOW));
                    return true;
                }
                Player target = args.length >= 5 ? Bukkit.getPlayerExact(args[4]) : sender instanceof Player p ? p : null;
                if (target == null) {
                    sender.sendMessage(Component.text("대상 플레이어가 없습니다.", NamedTextColor.RED));
                    return true;
                }
                int n = args.length >= 4 ? Integer.parseInt(args[3]) : 1;
                if (args[2].equalsIgnoreCase("all")) {
                    for (String id : OreItems.defs().keySet()) {
                        target.getInventory().addItem(OreItems.create(id, n)).values().forEach(rest -> target.getWorld().dropItem(target.getLocation(), rest));
                    }
                } else if (OreItems.def(args[2]) == null) {
                    sender.sendMessage(Component.text("없는 아이템: " + args[2], NamedTextColor.RED));
                    return true;
                } else {
                    target.getInventory().addItem(OreItems.create(args[2], n)).values().forEach(rest -> target.getWorld().dropItem(target.getLocation(), rest));
                }
                sender.sendMessage(Component.text(target.getName() + "에게 " + args[2] + " " + n + "개를 줬습니다.", NamedTextColor.GREEN));
            }
            case "place" -> {
                if (!(sender instanceof Player player) || args.length < 3 || blocks.spec(args[2]) == null) {
                    sender.sendMessage(Component.text("블록: adamantite_ore, astrite_block, adamantite_block, meteor_block", NamedTextColor.YELLOW));
                    return true;
                }
                Block target = player.getTargetBlockExact(8);
                if (target == null) {
                    sender.sendMessage(Component.text("보고 있는 블록이 없습니다.", NamedTextColor.RED));
                    return true;
                }
                blocks.place(target, args[2]);
                sender.sendMessage(Component.text("놓았습니다: " + args[2], NamedTextColor.GREEN));
            }
            case "mark", "unmark" -> {
                Block target = sender instanceof Player player ? player.getTargetBlockExact(8) : null;
                if (target == null) {
                    sender.sendMessage(Component.text("보고 있는 블록이 없습니다.", NamedTextColor.RED));
                    return true;
                }
                if (args[1].equalsIgnoreCase("mark")) {
                    String id = blocks.mark(target);
                    sender.sendMessage(id == null ? Component.text("우리 블록 모양이 아닙니다.", NamedTextColor.RED)
                        : Component.text("등록했습니다: " + id, NamedTextColor.GREEN));
                } else {
                    sender.sendMessage(Component.text(blocks.unmark(target) ? "등록을 지우고 바닐라 블록으로 바꿨습니다." : "등록된 블록이 아닙니다.", NamedTextColor.GREEN));
                }
            }
            case "rescan" -> {
                if (!(sender instanceof Player player)) {
                    return true;
                }
                int n = blocks.rescan(player.getLocation().getChunk(), legacyExclude());
                sender.sendMessage(Component.text("이 청크를 다시 훑었습니다: " + n + "개 등록", NamedTextColor.GREEN));
            }
            case "count" -> count(sender, args.length >= 3 ? Integer.parseInt(args[2]) : 8,
                args.length >= 5 ? Integer.parseInt(args[3]) : 0, args.length >= 5 ? Integer.parseInt(args[4]) : 0);
            case "selftest" -> selftest(sender);
            default -> sender.sendMessage(Component.text("알 수 없는 명령입니다.", NamedTextColor.RED));
        }
        return true;
    }

    /** Crafts a few recipes through the server's crafting logic and prints what came out. */
    private void selftest(CommandSender sender) {
        World world = Bukkit.getWorlds().get(0);
        org.bukkit.inventory.ItemStack F = OreItems.create("astrite_fragment", 1);
        org.bukkit.inventory.ItemStack G = new org.bukkit.inventory.ItemStack(Material.GOLD_INGOT);
        org.bukkit.inventory.ItemStack LI = OreItems.create("astrite_ingot", 1);
        org.bukkit.inventory.ItemStack AI = OreItems.create("adamantite_ingot", 1);
        org.bukkit.inventory.ItemStack S = new org.bukkit.inventory.ItemStack(Material.STICK);
        org.bukkit.inventory.ItemStack D = new org.bukkit.inventory.ItemStack(Material.DIAMOND);
        org.bukkit.inventory.ItemStack T = OreItems.create("astrite_upgrade_smithing_template", 1);
        org.bukkit.inventory.ItemStack N = null;
        report(sender, world, "astrite_ingot", new org.bukkit.inventory.ItemStack[] {F, G, F, G, F, G, G, G, G});
        report(sender, world, "astrite_block", new org.bukkit.inventory.ItemStack[] {LI, LI, LI, LI, LI, LI, LI, LI, LI});
        report(sender, world, "astrite_ingot x9", new org.bukkit.inventory.ItemStack[] {N, N, N, N, OreItems.create("astrite_block", 1), N, N, N, N});
        report(sender, world, "template x2", new org.bukkit.inventory.ItemStack[] {D, T, D, D, F, D, D, D, D});
        org.bukkit.inventory.ItemStack AF = OreItems.create("adamantite_fragment", 1);
        report(sender, world, "adamantite_ingot from 9 fragments", new org.bukkit.inventory.ItemStack[] {AF, AF, AF, AF, AF, AF, AF, AF, AF});
        report(sender, world, "8 fragments (expect nothing)", new org.bukkit.inventory.ItemStack[] {AF, AF, AF, AF, AF, AF, AF, AF, N});
        report(sender, world, "adamantite_pickaxe", new org.bukkit.inventory.ItemStack[] {AI, AI, AI, N, S, N, N, S, N});
        report(sender, world, "adamantite_spear", new org.bukkit.inventory.ItemStack[] {N, N, AI, N, S, N, S, N, N});
        report(sender, world, "adamantite_chestplate", new org.bukkit.inventory.ItemStack[] {AI, N, AI, AI, AI, AI, AI, AI, AI});
        report(sender, world, "guard: netherite ingot from astrite ingots (expect nothing)", new org.bukkit.inventory.ItemStack[] {LI, LI, LI, LI, G, G, G, G, N});
        long burnable = OreItems.defs().keySet().stream().filter(id -> !OreItems.create(id, 1).hasData(DataComponentTypes.DAMAGE_RESISTANT)).count();
        sender.sendMessage(Component.text("[ore selftest] items without fire/lava resistance: " + burnable, NamedTextColor.AQUA));
        lavaTest(sender);
        sender.sendMessage(Component.text("recipes: " + recipes.keys().size() + ", missing: "
            + recipes.keys().stream().filter(k -> Bukkit.getRecipe(k) == null).toList(), NamedTextColor.GREEN));
    }

    /** Drops an Adamantite fragment into lava in the Nether and checks it is still there 5 seconds later. */
    private void lavaTest(CommandSender sender) {
        World nether = Bukkit.getWorlds().stream().filter(w -> w.getEnvironment() == World.Environment.NETHER).findFirst().orElse(null);
        if (nether == null) {
            return;
        }
        org.bukkit.block.Block pool = nether.getBlockAt(0, 100, 0);
        pool.getChunk().addPluginChunkTicket(plugin); // keep it loaded and ticking for the 5 seconds
        org.bukkit.block.data.BlockData[] old = new org.bukkit.block.data.BlockData[2];
        old[0] = pool.getBlockData();
        old[1] = pool.getRelative(0, -1, 0).getBlockData();
        pool.getRelative(0, -1, 0).setType(Material.NETHERRACK, false);
        pool.setType(Material.LAVA, false);
        org.bukkit.entity.Item item = nether.dropItem(pool.getLocation().add(0.5, 0.2, 0.5), OreItems.create("adamantite_fragment", 3));
        item.setVelocity(new org.bukkit.util.Vector());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            boolean alive = item.isValid() && !item.isDead();
            sender.sendMessage(Component.text("[ore selftest] fragment in lava after 5 s: " + (alive ? "still there" : "burned")
                + " (fire ticks " + item.getFireTicks() + ", in lava " + item.isInLava() + ")",
                alive ? NamedTextColor.AQUA : NamedTextColor.RED));
            item.remove();
            pool.setBlockData(old[0], false);
            pool.getRelative(0, -1, 0).setBlockData(old[1], false);
            pool.getChunk().removePluginChunkTicket(plugin);
        }, 100L);
    }

    private static void report(CommandSender sender, World world, String what, org.bukkit.inventory.ItemStack[] matrix) {
        org.bukkit.inventory.ItemStack result;
        if (sender instanceof Player p) {
            result = Bukkit.craftItemResult(matrix, world, p).getResult();
        } else {
            // from the console there is no player, so the recipe is matched without the crafting guards
            org.bukkit.inventory.Recipe recipe = Bukkit.getCraftingRecipe(matrix, world);
            result = recipe == null ? null : recipe.getResult();
            what += " (console, no guards)";
        }
        String got = result == null || result.getType().isAir() ? "nothing"
            : (OreItems.id(result) != null ? OreItems.id(result) : result.getType().getKey().getKey()) + " x" + result.getAmount();
        sender.sendMessage(Component.text("[ore selftest] " + what + " -> " + got, NamedTextColor.AQUA));
    }

    /** Generates the Nether chunks around a center chunk and counts ancient debris against our ore, for tuning the chance. */
    private void count(CommandSender sender, int radius, int centerX, int centerZ) {
        World nether = Bukkit.getWorlds().stream().filter(w -> w.getEnvironment() == World.Environment.NETHER).findFirst().orElse(null);
        if (nether == null) {
            sender.sendMessage(Component.text("네더 월드가 없습니다.", NamedTextColor.RED));
            return;
        }
        AtomicInteger debris = new AtomicInteger();
        AtomicInteger ore = new AtomicInteger();
        AtomicInteger chunks = new AtomicInteger();
        java.util.concurrent.atomic.DoubleAdder spots = new java.util.concurrent.atomic.DoubleAdder();
        java.util.Set<Long> orePos = java.util.concurrent.ConcurrentHashMap.newKeySet();
        AtomicInteger noLava = new AtomicInteger();
        var oreData = blocks.spec("adamantite_ore").carrier();
        CompletableFuture<?>[] all = new CompletableFuture<?>[(2 * radius + 1) * (2 * radius + 1)];
        int i = 0;
        for (int cx = centerX - radius; cx <= centerX + radius; cx++) {
            for (int cz = centerZ - radius; cz <= centerZ + radius; cz++) {
                all[i++] = nether.getChunkAtAsync(cx, cz, true).thenAccept(chunk -> {
                    chunks.incrementAndGet();
                    tally(chunk, oreData, debris, ore, spots, orePos, noLava);
                });
            }
        }
        sender.sendMessage(Component.text("청크 " + all.length + "개를 세는 중...", NamedTextColor.GRAY));
        CompletableFuture.allOf(all).thenRun(() -> Bukkit.getScheduler().runTask(plugin, () -> {
            int[] sizes = clusterSizes(orePos);
            sender.sendMessage(Component.text(
                String.format("청크 %d개: 고대 잔해 %d, 아다만타이트 광석 %d (비율 %.2f, 설정 확률 %.4f, 높이를 반영한 후보 자리 %.0f, 125%%에 맞는 확률 %.4f)",
                    chunks.get(), debris.get(), ore.get(), debris.get() == 0 ? 0.0 : ore.get() / (double) debris.get(), chance,
                    spots.sum(), spots.sum() == 0 ? 0.0 : 1.6 * debris.get() / spots.sum() / OreGen.MEAN_CLUSTER),
                NamedTextColor.GREEN));
            StringBuilder sb = new StringBuilder("덩어리 크기:");
            for (int n = 1; n < sizes.length; n++) {
                if (sizes[n] > 0) {
                    sb.append(' ').append(n).append("개 ").append(sizes[n]);
                }
            }
            sb.append(" / 윗면이 용암 원천 아닌 광석 ").append(noLava.get());
            sender.sendMessage(Component.text(sb.toString(), NamedTextColor.GREEN));
        }));
    }

    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    /** Sizes of touching ore groups (6 directions): out[n] counts groups of n blocks (the last slot: that many or more). */
    private static int[] clusterSizes(java.util.Set<Long> pos) {
        int[] out = new int[10];
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (long start : pos) {
            if (!seen.add(start)) {
                continue;
            }
            java.util.ArrayDeque<Long> q = new java.util.ArrayDeque<>(java.util.List.of(start));
            int n = 0;
            while (!q.isEmpty()) {
                long k = q.poll();
                n++;
                int x = (int) (k >> 38), z = (int) ((k << 26) >> 38), y = (int) (k & 0xFFF);
                x = (x << 6) >> 6;
                for (int[] d : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                    long nk = key(x + d[0], y + d[1], z + d[2]);
                    if (pos.contains(nk) && seen.add(nk)) {
                        q.add(nk);
                    }
                }
            }
            out[Math.min(n, out.length - 1)]++;
        }
        return out;
    }

    private static void tally(Chunk chunk, org.bukkit.block.data.BlockData oreData, AtomicInteger debris, AtomicInteger ore,
        java.util.concurrent.atomic.DoubleAdder spots,
        java.util.Set<Long> orePos, AtomicInteger noLava) {
        World world = chunk.getWorld();
        var snap = chunk.getChunkSnapshot(false, false, false);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = world.getMinHeight(); y < 128; y++) {
                    Material type = snap.getBlockType(x, y, z);
                    if (type == Material.ANCIENT_DEBRIS) {
                        debris.incrementAndGet();
                    } else if (type == Material.PETRIFIED_OAK_SLAB && snap.getBlockData(x, y, z).equals(oreData)) {
                        ore.incrementAndGet();
                        spots.add(OreGen.weight(y));
                        orePos.add(key((chunk.getX() << 4) + x, y, (chunk.getZ() << 4) + z));
                        if (!(snap.getBlockType(x, y + 1, z) == Material.LAVA
                            && snap.getBlockData(x, y + 1, z) instanceof org.bukkit.block.data.Levelled l && l.getLevel() == 0)) {
                            noLava.incrementAndGet();
                        }
                    } else if (type == Material.NETHERRACK && OreGen.weight(y) > 0
                        && snap.getBlockData(x, y + 1, z) instanceof org.bukkit.block.data.Levelled lv
                        && snap.getBlockType(x, y + 1, z) == Material.LAVA && lv.getLevel() == 0) {
                        spots.add(OreGen.weight(y));
                    }
                }
            }
        }
    }
}
