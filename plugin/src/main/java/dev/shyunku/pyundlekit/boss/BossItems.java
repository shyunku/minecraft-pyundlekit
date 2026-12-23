package dev.shyunku.pyundlekit.boss;

import dev.shyunku.pyundlekit.ore.OreItems;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import io.papermc.paper.datacomponent.item.ItemLore;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Boss items (#36.5): summon seals, first-kill trophies and boss drops. They carry the shared item id tag, so the
 * ore guards keep them out of vanilla recipes. Until the client mod has their art they borrow a vanilla look.
 */
public final class BossItems {
    private BossItems() {
    }

    public static ItemStack seal(BossKind kind) {
        ItemStack stack = base(kind.sealId(), kind.label() + " 소환 인장", Material.NETHERITE_SCRAP, OreItems.NS + ":" + kind.sealId());
        stack.setData(DataComponentTypes.MAX_STACK_SIZE, 16);
        stack.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        stack.setData(DataComponentTypes.LORE, lore(
            "우클릭하면 " + kind.subject() + " 있는 아레나로 들어갑니다.",
            "혼자 잡기는 어렵습니다. 파티를 맺고 파티장이 쓰세요."));
        return stack;
    }

    /** First-kill trophy: worn on the head as decoration. */
    public static ItemStack trophy(BossKind kind) {
        ItemStack stack = base(kind.id() + "_trophy", kind.label() + " 트로피", Material.NETHERITE_SCRAP, OreItems.NS + ":" + kind.id() + "_trophy");
        stack.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        stack.setData(DataComponentTypes.EQUIPPABLE, Equippable.equippable(EquipmentSlot.HEAD).build());
        stack.setData(DataComponentTypes.LORE, lore(kind.object() + " 처음 쓰러뜨린 기념입니다.", "머리에 쓸 수 있습니다."));
        return stack;
    }

    /** The Gravekeeper's lantern: placed, natural hostile spawns within 32 blocks are halved (BossBlocks). */
    public static ItemStack gravekeeperLantern() {
        ItemStack stack = unique("gravekeeper_lantern", "그레이브키퍼 등불", Material.SOUL_LANTERN);
        stack.setData(DataComponentTypes.LORE, lore("놓아 두면 반경 32칸에 적대 몹이 절반만 생깁니다.",
            "여러 개를 겹쳐 놓아도 한 번만 적용됩니다.", "그레이브키퍼에게서만 얻을 수 있습니다."));
        return stack;
    }

    /** The Ember Lord's furnace: burns without fuel at vanilla speed (BossBlocks). */
    public static ItemStack emberFurnace() {
        ItemStack stack = unique("ember_furnace", "잿불 화로", Material.FURNACE);
        stack.setData(DataComponentTypes.LORE, lore("연료 없이 계속 탑니다. 용광로·훈연기만큼 빠르고,", "화로·용광로·훈연기로 굽는 것은 모두 구울 수 있습니다.",
            "신더 타이탄에게서만 얻을 수 있습니다."));
        return stack;
    }

    /** The Void Hunter's pearl: an ender pearl that is not used up, 15 s between throws (BossBlocks). */
    public static ItemStack voidPearl() {
        ItemStack stack = unique(BossBlocks.PEARL, "공허 진주", Material.ENDER_PEARL);
        stack.setData(DataComponentTypes.USE_COOLDOWN, io.papermc.paper.datacomponent.item.UseCooldown.useCooldown(15f)
            .cooldownGroup(Key.key(OreItems.NS, BossBlocks.PEARL)).build());
        stack.setData(DataComponentTypes.LORE, lore("던져도 사라지지 않는 엔더 진주입니다. 15초마다 던질 수 있습니다.",
            "보이드 리퍼에게서만 얻을 수 있습니다."));
        return stack;
    }

    /** The unique drop of a boss (25% each kill). */
    public static ItemStack unique(BossKind kind) {
        if (kind == BossKind.GRAVEKEEPER) {
            return gravekeeperLantern();
        }
        return kind == BossKind.EMBER_LORD ? emberFurnace() : voidPearl();
    }

    /** Own art from the client mod (pyundlekit:<id>) on the base item. */
    private static ItemStack unique(String id, String name, Material material) {
        ItemStack stack = ItemStack.of(material);
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(OreItems.ID_KEY, PersistentDataType.STRING, id));
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key(OreItems.NS, id));
        stack.setData(DataComponentTypes.ITEM_NAME, Component.text(name, NamedTextColor.GOLD));
        stack.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        return stack;
    }

    public static BossKind sealKind(ItemStack stack) {
        String id = OreItems.id(stack);
        if (id == null || !id.endsWith("_seal")) {
            return null;
        }
        return BossKind.of(id.substring(0, id.length() - "_seal".length()));
    }

    private static ItemStack base(String id, String name, Material material, String look) {
        ItemStack stack = ItemStack.of(material);
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(OreItems.ID_KEY, PersistentDataType.STRING, id));
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key(look));
        stack.setData(DataComponentTypes.ITEM_NAME, Component.text(name));
        stack.unsetData(DataComponentTypes.DAMAGE_RESISTANT);
        return stack;
    }

    private static ItemLore lore(String... lines) {
        List<Component> list = new ArrayList<>();
        for (String line : lines) {
            list.add(Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        }
        return ItemLore.lore(list);
    }
}
