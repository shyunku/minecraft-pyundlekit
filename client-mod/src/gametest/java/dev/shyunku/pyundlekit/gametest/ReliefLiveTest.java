package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.ThirstHud;
import dev.shyunku.pyundlekit.client.ThirstRelief;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * 갈증 완화 shown like a vanilla effect at 1280x720, GUI 2: after Speed in the HUD row and in the inventory
 * list with a tooltip, blinking at the end, gone at 0, and paused in creative. The time left is set with
 * /pyundle relief. Runs only when PYUNDLE_RELIEF_LIVE (host:port) is set.
 */
public final class ReliefLiveTest implements FabricClientGameTest {
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_RELIEF_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> client.options.guiScale().set(2));
        cmd(context, "gamemode survival");
        cmd(context, "tp @s 0 -60 0 200 10");
        cmd(context, "time set noon");
        cmd(context, "effect clear @s");
        cmd(context, "effect give @s minecraft:speed 1200 0");
        String me = context.computeOnClient(client -> client.getUser().getName());
        cmd(context, "pyundle relief " + me + " " + (29 * 60 + 47));
        context.runOnClient(client -> {
            client.gui.toastManager().clear();
            client.gui.hud.getChat().clearMessages(false);
        });
        context.waitTicks(40);

        // HUD: after Speed, so one slot left of the rightmost (640 - 25 * 2 = 590)
        int[] hud = ThirstRelief.lastHudBox;
        System.out.println("[ReliefLiveTest] hud box " + str(hud));
        if (hud == null || hud[0] != 590 || hud[1] != 1) {
            failures.add("hud: expected the slot after Speed at 590,1, got " + str(hud));
        }
        context.takeScreenshot("relief-hud");

        // inventory: the box under Speed, with its time
        context.setScreen(() -> new InventoryScreen(context.computeOnClient(client -> client.player)));
        context.waitTicks(10);
        int[] inv = ThirstRelief.lastInventoryBox;
        System.out.println("[ReliefLiveTest] inventory box " + str(inv) + ", time " + ThirstRelief.timeText(context.computeOnClient(client -> ThirstHud.reliefTicks())));
        if (inv == null || inv[1] != 97 + 33 || inv[0] != 410) {
            failures.add("inventory: expected the box under Speed at 410,130, got " + str(inv));
        }
        if (ThirstRelief.lastHudBox != null) {
            failures.add("hud icon still drawn while the inventory shows effects");
        }
        context.takeScreenshot("relief-inventory");
        if (inv != null) {
            context.getInput().setCursorPos((inv[0] + 40) * 2, (inv[1] + 16) * 2);
            context.waitTicks(5);
            context.takeScreenshot("relief-tooltip");
        }
        context.setScreen(() -> null);

        // the countdown pauses in creative
        cmd(context, "pyundle relief " + me + " 100");
        context.waitTicks(4);
        cmd(context, "gamemode creative");
        context.waitTicks(40);
        int paused = context.computeOnClient(client -> ThirstHud.reliefTicks());
        cmd(context, "gamemode survival");
        context.waitTicks(4);
        int resumed = context.computeOnClient(client -> ThirstHud.reliefTicks());
        System.out.println("[ReliefLiveTest] after 40 ticks in creative: " + resumed + " ticks left (set 2000)");
        if (paused != 0 || resumed < 1950) {
            failures.add("creative: hidden " + paused + ", left " + resumed + " of 2000 after 40 creative ticks");
        }

        // the last 10 s blink, then it is gone
        cmd(context, "pyundle relief " + me + " 6");
        context.waitTicks(30);
        context.takeScreenshot("relief-blink");
        context.waitTicks(110);
        System.out.println("[ReliefLiveTest] after the end: hud " + str(ThirstRelief.lastHudBox) + ", ticks " + context.computeOnClient(client -> ThirstHud.reliefTicks()));
        if (ThirstRelief.lastHudBox != null || context.computeOnClient(client -> ThirstHud.reliefTicks()) != 0) {
            failures.add("end: still shown at 0");
        }

        cmd(context, "effect clear @s");
        cmd(context, "gamemode creative");
        context.runOnClient(client -> client.options.guiScale().set(0));
        context.getInput().resizeWindow(854, 480);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (!failures.isEmpty()) {
            throw new AssertionError("relief checks failed:\n" + String.join("\n", failures));
        }
    }

    private static String str(int[] box) {
        return box == null ? "none" : java.util.Arrays.toString(box);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
