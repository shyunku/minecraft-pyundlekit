package dev.shyunku.pyundlekit.gametest;

import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.inventory.ContainerInput;

/**
 * The stronger ender dragon and wither (#36.6) on a throwaway server: it kills that server's dragon. Runs only with
 * PYUNDLE_VBOSS (host:port). Prints "[VanillaBossCheck] PASS/FAIL ..." lines.
 */
public final class VanillaBossCheck implements FabricClientGameTest {
    private ClientGameTestContext context;
    private int fails;
    private int laserHits;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_VBOSS");
        if (address == null || address.isBlank()) {
            return;
        }
        this.context = context;
        String parts = System.getenv().getOrDefault("PYUNDLE_VBOSS_PARTS", "wither,dragon,elytra");
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
            client.options.guiScale().set(2);
            client.options.renderDistance().set(12);
            client.resizeGui();
        });
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        cmd("clear @s");
        cmd("difficulty hard");
        // Paper keeps the difficulty per world
        cmd("execute in minecraft:the_end run difficulty hard");
        cmd("time set day");
        // slimes of the flat world draw the wither away
        cmd("gamerule spawn_mobs false");
        cmd("kill @e[type=!player,type=!ender_dragon,type=!end_crystal]");
        cmd("gamemode survival @s");
        // enough health to measure hits instead of dying
        cmd("attribute @s minecraft:max_health base set 1000");
        cmd("effect give @s minecraft:saturation infinite 0 true");
        heal();
        if (parts.contains("elytra")) {
            elytra();
        }
        if (parts.contains("wither")) {
            wither();
        }
        if (parts.contains("speed")) {
            speed();
        }
        if (parts.contains("dragon")) {
            dragon();
        }
        System.out.println("[VanillaBossCheck] DONE fails=" + fails);
        context.runOnClient(c -> c.disconnectFromWorld(net.minecraft.network.chat.Component.literal("bye")));
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (fails > 0) {
            throw new AssertionError(fails + " checks failed");
        }
    }

    // ---- the wither ----

    private void wither() {
        cmd("execute in minecraft:overworld run tp @s 200.5 -60 200.5");
        context.waitTicks(20);
        cmd("kill @e[type=!player]");
        cmd("summon minecraft:cow ~ ~ ~-8");
        cmd("summon minecraft:wither ~ ~6 ~10");
        check("wither: 600 health", ask("data get entity @e[type=wither,limit=1] Health").contains("600.0f"));
        cmd("data merge entity @e[type=wither,limit=1] {Health:250f}");
        // the first call comes 10 s after it appeared, the first dash 12 s after
        boolean called = until(20 * 16, c -> has(c, e -> e.getType() == EntityTypes.WITHER_SKELETON));
        check("wither: under half it calls wither skeletons", called);
        cmd("kill @e[type=wither_skeleton]");
        heal();
        // 15, x1.5 on hard; a skull just before it takes its own 12 off (the ticks of invulnerability)
        double biggest = 0;
        float before = health();
        for (int t = 0; t < 20 * 26 && biggest < 20; t++) {
            context.waitTicks(1);
            float now = health();
            if (now != before) {
                System.out.println("[VanillaBossCheck] wither tick " + t + ": " + before + " -> " + now + ", " + context.computeOnClient(c -> {
                    Entity w = find(c, EntityTypes.WITHER);
                    return w == null ? "no wither" : String.format("%.1f blocks away", w.distanceTo(c.player));
                }));
            }
            biggest = Math.max(biggest, before - now);
            before = now;
        }
        check("wither: the dash hits hard (" + biggest + ")", biggest >= 20);
        context.takeScreenshot("wither");
        cmd("damage @e[type=wither,limit=1] 5000 minecraft:player_attack by @s");
        context.waitTicks(20);
        String stars = ask("execute as @e[type=item,nbt={Item:{id:\"minecraft:nether_star\"}}] run data get entity @s Item.count");
        check("wither: one nether star, no trophy (" + stars + ")", stars.contains(": 1") && !ask("execute if entity @e[type=item,distance=..60]").contains("Count: 0"));
        cmd("kill @e[type=wither_skeleton]");
        cmd("kill @e[type=item]");
    }

    // ---- the dragon ----

    private boolean toTheEnd() {
        cmd("execute in minecraft:the_end run tp @s 10.5 80 10.5");
        context.waitTicks(20);
        cmd("effect give @s minecraft:slow_falling 6 0 true");
        boolean there = until(20 * 30, c -> dragon(c) != null);
        check("dragon: there", there);
        if (there) {
            ground();
        }
        return there;
    }

    /** How fast it circles without and with the config's bonus: the median way of a tick, as the client sees it. */
    private void speed() {
        java.nio.file.Path config = java.nio.file.Path.of(System.getenv("PYUNDLE_VBOSS_CONFIG"));
        try {
            String original = java.nio.file.Files.readString(config);
            try {
                if (!toTheEnd()) {
                    return;
                }
                // nobody to fight: no skills, and it keeps circling
                cmd("gamemode spectator @s");
                cmd("tp @s 0.5 95 0.5");
                cmd("tick rate 100");
                double[] speeds = new double[2];
                for (int i = 0; i < 2; i++) {
                    java.nio.file.Files.writeString(config, original.replaceFirst("(?m)^( +speed: )0\\.25", "$1" + (i == 0 ? "0.0" : "0.25")));
                    cmd("pyundle boss reload");
                    context.waitTicks(40);
                    speeds[i] = pace(Integer.parseInt(System.getenv().getOrDefault("PYUNDLE_VBOSS_TICKS", "3000")));
                }
                double ratio = speeds[1] / speeds[0];
                System.out.println("[VanillaBossCheck] pace: vanilla " + speeds[0] + ", with the bonus " + speeds[1] + " blocks a tick");
                check("speed: faster than vanilla by about a quarter (x" + String.format("%.2f", ratio) + ")", ratio > 1.1 && ratio < 1.5);
            } finally {
                java.nio.file.Files.writeString(config, original);
                cmd("pyundle boss reload");
                cmd("tick rate 20");
                cmd("gamemode survival @s");
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Blocks a tick over this many server ticks (time runs faster meanwhile), and how far out it gets. */
    private double pace(int ticks) {
        long start = context.computeOnClient(c -> c.level.getGameTime());
        long now = start;
        long before = start;
        long flown = 0;
        long sat = 0;
        double way = 0;
        double farthest = 0;
        double[] last = null;
        int missing = 0;
        while (now < start + ticks) {
            context.waitTicks(1);
            now = context.computeOnClient(c -> c.level.getGameTime());
            double[] at = context.computeOnClient(c -> dragon(c) == null ? null : new double[] {dragon(c).getX(), dragon(c).getY(), dragon(c).getZ()});
            if (at == null) {
                missing++;
                continue;
            }
            boolean sits = context.computeOnClient(c -> dragon(c) instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon d
                && d.getPhaseManager().getCurrentPhase().isSitting());
            if (last != null && sits) {
                sat += now - before;
            } else if (last != null) {
                flown += now - before;
                way += Math.hypot(Math.hypot(at[0] - last[0], at[1] - last[1]), at[2] - last[2]);
            }
            before = now;
            farthest = Math.max(farthest, Math.hypot(at[0], at[2]));
            last = at;
        }
        double pace = way / Math.max(1, flown);
        System.out.println("[VanillaBossCheck] pace: " + pace + " blocks a tick over " + flown + " ticks in the air, " + sat + " on the portal, " + missing
            + " without the dragon, at most " + Math.round(farthest) + " blocks from the middle");
        check("speed: stays over the island", missing == 0 && farthest < 110);
        return pace;
    }

    private void dragon() {
        if (!toTheEnd()) {
            return;
        }
        check("dragon: 1000 health", ask("data get entity @e[type=ender_dragon,limit=1] Health").matches("(?s).*(1000\\.0|9\\d\\d\\.\\d+)f.*"));

        dive();
        rain();

        // three crystals gone, then half its health: two of them grow back
        int all = crystals();
        cmd("kill @e[type=end_crystal,limit=3,sort=random]");
        context.waitTicks(10);
        int fewer = crystals();
        cmd("data merge entity @e[type=ender_dragon,limit=1] {Health:480f}");
        context.waitTicks(20);
        check("dragon: two crystals grow back at half health (" + all + " -> " + fewer + " -> " + crystals() + ")", crystals() == fewer + 2);

        laser(1);
        cmd("data merge entity @e[type=ender_dragon,limit=1] {Health:200f}");
        context.waitTicks(20);
        laser(2);
        check("laser: at least one of the two hits (a pillar in the way stops it)", laserHits > 0);

        cmd("kill @e[type=end_crystal]");
        cmd("data merge entity @e[type=ender_dragon,limit=1] {Health:5f}");
        cmd("damage @e[type=ender_dragon,limit=1] 5000 minecraft:player_attack by @s");
        boolean dead = until(20 * 30, c -> dragon(c) == null);
        check("dragon: dies", dead);
        context.waitTicks(20 * 4);
        String scales = ask("execute as @e[type=item] run data get entity @s Item.components.\"minecraft:item_model\"");
        check("dragon: two scales for one player (" + scales + ")", scales.split("pyundlekit:dragon_scale", -1).length - 1 == 2);
        cmd("tp @s 0.5 70 12.5 180 20");
        context.waitTicks(20);
        context.takeScreenshot("dragon-scales");
    }

    /** It comes down onto the circle, hits for about 14 x 2.5 x 1.5 (hard) and flies on afterwards. */
    private void dive() {
        heal();
        ground();
        float before = health();
        double nearest = 999;
        System.out.println("[VanillaBossCheck] before the dive: " + ask("data get entity @e[type=ender_dragon,limit=1] Pos"));
        cmd("execute at @s run tp @s ~ ~ ~ facing entity @e[type=ender_dragon,limit=1]");
        cmd("pyundle boss skill dive");
        double low = before;
        float last = before;
        System.out.println("[VanillaBossCheck] difficulty here: " + context.computeOnClient(c -> c.level.getDifficulty().toString()));
        for (int t = 0; t < 45; t++) {
            context.waitTicks(1);
            float now = health();
            if (now != last || t % 5 == 0) {
                System.out.println("[VanillaBossCheck] dive tick " + t + ": " + last + " -> " + now + ", " + context.computeOnClient(c ->
                    dragon(c) == null ? "no dragon" : String.format("%.1f blocks away", dragon(c).distanceTo(c.player))));
            }
            last = now;
            nearest = Math.min(nearest, context.computeOnClient(c -> dragon(c) == null ? 999.0 : dragon(c).distanceTo(c.player)));
            low = Math.min(low, health());
            if (t == 14) {
                context.runOnClient(c -> c.getConnection().sendCommand("execute at @s run tp @s ~ ~ ~ facing entity @e[type=ender_dragon,limit=1]"));
            }
            if (t == 4 || t == 16) {
                context.runOnClient(c -> { if (!c.gui.hud.isHidden()) c.gui.hud.toggle(); });
                context.takeScreenshot("dragon-dive-" + t);
                context.runOnClient(c -> { if (c.gui.hud.isHidden()) c.gui.hud.toggle(); });
            }
        }
        double lost = before - low;
        check("dive: the dragon comes down (" + Math.round(nearest) + " blocks away at the nearest)", nearest < 8);
        check("dive: hits once for its damage, not twice multiplied (" + lost + ")", lost > 25 && lost < 110);
        flies("dive");
    }

    private void rain() {
        heal();
        ground();
        cmd("pyundle boss skill rain");
        check("rain: fireballs fall", until(60, c -> has(c, e -> e.getType() == EntityTypes.DRAGON_FIREBALL)));
        context.takeScreenshot("dragon-rain");
        check("rain: breath stays on the ground", until(60, c -> has(c, e -> e.getType() == EntityTypes.AREA_EFFECT_CLOUD)));
        cmd("kill @e[type=area_effect_cloud]");
    }

    private void laser(int beams) {
        heal();
        ground();
        float before = health();
        double biggest = 0;
        float last = before;
        cmd("pyundle boss skill laser");
        for (int t = 0; t < 90; t++) {
            context.waitTicks(1);
            float now = health();
            biggest = Math.max(biggest, last - now);
            last = now;
            if (t == 20 || t == 50) {
                context.runOnClient(c -> c.getConnection().sendCommand("execute at @s run tp @s ~ ~ ~ facing entity @e[type=ender_dragon,limit=1]"));
                context.waitTicks(3);
                context.runOnClient(c -> { if (!c.gui.hud.isHidden()) c.gui.hud.toggle(); });
                context.takeScreenshot("dragon-laser" + beams + "-" + t);
                context.runOnClient(c -> { if (c.gui.hud.isHidden()) c.gui.hud.toggle(); });
            }
        }
        // 2.5 x 2.5 a tick of magic damage; the dragon's own touch or breath can add to it
        System.out.println("[VanillaBossCheck] laser x" + beams + ": lost " + (before - last) + ", biggest hit " + biggest);
        laserHits += biggest >= 5 ? 1 : 0;
        flies("laser x" + beams);
        cmd("kill @e[type=area_effect_cloud]");
    }

    /** The dragon moves again after a skill that holds it. */
    private void flies(String after) {
        double[] a = dragonAt();
        int hidden = 0;
        for (int t = 0; t < 60; t++) {
            context.waitTicks(1);
            hidden += context.computeOnClient(c -> dragon(c) == null) ? 1 : 0;
        }
        double[] b = dragonAt();
        double way = a == null || b == null ? -1 : Math.hypot(Math.hypot(a[0] - b[0], a[1] - b[1]), a[2] - b[2]);
        check(after + ": the dragon flies on (" + Math.round(way) + " blocks in 3 s)", way > 6);
        check(after + ": the client shows it all the time (" + hidden + " ticks hidden)", hidden == 0);
    }

    /** Where the server has it. */
    private double[] dragonAt() {
        String line = ask("data get entity @e[type=ender_dragon,limit=1] Pos");
        System.out.println("[VanillaBossCheck] server: " + line);
        var m = java.util.regex.Pattern.compile("\\[(-?[\\d.]+)d, (-?[\\d.]+)d, (-?[\\d.]+)d\\]").matcher(line);
        return m.find() ? new double[] {Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)), Double.parseDouble(m.group(3))} : null;
    }

    /** On open ground away from the pillars and the portal, looking at the middle. */
    private void ground() {
        cmd("spreadplayers 16 16 1 3 false @s");
        cmd("execute at @s run tp @s ~ ~ ~ 135 -25");
        context.waitTicks(10);
    }

    // ---- elytra repair ----

    private void elytra() {
        cmd("execute in minecraft:overworld run tp @s 100.5 -60 100.5 0 60");
        cmd("setblock 100 -60 101 minecraft:anvil");
        cmd("give @s minecraft:elytra[minecraft:damage=300] 1");
        cmd("pyundle give dragon_scale 3");
        cmd("xp add @s 30 levels");
        context.waitTicks(10);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(c -> c.player.containerMenu != c.player.inventoryMenu, 100);
        context.runOnClient(c -> {
            for (int i = 0; i < c.player.containerMenu.slots.size(); i++) {
                if (i > 2 && !c.player.containerMenu.getSlot(i).getItem().isEmpty()) {
                    c.gameMode.handleContainerInput(c.player.containerMenu.containerId, i, 0, ContainerInput.QUICK_MOVE, c.player);
                }
            }
        });
        context.waitTicks(20);
        int damage = context.computeOnClient(c -> c.player.containerMenu.getSlot(2).getItem().getDamageValue());
        String name = context.computeOnClient(c -> c.player.containerMenu.getSlot(2).getItem().toString());
        context.takeScreenshot("elytra-anvil");
        // a scale gives back a quarter of 432
        check("elytra: 3 scales repair 300 damage (" + name + ", damage " + damage + ")", name.contains("elytra") && damage == 0);
        context.runOnClient(c -> c.gameMode.handleContainerInput(c.player.containerMenu.containerId, 2, 0, ContainerInput.QUICK_MOVE, c.player));
        context.waitTicks(10);
        check("elytra: the scales are used up", context.computeOnClient(c -> c.player.containerMenu.getSlot(1).getItem().isEmpty()
            && c.player.containerMenu.getSlot(0).getItem().isEmpty()));
        context.setScreen(() -> null);
        context.runOnClient(c -> c.player.closeContainer());
        cmd("setblock 100 -60 101 minecraft:air");
        cmd("clear @s");
    }

    // ---- helpers ----

    private static Entity dragon(Minecraft c) {
        return find(c, EntityTypes.ENDER_DRAGON);
    }

    private static Entity find(Minecraft c, net.minecraft.world.entity.EntityType<?> type) {
        for (Entity e : c.level.entitiesForRendering()) {
            if (e.getType() == type) {
                return e;
            }
        }
        return null;
    }

    private static boolean has(Minecraft c, Predicate<Entity> which) {
        for (Entity e : c.level.entitiesForRendering()) {
            if (which.test(e)) {
                return true;
            }
        }
        return false;
    }

    private int crystals() {
        String line = ask("execute if entity @e[type=end_crystal]");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)").matcher(line);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private boolean until(int ticks, Predicate<Minecraft> what) {
        for (int t = 0; t < ticks; t++) {
            if (context.computeOnClient(what::test)) {
                return true;
            }
            context.waitTicks(1);
        }
        return false;
    }

    private void heal() {
        cmd("effect give @s minecraft:instant_health 1 20 true");
    }

    private float health() {
        return context.computeOnClient(c -> c.player.getHealth());
    }

    /** The server's answer to a command. */
    private String ask(String command) {
        context.runOnClient(c -> TestRecorder.clear());
        cmd(command);
        context.waitTicks(4);
        List<String> chat = context.computeOnClient(c -> TestRecorder.chat());
        return String.join(" / ", chat);
    }

    private void check(String what, boolean ok) {
        fails += ok ? 0 : 1;
        System.out.println("[VanillaBossCheck] " + (ok ? "PASS " : "FAIL ") + what);
    }

    private void cmd(String command) {
        context.runOnClient(c -> c.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
