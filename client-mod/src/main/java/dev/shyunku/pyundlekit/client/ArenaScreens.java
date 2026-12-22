package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The boss arena's own screens (#36 arena mock round 2): the small entry window in the menu style (the leader's
 * [취소] [입장], then every member's [준비] with a shared 20 second limit) and the loading screen shown while the
 * arena is built and the party is moved (a blurred picture of that arena, the boss's name and a bar).
 */
public final class ArenaScreens {
    private static final int PANEL = 0xF7121416;
    private static final int BORDER = 0xFF3A3E44;
    private static final int LINE = 0xFF2C3036;
    private static final int TEXT = 0xFFE9ECEF;
    private static final int MUTED = 0xFFAEB6BE;
    private static final int DIM = 0xFF878F97;
    private static final int GREEN = 0xFF7EE08F;
    private static final int RED = 0xFFFF6B6B;
    private static final int GOLD = 0xFFFFCF4D;

    private ArenaScreens() {
    }

    /** "arenaAsk": open or update the entry / ready window, or close it. */
    public static void handleAsk(JsonObject message) {
        Minecraft client = Minecraft.getInstance();
        long id = message.has("id") ? message.get("id").getAsLong() : -1;
        if (message.has("close") && message.get("close").getAsBoolean()) {
            if (client.gui.screen() instanceof Ask ask && ask.id == id) {
                client.gui.setScreen(null);
            }
            return;
        }
        if (client.gui.screen() instanceof Ask ask && ask.id == id) {
            ask.read(message);
            return;
        }
        if (message.has("update") && message.get("update").getAsBoolean()) {
            return;
        }
        client.setScreenAndShow(new Ask(message));
    }

    /** "arenaLoad": the loading screen on, or off when nobody goes after all. */
    public static void handleLoad(JsonObject message) {
        Minecraft client = Minecraft.getInstance();
        if (message.has("off") && message.get("off").getAsBoolean()) {
            if (client.gui.screen() instanceof Loading) {
                client.gui.setScreen(null);
            }
            return;
        }
        client.setScreenAndShow(new Loading(message));
    }

    private static String str(JsonObject o, String key, String fallback) {
        return o.has(key) ? o.get(key).getAsString() : fallback;
    }

    private static int num(JsonObject o, String key, int fallback) {
        return o.has(key) ? o.get(key).getAsInt() : fallback;
    }

    static ItemStack seal(String boss) {
        return new ItemStack(switch (boss) {
            case "ember_lord" -> Items.MAGMA_CREAM;
            case "void_hunter" -> Items.ENDER_EYE;
            default -> Items.ECHO_SHARD;
        });
    }

    private static void face(GuiGraphicsExtractor g, String uuid, int x, int y, int size) {
        try {
            PlayerInfo info = Minecraft.getInstance().getConnection() == null ? null
                : Minecraft.getInstance().getConnection().getPlayerInfo(UUID.fromString(uuid));
            if (info != null) {
                PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, size);
                return;
            }
        } catch (IllegalArgumentException ignored) {
            // placeholder below
        }
        g.fill(x, y, x + size, y + size, 0xFF5D6167);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ---------------------------------------------------------------- entry window

    private record Member(String uuid, String name, boolean leader, boolean ready) {
    }

    public static final class Ask extends Screen {
        private static final int W = 310;
        private static final int H = 136;
        private final Font ui = MenuFont.menu();
        public final long id;
        private String role = "leader";
        private String stage = "confirm";
        private String boss = "";
        private String name = "";
        private int color = 0x5FE3E0;
        private int lives = 3;
        private int minutes = 15;
        private int readySeconds = 20;
        private String leader = "";
        private final List<Member> members = new ArrayList<>();
        private long readyStart;
        private boolean sent;
        /** Buttons drawn this frame: x, y, w, and what they send (null when off). */
        private final List<Object[]> buttons = new ArrayList<>();

        Ask(JsonObject message) {
            super(Component.literal("보스 아레나"));
            this.id = message.has("id") ? message.get("id").getAsLong() : -1;
            read(message);
        }

        void read(JsonObject m) {
            role = str(m, "role", role);
            String before = stage;
            stage = str(m, "stage", stage);
            boss = str(m, "boss", boss);
            name = str(m, "name", name);
            color = num(m, "color", color);
            lives = num(m, "lives", lives);
            minutes = num(m, "minutes", minutes);
            readySeconds = num(m, "readySeconds", readySeconds);
            leader = str(m, "leader", leader);
            if (m.has("members")) {
                members.clear();
                JsonArray list = m.getAsJsonArray("members");
                for (JsonElement e : list) {
                    JsonObject o = e.getAsJsonObject();
                    members.add(new Member(str(o, "u", ""), str(o, "n", "?"), o.has("leader") && o.get("leader").getAsBoolean(),
                        o.has("ready") && o.get("ready").getAsBoolean()));
                }
            }
            if ("ready".equals(stage) && (!"ready".equals(before) || readyStart == 0)) {
                readyStart = System.currentTimeMillis();
            }
        }

        private boolean meReady() {
            String me = minecraft == null || minecraft.player == null ? "" : minecraft.player.getUUID().toString();
            return members.stream().anyMatch(x -> x.uuid().equals(me) && x.ready());
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            g.fill(0, 0, width, height, 0x73000000);
            int x = (width - W) / 2;
            int y = (height - H) / 2;
            g.fill(x, y, x + W, y + H, PANEL);
            g.outline(x, y, W, H, BORDER);
            // header: the seal, the boss in its colour, "아레나"
            g.fill(x + 1, y + 27, x + W - 1, y + 28, LINE);
            g.item(seal(boss), x + 9, y + 5);
            int nameColor = 0xFF000000 | color;
            g.text(ui, name, x + 30, y + 10, nameColor, false);
            g.text(ui, "아레나", x + 30 + ui.width(name) + 4, y + 10, TEXT, false);

            int by = y + 36;
            int n = members.size();
            if ("member".equals(role)) {
                g.text(ui, leader + "님이 " + n + "명과 함께 들어가려 합니다.", x + 10, by, TEXT, false);
            } else if (n <= 1) {
                g.text(ui, "혼자 들어갑니다.", x + 10, by, TEXT, false);
            } else {
                String a = "파티 ";
                String b = n + "명";
                g.text(ui, a, x + 10, by, TEXT, false);
                g.text(ui, b, x + 10 + ui.width(a), by, GREEN, false);
                g.text(ui, "이 함께 들어갑니다.", x + 10 + ui.width(a + b), by, TEXT, false);
            }
            // faces: name, the leader mark, and ✓ once ready
            int fx = x + 10;
            int fy = by + 13;
            boolean readyStage = "ready".equals(stage);
            for (Member m : members) {
                String label = m.name();
                boolean crown = m.leader() && n > 1;
                int w = 4 + 12 + 3 + ui.width(label) + (crown ? 3 + ui.width("파티장") : 0) + (readyStage ? 3 + ui.width("✓") : 0) + 5;
                if (fx + w > x + W - 10) {
                    fx = x + 10;
                    fy += 20;
                }
                g.fill(fx, fy, fx + w, fy + 18, 0xFF23262B);
                g.outline(fx, fy, w, 18, 0xFF30343A);
                face(g, m.uuid(), fx + 3, fy + 3, 12);
                int tx = fx + 18;
                g.text(ui, label, tx, fy + 6, TEXT, false);
                tx += ui.width(label) + 3;
                if (crown) {
                    g.text(ui, "파티장", tx, fy + 6, GOLD, false);
                    tx += ui.width("파티장") + 3;
                }
                if (readyStage) {
                    g.text(ui, "✓", tx, fy + 6, m.ready() ? GREEN : 0xFF4A4F55, false);
                }
                fx += w + 4;
            }
            // lives, time limit, seal
            int ky = fy + 25;
            int kx = x + 10;
            g.text(ui, "목숨", kx, ky, MUTED, false);
            kx += ui.width("목숨") + 3;
            StringBuilder hearts = new StringBuilder();
            for (int i = 0; i < lives; i++) {
                hearts.append("♥");
            }
            g.text(ui, hearts.toString(), kx, ky, RED, false);
            kx += ui.width(hearts.toString()) + 11;
            g.text(ui, "제한 시간", kx, ky, MUTED, false);
            kx += ui.width("제한 시간") + 3;
            g.text(ui, minutes + "분", kx, ky, TEXT, false);
            kx += ui.width(minutes + "분") + 11;
            g.text(ui, "인장", kx, ky, MUTED, false);
            kx += ui.width("인장") + 3;
            g.text(ui, "1개", kx, ky, TEXT, false);
            g.text(ui, " 사용", kx + ui.width("1개"), ky, MUTED, false);

            // footer: status on the left, buttons on the right
            buttons.clear();
            int fyb = y + H - 8 - 16;
            String status;
            if (readyStage) {
                long ready = members.stream().filter(Member::ready).count();
                int left = Math.max(0, readySeconds - (int) ((System.currentTimeMillis() - readyStart) / 1000));
                status = "준비 " + ready + "/" + n + " · " + left + "초";
            } else {
                status = n <= 1 ? "5초 뒤 아레나로 옮겨집니다" : "입장하면 파티원이 " + readySeconds + "초 안에 준비해야 합니다";
            }
            g.text(ui, status, x + 10, fyb + 5, MUTED, false);
            int right = x + W - 10;
            String goLabel;
            String goAct;
            if ("member".equals(role)) {
                boolean done = meReady() || sent;
                goLabel = done ? "준비함" : "준비";
                goAct = done ? null : "ready";
            } else if (readyStage) {
                goLabel = "기다리는 중";
                goAct = null;
            } else {
                goLabel = "입장";
                goAct = sent ? null : "enter";
            }
            right = button(g, goLabel, right, fyb, mouseX, mouseY, goAct, true);
            button(g, "취소", right - 5, fyb, mouseX, mouseY, "cancel", false);
        }

        /** A flat button ending at right; returns its left edge. */
        private int button(GuiGraphicsExtractor g, String label, int right, int y, int mouseX, int mouseY, String act, boolean main) {
            int w = Math.max(40, ui.width(label) + 16);
            int x = right - w;
            boolean on = act != null;
            boolean hover = on && inside(mouseX, mouseY, x, y, w, 16);
            int bg = !on ? 0x12FFFFFF : main ? (hover ? 0x597EE08F : 0x387EE08F) : (hover ? 0x47FFFFFF : 0x26FFFFFF);
            g.fill(x, y, x + w, y + 16, bg);
            if (on && main) {
                g.outline(x, y, w, 16, GREEN);
            }
            g.text(ui, label, x + (w - ui.width(label)) / 2, y + 4, !on ? DIM : main ? GREEN : TEXT, false);
            buttons.add(new Object[] {x, y, w, act});
            return x;
        }

        private void send(String act) {
            JsonObject m = new JsonObject();
            m.addProperty("t", "arena");
            m.addProperty("id", id);
            m.addProperty("a", act);
            PyundleKitClient.send(m);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            for (Object[] b : List.copyOf(buttons)) {
                if (b[3] != null && inside(event.x(), event.y(), (int) b[0], (int) b[1], (int) b[2], 16)) {
                    String act = (String) b[3];
                    if (!"cancel".equals(act)) {
                        sent = true;
                    }
                    send(act);
                    if ("cancel".equals(act)) {
                        onClose();
                    }
                    return true;
                }
            }
            return super.mouseClicked(event, doubleClick);
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
                send("cancel");
                onClose();
                return true;
            }
            return super.keyPressed(event);
        }
    }

    // ---------------------------------------------------------------- loading screen

    public static final class Loading extends Screen {
        private static final int PICTURE_W = 640;
        private static final int PICTURE_H = 360;
        private final Font ui = MenuFont.menu();
        private final String name;
        private final int color;
        private final int seconds;
        private final net.minecraft.resources.Identifier picture;
        private final long start = System.currentTimeMillis();

        Loading(JsonObject m) {
            super(Component.literal("아레나로 들어가는 중"));
            name = str(m, "name", "");
            color = num(m, "color", 0x5FE3E0);
            seconds = Math.max(1, num(m, "seconds", 5));
            picture = picture(str(m, "boss", ""));
        }

        /** The arena's picture (textures/gui/arena/<boss>.png), or null when there is none for this boss. */
        private static net.minecraft.resources.Identifier picture(String boss) {
            if (!boss.matches("[a-z0-9_]+")) {
                return null;
            }
            var id = net.minecraft.resources.Identifier.fromNamespaceAndPath("pyundlekit", "textures/gui/arena/" + boss + ".png");
            return Minecraft.getInstance().getResourceManager().getResource(id).isPresent() ? id : null;
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public boolean shouldCloseOnEsc() {
            return false;
        }

        @Override
        public void tick() {
            // standing in the arena (or long past the countdown): done
            var level = minecraft == null ? null : minecraft.level;
            boolean in = level != null && "pyundle_boss".equals(level.dimension().identifier().getPath());
            if (in || System.currentTimeMillis() - start > (seconds + 20) * 1000L) {
                onClose();
            }
        }

        private static final net.minecraft.network.chat.FontDescription TITLE =
            new net.minecraft.network.chat.FontDescription.Resource(net.minecraft.resources.Identifier.fromNamespaceAndPath("pyundlekit", "arena_title"));

        private static Component big(String text) {
            return Component.literal(text).withStyle(style -> style.withFont(TITLE));
        }

        private static int mix(int a, int b, float t) {
            int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
            int gg = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
            int bb = (int) ((a & 255) * (1 - t) + (b & 255) * t);
            return 0xFF000000 | (r << 16) | (gg << 8) | bb;
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            if (picture != null) {
                // the blurred arena over the whole screen, cut to the window's shape; dark edges are in the picture
                float scale = Math.min(PICTURE_W / (float) width, PICTURE_H / (float) height);
                int w = Math.max(1, Math.round(width * scale));
                int h = Math.max(1, Math.round(height * scale));
                g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, picture, 0, 0, (PICTURE_W - w) / 2F, (PICTURE_H - h) / 2F,
                    width, height, w, h, PICTURE_W, PICTURE_H);
                return;
            }
            // no picture: the boss's colour glowing out of black: dark edges, a tinted middle band
            int black = 0x050506;
            int glow = mix(black, color, 0.30F) & 0xFFFFFF;
            int mid = height * 45 / 100;
            g.fillGradient(0, 0, width, mid, 0xFF000000 | black, 0xFF000000 | glow);
            g.fillGradient(0, mid, width, height, 0xFF000000 | glow, 0xFF000000 | black);
            // soften the sides
            int side = width / 4;
            for (int i = 0; i < side; i++) {
                int a = (int) (200 * Math.pow(1 - i / (float) side, 2));
                g.fill(i, 0, i + 1, height, (a << 24) | black);
                g.fill(width - 1 - i, 0, width - i, height, (a << 24) | black);
            }
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            extractBackground(g, mouseX, mouseY, partialTick);
            int cx = width / 2;
            int nameY = height * 33 / 100;
            // a big ttf face (rasterized at its size, so the letters stay sharp), letters spaced a little
            Font game = Minecraft.getInstance().font;
            int spacing = 3;
            int total = -spacing;
            for (int i = 0; i < name.length(); i++) {
                total += game.width(big(name.substring(i, i + 1))) + spacing;
            }
            int lx = cx - total / 2;
            for (int i = 0; i < name.length(); i++) {
                Component ch = big(name.substring(i, i + 1));
                g.text(game, ch, lx, nameY + 10, 0xFF000000 | color, false);
                lx += game.width(ch) + spacing;
            }

            float done = Math.min(1F, (System.currentTimeMillis() - start) / (seconds * 1000F));
            int left = Math.max(0, (int) Math.ceil(seconds * (1 - done)));
            String sub = left > 0 ? "아레나로 들어가는 중 · " + left + "초" : "아레나로 들어가는 중";
            g.text(ui, sub, cx - ui.width(sub) / 2, nameY + 36, 0xFFC5CCD3, false);
            int bw = 200;
            int bx = cx - bw / 2;
            int by = nameY + 54;
            g.fill(bx, by, bx + bw, by + 4, 0x24FFFFFF);
            g.fill(bx, by, bx + Math.round(bw * done), by + 4, 0xFF000000 | color);
        }
    }
}
