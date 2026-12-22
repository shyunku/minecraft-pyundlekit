package dev.shyunku.pyundlekit.ore;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.BlastingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.SmithingTransformRecipe;

/** All new recipes (#34). Every key lives in the pyundlekit namespace; OreGuards relies on that. */
public final class OreRecipes {
    private static final Map<String, String[]> TOOL_SHAPES = Map.of(
        "pickaxe", new String[] {"III", " S ", " S "},
        "sword", new String[] {"I", "I", "S"},
        "spear", new String[] {"  I", " S ", "S  "},
        "axe", new String[] {"II", "IS", " S"},
        "shovel", new String[] {"I", "S", "S"},
        "hoe", new String[] {"II", " S", " S"});
    private static final Map<String, String[]> ARMOR_SHAPES = Map.of(
        "helmet", new String[] {"III", "I I"},
        "chestplate", new String[] {"I I", "III", "III"},
        "leggings", new String[] {"III", "I I", "I I"},
        "boots", new String[] {"I I", "I I"});

    private final List<NamespacedKey> keys = new ArrayList<>();
    private final int fragmentsPerIngot;

    /** fragmentsPerIngot: Adamantite fragments in the crafting grid for one ingot (1-9). */
    public OreRecipes(int fragmentsPerIngot) {
        this.fragmentsPerIngot = Math.max(1, Math.min(9, fragmentsPerIngot));
    }

    public List<NamespacedKey> keys() {
        return keys;
    }

    private static RecipeChoice ours(String id) {
        return new RecipeChoice.ExactChoice(OreItems.create(id, 1));
    }

    private static ItemStack item(String id, int n) {
        return OreItems.create(id, n);
    }

    private NamespacedKey key(String name) {
        NamespacedKey key = new NamespacedKey(OreItems.NS, name);
        keys.add(key);
        return key;
    }

    private void add(Recipe recipe) {
        Bukkit.removeRecipe(((org.bukkit.Keyed) recipe).getKey());
        Bukkit.addRecipe(recipe);
    }

    public void registerAll() {
        // Astrite: 200 ticks = 5 s, a blast furnace cooks at double speed since 26.3
        add(new BlastingRecipe(key("astrite_fragment_from_blasting"), item("astrite_fragment", 1), ours("meteor_block"), 2f, 200));
        ShapelessRecipe ingot = new ShapelessRecipe(key("astrite_ingot"), item("astrite_ingot", 1));
        for (int i = 0; i < 3; i++) {
            ingot.addIngredient(ours("astrite_fragment"));
        }
        for (int i = 0; i < 6; i++) {
            ingot.addIngredient(new RecipeChoice.MaterialChoice(Material.GOLD_INGOT));
        }
        add(ingot);
        storage("astrite");
        for (String part : OreItems.TOOLS) {
            smith(part);
        }
        for (String part : OreItems.ARMOR) {
            smith(part);
        }
        ShapedRecipe dup = new ShapedRecipe(key("astrite_upgrade_smithing_template"), item("astrite_upgrade_smithing_template", 2));
        dup.shape("DTD", "DFD", "DDD");
        dup.setIngredient('D', Material.DIAMOND);
        dup.setIngredient('T', ours("astrite_upgrade_smithing_template"));
        dup.setIngredient('F', ours("astrite_fragment"));
        add(dup);

        // Adamantite
        ShapelessRecipe adaIngot = new ShapelessRecipe(key("adamantite_ingot"), item("adamantite_ingot", 1));
        for (int i = 0; i < fragmentsPerIngot; i++) {
            adaIngot.addIngredient(ours("adamantite_fragment"));
        }
        add(adaIngot);
        storage("adamantite");
        for (Map.Entry<String, String[]> e : TOOL_SHAPES.entrySet()) {
            shaped("adamantite_" + e.getKey(), e.getValue(), true);
        }
        for (Map.Entry<String, String[]> e : ARMOR_SHAPES.entrySet()) {
            shaped("adamantite_" + e.getKey(), e.getValue(), false);
        }
    }

    private void storage(String word) {
        ShapedRecipe block = new ShapedRecipe(key(word + "_block"), item(word + "_block", 1));
        block.shape("III", "III", "III");
        block.setIngredient('I', ours(word + "_ingot"));
        add(block);
        ShapelessRecipe back = new ShapelessRecipe(key(word + "_ingot_from_" + word + "_block"), item(word + "_ingot", 9));
        back.addIngredient(ours(word + "_block"));
        add(back);
    }

    private void smith(String part) {
        add(new SmithingTransformRecipe(key("astrite_" + part + "_smithing"), item("astrite_" + part, 1),
            ours("astrite_upgrade_smithing_template"),
            new RecipeChoice.MaterialChoice(Material.valueOf("DIAMOND_" + part.toUpperCase())),
            ours("astrite_ingot"), true));
    }

    private void shaped(String id, String[] shape, boolean stick) {
        ShapedRecipe recipe = new ShapedRecipe(key(id), item(id, 1));
        recipe.shape(shape);
        recipe.setIngredient('I', ours("adamantite_ingot"));
        if (stick) {
            recipe.setIngredient('S', Material.STICK);
        }
        add(recipe);
    }
}
