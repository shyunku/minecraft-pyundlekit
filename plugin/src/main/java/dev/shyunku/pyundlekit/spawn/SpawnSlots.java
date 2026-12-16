package dev.shyunku.pyundlekit.spawn;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Where first spawns go, as plain math (no server calls). A world gets {@code slots} spots drawn once at
 * random inside a circle of {@code radius} around the world spawn, at least {@code slotDistance} apart and
 * {@code minDistance} from the centre. Each new player gets a random free spot (a spot is taken when an
 * existing spawn is within half the slot distance of it). Once every spot is taken, the circle grows with
 * the head count, R(n) = radius * sqrt(n / slots), capped by {@code maxRadius} (0 = no cap), and the new
 * player gets the candidate farthest from all existing spawns.
 */
public final class SpawnSlots {
    /** A spot on the map, relative to nothing: plain block coordinates. */
    public record Spot(double x, double z) {
        double distance(Spot other) {
            return Math.hypot(x - other.x, z - other.z);
        }
    }

    /** Candidates tried when picking beyond the slots. */
    static final int FAR_CANDIDATES = 64;
    private static final int LAYOUT_TRIES = 4000;

    private final double radius;
    private final int slots;
    private final double slotDistance;
    private final double minDistance;
    private final double maxRadius;

    public SpawnSlots(double radius, int slots, double slotDistance, double minDistance, double maxRadius) {
        this.radius = Math.max(1, radius);
        this.slots = Math.max(1, slots);
        this.slotDistance = Math.max(0, slotDistance);
        this.minDistance = Math.max(0, Math.min(minDistance, this.radius - 1));
        this.maxRadius = Math.max(0, maxRadius);
    }

    /**
     * Draws the spots for a world around {@code center}. Tries many random layouts; when none keeps the
     * full slot distance, it lowers the distance a little at a time until one does.
     */
    public List<Spot> layout(Spot center, Random random) {
        double distance = slotDistance;
        while (true) {
            double apart = distance;
            for (int attempt = 0; attempt < LAYOUT_TRIES; attempt++) {
                List<Spot> spots = new ArrayList<>();
                for (int tries = 0; tries < slots * 60 && spots.size() < slots; tries++) {
                    Spot spot = inDisc(center, radius, random);
                    if (spots.stream().allMatch(other -> other.distance(spot) >= apart)) {
                        spots.add(spot);
                    }
                }
                if (spots.size() == slots) {
                    return spots;
                }
            }
            distance *= 0.95;
        }
    }

    /** The circle radius for the n-th spawn (n counts this one). */
    public double radiusFor(int n) {
        double r = n <= slots ? radius : radius * Math.sqrt(n / (double) slots);
        return maxRadius > 0 ? Math.min(r, Math.max(radius, maxRadius)) : r;
    }

    /** Whether a spot already has a spawn near it. */
    public boolean taken(Spot spot, List<Spot> spawns) {
        return spawns.stream().anyMatch(spawn -> spawn.distance(spot) < slotDistance / 2);
    }

    /** Where the next player should go, given the world's spots and every spawn already given out there. */
    public Spot next(Spot center, List<Spot> spots, List<Spot> spawns, Random random) {
        List<Spot> free = spots.stream().filter(spot -> !taken(spot, spawns)).toList();
        if (!free.isEmpty()) {
            return free.get(random.nextInt(free.size()));
        }
        double r = radiusFor(spawns.size() + 1);
        Spot best = null;
        double bestDistance = -1;
        for (int i = 0; i < FAR_CANDIDATES; i++) {
            Spot candidate = inDisc(center, r, random);
            double nearest = spawns.stream().mapToDouble(candidate::distance).min().orElse(Double.MAX_VALUE);
            if (nearest > bestDistance) {
                best = candidate;
                bestDistance = nearest;
            }
        }
        return best;
    }

    /** A uniform point in the ring between the minimum distance and {@code r} around the centre. */
    private Spot inDisc(Spot center, double r, Random random) {
        double inner = Math.min(minDistance, r - 1);
        double angle = random.nextDouble() * Math.PI * 2;
        // uniform by area
        double d = Math.sqrt(inner * inner + random.nextDouble() * (r * r - inner * inner));
        return new Spot(center.x() + Math.cos(angle) * d, center.z() + Math.sin(angle) * d);
    }

    /** Spots as "x,z" strings, for the spawn file. */
    public static List<String> write(List<Spot> spots) {
        return spots.stream().map(spot -> Math.round(spot.x()) + "," + Math.round(spot.z())).toList();
    }

    public static List<Spot> read(List<String> lines) {
        List<Spot> spots = new ArrayList<>();
        for (String line : lines) {
            String[] parts = line.split(",");
            if (parts.length == 2) {
                try {
                    spots.add(new Spot(Double.parseDouble(parts[0].trim()), Double.parseDouble(parts[1].trim())));
                } catch (NumberFormatException ignored) {
                    // a hand-edited line: skip it
                }
            }
        }
        return spots;
    }
}
