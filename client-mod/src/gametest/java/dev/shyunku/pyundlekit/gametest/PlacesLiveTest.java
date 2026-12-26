package dev.shyunku.pyundlekit.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.shyunku.pyundlekit.client.MenuData;
import dev.shyunku.pyundlekit.client.NavPath;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import dev.shyunku.pyundlekit.client.SocialHud;
import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * The places of 1.1 against a test server with real land: typed coordinates, the switches of the coordinate tab, flags,
 * the path of the guide and the pillar where I died. Runs only when PYUNDLE_PLACES_LIVE (host:port) is set; needs op.
 * PYUNDLE_PLACES_AT: "x z" of dry land to stand on.
 */
public final class PlacesLiveTest implements FabricClientGameTest {
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_PLACES_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        String[] at = System.getenv("PYUNDLE_PLACES_AT").split(" ");
        int x = Integer.parseInt(at[0]);
        int z = Integer.parseInt(at[1]);
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> client.options.guiScale().set(2));
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(60);
        context.setScreen(() -> null);
        cmd(context, "gamemode creative");
        cmd(context, "time set noon");
        cmd(context, "weather clear");
        cmd(context, "gamerule keep_inventory false");
        cmd(context, "gamerule send_command_feedback false");
        surface(context, x, z);
        context.waitTicks(100);
        for (MenuData.Waypoint old : places(context)) {
            wp(context, "delete", old.id());
        }

        // the coordinate tab: my own place in the boxes, typed ones, wrong ones
        open(context);
        int[] me = context.computeOnClient(client -> new int[] {client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ()});
        expect(context, "the boxes start with my place", client -> boxes(client).equals(me[0] + " " + me[1] + " " + me[2]));
        context.takeScreenshot("places-1-empty");
        type(context, 1, "400");
        context.takeScreenshot("places-2-wrong");
        context.getInput().pressKey(InputConstants.KEY_RETURN);
        context.waitTicks(20);
        expect(context, "a wrong height is not saved", client -> data(client).social().waypoints().isEmpty());
        type(context, 0, "" + (me[0] + 60));
        type(context, 1, "" + me[1]);
        type(context, 2, "" + (me[2] + 25));
        type(context, 3, "typed place");
        context.takeScreenshot("places-3-typed");
        context.getInput().pressKey(InputConstants.KEY_RETURN);
        context.waitTicks(30);
        expect(context, "a typed place is saved", client -> data(client).social().waypoints().stream()
            .anyMatch(p -> p.name().equals("typed place") && p.x() == me[0] + 60 && p.z() == me[2] + 25 && p.shown()));
        expect(context, "the boxes show my place again", client -> boxes(client).equals(me[0] + " " + me[1] + " " + me[2]));
        // walking on fills them again, also after something was typed
        type(context, 0, "123");
        cmd(context, "tp @s ~3 ~ ~");
        context.waitTicks(15);
        expect(context, "another block: the boxes follow", client -> boxes(client).equals((me[0] + 3) + " " + client.player.getBlockY() + " " + me[2]));
        String[][] more = {{"마을", "-140", "40"}, {"광산", "-900", "-1300"}, {"용암 호수", "35", "-90"}};
        for (String[] m : more) {
            save(context, m[0], me[0] + Integer.parseInt(m[1]), me[1] + 5, me[2] + Integer.parseInt(m[2]));
        }

        // the switches, by the mouse
        expect(context, "all are shown from the start", client -> SocialHud.shown().size() == 4);
        click(context, 0, "show");
        expect(context, "three are shown", client -> data(client).social().waypoints().stream().filter(MenuData.Waypoint::shown).count() == 3 && SocialHud.shown().size() == 3);
        click(context, 1, "guide");
        expect(context, "the guide is on", client -> SocialHud.nav() != null && SocialHud.nav().id() == data(client).social().nav());
        context.getInput().setCursorPos(4, 4);
        context.waitTicks(5);
        context.takeScreenshot("places-4-list");
        long guided = context.computeOnClient(client -> data(client).social().nav());
        int before = context.computeOnClient(client -> hits(client).size());
        expect(context, "the guided one's other switch rests", client -> data(client).social().waypoints().stream().anyMatch(p -> p.id() == guided && p.shown()));
        click(context, 1, "guide");
        expect(context, "the guide is off, the flag is still on", client -> data(client).social().nav() == 0
            && data(client).social().waypoints().stream().anyMatch(p -> p.id() == guided && p.shown()));
        expect(context, "and the switch can be used again", client -> hits(client).size() == before + 1);
        hover(context, 0, "delete");
        context.takeScreenshot("places-5-tip");
        context.setScreen(() -> null);

        // flags and names, on the land and on the strip
        look(context, me[0] + 60, me[1], me[2] + 25);
        context.waitTicks(15);
        context.takeScreenshot("places-6-flags");
        cmd(context, "tp @s ~ ~ ~ 180 0");
        context.waitTicks(15);
        context.takeScreenshot("places-7-flags-behind");

        // the path to a near place, to one behind a hill and to one far away
        List<MenuData.Waypoint> all = places(context);
        long near = all.stream().filter(p -> p.name().equals("typed place")).findFirst().orElseThrow().id();
        int groundY = context.computeOnClient(client -> client.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, me[0] + 60, me[2] + 25));
        wp(context, "delete", near);
        save(context, "가까운 곳", me[0] + 60, groundY, me[2] + 25);
        long goal = places(context).stream().filter(p -> p.name().equals("가까운 곳")).findFirst().orElseThrow().id();
        context.setScreen(() -> null);
        surface(context, x, z);
        wp(context, "nav", goal);
        look(context, me[0] + 60, groundY, me[2] + 25);
        cmd(context, "tp @s ~ ~ ~ ~ 22");
        context.waitTicks(60);
        path(context, "near");
        expect(context, "a path to a near place", client -> NavPath.points() != null && NavPath.whole() && NavPath.lastPieces > 0);
        context.takeScreenshot("places-8-path");
        context.waitTicks(4);
        context.takeScreenshot("places-9-path-moved");
        cmd(context, "tp @s ~ ~ ~ ~ 60");
        context.waitTicks(6);
        context.takeScreenshot("places-10-path-down");
        cmd(context, "tp @s ~8 ~30 ~8 -60 50");
        context.waitTicks(40);
        path(context, "from the air");
        context.takeScreenshot("places-11-path-air");
        surface(context, x, z);
        cmd(context, "summon minecraft:wither ~10 ~12 ~10 {NoAI:1b,Silent:1b,Invulnerable:1b}");
        context.waitTicks(40);
        look(context, me[0] + 60, groundY, me[2] + 25);
        context.waitTicks(10);
        expect(context, "no path in a boss fight, but the flag", client -> SocialHud.bossFight() && NavPath.lastPieces == 0 && SocialHud.nav() != null);
        context.takeScreenshot("places-12-boss");
        cmd(context, "kill @e[type=minecraft:wither]");
        context.waitTicks(80);
        expect(context, "the path is back afterwards", client -> !SocialHud.bossFight() && NavPath.lastPieces > 0);
        // high over the ground no way can be found from: the line that was there stays
        cmd(context, "gamemode spectator");
        cmd(context, "tp @s ~ ~90 ~");
        context.waitTicks(100);
        expect(context, "no new way from the sky: the line stays", client -> NavPath.points() != null);
        cmd(context, "tp @s ~ ~-90 ~");
        cmd(context, "gamemode creative");
        context.waitTicks(40);
        long far = places(context).stream().filter(p -> p.name().equals("광산")).findFirst().orElseThrow().id();
        context.setScreen(() -> null);
        wp(context, "nav", far);
        look(context, me[0] - 900, me[1], me[2] - 1300);
        cmd(context, "tp @s ~ ~ ~ ~ 18");
        context.waitTicks(60);
        path(context, "far");
        expect(context, "a far place: part of the way", client -> NavPath.points() != null && !NavPath.whole());
        context.takeScreenshot("places-13-path-far");
        context.runOnClient(client -> NavPath.worstDrawNanos = NavPath.worstGatherNanos = 0);
        // along the way: it is made longer on the go
        double[] first = context.computeOnClient(client -> { double[][] p = NavPath.points(); return p[p.length - 1]; });
        for (int i = 0; i < 12; i++) {
            double[] step = context.computeOnClient(client -> next(client.player.position()));
            if (step == null) {
                break;
            }
            cmd(context, "tp @s " + step[0] + " " + step[1] + " " + step[2]);
            context.waitTicks(16);
        }
        path(context, "far, 12 steps on");
        expect(context, "it goes on while walking", client -> { double[][] p = NavPath.points(); return p != null && Math.hypot(p[p.length - 1][0] - first[0], p[p.length - 1][2] - first[2]) > 4; });
        wp(context, "nav", 0);
        expect(context, "guide off: no path", client -> NavPath.points() == null);

        // a deep hole with a tunnel at its bottom: nobody walks out of it, so the path goes up through the opening
        surface(context, x, z);
        cmd(context, "fill ~-3 ~-14 ~-3 ~3 ~-2 ~9 minecraft:obsidian");
        cmd(context, "fill ~ ~-12 ~ ~ ~-11 ~6 minecraft:air");
        cmd(context, "fill ~ ~-12 ~6 ~ ~3 ~6 minecraft:air");
        wp(context, "nav", goal);
        cmd(context, "tp @s ~ ~-12 ~ 0 0");
        context.waitTicks(60);
        path(context, "out of a hole");
        expect(context, "out of a hole: up through the opening", client -> { double[][] p = NavPath.points(); return p != null && NavPath.whole() && java.util.Arrays.stream(p).anyMatch(spot -> spot[1] > p[0][1] + 5); });
        context.takeScreenshot("places-20-hole-tunnel");
        cmd(context, "tp @s ~ ~ ~6 0 -80");
        context.waitTicks(30);
        context.takeScreenshot("places-21-hole-up");
        cmd(context, "fill ~ ~12 ~ ~ ~8 ~ minecraft:obsidian");
        context.waitTicks(100);
        expect(context, "the opening shut with obsidian: no path", client -> NavPath.points() == null);
        cmd(context, "fill ~-3 ~-2 ~-9 ~3 ~10 ~3 minecraft:stone replace minecraft:obsidian");
        // after three misses it rests for a while; choosing the place again looks at once
        wp(context, "nav", 0);
        wp(context, "nav", goal);
        context.waitTicks(60);
        path(context, "out of stone");
        expect(context, "shut in by stone: dig out", client -> { double[][] p = NavPath.points(); return p != null && NavPath.whole() && NavPath.dug() > 0; });
        cmd(context, "tp @s ~ ~ ~ 0 0");
        context.waitTicks(10);
        context.takeScreenshot("places-22-dig");
        wp(context, "nav", 0);

        // where I died; what lies there from an earlier run goes first
        surface(context, x, z);
        cmd(context, "kill @e[type=minecraft:item]");
        context.waitTicks(60);
        expect(context, "no place of death yet", client -> SocialHud.deaths().isEmpty());
        cmd(context, "gamemode survival");
        cmd(context, "clear @s");
        die(context, "diamond_sword", "iron_pickaxe", "bread 12", "cobblestone 64", "oak_log 20");
        expect(context, "one place of death", client -> SocialHud.deaths().size() == 1);
        double[] grave = context.computeOnClient(client -> { SocialHud.Death d = SocialHud.deaths().getFirst(); return new double[] {d.x(), d.y(), d.z()}; });
        open(context);
        context.waitTicks(10);
        expect(context, "it is in the coordinate tab", client -> data(client).social().deaths().size() == 1);
        context.takeScreenshot("places-14-menu-death");
        click(context, 0, "show");
        expect(context, "its switch hides it", client -> !SocialHud.deaths().getFirst().on());
        click(context, 0, "show");
        context.setScreen(() -> null);
        for (int[] from : new int[][] {{150, 40}, {45, 10}, {9, 3}, {3, 0}}) {
            surface(context, (int) grave[0] + from[0], (int) grave[2] + from[1]);
            context.waitTicks(from[0] > 100 ? 80 : 30);
            look(context, grave[0], grave[1] + (from[0] > 20 ? from[0] / 5.0 : 2), grave[2]);
            context.waitTicks(10);
            context.takeScreenshot("places-15-pillar-" + from[0]);
            if (from[0] > 20) {
                look(context, grave[0], grave[1] + from[0], grave[2]);
                context.waitTicks(10);
                context.takeScreenshot("places-15-pillar-up-" + from[0]);
            }
        }
        surface(context, (int) grave[0] + 45, (int) grave[2] + 10);
        look(context, grave[0], grave[1] + 9, grave[2]);
        cmd(context, "time set midnight");
        context.waitTicks(20);
        context.takeScreenshot("places-16-pillar-night");
        cmd(context, "tp @s ~ ~-25 ~");
        context.waitTicks(10);
        context.takeScreenshot("places-17-pillar-from-below");
        cmd(context, "time set noon");
        context.getInput().resizeWindow(720, 480);
        open(context);
        context.takeScreenshot("places-18-small");
        context.setScreen(() -> null);
        context.getInput().resizeWindow(1280, 720);
        // once more at the same place
        cmd(context, "tp @s " + (grave[0] + 6) + " " + (grave[1] + 1) + " " + (grave[2] + 6));
        context.waitTicks(10);
        cmd(context, "gamemode survival");
        die(context, "bread 3");
        expect(context, "two places of death", client -> SocialHud.deaths().size() == 2);
        surface(context, (int) grave[0] + 45, (int) grave[2] + 10);
        context.waitTicks(30);
        look(context, grave[0], grave[1] + 9, grave[2]);
        context.waitTicks(10);
        context.takeScreenshot("places-19-twice");
        cmd(context, "gamemode survival");
        cmd(context, "tp @s " + grave[0] + " " + grave[1] + " " + grave[2]);
        cmd(context, "tp @e[type=minecraft:item,distance=..24] @s");
        context.waitTicks(80);
        expect(context, "everything picked up: gone", client -> SocialHud.deaths().isEmpty());

        cmd(context, "gamemode creative");
        for (MenuData.Waypoint old : places(context)) {
            wp(context, "delete", old.id());
        }
        context.setScreen(() -> null);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (!failures.isEmpty()) {
            throw new AssertionError("places checks failed:\n" + String.join("\n", failures));
        }
    }

    /** Dies with these things and comes back in creative mode. */
    private static void die(ClientGameTestContext context, String... items) {
        for (String item : items) {
            cmd(context, "give @s minecraft:" + item);
        }
        cmd(context, "kill @s");
        context.waitTicks(30);
        context.runOnClient(client -> client.player.respawn());
        context.waitTicks(60);
        context.setScreen(() -> null);
        cmd(context, "gamemode creative");
    }

    /** The first corner of the path at least five blocks further on than the player. */
    private static double[] next(net.minecraft.world.phys.Vec3 me) {
        double[][] points = NavPath.points();
        if (points == null) {
            return null;
        }
        int at = 0;
        for (int i = 1; i < points.length; i++) {
            if (me.distanceToSqr(points[i][0], points[i][1], points[i][2]) < me.distanceToSqr(points[at][0], points[at][1], points[at][2])) {
                at = i;
            }
        }
        while (at < points.length - 1 && me.distanceTo(new net.minecraft.world.phys.Vec3(points[at][0], points[at][1], points[at][2])) < 5) {
            at++;
        }
        return points[at];
    }

    private static void path(ClientGameTestContext context, String what) {
        String line = context.computeOnClient(client -> String.format(java.util.Locale.ROOT, "%s, %d pieces; search %.1f ms over %d spots; at worst %.2f ms to gather, %.2f ms to draw",
            NavPath.points() == null ? "none" : NavPath.points().length + " points, " + (NavPath.whole() ? "whole" : "part"), NavPath.lastPieces,
            NavPath.lastSearchMillis, NavPath.lastVisited, NavPath.worstGatherNanos / 1e6, NavPath.worstDrawNanos / 1e6));
        System.out.println("[PlacesLiveTest] path " + what + ": " + line);
    }

    private void expect(ClientGameTestContext context, String what, Predicate<Minecraft> test) {
        boolean ok = context.computeOnClient(client -> {
            try {
                return test.test(client);
            } catch (RuntimeException exception) {
                System.out.println("[PlacesLiveTest] " + exception);
                return false;
            }
        });
        System.out.println("[PlacesLiveTest] " + (ok ? "PASS " : "FAIL ") + what);
        if (!ok) {
            failures.add(what);
        }
    }

    // ----- the menu

    private static void open(ClientGameTestContext context) {
        context.setScreen(() -> null);
        context.runOnClient(client -> PyundleKitClient.requestMenu("coords"));
        context.waitFor(client -> client.gui.screen() instanceof PyundleMenuScreen, 20 * 10);
        context.waitTicks(20);
    }

    private static List<MenuData.Waypoint> places(ClientGameTestContext context) {
        open(context);
        return context.computeOnClient(client -> List.copyOf(data(client).social().waypoints()));
    }

    private static MenuData data(Minecraft client) {
        return ((PyundleMenuScreen) client.gui.screen()).data();
    }

    private static Object field(Object of, String name) {
        try {
            Field field = PyundleMenuScreen.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(of);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static String boxes(Minecraft client) {
        EditBox[] boxes = (EditBox[]) field(client.gui.screen(), "placeBoxes");
        return boxes[0].getValue() + " " + boxes[1].getValue() + " " + boxes[2].getValue();
    }

    /** Clicks a box (3 = the name) and writes over what is in it. */
    private static void type(ClientGameTestContext context, int box, String text) {
        double[] at = context.computeOnClient(client -> {
            EditBox b = box == 3 ? (EditBox) field(client.gui.screen(), "nameBox") : ((EditBox[]) field(client.gui.screen(), "placeBoxes"))[box];
            double scale = client.getWindow().getGuiScale();
            return new double[] {(b.getX() + b.getWidth() / 2.0) * scale, (b.getY() + b.getHeight() / 2.0) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
        context.getInput().holdKeyFor(InputConstants.KEY_END, 1);
        for (int i = 0; i < 14; i++) {
            context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        }
        context.getInput().typeChars(text);
        context.waitTicks(3);
    }

    /** The switches and icons of the rows as {x, y, width}, in the order of the screen. */
    private static List<int[]> hits(Minecraft client) {
        List<int[]> found = new ArrayList<>();
        for (Object hit : (List<?>) field(client.gui.screen(), "hits")) {
            try {
                int[] value = new int[4];
                RecordComponent[] parts = hit.getClass().getRecordComponents();
                for (int i = 0; i < 4; i++) {
                    parts[i].getAccessor().setAccessible(true);
                    value[i] = (int) parts[i].getAccessor().invoke(hit);
                }
                if (value[3] == 16) {
                    found.add(value);
                }
            } catch (ReflectiveOperationException exception) {
                throw new AssertionError(exception);
            }
        }
        return found;
    }

    private static void hover(ClientGameTestContext context, int row, String what) {
        double[] at = context.computeOnClient(client -> {
            List<int[]> all = hits(client);
            int[] columns = all.stream().filter(h -> h[2] != 18).mapToInt(h -> h[0]).distinct().sorted().toArray();
            int x = switch (what) {
                case "show" -> columns[0] + 8;
                case "guide" -> columns[1] + 8;
                default -> all.stream().filter(h -> h[2] == 18).mapToInt(h -> h[0]).max().orElseThrow() + 9;
            };
            int y = all.stream().mapToInt(h -> h[1]).distinct().sorted().toArray()[row] + 8;
            double scale = client.getWindow().getGuiScale();
            return new double[] {x * scale, y * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.waitTicks(5);
    }

    private static void click(ClientGameTestContext context, int row, String what) {
        hover(context, row, what);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(25);
    }

    // ----- the world

    private static void save(ClientGameTestContext context, String name, int x, int y, int z) {
        send(context, "save", "name", name, "x", "" + x, "y", "" + y, "z", "" + z);
    }

    private static void wp(ClientGameTestContext context, String action, long id) {
        send(context, action, "id", "" + id);
    }

    private static void send(ClientGameTestContext context, String action, String... more) {
        context.runOnClient(client -> {
            com.google.gson.JsonObject message = new com.google.gson.JsonObject();
            message.addProperty("t", "wp");
            message.addProperty("a", action);
            for (int i = 0; i < more.length; i += 2) {
                message.addProperty(more[i], more[i + 1]);
            }
            message.addProperty("refresh", "coords");
            PyundleKitClient.send(message);
        });
        context.waitTicks(20);
    }

    /** Onto the ground at a column. */
    private static void surface(ClientGameTestContext context, int x, int z) {
        cmd(context, "tp @s " + x + " 200 " + z);
        context.waitTicks(20);
        cmd(context, "execute positioned " + x + " 0 " + z + " positioned over motion_blocking_no_leaves run tp @s ~0.5 ~ ~0.5");
        context.waitTicks(10);
    }

    private static void look(ClientGameTestContext context, double x, double y, double z) {
        cmd(context, "tp @s ~ ~ ~ facing " + x + " " + y + " " + z);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
