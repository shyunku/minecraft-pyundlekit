package dev.shyunku.pyundlekit.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import dev.shyunku.pyundlekit.client.AchievementToast;
import dev.shyunku.pyundlekit.client.MenuData;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import dev.shyunku.pyundlekit.client.SocialHud;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Pose;

/**
 * Achievement titles (#37) in the real client, set up like the mock: three players with a title over their names, one of
 * them sneaking, the titles page with its tooltip, the button and home card, and the achievement card with a title line.
 * Runs only with PYUNDLE_TITLE_CHECK=1.
 */
public final class TitleCheck implements FabricClientGameTest {
    private static final String[][] PEOPLE = {
        {"춘향", "-1.7", "5.2", "168", "구름 위 산책", "A9C8FF"},
        {"김민수", "0.7", "4.1", "186", "산을 옮긴 사람", "C9A06B"},
        {"가나다라마바사Abc", "3.4", "8.2", "160", "밤을 걷는 자", "A99BFF"}
    };

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!"1".equals(System.getenv("PYUNDLE_TITLE_CHECK"))) {
            return;
        }
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.getInput().resizeWindow(1280, 720);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            world.getConnection().waitForChunksRender();
            gui(context, 2);
            for (String command : List.of("gamemode creative @a", "time set 2000", "weather clear", "kill @e[type=!player]",
                "tp @a 0.5 -60 0.5 0 2", "fill -14 -60 22 14 -57 22 minecraft:spruce_leaves")) {
                server.runCommand(command);
            }
            context.waitTicks(40);
            context.setScreen(() -> null);
            context.runOnClient(client -> {
                for (int i = 0; i < PEOPLE.length; i++) {
                    join(client, i);
                }
                people(true);
            });
            context.waitTicks(10);
            context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
            context.takeScreenshot("titlecheck-tags");
            server.runCommand("time set 18000");
            context.waitTicks(10);
            context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
            context.takeScreenshot("titlecheck-night");
            server.runCommand("time set 2000");
            context.waitTicks(10);
            // sneaking hides the title but not the name
            context.runOnClient(client -> {
                var player = client.level.getEntity(9000);
                player.setShiftKeyDown(true);
                player.setPose(Pose.CROUCHING);
            });
            context.waitTicks(4);
            context.takeScreenshot("titlecheck-sneak");
            // without titles the names must look exactly as before
            context.runOnClient(client -> {
                client.level.getEntity(9000).setShiftKeyDown(false);
                client.level.getEntity(9000).setPose(Pose.STANDING);
                people(false);
            });
            context.waitTicks(4);
            context.takeScreenshot("titlecheck-none");

            context.runOnClient(client -> {
                client.gui.toastManager().clear();
                AchievementToast.handle(card("(달성한 업적 이름)", "산을 옮긴 사람", 0xC9A06B));
                AchievementToast.handle(card("(칭호 없는 업적)", null, 0));
            });
            context.waitTicks(30);
            context.takeScreenshot("titlecheck-toast");
            context.runOnClient(client -> client.gui.toastManager().clear());

            String self = context.computeOnClient(client -> client.player.getUUID().toString());
            MenuData data = MenuScreenshotTest.syntheticData(self);
            for (String tab : List.of("home", "achievements", "titles")) {
                context.setScreen(() -> new PyundleMenuScreen(data, tab));
                context.waitTicks(4);
                context.takeScreenshot("titlecheck-" + tab);
            }
            // the tooltip on the third tile of the first row (175 + 2 * (372 + 4) / 3 GUI units from the left)
            context.getInput().setCursorPos(2 * 470, 2 * 95);
            context.waitTicks(4);
            context.takeScreenshot("titlecheck-tooltip");
            context.getInput().setCursorPos(2, 2);
            for (int scale : new int[] {3, 4}) {
                gui(context, scale);
                for (String tab : List.of("home", "achievements", "titles")) {
                    context.setScreen(() -> new PyundleMenuScreen(data, tab));
                    context.waitTicks(3);
                    context.takeScreenshot("titlecheck-gui" + scale + "-" + tab);
                }
            }
            gui(context, 2);
            context.setScreen(() -> null);
        }
    }

    private static void gui(ClientGameTestContext context, int scale) {
        context.runOnClient(client -> {
            client.options.guiScale().set(scale);
            client.resizeGui();
        });
    }

    private static UUID uuid(int i) {
        return new UUID(0L, 0x100 + i);
    }

    private static void join(Minecraft client, int i) {
        RemotePlayer player = new RemotePlayer(client.level, new GameProfile(uuid(i), "Player" + (i + 1)));
        player.setId(9000 + i);
        float yaw = Float.parseFloat(PEOPLE[i][3]);
        player.snapTo(Double.parseDouble(PEOPLE[i][1]), -60, Double.parseDouble(PEOPLE[i][2]), yaw, 0);
        player.setYHeadRot(yaw);
        player.setYBodyRot(yaw);
        client.level.addEntity(player);
    }

    private static void people(boolean titles) {
        JsonArray list = new JsonArray();
        for (int i = 0; i < PEOPLE.length; i++) {
            JsonObject person = new JsonObject();
            person.addProperty("u", uuid(i).toString());
            person.addProperty("n", PEOPLE[i][0]);
            person.addProperty("rel", "");
            if (titles) {
                person.addProperty("title", PEOPLE[i][4]);
                person.addProperty("titleColor", Integer.parseInt(PEOPLE[i][5], 16));
            }
            list.add(person);
        }
        JsonObject message = new JsonObject();
        message.add("list", list);
        SocialHud.handle(message);
    }

    private static JsonObject card(String name, String title, int color) {
        JsonObject card = new JsonObject();
        card.addProperty("icon", "minecraft:writable_book");
        card.addProperty("name", name);
        card.addProperty("order", 3);
        if (title != null) {
            card.addProperty("title", title);
            card.addProperty("titleColor", color);
        }
        return card;
    }
}
