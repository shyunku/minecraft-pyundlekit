package dev.shyunku.pyundlekit.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;

/**
 * Boss footsteps (#36.10) and rewards (#36.11) on the local test server, in real arena fights. Runs only with
 * PYUNDLE_REWARD_CHECK (host:port); PYUNDLE_REWARD_CONFIG is that server's plugin config, changed for some parts and
 * put back. Clears the test account's bag: save it first. Prints "[BossRewardCheck] PASS/FAIL ..." lines.
 */
public final class BossRewardCheck implements FabricClientGameTest {
    private ClientGameTestContext context;
    private String address;
    private int fails;

    @Override
    public void runTest(ClientGameTestContext context) {
        address = System.getenv("PYUNDLE_REWARD_CHECK");
        if (address == null || address.isBlank()) {
            return;
        }
        this.context = context;
        String parts = System.getenv().getOrDefault("PYUNDLE_REWARD_PARTS", "full,quit,first,none,wipe,legend,steps");
        Path config = Path.of(System.getenv("PYUNDLE_REWARD_CONFIG"));
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
            client.options.guiScale().set(2);
            client.resizeGui();
        });
        join();
        cmd("difficulty normal");
        cmd("gamemode survival");
        cmd("pyundle boss close");
        cmd("tp @s 700.5 -60 700.5");
        cmd("effect give @s saturation infinite 0 true");
        String original;
        try {
            original = Files.readString(config);
            if (parts.contains("full")) {
                full();
            }
            if (parts.contains("quit")) {
                quit();
            }
            if (parts.contains("first")) {
                first();
            }
            if (parts.contains("none")) {
                none();
            }
            try {
                if (parts.contains("wipe")) {
                    Files.writeString(config, original.replaceFirst("(?m)^bosses:\\R", "bosses:\n  arenaWorld:\n    lives: 1\n"));
                    cmd("pyundle boss reload");
                    wipe();
                }
                if (parts.contains("legend")) {
                    Files.writeString(config, original.replaceFirst("(?m)^bosses:\\R",
                        "bosses:\n  reward:\n    tierWeights: [0, 0, 100]\n    tables:\n      gravekeeper:\n        unique: 1.0\n"));
                    cmd("pyundle boss reload");
                    legend();
                }
            } finally {
                Files.writeString(config, original);
                cmd("pyundle boss reload");
            }
            if (parts.contains("leave")) {
                leaveButton();
            }
            if (parts.contains("bleed")) {
                bleed();
            }
            if (parts.contains("laser")) {
                laser();
            }
            if (parts.contains("uniques")) {
                uniques();
            }
            if (parts.contains("photos")) {
                photos();
            }
            if (parts.contains("steps")) {
                steps("gravekeeper", "gk", 345);
            }
            if (parts.contains("steps") || parts.contains("embersteps")) {
                steps("ember_lord", "el", 386);
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        System.out.println("[BossRewardCheck] DONE fails=" + fails);
        leave();
        if (fails > 0) {
            throw new AssertionError(fails + " checks failed");
        }
    }

    /** Footsteps come while it walks, at the pace of its feet, and not while it stands. */
    private void steps(String boss, String sound, int gapMillis) {
        enter(boss);
        // the first hit ends the quiet start; it walks only between its skills, so watch until it has walked enough
        cmd("damage @e[tag=pyundle_boss,limit=1] 10 minecraft:player_attack by @s");
        List<double[]> path = new ArrayList<>();
        List<Long> at = new ArrayList<>();
        String step = "pyundlekit:boss." + sound + "_step";
        for (int i = 0; i < 20 * 45 && (i % 20 != 0
            || context.computeOnClient(c -> TestRecorder.sounds()).stream().filter(h -> h.sound().equals(step)).count() < 12); i++) {
            if (i % 200 == 0) {
                stand(16);
                if (boss.equals("ember_lord")) {
                    // its skills follow each other without a break; asked for a slam from afar it has to walk up first
                    cmd("pyundle boss skill slam");
                }
            }
            context.waitTicks(1);
            path.add(context.computeOnClient(BossRewardCheck::boss));
            at.add(System.currentTimeMillis());
        }
        List<TestRecorder.Heard> heard = context.computeOnClient(c -> TestRecorder.sounds()).stream()
            .filter(h -> h.sound().equals(step)).toList();
        int walking = 0;
        for (int i = 6; i < path.size(); i++) {
            walking += moved(path, i) ? 1 : 0;
        }
        int still = 0;
        for (TestRecorder.Heard h : heard) {
            int i = 0;
            while (i < at.size() - 1 && at.get(i) < h.millis()) {
                i++;
            }
            still += moved(path, Math.min(path.size() - 1, i + 2)) || moved(path, i) ? 0 : 1;
        }
        TreeMap<Long, Integer> gaps = new TreeMap<>();
        for (int i = 1; i < heard.size(); i++) {
            gaps.merge((heard.get(i).millis() - heard.get(i - 1).millis()) / 50 * 50, 1, Integer::sum);
        }
        double expected = walking * 50.0 / gapMillis;
        System.out.println("[BossRewardCheck] " + boss + " steps " + heard.size() + ", walking ticks " + walking + ", gaps " + gaps);
        check(boss + ": footsteps match the walk (" + heard.size() + " heard, about " + Math.round(expected) + " expected)",
            heard.size() >= expected * 0.6 && heard.size() <= expected * 1.3 && heard.size() >= 3);
        check(boss + ": never faster than its feet", gaps.isEmpty() || gaps.firstKey() >= gapMillis - 100);
        check(boss + ": no step while it stands (" + still + ")", still <= 1);
        close();
    }

    private static boolean moved(List<double[]> path, int i) {
        double[] a = path.get(Math.max(0, i - 6));
        double[] b = path.get(i);
        return a != null && b != null && Math.hypot(a[0] - b[0], a[1] - b[1]) > 0.08;
    }

    /** A full bag: nothing on the ground, the rewards wait, and go in once there is room. */
    private void full() {
        cmd("clear @s");
        enter("gravekeeper");
        cmd("give @s dirt 2304");
        context.waitTicks(10);
        int xp = xp();
        kill();
        context.waitFor(c -> chatHas("보관합니다"), 20 * 10);
        context.waitTicks(10);
        check("full bag: only dirt in it " + bag(), bag().size() == 1);
        int dropped = context.computeOnClient(c -> {
            int n = 0;
            for (var e : c.level.entitiesForRendering()) {
                n += e instanceof ItemEntity ? 1 : 0;
            }
            return n;
        });
        check("full bag: nothing on the ground (" + dropped + ")", dropped == 0);
        check("full bag: 1000 xp (" + (xp() - xp) + ")", xp() - xp == 1000);
        close();
        check("full bag: still waiting after going home " + bag(), bag().size() == 1);
        cmd("clear @s dirt 1280");
        context.waitFor(c -> chatHas("보관 중이던 물건을 가방에 넣었습니다"), 20 * 8);
        context.waitTicks(10);
        check("room again: the rewards are in the bag " + bag(), bag().size() >= 2);
    }

    /** Leaving the game while the boss dies: the rewards come at the next login, once. */
    private void quit() {
        cmd("clear @s");
        enter("ember_lord");
        int xp = xp();
        kill();
        context.waitTicks(20);
        leave();
        context.waitTicks(20 * 5);
        join();
        context.waitFor(c -> chatHas("보관 중이던 물건을 가방에 넣었습니다"), 20 * 8);
        context.waitTicks(20);
        Map<String, Integer> got = bag();
        check("left during the death: rewards at login " + got, !got.isEmpty());
        check("left during the death: 1500 xp (" + (xp() - xp) + ")", xp() - xp == 1500);
        cmd("pyundle boss close");
        context.waitTicks(20 * 6);
        check("left during the death: only once", bag().equals(got));
        leave();
        join();
        context.waitTicks(20 * 3);
        check("left during the death: not again at the next login", bag().equals(got));
    }

    /** The first Void Hunter kill gives its trophy; the second does not. It floats: no footsteps. */
    private void first() {
        for (int run = 1; run <= 2; run++) {
            cmd("clear @s");
            enter("void_hunter");
            context.waitTicks(60);
            int xp = xp();
            kill();
            context.waitFor(c -> chatHas("공허의 사냥꾼을 쓰러뜨렸습니다"), 20 * 10);
            context.waitTicks(20);
            Map<String, Integer> got = bag();
            check("void hunter kill " + run + ": trophy " + (run == 1 ? "comes " : "does not come again ") + got,
                got.containsKey("pyundlekit:void_hunter_trophy") == (run == 1));
            check("void hunter kill " + run + ": rewards came", got.size() >= (run == 1 ? 2 : 1));
            check("void hunter kill " + run + ": 2500 xp (" + (xp() - xp) + ")", xp() - xp == 2500);
            check("void hunter kill " + run + ": out in 30 s, not failed", chatHas("30초 뒤 아레나에서 나갑니다") && !chatHas("곧 아레나에서 나갑니다"));
            boolean step = context.computeOnClient(c -> TestRecorder.sounds()).stream().anyMatch(h -> h.sound().contains("_step"));
            check("void hunter: no footsteps", !step);
            close();
        }
    }

    /** Under 5% of the damage and under 30 s in the arena: told so, no rewards. */
    private void none() {
        cmd("clear @s");
        enter("gravekeeper");
        int xp = xp();
        cmd("pyundle boss health 1");
        cmd("damage @e[tag=pyundle_boss,limit=1] 60 minecraft:player_attack by @s");
        context.waitTicks(4);
        cmd("damage @e[tag=pyundle_boss,limit=1] 60 minecraft:player_attack by @s");
        context.waitFor(c -> chatHas("쓰러뜨렸습니다"), 20 * 10);
        context.waitTicks(10);
        check("no part taken: told why", chatHas("참가 조건"));
        check("no part taken: nothing given " + bag(), bag().isEmpty() && xp() == xp);
        close();
    }

    /** The last player falls while the boss dies: the run is still won. */
    private void wipe() {
        cmd("clear @s");
        enter("gravekeeper");
        kill();
        context.waitTicks(15);
        cmd("effect clear @s resistance");
        cmd("kill @s");
        context.waitFor(c -> chatHas("쓰러뜨렸습니다"), 20 * 10);
        context.waitTicks(20 * 6);
        check("fell during the death: not failed", !chatHas("곧 아레나에서 나갑니다") && chatHas("30초 뒤 아레나에서 나갑니다"));
        check("fell during the death: rewards came " + bag(), !bag().isEmpty());
        String mode = context.computeOnClient(c -> c.gameMode.getPlayerMode().getName());
        check("fell during the death: on foot in the arena (" + mode + ", " + dim() + ")", mode.equals("survival") && dim().equals("pyundle_boss"));
        close();
    }

    /** Every draw legendary and the unique item sure: told to everyone, and the lantern is ours. */
    private void legend() {
        cmd("clear @s");
        enter("gravekeeper");
        kill();
        context.waitFor(c -> chatHas("쓰러뜨렸습니다"), 20 * 10);
        context.waitTicks(20);
        Map<String, Integer> got = bag();
        int legends = got.getOrDefault("minecraft:enchanted_golden_apple", 0) + got.getOrDefault("minecraft:netherite_upgrade_smithing_template", 0);
        check("legendary: three draws " + got, legends == 3);
        check("legendary: the unique lantern", got.getOrDefault("pyundlekit:gravekeeper_lantern", 0) == 1);
        long told = context.computeOnClient(c -> TestRecorder.chat()).stream().filter(l -> l.contains("전설 보상")).count();
        check("legendary: told in chat three times (" + told + ")", told == 3);
        context.takeScreenshot("reward-legend");
        close();
    }

    /** The give-up button of the pause screen, its window, and the plain leave button after a kill. */
    private void leaveButton() {
        cmd("clear @s");
        enter("gravekeeper");
        pause();
        context.takeScreenshot("leave-pause-fight");
        check("pause screen: 포기하기 right above 연결 끊기", aboveDisconnect("포기하기"));
        press("포기하기");
        context.waitTicks(5);
        context.takeScreenshot("leave-confirm");
        check("give up asks first", screen().contains("Confirm") && dim().equals("pyundle_boss"));
        clickConfirm(65);
        check("취소 goes back to the pause screen (" + screen() + ")", screen().contains("PauseScreen") && dim().equals("pyundle_boss"));
        context.setScreen(() -> null);
        kill();
        context.waitFor(c -> chatHas("쓰러뜨렸습니다"), 20 * 10);
        context.waitTicks(20);
        pause();
        context.takeScreenshot("leave-pause-won");
        check("after the kill it reads 나가기", aboveDisconnect("나가기"));
        press("나가기");
        context.waitFor(c -> c.level != null && !c.level.dimension().identifier().getPath().equals("pyundle_boss"), 20 * 5);
        check("나가기 leaves at once", true);
        context.waitTicks(30);
        enter("gravekeeper");
        pause();
        press("포기하기");
        context.waitTicks(5);
        clickConfirm(20);
        context.waitFor(c -> c.level != null && !c.level.dimension().identifier().getPath().equals("pyundle_boss"), 20 * 5);
        check("포기하기 in the window leaves the fight", true);
        context.waitTicks(20);
        pause();
        check("no button outside the arena", !aboveDisconnect("포기하기") && !aboveDisconnect("나가기"));
        context.setScreen(() -> null);
        cmd("pyundle boss close");
        context.waitTicks(40);
    }

    /** The Void Hunter's scythe leaves a bleed (phase 2 only): an icon in the effect row and a line in the inventory list. */
    private void bleed() {
        cmd("clear @s");
        enter("void_hunter");
        cmd("pyundle boss health 55");
        cmd("effect give @s poison 60 0 true");
        for (int i = 0; i < 6 && dev.shyunku.pyundlekit.client.Bleed.lastHudBox == null; i++) {
            stand(3);
            cmd("pyundle boss skill scythe");
            for (int t = 0; t < 100 && dev.shyunku.pyundlekit.client.Bleed.lastHudBox == null; t++) {
                context.waitTicks(1);
            }
        }
        check("bleed: the icon shows after a scythe hit", dev.shyunku.pyundlekit.client.Bleed.lastHudBox != null);
        context.takeScreenshot("bleed-hud");
        context.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player));
        context.waitTicks(3);
        context.takeScreenshot("bleed-inventory");
        context.setScreen(() -> null);
        close();
        cmd("effect clear @s poison");
    }

    /** The Ember Lord's gaze: pictures of the beam in the first half second. */
    private void laser() {
        cmd("clear @s");
        enter("ember_lord");
        stand(14);
        context.runOnClient(c -> TestRecorder.clear());
        cmd("pyundle boss skill gaze");
        context.waitFor(c -> TestRecorder.sounds().stream().anyMatch(h -> h.sound().equals("pyundlekit:boss.el_beam")), 20 * 15);
        for (int i = 0; i < 5; i++) {
            context.takeScreenshot("laser-" + i);
            context.waitTicks(6);
        }
        close();
    }

    /** The three items only a boss gives, used in the survival world on a platform high up. */
    private void uniques() {
        cmd("clear @s");
        cmd("execute in minecraft:overworld run tp @s 40.5 201 40.5 0 60");
        cmd("effect give @s resistance 120 4 true");
        cmd("fill 37 199 37 44 199 44 minecraft:stone");
        cmd("execute in minecraft:overworld run tp @s 40.5 200 40.5 0 60");
        cmd("gamemode survival @s");
        context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
        context.waitTicks(20);

        cmd("pyundle give ember_furnace 1");
        use();
        check("ember furnace: placed", bag().isEmpty());
        cmd("item replace block 40 200 41 container.0 with minecraft:beef 2");
        context.waitTicks(20 * 11 + 10);
        context.runOnClient(c -> TestRecorder.clear());
        cmd("data get block 40 200 41 Items");
        context.waitTicks(10);
        String items = context.computeOnClient(c -> String.join(" / ", TestRecorder.chat()));
        check("ember furnace: 2 beef in 10 s without fuel " + items, items.contains("cooked_beef") && !items.contains("minecraft:beef"));
        mine("ember_furnace");

        cmd("pyundle give gravekeeper_lantern 1");
        use();
        check("lantern: placed", bag().isEmpty());
        mine("gravekeeper_lantern");

        cmd("pyundle give void_pearl 1");
        double[] before = context.computeOnClient(c -> new double[] {c.player.getX(), c.player.getZ()});
        use();
        context.waitTicks(20);
        double[] after = context.computeOnClient(c -> new double[] {c.player.getX(), c.player.getZ()});
        check("void pearl: it takes the thrower there", Math.hypot(after[0] - before[0], after[1] - before[1]) > 0.3);
        check("void pearl: not used up " + bag(), bag().equals(Map.of("pyundlekit:void_pearl", 1)));
        check("void pearl: a cooldown", context.computeOnClient(c -> c.player.getCooldowns().isOnCooldown(c.player.getInventory().getItem(0))));
        cmd("clear @s");
        cmd("fill 37 199 37 44 201 44 minecraft:air");
        cmd("tp @s 40.5 -60 40.5");
    }

    private void use() {
        context.waitTicks(10);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitTicks(10);
    }

    /** Mines the block in front with a pickaxe and picks the drop up: it has to be the same item again. */
    private void mine(String id) {
        cmd("give @s minecraft:netherite_pickaxe 1");
        context.getInput().holdKeyFor(options -> options.keyAttack, 40);
        cmd("tp @s 40.5 200 41.5 0 60");
        context.waitTicks(40);
        check(id + ": comes back when broken " + bag(), bag().getOrDefault("pyundlekit:" + id, 0) == 1);
        cmd("clear @s");
        // the pickaxe goes on through the platform
        cmd("fill 37 199 37 44 199 44 minecraft:stone");
        cmd("tp @s 40.5 200 40.5 0 60");
        context.waitTicks(10);
    }

    /** Wiki pictures: each boss in its arena, without the HUD. */
    private void photos() {
        for (String boss : List.of("gravekeeper", "ember_lord", "void_hunter")) {
            cmd("clear @s");
            enter(boss);
            cmd("effect give @s night_vision infinite 0 true");
            // it stands still in the first seconds, before anyone hits it
            double back = boss.equals("ember_lord") ? 10 : 7;
            context.runOnClient(c -> {
                for (var e : c.level.entitiesForRendering()) {
                    if (e instanceof Husk) {
                        var look = e.getViewVector(1);
                        c.getConnection().sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f",
                            e.getX() + look.x * back + look.z * back * 0.35, e.getY() + 0.5, e.getZ() + look.z * back - look.x * back * 0.35,
                            e.getX(), e.getY() + 2.2, e.getZ()));
                        break;
                    }
                }
                if (!c.gui.hud.isHidden()) c.gui.hud.toggle();
            });
            context.waitTicks(20);
            context.takeScreenshot("photo-" + boss);
            context.runOnClient(c -> { if (c.gui.hud.isHidden()) c.gui.hud.toggle(); });
            close();
        }
        cmd("effect clear @s night_vision");
    }

    // ---- helpers ----

    private void pause() {
        context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
        context.waitTicks(5);
    }

    private String screen() {
        return context.computeOnClient(c -> String.valueOf(c.gui.screen()));
    }

    private static java.util.List<net.minecraft.client.gui.components.AbstractWidget> widgets(Minecraft client) {
        return net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(client.gui.screen());
    }

    private boolean aboveDisconnect(String label) {
        return context.computeOnClient(c -> {
            int mine = -1;
            int disconnect = -1;
            for (var w : widgets(c)) {
                String text = w.getMessage().getString();
                mine = text.equals(label) ? w.getY() : mine;
                disconnect = text.equals(net.minecraft.network.chat.Component.translatable("menu.disconnect").getString()) ? w.getY() : disconnect;
            }
            return mine >= 0 && disconnect - mine > 0 && disconnect - mine <= 24;
        });
    }

    private void press(String label) {
        context.runOnClient(c -> {
            for (var w : List.copyOf(widgets(c))) {
                if (w.getMessage().getString().equals(label)) {
                    click(c, w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0);
                    return;
                }
            }
            throw new AssertionError("no button " + label);
        });
    }

    /** The give-up window's buttons, this far in from its right edge. */
    private void clickConfirm(int fromRight) {
        context.runOnClient(c -> click(c, (c.gui.screen().width + 270) / 2.0 - 9 - fromRight, (c.gui.screen().height + 96) / 2.0 - 16));
        context.waitTicks(5);
    }

    private static void click(Minecraft client, double x, double y) {
        client.gui.screen().mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y,
            new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
    }

    private void enter(String boss) {
        context.runOnClient(c -> TestRecorder.clear());
        cmd("pyundle boss enter " + boss);
        context.waitFor(c -> c.level != null && c.level.dimension().identifier().getPath().equals("pyundle_boss"), 20 * 20);
        context.waitFor(c -> boss(c) != null, 20 * 15);
        cmd("effect give @s resistance infinite 4 true");
        context.waitTicks(20);
    }

    /** One hit takes 2% at most: three for the 5% that counts as taking part, then the last one. */
    private void kill() {
        for (int i = 0; i < 4; i++) {
            if (i == 3) {
                cmd("pyundle boss health 0.01");
            }
            cmd("damage @e[tag=pyundle_boss,limit=1] 1000000 minecraft:player_attack by @s");
            context.waitTicks(8);
        }
    }

    private void close() {
        cmd("pyundle boss close");
        context.waitFor(c -> c.level != null && !c.level.dimension().identifier().getPath().equals("pyundle_boss"), 20 * 20);
        context.waitTicks(30);
    }

    private static double[] boss(Minecraft client) {
        for (var e : client.level.entitiesForRendering()) {
            if (e instanceof Husk) {
                return new double[] {e.getX(), e.getZ()};
            }
        }
        return null;
    }

    private void stand(int distance) {
        double[] at = context.computeOnClient(BossRewardCheck::boss);
        if (at != null) {
            double side = at[1] > 0 ? -1 : 1;
            context.runOnClient(c -> c.getConnection().sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.2f 65 %.2f %d 20",
                at[0], at[1] + side * distance, side > 0 ? 180 : 0)));
        }
    }

    /** Item id (ours by its model) -> count. */
    private Map<String, Integer> bag() {
        return context.computeOnClient(c -> {
            Map<String, Integer> map = new TreeMap<>();
            for (int i = 0; i < c.player.getInventory().getContainerSize(); i++) {
                ItemStack stack = c.player.getInventory().getItem(i);
                if (!stack.isEmpty()) {
                    var model = stack.get(DataComponents.ITEM_MODEL);
                    String id = model != null && model.getNamespace().equals("pyundlekit") ? model.toString()
                        : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                    map.merge(id, stack.getCount(), Integer::sum);
                }
            }
            return map;
        });
    }

    private int xp() {
        return context.computeOnClient(c -> c.player.totalExperience);
    }

    private String dim() {
        return context.computeOnClient(c -> c.level.dimension().identifier().getPath());
    }

    private static boolean chatHas(String text) {
        return TestRecorder.chat().stream().anyMatch(l -> l.contains(text));
    }

    private void check(String what, boolean ok) {
        fails += ok ? 0 : 1;
        System.out.println("[BossRewardCheck] " + (ok ? "PASS " : "FAIL ") + what);
    }

    private void cmd(String command) {
        context.runOnClient(c -> c.getConnection().sendCommand(command));
        context.waitTicks(4);
    }

    private void join() {
        context.runOnClient(c -> TestRecorder.clear());
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
    }

    private void leave() {
        // as the 연결 끊기 button does: the plain screen change leaves the connection open
        context.runOnClient(c -> c.disconnectFromWorld(net.minecraft.network.chat.Component.literal("bye")));
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }
}
