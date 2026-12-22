package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.MenuData;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import dev.shyunku.pyundlekit.client.ThirstHud;
import dev.shyunku.pyundlekit.client.Toasts;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * The menu pictures of the wiki, as a player without admin rights and without a worn title: titles
 * and achievement names stay out of the wiki. Runs only with PYUNDLE_WIKI_SHOTS=1; scripts/wiki-shots.py crops the result.
 */
public final class WikiShots implements FabricClientGameTest {
    private static final Map<String, String> TABS = Map.of(
        "home", "home", "friends", "friends", "coords", "coords", "achievements", "achievements", "stats", "stats",
        "settings-hud", "settings:hud", "trade-market", "trade", "trade-inbox", "trade:inbox"
    );

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!"1".equals(System.getenv("PYUNDLE_WIKI_SHOTS"))) {
            return;
        }
        System.setProperty("pyundlekit.test.voiceTab", "true");
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.getInput().resizeWindow(1280, 720);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            String self = context.computeOnClient(client -> client.player.getUUID().toString());
            MenuScreenshotTest.longName = "돌쇠";
            MenuData all = MenuScreenshotTest.syntheticData(self);
            MenuData data = new MenuData(false, all.version(), all.me(), all.notice(), all.achievements(), all.statCards(), all.week(),
                all.online(), all.offline(), all.members(), all.ranking(), all.updates(), all.rules(), all.intro(), all.server(),
                all.social(), all.market(), new MenuData.Titles("", all.titles().total(), all.titles().list()));
            TABS.forEach((shot, tab) -> {
                String id = tab.startsWith("trade:") ? "trade" : tab;
                context.setScreen(() -> new PyundleMenuScreen(data, id));
                if (tab.startsWith("trade:")) {
                    context.runOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).testTradeView(tab.substring(6)));
                }
                context.waitTicks(3);
                context.takeScreenshot("wiki-" + shot);
            });
            context.setScreen(() -> new PyundleMenuScreen(data, "trade"));
            context.runOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).testOpenDialog("post"));
            context.waitTicks(3);
            context.takeScreenshot("wiki-trade-post");
            context.setScreen(() -> null);

            // the thirst bar and a notification card, larger than life
            context.getInput().resizeWindow(1920, 1080);
            world.getServer().runCommand("gamemode survival @a");
            context.runOnClient(client -> {
                client.options.guiScale().set(4);
                client.resizeGui();
                ThirstHud.setThirst(13);
            });
            context.waitTicks(10);
            context.takeScreenshot("wiki-thirst-hud");
            context.runOnClient(client -> {
                Toasts.clear();
                MenuScreenshotTest.toast("minecraft:player_head", "민수님이 친구 추가 요청", "친구 탭에서 수락·거절", "friends");
                MenuScreenshotTest.toast("minecraft:emerald", "익명님이 내 제안으로 거래함", "다이아몬드 ×5", "trade");
                MenuScreenshotTest.toast("minecraft:compass", "길동님이 좌표를 보냄", "\"용암 호수\" 1234 12 -2210", "coords");
            });
            context.waitTicks(5);
            context.takeScreenshot("wiki-toast");
            context.runOnClient(client -> {
                Toasts.clear();
                client.options.guiScale().set(0);
                client.resizeGui();
            });
            context.getInput().resizeWindow(1280, 720);
        }
    }
}
