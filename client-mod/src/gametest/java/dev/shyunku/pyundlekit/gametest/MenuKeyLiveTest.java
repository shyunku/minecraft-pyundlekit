package dev.shyunku.pyundlekit.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * 0.4.1 menu key: Tab by default, the player list key unbound, Tab opens and closes the menu, chat Tab
 * completion still works, the M to Tab migration moves an old M but keeps a key the player picked.
 * Runs only when PYUNDLE_KEY_LIVE (host:port) is set.
 */
public final class MenuKeyLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_KEY_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        String menuKey = context.computeOnClient(client -> PyundleKitClient.openMenuKey().saveString());
        check("fresh profile: menu key is Tab (" + menuKey + ")", "key.keyboard.tab".equals(menuKey));
        // The test framework puts vanilla keys back to their defaults between tests, so the player list key
        // is checked through the migration below (on a real start it is unbound once and saved).

        // An old 0.4.0 profile on M moves to Tab; a key the player picked stays.
        String moved = context.computeOnClient(client -> {
            PyundleKitClient.openMenuKey().setKey(InputConstants.getKey("key.keyboard.m"));
            client.options.keyPlayerList.setKey(InputConstants.getKey("key.keyboard.tab"));
            KeyMapping.resetMapping();
            PyundleKitClient.testMigrateMenuKey(client);
            return PyundleKitClient.openMenuKey().saveString() + "/" + client.options.keyPlayerList.saveString();
        });
        check("0.4.0 profile: M moves to Tab and the list key is unbound (" + moved + ")", "key.keyboard.tab/key.keyboard.unknown".equals(moved));
        String kept = context.computeOnClient(client -> {
            PyundleKitClient.openMenuKey().setKey(InputConstants.getKey("key.keyboard.g"));
            client.options.keyPlayerList.setKey(InputConstants.getKey("key.keyboard.p"));
            KeyMapping.resetMapping();
            PyundleKitClient.testMigrateMenuKey(client);
            String result = PyundleKitClient.openMenuKey().saveString() + "/" + client.options.keyPlayerList.saveString();
            PyundleKitClient.openMenuKey().setKey(InputConstants.getKey("key.keyboard.tab"));
            client.options.keyPlayerList.setKey(InputConstants.UNKNOWN);
            KeyMapping.resetMapping();
            return result;
        });
        check("customized profile: keys kept (" + kept + ")", "key.keyboard.g/key.keyboard.p".equals(kept));

        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        context.waitTicks(5);

        context.getInput().pressKey(InputConstants.KEY_TAB);
        context.waitFor(client -> client.gui.screen() instanceof PyundleMenuScreen, 20 * 10);
        context.waitTicks(10);
        context.takeScreenshot("tab-menu-open");
        context.getInput().pressKey(InputConstants.KEY_TAB);
        context.waitTicks(10);
        boolean closed = context.computeOnClient(client -> client.gui.screen() == null);
        check("Tab again closes the menu", closed);

        // Chat: Tab still completes commands.
        context.setScreen(() -> new ChatScreen("", false));
        context.waitTicks(5);
        context.getInput().typeChars("/gamem");
        context.waitTicks(10);
        context.getInput().pressKey(InputConstants.KEY_TAB);
        context.waitTicks(10);
        String typed = context.computeOnClient(client -> client.gui.screen() instanceof ChatScreen chat ? testChatText(chat) : "(closed)");
        check("chat Tab completion works (" + typed + ")", typed.startsWith("/gamemode"));
        context.setScreen(() -> null);

        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static String testChatText(ChatScreen chat) {
        for (var child : chat.children()) {
            if (child instanceof net.minecraft.client.gui.components.EditBox box) {
                return box.getValue();
            }
        }
        return "";
    }

    private static void check(String what, boolean ok) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("[MenuKeyLiveTest] ok: " + what);
    }
}
