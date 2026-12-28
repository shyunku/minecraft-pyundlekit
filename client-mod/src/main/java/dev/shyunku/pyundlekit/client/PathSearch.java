package dev.shyunku.pyundlekit.client;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Finds a way on foot to a place (#96): walking, stepping up one block, dropping down, swimming, ladders and doors.
 * Knows nothing of the game but what {@link Terrain} says about each block, so it can be tried without a client.
 * Land that is not loaded is unknown, not empty: a way to a place out there ends where the known land does.
 * {@link #best} also knows ways that take work: through walls that have to be dug and straight up on blocks the player
 * puts there. Each is worth so many blocks of walking, so a short wall is only gone through instead of a long way round.
 */
public final class PathSearch {
    // what a block is to somebody on foot
    static final int UNKNOWN = 0;
    /** Nothing in the way: air, plants, a door that opens by hand. */
    static final int OPEN = 1;
    /** Something low to stand on inside its own block: a slab, a carpet. */
    static final int LOW = 2;
    /** Stands in the way; its top can be stood on. */
    static final int SOLID = 3;
    /** Stands in the way and is too high to step on: a fence, a wall. */
    static final int TALL = 4;
    static final int WATER = 5;
    static final int CLIMB = 6;
    /** Hurts: lava, fire, a cactus. */
    static final int BAD = 7;

    /** Added to a block the player can dig away. */
    static final int DIG = 512;

    /** One of the kinds above, plus the height of its top in sixteenths times 16 (LOW and SOLID), plus DIG. */
    public interface Terrain {
        int at(int x, int y, int z);

        /** Whether the land at this place is known. */
        boolean known(int x, int z);
    }

    static int block(int kind, int top) {
        return kind | top << 4;
    }

    /** The highest step without a jump, the highest jump and the deepest harmless fall, in sixteenths. */
    private static final int STEP = 9;
    private static final int JUMP = 20;
    private static final int FALL = 56;
    /** Falling into water does not hurt from any height. */
    private static final int SPLASH = 24;
    /** How many blocks of walking one block straight up on own blocks is worth. */
    private static final double BUILD = 10;
    /** Getting wet: a bridge close by is worth the few steps to it. */
    private static final double WET = 4;
    /** Blocks one swims in one breath: 60 of the 84 that 15 seconds allow. A way may end under water after no more than BACK, to turn round. */
    static final double BREATH = 60;
    static final double BACK = 40;
    /** With hardly any air left there still has to be a way up. */
    private static final double MOST_USED = 40;
    /** Water comes in while a wall is opened to it: digging the rest of that spot takes as long as swimming this far. */
    private static final double OPENING = 20;
    /** Spots under water are kept apart by how much air is left: a longer way with more air may get further. */
    private static final int BREATHS = 11;
    /** A wall is worth this many blocks of walking times its thickness to the power of 1.5. */
    static final double WALL = 30;
    /** What each further block of a wall adds. */
    private static final double[] DEEPER = new double[4096];

    static {
        for (int i = 1; i < DEEPER.length; i++) {
            DEEPER[i] = WALL * (Math.pow(i, 1.5) - Math.pow(i - 1, 1.5));
        }
    }

    /** Taller than this over the block's floor, the head needs a third block. */
    private static final int TALL_STAND = 3;

    private static final int NONE = Integer.MIN_VALUE;
    /** Standing heights that are not a floor. */
    private static final int SWIM = 100;
    private static final int HANG = 101;

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final double DIAGONAL = Math.sqrt(2);
    /** How much worse a way is than it looks once it leaves the known land: a share of what is left, up to so many blocks. */
    private static final double BEYOND = 0.3;
    private static final double BEYOND_MOST = 32;

    /**
     * The way as points on the ground, one after the other; whole: it gets to the place. cells: every block it goes
     * through. works: the player has to put blocks under them or dig on the way; dug: the ones that are in a wall now.
     * spent: what the way costs up to each point; beyond: what is guessed for the rest of a way that ends before the place.
     */
    public record Route(double[][] points, double[] spent, double beyond, boolean whole, long[] cells, double toX, double toY, double toZ, boolean works, java.util.Set<Long> dug) {
        /** What is left to pay from so far along the leg after point i. */
        double left(int i, double share) {
            return spent[spent.length - 1] - spent[i] - (spent[i + 1] - spent[i]) * share + beyond;
        }
    }

    private final Terrain terrain;
    private final int limit;
    /** Asked now and then: whether nobody waits for the answer any more. */
    java.util.function.BooleanSupplier dropped = () -> false;
    /** Spots looked at by the last search. */
    int visited;
    /** After this many spots without an answer, it is worth a look whether the place can be got to at all. */
    int doubtAfter = 10_000;
    /** The largest closed room such a look recognizes. */
    private static final int ROOM = 10_000;
    /** While looking backwards: the spot a step has to lead to, and whether one did. */
    private boolean backwards;
    /** While going outwards from a place: spots are added in the order from the last to the first. */
    private boolean reverse;
    private long wanted;
    private boolean leads;
    /** Whether the search goes out evenly to all sides, without a place to get to. */
    private boolean even;
    /** Whether the search may dig and build. */
    private boolean working;
    /** Ways that are not better than this are of no use. */
    private double bound = Double.MAX_VALUE;
    /** What the last way cost, and what it would have cost in a straight line. */
    double worth;
    private double straight;
    /** Whether to look at more land after finding out that no step leads to the place, and whether that was so. */
    private boolean lookOn;
    private boolean shut;
    /** How many spots the closed room around the place has. */
    private int closed;
    /** Whether the last search with work ran out of land. */
    private boolean none;
    /** Whether the last search for the best way stopped at a limit; without an answer there may still be a way. */
    boolean gaveUp;
    /** Whether the player needs air under water. */
    boolean breathes = true;
    /** How much of a breath is used up at the start, in blocks of swimming. */
    double used;
    private static final int LOOK_ON = 40_000;
    /** A way that ends before the place has to get at least this much nearer to it. */
    private static final double NEARER = 4;
    /** Spots a search for a way with work may look at, first and if nothing else helps. */
    int workLimit = 200_000;
    static final int MOST_WORK = 1_000_000;
    /** The same where somebody can walk there, but only a long way round. */
    private static final int DETOUR_WORK = 600_000;
    /** For a place beyond the known land; what was found by then is a way in its direction. */
    private static final int FAR_LIMIT = 300_000;

    /** The first spot at a place; the ones there with more or less air left follow through next. */
    private final Long2IntOpenHashMap index = new Long2IntOpenHashMap();
    private int[] next = new int[1024];
    private byte[] layers = new byte[1024];
    private long[] keys = new long[1024];
    private double[] cost = new double[1024];
    private int[] parent = new int[1024];
    /** How much of a breath is used up here; in a search from the end, how much the rest of the way takes. */
    private double[] air = new double[1024];
    private boolean[] done = new boolean[1024];
    /** How many blocks of the same wall lie behind the player here. */
    private int[] wall = new int[1024];
    private int count;
    private int[] heap = new int[1024];
    private double[] rank = new double[1024];
    private int heapSize;
    private double popped;

    public PathSearch(Terrain terrain, int limit) {
        this.terrain = terrain;
        this.limit = limit;
        index.defaultReturnValue(-1);
    }

    // ---------------------------------------------------------------- places

    static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | (y & 0xFFFL);
    }

    static int keyX(long key) {
        return (int) (key >> 38);
    }

    static int keyZ(long key) {
        return (int) (key << 26 >> 38);
    }

    static int keyY(long key) {
        return (int) (key << 52 >> 52);
    }

    private int kind(int x, int y, int z) {
        return terrain.at(x, y, z) & 15;
    }

    private static boolean free(int kind) {
        return kind == OPEN || kind == WATER || kind == CLIMB;
    }

    /** Where the feet are when standing with them in this block: sixteenths over its bottom, SWIM, HANG or NONE. */
    int foot(int x, int y, int z) {
        int here = terrain.at(x, y, z);
        int kind = here & 15;
        if (!free(kind) && kind != LOW || !free(kind(x, y + 1, z))) {
            return NONE;
        }
        if (kind == LOW) {
            int top = here >> 4 & 31;
            return top > TALL_STAND && !free(kind(x, y + 2, z)) ? NONE : top;
        }
        if (kind == WATER) {
            return SWIM;
        }
        if (kind == CLIMB) {
            return HANG;
        }
        int below = terrain.at(x, y - 1, z);
        return switch (below & 15) {
            case SOLID -> (below >> 4 & 31) - 16;
            case CLIMB -> 0;
            default -> NONE;
        };
    }

    /** The height to step from or to; the water's edge and a ladder are left at any height of their block. */
    private static int height(int foot) {
        return foot >= SWIM ? 8 : foot;
    }

    /** Whether a body fits through this block and the one over it, without asking for a floor. */
    private boolean fits(int x, int y, int z) {
        int kind = kind(x, y, z);
        return (free(kind) || kind == LOW) && free(kind(x, y + 1, z));
    }

    // ---------------------------------------------------------------- the search

    /** On foot from a player's feet to a place; null if there is no way or it is too long to find. */
    public Route find(double fromX, double fromY, double fromZ, int toX, int toY, int toZ) {
        working = false;
        bound = Double.MAX_VALUE;
        return search(fromX, fromY, fromZ, toX, toY, toZ);
    }

    /**
     * A way that somebody has walked away from while it was looked for: on foot from where they are now to the corner of it
     * from which the rest is shortest. Null if none of its corners is within reach of this search.
     */
    Route onto(Route route, double fromX, double fromY, double fromZ) {
        double[][] points = route.points();
        double[] spent = route.spent();
        double[] left = new double[points.length];
        for (int i = 0; i < points.length; i++) {
            left[i] = spent[points.length - 1] - spent[i];
        }
        double[] need = needs(points);
        Long2IntOpenHashMap corners = new Long2IntOpenHashMap();
        for (int i = 0; i < points.length; i++) {
            long corner = start(points[i][0], points[i][1], points[i][2]);
            if (corner != Long.MIN_VALUE && keyY(corner) >= (int) Math.floor(points[i][1] + 0.26) - 1) {
                corners.put(corner, i);
            }
        }
        index.clear();
        count = 0;
        heapSize = 0;
        visited = 0;
        working = false;
        bound = Double.MAX_VALUE;
        long from = start(fromX, fromY, fromZ);
        if (from == Long.MIN_VALUE) {
            return null;
        }
        int here = -1;
        int corner = -1;
        double least = Double.MAX_VALUE;
        even = true;
        open(from, 0, -1, 0, 0);
        while (heapSize > 0) {
            int at = pop();
            if (done[at]) {
                continue;
            }
            done[at] = true;
            if (popped >= least || ++visited > limit) {
                break;
            }
            int met = corners.getOrDefault(keys[at], -1);
            if (met >= 0 && cost[at] + left[met] < least && (!breathes || air[at] + need[met] <= BREATH)) {
                least = cost[at] + left[met];
                here = at;
                corner = met;
            }
            spread(at, keyX(keys[at]), keyY(keys[at]), keyZ(keys[at]), true, 0, 0, 0);
        }
        even = false;
        if (here < 0) {
            return null;
        }
        Route first = route(here, false, 0, 0, 0);
        List<double[]> all = new ArrayList<>(List.of(first.points()));
        List<Double> costs = new ArrayList<>();
        for (double cost : first.spent()) {
            costs.add(cost);
        }
        double before = costs.getLast();
        for (int i = corner; i < points.length; i++) {
            if (i > corner || first.points().length == 1 || Math.abs(points[i][1] - all.getLast()[1]) > 0.01) {
                all.add(points[i]);
                costs.add(before + spent[i] - spent[corner]);
            }
        }
        it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet cells = new it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet(first.cells());
        for (long cell : route.cells()) {
            cells.add(cell);
        }
        worth = least + route.beyond();
        return new Route(all.toArray(new double[0][]), costs.stream().mapToDouble(Double::doubleValue).toArray(), route.beyond(), route.whole(), cells.toLongArray(), route.toX(), route.toY(), route.toZ(), route.works(), route.dug());
    }

    /**
     * Whether a way found from where the player is now is worth leaving the one they are on for, which has so much left to
     * pay. Land that is out of sight again must not turn them round: a way that gets there only goes for a clearly better
     * one that does as well. One that ends before the place was a guess; it goes as soon as more is known.
     */
    boolean better(Route found, Route old, double left) {
        if (old.whole() ? !found.whole() : found.whole() || !atEdge(old)) {
            return !old.whole();
        }
        return worth <= left * 0.9 - 2;
    }

    /** Whether the land still ends where this way does. */
    private boolean atEdge(Route route) {
        double[] end = route.points()[route.points().length - 1];
        int x = (int) Math.floor(end[0]);
        int z = (int) Math.floor(end[2]);
        return !terrain.known(x + 1, z) || !terrain.known(x - 1, z) || !terrain.known(x, z + 1) || !terrain.known(x, z - 1);
    }

    /** Whether it is only a few steps from one point to another. */
    boolean joins(double fromX, double fromY, double fromZ, double toX, double toY, double toZ) {
        long to = start(toX, toY, toZ);
        if (to == Long.MIN_VALUE) {
            return false;
        }
        Route route = find(fromX, fromY, fromZ, keyX(to), keyY(to), keyZ(to));
        return route != null && worth <= 2 * straight + 6;
    }

    /** Whether the head is under water. */
    private boolean under(int x, int y, int z) {
        return kind(x, y + 1, z) == WATER;
    }

    /** How much of a breath is used up after some more blocks, counted in blocks of swimming. Air comes back four times as fast. */
    private static double breath(double used, boolean under, double length) {
        return under ? used + length : Math.max(0, used - 4 * length);
    }

    /**
     * How much of a breath each point of a way takes, looking ahead from it: the player has to get there with that much left.
     * At the end enough has to be left to turn round.
     */
    private double[] needs(double[][] points) {
        double[] need = new double[points.length];
        double[] end = points[points.length - 1];
        need[points.length - 1] = under((int) Math.floor(end[0]), (int) Math.floor(end[1] + 0.01), (int) Math.floor(end[2])) ? BREATH - BACK : 0;
        for (int i = points.length - 2; i >= 0; i--) {
            need[i] = need(points, i, 0, need[i + 1]);
        }
        return need;
    }

    /** The same from a spot on the leg after point i, when the end of that leg takes so much. */
    private double need(double[][] points, int i, double from, double then) {
        double[] a = points[i];
        double[] b = points[i + 1];
        double length = Math.sqrt(Math.pow(b[0] - a[0], 2) + Math.pow(b[1] - a[1], 2) + Math.pow(b[2] - a[2], 2));
        int parts = Math.max(1, (int) Math.ceil(length * 2));
        for (int k = parts - 1; k >= 0 && (k + 1.0) / parts > from; k--) {
            double share = (k + 0.5) / parts;
            then = breath(then, under((int) Math.floor(a[0] + (b[0] - a[0]) * share), (int) Math.floor(a[1] + (b[1] - a[1]) * share + 0.01), (int) Math.floor(a[2] + (b[2] - a[2]) * share)), length / parts);
        }
        return then;
    }

    /** Whether the air lasts for the rest of a way, from so far along the leg after point i. A little less than planned is still fine. */
    boolean lasts(Route route, int i, double share) {
        double[][] points = route.points();
        return !breathes || points.length < 2 || Math.min(used, MOST_USED) + need(points, i, share, needs(points)[i + 1]) <= BREATH + 8;
    }

    /** What a block of the way counts in this spot: swimming in a sprint is nearly as fast as walking. */
    private double pace(int x, int y, int z) {
        return kind(x, y, z) != WATER ? 1 : under(x, y, z) ? 1.3 : 1.2;
    }

    /**
     * The best way if digging and building count as well: on foot, unless some work saves a much longer walk or is the only
     * way. Under water it goes straight on as long as the air lasts; a way that takes more than one breath is none.
     */
    public Route best(double fromX, double fromY, double fromZ, int toX, int toY, int toZ) {
        gaveUp = false;
        lookOn = true;
        Route walk = find(fromX, fromY, fromZ, toX, toY, toZ);
        lookOn = false;
        int looked = visited;
        if (walk != null && worth - straight <= WALL + (walk.whole() ? 0 : BEYOND_MOST)) {
            return walk;
        }
        if (walk != null || !terrain.known(toX, toZ)) {
            Route work = ahead(fromX, fromY, fromZ, toX, toY, toZ, walk == null ? Double.MAX_VALUE : worth, walk != null && walk.whole() ? DETOUR_WORK : workLimit);
            visited += looked;
            return work != null ? work : walk;
        }
        if (count == 0) {
            return null;
        }
        // Nobody walks there. The search starts on the side with less land: from the place outwards to the land that was
        // reached, or from the player if that is the one who is closed in.
        boolean room = shut || shut(keys[0], toX, goalY, toZ, near);
        boolean closedIn = !(room && closed < looked) && wider(toX, goalY, toZ, looked);
        Route work = closedIn ? ahead(fromX, fromY, fromZ, toX, toY, toZ, Double.MAX_VALUE, MOST_WORK) : outwards(toX, toY, toZ, room ? workLimit : MOST_WORK);
        if (work == null && closedIn && none) {
            // nothing around the player can be dug
            visited += looked;
            return null;
        }
        boolean over = work == null && none;
        if (work == null && shut) {
            // the walk was cut short, as the room is closed: now all of the land
            doubtAfter = Integer.MAX_VALUE;
            find(fromX, fromY, fromZ, toX, toY, toZ);
            work = outwards(toX, toY, toZ, MOST_WORK);
            over |= work == null && none;
        }
        if (work == null) {
            work = closedIn ? outwards(toX, toY, toZ, MOST_WORK) : ahead(fromX, fromY, fromZ, toX, toY, toZ, Double.MAX_VALUE, none ? workLimit : MOST_WORK);
            over |= work == null && none;
        }
        visited += looked;
        gaveUp = work == null && !over;
        return work;
    }

    /**
     * On foot to the spot nearest to the place among those the search has seen so far; null if that is hardly nearer than
     * the player. May be asked while the search is still on, from its own thread.
     */
    Route nearest(int toX, int toY, int toZ) {
        if (count == 0) {
            return null;
        }
        if (!terrain.known(toX, toZ)) {
            double had = worth;
            Route edge = edge(toX, toY, toZ);
            worth = had;
            return edge;
        }
        int best = 0;
        double least = Double.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            double left = done[i] && air[i] <= BACK ? guess(keyX(keys[i]), keyY(keys[i]), keyZ(keys[i]), toX, goalY, toZ) : Double.MAX_VALUE;
            if (left < least) {
                least = left;
                best = i;
            }
        }
        return straight - least < NEARER ? null : route(best, false, toX, toY, toZ);
    }

    /** Whether somebody at the place can walk to more spots than this, or to the player. */
    private boolean wider(int toX, int toY, int toZ, int spots) {
        PathSearch there = another(spots);
        there.doubtAfter = Integer.MAX_VALUE;
        return there.find(toX + 0.5, toY, toZ + 0.5, keyX(keys[0]), keyY(keys[0]), keyZ(keys[0])) != null || there.visited > spots;
    }

    /** A way with work found from the player's side; what the search on foot has seen stays. */
    private Route ahead(double fromX, double fromY, double fromZ, int toX, int toY, int toZ, double most, int spots) {
        PathSearch search = another(limit);
        search.workLimit = spots;
        Route route = search.work(fromX, fromY, fromZ, toX, toY, toZ, most);
        visited = search.visited;
        none = route == null && search.heapSize == 0;
        if (route != null) {
            worth = search.worth;
        }
        return route;
    }

    private PathSearch another(int limit) {
        PathSearch search = new PathSearch(terrain, limit);
        search.dropped = dropped;
        search.breathes = breathes;
        search.used = used;
        return search;
    }

    /** A way with digging and building that costs less than most. */
    Route work(double fromX, double fromY, double fromZ, int toX, int toY, int toZ, double most) {
        working = true;
        bound = most;
        Route route = search(fromX, fromY, fromZ, toX, toY, toZ);
        working = false;
        bound = Double.MAX_VALUE;
        return route;
    }

    private long start;
    private int goalY;
    private int near;

    /** Which height beside the place, and how close to it, counts as being there. */
    private void goal(int toX, int toY, int toZ, boolean known) {
        goalY = toY;
        near = 1;
        if (known && foot(toX, toY, toZ) == NONE) {
            // nobody can stand there (typed numbers may be in the air, in the ground or in a bush): somewhere beside it will do,
            // or else the closest place over or under it
            near = 3;
            if (!standing(toX, toY, toZ, near)) {
                for (int d = near + 1; d <= 8; d++) {
                    if (standing(toX, toY - d, toZ, 0) || standing(toX, toY + d, toZ, 0)) {
                        goalY = standing(toX, toY - d, toZ, 0) ? toY - d : toY + d;
                        near = 1;
                        break;
                    }
                }
            }
        }
    }

    private Route search(double fromX, double fromY, double fromZ, int toX, int toY, int toZ) {
        visited = 0;
        shut = false;
        index.clear();
        count = 0;
        heapSize = 0;
        long start = start(fromX, fromY, fromZ);
        if (start == Long.MIN_VALUE) {
            return null;
        }
        boolean known = terrain.known(toX, toZ);
        goal(toX, toY, toZ, known);
        straight = guess(keyX(start), keyY(start), keyZ(start), toX, goalY, toZ);
        open(start, 0, -1, 0, guess(keyX(start), keyY(start), keyZ(start), toX, goalY, toZ));
        while (heapSize > 0) {
            int at = pop();
            if (at < 0) {
                // the edge of the known land came up as the best way on
                worth = popped;
                return route(~at, false, toX, toY, toZ);
            }
            if (done[at]) {
                continue;
            }
            done[at] = true;
            if (++visited > (working ? workLimit : known ? limit : Math.min(limit, FAR_LIMIT))) {
                return known || working ? null : edge(toX, toY, toZ);
            }
            if ((visited & 0xFFF) == 0 && dropped.getAsBoolean()) {
                return null;
            }
            if (visited == doubtAfter && known && !working && shut(start, toX, goalY, toZ, near)) {
                shut = true;
                if (!lookOn) {
                    return null;
                }
            }
            if (shut && visited > LOOK_ON) {
                return null;
            }
            long key = keys[at];
            int x = keyX(key);
            int y = keyY(key);
            int z = keyZ(key);
            if (Math.abs(x - toX) <= near && Math.abs(z - toZ) <= near && Math.abs(y - goalY) <= near && air[at] <= BACK) {
                worth = cost[at];
                return route(at, true, toX, toY, toZ);
            }
            spread(at, x, y, z, known, toX, goalY, toZ);
        }
        return null;
    }

    /** Whether there is a spot to stand within so many blocks of a place. */
    private boolean standing(int toX, int toY, int toZ, int near) {
        for (int x = toX - near; x <= toX + near; x++) {
            for (int z = toZ - near; z <= toZ + near; z++) {
                for (int y = toY - near; y <= toY + near; y++) {
                    if (terrain.known(x, z) && foot(x, y, z) != NONE) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** The best way to the edge of the known land so far, when there is too much land to look at all of it. */
    private Route edge(int toX, int toY, int toZ) {
        int best = 0;
        double least = Double.MAX_VALUE;
        for (int i = 0; i < heapSize; i++) {
            if (heap[i] < 0 && rank[i] < least) {
                least = rank[i];
                best = heap[i];
            }
        }
        worth = least;
        return best < 0 ? route(~best, false, toX, toY, toZ) : null;
    }

    /** Whether the place lies in a small room (a treetop, a walled up cave) that no step leads into, seen from the place itself. */
    private boolean shut(long start, int toX, int toY, int toZ, int near) {
        it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet room = new it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet();
        it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue next = new it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue();
        for (int x = toX - near; x <= toX + near; x++) {
            for (int z = toZ - near; z <= toZ + near; z++) {
                for (int y = toY - near; y <= toY + near; y++) {
                    if (terrain.known(x, z) && foot(x, y, z) != NONE && room.add(key(x, y, z))) {
                        next.enqueue(key(x, y, z));
                    }
                }
            }
        }
        backwards = true;
        try {
            while (!next.isEmpty()) {
                wanted = next.dequeueLong();
                if (wanted == start || room.size() > ROOM) {
                    return false;
                }
                int x = keyX(wanted);
                int y = keyY(wanted);
                int z = keyZ(wanted);
                int highest = foot(x, y, z) == SWIM ? SPLASH : 4;
                for (int d = 0; d <= DIRS.length; d++) {
                    int px = d == DIRS.length ? x : x + DIRS[d][0];
                    int pz = d == DIRS.length ? z : z + DIRS[d][1];
                    if (!terrain.known(px, pz)) {
                        continue;
                    }
                    for (int py = y - 1; py <= y + (d < 4 ? highest : 1); py++) {
                        long from = key(px, py, pz);
                        if (room.contains(from) || foot(px, py, pz) == NONE) {
                            continue;
                        }
                        leads = false;
                        spread(0, px, py, pz, true, toX, toY, toZ);
                        if (leads) {
                            room.add(from);
                            next.enqueue(from);
                        }
                    }
                }
            }
            closed = room.size();
            return true;
        } finally {
            backwards = false;
        }
    }

    private void spread(int at, int x, int y, int z, boolean known, int toX, int toY, int toZ) {
        int foot = foot(x, y, z);
        if (foot == NONE) {
            // on blocks the player put there, or in a wall
            foot = 0;
        }
        int from = height(foot);
        boolean wet = foot == SWIM;
        double pace = pace(x, y, z);
        boolean headroom = free(kind(x, y + 2, z));
        for (int d = 0; d < DIRS.length; d++) {
            int nx = x + DIRS[d][0];
            int nz = z + DIRS[d][1];
            boolean diagonal = d >= 4;
            if (!terrain.known(nx, nz)) {
                if (!known && !diagonal && air[at] <= BACK) {
                    double left = guess(x, y, z, toX, toY, toZ);
                    double order = cost[at] + left + Math.min(left * BEYOND, BEYOND_MOST);
                    if (order < bound) {
                        push(~at, order);
                    }
                }
                continue;
            }
            if (diagonal && !(fits(nx, y, z) && fits(x, y, nz))) {
                continue;
            }
            double length = (diagonal ? DIAGONAL : 1) * pace;
            int to = foot(nx, y, nz);
            if (to != NONE) {
                int rise = height(to) - from;
                if (rise <= STEP || rise <= JUMP && headroom && !diagonal) {
                    step(at, nx, y, nz, length + (rise > STEP ? 0.6 : 0), toX, toY, toZ);
                }
                continue;
            }
            if (diagonal) {
                continue;
            }
            if (fits(nx, y, nz)) {
                drop(at, nx, y, nz, from, length, toX, toY, toZ);
            } else if (headroom) {
                int up = foot(nx, y + 1, nz);
                if (up != NONE) {
                    int rise = 16 + height(up) - from;
                    if (rise <= JUMP || foot >= SWIM && rise <= 24) {
                        step(at, nx, y + 1, nz, length + (rise > STEP ? 0.6 : 0), toX, toY, toZ);
                    }
                }
            }
        }
        if ((foot >= SWIM || kind(x, y - 1, z) == CLIMB) && foot(x, y - 1, z) >= SWIM) {
            step(at, x, y - 1, z, wet ? 2 : 1.2, toX, toY, toZ);
        }
        if (foot >= SWIM && foot(x, y + 1, z) != NONE) {
            step(at, x, y + 1, z, wet ? 1.4 : 1.6, toX, toY, toZ);
        }
        if (working) {
            work(at, x, y, z, toX, toY, toZ);
        }
    }

    // ---------------------------------------------------------------- ways that take work

    /** 0 if nothing has to be dug away in this block, 1 if something has, far below zero if it can't be. */
    private int dig(int x, int y, int z) {
        int here = terrain.at(x, y, z);
        if (free(here & 15)) {
            return 0;
        }
        if ((here & DIG) == 0 || beside(x, y, z, BAD)) {
            return -100;
        }
        return 1;
    }

    /** Whether something that flows would come in where this block is. */
    private boolean beside(int x, int y, int z, int kind) {
        return kind(x + 1, y, z) == kind || kind(x - 1, y, z) == kind || kind(x, y, z + 1) == kind || kind(x, y, z - 1) == kind || kind(x, y + 1, z) == kind;
    }

    /** Whether this block is in the way and holds back water. */
    private boolean dam(int x, int y, int z) {
        return !free(kind(x, y, z)) && beside(x, y, z, WATER);
    }

    /** Whether this spot is in a wall and fills with water once it is dug free. */
    private boolean floods(int x, int y, int z) {
        return (dam(x, y, z) || dam(x, y + 1, z)) && foot(x, y, z) == NONE;
    }

    /** Whether one can dig from this spot. Under water it takes longer than a breath lasts, so nobody is led through a wall there. */
    private boolean digs(int x, int y, int z) {
        return !under(x, y, z) && !floods(x, y, z);
    }

    private boolean floor(int x, int y, int z) {
        return kind(x, y - 1, z) == SOLID;
    }

    /** Up on own blocks, and through walls: ahead, a step up or down, or straight down. */
    private void work(int at, int x, int y, int z, int toX, int toY, int toZ) {
        if (fits(x, y + 1, z)) {
            step(at, x, y + 1, z, BUILD, toX, toY, toZ);
        }
        if (!digs(x, y, z)) {
            return;
        }
        int deep = Math.min(wall[at] + 1, DEEPER.length - 1);
        for (int d = 0; d < 4; d++) {
            int nx = x + DIRS[d][0];
            int nz = z + DIRS[d][1];
            if (!terrain.known(nx, nz)) {
                continue;
            }
            for (int up = -1; up <= 1; up++) {
                if (floor(nx, y + up, nz) && through(x, y, z, nx, y + up, nz) > 0) {
                    wallStep(at, nx, y + up, nz, (up > 0 ? 1.6 : 1) + DEEPER[deep], deep, toX, toY, toZ);
                }
            }
        }
        if (floor(x, y - 1, z) && dig(x, y - 1, z) > 0) {
            wallStep(at, x, y - 1, z, 2 + DEEPER[deep], deep, toX, toY, toZ);
        }
    }

    /** How much has to be dug to get from one spot to the next, at most one up or down; below zero if it can't be. */
    private int through(int x, int y, int z, int nx, int ny, int nz) {
        return (foot(nx, ny, nz) != NONE ? 0 : dig(nx, ny, nz) + dig(nx, ny + 1, nz)) + (ny > y ? above(x, y + 2, z) : ny < y ? above(nx, y + 1, nz) : 0);
    }

    /** The same as dig for a block over the head, which must not let water in. */
    private int above(int x, int y, int z) {
        return dam(x, y, z) ? -100 : dig(x, y, z);
    }

    private void wallStep(int at, int x, int y, int z, double length, int deep, int toX, int toY, int toZ) {
        open(key(x, y, z), cost[at] + length, at, deep, guess(x, y, z, toX, toY, toZ));
    }

    /**
     * From the place back towards the spots the last search on foot got to; the cheapest of both ways together. Where the
     * two meet the way on foot is known, so nothing is looked at twice.
     */
    Route outwards(int toX, int toY, int toZ, int spots) {
        visited = 0;
        none = false;
        PathSearch back = another(limit);
        back.reverse = true;
        back.working = true;
        back.start = keys[0];
        for (int x = toX - near; x <= toX + near; x++) {
            for (int z = toZ - near; z <= toZ + near; z++) {
                for (int y = goalY - near; y <= goalY + near; y++) {
                    if (terrain.known(x, z) && foot(x, y, z) != NONE) {
                        back.reach(x, y, z, 0, -1, 0);
                    }
                }
            }
        }
        if (back.heapSize == 0 && room(toX, toY, toZ)) {
            // in solid ground, as an ore somebody wrote down
            back.reach(toX, toY, toZ, 0, -1, 0);
        }
        double least = Double.MAX_VALUE;
        int here = -1;
        int there = -1;
        while (back.heapSize > 0) {
            int at = back.pop();
            if (back.done[at]) {
                continue;
            }
            back.done[at] = true;
            if (back.popped >= least || ++visited > spots || (visited & 0xFFF) == 0 && dropped.getAsBoolean()) {
                break;
            }
            boolean met = false;
            for (int spot = index.get(back.keys[at]); spot >= 0; spot = next[spot]) {
                if (breathes && air[spot] + back.air[at] > BREATH) {
                    continue;
                }
                if (cost[spot] + back.cost[at] < least) {
                    least = cost[spot] + back.cost[at];
                    here = spot;
                    there = at;
                }
                met |= done[spot];
            }
            if (!met) {
                back.before(at);
            }
        }
        if (here < 0) {
            none = back.heapSize == 0;
            return null;
        }
        List<Long> way = new ArrayList<>();
        List<Double> costs = new ArrayList<>();
        for (int at = here; at >= 0; at = parent[at]) {
            way.add(keys[at]);
            costs.add(cost[at]);
        }
        way = new ArrayList<>(way.reversed());
        costs = new ArrayList<>(costs.reversed());
        for (int at = back.parent[there]; at >= 0; at = back.parent[at]) {
            way.add(back.keys[at]);
            costs.add(least - back.cost[at]);
        }
        worth = least;
        working = true;
        Route route = route(way, costs, true, toX, toY, toZ);
        working = false;
        return route;
    }

    /** Whether one can be in this spot, on own blocks or after digging it free. */
    private boolean room(int x, int y, int z) {
        return fits(x, y, z) || foot(x, y, z) != NONE || floor(x, y, z) && dig(x, y, z) >= 0 && dig(x, y + 1, z) >= 0;
    }

    private void reach(int x, int y, int z, double length, int from, int deep) {
        open(key(x, y, z), length, from, deep, guess(x, y, z, keyX(start), keyY(start), keyZ(start)));
    }

    /**
     * Whether a spot and the way it is added to get in each other's way: the floor of a later one is dug away for an
     * earlier one, as when stairs turn back over themselves.
     */
    private boolean crossing(int x, int y, int z, int from) {
        boolean firm = floor(x, y, z);
        for (int i = 0; i < 12 && from >= 0; i++, from = parent[from]) {
            if (keyX(keys[from]) != x || keyZ(keys[from]) != z) {
                continue;
            }
            int other = keyY(keys[from]);
            if (reverse ? other - 1 >= y && other - 1 <= y + 2 && floor(x, other, z) : firm && y - 1 >= other && y - 1 <= other + 2) {
                return true;
            }
        }
        return false;
    }

    /** All spots from which one step, with work or without, leads to this one. */
    private void before(int at) {
        int x = keyX(keys[at]);
        int y = keyY(keys[at]);
        int z = keyZ(keys[at]);
        int foot = foot(x, y, z);
        int deep = Math.min(wall[at] + 1, DEEPER.length - 1);
        if (foot != NONE || floor(x, y, z)) {
            for (int d = 0; d < 4; d++) {
                int px = x + DIRS[d][0];
                int pz = z + DIRS[d][1];
                if (!terrain.known(px, pz)) {
                    continue;
                }
                for (int up = -1; up <= 1; up++) {
                    int py = y - up;
                    if (!room(px, py, pz)) {
                        continue;
                    }
                    int dug = through(px, py, pz, x, y, z);
                    double length = (up > 0 ? 1.6 : 1) * pace(px, py, pz) + (foot == SWIM && kind(px, py, pz) != WATER ? WET : 0);
                    if (dug > 0 && floor(x, y, z) && digs(px, py, pz)) {
                        reach(px, py, pz, cost[at] + length + DEEPER[deep], at, deep);
                    } else if (dug == 0 && foot != NONE && 16 * up + height(foot) - Math.max(0, height(foot(px, py, pz))) <= JUMP) {
                        reach(px, py, pz, cost[at] + length, at, 0);
                    }
                }
                // over an edge
                for (int down = 2; foot != NONE && kind(x, y + 1, z) != WATER && down <= (foot == SWIM ? SPLASH : 3) && free(kind(x, y + down, z)) && kind(x, y + down, z) != WATER; down++) {
                    if (free(kind(x, y + down + 1, z)) && room(px, y + down, pz)) {
                        reach(px, y + down, pz, cost[at] + 1 + 0.3 * down + (foot == SWIM && kind(px, y + down, pz) != WATER ? WET : 0), at, 0);
                    }
                }
            }
            if (foot == NONE && dig(x, y, z) > 0 && room(x, y + 1, z) && digs(x, y + 1, z)) {
                reach(x, y + 1, z, cost[at] + 2 + DEEPER[deep], at, deep);
            }
        }
        if (foot != NONE && foot(x, y - 1, z) >= SWIM) {
            reach(x, y - 1, z, cost[at] + 1.6, at, 0);
        } else if (fits(x, y, z) && fits(x, y - 1, z)) {
            reach(x, y - 1, z, cost[at] + BUILD, at, 0);
        }
        if (foot != NONE && foot >= SWIM && foot(x, y + 1, z) != NONE && (foot(x, y + 1, z) >= SWIM || foot == HANG)) {
            reach(x, y + 1, z, cost[at] + (foot == SWIM ? 2 : 1.2), at, 0);
        }
    }

    /** Over an edge and down to what is below it. */
    private void drop(int at, int x, int y, int z, int from, double length, int toX, int toY, int toZ) {
        for (int k = 1; k <= SPLASH; k++) {
            int kind = kind(x, y - k, z);
            if (!free(kind) && kind != LOW) {
                return;
            }
            int to = foot(x, y - k, z);
            if (to != NONE) {
                if (to == SWIM || 16 * k + from - height(to) <= FALL) {
                    step(at, x, y - k, z, length + 0.3 * k, toX, toY, toZ);
                }
                return;
            }
        }
    }

    private void step(int at, int x, int y, int z, double length, int toX, int toY, int toZ) {
        if (backwards) {
            leads |= key(x, y, z) == wanted;
            return;
        }
        long from = keys[at];
        double wet = kind(x, y, z) == WATER && kind(keyX(from), keyY(from), keyZ(from)) != WATER ? WET : 0;
        open(key(x, y, z), cost[at] + length + wet, at, 0, guess(x, y, z, toX, toY, toZ));
    }

    /** The shortest it can still be: eight directions across, and a little for the height. */
    private static double guess(int x, int y, int z, int toX, int toY, int toZ) {
        double dx = Math.abs(x - (double) toX);
        double dz = Math.abs(z - (double) toZ);
        return Math.max(dx, dz) + (DIAGONAL - 1) * Math.min(dx, dz) + 0.3 * Math.abs(y - toY);
    }

    private void open(long key, double length, int from, int deep, double left) {
        // a hair more than the truth, so that of many equal ways the one that is nearly there goes first
        double order = even ? length : length + left * 1.001;
        if (order >= bound) {
            return;
        }
        double breath = breathes ? breath(key, from) : 0;
        if (breath > BREATH) {
            return;
        }
        int layer = (int) Math.ceil(breath * (BREATHS - 1) / BREATH);
        int first = index.get(key);
        int at = -1;
        for (int i = first; i >= 0; i = next[i]) {
            if (layers[i] == layer) {
                at = i;
            } else if (layers[i] < layer && cost[i] <= length) {
                return;
            }
        }
        if (at >= 0 && (done[at] || cost[at] <= length) || working && crossing(keyX(key), keyY(key), keyZ(key), from)) {
            return;
        }
        if (at < 0) {
            at = count++;
            if (at == keys.length) {
                keys = Arrays.copyOf(keys, at * 2);
                cost = Arrays.copyOf(cost, at * 2);
                parent = Arrays.copyOf(parent, at * 2);
                done = Arrays.copyOf(done, at * 2);
                wall = Arrays.copyOf(wall, at * 2);
                air = Arrays.copyOf(air, at * 2);
                next = Arrays.copyOf(next, at * 2);
                layers = Arrays.copyOf(layers, at * 2);
            }
            if (first < 0) {
                index.put(key, at);
                next[at] = -1;
            } else {
                next[at] = next[first];
                next[first] = at;
            }
            layers[at] = (byte) layer;
            keys[at] = key;
            done[at] = false;
        }
        cost[at] = length;
        air[at] = breath;
        parent[at] = from;
        wall[at] = deep;
        push(at, order);
    }

    /** How much of a breath is used up after a step to this spot. */
    private double breath(long key, int from) {
        int x = keyX(key);
        int y = keyY(key);
        int z = keyZ(key);
        boolean under = under(x, y, z);
        long last = from < 0 ? key : keys[from];
        // in a search from the end the step leads from here to the spot looked at before
        boolean opening = working && (reverse ? floods(keyX(last), keyY(last), keyZ(last)) : floods(x, y, z));
        if (from < 0) {
            return !under ? 0 : reverse ? BREATH - BACK : Math.min(used, MOST_USED);
        }
        double had = air[from];
        if (!under && had == 0 && !reverse && !opening) {
            return 0;
        }
        // nobody is told to wait for their breath: each place to breathe at counts once
        for (int at = from; !under && at >= 0 && air[at] > 0; at = parent[at]) {
            if (keys[at] == key) {
                return Double.MAX_VALUE;
            }
        }
        double length = Math.sqrt(Math.pow(x - keyX(last), 2) + Math.pow(y - keyY(last), 2) + Math.pow(z - keyZ(last), 2));
        return opening ? had + length + OPENING : breath(had, reverse ? under(keyX(last), keyY(last), keyZ(last)) : under, length);
    }

    private void push(int value, double order) {
        if (heapSize == heap.length) {
            heap = Arrays.copyOf(heap, heapSize * 2);
            rank = Arrays.copyOf(rank, heapSize * 2);
        }
        int i = heapSize++;
        while (i > 0) {
            int up = (i - 1) / 2;
            if (rank[up] <= order) {
                break;
            }
            heap[i] = heap[up];
            rank[i] = rank[up];
            i = up;
        }
        heap[i] = value;
        rank[i] = order;
    }

    private int pop() {
        int top = heap[0];
        popped = rank[0];
        int value = heap[--heapSize];
        double order = rank[heapSize];
        int i = 0;
        while (true) {
            int down = 2 * i + 1;
            if (down >= heapSize) {
                break;
            }
            if (down + 1 < heapSize && rank[down + 1] < rank[down]) {
                down++;
            }
            if (rank[down] >= order) {
                break;
            }
            heap[i] = heap[down];
            rank[i] = rank[down];
            i = down;
        }
        heap[i] = value;
        rank[i] = order;
        return top;
    }

    /** The block the player stands in: under the middle or a corner of the feet, or the ground below a jump or a flight. */
    private long start(double px, double py, double pz) {
        int y = (int) Math.floor(py + 0.26);
        double[][] spots = {{0, 0}, {0.3, 0.3}, {0.3, -0.3}, {-0.3, 0.3}, {-0.3, -0.3}};
        for (int d = 0; d <= 40; d++) {
            for (double[] spot : spots) {
                int x = (int) Math.floor(px + spot[0]);
                int z = (int) Math.floor(pz + spot[1]);
                if (terrain.known(x, z) && foot(x, y - d, z) != NONE) {
                    return key(x, y - d, z);
                }
            }
            int kind = terrain.known((int) Math.floor(px), (int) Math.floor(pz)) ? kind((int) Math.floor(px), y - d, (int) Math.floor(pz)) : UNKNOWN;
            if (d > 0 && !free(kind) && kind != LOW) {
                break;
            }
        }
        return Long.MIN_VALUE;
    }

    // ---------------------------------------------------------------- the way as a line

    private Route route(int end, boolean whole, int toX, int toY, int toZ) {
        List<Long> way = new ArrayList<>();
        List<Double> costs = new ArrayList<>();
        for (int at = end; at >= 0; at = parent[at]) {
            way.add(keys[at]);
            costs.add(cost[at]);
        }
        return route(way.reversed(), costs.reversed(), whole, toX, toY, toZ);
    }

    private Route route(List<Long> way, List<Double> costs, boolean whole, int toX, int toY, int toZ) {
        Route route = route(way, costs, whole, toX, toY, toZ, true);
        // cut short through a pocket of air it may leave too little time to breathe
        return lasts(route, 0, 0) ? route : route(way, costs, whole, toX, toY, toZ, false);
    }

    private Route route(List<Long> way, List<Double> costs, boolean whole, int toX, int toY, int toZ, boolean cut) {
        java.util.Set<Long> dug = new java.util.HashSet<>();
        for (long key : way) {
            if (working && !fits(keyX(key), keyY(key), keyZ(key))) {
                dug.add(key);
            }
        }
        List<double[]> points = new ArrayList<>();
        it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet cells = new it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet();
        cells.addAll(way);
        int i = 0;
        points.add(point(way.get(0)));
        List<Double> spent = new ArrayList<>();
        spent.add(costs.get(0));
        while (i < way.size() - 1) {
            // as far straight ahead as the ground allows
            int next = i + 1;
            for (int far = Math.min(way.size() - 1, i + 24); far > i + 1; far--) {
                if ((cut || kind(keyX(way.get(i)), keyY(way.get(i)), keyZ(way.get(i))) != WATER) && straight(way.get(i), way.get(far), null) && level(way, i, far)) {
                    next = far;
                    break;
                }
            }
            if (next > i + 1) {
                straight(way.get(i), way.get(next), cells);
            }
            corner(points, points.getLast(), point(way.get(next)));
            // the points at an edge share the cost of the step over it
            for (int k = 1, n = points.size() - spent.size(); k <= n; k++) {
                spent.add(costs.get(i) + (costs.get(next) - costs.get(i)) * k / n);
            }
            i = next;
        }
        double beyond = whole ? 0 : Math.max(0, worth - costs.getLast());
        return new Route(points.toArray(new double[0][]), spent.stream().mapToDouble(Double::doubleValue).toArray(), beyond, whole, cells.toLongArray(), toX, toY, toZ, working, dug);
    }

    /** Up or down an edge the line goes straight up or down, not through the block. */
    private static void corner(List<double[]> points, double[] a, double[] b) {
        double rise = b[1] - a[1];
        if (Math.abs(rise) > 0.6 && (a[0] != b[0] || a[2] != b[2])) {
            double x = (a[0] + b[0]) / 2;
            double z = (a[2] + b[2]) / 2;
            // a little before the wall of a step up, a little past the edge of a drop
            double nudge = rise > 0 ? -0.08 : 0.08;
            x += Math.signum(b[0] - a[0]) * nudge;
            z += Math.signum(b[2] - a[2]) * nudge;
            points.add(new double[] {x, a[1], z});
            points.add(new double[] {x, b[1], z});
        }
        points.add(b);
    }

    private double[] point(long key) {
        int x = keyX(key);
        int y = keyY(key);
        int z = keyZ(key);
        int foot = foot(x, y, z);
        double up = foot == SWIM ? kind(x, y + 1, z) == WATER ? 0.4 : 0.9 : foot == HANG ? 0.5 : foot == NONE ? 0 : foot / 16.0;
        return new double[] {x + 0.5, y + up, z + 0.5};
    }

    /** Whether a stretch of a way is all under water or all out of it: a place to breathe at must not be cut off. */
    private boolean level(List<Long> way, int from, int to) {
        boolean under = under(keyX(way.get(from)), keyY(way.get(from)), keyZ(way.get(from)));
        for (int i = from + 1; under && i <= to; i++) {
            if (!under(keyX(way.get(i)), keyY(way.get(i)), keyZ(way.get(i)))) {
                return false;
            }
        }
        return true;
    }

    /** Whether one can walk (or swim) the straight line between two places of the same height; adds the blocks on it to cells. */
    private boolean straight(long a, long b, it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet cells) {
        int y = keyY(a);
        if (keyY(b) != y) {
            return false;
        }
        int foot = foot(keyX(a), y, keyZ(a));
        if (foot == HANG || foot == NONE) {
            return false;
        }
        double ax = keyX(a) + 0.5;
        double az = keyZ(a) + 0.5;
        double dx = keyX(b) + 0.5 - ax;
        double dz = keyZ(b) + 0.5 - az;
        double length = Math.hypot(dx, dz);
        double sideX = -dz / length * 0.3;
        double sideZ = dx / length * 0.3;
        int steps = (int) Math.ceil(length * 4);
        boolean under = under(keyX(a), y, keyZ(a));
        for (int i = 0; i <= steps; i++) {
            for (int side = -1; side <= 1; side++) {
                int x = (int) Math.floor(ax + dx * i / steps + sideX * side);
                int z = (int) Math.floor(az + dz * i / steps + sideZ * side);
                if (!terrain.known(x, z) || foot(x, y, z) != foot || !under && under(x, y, z)) {
                    return false;
                }
                if (cells != null) {
                    cells.add(key(x, y, z));
                }
            }
        }
        return true;
    }

    /** Whether a way found earlier can still be walked, as far as the land is known. */
    boolean holds(Route route) {
        for (long cell : route.cells()) {
            int x = keyX(cell);
            int z = keyZ(cell);
            int y = keyY(cell);
            if (terrain.known(x, z) && foot(x, y, z) == NONE && !(route.works() && (fits(x, y, z) || route.dug().contains(cell) && dig(x, y, z) >= 0 && dig(x, y + 1, z) >= 0))) {
                return false;
            }
        }
        return true;
    }
}
