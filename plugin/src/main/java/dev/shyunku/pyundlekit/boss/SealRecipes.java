package dev.shyunku.pyundlekit.boss;

import dev.shyunku.pyundlekit.ore.OreItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Summon seal recipes (#36.4, owner 2026-12-21: shaped, 4 + 3 elite materials with a dragon scale in the middle;
 * the Void Hunter takes two scales). Until elite mobs drop their materials, a temporary recipe of the same shape takes
 * vanilla items in the elite slots (config bosses.seal.tempRecipes, off once elite mobs are in).
 */
public final class SealRecipes implements Listener {
    /** Shape, then what each letter is: an elite material id or, in the temporary recipe, a vanilla item. */
    private record Plan(BossKind kind, String[] shape, Map<Character, String> real, Map<Character, Material> temp,
                        Map<Character, Material> vanilla) {
    }

    private static final List<Plan> PLANS = List.of(
        new Plan(BossKind.GRAVEKEEPER, new String[] {"HFH", "FSF", "HDH"},
            Map.of('H', EliteItems.ROTTEN_HEART, 'F', EliteItems.MARKSMAN_FEATHER, 'S', EliteItems.DRAGON_SCALE),
            Map.of('H', Material.GOLDEN_APPLE, 'F', Material.DIAMOND),
            Map.of('D', Material.SOUL_SOIL)),
        new Plan(BossKind.EMBER_LORD, new String[] {"RGR", "GSG", "RMR"},
            Map.of('R', EliteItems.GLOWING_ROD, 'G', EliteItems.UNSTABLE_GUNPOWDER, 'S', EliteItems.DRAGON_SCALE),
            Map.of('R', Material.GOLD_BLOCK, 'G', Material.DIAMOND),
            Map.of('M', Material.MAGMA_BLOCK)),
        new Plan(BossKind.VOID_HUNTER, new String[] {"DWD", "WSW", "DSD"},
            Map.of('D', EliteItems.DEEP_SCALE, 'W', EliteItems.TOUGH_WEB, 'S', EliteItems.DRAGON_SCALE),
            Map.of('D', Material.NAUTILUS_SHELL, 'W', Material.SHULKER_SHELL),
            Map.of()));

    private final JavaPlugin plugin;
    private final List<NamespacedKey> keys = new ArrayList<>();

    public SealRecipes(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable(boolean temp) {
        for (Plan plan : PLANS) {
            add(plan, false);
            if (temp) {
                add(plan, true);
            }
        }
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (var p : Bukkit.getOnlinePlayers()) {
            p.discoverRecipes(keys);
        }
    }

    private void add(Plan plan, boolean temp) {
        NamespacedKey key = new NamespacedKey(OreItems.NS, "seal_" + plan.kind().id() + (temp ? "_temp" : ""));
        if (Bukkit.getRecipe(key) != null) {
            Bukkit.removeRecipe(key);
        }
        ShapedRecipe recipe = new ShapedRecipe(key, BossItems.seal(plan.kind()));
        recipe.shape(plan.shape());
        for (Map.Entry<Character, String> e : plan.real().entrySet()) {
            Material vanilla = temp ? plan.temp().get(e.getKey()) : null;
            if (vanilla != null) {
                recipe.setIngredient(e.getKey(), vanilla);
            } else {
                recipe.setIngredient(e.getKey(), new RecipeChoice.ExactChoice(EliteItems.create(e.getValue(), 1)));
            }
        }
        for (Map.Entry<Character, Material> e : plan.vanilla().entrySet()) {
            recipe.setIngredient(e.getKey(), e.getValue());
        }
        recipe.setGroup("pyundlekit_seal");
        Bukkit.addRecipe(recipe);
        keys.add(key);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        event.getPlayer().discoverRecipes(keys);
    }
}
