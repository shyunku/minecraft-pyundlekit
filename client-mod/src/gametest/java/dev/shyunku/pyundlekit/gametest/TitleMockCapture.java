package dev.shyunku.pyundlekit.gametest;

import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.client.AchievementToast;
import dev.shyunku.pyundlekit.client.MenuData;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Backgrounds for the title mock (#37.2) at 1280x720, GUI 2: three people in a field with and without name tags, the
 * menu pages the titles go into, the achievement card, and a sheet of texts in the game's own font. Runs only when
 * PYUNDLE_TITLE_TEXTS names a UTF-8 file with one text per line.
 */
public final class TitleMockCapture implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String file = System.getenv("PYUNDLE_TITLE_TEXTS");
        if (file == null || file.isBlank()) {
            return;
        }
        List<String> texts;
        try {
            texts = Files.readAllLines(Path.of(file)).stream().filter(line -> !line.isBlank()).toList();
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.getInput().resizeWindow(1280, 720);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            world.getConnection().waitForChunksRender();
            context.runOnClient(client -> {
                client.options.guiScale().set(2);
                client.resizeGui();
            });
            for (String command : List.of(
                "gamemode creative @a", "time set 2000", "weather clear", "kill @e[type=!player]",
                "tp @a 0.5 -60 0.5 0 2",
                "fill -14 -60 22 14 -57 22 minecraft:spruce_leaves",
                "place feature minecraft:oak -7 -60 15", "place feature minecraft:birch 8 -60 17",
                "fill -3 -60 11 3 -60 11 minecraft:oak_fence",
                "setblock -5 -60 9 minecraft:poppy", "setblock 4 -60 8 minecraft:dandelion", "setblock 6 -60 6 minecraft:short_grass",
                "setblock -3 -60 7 minecraft:short_grass",
                "summon mannequin -1.7 -60 5.2 {Rotation:[168f,0f],hide_description:1b}",
                "summon mannequin 0.7 -60 4.1 {Rotation:[186f,0f],hide_description:1b}",
                "summon mannequin 3.4 -60 8.2 {Rotation:[160f,0f],hide_description:1b}")) {
                server.runCommand(command);
            }
            context.waitTicks(60);
            context.setScreen(() -> null);
            hud(context, true);
            context.takeScreenshot("title-world");
            for (String[] who : new String[][] {{"-1.7 -60 5.2", "춘향"}, {"0.7 -60 4.1", "김민수"}, {"3.4 -60 8.2", "가나다라마바사Abc"}}) {
                server.runCommand("execute positioned " + who[0] + " run data merge entity @e[type=mannequin,limit=1,sort=nearest] "
                    + "{CustomName:\"" + who[1] + "\",CustomNameVisible:1b}");
            }
            context.waitTicks(20);
            // the title line above each name in every candidate look, drawn by the game itself
            hud(context, false);
            String[][] titles = {
                {"0.7 %s 4.1", "산을 옮긴 사람", "#C9A06B", "#ACEA8B"},
                {"-1.7 %s 5.2", "구름 위 산책", "#A9C8FF", "#9999F0"},
                {"3.4 %s 8.2", "밤을 걷는 자", "#A99BFF", "#E88CD3"}
            };
            String[][] looks = {
                {"none", "", "0"}, {"menu3", "pyundlekit:menu_s3", "0.8"}, {"menu4", "pyundlekit:menu_s4", "0.8"},
                {"menu6", "pyundlekit:menu_s6", "0.8"}, {"menu8", "pyundlekit:menu_s8", "0.8"},
                {"game", "minecraft:default", "0.7"}, {"same", "minecraft:default", "1.0"}
            };
            context.runOnClient(client -> allowVariants());
            for (String[] look : looks) {
                for (int color = 2; color < 4; color++) {
                    server.runCommand("kill @e[type=text_display]");
                    for (String[] title : look[1].isEmpty() ? new String[0][] : titles) {
                        server.runCommand("summon text_display " + title[0].formatted("-57.62") + " {text:{text:\"" + title[1] + "\",color:\"" + title[color]
                            + "\",font:\"" + look[1] + "\"},billboard:\"center\",brightness:{sky:15,block:15},transformation:{left_rotation:[0f,0f,0f,1f],"
                            + "right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[" + look[2] + "f," + look[2] + "f," + look[2] + "f]}}");
                    }
                    context.waitTicks(8);
                    context.takeScreenshot("title-tag-" + look[0] + (color == 2 ? "-hand" : "-seed"));
                }
            }
            server.runCommand("kill @e[type=text_display]");
            context.waitTicks(4);
            hud(context, false);
            context.runOnClient(client -> client.gui.toastManager().clear());
            context.runOnClient(client -> {
                JsonObject card = new JsonObject();
                card.addProperty("icon", "minecraft:writable_book");
                card.addProperty("name", "(달성한 업적 이름)");
                card.addProperty("order", 3);
                AchievementToast.handle(card);
            });
            context.waitTicks(30);
            context.takeScreenshot("title-toast");
            context.runOnClient(client -> client.gui.toastManager().clear());

            String self = context.computeOnClient(client -> client.player.getUUID().toString());
            MenuData data = secret(MenuScreenshotTest.syntheticData(self));
            for (String tab : List.of("home", "friends", "achievements")) {
                context.setScreen(() -> new PyundleMenuScreen(data, tab));
                context.waitTicks(4);
                context.takeScreenshot("title-menu-" + tab);
            }
            System.setProperty("pyundlekit.test.rankingPage", "true");
            context.setScreen(() -> new PyundleMenuScreen(data, "achievements"));
            context.waitTicks(4);
            context.takeScreenshot("title-menu-sub");
            System.clearProperty("pyundlekit.test.rankingPage");

            context.setScreen(() -> new Sheet(texts));
            context.waitTicks(4);
            context.takeScreenshot("title-sheet");
            context.setScreen(() -> null);
        }
    }

    /** Lets the texts name a font variant (menu_s4) directly: the mod would add the GUI scale to it once more. */
    @SuppressWarnings("unchecked")
    private static void allowVariants() {
        try {
            var field = dev.shyunku.pyundlekit.client.FontScale.class.getDeclaredField("GENERATED");
            field.setAccessible(true);
            for (int n : new int[] {3, 4, 6, 8}) {
                ((java.util.Set<net.minecraft.resources.Identifier>) field.get(null))
                    .add(net.minecraft.resources.Identifier.fromNamespaceAndPath("pyundlekit", "menu_s" + n));
            }
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static void hud(ClientGameTestContext context, boolean hidden) {
        context.runOnClient(client -> {
            client.gui.hud.getChat().clearMessages(false);
            if (client.gui.hud.isHidden() != hidden) {
                client.gui.hud.toggle();
            }
        });
        context.waitTicks(2);
    }

    /** Every achievement locked and no ranking, so nothing about the real ones can show in the mock. */
    private static MenuData secret(MenuData d) {
        List<MenuData.Achievement> locked = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            locked.add(new MenuData.Achievement(0, "", 100, false, "", 0, 0L, "", 0, i % 5 != 0, 0L, 0L, ""));
        }
        return new MenuData(false, d.version(), d.me(), d.notice(), locked, d.statCards(), d.week(), d.online(), d.offline(), d.members(),
            List.of(), d.updates(), d.rules(), d.intro(), d.server(), d.social(), d.market());
    }

    /** White texts on black in the font of name tags, two screen pixels per font pixel, two columns. */
    private static final class Sheet extends Screen {
        private final List<String> texts;

        Sheet(List<String> texts) {
            super(Component.literal("sheet"));
            this.texts = texts;
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            g.fill(0, 0, width, height, 0xFF000000);
            for (int i = 0; i < texts.size(); i++) {
                g.text(font, texts.get(i), 10 + (i / 20) * 210, 6 + (i % 20) * 17, 0xFFFFFFFF, false);
            }
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        }
    }
}
