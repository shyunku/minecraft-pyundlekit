package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.PotScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;


/**
 * Cooking pot screen QA against the vanilla furnace: every scenario is played with real mouse and key input on a
 * fresh furnace and on a fresh pot, and the outcomes (cursor, slots, inventory, items on the ground, screen open)
 * are compared. Runs only when PYUNDLE_POT_QA (host:port) is set; dev user op. Prints one
 * "[PotQaTest] PASS|FAIL name | furnace ... | pot ..." line per scenario.
 */
public final class PotQaTest implements FabricClientGameTest {
    /** A container screen: input slot, result slot (gui positions) and where the player inventory starts. */
    private record T(boolean pot, int input, int[] inPos, int result, int[] resPos, int invBase) {
    }

    private static final T FURNACE = new T(false, 0, new int[] {56, 17}, 2, new int[] {116, 35}, 3);
    private static final T POT = new T(true, 1, new int[] {45, 17}, 16, new int[] {135, 17}, 27);
    private static final int[] WATER_POS = {63, 53};
    private static final int[] BOWL_POS = {21, 17};
    private static final int[] EMPTIES_POS = {99, 53};

    private interface Act {
        void run(ClientGameTestContext c, T t);
    }

    private static int nextX = 30;
    private static int px;
    private static final List<String> rows = new ArrayList<>();
    private static int fails;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_POT_QA");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        context.runOnClient(client -> {
            if (client.player.isDeadOrDying()) {
                client.player.respawn();
            }
        });
        context.waitTicks(100);
        context.setScreen(() -> null);
        cmd(context, "gamerule keepInventory true");
        cmd(context, "difficulty peaceful");
        cmd(context, "time set noon");
        cmd(context, "fill 26 -61 14 130 -61 34 minecraft:grass_block");
        cmd(context, "fill 26 -60 14 130 -50 34 air");

        same(context, "왼클릭 집기·놓기·바꾸기", "hotbar.0 cooked_beef 5;hotbar.1 carrot 3", (c, t) -> {
            click(c, t, inv(0), 0);
            click(c, t, t.inPos, 0);
            click(c, t, inv(1), 0);
            click(c, t, t.inPos, 0);
            click(c, t, inv(0), 0);
        });
        same(context, "우클릭 반 나누기·1개 놓기", "hotbar.0 cooked_beef 6", (c, t) -> {
            click(c, t, inv(0), 1);
            click(c, t, t.inPos, 1);
            click(c, t, inv(0), 0);
        });
        same(context, "창 밖 왼클릭 (한 묶음 버림)", "hotbar.0 cooked_beef 5", (c, t) -> {
            click(c, t, inv(0), 0);
            click(c, t, OUTSIDE, 0);
        });
        same(context, "창 밖 우클릭 (1개 버림)", "hotbar.0 cooked_beef 5", (c, t) -> {
            click(c, t, inv(0), 0);
            click(c, t, OUTSIDE, 1);
            click(c, t, inv(0), 0);
        });
        same(context, "집은 채 끌어서 창 밖에서 놓기", "hotbar.0 cooked_beef 5", (c, t) -> {
            move(c, inv(0));
            c.getInput().holdMouse(btn(0));
            c.waitTicks(2);
            moveRaw(c, -20, 70);
            c.waitTicks(2);
            moveRaw(c, -40, 80);
            c.waitTicks(2);
            c.getInput().releaseMouse(btn(0));
            c.waitTicks(3);
            click(c, t, OUTSIDE, 0);
        });
        same(context, "쉬프트 클릭 냄비 칸 → 인벤", "hotbar.0 cooked_beef 5", (c, t) -> {
            click(c, t, inv(0), 0);
            click(c, t, t.inPos, 0);
            packet(c, t.input, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
        });
        same(context, "더블클릭 모으기", "hotbar.0 cooked_beef 1;inventory.0 cooked_beef 3;inventory.1 cooked_beef 2", (c, t) -> {
            move(c, inv(0));
            c.getInput().pressMouse(btn(0));
            c.waitTicks(2);
            c.getInput().pressMouse(btn(0));
            c.waitTicks(6);
            click(c, t, inv(0), 0);
        });
        same(context, "왼 드래그 나눠 놓기 (냄비 칸 포함)", "hotbar.0 cooked_beef 6", (c, t) -> {
            click(c, t, inv(0), 0);
            drag(c, 0, t.inPos, inv(9), inv(10));
        });
        same(context, "오른 드래그 1개씩 놓기 (냄비 칸 포함)", "hotbar.0 cooked_beef 6", (c, t) -> {
            click(c, t, inv(0), 0);
            drag(c, 1, t.inPos, inv(9), inv(10));
            click(c, t, inv(0), 0);
        });
        same(context, "숫자키 핫바 교환 (냄비 칸 위)", "hotbar.0 cooked_beef 5;hotbar.1 carrot 3", (c, t) -> {
            click(c, t, inv(0), 0);
            click(c, t, t.inPos, 0);
            move(c, t.inPos);
            c.getInput().pressKey(o -> o.keyHotbarSlots[1]);
            c.waitTicks(3);
        });
        same(context, "숫자키 핫바 교환 (인벤 칸 위)", "hotbar.0 cooked_beef 5;inventory.0 carrot 3", (c, t) -> {
            move(c, inv(9));
            c.getInput().pressKey(o -> o.keyHotbarSlots[0]);
            c.waitTicks(3);
        });
        same(context, "F 왼손 교환 (냄비 칸, 인벤 칸)", "hotbar.0 cooked_beef 5;hotbar.1 carrot 3", (c, t) -> {
            click(c, t, inv(0), 0);
            click(c, t, t.inPos, 0);
            move(c, t.inPos);
            c.getInput().pressKey(o -> o.keySwapOffhand);
            c.waitTicks(3);
            move(c, inv(1));
            c.getInput().pressKey(o -> o.keySwapOffhand);
            c.waitTicks(3);
        });
        same(context, "Q 1개 버리기 (냄비 칸)", "hotbar.0 cooked_beef 5", (c, t) -> {
            click(c, t, inv(0), 0);
            click(c, t, t.inPos, 0);
            move(c, t.inPos);
            c.getInput().pressKey(o -> o.keyDrop);
            c.waitTicks(3);
        });
        same(context, "Ctrl+Q 묶음 버리기 (냄비 칸)", "hotbar.0 cooked_beef 5", (c, t) -> {
            click(c, t, inv(0), 0);
            click(c, t, t.inPos, 0);
            packet(c, t.input, 1, net.minecraft.world.inventory.ContainerInput.THROW);
        });
        same(context, "Q·Ctrl+Q 버리기 (인벤 칸)", "hotbar.0 cooked_beef 5;hotbar.1 carrot 3", (c, t) -> {
            move(c, inv(0));
            c.getInput().pressKey(o -> o.keyDrop);
            c.waitTicks(3);
            packet(c, raw(t, 1), 1, net.minecraft.world.inventory.ContainerInput.THROW);
        });
        cmd(context, "gamemode creative");
        same(context, "크리에이티브 휠 클릭 복사", "hotbar.0 cooked_beef 5", (c, t) -> {
            move(c, inv(0));
            c.getInput().pressMouse(btn(2));
            c.waitTicks(3);
            click(c, t, inv(9), 0);
        });
        cmd(context, "gamemode survival");
        same(context, "결과 칸에 놓기 막힘", "hotbar.0 cooked_beef 5", (c, t) -> {
            click(c, t, inv(0), 0);
            click(c, t, t.resPos, 0);
            click(c, t, t.resPos, 1);
            click(c, t, inv(0), 0);
            move(c, t.resPos);
            c.getInput().pressKey(o -> o.keyHotbarSlots[0]);
            c.waitTicks(3);
        });
        same(context, "들고 Esc로 닫기 (인벤으로)", "hotbar.0 cooked_beef 5", (c, t) -> {
            click(c, t, inv(0), 0);
            c.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
            c.waitTicks(5);
        });
        same(context, "들고 E로 닫기 (인벤으로)", "hotbar.0 cooked_beef 5", (c, t) -> {
            click(c, t, inv(0), 0);
            c.getInput().pressKey(o -> o.keyInventory);
            c.waitTicks(5);
        });
        same(context, "인벤 꽉 찬 채 들고 닫기 (바닥에)", "hotbar.0 cooked_beef 5", (c, t) -> {
            click(c, t, inv(0), 0);
            cmd(c, "give @s stone " + 64 * 36);
            c.waitTicks(5);
            c.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
            c.waitTicks(5);
        });
        same(context, "열어둔 채 멀어짐 (닫힘)", "hotbar.0 cooked_beef 5", (c, t) -> {
            cmd(c, "tp @s ~ ~ ~-20");
            c.waitTicks(30);
            cmd(c, "tp @s ~ ~ ~20");
        });
        same(context, "열어둔 채 블록 없어짐 (닫힘)", "hotbar.0 cooked_beef 5", (c, t) -> {
            cmd(c, "setblock " + px + " -60 24 air");
            c.waitTicks(30);
        });
        same(context, "부수면 내용물 떨어짐", "hotbar.0 cooked_beef 5", (c, t) -> {
            packet(c, raw(t, 0), 0, net.minecraft.world.inventory.ContainerInput.PICKUP);
            packet(c, t.input, 0, net.minecraft.world.inventory.ContainerInput.PICKUP);
            c.runOnClient(client -> client.player.closeContainer());
            c.setScreen(() -> null);
            c.waitTicks(10);
            cmd(c, "gamemode creative");
            c.waitTicks(10);
            c.runOnClient(client -> client.gameMode.startDestroyBlock(new BlockPos(px, -60, 24), net.minecraft.core.Direction.UP));
            c.waitTicks(10);
            cmd(c, "gamemode survival");
        });

        // pot only: shift-click routing, slot rules, empties slot, hoppers
        only(context, "쉬프트 클릭 인벤 → 알맞은 냄비 칸", "hotbar.0 cooked_beef 5;hotbar.1 water_bucket 1;hotbar.2 bowl 4", c -> {
            packet(c, raw(POT, 0), 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
            packet(c, raw(POT, 1), 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
            packet(c, raw(POT, 2), 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
            return expect(c, "ing " + potSlot(c, 1) + ", water " + potSlot(c, 20) + " (poured: empties " + potSlot(c, 24) + "), bowl " + potSlot(c, 23),
                potSlot(c, 1).equals("cooked_beef x5") && (potSlot(c, 20).equals("water_bucket x1") || potSlot(c, 24).equals("bucket x1")) && potSlot(c, 23).equals("bowl x4"));
        });
        only(context, "쉬프트+더블클릭 (같은 것 전부 냄비로)", "hotbar.0 cooked_beef 2;hotbar.1 cooked_beef 2;inventory.0 cooked_beef 2", c -> {
            // what the game sends for shift + double-click: a quick move of the clicked slot, then of every
            // other slot in the same inventory holding the same item
            packet(c, raw(POT, 0), 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
            packet(c, raw(POT, 1), 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
            packet(c, raw(POT, 9), 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
            c.waitTicks(10);
            String s = potSlot(c, 1) + " / " + potSlot(c, 2) + " / " + potSlot(c, 3) + " | inv " + invSummary(c);
            return expect(c, s, potSlot(c, 1).equals("cooked_beef x6") && !invSummary(c).contains("cooked_beef"));
        });
        only(context, "빈 통 칸에 놓기 막힘 (클릭·우클릭·숫자키·드래그)", "hotbar.0 bucket 3", c -> {
            click(c, POT, inv(0), 0);
            click(c, POT, EMPTIES_POS, 0);
            click(c, POT, EMPTIES_POS, 1);
            drag(c, 0, EMPTIES_POS, inv(9));
            click(c, POT, inv(0), 0);
            move(c, EMPTIES_POS);
            c.getInput().pressKey(o -> o.keyHotbarSlots[0]);
            c.waitTicks(5);
            return expect(c, "empties " + potSlot(c, 24) + " | inv " + invSummary(c), potSlot(c, 24).equals("empty"));
        });
        only(context, "물 칸은 물 양동이·물병만, 그릇 칸은 그릇·병만", "hotbar.0 cooked_beef 5;hotbar.1 water_bucket 1;hotbar.2 bowl 2", c -> {
            click(c, POT, inv(0), 0);
            click(c, POT, WATER_POS, 0);
            click(c, POT, BOWL_POS, 0);
            drag(c, 1, WATER_POS, BOWL_POS);
            click(c, POT, inv(0), 0);
            boolean refused = potSlot(c, 20).equals("empty") && potSlot(c, 23).equals("empty");
            click(c, POT, inv(1), 0);
            click(c, POT, WATER_POS, 0);
            click(c, POT, inv(2), 0);
            click(c, POT, BOWL_POS, 0);
            c.waitTicks(5);
            String s = "water " + potSlot(c, 20) + ", bowl " + potSlot(c, 23) + " (beef refused " + refused + ")";
            // the water bucket is poured in at once: water slot empty again, empty bucket in the empties slot
            s += ", empties " + potSlot(c, 24);
            return expect(c, s, refused && potSlot(c, 24).equals("bucket x1") && potSlot(c, 23).equals("bowl x2"));
        });
        only(context, "물 다 쓴 양동이 → 빈 통 칸 → 아래 깔때기로 빠짐", "hotbar.0 water_bucket 1", c -> {
            cmd(c, "setblock " + px + " -61 24 minecraft:hopper");
            click(c, POT, inv(0), 0);
            click(c, POT, WATER_POS, 0);
            c.waitTicks(40);
            return expect(c, "water " + potSlot(c, 20) + ", empties " + potSlot(c, 24) + " (bucket pulled by the hopper below)",
                potSlot(c, 20).equals("empty") && potSlot(c, 24).equals("empty"));
        });
        only(context, "재료 칸은 요리 재료·구울 것만 (석탄 막힘)", "hotbar.0 coal 5;hotbar.1 brown_mushroom 2;hotbar.2 sugar 2;hotbar.3 beef 2", c -> {
            click(c, POT, inv(0), 0);
            click(c, POT, POT.inPos, 0);
            click(c, POT, POT.inPos, 1);
            drag(c, 0, POT.inPos, inv(9));
            click(c, POT, inv(0), 0);
            move(c, POT.inPos);
            c.getInput().pressKey(o -> o.keyHotbarSlots[0]);
            c.waitTicks(3);
            packet(c, raw(POT, 0), 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
            boolean coalOut = (potSlot(c, 1) + potSlot(c, 2) + potSlot(c, 3)).indexOf("coal") < 0;
            String coalWhere = invSummary(c);
            packet(c, raw(POT, 1), 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
            packet(c, raw(POT, 2), 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
            packet(c, raw(POT, 3), 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
            String ing = potSlot(c, 1) + " / " + potSlot(c, 2) + " / " + potSlot(c, 3);
            return expect(c, "coal kept out " + coalOut + " (inv " + coalWhere + "), ingredients " + ing,
                coalOut && ing.contains("brown_mushroom") && ing.contains("sugar") && ing.contains("beef"));
        });
        only(context, "위 깔때기: 석탄은 안 들어가고 당근은 들어감", "", c -> {
            cmd(c, "setblock " + px + " -59 24 minecraft:hopper[facing=down]{Items:[{Slot:0b,id:\"minecraft:coal\",count:2},{Slot:1b,id:\"minecraft:carrot\",count:2}]}");
            c.waitTicks(40);
            String ing = potSlot(c, 1) + " / " + potSlot(c, 2) + " / " + potSlot(c, 3);
            return expect(c, "ingredients " + ing, !ing.contains("coal") && ing.contains("carrot"));
        });
        only(context, "열린 화면에 깔때기(위) 넣은 게 바로 보임 (화면 동기화)", "", c -> {
            cmd(c, "setblock " + px + " -59 24 minecraft:hopper[facing=down]{Items:[{Slot:0b,id:\"minecraft:carrot\",count:2}]}");
            c.waitTicks(40);
            return expect(c, "ing " + potSlot(c, 1) + " / " + potSlot(c, 2), (potSlot(c, 1) + potSlot(c, 2)).contains("carrot"));
        });
        same(context, "열어둔 채 죽음 (닫힘)", "hotbar.0 cooked_beef 5", (c, t) -> {
            cmd(c, "kill @s");
            c.waitTicks(20);
            c.runOnClient(client -> client.player.respawn());
            c.waitTicks(30);
        });

        cmd(context, "gamerule keepInventory false");
        cmd(context, "fill 26 -60 14 130 -50 34 air");
        cmd(context, "kill @e[type=item]");
        cmd(context, "clear @s");
        for (String row : rows) {
            System.out.println("[PotQaTest] ROW " + row);
        }
        System.out.println("[PotQaTest] done, fails " + fails);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static final int[] OUTSIDE = {-40, 80};

    private interface Only {
        String run(ClientGameTestContext c);
    }

    private static String expect(ClientGameTestContext c, String got, boolean ok) {
        return (ok ? "PASS " : "FAIL ") + got;
    }

    private static void only(ClientGameTestContext context, String name, String give, Only act) {
        open(context, POT, give);
        String out = act.run(context);
        boolean ok = out.startsWith("PASS");
        if (!ok) {
            fails++;
        }
        rows.add((ok ? "PASS" : "FAIL") + " | " + name + " | (냄비만) | " + out.substring(5));
        System.out.println("[PotQaTest] " + (ok ? "PASS " : "FAIL ") + name + " | " + out.substring(5));
        close(context);
    }

    private static void same(ClientGameTestContext context, String name, String give, Act act) {
        String[] got = new String[2];
        for (T t : new T[] {FURNACE, POT}) {
            open(context, t, give);
            act.run(context, t);
            context.waitTicks(15);
            got[t.pot ? 1 : 0] = fingerprint(context, t);
            close(context);
        }
        boolean ok = got[0].equals(got[1]);
        if (!ok) {
            fails++;
        }
        rows.add((ok ? "PASS" : "FAIL") + " | " + name + " | " + got[0] + (ok ? "" : " | pot: " + got[1]));
        System.out.println("[PotQaTest] " + (ok ? "PASS " : "FAIL ") + name + " | furnace " + got[0] + " | pot " + got[1]);
    }

    private static void open(ClientGameTestContext c, T t, String give) {
        c.setScreen(() -> null);
        c.waitTicks(3);
        px = nextX;
        nextX += 3;
        cmd(c, "clear @s");
        cmd(c, "kill @e[type=item]");
        for (String g : give.split(";")) {
            if (!g.isBlank()) {
                String[] p = g.trim().split(" ");
                cmd(c, "item replace entity @s " + p[0] + " with minecraft:" + p[1] + " " + p[2]);
            }
        }
        cmd(c, "setblock " + px + " -60 24 " + (t.pot ? "minecraft:petrified_oak_slab[type=bottom]" : "minecraft:furnace[facing=north]"));
        cmd(c, "tp @s " + px + ".5 -60 22.5 0 30");
        c.runOnClient(client -> client.player.getInventory().setSelectedSlot(7));
        c.waitTicks(10);
        c.setScreen(() -> null);
        c.waitTicks(2);
        c.runOnClient(client -> {
            BlockPos pos = new BlockPos(px, -60, 24);
            client.gameMode.useItemOn(client.player, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos).add(0, 0.4, 0),
                    net.minecraft.core.Direction.UP, pos, false));
        });
        c.waitTicks(10);
        String shown = c.computeOnClient(client -> client.gui.screen() == null ? "none" : client.gui.screen().getClass().getSimpleName()
            + " block " + client.level.getBlockState(new BlockPos(px, -60, 24)) + " at " + client.player.position());
        System.out.println("[PotQaTest] opened " + shown);
        c.waitFor(client -> t.pot ? client.gui.screen() instanceof PotScreen : client.gui.screen() instanceof FurnaceScreen, 100);
        c.waitTicks(5);
    }

    private static void close(ClientGameTestContext c) {
        c.runOnClient(client -> {
            if (client.player.containerMenu != client.player.inventoryMenu) {
                client.player.closeContainer();
            }
        });
        c.setScreen(() -> null);
        c.waitTicks(5);
        cmd(c, "kill @e[type=item]");
        cmd(c, "setblock " + px + " -61 24 minecraft:grass_block");
        cmd(c, "setblock " + px + " -59 24 air");
        cmd(c, "setblock " + px + " -60 24 air");
    }

    /** gui position of player inventory index i (0-8 hotbar, 9-35 main). */
    private static int[] inv(int i) {
        return i < 9 ? new int[] {8 + i * 18, 142} : new int[] {8 + ((i - 9) % 9) * 18, 84 + ((i - 9) / 9) * 18};
    }

    private static void move(ClientGameTestContext c, int[] slot) {
        moveRaw(c, slot[0] + 8, slot[1] + 8);
    }

    private static void moveRaw(ClientGameTestContext c, int gx, int gy) {
        double[] p = c.computeOnClient(client -> {
            var w = client.getWindow();
            double f = (double) w.getScreenWidth() / w.getGuiScaledWidth();
            int left = (w.getGuiScaledWidth() - 176) / 2;
            int top = (w.getGuiScaledHeight() - 166) / 2;
            return new double[] {(left + gx) * f, (top + gy) * f};
        });
        c.getInput().setCursorPos(p[0], p[1]);
        c.waitTicks(1);
    }

    private static void click(ClientGameTestContext c, T t, int[] slot, int button) {
        move(c, slot);
        c.getInput().pressMouse(btn(button));
        c.waitTicks(6);
    }

    /**
     * Shift-click and Ctrl+Q: the test input carries no modifier keys with a click, so the packet the game sends for
     * them is sent directly (same path as a real shift-click).
     */
    private static void packet(ClientGameTestContext c, int raw, int button, net.minecraft.world.inventory.ContainerInput type) {
        c.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId, raw, button, type, client.player));
        c.waitTicks(6);
    }

    /** Raw menu slot of player inventory index i (0-8 hotbar, 9-35 main). */
    private static int raw(T t, int i) {
        return i < 9 ? t.invBase + 27 + i : t.invBase + i - 9;
    }

    private static void drag(ClientGameTestContext c, int button, int[]... slots) {
        move(c, slots[0]);
        c.getInput().holdMouse(btn(button));
        c.waitTicks(2);
        for (int i = 1; i < slots.length; i++) {
            move(c, slots[i]);
            c.waitTicks(2);
        }
        c.getInput().releaseMouse(btn(button));
        c.waitTicks(6);
    }

    /** 0 left, 1 right, 2 middle (the game numbers mouse buttons 1 left, 2 middle, 3 right). */
    private static int btn(int b) {
        return b == 0 ? com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT
            : b == 1 ? com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT : com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE;
    }

    private static String name(ItemStack s) {
        return s.isEmpty() ? "empty" : BuiltInRegistries.ITEM.getKey(s.getItem()).getPath() + " x" + s.getCount();
    }

    private static String potSlot(ClientGameTestContext c, int slot) {
        return c.computeOnClient(client -> client.player.containerMenu instanceof net.minecraft.world.inventory.ChestMenu
            ? name(client.player.containerMenu.getSlot(slot).getItem()) : "closed");
    }

    private static String invSummary(ClientGameTestContext c) {
        return c.computeOnClient(client -> {
            StringBuilder b = new StringBuilder();
            var inv = client.player.getInventory();
            for (int i = 0; i < 36; i++) {
                if (!inv.getItem(i).isEmpty()) {
                    b.append(i).append(':').append(name(inv.getItem(i))).append(' ');
                }
            }
            ItemStack off = client.player.getOffhandItem();
            if (!off.isEmpty()) {
                b.append("off:").append(name(off)).append(' ');
            }
            return b.toString().trim();
        });
    }

    /** Cursor, container input/result, inventory, items on the ground, screen still open. */
    private static String fingerprint(ClientGameTestContext c, T t) {
        return c.computeOnClient(client -> {
            boolean open = client.gui.screen() instanceof AbstractContainerScreen<?> s && !(s.getMenu() == client.player.inventoryMenu);
            StringBuilder b = new StringBuilder();
            b.append("screen ").append(open ? "open" : "closed");
            if (open) {
                var menu = client.player.containerMenu;
                b.append(", cursor ").append(name(menu.getCarried()));
                b.append(", in ").append(name(menu.getSlot(t.input).getItem()));
                b.append(", result ").append(name(menu.getSlot(t.result).getItem()));
            }
            var inv = client.player.getInventory();
            Map<String, Integer> invCounts = new TreeMap<>();
            StringBuilder slots = new StringBuilder();
            for (int i = 0; i < 36; i++) {
                ItemStack s = inv.getItem(i);
                if (!s.isEmpty() && !s.getItem().toString().contains("stone")) {
                    slots.append(i).append(':').append(name(s)).append(' ');
                } else if (!s.isEmpty()) {
                    invCounts.merge("stone", s.getCount(), Integer::sum);
                }
            }
            ItemStack off = client.player.getOffhandItem();
            b.append(", inv [").append(slots.toString().trim()).append(']');
            if (!invCounts.isEmpty()) {
                b.append(" stone ").append(invCounts.get("stone"));
            }
            if (!off.isEmpty()) {
                b.append(", offhand ").append(name(off));
            }
            Map<String, Integer> ground = new TreeMap<>();
            for (var e : client.level.entitiesForRendering()) {
                if (e instanceof ItemEntity item && e.distanceTo(client.player) < 24) {
                    String id = BuiltInRegistries.ITEM.getKey(item.getItem().getItem()).getPath();
                    if (!id.equals("furnace") && !id.contains("slab") && !id.contains("netherite")) {
                        ground.merge(id, item.getItem().getCount(), Integer::sum);
                    }
                }
            }
            b.append(", ground ").append(ground.isEmpty() ? "none" : ground.toString());
            return b.toString();
        });
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
