package dev.shyunku.pyundlekit;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.ore.OreItems;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.inventory.CampfireRecipe;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.SmithingTransformRecipe;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Writes every recipe of ours to recipes.json in the plugin folder (on start and with /pyundle recipes), so the wiki
 * draws its crafting grids from the same recipes the server has (#58). Items are "minecraft:<id>" or
 * "pyundlekit:<id>"; ours also get their name and item model under "items".
 */
public final class RecipeExport {
    private final JavaPlugin plugin;
    private final Map<String, JsonObject> items = new TreeMap<>();

    public RecipeExport(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public File write() throws IOException {
        items.clear();
        JsonObject recipes = new JsonObject();
        Map<String, JsonObject> sorted = new TreeMap<>();
        Iterator<Recipe> it = Bukkit.recipeIterator();
        while (it.hasNext()) {
            Recipe r = it.next();
            if (!(r instanceof Keyed k) || !k.getKey().getNamespace().equals(OreItems.NS)) {
                continue;
            }
            JsonObject o = recipe(r);
            if (o != null) {
                sorted.put(k.getKey().getKey(), o);
            }
        }
        sorted.forEach(recipes::add);
        JsonObject root = new JsonObject();
        root.add("recipes", recipes);
        JsonObject itemsJson = new JsonObject();
        items.forEach(itemsJson::add);
        root.add("items", itemsJson);
        File out = new File(plugin.getDataFolder(), "recipes.json");
        out.getParentFile().mkdirs();
        Files.writeString(out.toPath(), new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root),
            StandardCharsets.UTF_8);
        return out;
    }

    private JsonObject recipe(Recipe r) {
        JsonObject o = new JsonObject();
        if (r instanceof ShapedRecipe s) {
            o.addProperty("type", "crafting_shaped");
            JsonArray pattern = new JsonArray();
            for (String row : s.getShape()) {
                pattern.add(row);
            }
            o.add("pattern", pattern);
            JsonObject key = new JsonObject();
            s.getChoiceMap().forEach((c, choice) -> {
                if (choice != null) {
                    key.add(String.valueOf(c), choice(choice));
                }
            });
            o.add("key", key);
        } else if (r instanceof ShapelessRecipe s) {
            o.addProperty("type", "crafting_shapeless");
            JsonArray in = new JsonArray();
            for (RecipeChoice c : s.getChoiceList()) {
                in.add(choice(c));
            }
            o.add("ingredients", in);
        } else if (r instanceof CookingRecipe<?> c) {
            String type = switch (r) {
                case org.bukkit.inventory.BlastingRecipe b -> "blasting";
                case org.bukkit.inventory.SmokingRecipe s -> "smoking";
                case CampfireRecipe cf -> "campfire";
                default -> "smelting";
            };
            o.addProperty("type", type);
            o.add("input", choice(c.getInputChoice()));
            o.addProperty("cookTime", c.getCookingTime());
        } else if (r instanceof SmithingTransformRecipe s) {
            o.addProperty("type", "smithing");
            o.add("template", choice(s.getTemplate()));
            o.add("base", choice(s.getBase()));
            o.add("addition", choice(s.getAddition()));
        } else {
            return null;
        }
        ItemStack result = r.getResult();
        JsonObject res = new JsonObject();
        res.addProperty("item", ref(result));
        res.addProperty("count", result.getAmount());
        o.add("result", res);
        return o;
    }

    /** One item, or a list when several fit (planks of any wood). */
    private JsonElement choice(RecipeChoice c) {
        JsonArray all = new JsonArray();
        if (c instanceof RecipeChoice.MaterialChoice m) {
            m.getChoices().forEach(mat -> all.add(mat.getKey().toString()));
        } else if (c instanceof RecipeChoice.ExactChoice e) {
            e.getChoices().forEach(s -> {
                com.google.gson.JsonPrimitive r = new com.google.gson.JsonPrimitive(ref(s));
                if (!all.contains(r)) {
                    all.add(r);
                }
            });
        } else if (c != null && c.getItemStack() != null) {
            all.add(ref(c.getItemStack()));
        }
        if (all.size() == 1) {
            return all.get(0);
        }
        return all;
    }

    private String ref(ItemStack stack) {
        String id = OreItems.id(stack);
        if (id == null && stack.getType() == org.bukkit.Material.POTION) {
            // the thirst plugin's boiled water is a renamed water bottle; plain ones are water bottles
            if (stack.getItemMeta() == null || !stack.getItemMeta().hasCustomName()) {
                return "minecraft:water_bottle";
            }
            id = "boiled_water";
        }
        if (id == null) {
            return stack.getType().getKey().toString();
        }
        String ref = OreItems.NS + ":" + id;
        if (!items.containsKey(ref)) {
            JsonObject info = new JsonObject();
            info.addProperty("name", PlainTextComponentSerializer.plainText().serialize(stack.effectiveName()));
            Key model = stack.getData(DataComponentTypes.ITEM_MODEL);
            info.addProperty("model", model != null ? model.asString() : stack.getType().getKey().toString());
            info.addProperty("base", stack.getType().getKey().toString());
            items.put(ref, info);
        }
        return ref;
    }
}
