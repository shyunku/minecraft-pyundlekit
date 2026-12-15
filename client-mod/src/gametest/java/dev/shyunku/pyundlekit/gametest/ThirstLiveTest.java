package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.ThirstHud;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;

/**
 * Thirst checks against a real local Paper test server (offline mode, test user opped).
 * Runs only when PYUNDLE_THIRST_SERVER (host:port) is set. Prints "[THIRST]" lines and takes screenshots.
 */
public final class ThirstLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        String address = System.getenv("PYUNDLE_THIRST_SERVER");
        if (address == null || address.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-thirst", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.runOnClient(client -> {
            if (client.player.isDeadOrDying()) {
                client.player.respawn();
            }
        });
        context.setScreen(() -> null);
        context.runOnClient(client -> client.getConnection().sendCommand("effect give @s resistance 120 4 true"));
        // New player: personal spawn, then the starter water check 10 s after joining.
        context.waitTicks(260);
        log(context, "joined");
        context.runOnClient(client -> {
            int boiled = 0;
            for (int i = 0; i < client.player.getInventory().getContainerSize(); i++) {
                var stack = client.player.getInventory().getItem(i);
                if (stack.getHoverName().getString().equals("끓인 물")) {
                    boiled += stack.getCount();
                }
            }
            System.out.println("[THIRST] starter boiled water=" + boiled + " pos=" + client.player.blockPosition().toShortString());
        });
        if ("1".equals(System.getenv("PYUNDLE_OLD_MOD"))) {
            // Pretend to be an old mod: the server should kick us with the update message.
            com.google.gson.JsonObject hello = new com.google.gson.JsonObject();
            hello.addProperty("t", "hello");
            hello.addProperty("v", "0.2.2");
            context.runOnClient(client -> dev.shyunku.pyundlekit.client.PyundleKitClient.send(hello));
            context.waitTicks(60);
            context.runOnClient(client -> System.out.println("[THIRST] after old hello: connected=" + (client.level != null)));
            context.takeScreenshot("thirst-10-old-mod-kick");
            if (context.computeOnClient(client -> client.level != null)) {
                context.runOnClient(client -> client.disconnectWithProgressScreen());
                context.waitFor(client -> client.level == null);
            }
            context.setScreen(TitleScreen::new);
            return;
        }
        if ("1".equals(System.getenv("PYUNDLE_THIRST_KILL"))) {
            // Death and respawn must not give the starter water again.
            cmd(context, "clear @s");
            cmd(context, "kill @s");
            context.waitTicks(40);
            context.runOnClient(client -> client.player.respawn());
            context.waitTicks(100);
            context.setScreen(() -> null);
            context.runOnClient(client -> {
                int boiled = 0;
                for (int i = 0; i < client.player.getInventory().getContainerSize(); i++) {
                    if (client.player.getInventory().getItem(i).getHoverName().getString().equals("끓인 물")) {
                        boiled += client.player.getInventory().getItem(i).getCount();
                    }
                }
                System.out.println("[THIRST] after kill+respawn boiled water=" + boiled + " hp=" + client.player.getHealth());
            });
        }
        if ("1".equals(System.getenv("PYUNDLE_THIRST_JOIN_ONLY"))) {
            context.runOnClient(client -> client.disconnectWithProgressScreen());
            context.waitFor(client -> client.level == null);
            context.setScreen(TitleScreen::new);
            return;
        }
        context.takeScreenshot("thirst-01-joined");

        String me = context.computeOnClient(client -> client.player.getGameProfile().name());
        cmd(context, "gamemode survival");
        cmd(context, "time set day");
        cmd(context, "weather clear");
        cmd(context, "effect clear @s");
        cmd(context, "clear @s");
        cmd(context, "effect give @s resistance 600 4 true");
        cmd(context, "effect give @s saturation 1 20 true");
        cmd(context, "pyundle thirst " + me + " 13");
        context.waitTicks(30);
        log(context, "set 13");
        context.takeScreenshot("thirst-02-hud-normal");

        boolean quick = "1".equals(System.getenv("PYUNDLE_THIRST_QUICK"));
        if ("1".equals(System.getenv("PYUNDLE_THIRST_SICK"))) {
            // Stomach upset table: drink water bottles and print the hunger level each time.
            for (int i = 0; i < 12; i++) {
                cmd(context, "effect clear @s hunger");
                cmd(context, "pyundle thirst " + me + " 5");
                cmd(context, "item replace entity @s hotbar.0 with potion[potion_contents={potion:\"minecraft:water\"}] 1");
                select(context, 0);
                hold(context, 40);
                context.runOnClient(client -> {
                    var effect = client.player.getEffect(MobEffects.HUNGER);
                    System.out.println("[THIRST] sick roll: " + (effect == null ? "none" : "level " + (effect.getAmplifier() + 1) + " " + effect.getDuration() / 20 + "s"));
                });
                if (i == 0) {
                    context.takeScreenshot("thirst-09-sick");
                }
            }
        }
        if (!quick) {
        // Under water: glass box filled with water around the player.
        cmd(context, "fill ~-2 ~-1 ~-2 ~2 ~3 ~2 glass hollow");
        cmd(context, "fill ~-1 ~ ~-1 ~1 ~2 ~1 water");
        context.waitTicks(80);
        log(context, "underwater");
        context.takeScreenshot("thirst-03-hud-underwater");
        cmd(context, "fill ~-2 ~-1 ~-2 ~2 ~3 ~2 air");
        cmd(context, "fill ~-2 ~-1 ~-2 ~2 ~-1 ~2 stone");
        context.waitTicks(40);

        // Riding a horse: the thirst row sits above the mount hearts.
        cmd(context, "summon horse ~ ~ ~ {Tame:1b,equipment:{saddle:{id:\"minecraft:saddle\",count:1}}}");
        context.waitTicks(5);
        cmd(context, "ride " + me + " mount @e[type=horse,limit=1,sort=nearest]");
        context.waitTicks(40);
        context.takeScreenshot("thirst-04-hud-mount");
        cmd(context, "ride " + me + " dismount");
        cmd(context, "kill @e[type=horse]");
        context.waitTicks(20);

        // Water bottles stack to 16.
        cmd(context, "give @s potion[potion_contents={potion:\"minecraft:water\"}] 3");
        context.waitTicks(50);
        context.runOnClient(client -> {
            int slot = slotOf(client, Items.POTION);
            var stack = client.player.getInventory().getItem(slot);
            System.out.println("[THIRST] water stack slot=" + slot + " count=" + stack.getCount() + " max=" + stack.getMaxStackSize());
        });
        context.setScreen(() -> new InventoryScreen(context.computeOnClient(client -> client.player)));
        context.waitTicks(10);
        context.takeScreenshot("thirst-05-stack");
        context.setScreen(() -> null);

        // Drink a water bottle: 10 -> 16 (30% chance of a hunger effect).
        cmd(context, "pyundle thirst " + me + " 10");
        selectItem(context, Items.POTION);
        hold(context, 45);
        log(context, "after water bottle (expect 16)");
        context.runOnClient(client -> System.out.println("[THIRST] sick=" + client.player.hasEffect(MobEffects.HUNGER)));

        // Boiled water: a furnace cooks a plain water bottle.
        cmd(context, "setblock ~3 ~ ~ furnace{Items:[{Slot:0b,id:\"minecraft:potion\",count:1,components:{\"minecraft:potion_contents\":{potion:\"minecraft:water\"}}},{Slot:1b,id:\"minecraft:coal\",count:1}]}");
        context.waitTicks(230);
        cmd(context, "clear @s potion");
        cmd(context, "item replace entity @s hotbar.4 from block ~3 ~ ~ container.2");
        context.waitTicks(10);
        context.runOnClient(client -> System.out.println("[THIRST] boiled item=" + client.player.getInventory().getItem(4).getHoverName().getString()
            + " max=" + client.player.getInventory().getItem(4).getMaxStackSize()));
        select(context, 4);
        context.waitTicks(10);
        context.takeScreenshot("thirst-06-boiled-item");
        cmd(context, "pyundle thirst " + me + " 5");
        hold(context, 45);
        log(context, "after boiled water (expect 15)");
        cmd(context, "setblock ~3 ~ ~ air");

        }
        // Dry food: bread costs 2.
        cmd(context, "effect give @s hunger 6 255 true");
        context.waitTicks(130);
        cmd(context, "effect clear @s hunger");
        cmd(context, "item replace entity @s hotbar.5 with bread 1");
        cmd(context, "pyundle thirst " + me + " 15");
        context.waitTicks(10);
        select(context, 5);
        context.runOnClient(client -> System.out.println("[THIRST] food before bread=" + client.player.getFoodData().getFoodLevel()));
        hold(context, 45);
        log(context, "after bread (expect 13)");

        // Juicy food and other potions.
        cmd(context, "item replace entity @s hotbar.5 with apple 1");
        cmd(context, "pyundle thirst " + me + " 10");
        select(context, 5);
        hold(context, 45);
        log(context, "after apple (expect 11)");
        cmd(context, "item replace entity @s hotbar.5 with potion[potion_contents={potion:\"minecraft:awkward\"}] 1");
        cmd(context, "pyundle thirst " + me + " 10");
        select(context, 5);
        hold(context, 45);
        log(context, "after awkward potion (expect 14)");
        cmd(context, "item replace entity @s hotbar.5 with potion[potion_contents={potion:\"minecraft:swiftness\"}] 1");
        cmd(context, "pyundle thirst " + me + " 10");
        select(context, 5);
        hold(context, 45);
        log(context, "after swiftness potion (expect 12)");
        cmd(context, "item replace entity @s hotbar.5 with air");

        // Hand drink: empty hand on a water block in front.
        cmd(context, "setblock ~ ~-1 ~1 water");
        cmd(context, "tp @s ~ ~ ~ 0 60");
        select(context, 6);
        cmd(context, "pyundle thirst " + me + " 10");
        context.waitTicks(10);
        hold(context, 10);
        log(context, "after hand drink (expect 11)");
        cmd(context, "setblock ~ ~-1 ~1 stone");
        cmd(context, "tp @s ~ ~ ~ 0 0");

        if (!quick) {
        // Regeneration: thirst 20 + full hunger heals; thirst 3 does not.
        cmd(context, "effect clear @s resistance");
        cmd(context, "pyundle thirst " + me + " 20");
        cmd(context, "effect give @s saturation 1 20 true");
        cmd(context, "damage @s 8 minecraft:generic");
        context.waitTicks(5);
        log(context, "regen start (thirst 20)");
        context.waitTicks(60);
        log(context, "regen +3s (thirst 20, expect healed)");
        cmd(context, "pyundle thirst " + me + " 3");
        cmd(context, "damage @s 4 minecraft:generic");
        cmd(context, "effect give @s saturation 1 20 true");
        context.waitTicks(5);
        log(context, "regen start (thirst 3)");
        context.waitTicks(120);
        log(context, "regen +6s (thirst 3, expect same hp)");

        // Thirst 0: 1 damage every 4 s.
        cmd(context, "pyundle thirst " + me + " 0");
        context.waitTicks(5);
        log(context, "zero start");
        context.waitTicks(170);
        log(context, "zero +8.5s (expect -2 hp)");
        context.takeScreenshot("thirst-07-zero");
        cmd(context, "pyundle thirst " + me + " 20");
        cmd(context, "effect give @s instant_health 1 5 true");

        // Rain: looking up in the rain gives +1 every 30 s.
        cmd(context, "pyundle thirst " + me + " 10");
        cmd(context, "weather rain");
        context.waitTicks(20);
        context.runOnClient(client -> client.player.setXRot(-89F));
        context.waitTicks(640);
        log(context, "after 32s of rain looking up (expect 11)");
        context.takeScreenshot("thirst-08-rain");
        cmd(context, "weather clear");
        }

        context.runOnClient(client -> client.disconnectWithProgressScreen());
        context.waitFor(client -> client.level == null);
        context.setScreen(TitleScreen::new);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(3);
    }

    private static int slotOf(net.minecraft.client.Minecraft client, net.minecraft.world.item.Item item) {
        for (int i = 0; i < 9; i++) {
            if (client.player.getInventory().getItem(i).is(item)) {
                return i;
            }
        }
        return 0;
    }

    private static void selectItem(ClientGameTestContext context, net.minecraft.world.item.Item item) {
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(slotOf(client, item)));
        context.waitTicks(5);
    }

    private static void select(ClientGameTestContext context, int slot) {
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(slot));
        context.waitTicks(5);
    }

    private static void hold(ClientGameTestContext context, int ticks) {
        context.setScreen(() -> null);
        context.getInput().holdKey(options -> options.keyUse);
        context.waitTicks(ticks);
        context.getInput().releaseKey(options -> options.keyUse);
        context.waitTicks(10);
    }

    private static void log(ClientGameTestContext context, String label) {
        context.runOnClient(client -> System.out.println("[THIRST] " + label + ": thirst=" + ThirstHud.current()
            + " hp=" + client.player.getHealth() + " food=" + client.player.getFoodData().getFoodLevel()));
    }
}
