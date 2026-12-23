package dev.shyunku.pyundlekit.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.ore.OreItems;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Item stacks to and from stored text, plus the small JSON view the client draws. */
public final class ItemCodec {
    /** Boiled water carries only the thirst plugin's marker, not the item id tag. */
    private static final NamespacedKey BOILED = new NamespacedKey(OreItems.NS, "boiled_water");

    private ItemCodec() {
    }

    public static String encode(ItemStack stack) {
        return Base64.getEncoder().encodeToString(stack.serializeAsBytes());
    }

    public static ItemStack decode(String text) {
        return ItemStack.deserializeBytes(Base64.getDecoder().decode(text));
    }

    /** "minecraft:diamond", or "pyundlekit:jerky" for one of our items, which sit on vanilla bases. */
    public static String itemId(ItemStack stack) {
        String ours = OreItems.id(stack);
        if (ours == null && stack.hasItemMeta() && stack.getItemMeta().getPersistentDataContainer().has(BOILED)) {
            ours = BOILED.getKey();
        }
        return ours == null ? stack.getType().getKey().toString() : OreItems.NS + ":" + ours;
    }

    /** {id, n, name?}: what the client needs to draw the stack and name it. */
    public static JsonObject view(ItemStack stack) {
        JsonObject view = new JsonObject();
        String id = itemId(stack);
        view.addProperty("id", id);
        view.addProperty("n", stack.getAmount());
        if (stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()) {
            view.addProperty("name", PlainTextComponentSerializer.plainText().serialize(stack.getItemMeta().displayName()));
        } else if (id.startsWith(OreItems.NS + ":")) {
            view.addProperty("name", PlainTextComponentSerializer.plainText().serialize(stack.effectiveName()));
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

    // ---------------------------------------------------------------- wanted items (item id + count)

    /** id as {@link #itemId} gives it. */
    public record Want(String id, int count) {
    }

    /** [{id, n, name?}]; name gives the name of one of our items, which the client cannot look up itself. */
    public static JsonArray wantJson(List<Want> wants, Function<String, String> name) {
        JsonArray array = new JsonArray();
        for (Want want : wants) {
            JsonObject item = new JsonObject();
            item.addProperty("id", want.id());
            item.addProperty("n", want.count());
            if (want.id().startsWith(OreItems.NS + ":")) {
                item.addProperty("name", name.apply(want.id()));
            }
            array.add(item);
        }
        return array;
    }

    public static List<Want> parseWant(JsonArray array) {
        List<Want> wants = new ArrayList<>();
        Map<String, Integer> merged = new java.util.LinkedHashMap<>();
        for (var element : array) {
            JsonObject item = element.getAsJsonObject();
            String id = wantId(item.get("id").getAsString());
            int count = item.get("n").getAsInt();
            if (id == null || count <= 0) {
                continue;
            }
            merged.merge(id, count, Integer::sum);
        }
        merged.forEach((id, count) -> wants.add(new Want(id, Math.min(count, 64 * 36))));
        return wants;
    }

    private static String wantId(String raw) {
        if (raw.startsWith(OreItems.NS + ":")) {
            return raw;
        }
        Material material = Material.matchMaterial(raw);
        return material == null || !material.isItem() || material.isAir() ? null : material.getKey().toString();
    }

    /** A shulker box or bundle with items in it: never taken as payment, its contents would go along unseen. */
    private static boolean filled(ItemStack stack) {
        var box = stack.getData(DataComponentTypes.CONTAINER);
        var bundle = stack.getData(DataComponentTypes.BUNDLE_CONTENTS);
        return box != null && box.contents().stream().anyMatch(item -> !item.isEmpty()) || bundle != null && !bundle.contents().isEmpty();
    }

    /**
     * A want names an item as new: worn gear does not pass for it, and enchanted gear is not taken by mistake. The
     * window can only show the plain item, so neither side would know.
     */
    private static boolean countsAsNew(ItemStack stack) {
        Integer damage = stack.getData(DataComponentTypes.DAMAGE);
        return (damage == null || damage <= 0) && stack.getEnchantments().isEmpty();
    }

    /** How many of each item the player can pay with from the 36 main slots. */
    public static Map<String, Integer> carried(Player player) {
        Map<String, Integer> counts = new HashMap<>();
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack != null && !stack.getType().isAir() && !filled(stack) && countsAsNew(stack)) {
                counts.merge(itemId(stack), stack.getAmount(), Integer::sum);
            }
        }
        return counts;
    }

    public static boolean has(Player player, List<Want> wants) {
        Map<String, Integer> counts = carried(player);
        return wants.stream().allMatch(want -> counts.getOrDefault(want.id(), 0) >= want.count());
    }

    /** Removes the wanted items, unnamed stacks first; returns what was taken. Call has() first. */
    public static List<ItemStack> take(Player player, List<Want> wants) {
        PlayerInventory inventory = player.getInventory();
        List<ItemStack> taken = new ArrayList<>();
        for (Want want : wants) {
            int left = want.count();
            for (int pass = 0; pass < 2 && left > 0; pass++) {
                for (int slot = 0; slot < 36 && left > 0; slot++) {
                    ItemStack stack = inventory.getItem(slot);
                    if (stack == null || stack.getType().isAir() || !itemId(stack).equals(want.id()) || filled(stack)
                        || !countsAsNew(stack)) {
                        continue;
                    }
                    boolean plain = !stack.hasItemMeta() || !stack.getItemMeta().hasDisplayName();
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
