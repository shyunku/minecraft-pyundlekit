package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.MenuData;
import dev.shyunku.pyundlekit.client.NavPath;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import dev.shyunku.pyundlekit.client.SocialHud;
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
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

/**
 * The guide's line under water: straight on without the need for air, and never further than one breath with it.
 * Runs only when PYUNDLE_SEA_LIVE (host:port) is set; needs op and the sea around 2776 57 756 of the QA world.
 */
public final class SeaLiveTest implements FabricClientGameTest {
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_SEA_LIVE");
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
        cmd(context, "gamerule send_command_feedback false");
        cmd(context, "difficulty peaceful");
        // a hit closes the menu, and the last run may have ended under water
        context.waitTicks(60);
        if (context.computeOnClient(client -> client.player.isDeadOrDying())) {
            context.runOnClient(client -> client.player.respawn());
            context.waitTicks(60);
            context.setScreen(() -> null);
        }
        cmd(context, "gamemode creative");
        cmd(context, "tp @s 2776.9 62 756.8");
        breathe(context, new Vec3(2776.9, 62, 756.8));
        for (MenuData.Waypoint old : places(context)) {
            wp(context, "delete", "id", "" + old.id());
        }
        wp(context, "save", "name", "seabed", "x", "2828", "y", "50", "z", "790");
        wp(context, "save", "name", "deep", "x", "2757", "y", "-14", "z", "743");
        wp(context, "save", "name", "near", "x", "2822", "y", "50", "z", "786");
        cmd(context, "gamemode creative");
        cmd(context, "tp @s 2776.9 57.9 756.8");
        context.waitTicks(100);
        guide(context, "seabed");
        tell(context, "creative, to the seabed");
        expect(context, "creative: straight on under water", client -> NavPath.whole() && highest() < 60);
        if (context.computeOnClient(client -> NavPath.points() == null)) {
            context.takeScreenshot("sea-0-none");
            throw new AssertionError("no line at all");
        }
        look(context, NavPath.points());
        for (int i = 0; i < 4; i++) {
            context.takeScreenshot("sea-1-creative-" + i);
            context.waitTicks(3);
        }
        cmd(context, "gamemode survival");
        cmd(context, "tp @s 2776.9 57.9 756.8");
        guide(context, "seabed");
        tell(context, "survival, to the seabed");
        expect(context, "survival: more than one breath, so up to the surface", client -> NavPath.whole() && highest() > 61.5);
        expect(context, "survival: air for all of it", client -> left(client) > 40);
        swim(context, "seabed");
        for (String mode : new String[] {"creative", "survival"}) {
            wp(context, "nav", "id", "0");
            cmd(context, "gamemode " + mode);
            cmd(context, "tp @s 2776.9 62 756.8");
            breathe(context, new Vec3(2776.9, 62, 756.8));
            long id = places(context).stream().filter(place -> place.name().equals("deep")).findFirst().orElseThrow().id();
            wp(context, "nav", "id", "" + id);
            int first = -1;
            int whole = -1;
            for (int tick = 0; tick < 1200 && whole < 0; tick++) {
                hold(context, new Vec3(2776.9, 62, 756.8));
                first = first < 0 && context.computeOnClient(client -> NavPath.points() != null) ? tick : first;
                whole = context.computeOnClient(client -> NavPath.points() != null && NavPath.whole()) ? tick : -1;
            }
            System.out.println("[SeaLiveTest] " + mode + ", deep cave: first line after " + first + " ticks, the whole after " + whole);
            tell(context, mode + ", to the deep cave");
            int done = whole;
            if (mode.equals("creative")) {
                expect(context, mode + ", deep cave: a whole way", client -> done >= 0);
            } else {
                // with one breath nobody gets there but through a wall under water (#100): the line ends before that
                expect(context, "deep cave: nothing to dig under water", client -> NavPath.points() != null && NavPath.dug() == 0);
                expect(context, "deep cave: air for all of it", client -> NavPath.points() != null && left(client) > 0);
            }
            context.takeScreenshot("sea-2-deep-" + mode);
        }
        // under water without a move: the line has to turn upwards before the air runs out
        wp(context, "nav", "id", "0");
        cmd(context, "tp @s 2811.5 62 779.5");
        breathe(context, new Vec3(2811.5, 62, 779.5));
        cmd(context, "tp @s 2811.5 55 779.5");
        guide(context, "near");
        tell(context, "survival, a short dive");
        expect(context, "a short dive: straight on", client -> NavPath.whole() && highest() < 58);
        double worst = 300;
        int turned = -1;
        for (int tick = 0; tick < 260; tick++) {
            hold(context, new Vec3(2811.5, 55, 779.5));
            if (turned < 0 && context.computeOnClient(client -> NavPath.points() != null && highest() > 61.5)) {
                turned = tick;
            }
            // with less than this left, no line could have air to spare
            if (tick % 10 == 0 && context.computeOnClient(client -> client.player.getAirSupply()) > 100) {
                worst = Math.min(worst, context.computeOnClient(client -> NavPath.points() == null ? 300 : left(client)));
            }
        }
        int when = turned;
        double least = worst;
        System.out.println("[SeaLiveTest] stayed under: up after " + when + " ticks, air " + context.computeOnClient(client -> client.player.getAirSupply()) + " left; the lines shown had at least " + Math.round(least) + " to spare");
        expect(context, "out of breath: the line goes up", client -> when > 0);
        expect(context, "no line shown needed more air than there was", client -> least > 0);
        wp(context, "nav", "id", "0");
        cmd(context, "gamemode creative");
        cmd(context, "tp @s 2776.9 80 756.8");
        cmd(context, "difficulty hard");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (!failures.isEmpty()) {
            throw new AssertionError(failures.toString());
        }
    }

    private void guide(ClientGameTestContext context, String name) {
        long id = places(context).stream().filter(place -> place.name().equals(name)).findFirst().orElseThrow().id();
        wp(context, "nav", "id", "0");
        wp(context, "nav", "id", "" + id);
        until(context, 300, client -> NavPath.points() != null && NavPath.whole());
    }

    private static void tell(ClientGameTestContext context, String what) {
        String line = context.computeOnClient(client -> String.format(Locale.ROOT, "[SeaLiveTest] %s: %s, up to y %.1f, digs %d, search %d of %.1f ms over %d spots, at %s in %s, guide %s; %.0f air now, at least %.0f on the way",
            what, NavPath.points() == null ? "no line" : NavPath.whole() ? "whole" : "part", highest(), NavPath.dug(), NavPath.searches, NavPath.lastSearchMillis, NavPath.lastVisited, client.player.position(), client.level.getBlockState(client.player.blockPosition()), SocialHud.nav(), (double) client.player.getAirSupply(), left(client)));
        System.out.println(line);
    }

    /** Along the line as fast as a swimmer in a sprint, with the server counting the air. */
    private void swim(ClientGameTestContext context, String name) {
        double[][] way = context.computeOnClient(client -> NavPath.points());
        Vec3 at = point(way, 0);
        int leg = 1;
        float healthy = context.computeOnClient(client -> client.player.getHealth());
        int least = 300;
        for (int tick = 0; tick < 1200 && leg < way.length && context.computeOnClient(client -> SocialHud.nav() != null); tick++) {
            double step = 0.28;
            while (leg < way.length && step > 0) {
                double to = at.distanceTo(point(way, leg));
                at = to <= step ? point(way, leg) : at.add(point(way, leg).subtract(at).scale(step / to));
                leg += to <= step ? 1 : 0;
                step -= Math.min(step, to);
            }
            hold(context, at);
            least = Math.min(least, context.computeOnClient(client -> client.player.getAirSupply()));
        }
        int air = least;
        System.out.println("[SeaLiveTest] swam to " + name + ": at least " + air + " air left, health " + context.computeOnClient(client -> client.player.getHealth()) + ", at " + context.computeOnClient(client -> client.player.position()));
        expect(context, "swam there with air to spare", client -> air > 40 && client.player.getHealth() >= healthy);
    }

    private static void breathe(ClientGameTestContext context, Vec3 at) {
        for (int tick = 0; tick < 200 && (tick < 20 || context.computeOnClient(client -> client.player.getAirSupply()) < 300); tick++) {
            hold(context, at);
        }
    }

    private static void hold(ClientGameTestContext context, Vec3 at) {
        context.runOnClient(client -> {
            client.player.setDeltaMovement(Vec3.ZERO);
            client.player.setPos(at.x, at.y, at.z);
        });
        context.waitTick();
    }

    private static void look(ClientGameTestContext context, double[][] way) {
        context.runOnClient(client -> {
            Vec3 to = point(way, Math.min(3, way.length - 1)).subtract(client.player.position());
            client.player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            client.player.setXRot(24);
        });
        context.waitTicks(3);
    }

    private static double highest() {
        double most = -1000;
        for (double[] point : NavPath.points() == null ? new double[0][] : NavPath.points()) {
            most = Math.max(most, point[1]);
        }
        return most;
    }

    /** The least air on the rest of the line at 5.6 blocks a second, counted from the blocks and not by the search. */
    private static double left(Minecraft client) {
        double[][] way = NavPath.points();
        double air = client.player.getAirSupply();
        double least = air;
        for (int i = 1; way != null && i < way.length; i++) {
            double length = point(way, i).distanceTo(point(way, i - 1));
            int parts = (int) Math.ceil(length * 8);
            for (int k = 0; k < parts; k++) {
                Vec3 at = point(way, i - 1).lerp(point(way, i), (k + 0.5) / parts);
                boolean under = client.level.getFluidState(BlockPos.containing(at.x, at.y + 1.01, at.z)).is(FluidTags.WATER);
                air = under ? air - length / parts / 0.28 : Math.min(300, air + 4 * length / parts / 0.28);
                least = Math.min(least, air);
            }
        }
        return least;
    }

    private static int until(ClientGameTestContext context, int most, Predicate<Minecraft> test) {
        int ticks = 0;
        while (ticks < most && !context.computeOnClient(test::test)) {
            context.waitTick();
            ticks++;
        }
        return ticks;
    }

    private static Vec3 point(double[][] way, int i) {
        return new Vec3(way[i][0], way[i][1], way[i][2]);
    }

    private void expect(ClientGameTestContext context, String what, Predicate<Minecraft> test) {
        boolean ok = context.computeOnClient(test::test);
        System.out.println("[SeaLiveTest] " + (ok ? "PASS " : "FAIL ") + what);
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
