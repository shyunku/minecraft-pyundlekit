package dev.shyunku.pyundlekit;

import dev.shyunku.pyundlekit.boss.BossItems;
import dev.shyunku.pyundlekit.boss.BossKind;
import dev.shyunku.pyundlekit.food.FoodItems;
import dev.shyunku.pyundlekit.gun.GunItems;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.bukkit.inventory.ItemStack;

/**
 * Every item of ours by its id (the pyundlekit:item tag, shown as pyundlekit:&lt;id&gt; in F3+H tooltips), for
 * /pyundle give and the boss reward tables. Ids are the ones the items already carry.
 */
public final class PyundleItems {
    private final PyundleKitPlugin plugin;

    PyundleItems(PyundleKitPlugin plugin) {
        this.plugin = plugin;
    }

    public List<String> ids() {
        TreeSet<String> ids = new TreeSet<>(OreItems.defs().keySet());
        if (plugin.getFoodService() != null) {
            ids.addAll(plugin.getFoodService().foodIds());
            ids.add(FoodItems.POT);
        }
        if (plugin.getThirstService() != null) {
            ids.add("boiled_water");
        }
        if (plugin.getGunService() != null) {
            ids.addAll(List.of(GunItems.PISTOL, GunItems.PART, GunItems.CYLINDER, GunItems.BULLET));
        }
        for (BossKind kind : BossKind.ALL) {
            ids.add(kind.sealId());
            ids.add(kind.id() + "_trophy");
        }
        ids.addAll(List.of("gravekeeper_lantern", "ember_furnace", "void_pearl"));
        ids.addAll(dev.shyunku.pyundlekit.boss.EliteItems.ids());
        return new ArrayList<>(ids);
    }

    /** Stacks for count of the item (several when it does not stack), or an empty list if the id is unknown. */
    public List<ItemStack> create(String id, int count) {
        String key = id.startsWith(OreItems.NS + ":") ? id.substring(OreItems.NS.length() + 1) : id;
        ItemStack probe = one(key, 1);
        if (probe == null) {
            return List.of();
        }
        int max = Math.max(1, probe.getMaxStackSize());
        List<ItemStack> out = new ArrayList<>();
        for (int left = Math.max(1, count); left > 0; left -= max) {
            int n = Math.min(max, left);
            ItemStack stack = one(key, n);
            stack.setAmount(n);
            out.add(stack);
        }
        return out;
    }

    /** One stack of the item (amount as given where the maker takes one), or null. */
    public ItemStack one(String key, int count) {
        if (OreItems.defs().containsKey(key)) {
            return OreItems.create(key, count);
        }
        var food = plugin.getFoodService();
        if (food != null) {
            if (key.equals(FoodItems.POT)) {
                return food.items().pot(count);
            }
            if (food.foodIds().contains(key)) {
                return food.items().create(key, count);
            }
        }
        if (key.equals("boiled_water") && plugin.getThirstService() != null) {
            return plugin.getThirstService().boiledWater(count);
        }
        var gun = plugin.getGunService();
        if (gun != null) {
            switch (key) {
                case GunItems.PISTOL -> {
                    return gun.items().pistol();
                }
                case GunItems.PART -> {
                    return gun.items().part(count);
                }
                case GunItems.CYLINDER -> {
                    return gun.items().cylinder(count);
                }
                case GunItems.BULLET -> {
                    return gun.items().bullet(count);
                }
                default -> {
                }
            }
        }
        for (BossKind kind : BossKind.ALL) {
            if (key.equals(kind.sealId())) {
                ItemStack seal = BossItems.seal(kind);
                seal.setAmount(Math.max(1, Math.min(count, seal.getMaxStackSize())));
                return seal;
            }
            if (key.equals(kind.id() + "_trophy")) {
                return BossItems.trophy(kind);
            }
        }
        if (dev.shyunku.pyundlekit.boss.EliteItems.has(key)) {
            return dev.shyunku.pyundlekit.boss.EliteItems.create(key, count);
        }
        return switch (key) {
            case "gravekeeper_lantern" -> BossItems.gravekeeperLantern();
            case "ember_furnace" -> BossItems.emberFurnace();
            case "void_pearl" -> BossItems.voidPearl();
            default -> null;
        };
    }
}
