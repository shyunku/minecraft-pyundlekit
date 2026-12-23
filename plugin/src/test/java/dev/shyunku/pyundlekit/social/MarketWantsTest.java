package dev.shyunku.pyundlekit.social;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.shyunku.pyundlekit.social.MarketWants.Held;
import dev.shyunku.pyundlekit.social.MarketWants.Want;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MarketWantsTest {
    private static final String SWORD = "minecraft:diamond_sword";
    private static final String POTION = "minecraft:potion";
    private static final String BOOK = "minecraft:enchanted_book";

    private static List<Want> parse(String json) {
        return MarketWants.parse(JsonParser.parseString(json).getAsJsonArray());
    }

    private static Want sword(int dur, int count) {
        return new Want(SWORD, null, dur, count);
    }

    private static Held held(int slot, String id, String kind, int left) {
        return new Held(slot, id, kind, left, 1, false);
    }

    @Test
    void writesAndReadsTheSameWants() {
        List<Want> wants = List.of(sword(75, 1), sword(100, 2), sword(0, 3), new Want(POTION, "strong_swiftness", 100, 3),
            new Want(BOOK, "sharpness:5", 100, 1), new Want("pyundlekit:pistol", null, 50, 1));
        String json = MarketWants.json(wants, id -> id.equals(SWORD) || id.endsWith("pistol"), id -> "권총").toString();
        assertEquals("[{\"id\":\"minecraft:diamond_sword\",\"n\":1,\"dur\":75},{\"id\":\"minecraft:diamond_sword\",\"n\":2,\"dur\":100},"
            + "{\"id\":\"minecraft:diamond_sword\",\"n\":3,\"dur\":0},{\"id\":\"minecraft:potion\",\"n\":3,\"kind\":\"strong_swiftness\"},"
            + "{\"id\":\"minecraft:enchanted_book\",\"n\":1,\"kind\":\"sharpness:5\"},{\"id\":\"pyundlekit:pistol\",\"n\":1,\"dur\":50,\"name\":\"권총\"}]", json);
        assertEquals(wants, parse(json));
    }

    @Test
    void mergesOnlyTheSameItemKindAndDurability() {
        assertEquals(List.of(sword(75, 3), sword(100, 1), new Want(POTION, "swiftness", 100, 3), new Want(POTION, "strong_swiftness", 100, 1)),
            parse("[{id:'minecraft:diamond_sword',n:1,dur:75},{id:'minecraft:diamond_sword',n:1},{id:'diamond_sword',n:2,dur:75},"
                + "{id:'minecraft:potion',n:1,kind:'swiftness'},{id:'minecraft:potion',n:1,kind:'strong_swiftness'},{id:'minecraft:potion',n:2,kind:'swiftness'}]"));
    }

    @Test
    void takesOnlySensibleValues() {
        assertEquals(List.of(sword(100, 1)), parse("[{id:'minecraft:diamond_sword',n:1,dur:10},{id:'minecraft:apple',n:0},{id:'minecraft:apple',n:-3}]"));
        assertEquals(List.of(new Want("minecraft:apple", null, 100, 2304)), parse("[{id:'minecraft:apple',n:2147483647,kind:'x'},{id:'minecraft:apple',n:2147483647}]"));
    }

    @Test
    void offersFromBefore() {
        // gear wants a new one; a potion, arrow or book without a kind cannot be paid at all
        assertEquals(List.of(sword(100, 1)), parse("[{id:'minecraft:diamond_sword',n:1}]"));
        List<Want> old = parse("[{id:'minecraft:potion',n:1}]");
        assertTrue(old.getFirst().unclear());
        assertNull(MarketWants.plan(List.of(held(0, POTION, "water", 100), held(1, POTION, null, 100)), old));
        assertTrue(parse("[{id:'minecraft:enchanted_book',n:1},{id:'minecraft:tipped_arrow',n:1}]").stream().allMatch(Want::unclear));
        assertFalse(parse("[{id:'pyundlekit:boiled_water',n:1}]").getFirst().unclear());
    }

    @Test
    void durabilityInPercent() {
        assertEquals(100, MarketWants.left(0, 1561));
        assertEquals(99, MarketWants.left(1, 1561));
        assertEquals(75, MarketWants.left(390, 1561));
        assertEquals(74, MarketWants.left(391, 1561));
        assertEquals(0, MarketWants.left(1560, 1561));
        assertEquals(0, MarketWants.left(2000, 1561));
        assertEquals(100, MarketWants.left(0, 0));
        assertEquals(50, MarketWants.left(1_000_000_000, 2_000_000_000));
    }

    @Test
    void takesTheMostWornThatFits() {
        List<Held> bag = List.of(held(0, SWORD, null, 100), held(1, SWORD, null, 80), held(2, SWORD, null, 74), held(3, SWORD, null, 5));
        assertEquals(Map.of(0, 1), MarketWants.plan(bag, List.of(sword(100, 1))));
        assertEquals(Map.of(1, 1), MarketWants.plan(bag, List.of(sword(75, 1))));
        assertEquals(Map.of(2, 1), MarketWants.plan(bag, List.of(sword(50, 1))));
        assertEquals(Map.of(3, 1), MarketWants.plan(bag, List.of(sword(0, 1))));
        assertNull(MarketWants.plan(bag, List.of(sword(75, 3))));
        // the order of the wants does not matter, and no stack pays twice
        assertEquals(Map.of(0, 1, 1, 1, 3, 1), MarketWants.plan(bag, List.of(sword(0, 1), sword(75, 1), sword(100, 1))));
        assertNull(MarketWants.plan(bag, List.of(sword(100, 1), sword(75, 2))));
    }

    @Test
    void namedOnesGoLast() {
        List<Held> bag = List.of(new Held(0, SWORD, null, 60, 1, true), held(1, SWORD, null, 90));
        assertEquals(Map.of(1, 1), MarketWants.plan(bag, List.of(sword(0, 1))));
        assertEquals(Map.of(0, 1, 1, 1), MarketWants.plan(bag, List.of(sword(0, 2))));
    }

    @Test
    void kindsHaveToMatch() {
        List<Held> bag = List.of(held(0, POTION, "water", 100), held(1, POTION, "swiftness", 100), held(2, BOOK, "sharpness:4", 100), held(3, BOOK, null, 100));
        assertNull(MarketWants.plan(bag, List.of(new Want(POTION, "strong_swiftness", 100, 1))));
        assertEquals(Map.of(1, 1), MarketWants.plan(bag, List.of(new Want(POTION, "swiftness", 100, 1))));
        assertNull(MarketWants.plan(bag, List.of(new Want(BOOK, "sharpness:5", 100, 1))));
        assertEquals(Map.of(2, 1), MarketWants.plan(bag, List.of(new Want(BOOK, "sharpness:4", 100, 1))));
    }

    @Test
    void stacksAreSplit() {
        List<Held> bag = List.of(new Held(0, "minecraft:apple", null, 100, 40, false), new Held(5, "minecraft:apple", null, 100, 40, false));
        assertEquals(Map.of(0, 40, 5, 10), MarketWants.plan(bag, List.of(new Want("minecraft:apple", null, 100, 50))));
        assertNull(MarketWants.plan(bag, List.of(new Want("minecraft:apple", null, 100, 81))));
    }
}
