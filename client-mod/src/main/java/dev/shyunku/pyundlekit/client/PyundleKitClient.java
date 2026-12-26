package dev.shyunku.pyundlekit.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class PyundleKitClient implements ClientModInitializer {
    private static final Gson GSON = new Gson();
    private static final KeyMapping.Category CATEGORY =
        new KeyMapping.Category(Identifier.fromNamespaceAndPath("pyundlekit", "main"));
    private static KeyMapping openMenuKey;
    private static int testOpenTicks = Boolean.getBoolean("pyundlekit.test.openMenuAfterJoin") ? 100 : 0;
    // Test only: after opening, visit these tabs one by one (comma separated), 4 seconds each.
    private static final String[] TEST_TOUR = System.getProperty("pyundlekit.test.tabTour", "").isBlank()
        ? new String[0] : System.getProperty("pyundlekit.test.tabTour").split(",");
    private static int testTourIndex;
    private static int testTourTicks;
    private static int lastHurtTime;

    @Override
    public void onInitializeClient() {
        FirstLanguage.choose(FabricLoader.getInstance().getGameDir());
        PayloadTypeRegistry.clientboundPlay().register(PyundlePayload.TYPE, PyundlePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PyundlePayload.TYPE, PyundlePayload.CODEC);

        ClientPlayNetworking.registerGlobalReceiver(PyundlePayload.TYPE, (payload, context) ->
            context.client().execute(() -> handle(context.client(), payload.json())));

        ThirstHud.register();
        ArmorOverHud.register();
        ArenaHud.register();
        PartyHud.register();
        ItemIdTooltip.register();
        ArenaLeave.register();
        BossFx.register();
        BossMusic.register();
        ThirstRelief.register();
        Bleed.register();
        SocialHud.register();
        Pings.register();
        Toasts.register();
        TestBot.register();
        JoinButton.register();
        KitUpdate.register();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ThirstHud.setThirst(-1);
            SocialHud.clear();
            Pings.clear();
            Toasts.clear();
            Elites.clear();
            EventSky.clear();
            EventMeteor.clear();
            NavPath.clear();
        });
        ClientTickEvents.START_CLIENT_TICK.register(SocialHud::tick);
        // the trade chest opens as a plain chest screen; show it in the trade layout instead
        ClientTickEvents.START_CLIENT_TICK.register(TradeScreen::swapIn);
        ClientTickEvents.START_CLIENT_TICK.register(PotScreen::swapIn);
        ClientTickEvents.START_CLIENT_TICK.register(MarketPostScreen::swapIn);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (Boolean.getBoolean("pyundlekit.test.skipHello")) {
                // Test only: act like a client without the mod.
                return;
            }
            JsonObject hello = new JsonObject();
            hello.addProperty("t", "hello");
            hello.addProperty("v", modVersion());
            send(hello);
            ClientSettings.get().sendToServer();
        });

        openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.pyundlekit.open_menu",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_TAB,
            CATEGORY
        ));
        Guns.register(CATEGORY);
        GunHud.register();
        BossRays.register();
        BossLaser.register();
        EventSky.register();
        EventMeteor.register();
        DeathPillar.register();
        NavPath.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            fixOldDefaultKey(client);
            moveMenuKeyToTab(client);
            moveVoiceMuteKey(client);
            ThirstHud.tick(client);
            TestBot.tick(client);
            if (testOpenTicks > 0 && client.player != null && client.player.isDeadOrDying()) {
                // Test only: a test player that died stays on the death screen; respawn it.
                client.player.respawn();
            }
            if (testOpenTicks > 0 && client.player != null && --testOpenTicks == 0) {
                // Test only: open the menu once after joining, without any input.
                requestMenu(null);
                testTourTicks = 80;
            }
            if (testTourTicks > 0 && testTourIndex < TEST_TOUR.length && --testTourTicks == 0) {
                requestMenu(TEST_TOUR[testTourIndex++].trim());
                testTourTicks = 80;
            }
            while (openMenuKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    // a notification on screen: M handles it (its action, or its tab) instead
                    Toasts.Toast toast = Toasts.takeFront();
                    if (toast != null) {
                        toast.use();
                    } else {
                        requestMenu(PyundleMenuScreen.reopenTab());
                    }
                }
            }
            if (client.player != null) {
                int hurt = client.player.hurtTime;
                if (hurt > lastHurtTime && client.gui.screen() instanceof PyundleMenuScreen screen) {
                    screen.closeByHit();
                }
                lastHurtTime = hurt;
            }
        });
    }

    /**
     * 0.2.0 builds before this fix registered key code 77, which is End under SDL3, not M.
     * Move a saved End binding to M once; a binding the player picks later is kept.
     */
    private static void fixOldDefaultKey(Minecraft client) {
        ClientSettings settings = ClientSettings.get();
        if (settings.menuKeyFixed || client.options == null) {
            return;
        }
        if ("key.keyboard.end".equals(openMenuKey.saveString())) {
            openMenuKey.setKey(openMenuKey.getDefaultKey());
            KeyMapping.resetMapping();
            client.options.save();
        }
        settings.menuKeyFixed = true;
        settings.save();
    }

    /**
     * 0.4.1: the menu moved from M to Tab and replaces the vanilla player list. Once, a menu key still on the
     * old default M goes to Tab, and the player list key is unbound if it is on Tab. If our 0.4.0 move had put
     * Simple Voice Chat's mute key on K, it goes back to its own default M, which is free again. Keys the
     * player picked themselves are kept.
     */
    private static void moveMenuKeyToTab(Minecraft client) {
        ClientSettings settings = ClientSettings.get();
        if (settings.menuKeyTab || client.options == null) {
            return;
        }
        boolean changed = false;
        if ("key.keyboard.m".equals(openMenuKey.saveString())) {
            openMenuKey.setKey(InputConstants.getKey("key.keyboard.tab"));
            KeyMapping mute = voiceMuteKey(client);
            if (mute != null && VOICE_MUTE_KEY.equals(mute.saveString())) {
                mute.setKey(InputConstants.getKey("key.keyboard.m"));
            }
            changed = true;
        }
        if ("key.keyboard.tab".equals(client.options.keyPlayerList.saveString())) {
            client.options.keyPlayerList.setKey(InputConstants.UNKNOWN);
            changed = true;
        }
        if (changed) {
            KeyMapping.resetMapping();
            client.options.save();
        }
        settings.menuKeyTab = true;
        settings.save();
    }

    /** Tests: run the 0.4.1 Tab migration again as on a first start with this version. */
    public static void testMigrateMenuKey(Minecraft client) {
        ClientSettings.get().menuKeyTab = false;
        moveMenuKeyToTab(client);
    }

    /** Where Simple Voice Chat's mute key goes when it sits on the menu key: K, free in vanilla 26.3, SVC and this mod. */
    public static final String VOICE_MUTE_KEY = "key.keyboard.k";

    private static boolean voiceMuteKeyChecked;

    /**
     * Simple Voice Chat binds "mute microphone" to M, the same as the menu, so a first M press opened its
     * microphone setup. Once per start, if both are still on that default M, move the mute key to K. Checked
     * every start rather than once, because the installer can import an options.txt that puts M back. A key
     * either one was moved to by the player is never touched.
     */
    private static void moveVoiceMuteKey(Minecraft client) {
        if (voiceMuteKeyChecked || client.options == null) {
            return;
        }
        voiceMuteKeyChecked = true;
        KeyMapping mute = voiceMuteKey(client);
        String m = InputConstants.getKey("key.keyboard.m").getName();
        if (mute != null && m.equals(mute.saveString()) && m.equals(openMenuKey.saveString())) {
            mute.setKey(InputConstants.getKey(VOICE_MUTE_KEY));
            KeyMapping.resetMapping();
            client.options.save();
        }
    }

    /** Simple Voice Chat's "mute microphone" binding, or null without the mod. */
    public static KeyMapping voiceMuteKey(Minecraft client) {
        for (KeyMapping mapping : client.options.keyMappings) {
            if ("key.mute_microphone".equals(mapping.getName())) {
                return mapping;
            }
        }
        return null;
    }

    public static KeyMapping openMenuKey() {
        return openMenuKey;
    }

    public static boolean isOpenMenuKey(net.minecraft.client.input.KeyEvent event) {
        return openMenuKey != null && KeyMappingHelper.isActiveAndMatches(openMenuKey, event);
    }

    public static void requestMenu(String tab) {
        JsonObject open = new JsonObject();
        open.addProperty("t", "open");
        if (tab != null) {
            open.addProperty("tab", tab);
        }
        send(open);
    }

    public static void send(JsonObject message) {
        if (Minecraft.getInstance().getConnection() == null) {
            return;
        }
        ClientPlayNetworking.send(new PyundlePayload(GSON.toJson(message)));
    }

    private static void handle(Minecraft client, String json) {
        JsonObject message = GSON.fromJson(json, JsonObject.class);
        if (message == null || !message.has("t")) {
            return;
        }

        if ("thirst".equals(message.get("t").getAsString())) {
            ThirstHud.setThirst(message.has("v") ? message.get("v").getAsInt() : -1);
            if (message.has("r")) {
                ThirstHud.setRelief(message.get("r").getAsInt());
            }
            return;
        }

        if ("arenaAsk".equals(message.get("t").getAsString())) {
            ArenaScreens.handleAsk(message);
            return;
        }

        if ("bossFx".equals(message.get("t").getAsString())) {
            BossFx.handle(message);
            return;
        }

        if ("event".equals(message.get("t").getAsString())) {
            EventMeteor.handle(message);
            return;
        }

        if ("partyHud".equals(message.get("t").getAsString())) {
            PartyHud.handle(message);
            return;
        }

        if ("arenaHud".equals(message.get("t").getAsString())) {
            ArenaHud.handle(message);
            BossMusic.handle(message);
            return;
        }

        if ("arenaLoad".equals(message.get("t").getAsString())) {
            ArenaScreens.handleLoad(message);
            return;
        }

        if ("bossRays".equals(message.get("t").getAsString())) {
            BossRays.handle(message);
            return;
        }

        if (message.get("t").getAsString().startsWith("gun")) {
            GunHud.handle(message);
            return;
        }

        if ("update".equals(message.get("t").getAsString())) {
            KitUpdate.handle(message);
            return;
        }

        if ("toast".equals(message.get("t").getAsString())) {
            Toasts.handle(message);
            return;
        }

        if ("achievement".equals(message.get("t").getAsString())) {
            AchievementToast.handle(message);
            return;
        }

        if ("elite".equals(message.get("t").getAsString())) {
            Elites.handle(message);
            return;
        }

        if ("marketPost".equals(message.get("t").getAsString())) {
            MarketPostScreen.handle(message);
            return;
        }

        if ("ping".equals(message.get("t").getAsString())) {
            Pings.handle(message);
            return;
        }

        if ("people".equals(message.get("t").getAsString())) {
            SocialHud.handle(message);
            return;
        }

        if ("menu".equals(message.get("t").getAsString())) {
            MenuData data = MenuData.parse(message);
            String tab = message.has("tab") ? message.get("tab").getAsString() : null;
            boolean quiet = message.has("quiet") && message.get("quiet").getAsBoolean();
            if (quiet) {
                // a refresh after an action in the menu: never reopen a closed menu, keep tab and scroll
                if (client.gui.screen() instanceof PyundleMenuScreen screen) {
                    screen.refresh(data);
                }
                return;
            }
            if (client.gui.screen() instanceof PyundleMenuScreen screen) {
                screen.update(data, tab);
            } else {
                client.setScreenAndShow(new PyundleMenuScreen(data, tab));
            }
        }
    }

    private static String modVersion() {
        return FabricLoader.getInstance().getModContainer("pyundlekit")
            .map(container -> container.getMetadata().getVersion().getFriendlyString())
            .orElse("?");
    }
}
