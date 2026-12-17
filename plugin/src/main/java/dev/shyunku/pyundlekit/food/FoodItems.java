package dev.shyunku.pyundlekit.food;

import dev.shyunku.pyundlekit.ore.OreItems;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.FoodProperties;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.UseRemainder;
import io.papermc.paper.datacomponent.item.consumable.ConsumeEffect;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;

/**
 * Our foods and the cooking pot item (#44). They carry the same id tag as the ore items, so the ore
 * guards keep them out of vanilla recipes too. The base item is netherite scrap without its fire
 * resistance; food, eating and stack size all come from components.
 */
public final class FoodItems {
    public static final String POT = "cooking_pot";

    private final FoodSettings settings;

    public FoodItems(FoodSettings settings) {
        this.settings = settings;
    }

    public FoodSettings.Def def(ItemStack stack) {
        String id = OreItems.id(stack);
        return id == null ? null : settings.foods.get(id);
    }

    public boolean isPot(ItemStack stack) {
        return POT.equals(OreItems.id(stack));
    }

    private static ItemStack base(String id, String name, int amount) {
        ItemStack stack = ItemStack.of(Material.NETHERITE_SCRAP, Math.max(1, amount));
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(OreItems.ID_KEY, PersistentDataType.STRING, id));
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key(OreItems.NS, id));
        stack.setData(DataComponentTypes.ITEM_NAME, Component.text(name));
        stack.unsetData(DataComponentTypes.DAMAGE_RESISTANT);
        return stack;
    }

    public ItemStack pot(int amount) {
        ItemStack stack = base(POT, "조리 냄비", amount);
        stack.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
            line("모닥불·불·마그마 블록 위에 놓고 요리", NamedTextColor.GRAY))));
        return stack;
    }

    public ItemStack create(String id, int amount) {
        FoodSettings.Def def = settings.foods.get(id);
        if (def == null) {
            throw new IllegalArgumentException("unknown food " + id);
        }
        return create(def, amount);
    }

    public ItemStack create(FoodSettings.Def def, int amount) {
        ItemStack stack = base(def.id(), def.name(), amount);
        stack.setData(DataComponentTypes.MAX_STACK_SIZE, def.stack());
        stack.setData(DataComponentTypes.FOOD, FoodProperties.food()
            .nutrition(def.hunger())
            .saturation(def.saturation())
            .canAlwaysEat(def.alwaysEat())
            .build());
        Consumable.Builder use = Consumable.consumable()
            .consumeSeconds(def.eatSeconds())
            .animation(def.drink() ? ItemUseAnimation.DRINK : ItemUseAnimation.EAT)
            .sound(Key.key(def.drink() ? "entity.generic.drink" : "entity.generic.eat"))
            .hasConsumeParticles(!def.drink());
        for (FoodSettings.Effect effect : def.effects()) {
            use.addEffect(ConsumeEffect.applyStatusEffects(
                List.of(new PotionEffect(effect.type(), (int) Math.round(effect.seconds() * 20), effect.level() - 1)),
                (float) (effect.chance() / 100D)));
        }
        stack.setData(DataComponentTypes.CONSUMABLE, use.build());
        if (def.returns() != null) {
            stack.setData(DataComponentTypes.USE_REMAINDER, UseRemainder.useRemainder(ItemStack.of(def.returns())));
        }
        List<Component> lore = new ArrayList<>();
        if (def.thirst() != 0) {
            lore.add(line("갈증 " + (def.thirst() > 0 ? "+" : "") + def.thirst(), def.thirst() > 0 ? NamedTextColor.AQUA : NamedTextColor.GOLD));
        }
        if (def.thirstRelief() > 0) {
            lore.add(line(def.thirstRelief() / 60 + "분간 갈증 소모 절반", NamedTextColor.AQUA));
        }
        if (def.sick() > 0) {
            lore.add(line("가끔 배탈이 남", NamedTextColor.YELLOW));
        }
        if (!lore.isEmpty()) {
            stack.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        }
        return stack;
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }
}
