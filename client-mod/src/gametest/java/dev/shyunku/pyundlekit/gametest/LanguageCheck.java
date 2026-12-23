package dev.shyunku.pyundlekit.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.shyunku.pyundlekit.client.VoiceChatBridge;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/**
 * The language of the first start and of the voice chat (#76). Runs only with PYUNDLE_LANG=what the game has to
 * start in; PYUNDLE_LANG_NEXT is chosen before the game closes, as a player would in the options. With the voice
 * chat installed, its texts have to be Korean in every language. PYUNDLE_LANG_ODD is for a voice chat whose files
 * are not the ones we know: the game only has to start.
 */
public final class LanguageCheck implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String expected = System.getenv("PYUNDLE_LANG");
        if (expected == null) {
            return;
        }
        context.waitFor(client -> client.gui.overlay() == null, 20 * 60);
        Path folder = FabricLoader.getInstance().getGameDir();
        String started = context.computeOnClient(client -> client.options.languageCode + " " + client.getLanguageManager().getSelected());
        System.out.println("[LanguageCheck] started in " + started + ", marked " + Files.exists(folder.resolve(".pyundle-lang")));
        check(started.equals(expected + " " + expected), "starts in " + expected);
        check(Files.exists(folder.resolve(".pyundle-lang")), "marked");
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.guiScale().set(2);
            client.resizeGui();
        });
        context.setScreen(TitleScreen::new);
        shot(context, "title-" + expected);
        voice(context, expected);
        String next = System.getenv("PYUNDLE_LANG_NEXT");
        if (next != null) {
            language(context, next);
            context.runOnClient(client -> client.options.save());
            voice(context, next);
        }
    }

    private static void language(ClientGameTestContext context, String code) {
        context.runOnClient(client -> {
            client.options.languageCode = code;
            client.getLanguageManager().setSelected(code);
            client.reloadResourcePacks();
        });
        context.waitTick();
        context.waitFor(client -> client.gui.overlay() == null, 20 * 60);
        context.waitTicks(5);
    }

    private static void voice(ClientGameTestContext context, String language) {
        if (System.getenv("PYUNDLE_LANG_ODD") != null) {
            System.out.println("[LanguageCheck] " + language + ", another voice chat: " + Component.translatable("key.push_to_talk").getString()
                + " / " + Component.translatable("message.voicechat.gain.auto").getString() + " / " + Component.translatable("gui.done").getString());
            return;
        }
        if (!FabricLoader.getInstance().isModLoaded("voicechat")) {
            System.out.println("[LanguageCheck] no voice chat");
            check(!Component.translatable("key.push_to_talk").getString().contains("말하기"), "no voice chat text without the mod");
            return;
        }
        JsonObject english = read("voicechat", "assets/voicechat/lang/en_us.json");
        JsonObject theirs = read("voicechat", "assets/voicechat/lang/ko_kr.json");
        JsonObject ours = read("pyundlekit", "assets/pyundlekit/voicechat/ko_kr.json");
        int filled = 0;
        for (String key : english.keySet()) {
            JsonObject from = theirs.has(key) ? theirs : ours;
            check(from.has(key), "a Korean text for " + key);

            check(Language.getInstance().getOrDefault(key).equals(from.get(key).getAsString()), key + " in Korean, not " + Language.getInstance().getOrDefault(key));
            filled += from == ours ? 1 : 0;
        }
        System.out.println("[LanguageCheck] " + language + ": " + english.size() + " voice chat texts in Korean, " + filled + " of them ours; 완료 = "
            + Component.translatable("gui.done").getString());
        context.setScreen(() -> VoiceChatBridge.settingsScreen(null));
        shot(context, "voice-settings-" + language);
        context.setScreen(() -> VoiceChatBridge.onboardingScreen(null));
        shot(context, "voice-setup-" + language);
        context.setScreen(() -> new KeyBindsScreen(new TitleScreen(), net.minecraft.client.Minecraft.getInstance().options));
        List<String> names = context.computeOnClient(client -> Arrays.stream(client.options.keyMappings).filter(key -> key.getCategory().id().getNamespace().equals("voicechat"))
            .map(key -> key.getCategory().label().getString() + "/" + Component.translatable(key.getName()).getString()).toList());
        System.out.println("[LanguageCheck] keys " + names);
        check(names.size() >= 8 && names.stream().allMatch(name -> name.matches(".*[가-힣].*/.*[가-힣].*")), "key names in Korean");
        context.waitTicks(3);
        for (int i = 0; i < 60; i++) {
            context.getInput().setCursorPos(640, 360);
            context.getInput().scroll(-3);
        }
        shot(context, "voice-keys-" + language);
        context.setScreen(TitleScreen::new);
    }

    private static JsonObject read(String mod, String file) {
        try {
            return JsonParser.parseString(Files.readString(FabricLoader.getInstance().getModContainer(mod).orElseThrow().findPath(file).orElseThrow())).getAsJsonObject();
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
    }

    private static void shot(ClientGameTestContext context, String name) {
        context.getInput().setCursorPos(2, 2);
        context.waitTicks(8);
        context.takeScreenshot("lang-" + name);
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}
