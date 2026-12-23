package dev.shyunku.pyundlekit.gametest;

import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.client.EventMeteor;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * #81 the falling meteor: how it fades in, how steep it comes down (pictures from the side), and the slopes the server
 * really sends. Runs only when PYUNDLE_METEOR_CHECK (host:port of a test server where this player is an operator) is set.
 * PYUNDLE_METEOR_ONLY=server leaves the pictures out.
 */
public final class MeteorFallCheck implements FabricClientGameTest {
    private static final int X = 0;
    private static final int Y = 100;
    private static final int Z = 0;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_METEOR_CHECK");
        if (address == null || address.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(60);
        context.setScreen(() -> null);
        cmd(context, "gamemode spectator");
        cmd(context, "weather clear");
        context.getInput().pressKey(options -> options.keyToggleGui);

        if (!"server".equals(System.getenv("PYUNDLE_METEOR_ONLY"))) {
            pictures(context);
        }

        // what the server sends
        cmd(context, String.format("tp @s %d %d %d 0 0", X, Y + 60, Z));
        context.waitTicks(40);
        for (int i = 0; i < 3; i++) {
            cmd(context, "pyundle event meteor now " + (X + 120 + i * 40) + " " + (Z + 120));
            context.waitFor(client -> EventMeteor.showing()[0] == 1, 20 * 20);
            double[] d = context.computeOnClient(client -> quiet(() -> {
                Object fall = field().get(null);
                return new double[] {part(fall, "dx"), part(fall, "dy"), part(fall, "dz")};
            }));
            double slope = Math.toDegrees(Math.atan2(d[1], Math.hypot(d[0], d[2])));
            System.out.printf(Locale.ROOT, "[METEOR] %s server fall %d: slope %.1f, from %.0f away%n", slope >= 30 && slope <= 45 ? "PASS" : "FAIL", i + 1, slope,
                Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]));
            context.waitFor(client -> EventMeteor.showing()[0] == 0, 20 * 30);
            context.waitTicks(40);
        }
        System.out.println("[METEOR] PASS all three landed");
        context.runOnClient(net.minecraft.client.Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 200);
        context.setScreen(TitleScreen::new);
    }

    private static void pictures(ClientGameTestContext context) {
        for (String time : new String[] {"6000", "18000"}) {
            cmd(context, "time set " + time);
            // from the ground next to the landing place, towards where it appears
            cmd(context, String.format(Locale.ROOT, "tp @s %d %d %d -90 -38", X - 40, Y + 40, Z));
            context.waitTicks(60);
            for (int t : new int[] {0, 5, 10, 15, 20, 30, 40, 60, 120}) {
                shot(context, "fade-" + time + "-" + String.format("%03d", t), 38, t);
            }
        }
        cmd(context, "time set 6000");
        for (int slope : new int[] {30, 45}) {
            double side = Math.cos(Math.toRadians(slope)) * 780;
            double up = Math.sin(Math.toRadians(slope)) * 780;
            cmd(context, String.format(Locale.ROOT, "tp @s %.1f %.1f %d 180 0", X + side / 2, Y + up / 2, Z + 900));
            context.waitTicks(40);
            for (int t : new int[] {50, 80, 110, 140, 170, 195}) {
                shot(context, "side-" + slope + "-" + String.format("%03d", t), slope, t);
            }
        }
        context.runOnClient(client -> quiet(() -> {
            field().set(null, null);
            return null;
        }));
    }

    /** A picture t ticks into a fall that this client makes up. */
    private static void shot(ClientGameTestContext context, String name, double slope, int t) {
        context.runOnClient(client -> quiet(() -> {
            JsonObject m = new JsonObject();
            m.addProperty("a", "fall");
            m.addProperty("x", X);
            m.addProperty("y", Y);
            m.addProperty("z", Z);
            m.addProperty("angle", 0.0);
            m.addProperty("slope", slope);
            m.addProperty("ticks", 200);
            m.addProperty("seed", 7);
            Method handle = EventMeteor.class.getDeclaredMethod("handle", JsonObject.class);
            handle.setAccessible(true);
            handle.invoke(null, m);
            Object fall = field().get(null);
            Constructor<?> make = fall.getClass().getDeclaredConstructors()[0];
            make.setAccessible(true);
            Object[] values = new Object[make.getParameterCount()];
            var parts = fall.getClass().getRecordComponents();
            for (int i = 0; i < values.length; i++) {
                values[i] = parts[i].getName().equals("start") ? (Object) (System.currentTimeMillis() - t * 50L) : value(fall, parts[i].getName());
            }
            field().set(null, make.newInstance(values));
            client.getSoundManager().stop();
            return null;
        }));
        context.takeScreenshot(name);
    }

    private static <T> T quiet(java.util.concurrent.Callable<T> work) {
        try {
            return work.call();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static Field field() throws ReflectiveOperationException {
        Field f = EventMeteor.class.getDeclaredField("fall");
        f.setAccessible(true);
        return f;
    }

    private static Object value(Object record, String name) throws ReflectiveOperationException {
        Method m = record.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(record);
    }

    private static double part(Object record, String name) throws ReflectiveOperationException {
        return ((Number) value(record, name)).doubleValue();
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.player.connection.sendCommand(command));
        context.waitTicks(3);
    }
}
