package dev.shyunku.pyundlekit.boss;

import dev.shyunku.pyundlekit.ore.OreItems;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Seal materials (#36.4): one per elite mob, and the dragon scale. They only go into summon seals (the scale also
 * mends elytra). Their art lives in the client mod (pyundlekit:item/<id>).
 */
public final class EliteItems {
    public static final String ROTTEN_HEART = "rotten_heart";
    public static final String UNSTABLE_GUNPOWDER = "unstable_gunpowder";
    public static final String MARKSMAN_FEATHER = "marksman_feather";
    public static final String TOUGH_WEB = "tough_web";
    public static final String DEEP_SCALE = "deep_scale";
    public static final String GLOWING_ROD = "glowing_rod";
    public static final String DRAGON_SCALE = "dragon_scale";

    private record Def(String name, String look, String from) {
    }

    private static final Map<String, Def> DEFS = new LinkedHashMap<>();

    static {
        DEFS.put(ROTTEN_HEART, new Def("썩은 심장", "minecraft:rotten_flesh", "광전사 좀비"));
        DEFS.put(UNSTABLE_GUNPOWDER, new Def("불안정한 화약", "minecraft:gunpowder", "대폭발 크리퍼"));
        DEFS.put(MARKSMAN_FEATHER, new Def("명사수의 깃", "minecraft:feather", "명사수 해골"));
        DEFS.put(TOUGH_WEB, new Def("질긴 거미줄", "minecraft:string", "도약 거미"));
        DEFS.put(DEEP_SCALE, new Def("심해 비늘", "minecraft:prismarine_shard", "심해 드라운드"));
        DEFS.put(GLOWING_ROD, new Def("백열 막대", "minecraft:blaze_rod", "폭주 블레이즈"));
        DEFS.put(DRAGON_SCALE, new Def("드래곤 비늘", "minecraft:phantom_membrane", "엔더 드래곤"));
    }

    private EliteItems() {
    }

    public static List<String> ids() {
        return new ArrayList<>(DEFS.keySet());
    }

    public static boolean has(String id) {
        return DEFS.containsKey(id);
    }

    public static ItemStack create(String id, int amount) {
        Def def = DEFS.get(id);
        if (def == null) {
            throw new IllegalArgumentException("unknown seal material " + id);
        }
        ItemStack stack = ItemStack.of(Material.NETHERITE_SCRAP, Math.max(1, amount));
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(OreItems.ID_KEY, PersistentDataType.STRING, id));
        // own art in the client mod since 2026-12-21; the vanilla look stays as the fallback note in DEFS
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key(OreItems.NS, id));
        stack.setData(DataComponentTypes.ITEM_NAME, Component.text(def.name()));
        stack.setData(DataComponentTypes.MAX_STACK_SIZE, 64);
        stack.unsetData(DataComponentTypes.DAMAGE_RESISTANT);
        List<Component> lore = new ArrayList<>();
        if (id.equals(DRAGON_SCALE)) {
            lore.add(line(def.from() + "에게서 얻는 보스 소환 인장 재료입니다."));
            lore.add(line("모루에서 겉날개를 고칠 수도 있습니다."));
        } else {
            // what it makes is left for players to find out (owner 2026-12-22)
            lore.add(line("특수 조합 재료"));
        }
        stack.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        return stack;
    }

    /** One made with an older tooltip, given back as made now; null when it is not a seal material or is current. */
    public static ItemStack fresh(ItemStack s) {
        if (s == null || s.isEmpty()) {
            return null;
        }
        String id = OreItems.id(s);
        if (id == null || !DEFS.containsKey(id)) {
            return null;
        }
        ItemStack now = create(id, s.getAmount());
        return java.util.Objects.equals(now.getData(DataComponentTypes.LORE), s.getData(DataComponentTypes.LORE)) ? null : now;
    }

    private static Component line(String text) {
        return Component.text(text, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }
}
