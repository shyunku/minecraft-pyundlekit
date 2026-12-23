package dev.shyunku.pyundlekit.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.ore.OreItems;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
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

    /**
     * {id, n, name?, ench?, kind?, enchs?, left?}: what the client needs to draw the stack and name it. kind as in
     * {@link #kind}, enchs: ["sharpness:5"] of gear or of a book with several, left: durability in percent if worn.
     */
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
        String kind = kind(stack);
        if (kind != null) {
            view.addProperty("kind", kind);
        }
        var stored = stack.getData(DataComponentTypes.STORED_ENCHANTMENTS);
        List<String> enchantments = enchantments(kind == null && stored != null ? stored.enchantments() : stack.getEnchantments());
        if (!enchantments.isEmpty()) {
            JsonArray list = new JsonArray();
            enchantments.forEach(list::add);
            view.add("enchs", list);
        }
        int left = left(stack);
        if (left < 100) {
            view.addProperty("left", left);
        }
        return view;
    }

    public static JsonArray views(List<ItemStack> stacks) {
        JsonArray array = new JsonArray();
        stacks.forEach(stack -> array.add(view(stack)));
        return array;
    }

    /** A shulker box or bundle with items in it: never taken as payment, its contents would go along unseen. */
    private static boolean filled(ItemStack stack) {
        var box = stack.getData(DataComponentTypes.CONTAINER);
        var bundle = stack.getData(DataComponentTypes.BUNDLE_CONTENTS);
        return box != null && box.contents().stream().anyMatch(item -> !item.isEmpty()) || bundle != null && !bundle.contents().isEmpty();
    }

    // ---------------------------------------------------------------- paying for a market offer

    /**
     * Which potion, arrow or book it is: "strong_swiftness", "sharpness:5". Null for any other item, and for one that
     * a want cannot name: a potion with effects or a colour of its own, a book with several enchantments.
     */
    static String kind(ItemStack stack) {
        if (stack.getType() == Material.ENCHANTED_BOOK) {
            var stored = stack.getData(DataComponentTypes.STORED_ENCHANTMENTS);
            return stored == null || stored.enchantments().size() != 1 ? null : enchantments(stored.enchantments()).getFirst();
        }
        var potion = stack.getData(DataComponentTypes.POTION_CONTENTS);
        return potion == null || potion.potion() == null || potion.customColor() != null || !potion.customEffects().isEmpty()
            || !MarketWants.kinded(itemId(stack)) ? null : shortKey(potion.potion().getKey());
    }

    /** ["sharpness:5"]. */
    private static List<String> enchantments(Map<Enchantment, Integer> enchantments) {
        return enchantments.entrySet().stream().map(entry -> shortKey(entry.getKey().getKey()) + ":" + entry.getValue()).sorted().toList();
    }

    private static String shortKey(NamespacedKey key) {
        return key.getNamespace().equals(NamespacedKey.MINECRAFT) ? key.getKey() : key.toString();
    }

    static boolean wears(ItemStack stack) {
        Integer max = stack.getData(DataComponentTypes.MAX_DAMAGE);
        return max != null && max > 0 && !stack.hasData(DataComponentTypes.UNBREAKABLE);
    }

    /** Durability in percent, 100 if it does not wear. */
    private static int left(ItemStack stack) {
        Integer damage = stack.getData(DataComponentTypes.DAMAGE);
        return damage == null || !wears(stack) ? 100 : MarketWants.left(damage, stack.getData(DataComponentTypes.MAX_DAMAGE));
    }

    /**
     * What the player can pay with from the 36 main slots. Enchanted gear is never taken: a want cannot ask for it,
     * so neither side would know.
     */
    private static List<MarketWants.Held> held(Player player) {
        List<MarketWants.Held> held = new ArrayList<>();
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack != null && !stack.getType().isAir() && !filled(stack) && stack.getEnchantments().isEmpty()) {
                boolean named = stack.hasItemMeta() && stack.getItemMeta().hasDisplayName();
                held.add(new MarketWants.Held(slot, itemId(stack), kind(stack), left(stack), stack.getAmount(), named));
            }
        }
        return held;
    }

    static boolean has(Player player, List<MarketWants.Want> wants) {
        return MarketWants.plan(held(player), wants) != null;
    }

    /** Removes the wanted items and returns what was taken. Call has() first. */
    static List<ItemStack> take(Player player, List<MarketWants.Want> wants) {
        PlayerInventory inventory = player.getInventory();
        List<ItemStack> taken = new ArrayList<>();
        MarketWants.plan(held(player), wants).forEach((slot, use) -> {
            ItemStack stack = inventory.getItem(slot);
            ItemStack part = stack.clone();
            part.setAmount(use);
            taken.add(part);
            stack.setAmount(stack.getAmount() - use);
            inventory.setItem(slot, stack.getAmount() <= 0 ? null : stack);
        });
        return taken;
    }
}
