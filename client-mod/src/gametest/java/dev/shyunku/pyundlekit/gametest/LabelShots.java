package dev.shyunku.pyundlekit.gametest;

import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Screenshots of a small label at GUI scales 1 to 4, with its background box logged for a pixel check. */
final class LabelShots {
    private LabelShots() {
    }

    static void shoot(ClientGameTestContext context, String name, Supplier<double[]> box) {
        shoot(context, name, box, () -> { });
    }

    /** {@code each} runs on the client before every shot (e.g. to renew a ping before it fades). */
    static void shoot(ClientGameTestContext context, String name, Supplier<double[]> box, Runnable each) {
        int before = context.computeOnClient(client -> client.options.guiScale().get());
        // big enough for GUI scale 4
        context.getInput().resizeWindow(1280, 960);
        for (int scale = 1; scale <= 4; scale++) {
            int s = scale;
            context.runOnClient(client -> {
                client.options.guiScale().set(s);
                client.resizeGui();
            });
            context.runOnClient(client -> each.run());
            context.waitTicks(6);
            context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
            context.waitTicks(2);
            double[] b = context.computeOnClient(client -> box.get());
            int actual = context.computeOnClient(client -> client.getWindow().getGuiScale());
            System.out.println("[LabelShots] " + name + " gui " + actual + " box " + (b == null ? "none"
                : b[0] + " " + b[1] + " " + b[2] + " " + b[3]));
            context.takeScreenshot("label-" + name + "-gui" + actual);
        }
        context.runOnClient(client -> {
            client.options.guiScale().set(before);
            client.resizeGui();
        });
        context.getInput().resizeWindow(854, 480);
        context.waitTicks(2);
    }
}
