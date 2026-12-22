package dev.shyunku.pyundlekit.client;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/**
 * Title screen: a "편들 서버 접속" button. The game never joins the server by itself (#60).
 * The address can be pointed elsewhere with -Dpyundlekit.server=host[:port] (local tests).
 */
public final class JoinButton {
    private static final String SERVER = "mc-pyundle.shyunku.com";

    private JoinButton() {
    }

    public static String address() {
        String override = System.getProperty("pyundlekit.server");
        return override == null || override.isBlank() ? SERVER : override.trim();
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof TitleScreen) {
                Screens.getWidgets(screen).add(Button.builder(Component.literal("편들 서버 접속"), button -> connect(client, screen))
                    .bounds(6, 6, 110, 20).build());
            }
        });
    }

    static void connect(Minecraft client, Screen parent) {
        String address = address();
        ConnectScreen.startConnecting(parent, client, ServerAddress.parseString(address),
            new ServerData("편들 서버", address, ServerData.Type.OTHER), false, null);
    }

    /** Tests: join the server (address() honours -Dpyundlekit.server) from the current screen. */
    public static void testConnect(Minecraft client) {
        connect(client, client.gui.screen());
    }
}
