package dev.shyunku.pyundlekit.gametest;

import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * #49 B3/B4 and #55 checks on the local test server. Runs only when PYUNDLE_BUGFIX_CHECK (host:port) is set.
 * PYUNDLE_BUGFIX_OFFER is a market offer id posted by another player that wants one netherite scrap.
 * Results go to stdout as "[BUGFIX] PASS|FAIL ..." lines; the armor achievement is read from the server
 * database afterwards (the times printed here split the two armor steps).
 */
public final class BugfixCheck implements FabricClientGameTest {
    private final List<String> results = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_BUGFIX_CHECK");
        if (address == null || address.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.guiScale().set(2);
            org.lwjgl.sdl.SDLVideo.SDL_SetWindowPosition(client.getWindow().handle(), 2560 + 200, 120);
        });
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);

        // #55: with the day cycle on, leave (the server pauses it) and come back (it must run again)
        cmd(context, "gamemode survival"); // achievements only track players who join in survival
        cmd(context, "gamerule advance_time true");
        cmd(context, "gamerule advance_weather true");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.waitTicks(100);
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        long t0 = context.computeOnClient(client -> client.level.getDefaultClockTime());
        context.waitTicks(60);
        long t1 = context.computeOnClient(client -> client.level.getDefaultClockTime());
        check("#55 day cycle runs after join (" + t0 + " -> " + t1 + ")", t1 > t0);

        cmd(context, "gamemode survival");
        cmd(context, "clear @s");
        // B4: adamantite armor (netherite bases) must not count as full netherite armor. One kind per run
        // (PYUNDLE_BUGFIX_ARMOR=adamantite|netherite); the stat is read from the server database between runs.
        String armor = System.getenv("PYUNDLE_BUGFIX_ARMOR");
        if (armor != null && !armor.isBlank()) {
            if (armor.equals("adamantite")) {
                for (String part : new String[] {"helmet", "chestplate", "leggings", "boots"}) {
                    cmd(context, "pyundle ore give adamantite_" + part + " 1");
                }
                cmd(context, "item replace entity @s armor.head from entity @s hotbar.0");
                cmd(context, "item replace entity @s armor.chest from entity @s hotbar.1");
                cmd(context, "item replace entity @s armor.legs from entity @s hotbar.2");
                cmd(context, "item replace entity @s armor.feet from entity @s hotbar.3");
            } else {
                cmd(context, "item replace entity @s armor.head with netherite_helmet");
                cmd(context, "item replace entity @s armor.chest with netherite_chestplate");
                cmd(context, "item replace entity @s armor.legs with netherite_leggings");
                cmd(context, "item replace entity @s armor.feet with netherite_boots");
            }
            int worn = context.computeOnClient(client -> {
                int n = 0;
                for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
                    net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                    net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
                    if (!client.player.getItemBySlot(slot).isEmpty()) {
                        n++;
                    }
                }
                return n;
            });
            check("B4 " + armor + " armor worn (" + worn + "/4)", worn == 4);
            cmd(context, "damage @s 1");
            context.waitTicks(40);
            cmd(context, "item replace entity @s armor.head with air");
            cmd(context, "item replace entity @s armor.chest with air");
            cmd(context, "item replace entity @s armor.legs with air");
            cmd(context, "item replace entity @s armor.feet with air");
        }
        cmd(context, "clear @s");

        // B3: an offer that wants one netherite scrap must not take our fragment
        String offer = System.getenv("PYUNDLE_BUGFIX_OFFER");
        if (offer != null && !offer.isBlank()) {
            cmd(context, "pyundle ore give adamantite_fragment 1");
            context.waitTicks(10);
            buy(context, offer);
            context.waitTicks(40);
            check("B3 our fragment kept when only it is carried", count(context, true) == 1 && count(context, false) == 0);
            check("B3 nothing received yet", dirt(context) == 0);
            cmd(context, "give @s netherite_scrap 1");
            context.waitTicks(10);
            buy(context, offer);
            context.waitTicks(60);
            check("B3 real scrap paid, fragment kept (ours " + count(context, true) + ", plain " + count(context, false) + ")",
                count(context, true) == 1 && count(context, false) == 0);
            check("B3 offer goods received (dirt " + dirt(context) + ")", dirt(context) == 5);
        }

        cmd(context, "clear @s");
        cmd(context, "gamemode creative");
        results.forEach(System.out::println);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private void check(String name, boolean ok) {
        results.add("[BUGFIX] " + (ok ? "PASS " : "FAIL ") + name);
    }

    private static void buy(ClientGameTestContext context, String id) {
        JsonObject buy = new JsonObject();
        buy.addProperty("t", "market");
        buy.addProperty("a", "buy");
        buy.addProperty("id", id);
        buy.addProperty("refresh", "trade");
        context.runOnClient(client -> PyundleKitClient.send(buy));
    }

    /** Netherite scrap in the main inventory: ours (custom data) or plain. */
    private static int count(ClientGameTestContext context, boolean ours) {
        return context.computeOnClient(client -> {
            int n = 0;
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = client.player.getInventory().getItem(slot);
                if (stack.is(Items.NETHERITE_SCRAP) && stack.has(DataComponents.CUSTOM_DATA) == ours) {
                    n += stack.getCount();
                }
            }
            return n;
        });
    }

    private static int dirt(ClientGameTestContext context) {
        return context.computeOnClient(client -> {
            int n = 0;
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = client.player.getInventory().getItem(slot);
                if (stack.is(Items.DIRT)) {
                    n += stack.getCount();
                }
            }
            return n;
        });
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
