package dev.shyunku.pyundlekit.spawn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class SpawnSlotsTest {
    private static final SpawnSlots.Spot CENTER = new SpawnSlots.Spot(0, 0);
    private final SpawnSlots slots = new SpawnSlots(3000, 8, 1500, 300, 0);

    @Test
    void eightSpotsInsideTheCircleAndFarApart() {
        for (long seed = 0; seed < 20; seed++) {
            List<SpawnSlots.Spot> spots = slots.layout(CENTER, new Random(seed));
            assertEquals(8, spots.size());
            for (int i = 0; i < spots.size(); i++) {
                double d = spots.get(i).distance(CENTER);
                assertTrue(d <= 3000 && d >= 300, "spot " + i + " at " + d);
                for (int j = i + 1; j < spots.size(); j++) {
                    assertTrue(spots.get(i).distance(spots.get(j)) >= 1500, "seed " + seed + " spots " + i + "," + j);
                }
            }
        }
    }

    @Test
    void theFirstEightTakeEverySpotOnce() {
        Random random = new Random(7);
        List<SpawnSlots.Spot> spots = slots.layout(CENTER, random);
        List<SpawnSlots.Spot> spawns = new ArrayList<>();
        for (int n = 0; n < 8; n++) {
            SpawnSlots.Spot next = slots.next(CENTER, spots, spawns, random);
            assertTrue(spots.contains(next), "player " + (n + 1) + " gets one of the spots");
            assertTrue(!spawns.contains(next), "player " + (n + 1) + " gets a free spot");
            spawns.add(next);
        }
    }

    @Test
    void existingSpawnsCountAsTakenSpots() {
        Random random = new Random(3);
        List<SpawnSlots.Spot> spots = slots.layout(CENTER, random);
        // an old spawn a little off spot 0 takes it
        List<SpawnSlots.Spot> spawns = new ArrayList<>(List.of(new SpawnSlots.Spot(spots.get(0).x() + 100, spots.get(0).z() - 50)));
        for (int i = 0; i < 50; i++) {
            assertTrue(!slots.next(CENTER, spots, spawns, random).equals(spots.get(0)));
        }
    }

    @Test
    void theNinthGoesFarFromEveryoneInAGrownCircle() {
        Random random = new Random(11);
        List<SpawnSlots.Spot> spots = slots.layout(CENTER, random);
        List<SpawnSlots.Spot> spawns = new ArrayList<>(spots);
        assertEquals(3000, slots.radiusFor(8), 1e-9);
        assertEquals(3000 * Math.sqrt(9 / 8.0), slots.radiusFor(9), 1e-9);
        assertEquals(4242.6, slots.radiusFor(16), 0.1);
        assertEquals(5196.2, slots.radiusFor(24), 0.1);
        SpawnSlots.Spot ninth = slots.next(CENTER, spots, spawns, random);
        assertTrue(ninth.distance(CENTER) <= slots.radiusFor(9) + 1e-6);
        double nearest = spawns.stream().mapToDouble(ninth::distance).min().orElseThrow();
        // the farthest of 64 candidates: far better than a typical random point
        assertTrue(nearest > 700, "ninth's nearest spawn " + nearest);
        // grow to 24 players: stays within R(n)
        spawns.add(ninth);
        while (spawns.size() < 24) {
            SpawnSlots.Spot next = slots.next(CENTER, spots, spawns, random);
            assertTrue(next.distance(CENTER) <= slots.radiusFor(spawns.size() + 1) + 1e-6);
            spawns.add(next);
        }
    }

    @Test
    void maxRadiusCapsTheGrowth() {
        SpawnSlots capped = new SpawnSlots(3000, 8, 1500, 300, 4000);
        assertEquals(4000, capped.radiusFor(24), 1e-9);
        assertEquals(3000 * Math.sqrt(9 / 8.0), capped.radiusFor(9), 1e-9);
    }

    @Test
    void spotsSurviveARestart() throws Exception {
        List<SpawnSlots.Spot> spots = slots.layout(CENTER, new Random(5));
        YamlConfiguration saved = new YamlConfiguration();
        saved.set("slots.world", SpawnSlots.write(spots));
        YamlConfiguration loaded = new YamlConfiguration();
        loaded.loadFromString(saved.saveToString());
        List<SpawnSlots.Spot> back = SpawnSlots.read(loaded.getStringList("slots.world"));
        assertEquals(spots.size(), back.size());
        for (int i = 0; i < spots.size(); i++) {
            assertEquals(Math.round(spots.get(i).x()), back.get(i).x(), 1e-9);
            assertEquals(Math.round(spots.get(i).z()), back.get(i).z(), 1e-9);
        }
    }
}
