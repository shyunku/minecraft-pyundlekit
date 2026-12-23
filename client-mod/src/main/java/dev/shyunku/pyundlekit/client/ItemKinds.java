package dev.shyunku.pyundlekit.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * Kinds of potions, tipped arrows and enchanted books, and durability, as the server's market data writes them
 * (#75): "strong_swiftness", "sharpness:5", percent. The server's side is MarketWants and ItemCodec; both have to
 * count the same stacks.
 */
final class ItemKinds {
    private static final String BOOK = "minecraft:enchanted_book";
    private static final Set<String> KINDED = Set.of("minecraft:potion", "minecraft:splash_potion", "minecraft:lingering_potion",
        "minecraft:tipped_arrow", BOOK);
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    private ItemKinds() {
    }

    /** Whether the item comes in kinds, so that a want has to name one. */
    static boolean kinded(String id) {
        return KINDED.contains(id);
    }

    /**
     * The kind of a stack; empty for any other item, and for one a want cannot name: a potion with effects or a colour
     * of its own, a book with several enchantments.
     */
    static String of(ItemStack stack) {
        if (!kinded(ItemIds.of(stack))) {
            return "";
        }
        ItemEnchantments stored = stack.get(DataComponents.STORED_ENCHANTMENTS);
        if (stored != null) {
            return stored.entrySet().size() != 1 ? "" : stored.entrySet().stream()
                .map(entry -> key(entry.getKey()) + ":" + entry.getIntValue()).findFirst().orElse("");
        }
        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
        return potion == null || potion.customColor().isPresent() || !potion.customEffects().isEmpty() ? "" : potion.potion().map(ItemKinds::key).orElse("");
    }

    private static String key(Holder<?> holder) {
        return holder.unwrapKey().map(key -> key.identifier().getNamespace().equals("minecraft") ? key.identifier().getPath() : key.identifier().toString()).orElse("");
    }

    /** Every kind of the item that survival can give, in the order of the creative search. */
    static List<String> all(String id) {
        var level = Minecraft.getInstance().level;
        List<String> kinds = new ArrayList<>();
        if (id.equals(BOOK)) {
            level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().forEach(enchantment -> {
                for (int i = enchantment.value().getMinLevel(); i <= enchantment.value().getMaxLevel(); i++) {
                    kinds.add(key(enchantment) + ":" + i);
                }
            });
        } else {
            BuiltInRegistries.POTION.listElements().filter(potion -> potion.value().isEnabled(level.enabledFeatures()))
                .map(ItemKinds::key).filter(kind -> !kind.equals("luck")).forEach(kinds::add);
        }
        return kinds;
    }

    /** The potion, arrow or book itself; empty if there is no such kind. */
    static ItemStack stack(String id, String kind) {
        if (id.equals(BOOK)) {
            return enchantment(kind).map(EnchantmentHelper::createBook).orElse(ItemStack.EMPTY);
        }
        Identifier key = Identifier.tryParse(kind);
        Optional<Holder.Reference<net.minecraft.world.item.alchemy.Potion>> potion = key == null ? Optional.empty() : BuiltInRegistries.POTION.get(key);
        return potion.map(holder -> PotionContents.createItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)), holder)).orElse(ItemStack.EMPTY);
    }

    private static Optional<EnchantmentInstance> enchantment(String text) {
        int colon = text.lastIndexOf(':');
        Identifier key = colon <= 0 ? null : Identifier.tryParse(text.substring(0, colon));
        var level = Minecraft.getInstance().level;
        if (key == null || level == null || !text.substring(colon + 1).matches("[1-9]\\d{0,2}")) {
            return Optional.empty();
        }
        Optional<Holder.Reference<Enchantment>> enchantment = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key);
        return enchantment.map(holder -> new EnchantmentInstance(holder, Integer.parseInt(text.substring(colon + 1))));
    }

    /** Puts the enchantments ("sharpness:5") on a stack; on a book they are the stored ones. */
    static void enchant(ItemStack stack, List<String> enchantments) {
        EnchantmentHelper.updateEnchantments(stack, all -> enchantments.forEach(text ->
            enchantment(text).ifPresent(one -> all.set(one.enchantment(), one.level()))));
    }

    /** Durability in whole percent; 100 if nothing is worn off or it does not wear. */
    static int left(ItemStack stack) {
        int max = stack.getMaxDamage();
        return stack.isDamageableItem() ? (int) ((long) Math.clamp(max - stack.getDamageValue(), 0, max) * 100 / max) : 100;
    }

    /** Gives a stack to draw the bar of worn gear; at 0 % a last bit of it stays, or it would look like an empty line. */
    static void drawWorn(ItemStack stack, int left) {
        if (left < 100) {
            stack.set(DataComponents.MAX_DAMAGE, 100);
            stack.set(DataComponents.DAMAGE, 100 - Math.max(4, left));
        }
    }

    /** The effects or enchantments as the item's own tooltip shows them. */
    static List<Component> lines(ItemStack stack) {
        List<Component> lines = new ArrayList<>();
        var context = Item.TooltipContext.of(Minecraft.getInstance().level);
        if (stack.get(DataComponents.POTION_CONTENTS) instanceof PotionContents potion) {
            potion.addToTooltip(context, lines::add, TooltipFlag.NORMAL, stack);
        }
        if (stack.get(DataComponents.STORED_ENCHANTMENTS) instanceof ItemEnchantments stored) {
            stored.addToTooltip(context, lines::add, TooltipFlag.NORMAL, stack);
        }
        stack.getEnchantments().addToTooltip(context, lines::add, TooltipFlag.NORMAL, stack);
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).getString().isBlank()) {
                // what the potion does to the attributes follows
                return new ArrayList<>(lines.subList(0, i));
            }
        }
        return lines;
    }

    /** The lines to search in: "날카로움 V 날카로움 5". */
    static String words(ItemStack stack) {
        StringBuilder words = new StringBuilder();
        for (Component line : lines(stack)) {
            String text = line.getString();
            words.append(text).append(' ');
            for (int i = 0; i < ROMAN.length; i++) {
                if ((text + " ").contains(" " + ROMAN[i] + " ")) {
                    words.append((text + " ").replace(" " + ROMAN[i] + " ", " " + (i + 1) + " "));
                }
            }
        }
        return words.toString().toLowerCase(Locale.ROOT);
    }

    /** What a want says about durability; least as the server sends it. */
    static String limit(int least) {
        return least >= 100 ? "내구도 100% (새것)" : least > 0 ? "내구도 " + least + "% 이상" : "내구도 상관없음";
    }
}
