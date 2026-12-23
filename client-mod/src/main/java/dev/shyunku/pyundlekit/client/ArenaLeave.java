package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The arena's leave button (#36 leave mock, owner 2026-12-21): in the pause (ESC) screen, right above 연결 끊기,
 * a vanilla button of the same size with red text, only inside an arena (owner: no button always on screen).
 * During the fight it reads 포기하기 and asks first in a menu-style window (lives, time and party left); after a
 * kill or a wipe, or with no life left, it reads 나가기 and leaves at once.
 */
public final class ArenaLeave {
    private static final int X = 3;
    private static final int Y = 3;
    private static final int H = 12;
    private static final int RED = 0xFFFF6B6B;
    private static final int PANEL = 0xF7121416;
    private static final int BORDER = 0xFF3A3E44;
    private static final int LINE = 0xFF2C3036;
    private static final int TEXT = 0xFFE9ECEF;
    private static final int MUTED = 0xFFAEB6BE;
    private static final int DIM = 0xFF4A4F55;

    private ArenaLeave() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof net.minecraft.client.gui.screens.PauseScreen) || !ArenaHud.inArena()) {
                return;
            }
            java.util.List<net.minecraft.client.gui.components.AbstractWidget> buttons =
                net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen);
            net.minecraft.client.gui.components.AbstractWidget disconnect = null;
            for (var w : buttons) {
                if (w.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                    && (t.getKey().equals("menu.disconnect") || t.getKey().equals("menu.returnToMenu"))) {
                    disconnect = w;
                }
            }
            if (disconnect == null) {
                return;
            }
            int y = disconnect.getY();
            int step = disconnect.getHeight() + 4;
            // everything from 연결 끊기 down moves one row lower
            for (var w : buttons) {
                if (w.getY() >= y) {
                    w.setY(w.getY() + step);
                }
            }
            Component text = Component.literal(label()).withStyle(st -> st.withColor(RED & 0xFFFFFF));
            Component tip = Component.translatable(free() ? "pyundlekit.arena.leave.tooltip" : "pyundlekit.arena.giveup.tooltip");
            buttons.add(net.minecraft.client.gui.components.Button.builder(text, b -> press(screen))
                .bounds(disconnect.getX(), y, disconnect.getWidth(), disconnect.getHeight())
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(tip)).build());
        });
    }

    private static boolean free() {
        return ArenaHud.done() || ArenaHud.myLives() == 0;
    }

    private static String label() {
        return free() ? "나가기" : "포기하기";
    }

    private static void press(Screen from) {
        if (free()) {
            send(false);
            Minecraft.getInstance().gui.setScreen(null);
        } else {
            Minecraft.getInstance().setScreenAndShow(new Confirm(from));
        }
    }

    private static void send(boolean confirm) {
        JsonObject m = new JsonObject();
        m.addProperty("t", "arenaLeave");
        if (confirm) {
            m.addProperty("confirm", true);
        }
        PyundleKitClient.send(m);
    }

    /** The give-up window, in the menu style of the entry window. */
    static final class Confirm extends Screen {
        private static final int W = 270;
        private static final int BH = 96;
        private final Screen back;
        private final Font ui = MenuFont.menu();
        private int cancelX;
        private int goX;
        private int by;

        Confirm(Screen back) {
            super(Component.literal("포기하기"));
            this.back = back;
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            g.fill(0, 0, width, height, 0x73000000);
            int x = (width - W) / 2;
            int y = (height - BH) / 2;
            g.fill(x, y, x + W, y + BH, PANEL);
            g.outline(x, y, W, BH, BORDER);
            g.fill(x + 1, y + 21, x + W - 1, y + 22, LINE);
            g.text(ui, ArenaHud.bossName() + " 아레나를 포기할까요?", x + 9, y + 7, TEXT, false);
            g.text(ui, "포기하면 보상도 인장도 받지 못하고,", x + 9, y + 29, TEXT, false);
            g.text(ui, "이번 판엔 다시 들어올 수 없습니다.", x + 9, y + 41, TEXT, false);
            // lives, time and party left
            int ky = y + 56;
            int kx = x + 9;
            g.text(ui, "남은 목숨", kx, ky, MUTED, false);
            kx += ui.width("남은 목숨") + 3;
            int lives = Math.max(0, ArenaHud.myLives());
            String full = "♥".repeat(lives);
            String lost = "♥".repeat(Math.max(0, ArenaHud.maxLives() - lives));
            g.text(ui, full, kx, ky, RED, false);
            g.text(ui, lost, kx + ui.width(full), ky, DIM, false);
            kx += ui.width(full + lost) + 10;
            int left = ArenaHud.secondsLeft();
            String time = String.format("%d:%02d", left / 60, left % 60);
            g.text(ui, "남은 시간", kx, ky, MUTED, false);
            kx += ui.width("남은 시간") + 3;
            g.text(ui, time, kx, ky, TEXT, false);
            kx += ui.width(time) + 10;
            g.text(ui, "남은 파티원", kx, ky, MUTED, false);
            kx += ui.width("남은 파티원") + 3;
            g.text(ui, ArenaHud.partyLeft() + "명", kx, ky, TEXT, false);
            // buttons
            by = y + BH - 8 - 16;
            int right = x + W - 9;
            goX = button(g, "포기하기", right, mouseX, mouseY, true);
            cancelX = button(g, "취소", goX - 5, mouseX, mouseY, false);
        }

        private int button(GuiGraphicsExtractor g, String label, int right, int mouseX, int mouseY, boolean main) {
            int w = Math.max(40, ui.width(label) + 16);
            int x = right - w;
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= by && mouseY < by + 16;
            g.fill(x, by, x + w, by + 16, main ? (hover ? 0x59FF6B6B : 0x38FF6B6B) : (hover ? 0x47FFFFFF : 0x26FFFFFF));
            if (main) {
                g.outline(x, by, w, 16, RED);
            }
            g.text(ui, label, x + (w - ui.width(label)) / 2, by + 4, main ? RED : TEXT, false);
            return x;
        }

        private boolean on(MouseButtonEvent e, int x, String label) {
            int w = Math.max(40, ui.width(label) + 16);
            return e.x() >= x && e.x() < x + w && e.y() >= by && e.y() < by + 16;
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (on(event, goX, "포기하기")) {
                send(true);
                minecraft.gui.setScreen(null);
                return true;
            }
            if (on(event, cancelX, "취소")) {
                onClose();
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
                onClose();
                return true;
            }
            return super.keyPressed(event);
        }

        @Override
        public void onClose() {
            minecraft.gui.setScreen(back);
        }
    }
}
