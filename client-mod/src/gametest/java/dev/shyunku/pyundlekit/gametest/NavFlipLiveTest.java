package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.MenuData;
import dev.shyunku.pyundlekit.client.NavPath;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import dev.shyunku.pyundlekit.client.SocialHud;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.phys.Vec3;

/**
 * The guide's line on a walk along it: it must not turn back again and again as land comes into sight and goes out of it.
 * Runs only when PYUNDLE_FLIP_LIVE (host:port) is set; needs op. PYUNDLE_FLIP_FROM and PYUNDLE_FLIP_TO: x y z.
 */
public final class NavFlipLiveTest implements FabricClientGameTest {
    /** Blocks a tick, and how much of the way ahead must not lie on what was walked already. */
    private static final double STEP = 0.35;
    private static final double AHEAD = 9;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_FLIP_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        String[] from = System.getenv("PYUNDLE_FLIP_FROM").split(" ");
        String[] to = System.getenv("PYUNDLE_FLIP_TO").split(" ");
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.runOnClient(client -> client.options.renderDistance().set(16));
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(60);
        context.setScreen(() -> null);
        cmd(context, "gamemode spectator");
        cmd(context, "tp @s " + String.join(" ", from));
        context.waitTicks(100);
        for (MenuData.Waypoint old : places(context)) {
            wp(context, "delete", "id", "" + old.id());
        }
        wp(context, "save", "name", "flip", "x", to[0], "y", to[1], "z", to[2]);
        Vec3 at = new Vec3(Double.parseDouble(from[0]), Double.parseDouble(from[1]), Double.parseDouble(from[2]));
        wp(context, "nav", "id", "" + places(context).getFirst().id());
        for (int tick = 0; tick < 200 && context.computeOnClient(client -> NavPath.points() == null); tick++) {
            hold(context, at);
        }
        List<Vec3> been = new ArrayList<>();
        double[][] last = null;
        double walked = 0;
        int turns = 0;
        boolean there = false;
        for (int tick = 0; tick < 2400 && turns < 6 && !there; tick++) {
            double[][] way = context.computeOnClient(client -> NavPath.points());
            if (way != null) {
                Vec3 next = ahead(way, at, AHEAD);
                boolean back = false;
                for (int i = 0; i < been.size() - 8; i++) {
                    back |= been.get(i).distanceTo(next) < 2;
                }
                if (way != last && last != null && back) {
                    turns++;
                    System.out.println(String.format(Locale.ROOT, "[NavFlipLiveTest] turned back after %.0f blocks at %s, %s", walked, at, context.computeOnClient(client -> NavPath.whole()) ? "whole" : "part"));
                    been.clear();
                }
                last = way;
                at = ahead(way, at, STEP);
                walked += STEP;
                if (been.isEmpty() || been.getLast().distanceTo(at) >= 1) {
                    been.add(at);
                }
            }
            hold(context, at);
            there = context.computeOnClient(client -> SocialHud.nav() == null);
        }
        System.out.println(String.format(Locale.ROOT, "[NavFlipLiveTest] %d times back, %.0f blocks walked, %s, last search %.0f ms, slowest draw %.2f ms, slowest gathering %.2f ms", turns, walked, there ? "there" : "not there", NavPath.lastSearchMillis, NavPath.worstDrawNanos / 1e6, NavPath.worstGatherNanos / 1e6));
        cmd(context, "gamemode creative");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        // once may be right: from further on more of the land is known
        if (!there || turns > 1) {
            throw new AssertionError("turned back " + turns + " times, there: " + there);
        }
        System.out.println("[NavFlipLiveTest] PASS there without turning back again and again");
    }

    /** The place so many blocks along the line from the point of it nearest to here. */
    private static Vec3 ahead(double[][] way, Vec3 at, double blocks) {
        double least = Double.MAX_VALUE;
        int leg = 1;
        Vec3 on = at;
        for (int i = 1; i < way.length; i++) {
            Vec3 a = point(way, i - 1);
            Vec3 along = point(way, i).subtract(a);
            double t = along.lengthSqr() < 1e-9 ? 0 : Math.clamp(at.subtract(a).dot(along) / along.lengthSqr(), 0, 1);
            Vec3 spot = a.add(along.scale(t));
            if (spot.distanceTo(at) < least - 1e-6) {
                least = spot.distanceTo(at);
                leg = i;
                on = spot;
            }
        }
        while (leg < way.length) {
            double left = on.distanceTo(point(way, leg));
            if (left >= blocks) {
                return on.add(point(way, leg).subtract(on).scale(blocks / left));
            }
            blocks -= left;
            on = point(way, leg++);
        }
        return on;
    }

    private static void hold(ClientGameTestContext context, Vec3 at) {
        context.runOnClient(client -> {
            client.player.setDeltaMovement(Vec3.ZERO);
            client.player.setPos(at.x, at.y, at.z);
        });
        context.waitTick();
    }

    private static Vec3 point(double[][] way, int i) {
        return new Vec3(way[i][0], way[i][1], way[i][2]);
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
