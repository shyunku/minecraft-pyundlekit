package dev.shyunku.pyundlekit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

/**
 * The way to the guided place (#96, the line of the mock of 2026-12-26): a pale line along the ground towards it. The
 * way is looked for twice: one thread finds the best one, however long that takes, and does so again every so often; the
 * other keeps joining what is known by then to the player's feet. A place further off than the known land gets the way to the edge of that land,
 * and more of it as the player walks on. Where it saves a much longer walk, or nothing else is left, it goes through a
 * wall or straight up. No way, no line; none in a boss fight either.
 */
public final class NavPath {
    private static final double OVER_GROUND = 0.04;
    /** How strong the line is, and where a light runs along it. */
    private static final double DIM = 0.45;
    private static final double BRIGHT = 0.8;
    /** Lights that run towards the place: so many blocks a second, this far apart, with a tail this long behind them. */
    private static final double RUN = 9;
    private static final double APART = 12;
    private static final double TAIL = 6;
    /** Length of the pieces the line is drawn in, near the player and further away. */
    private static final double PIECE = 0.4;
    private static final double FAR_PIECE = 0.8;
    /** Half the width of the line and of the glow on both sides of it, in blocks. */
    private static final double LINE = 0.065;
    private static final double GLOW = 0.17;
    private static final int LINE_COLOR = 0xFFD0D0;
    private static final int LIGHT_COLOR = 0xFFF4F4;
    private static final int GLOW_COLOR = 0xFF8A8A;
    private static final double GLOW_SHARE = 0.28;
    /** Further away than this the line turns towards the player: lying on the ground it would be too thin to see. */
    private static final double TURN = 14;
    /** Spots a search may look at before it gives up. More spots than the known land has: a way is only missing if there is none. */
    private static final int LIMIT = 1_500_000;
    /** How many chunks around the player are remembered: the server takes land out of sight back, at 8 chunks already. */
    private static final int KEEP = 16;
    /** Spots to look at for the few steps back onto the way. */
    private static final int STEPS = 600;
    /** Further from the way than this, a new one is looked for. */
    private static final double OFF = 3;
    /** Further from it than this, it is checked whether the player can still step back onto it: a wall may be between. */
    private static final double BESIDE = 1.2;
    /** How far behind and ahead of the place reached so far the player is looked for on the way; it may pass by itself. */
    private static final double BEHIND = 8;
    private static final double AHEAD = 24;
    private static final long CHECK_MILLIS = 1000;
    /** This soon after the last look a player who left the way gets a new line. */
    private static final long LOST_MILLIS = 250;
    private static final long RETRY_MILLIS = 2000;
    private static final long REST_MILLIS = 10_000;
    /** Steps after which a way that ends at the edge of the known land is looked for again. */
    private static final double ONWARD = 12;
    /** After this long without an answer the way to the nearest place found so far is shown, and again every so often. */
    private static final long MOST_MILLIS = 1000;
    /** A whole new search every so often, or after so many times what the last one took: far away something may have changed. */
    private static final long AGAIN_MILLIS = 15_000;
    private static final int AGAIN_TIMES = 5;
    /** Spots to look at to get from where the player is now onto a way that starts where they were. */
    private static final int ONTO = 40_000;
    /** How far around the player a changed block starts a new search. */
    private static final int AROUND = 8;
    private static final int AROUND_HEIGHT = 6;

    /** A way with the length walked at each of its points. */
    private record Way(PathSearch.Route route, double[] length, Vec3 from) {
        double all() {
            return length[length.length - 1];
        }
    }

    /** The exact ways: looked for to the end, however long it takes. */
    private static final ExecutorService EXACT = worker("pyundlekit-path");
    /** The shown way: kept at the player's feet, a few milliseconds at a time. */
    private static final ExecutorService QUICK = worker("pyundlekit-path-quick");

    private static ExecutorService worker(String name) {
        return Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
    }

    /** What is drawn: from the player onto the best way known. */
    private static Way way;
    /** How far along the way the player has come. */
    private static double along;
    /** The best way known, from where it was looked for. */
    private static PathSearch.Route known;
    /** Whether that only leads to the nearest place found so far, while the search goes on. */
    private static boolean soFar;
    private static BlockPos goal;
    private static ClientLevel level;
    /** The land seen so far, also what is out of sight again: else a way turns round each time some of it comes and goes. */
    private static final Long2ObjectOpenHashMap<ChunkAccess> SEEN = new Long2ObjectOpenHashMap<>();
    private static ClientLevel seenLevel;
    /** Where the player is, for the searches. */
    private static volatile Vec3 here = Vec3.ZERO;

    private static boolean quickBusy;
    private static long quickNext;
    /** Whether the best way known is a new one, to be joined to the player. */
    private static boolean fresh;

    private static boolean exactBusy;
    private static long exactSince;
    private static Vec3 exactFrom = Vec3.ZERO;
    /** Whether the player cannot get onto the best way known, or there is none. */
    private static boolean needed;
    /** Whether the way shown is not right any more; it stays until there is an answer. */
    private static boolean broken;
    /** Whether something is different since the last exact search: a block nearby, or the player left the way. */
    private static boolean changed;
    private static int misses;
    private static long missedWhen;
    /** Before this, no new search only because the way ends before the place. */
    private static long restUntil;
    /** The land around the player as it was at the last look. */
    private static BlockPos seenAt;
    private static int seen;
    /** Counts up whenever the goal changes, so a late answer for an old one is dropped; and with every exact search. */
    private static volatile int round;
    private static volatile int exactRound;

    /** For tests: what the last search cost. */
    public static volatile double lastSearchMillis;
    public static volatile double lastJoinMillis;
    public static volatile int lastVisited;
    public static volatile int searches;
    public static volatile long worstGatherNanos;
    public static volatile long worstDrawNanos;
    public static volatile int lastPieces;

    private NavPath() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(NavPath::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(NavPath::submit);
    }

    static void clear() {
        way = null;
        known = null;
        goal = null;
        level = null;
        soFar = false;
        quickBusy = false;
        quickNext = 0;
        fresh = false;
        exactBusy = false;
        needed = true;
        broken = false;
        changed = false;
        misses = 0;
        restUntil = 0;
        seenAt = null;
        round++;
        exactRound++;
    }

    /** For tests: the points of the way, or null. */
    public static double[][] points() {
        return way == null ? null : way.route.points();
    }

    /** For tests: whether the way gets all the way there. */
    public static boolean whole() {
        return way != null && way.route.whole();
    }

    /** For tests: whether the search still goes on and the way only leads to the nearest place so far. */
    public static boolean soFar() {
        return soFar;
    }

    /** For tests: how many spots of the way are inside a wall. */
    public static int dug() {
        return way == null ? 0 : way.route.dug().size();
    }

    /** For tests: how many chunks are remembered. */
    public static int remembered() {
        return SEEN.size();
    }

    /** Keeps the chunks around the player, guided or not: the way back leads through land they came through. */
    private static void remember(Minecraft client) {
        if (client.level != seenLevel) {
            SEEN.clear();
            seenLevel = client.level;
        }
        if (client.level == null || client.player == null || client.level.getGameTime() % 20 != 0) {
            return;
        }
        int cx = client.player.getBlockX() >> 4;
        int cz = client.player.getBlockZ() >> 4;
        SEEN.values().removeIf(chunk -> Math.abs(chunk.getPos().x() - cx) > KEEP || Math.abs(chunk.getPos().z() - cz) > KEEP);
        for (int z = cz - KEEP; z <= cz + KEEP; z++) {
            for (int x = cx - KEEP; x <= cx + KEEP; x++) {
                ChunkAccess chunk = client.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk != null) {
                    SEEN.put(ChunkPos.pack(x, z), chunk);
                }
            }
        }
    }

    private static void tick(Minecraft client) {
        remember(client);
        SocialHud.Nav nav = SocialHud.nav();
        if (nav == null || client.player == null || client.level == null) {
            if (goal != null) {
                clear();
            }
            return;
        }
        BlockPos to = BlockPos.containing(nav.x(), nav.y(), nav.z());
        if (!to.equals(goal) || client.level != level) {
            clear();
            goal = to;
            level = client.level;
        }
        long now = System.currentTimeMillis();
        Vec3 me = client.player.position();
        here = me;
        boolean lost = way == null || !follow(me);
        if (client.level.getGameTime() % 10 == 0) {
            changed |= otherLand(client);
        }
        if (!quickBusy && (known != null || way != null) && (now >= quickNext || fresh || lost && now >= quickNext - CHECK_MILLIS + LOST_MILLIS)) {
            quick(client, me, lost || fresh);
        }
        boolean far = me.distanceTo(exactFrom) > 8;
        if (exactBusy) {
            // the running search starts from a place that has nothing to do with the player any more
            if (!(needed && known != null && far && now > exactSince + CHECK_MILLIS)) {
                return;
            }
            exactRound++;
        }
        boolean start;
        if (needed) {
            // nothing found last time: soon again, then seldom unless the player has gone somewhere else or changed something
            long rest = misses == 0 ? 0 : misses < 3 ? RETRY_MILLIS : REST_MILLIS * Math.min(6, misses - 2);
            start = now >= missedWhen + rest || (far || changed) && now >= missedWhen + (long) Math.max(MOST_MILLIS, 2 * lastSearchMillis);
        } else {
            boolean onward = known != null && !known.whole() && way != null && now >= restUntil
                && (me.distanceTo(exactFrom) > ONWARD || way.all() - along < 2 * ONWARD && me.distanceTo(exactFrom) > 2);
            start = onward || changed && now > exactSince + Math.max(MOST_MILLIS, 2 * lastSearchMillis)
                || now > exactSince + Math.max(AGAIN_MILLIS, AGAIN_TIMES * lastSearchMillis);
        }
        if (start) {
            exact(client, me, lost);
        }
    }

    /** Finds the player on the way; false if they left it. */
    private static boolean follow(Vec3 me) {
        double[] at = nearest(way, me, along - BEHIND, along + AHEAD);
        if (at[1] > OFF) {
            at = nearest(way, me, 0, Double.MAX_VALUE);
        }
        if (at[1] > OFF) {
            return false;
        }
        along = at[0];
        return true;
    }

    /** Whether a block around the place of the last look is another one now; then looks around the player. */
    private static boolean otherLand(Minecraft client) {
        boolean other = seenAt != null && around(client.level, seenAt) != seen;
        seenAt = client.player.blockPosition();
        seen = around(client.level, seenAt);
        return other;
    }

    private static int around(ClientLevel level, BlockPos middle) {
        int all = 1;
        for (BlockPos at : BlockPos.betweenClosed(middle.offset(-AROUND, -AROUND_HEIGHT, -AROUND), middle.offset(AROUND, AROUND_HEIGHT, AROUND))) {
            all = 31 * all + System.identityHashCode(level.getBlockState(at));
        }
        return all;
    }

    /** How much of a breath the player has used up, in blocks of swimming; below zero if they need no air. */
    private static double used(Minecraft client) {
        if (client.player.getAbilities().invulnerable || MobEffectUtil.hasWaterBreathing(client.player)) {
            return -1;
        }
        return PathSearch.BREATH * Math.clamp(1 - client.player.getAirSupply() / (double) client.player.getMaxAirSupply(), 0, 1);
    }

    private static PathSearch search(PathTerrain land, int limit, double used) {
        PathSearch search = new PathSearch(land, limit);
        search.breathes = used >= 0;
        search.used = Math.max(0, used);
        return search;
    }

    /** The leg of a way that so many blocks along it lie on: the one after this point. */
    private static int leg(Way way, double along) {
        int leg = 0;
        while (leg < way.length.length - 2 && way.length[leg + 1] <= along) {
            leg++;
        }
        return leg;
    }

    private static double share(Way way, double along) {
        int leg = leg(way, along);
        double length = way.length[leg + 1] - way.length[leg];
        return length < 1e-6 ? 0 : Math.clamp((along - way.length[leg]) / length, 0, 1);
    }

    /** Checks that the way shown still holds, starts at the player and leaves them enough air; else joins the best way known to where they are now. */
    private static void quick(Minecraft client, Vec3 me, boolean join) {
        quickBusy = true;
        quickNext = System.currentTimeMillis() + CHECK_MILLIS;
        boolean newer = fresh;
        fresh = false;
        PathTerrain land = land(client, me);
        int mine = round;
        Way old = way;
        PathSearch.Route best = known;
        double used = used(client);
        double reached = along;
        Vec3 beside = !join && nearest(old, me, along - BEHIND, along + AHEAD)[1] > BESIDE ? point(old, along) : null;
        QUICK.execute(() -> {
            boolean stands = false;
            boolean stays = false;
            boolean holds = false;
            Way joined = null;
            long began = System.nanoTime();
            try {
                stands = old != null && new PathSearch(land, 1).holds(old.route);
                stays = !join && stands && search(land, 1, used).lasts(old.route, leg(old, reached), share(old, reached)) && (beside == null || new PathSearch(land, STEPS).joins(me.x, me.y, me.z, beside.x, beside.y, beside.z));
                holds = stays || best != null && new PathSearch(land, 1).holds(best);
                if (!stays && holds) {
                    PathSearch.Route route = search(land, ONTO, used).onto(best, me.x, me.y, me.z);
                    joined = route == null || route.points().length < 2 ? null : way(route, me);
                }
            } catch (RuntimeException ignored) {
                // the land changed while it was read; the next look gets it right
                stays = true;
            }
            lastJoinMillis = (System.nanoTime() - began) / 1e6;
            boolean keep = stays;
            boolean usable = holds;
            boolean fine = stands;
            Way answer = joined;
            client.execute(() -> {
                if (mine != round) {
                    return;
                }
                quickBusy = false;
                if (known != best || way != old) {
                    return;
                }
                if (keep) {
                    if (known == null) {
                        // back on a way that was given up when the player was somewhere else
                        known = old.route;
                        needed = false;
                    }
                    return;
                }
                if (answer != null) {
                    way = answer;
                    along = 0;
                    broken = false;
                    // from here another way may be better
                    changed |= !newer;
                    return;
                }
                quickNext = System.currentTimeMillis() + 2 * CHECK_MILLIS;
                needed = true;
                broken = !fine;
                if (!usable && known != null) {
                    known = null;
                    misses = 0;
                }
            });
        });
    }

    /** Looks for the best way from here to the end, however long it takes, and shows how far it has got every so often. */
    private static void exact(Minecraft client, Vec3 me, boolean lost) {
        exactBusy = true;
        exactSince = System.currentTimeMillis();
        exactFrom = me;
        changed = false;
        searches++;
        PathTerrain land = land(client, me);
        int mine = round;
        int turn = ++exactRound;
        BlockPos to = goal;
        // the way they are on is only given up for one that is clearly better
        PathSearch.Route on = !lost && !needed && !soFar ? way.route : null;
        double left = on == null ? 0 : on.left(leg(way, along), share(way, along));
        boolean something = known != null && !needed;
        double used = used(client);
        EXACT.execute(() -> {
            PathSearch search = search(land, LIMIT, used);
            long[] told = {System.currentTimeMillis()};
            double[][] end = {null};
            search.dropped = () -> {
                boolean over = mine != round || turn != exactRound;
                if (!over && !something && System.currentTimeMillis() - told[0] >= MOST_MILLIS) {
                    told[0] = System.currentTimeMillis();
                    PathSearch.Route part = search.nearest(to.getX(), to.getY(), to.getZ());
                    double[] last = part == null ? null : part.points()[part.points().length - 1];
                    if (last != null && part.points().length > 1 && (end[0] == null || distance(last, end[0]) > 2)) {
                        end[0] = last;
                        client.execute(() -> {
                            if (mine == round && turn == exactRound) {
                                show(client, part, me, true);
                            }
                        });
                    }
                }
                return over;
            };
            PathSearch.Route found = null;
            boolean near = false;
            boolean failed = false;
            try {
                long start = System.nanoTime();
                found = search.best(me.x, me.y, me.z, to.getX(), to.getY(), to.getZ());
                lastVisited = search.visited;
                lastSearchMillis = (System.nanoTime() - start) / 1e6;
                if (found == null && search.gaveUp) {
                    found = search.nearest(to.getX(), to.getY(), to.getZ());
                    near = found != null;
                }
            } catch (RuntimeException ignored) {
                // the land changed while it was read; the next search gets it right
                failed = true;
            }
            PathSearch.Route answer = found == null || found.points().length < 2 ? null : found;
            boolean stay = answer != null && on != null && (near && on.whole() || !search.better(answer, on, left));
            boolean part = near;
            boolean again = failed;
            client.execute(() -> {
                if (mine != round || turn != exactRound) {
                    return;
                }
                exactBusy = false;
                if (again) {
                    changed = true;
                    return;
                }
                if (part) {
                    restUntil = System.currentTimeMillis() + (long) Math.min(REST_MILLIS, 3 * lastSearchMillis);
                }
                if (answer != null && !(stay && !needed)) {
                    show(client, answer, me, false);
                }
                if (answer != null) {
                    misses = 0;
                    return;
                }
                // nobody gets there: only a way that is still right stays
                misses++;
                missedWhen = System.currentTimeMillis();
                if (soFar || !something) {
                    known = null;
                    way = soFar || broken ? null : way;
                    soFar = false;
                    needed = true;
                }
            });
        });
    }

    /** A new best way: shown at once if it starts at the player, else joined to them first. */
    private static void show(Minecraft client, PathSearch.Route route, Vec3 from, boolean part) {
        known = route;
        soFar = part;
        needed = false;
        broken = false;
        Vec3 now = client.player.position();
        Way whole = way(route, from);
        if (now.distanceTo(from) > 2 && nearest(whole, now, 0, Double.MAX_VALUE)[1] > BESIDE) {
            fresh = true;
            return;
        }
        way = whole;
        along = 0;
    }

    private static PathTerrain land(Minecraft client, Vec3 me) {
        long began = System.nanoTime();
        PathTerrain land = gather(client, me);
        worstGatherNanos = Math.max(worstGatherNanos, System.nanoTime() - began);
        return land;
    }

    private static PathTerrain gather(Minecraft client, Vec3 me) {
        int radius = KEEP;
        int size = radius * 2 + 1;
        int minX = ((int) Math.floor(me.x) >> 4) - radius;
        int minZ = ((int) Math.floor(me.z) >> 4) - radius;
        ChunkAccess[] chunks = new ChunkAccess[size * size];
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                ChunkAccess chunk = client.level.getChunkSource().getChunk(minX + x, minZ + z, ChunkStatus.FULL, false);
                chunks[z * size + x] = chunk != null || client.level != seenLevel ? chunk : SEEN.get(ChunkPos.pack(minX + x, minZ + z));
            }
        }
        return new PathTerrain(chunks, minX, minZ, size, client.level.getMinY(), client.level.getMaxY());
    }

    private static Way way(PathSearch.Route route, Vec3 from) {
        double[][] points = route.points();
        double[] length = new double[points.length];
        for (int i = 1; i < points.length; i++) {
            length[i] = length[i - 1] + distance(points[i - 1], points[i]);
        }
        return new Way(route, length, from);
    }

    private static double distance(double[] a, double[] b) {
        return Math.sqrt(Math.pow(a[0] - b[0], 2) + Math.pow(a[1] - b[1], 2) + Math.pow(a[2] - b[2], 2));
    }

    /** The point this far along the way. */
    private static Vec3 point(Way way, double at) {
        double[][] points = way.route.points();
        int i = 1;
        while (i < points.length - 1 && way.length[i] < at) {
            i++;
        }
        double leg = way.length[i] - way.length[i - 1];
        double t = leg < 1e-9 ? 0 : Math.clamp((at - way.length[i - 1]) / leg, 0, 1);
        return new Vec3(points[i - 1][0], points[i - 1][1], points[i - 1][2]).lerp(new Vec3(points[i][0], points[i][1], points[i][2]), t);
    }

    /**
     * {how far along the way the point nearest to the player is, how far away it is}, between two lengths. A height counts
     * half: jumps and falls are no detour.
     */
    private static double[] nearest(Way way, Vec3 me, double least, double most) {
        double[][] points = way.route.points();
        double best = Double.MAX_VALUE;
        double along = 0;
        for (int i = 1; i < points.length; i++) {
            if (way.length[i] < least || way.length[i - 1] > most) {
                continue;
            }
            double[] a = points[i - 1];
            double[] b = points[i];
            double dx = b[0] - a[0];
            double dy = b[1] - a[1];
            double dz = b[2] - a[2];
            double square = dx * dx + dy * dy + dz * dz;
            double t = square < 1e-9 ? 0 : Math.clamp(((me.x - a[0]) * dx + (me.y - a[1]) * dy + (me.z - a[2]) * dz) / square, 0, 1);
            double off = Math.sqrt(Math.pow(a[0] + dx * t - me.x, 2) + Math.pow((a[1] + dy * t - me.y) / 2, 2) + Math.pow(a[2] + dz * t - me.z, 2));
            if (off < best) {
                best = off;
                along = way.length[i - 1] + (way.length[i] - way.length[i - 1]) * t;
            }
        }
        return new double[] {along, best};
    }

    // ---------------------------------------------------------------- drawing

    /** The way drawn last, how far along it the player was, and how far its lights are moved to run on where the ones before were. */
    private static Way drawn;
    private static double drawnFrom;
    private static double moved;

    /** How bright a light makes the line this far along it at this time, from 0 to 1. */
    public static double light(double along, double seconds) {
        double behind = (seconds * RUN - along) % APART;
        behind += behind < 0 ? APART : 0;
        return behind < TAIL ? Math.pow(1 - behind / TAIL, 1.6) : Math.max(0, (behind - APART) / PIECE + 1);
    }

    private static void submit(LevelRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        lastPieces = 0;
        if (way == null || client.player == null || client.level != level || SocialHud.nav() == null || SocialHud.bossFight() || client.gui.hud.isHidden()) {
            return;
        }
        long began = System.nanoTime();
        Way shown = way;
        var camera = context.levelState().cameraRenderState;
        Vec3 cam = camera.pos;
        Vec3 me = client.player.getPosition(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
        double from = nearest(shown, me, along - BEHIND, along + AHEAD)[0];
        if (shown != drawn) {
            moved = drawn == null ? 0 : (moved + drawnFrom - from) % APART;
            drawn = shown;
        }
        drawnFrom = from;
        double seconds = System.nanoTime() / 1e9 % (APART / RUN);
        double all = shown.all();
        double end = Math.min(5, all * 0.4);
        double pixel = 2 / (720 * camera.projectionMatrix.m11());
        double[][] points = shown.route.points();
        java.util.List<float[]> line = new java.util.ArrayList<>();
        for (int leg = 1; leg < points.length; leg++) {
            double length = shown.length[leg] - shown.length[leg - 1];
            if (length < 1e-6 || shown.length[leg] <= from) {
                continue;
            }
            double[] a = points[leg - 1];
            double[] b = points[leg];
            double start = Math.max(0, from - shown.length[leg - 1]);
            boolean near = Math.min(Math.abs(a[0] - me.x) + Math.abs(a[2] - me.z), Math.abs(b[0] - me.x) + Math.abs(b[2] - me.z)) < 40;
            int pieces = Math.max(1, (int) Math.ceil((length - start) / (near ? PIECE : FAR_PIECE)));
            float[] last = null;
            for (int i = 0; i <= pieces; i++) {
                double at = start + (length - start) * i / pieces;
                double along = shown.length[leg - 1] + at;
                float[] cut = cut(points, leg, at / length, cam, pixel);
                double away = Math.sqrt(cut[0] * cut[0] + cut[1] * cut[1] + cut[2] * cut[2]);
                // the last factor: a way straight up goes past the player's eyes
                double light = light(along + moved, seconds);
                cut[7] = (float) light;
                cut[6] = (float) Math.max(0, (DIM + (BRIGHT - DIM) * light) * Math.min(1, (along - from) / 1.2) * Math.min(1, (all - along) / end) * Math.min(1, (away - 0.4) / 0.8));
                if (last != null) {
                    line.add(last);
                    line.add(cut);
                }
                last = cut;
            }
        }
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugQuads(), (pose, vc) -> {
            for (int i = 0; i < line.size(); i += 2) {
                float[] a = line.get(i);
                float[] b = line.get(i + 1);
                band(pose, vc, a, b, -1, (float) (-LINE / GLOW), GLOW_SHARE, GLOW_COLOR, GLOW_COLOR);
                band(pose, vc, a, b, (float) (-LINE / GLOW), (float) (LINE / GLOW), 1, LINE_COLOR, LIGHT_COLOR);
                band(pose, vc, a, b, (float) (LINE / GLOW), 1, GLOW_SHARE, GLOW_COLOR, GLOW_COLOR);
            }
        });
        lastPieces = line.size() / 2;
        worstDrawNanos = Math.max(worstDrawNanos, System.nanoTime() - began);
    }

    /** A cut across the line: {its middle from the camera, half its width as a vector, alpha, light}. */
    private static float[] cut(double[][] points, int leg, double share, Vec3 cam, double pixel) {
        double[] a = points[leg - 1];
        double[] b = points[leg];
        double x = a[0] + (b[0] - a[0]) * share - cam.x;
        double y = a[1] + (b[1] - a[1]) * share + OVER_GROUND - cam.y;
        double z = a[2] + (b[2] - a[2]) * share - cam.z;
        double away = Math.sqrt(x * x + y * y + z * z);
        // never thinner than a pixel and a half in the middle
        double half = Math.max(GLOW, away * pixel * 0.8 * GLOW / LINE);
        double[] ahead = flat(a, b);
        Vec3 side;
        if (ahead == null) {
            // straight up or down: turned towards the player around its own middle
            double across = Math.hypot(x, z);
            side = across < 1e-3 ? new Vec3(1, 0, 0) : new Vec3(-z / across, 0, x / across);
        } else if (away > TURN) {
            side = new Vec3(ahead[0], 0, ahead[1]).cross(new Vec3(x, y, z)).normalize();
            y += Math.abs(side.y) * half;
        } else {
            double sx = -ahead[1];
            double sz = ahead[0];
            // both legs of a corner end in the same cut
            double[] other = share <= 0 && leg > 1 ? flat(points[leg - 2], a) : share >= 1 && leg < points.length - 1 ? flat(b, points[leg + 1]) : null;
            if (other != null) {
                double mx = sx - other[1];
                double mz = sz + other[0];
                double square = mx * mx + mz * mz;
                if (square > 0.6) {
                    sx = 2 * mx / square;
                    sz = 2 * mz / square;
                }
            }
            side = new Vec3(sx, 0, sz);
        }
        return new float[] {(float) x, (float) y, (float) z, (float) (side.x * half), (float) (side.y * half), (float) (side.z * half), 0, 0};
    }

    /** The direction of a leg along the ground, or null if it goes straight up or down. */
    private static double[] flat(double[] a, double[] b) {
        double dx = b[0] - a[0];
        double dz = b[2] - a[2];
        double length = Math.hypot(dx, dz);
        return length < 1e-4 ? null : new double[] {dx / length, dz / length};
    }

    private static void band(PoseStack.Pose pose, VertexConsumer vc, float[] a, float[] b, float left, float right, double share, int color, int lit) {
        corner(pose, vc, a, left, share, color, lit);
        corner(pose, vc, a, right, share, color, lit);
        corner(pose, vc, b, right, share, color, lit);
        corner(pose, vc, b, left, share, color, lit);
    }

    private static void corner(PoseStack.Pose pose, VertexConsumer vc, float[] cut, float side, double share, int color, int lit) {
        vc.addVertex(pose, cut[0] + cut[3] * side, cut[1] + cut[4] * side, cut[2] + cut[5] * side).setColor((int) Math.round(cut[6] * share * 255) << 24 | ARGB.srgbLerp(cut[7], color, lit) & 0xFFFFFF);
    }
}
