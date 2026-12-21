package dev.shyunku.pyundlekit.boss;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiFunction;
import java.util.logging.Logger;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

/**
 * Boss reward tables (#36.11, owner 2026-12-21). Every contributor gets, on their own: the boss XP, the boss's unique
 * item at 25% (first kill included), a trophy on their first kill of that boss, and N draws. One draw picks the tier
 * first (common 70 / rare 25 / legendary 5), then one entry of that tier at random, its count random in its range.
 *
 * <p>Entries are "item count" or "item min-max": item is a vanilla id ("diamond"), one of ours ("pyundlekit:bullet"),
 * or an enchanted book with one of several enchantments ("book:protection=4,sharpness=5"). Read from config.yml
 * bosses.reward.tables; the defaults below are the decided table.
 */
public final class BossRewards {
    public static final String[] TIERS = {"common", "rare", "legendary"};

    public record Entry(String item, int min, int max) {
    }

    public record Table(int rolls, double unique, int xp, List<List<Entry>> tiers) {
    }

    public record Draw(ItemStack stack, int tier) {
    }

    private static final Map<String, String[][]> DEFAULTS = Map.of(
        "gravekeeper", new String[][] {
            {"diamond 2-4", "golden_apple 2", "experience_bottle 8-16", "soul_soil 8-16",
                "pyundlekit:adamantite_fragment 2-4", "pyundlekit:bullet 16", "pyundlekit:field_ration 4"},
            {"netherite_scrap 1", "pyundlekit:adamantite_ingot 1", "totem_of_undying 1",
                "book:protection=4,sharpness=5,efficiency=5,unbreaking=3 1"},
            {"enchanted_golden_apple 1", "netherite_upgrade_smithing_template 1"}},
        "ember_lord", new String[][] {
            {"diamond 3-5", "blaze_rod 4-8", "magma_cream 4-8", "gold_block 2-4", "pyundlekit:adamantite_fragment 3-6",
                "experience_bottle 16", "pyundlekit:iced_water 4"},
            {"ancient_debris 2-3", "netherite_scrap 1-2", "pyundlekit:adamantite_ingot 2",
                "book:fire_protection=4,fire_aspect=2,flame=1,mending=1 1"},
            {"netherite_ingot 1", "netherite_upgrade_smithing_template 1", "enchanted_golden_apple 1"}},
        "void_hunter", new String[][] {
            {"diamond 4-6", "ender_pearl 8", "shulker_shell 2", "experience_bottle 16-32", "pyundlekit:adamantite_ingot 1",
                "golden_carrot 16"},
            {"netherite_ingot 1", "totem_of_undying 1", "enchanted_golden_apple 1",
                "book:mending=1,protection=4,sharpness=5,infinity=1 1"},
            {"netherite_ingot 3", "netherite_upgrade_smithing_template 2", "elytra 1"}});
    private static final Map<String, Integer> ROLLS = Map.of("gravekeeper", 3, "ember_lord", 4, "void_hunter", 5);
    private static final Map<String, Integer> XP = Map.of("gravekeeper", 1000, "ember_lord", 1500, "void_hunter", 2500);

    private final Map<String, Table> tables = new HashMap<>();
    private final int[] weights = {70, 25, 5};
    /** Makes one of our items: (id, count) -> stack, null if unknown. */
    private final BiFunction<String, Integer, ItemStack> ours;

    public BossRewards(ConfigurationSection reward, BiFunction<String, Integer, ItemStack> ours, Logger log) {
        this.ours = ours;
        List<Integer> w = reward == null ? List.of() : reward.getIntegerList("tierWeights");
        if (w.size() == 3) {
            for (int i = 0; i < 3; i++) {
                weights[i] = Math.max(0, w.get(i));
            }
        }
        for (BossKind kind : BossKind.ALL) {
            String id = kind.id();
            ConfigurationSection t = reward == null ? null : reward.getConfigurationSection("tables." + id);
            String[][] def = DEFAULTS.get(id);
            List<List<Entry>> tiers = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                List<String> lines = t != null && t.isList(TIERS[i]) ? t.getStringList(TIERS[i]) : List.of(def[i]);
                List<Entry> entries = new ArrayList<>();
                for (String line : lines) {
                    Entry e = parse(line);
                    if (e == null || make(e.item(), 1) == null) {
                        log.warning("[boss] reward entry not understood (" + id + "." + TIERS[i] + "): " + line);
                    } else {
                        entries.add(e);
                    }
                }
                tiers.add(entries);
            }
            int rolls = t != null ? t.getInt("rolls", ROLLS.get(id)) : ROLLS.get(id);
            double unique = t != null ? t.getDouble("unique", 0.25) : 0.25;
            int xp = t != null ? t.getInt("xp", XP.get(id)) : XP.get(id);
            tables.put(id, new Table(Math.max(0, rolls), unique, Math.max(0, xp), tiers));
        }
    }

    public Table table(BossKind kind) {
        return tables.get(kind.id());
    }

    static Entry parse(String line) {
        String[] p = line.trim().split("\\s+");
        if (p.length == 0 || p[0].isEmpty()) {
            return null;
        }
        int min = 1;
        int max = 1;
        try {
            if (p.length > 1) {
                String[] r = p[1].split("-");
                min = Integer.parseInt(r[0]);
                max = r.length > 1 ? Integer.parseInt(r[1]) : min;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return new Entry(p[0], Math.max(1, Math.min(min, max)), Math.max(1, Math.max(min, max)));
    }

    /** N draws for one player. */
    public List<Draw> draw(BossKind kind) {
        Table table = table(kind);
        List<Draw> out = new ArrayList<>();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int sum = weights[0] + weights[1] + weights[2];
        for (int n = 0; n < table.rolls() && sum > 0; n++) {
            int pick = random.nextInt(sum);
            int tier = pick < weights[0] ? 0 : pick < weights[0] + weights[1] ? 1 : 2;
            List<Entry> entries = table.tiers().get(tier);
            if (entries.isEmpty()) {
                continue;
            }
            Entry e = entries.get(random.nextInt(entries.size()));
            ItemStack stack = make(e.item(), e.min() + random.nextInt(e.max() - e.min() + 1));
            if (stack != null) {
                out.add(new Draw(stack, tier));
            }
        }
        return out;
    }

    ItemStack make(String item, int count) {
        if (item.startsWith("pyundlekit:")) {
            return ours.apply(item.substring("pyundlekit:".length()), count);
        }
        if (item.startsWith("book:")) {
            List<String> options = List.of(item.substring(5).split(","));
            String[] pick = options.get(ThreadLocalRandom.current().nextInt(options.size())).split("=");
            Enchantment ench = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(Key.key(pick[0]));
            if (ench == null) {
                return null;
            }
            int level = pick.length > 1 ? Integer.parseInt(pick[1]) : 1;
            ItemStack book = ItemStack.of(Material.ENCHANTED_BOOK, count);
            book.editMeta(EnchantmentStorageMeta.class, m -> m.addStoredEnchant(ench, level, true));
            return book;
        }
        Material m = Material.matchMaterial(item);
        return m == null || !m.isItem() ? null : ItemStack.of(m, count);
    }
}
