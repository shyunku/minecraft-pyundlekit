package dev.shyunku.pyundlekit.achievement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Checks the round-1 review result landed in the definitions. */
class AchievementDefsTest {
    @Test
    void removedAchievementsAreGone() {
        for (String id : List.of("inventory_open_1000", "score_1000", "score_10000", "score_100000", "phoenix",
            "iron_3", "gold_3", "lapis_1", "death_1", "weekend_6h", "block_break_1", "first_night")) {
            assertFalse(AchievementDefs.DEFS.containsKey(id), id);
        }
    }

    @Test
    void skippedCandidatesWereNotAdded() {
        for (String id : List.of("night_survivor_hard", "axolotl", "place_1000", "place_10000", "place_50000",
            "pig_ride", "nether_bed_twice", "lag_death", "anniversary", "season_xmas", "thirst_first")) {
            assertFalse(AchievementDefs.DEFS.containsKey(id), id);
        }
    }

    @Test
    void renamesAndBalance() {
        assertEquals("사냥 입문", AchievementDefs.DEFS.get("mob_kill_2").name());
        assertEquals("셰프", AchievementDefs.DEFS.get("cook_3").name());
        assertEquals("하루종일", AchievementDefs.DEFS.get("cruise_24h").name());
        assertEquals("집에 보내줘", AchievementDefs.DEFS.get("spawn_death").name());
        assertEquals("전방주시하세요", AchievementDefs.DEFS.get("open_inventory_death").name());
        assertEquals("당직근무", AchievementDefs.DEFS.get("playtime_2").name());
        assertEquals("명예의 전당", AchievementDefs.DEFS.get("all_achievements").name());
        assertEquals(2500, AchievementDefs.DEFS.get("trade_count_6").points());
        assertEquals(30, AchievementDefs.DEFS.get("wither_4").threshold());
        assertEquals(12000, AchievementDefs.DEFS.get("wither_4").points());
        assertEquals(500, AchievementDefs.DEFS.get("no_sleep").points());
        assertEquals(5, AchievementDefs.DEFS.get("murder_witness").threshold());
        assertEquals(3, AchievementDefs.DEFS.get("greeter").threshold());
        assertEquals(400, AchievementDefs.DEFS.get("pvp_5").threshold());
        assertFalse(AchievementDefs.DEFS.containsKey("diamond_8"));
        assertTrue(AchievementDefs.DEFS.get("look_down_5min").hidden());
        assertTrue(AchievementDefs.DEFS.get("look_up_5min").hidden());
    }

    @Test
    void newAchievementsUseTheOwnerNames() {
        // 286 before the review, 13 removed, 155 added; then 4 thirst, 12 trade/reputation achievements, one_shot
        // and 35 for the new ores and foods (#46).
        assertEquals(286 - 13 + 155 + 4 + 12 + 1 + 35, AchievementDefs.DEFS.size());
        assertEquals("무겁네요..", AchievementDefs.DEFS.get("heavy_core").name());
        assertEquals("쉿, 정숙하세요", AchievementDefs.DEFS.get("ancient_city").name());
        assertEquals("THE END", AchievementDefs.DEFS.get("stronghold").name());
        assertEquals("잘 들려?", AchievementDefs.DEFS.get("voice_first").name());
        assertEquals("아 뜨거", AchievementDefs.DEFS.get("lava_escape").name());
        assertEquals(1, AchievementDefs.DEFS.get("lava_escape").threshold());
        assertTrue(AchievementDefs.DEFS.get("chicken_kill_by_egg").hidden());
        assertFalse(AchievementDefs.DEFS.get("trial_first").hidden());
    }

    @Test
    void sharedStatsStepUp() {
        assertEquals(List.of(1L, 100L, 1000L), AchievementDefs.getByStatKey("fish_catch").stream()
            .map(AchievementDef::threshold).sorted().toList());
        assertEquals(List.of(30L, 50L), AchievementDefs.getByStatKey("unique_biomes").stream()
            .map(AchievementDef::threshold).sorted().toList());
    }

    @Test
    void eventOnlyAchievementsAreNotNeededForAll() {
        for (String id : AchievementDefs.EVENT_ONLY_IDS) {
            assertTrue(AchievementDefs.DEFS.containsKey(id), id);
        }
        // 479 without 명예의 전당 itself and without the two meteor achievements, 75% rounded up
        assertEquals(479, AchievementDefs.getUnlockableCount());
        assertEquals(358, AchievementDefs.getAllAchievementsRequiredCount());
    }

    @Test
    void namesAreUnique() {
        Map<String, String> seen = new HashMap<>();
        for (AchievementDef definition : AchievementDefs.DEFS.values()) {
            String other = seen.put(definition.name(), definition.id());
            assertNull(other, definition.name() + ": " + other + ", " + definition.id());
        }
    }

    /** The menu shows how an unlocked achievement is earned from the last column of docs/achievement.md. */
    @Test
    void everyAchievementIsInTheDocument() throws IOException {
        String doc = Files.readString(Path.of("../docs/achievement.md"));
        for (AchievementDef definition : AchievementDefs.DEFS.values()) {
            String row = doc.lines().filter(l -> l.startsWith("| `" + definition.id() + "` |")).findFirst().orElse(null);
            assertNotNull(row, definition.id());
            String[] cells = row.split("\\|");
            assertEquals("`" + definition.statKey() + "`", cells[2].trim(), definition.id());
            assertEquals(definition.threshold(), Long.parseLong(cells[3].trim().replace(",", "")), definition.id());
            assertEquals(definition.points(), Integer.parseInt(cells[4].trim().replace(",", "")), definition.id());
        }
    }

    /** Different achievements never share an icon; steps of the same stat do. */
    @Test
    void newIconsAreNotShared() {
        Map<String, String> stats = new HashMap<>();
        for (AchievementDef definition : AchievementDefs.DEFS.values()) {
            String icon = AchievementIcons.iconFor(definition);
            if (icon.startsWith("pyundlekit:") || icon.equals("minecraft:magma_block")) {
                String other = stats.putIfAbsent(icon, definition.statKey());
                assertTrue(other == null || other.equals(definition.statKey()), icon + ": " + other + ", " + definition.statKey());
            }
        }
        assertEquals(26 + 1, stats.size());
    }

    @Test
    void everyAchievementHasAnIcon() {
        for (AchievementDef definition : AchievementDefs.DEFS.values()) {
            if (!AchievementDefs.ALL_ACHIEVEMENTS_ID.equals(definition.id())) {
                assertFalse(AchievementIcons.iconFor(definition).equals("minecraft:book") && definition.statKey().contains("_"),
                    "fallback icon for " + definition.id());
            }
        }
    }
}
