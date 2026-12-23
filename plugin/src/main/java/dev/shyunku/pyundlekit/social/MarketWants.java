package dev.shyunku.pyundlekit.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * What a market offer wants, and which of a player's items pay for it (#75). Nothing here needs a running
 * server. The mod counts by the same rule (ItemKinds and PyundleMenuScreen.enough).
 */
final class MarketWants {
    /** Items that come in kinds: a want has to name one. */
    private static final Set<String> KINDED = Set.of("minecraft:potion", "minecraft:splash_potion", "minecraft:lingering_potion",
        "minecraft:tipped_arrow", "minecraft:enchanted_book");
    /** The least durability in percent a want can ask for; 100 is new, 0 takes any. */
    private static final Set<Integer> DURABILITY = Set.of(100, 75, 50, 0);
    private static final int NEW = 100;
    private static final int MAX_COUNT = 64 * 36;

    private MarketWants() {
    }

    /**
     * id as {@link ItemCodec#itemId} gives it. kind: "strong_swiftness" of a potion or arrow, "sharpness:5" of a
     * book, null for everything else. dur: the least durability in percent.
     */
    record Want(String id, String kind, int dur, int count) {
        /** A potion, arrow or book from before 0.14, which does not say which kind it wants. */
        boolean unclear() {
            return kind == null && kinded(id);
        }

        Want withCount(int count) {
            return new Want(id, kind, dur, count);
        }
    }

    /** A stack the player could pay with. left: its durability in percent, 100 if it does not wear. */
    record Held(int slot, String id, String kind, int left, int count, boolean named) {
    }

    static boolean kinded(String id) {
        return KINDED.contains(id);
    }

    /** Durability in whole percent; 100 only when nothing is worn off. */
    static int left(int damage, int max) {
        return max <= 0 ? NEW : (int) ((long) Math.clamp(max - damage, 0, max) * 100 / max);
    }

    /** [{id, n, kind?, dur?, name?}]: dur of an item that wears; name of one of our items, which the client cannot look up itself. */
    static JsonArray json(List<Want> wants, Predicate<String> wears, Function<String, String> name) {
        JsonArray array = new JsonArray();
        for (Want want : wants) {
            JsonObject item = new JsonObject();
            item.addProperty("id", want.id());
            item.addProperty("n", want.count());
            if (want.kind() != null) {
                item.addProperty("kind", want.kind());
            }
            if (wears.test(want.id())) {
                item.addProperty("dur", want.dur());
            }
            if (want.id().startsWith(OreItems.NS + ":")) {
                item.addProperty("name", name.apply(want.id()));
            }
            array.add(item);
        }
        return array;
    }

    /** Equal wants (id, kind and durability) become one. Whether the items exist is not looked at. */
    static List<Want> parse(JsonArray array) {
        Map<Want, Integer> merged = new LinkedHashMap<>();
        for (JsonElement element : array) {
            JsonObject item = element.getAsJsonObject();
            String raw = item.get("id").getAsString().toLowerCase(Locale.ROOT);
            String id = raw.contains(":") ? raw : "minecraft:" + raw;
            int count = item.get("n").getAsInt();
            if (count <= 0) {
                continue;
            }
            String kind = kinded(id) && item.has("kind") ? item.get("kind").getAsString() : null;
            int dur = item.has("dur") ? item.get("dur").getAsInt() : NEW;
            merged.merge(new Want(id, kind, DURABILITY.contains(dur) ? dur : NEW, 0), Math.min(count, MAX_COUNT), Integer::sum);
        }
        List<Want> wants = new ArrayList<>();
        merged.forEach((want, count) -> wants.add(want.withCount(Math.min(count, MAX_COUNT))));
        return wants;
    }

    /**
     * How many to take from which slot, or null if the player does not have it all. Of the stacks that fit, unnamed
     * ones go first, then the most worn. The strictest want of an item picks first, so that a new sword is not used
     * up for a want that takes a worn one.
     */
    static Map<Integer, Integer> plan(List<Held> held, List<Want> wants) {
        Map<Integer, Integer> plan = new LinkedHashMap<>();
        List<Want> strictFirst = wants.stream().sorted(Comparator.comparingInt(Want::dur).reversed()).toList();
        List<Held> order = held.stream().sorted(Comparator.comparing(Held::named).thenComparingInt(Held::left).thenComparingInt(Held::slot)).toList();
        for (Want want : strictFirst) {
            int missing = want.count();
            if (want.unclear()) {
                return null;
            }
            for (Held stack : order) {
                int free = stack.count() - plan.getOrDefault(stack.slot(), 0);
                if (missing == 0 || free <= 0 || !stack.id().equals(want.id()) || !Objects.equals(stack.kind(), want.kind()) || stack.left() < want.dur()) {
                    continue;
                }
                int use = Math.min(free, missing);
                plan.merge(stack.slot(), use, Integer::sum);
                missing -= use;
            }
            if (missing > 0) {
                return null;
            }
        }
        return plan;
    }
}
