package dev.shyunku.pyundlekit.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Item stacks to and from stored text, plus the small JSON view the client draws. */
public final class ItemCodec {
    private ItemCodec() {
    }

    public static String encode(ItemStack stack) {
        return Base64.getEncoder().encodeToString(stack.serializeAsBytes());
    }

    public static ItemStack decode(String text) {
        return ItemStack.deserializeBytes(Base64.getDecoder().decode(text));
    }

    /** {id, n, name?}: what the client needs to draw the stack and name it. */
    public static JsonObject view(ItemStack stack) {
        JsonObject view = new JsonObject();
        view.addProperty("id", stack.getType().getKey().toString());
        view.addProperty("n", stack.getAmount());
        if (stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()) {
            view.addProperty("name", PlainTextComponentSerializer.plainText().serialize(stack.getItemMeta().displayName()));
        }
        if (stack.hasItemMeta() && stack.getItemMeta().hasEnchants()) {
            view.addProperty("ench", true);
        }
        return view;
    }

    public static JsonArray views(List<ItemStack> stacks) {
        JsonArray array = new JsonArray();
        stacks.forEach(stack -> array.add(view(stack)));
        return array;
    }

    /** "다이아몬드 ×5, 철 주괴 ×32" style summary for logs and chat (vanilla item keys, client translates). */
    public static String summary(List<ItemStack> stacks) {
        Map<Material, Integer> counts = new java.util.LinkedHashMap<>();
        for (ItemStack stack : stacks) {
            counts.merge(stack.getType(), stack.getAmount(), Integer::sum);
        }
        List<String> parts = new ArrayList<>();
        counts.forEach((material, count) -> parts.add(material.getKey().getKey() + " ×" + count));
        return String.join(", ", parts);
    }

    // ---------------------------------------------------------------- wanted items (material + count)

    public record Want(Material material, int count) {
    }

    public static JsonArray wantJson(List<Want> wants) {
        JsonArray array = new JsonArray();
        for (Want want : wants) {
            JsonObject item = new JsonObject();
            item.addProperty("id", want.material().getKey().toString());
            item.addProperty("n", want.count());
            array.add(item);
        }
        return array;
    }

    public static List<Want> parseWant(JsonArray array) {
        List<Want> wants = new ArrayList<>();
        Map<Material, Integer> merged = new java.util.LinkedHashMap<>();
        for (var element : array) {
            JsonObject item = element.getAsJsonObject();
            Material material = Material.matchMaterial(item.get("id").getAsString());
            int count = item.get("n").getAsInt();
            if (material == null || !material.isItem() || material.isAir() || count <= 0) {
                continue;
            }
            merged.merge(material, count, Integer::sum);
        }
        merged.forEach((material, count) -> wants.add(new Want(material, Math.min(count, 64 * 36))));
        return wants;
    }

    /**
     * How many of each material the player carries in the 36 main slots. Our items (ores, food, guns) sit on
     * netherite bases and never count as the vanilla item a want names.
     */
    public static Map<Material, Integer> carried(Player player) {
        Map<Material, Integer> counts = new HashMap<>();
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack != null && !stack.getType().isAir() && OreItems.id(stack) == null) {
                counts.merge(stack.getType(), stack.getAmount(), Integer::sum);
            }
        }
        return counts;
    }

    public static boolean has(Player player, List<Want> wants) {
        Map<Material, Integer> counts = carried(player);
        return wants.stream().allMatch(want -> counts.getOrDefault(want.material(), 0) >= want.count());
    }

    /** Removes the wanted items, plain stacks first; returns what was taken. Call has() first. */
    public static List<ItemStack> take(Player player, List<Want> wants) {
        PlayerInventory inventory = player.getInventory();
        List<ItemStack> taken = new ArrayList<>();
        for (Want want : wants) {
            int left = want.count();
            for (int pass = 0; pass < 2 && left > 0; pass++) {
                for (int slot = 0; slot < 36 && left > 0; slot++) {
                    ItemStack stack = inventory.getItem(slot);
                    if (stack == null || stack.getType() != want.material() || OreItems.id(stack) != null) {
                        continue;
                    }
                    boolean plain = !stack.hasItemMeta() || !stack.getItemMeta().hasEnchants() && !stack.getItemMeta().hasDisplayName();
                    if (pass == 0 && !plain) {
                        continue;
                    }
                    int use = Math.min(left, stack.getAmount());
                    ItemStack part = stack.clone();
                    part.setAmount(use);
                    taken.add(part);
                    stack.setAmount(stack.getAmount() - use);
                    inventory.setItem(slot, stack.getAmount() <= 0 ? null : stack);
                    left -= use;
                }
            }
        }
        return taken;
    }
}
