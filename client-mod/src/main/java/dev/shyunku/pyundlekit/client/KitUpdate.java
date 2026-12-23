package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.File;
import java.io.IOException;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * Update on kick (0.6+): right before the server turns this mod away as too old, it sends {"t":"update"}.
 * The disconnect screen is then replaced by "서버가 업데이트됐습니다. 10초 뒤 자동 업데이트 [지금] [취소]".
 * When the countdown runs out (or 지금 is pressed) the kit the player installed with is started with --auto
 * and the game closes, so the kit can replace the mod jars. The server never sends a path or a command: the
 * kit is always the copy it keeps at %LOCALAPPDATA%\Pyundle\pyundle-kit.exe. Without that file nothing is
 * replaced and the server's kick message (download it again from the wiki) stays.
 * Tests: -Dpyundlekit.kitPath=... points elsewhere, -Dpyundlekit.kitDryRun=true only records the start.
 */
public final class KitUpdate {
    static final long COUNTDOWN_MS = 10_000L;
    private static String pending;
    private static String testLaunched;

    private KitUpdate() {
    }

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> pending = null);
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof DisconnectedScreen && pending != null) {
                String need = pending;
                pending = null;
                if (kit().isFile()) {
                    client.execute(() -> client.setScreenAndShow(new Prompt(screen, need)));
                }
            }
        });
    }

    /** The server's {"t":"update","min":"0.14.0"}: remember it until the kick arrives. */
    public static void handle(JsonObject message) {
        pending = message.has("min") ? message.get("min").getAsString() : "";
    }

    static File kit() {
        String override = System.getProperty("pyundlekit.kitPath");
        if (override != null && !override.isBlank()) {
            return new File(override);
        }
        String local = System.getenv("LOCALAPPDATA");
        return new File(local == null ? "" : local, "Pyundle" + File.separator + "pyundle-kit.exe");
    }

    static void launch(Minecraft client) {
        File kit = kit();
        if (Boolean.getBoolean("pyundlekit.kitDryRun")) {
            testLaunched = kit.getPath() + " --auto";
            return;
        }
        try {
            new ProcessBuilder(kit.getPath(), "--auto").directory(kit.getParentFile()).start();
        } catch (IOException exception) {
            return;
        }
        client.stop();
    }

    /** Tests: the command the countdown started (dry run), or null. */
    public static String testLaunched() {
        return testLaunched;
    }

    public static void testClear() {
        testLaunched = null;
    }

    static String shortVersion(String version) {
        return version == null ? "" : version.replaceFirst("^(\\d+\\.\\d+)\\.0$", "$1");
    }

    /** The countdown over the disconnect screen. 취소 (or Esc) goes back to the server's message. */
    static final class Prompt extends Screen {
        private final Screen kicked;
        private final String need;
        private final long start = System.currentTimeMillis();
        private boolean started;

        Prompt(Screen kicked, String need) {
            super(Component.literal("서버가 업데이트됐습니다"));
            this.kicked = kicked;
            this.need = need;
        }

        @Override
        protected void init() {
            int y = height / 2 + 22;
            addRenderableWidget(Button.builder(Component.literal("지금"), button -> go()).bounds(width / 2 - 104, y, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal("취소"), button -> onClose()).bounds(width / 2 + 4, y, 100, 20).build());
        }

        private void go() {
            if (started) {
                return;
            }
            started = true;
            launch(minecraft);
        }

        @Override
        public void tick() {
            if (System.currentTimeMillis() - start >= COUNTDOWN_MS) {
                go();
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
            minecraft.setScreenAndShow(kicked);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
            g.fill(0, 0, width, height, 0xFF101216);
            var font = MenuFont.menu();
            int w = 260;
            int x = width / 2 - w / 2;
            int top = height / 2 - 46;
            g.fill(x, top, x + w, height / 2 + 52, 0xF0181B20);
            g.outline(x, top, w, height / 2 + 52 - top, 0xFF5A6068);
            String title = "서버가 업데이트됐습니다";
            long left = Math.max(0, COUNTDOWN_MS - (System.currentTimeMillis() - start));
            String line = started ? "편들 키트를 여는 중… 게임이 닫힙니다" : (left + 999) / 1000 + "초 뒤 자동 업데이트";
            String hint = need.isEmpty() ? "편들 키트가 새 모드를 받고 런처를 열어 줍니다" : "편들 키트가 " + shortVersion(need) + " 모드를 받고 런처를 열어 줍니다";
            g.text(font, title, (width - font.width(title)) / 2, top + 12, 0xFFFFFFFF, false);
            g.text(font, line, (width - font.width(line)) / 2, top + 32, 0xFFF0B232, false);
            g.text(font, hint, (width - font.width(hint)) / 2, top + 48, 0xFFA0A0A0, false);
            super.extractRenderState(g, mouseX, mouseY, partial);
        }
    }
}
