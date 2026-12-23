package dev.shyunku.pyundlekit.boss;

import java.util.List;
import java.util.function.Function;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

/**
 * The new bosses (#36): their model, sounds, where they may be summoned and how they fight. Numbers follow
 * docs/tasks/0036.md (3.2-3.6, "보스 에셋 확정").
 *
 * @param id         boss id, also the BetterModel model name
 * @param label      shown name
 * @param sound      prefix of its sounds (boss.&lt;sound&gt;_idle ...)
 * @param footSpeed  ground speed that matches its walk animation, blocks/s
 * @param moveSpeed  ground speed it really walks at, blocks/s (the walk animation is sped up to match)
 * @param sealLook   vanilla item model the summon seal borrows until the client mod has its own
 * @param place      null when a seal may be used at this spot, else the reason it may not
 * @param brain      makes the fight's pattern logic
 */
public record BossKind(String id, String label, String sound, double footSpeed, double moveSpeed, BossBar.Color color,
        String sealLook, Function<Location, String> place, Function<BossFight, BossBrain> brain) {

    // Lambdas, not GravekeeperBrain::new: a constructor reference links the brain (and BetterModel's classes) as soon as
    // this class is read, which crashed servers without BetterModel on "/pyundle give" suggestions.
    public static final BossKind GRAVEKEEPER = new BossKind("gravekeeper", "센티넬", "gk", 0.39, 1.2, BossBar.Color.BLUE,
        "minecraft:echo_shard", BossKind::gravekeeperPlace, fight -> new GravekeeperBrain(fight));
    public static final BossKind EMBER_LORD = new BossKind("ember_lord", "네더 타이탄", "el", 0.26, 0.9, BossBar.Color.RED,
        "minecraft:magma_cream", BossKind::emberPlace,
        fight -> new EmberLordBrain(fight));
    public static final BossKind VOID_HUNTER = new BossKind("void_hunter", "엔더 리퍼", "vh", 3.54, 3.54, BossBar.Color.PURPLE,
        "minecraft:ender_eye", BossKind::voidPlace,
        fight -> new VoidHunterBrain(fight));

    public static final List<BossKind> ALL = List.of(GRAVEKEEPER, EMBER_LORD, VOID_HUNTER);

    public static BossKind of(String id) {
        for (BossKind kind : ALL) {
            if (kind.id.equalsIgnoreCase(id)) {
                return kind;
            }
        }
        return null;
    }

    /** Width of the model's hit box, blocks (the real husk is much smaller). */
    public double hitWidth() {
        return switch (id) {
            case "ember_lord" -> 3.8;
            case "void_hunter" -> 1.5;
            default -> 1.4;
        };
    }

    /** Height of the model's hit box, blocks. */
    public double hitHeight() {
        return switch (id) {
            case "ember_lord" -> 4.81;
            case "void_hunter" -> 4.0;
            default -> 3.63;
        };
    }

    /** The place's name: the loading screen shows it in place of the boss's (owner 2026-12-23). */
    public String arenaName() {
        return switch (id) {
            case "gravekeeper" -> "침묵의 안식처";
            case "ember_lord" -> "마그마 심연";
            case "void_hunter" -> "차원의 틈";
            default -> label;
        };
    }

    /** The label with the subject particle (이/가). */
    public String subject() {
        return label + (batchim() ? "이" : "가");
    }

    /** The label with the object particle (을/를). */
    public String object() {
        return label + (batchim() ? "을" : "를");
    }

    private boolean batchim() {
        char last = label.charAt(label.length() - 1);
        return last >= 0xAC00 && last <= 0xD7A3 && (last - 0xAC00) % 28 != 0;
    }

    public String sealId() {
        return id + "_seal";
    }

    /** Overworld surface at night, under open sky. */
    private static String gravekeeperPlace(Location at) {
        World world = at.getWorld();
        if (world.getEnvironment() != World.Environment.NORMAL) {
            return "센티넬은 오버월드에서만 부를 수 있습니다.";
        }
        long time = world.getTime() % 24000;
        if (time < 13000 || time >= 23000) {
            return "센티넬은 밤에만 부를 수 있습니다.";
        }
        if (world.getHighestBlockYAt(at) >= at.getBlockY()) {
            return "하늘이 보이는 곳에서만 부를 수 있습니다.";
        }
        return null;
    }

    /** Nether, Y 32-110. */
    private static String emberPlace(Location at) {
        if (at.getWorld().getEnvironment() != World.Environment.NETHER) {
            return "네더 타이탄은 네더에서만 부를 수 있습니다.";
        }
        if (at.getBlockY() < 32 || at.getBlockY() > 110) {
            return "네더 타이탄은 Y 32~110에서만 부를 수 있습니다.";
        }
        return null;
    }

    /** The End's outer islands, after the dragon has been killed once. */
    private static String voidPlace(Location at) {
        World world = at.getWorld();
        if (world.getEnvironment() != World.Environment.THE_END) {
            return "엔더 리퍼는 엔드에서만 부를 수 있습니다.";
        }
        if (Math.hypot(at.getX(), at.getZ()) < 1000) {
            return "엔더 리퍼는 엔드 바깥 섬에서만 부를 수 있습니다.";
        }
        if (world.getEnderDragonBattle() != null && !world.getEnderDragonBattle().hasBeenPreviouslyKilled()) {
            return "엔더 드래곤을 한 번 잡은 뒤에 부를 수 있습니다.";
        }
        return null;
    }

    /** Item the seal is made of (stand-in look, real art comes with the client mod). */
    public Material sealBase() {
        return Material.NETHERITE_SCRAP;
    }

    /** The boss's own colour (death rays, the loading screen): teal, ember orange, void purple. */
    public int mood() {
        return switch (id) {
            case "ember_lord" -> 0xFF7A1A;
            case "void_hunter" -> 0xB04CFF;
            default -> 0x5FE3E0;
        };
    }
}
