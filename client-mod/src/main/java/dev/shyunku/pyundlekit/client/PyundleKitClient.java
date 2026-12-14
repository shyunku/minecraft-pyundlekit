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

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.clientboundPlay().register(PyundlePayload.TYPE, PyundlePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PyundlePayload.TYPE, PyundlePayload.CODEC);

        ClientPlayNetworking.registerGlobalReceiver(PyundlePayload.TYPE, (payload, context) ->
            context.client().execute(() -> handle(context.client(), payload.json())));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (Boolean.getBoolean("pyundlekit.test.skipHello")) {
                // Test only: act like a client without the mod.
                return;
            }
            JsonObject hello = new JsonObject();
            hello.addProperty("t", "hello");
            hello.addProperty("v", modVersion());
            send(hello);
        });

        openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.pyundlekit.open_menu",
            InputConstants.Type.KEYBOARD,
            77, // GLFW_KEY_M
            CATEGORY
        ));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (testOpenTicks > 0 && client.player != null && --testOpenTicks == 0) {
                // Test only: open the menu once after joining, without any input.
                requestMenu(null);
            }
            while (openMenuKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    requestMenu(null);
                }
            }
        });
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

        if ("menu".equals(message.get("t").getAsString())) {
            MenuData data = MenuData.parse(message);
            String tab = message.has("tab") ? message.get("tab").getAsString() : null;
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
