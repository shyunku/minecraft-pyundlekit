package dev.shyunku.pyundlekit.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/**
 * Title screen: a "편들 서버 접속" button, and right after the game starts a 3-second countdown that joins the
 * server (Esc cancels). The countdown runs once per game launch, never again after leaving a server.
 * The address can be pointed elsewhere with -Dpyundlekit.server=host[:port] (local tests); in a development
 * run the countdown is off unless that property is set.
 */
public final class AutoConnect {
    private static final String SERVER = "mc-pyundle.shyunku.com";
    private static final long COUNTDOWN_MS = 3000L;
    private static boolean done;

    private AutoConnect() {
    }

    public static String address() {
        String override = System.getProperty("pyundlekit.server");
        return override == null || override.isBlank() ? SERVER : override.trim();
    }

    private static boolean enabled() {
        if (!ClientSettings.get().autoConnect) {
            return false;
        }
        return !FabricLoader.getInstance().isDevelopmentEnvironment() || System.getProperty("pyundlekit.server") != null;
    }

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> done = true);
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof TitleScreen)) {
                return;
            }
            Screens.getWidgets(screen).add(Button.builder(Component.literal("편들 서버 접속"), button -> connect(client, screen))
                .bounds(6, 6, 110, 20).build());
            if (!done) {
                done = true;
                if (enabled()) {
                    client.execute(() -> client.setScreenAndShow(new Countdown(screen)));
                }
            }
        });
    }

    static void connect(Minecraft client, Screen parent) {
        String address = address();
        ConnectScreen.startConnecting(parent, client, ServerAddress.parseString(address),
            new ServerData("편들 서버", address, ServerData.Type.OTHER), false, null);
    }

    /** "편들 서버 접속 중… (ESC 취소)" over the title screen for three seconds. */
    static final class Countdown extends Screen {
        private final Screen title;
        private final long start = System.currentTimeMillis();

        Countdown(Screen title) {
            super(Component.literal("편들 서버 접속 중"));
            this.title = title;
        }

        @Override
        public void tick() {
            if (System.currentTimeMillis() - start >= COUNTDOWN_MS) {
                connect(minecraft, title);
            }
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                onClose();
                return true;
            }
            return super.keyPressed(event);
        }

        @Override
        public void onClose() {
            minecraft.setScreenAndShow(title);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
            title.extractRenderState(g, -1, -1, partial);
            g.fill(0, 0, width, height, 0xC0000000);
            var font = MenuFont.menu();
            g.fill(width / 2 - 90, height / 2 - 20, width / 2 + 90, height / 2 + 18, 0xF0181B20);
            g.outline(width / 2 - 90, height / 2 - 20, 180, 38, 0xFF5A6068);
            long left = Math.max(0, COUNTDOWN_MS - (System.currentTimeMillis() - start));
            String line = "편들 서버 접속 중… " + (left + 999) / 1000;
            String hint = "ESC 취소";
            g.text(font, line, (width - font.width(line)) / 2, height / 2 - 10, 0xFFFFFFFF, false);
            g.text(font, hint, (width - font.width(hint)) / 2, height / 2 + 4, 0xFFA0A0A0, false);
        }
    }

    /** Tests: join the server (address() honours -Dpyundlekit.server) from the current screen. */
    public static void testConnect(Minecraft client) {
        connect(client, client.gui.screen());
    }

    /** Tests: act as if the game had just started. */
    public static void testReset() {
        done = false;
    }

    /** Tests: whether the once-per-launch countdown has been used up. */
    public static boolean testDone() {
        return done;
    }
}
