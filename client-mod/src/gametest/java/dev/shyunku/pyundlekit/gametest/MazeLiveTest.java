package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.MenuData;
import dev.shyunku.pyundlekit.client.NavPath;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import dev.shyunku.pyundlekit.client.SocialHud;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.phys.Vec3;

/**
 * Walks through mazes along the line of the guide: it must stay, never jump through a wall, and end only at the end.
 * Runs only when PYUNDLE_MAZE_LIVE (host:port) is set; needs op. PYUNDLE_MAZES: "name x y z goalX goalY goalZ speed;..."
 */
public final class MazeLiveTest implements FabricClientGameTest {
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_MAZE_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> client.options.guiScale().set(2));
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(60);
        context.setScreen(() -> null);
        cmd(context, "gamemode creative");
        cmd(context, "gamerule send_command_feedback false");
        for (MenuData.Waypoint old : places(context)) {
            wp(context, "delete", "id", "" + old.id());
        }
        for (String one : System.getenv("PYUNDLE_MAZES").split(";")) {
            String[] maze = one.trim().split(" ");
            walk(context, maze[0], maze, Double.parseDouble(maze[7]));
        }
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (!failures.isEmpty()) {
            throw new AssertionError(failures.toString());
        }
    }

    private void walk(ClientGameTestContext context, String name, String[] maze, double speed) {
        cmd(context, "tp @s " + maze[1] + ".5 " + maze[2] + " " + maze[3] + ".5 0 10");
        context.waitTicks(100);
        wp(context, "save", "name", name, "x", maze[4], "y", maze[5], "z", maze[6]);
        long id = places(context).stream().filter(place -> place.name().equals(name)).findFirst().orElseThrow().id();
        wp(context, "nav", "id", "" + id);
        int first = 0;
        while (first < 200 && context.computeOnClient(client -> NavPath.points() == null)) {
            context.waitTick();
            first++;
        }
        boolean early = context.computeOnClient(client -> NavPath.soFar());
        int waited = first;
        while (waited < 200 && context.computeOnClient(client -> NavPath.points() == null || !NavPath.whole())) {
            context.waitTicks(2);
            waited += 2;
        }
        System.out.println(String.format(Locale.ROOT, "[MazeLiveTest] %s: first line after %d ticks%s, the whole after %d, search %.0f ms over %d spots", name, first, early ? " (to the nearest place so far)" : "", waited, NavPath.lastSearchMillis, NavPath.lastVisited));
        int soon = first;
        expect(context, name + ": a first line within a second and a half", client -> soon <= 30);
        expect(context, name + ": a whole way", client -> NavPath.points() != null && NavPath.whole());
        double[][] way = context.computeOnClient(client -> NavPath.points());
        if (way == null) {
            return;
        }
        if (speed <= 0) {
            walled(context, name, way);
            wp(context, "nav", "id", "0");
            return;
        }
        shot(context, "maze-" + name + "-0-door");
        Vec3 at = new Vec3(way[0][0], way[0][1], way[0][2]);
        double all = 0;
        for (int i = 1; i < way.length; i++) {
            all += point(way, i).distanceTo(point(way, i - 1));
        }
        double gone = 0;
        double before = -1;
        double back = 0;
        double ahead = 0;
        int without = 0;
        int changes = 0;
        double restAtEnd = -1;
        double[][] last = way;
        int leg = 1;
        int shots = 1;
        for (int tick = 0; tick < 3000 && leg < way.length; tick++) {
            double step = speed / 20;
            while (leg < way.length && step > 0) {
                double to = at.distanceTo(point(way, leg));
                if (to <= step) {
                    at = point(way, leg++);
                    step -= to;
                    gone += to;
                } else {
                    at = at.add(point(way, leg).subtract(at).scale(step / to));
                    gone += step;
                    step = 0;
                }
            }
            Vec3 now = at;
            Vec3 view = leg < way.length ? point(way, Math.min(way.length - 1, leg)) : at;
            context.runOnClient(client -> {
                client.player.getAbilities().flying = true;
                client.player.setDeltaMovement(Vec3.ZERO);
                client.player.setPos(now.x, now.y, now.z);
                if (view.distanceTo(now) > 0.3 && Math.hypot(view.x - now.x, view.z - now.z) > 0.1) {
                    client.player.setYRot((float) Math.toDegrees(Math.atan2(-(view.x - now.x), view.z - now.z)));
                    client.player.setXRot(18);
                }
            });
            context.waitTick();
            double[][] shown = context.computeOnClient(client -> NavPath.points());
            boolean guided = context.computeOnClient(client -> SocialHud.nav() != null);
            if (!guided) {
                restAtEnd = all - gone;
                break;
            }
            if (shown == null) {
                without++;
                before = -1;
                continue;
            }
            double along = along();
            if (shown != last) {
                changes++;
                last = shown;
            } else if (before >= 0) {
                back = Math.max(back, before - along);
                ahead = Math.max(ahead, along - before);
            }
            before = along;
            if (gone > all * shots / 5 && shots < 5) {
                shot(context, "maze-" + name + "-" + shots++);
            }
        }
        if (restAtEnd < 0) {
            context.waitTicks(60);
            restAtEnd = context.computeOnClient(client -> SocialHud.nav() == null) ? 0 : -1;
        }
        System.out.println(String.format(Locale.ROOT, "[MazeLiveTest] %s: %.0f blocks at %.1f a second; new lines %d, ticks without a line %d, progress jumped %.1f back and %.1f ahead at most; guide ended %.1f blocks before the end",
            name, all, speed, changes, without, back, ahead, restAtEnd));
        double jumped = Math.max(back, ahead);
        int missing = without;
        double rest = restAtEnd;
        expect(context, name + ": there was a line all the way", client -> missing == 0);
        expect(context, name + ": the line never jumped through a wall", client -> jumped < speed / 20 * 4 + 1.5);
        expect(context, name + ": the guide ended at the end, not earlier", client -> rest >= 0 && rest < 7);
        aside(context, name, id, way);
    }

    /** Suddenly on the other side of a wall, where the way comes by much later: the rest is shown from there. */
    private void aside(ClientGameTestContext context, String name, long id, double[][] way) {
        int from = -1;
        int to = -1;
        for (int i = 1; i < way.length && from < 0; i++) {
            for (int j = i + 12; j < way.length - 6; j++) {
                double far = Math.hypot(way[i][0] - way[j][0], way[i][2] - way[j][2]);
                if (Math.abs(way[i][1] - way[j][1]) < 0.1 && far > 1.3 && far < 2.9) {
                    from = i;
                    to = j;
                    break;
                }
            }
        }
        if (from < 0) {
            System.out.println("[MazeLiveTest] " + name + ": the way never comes by itself");
            return;
        }
        double[] a = way[from];
        double[] b = way[to];
        put(context, a);
        context.waitTicks(20);
        wp(context, "nav", "id", "" + id);
        context.waitTicks(100);
        double before = context.computeOnClient(client -> rest());
        put(context, b);
        int joined = 0;
        while (joined < 100 && context.computeOnClient(client -> NavPath.points() == null || Math.abs(rest() - before) < 1 || point(NavPath.points(), 0).distanceTo(client.player.position()) > 2)) {
            context.waitTick();
            joined++;
        }
        int ticks = joined;
        System.out.println(String.format(Locale.ROOT, "[MazeLiveTest] %s: new line from there after %d ticks, joined in %.0f ms", name, ticks, NavPath.lastJoinMillis));
        expect(context, name + ": the new line within a second", client -> ticks <= 20);
        context.waitTicks(100);
        double after = context.computeOnClient(client -> rest());
        double expected = 0;
        for (int i = to + 1; i < way.length; i++) {
            expected += point(way, i).distanceTo(point(way, i - 1));
        }
        double should = expected;
        System.out.println(String.format(Locale.ROOT, "[MazeLiveTest] %s: %.1f blocks aside through a wall; rest %.0f, then %.0f, should be %.0f", name, Math.hypot(a[0] - b[0], a[2] - b[2]), before, after, should));
        expect(context, name + ": behind a wall the line starts anew from there", client -> after > 0 && Math.abs(after - should) < should * 0.1 + 6);
        walled(context, name, way);
        wp(context, "nav", "id", "0");
    }

    /** Somebody walls the player in and opens it again; they stand still all the while. */
    private void walled(ClientGameTestContext context, String name, double[][] way) {
        double[] at = way[0];
        put(context, at);
        int there0 = until(context, 200, client -> NavPath.points() != null && NavPath.whole() && point(NavPath.points(), 0).distanceTo(client.player.position()) < 3);
        expect(context, name + ": back at the door, a line from there after " + there0 + " ticks", client -> there0 < 40);
        context.waitTicks(100);
        expect(context, name + ": and it stays", client -> NavPath.points() != null && NavPath.whole());
        System.out.println("[MazeLiveTest] " + name + ": at " + context.computeOnClient(client -> client.player.position() + ", guide " + SocialHud.nav() + ", line " + (NavPath.points() == null ? "none" : NavPath.points().length + " points from " + point(NavPath.points(), 0))));
        String here = String.format(Locale.ROOT, "%d %d %d ", (int) Math.floor(at[0]) - 1, (int) Math.floor(at[1]) - 1, (int) Math.floor(at[2]) - 1);
        String there = String.format(Locale.ROOT, "%d %d %d ", (int) Math.floor(at[0]) + 1, (int) Math.floor(at[1]) + 2, (int) Math.floor(at[2]) + 1);
        cmd(context, "fill " + here + there + "minecraft:bedrock outline");
        System.out.println("[MazeLiveTest] " + name + ": just shut in, line " + context.computeOnClient(client -> NavPath.points() != null) + ", over the head " + context.computeOnClient(client -> client.level.getBlockState(client.player.blockPosition().above(2)).toString()));
        int gone = until(context, 200, client -> NavPath.points() == null);
        expect(context, name + ": shut in, no line after " + gone + " ticks", client -> gone < 100);
        context.waitTicks(200);
        cmd(context, "fill " + here + there + "minecraft:air outline");
        cmd(context, "fill " + here + there.split(" ")[0] + " " + here.split(" ")[1] + " " + there.split(" ")[2] + " minecraft:smooth_quartz");
        int back = until(context, 400, client -> NavPath.points() != null && NavPath.whole());
        expect(context, name + ": opened, the line is back after " + back + " ticks", client -> back < 100);
    }

    private static int until(ClientGameTestContext context, int most, Predicate<Minecraft> test) {
        int ticks = 0;
        while (ticks < most && !context.computeOnClient(test::test)) {
            context.waitTick();
            ticks++;
        }
        return ticks;
    }

    private static void put(ClientGameTestContext context, double[] at) {
        cmd(context, String.format(Locale.ROOT, "tp @s %.3f %.3f %.3f", at[0], at[1], at[2]));
    }

    /** How much of the line is left. */
    private static double rest() {
        double[][] shown = NavPath.points();
        if (shown == null) {
            return -1;
        }
        double all = 0;
        for (int i = 1; i < shown.length; i++) {
            all += point(shown, i).distanceTo(point(shown, i - 1));
        }
        return all - along();
    }

    private static double along() {
        try {
            Field field = NavPath.class.getDeclaredField("along");
            field.setAccessible(true);
            return field.getDouble(null);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static Vec3 point(double[][] way, int i) {
        return new Vec3(way[i][0], way[i][1], way[i][2]);
    }

    private static void shot(ClientGameTestContext context, String name) {
        context.takeScreenshot(name);
    }

    private void expect(ClientGameTestContext context, String what, Predicate<Minecraft> test) {
        boolean ok = context.computeOnClient(test::test);
        System.out.println("[MazeLiveTest] " + (ok ? "PASS " : "FAIL ") + what);
        if (!ok) {
            failures.add(what);
        }
    }

    private static List<MenuData.Waypoint> places(ClientGameTestContext context) {
        context.setScreen(() -> null);
        context.runOnClient(client -> PyundleKitClient.requestMenu("coords"));
        context.waitFor(client -> client.gui.screen() instanceof PyundleMenuScreen, 200);
        context.waitTicks(20);
        List<MenuData.Waypoint> found = context.computeOnClient(client -> List.copyOf(((PyundleMenuScreen) client.gui.screen()).data().social().waypoints()));
        context.setScreen(() -> null);
        return found;
    }

    private static void wp(ClientGameTestContext context, String action, String... more) {
        context.runOnClient(client -> {
            com.google.gson.JsonObject message = new com.google.gson.JsonObject();
            message.addProperty("t", "wp");
            message.addProperty("a", action);
            for (int i = 0; i < more.length; i += 2) {
                if (more[i].equals("id")) {
                    message.addProperty("id", Long.parseLong(more[i + 1]));
                } else {
                    message.addProperty(more[i], more[i + 1]);
                }
            }
            message.addProperty("refresh", "coords");
            PyundleKitClient.send(message);
        });
        context.waitTicks(20);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
