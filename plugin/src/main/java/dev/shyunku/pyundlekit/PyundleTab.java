package dev.shyunku.pyundlekit;

import dev.shyunku.pyundlekit.boss.BossKind;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Tab completion for /pyundle: sub-commands, ids, skill names, player names and number examples. */
final class PyundleTab {

    /** Gravekeeper and Ember Lord skill names (the command picks the ones the boss in the fight knows). */
    private static final List<String> SKILLS = List.of("slam", "guard", "undead", "roar", "lantern", "touch",
        "fireball", "gaze", "throw", "pillar", "nova", "leap", "core", "wave", "scythe", "clones", "dash", "grid", "harvest");

    private final Supplier<Collection<String>> foods;
    private final Supplier<Collection<String>> items;

    PyundleTab(Supplier<Collection<String>> foods, Supplier<Collection<String>> items) {
        this.foods = foods;
        this.items = items;
    }

    List<String> complete(String[] a) {
        int n = a.length;
        String last = n == 0 ? "" : a[n - 1];
        if (n <= 1) {
            return filter(List.of("give", "recipes", "boss", "gun", "ore", "food", "thirst", "relief", "name", "title", "event", "reload"), last);
        }
        String top = a[0].toLowerCase(Locale.ROOT);
        String sub = a[1].toLowerCase(Locale.ROOT);
        List<String> options = switch (top) {
            case "give" -> n == 2 ? new ArrayList<>(items.get()) : n == 3 ? List.of("1", "16", "64") : n == 4 ? players() : List.of();
            case "boss" -> boss(n, sub, a);
            case "gun" -> n == 2 ? List.of("give", "info", "trace")
                : sub.equals("give") ? (n == 3 ? List.of("pistol", "pistol_part", "pistol_cylinder", "bullet", "all")
                    : n == 4 ? List.of("1", "16", "64") : n == 5 ? players() : List.of())
                : sub.equals("info") && n == 3 ? players()
                : sub.equals("trace") && n == 3 ? worlds() : List.of();
            case "ore" -> n == 2 ? List.of("give", "place", "mark", "unmark", "rescan", "count", "selftest")
                : sub.equals("give") ? (n == 3 ? with(OreItems.defs().keySet(), "all")
                    : n == 4 ? List.of("1", "16", "64") : n == 5 ? players() : List.of())
                : sub.equals("place") && n == 3 ? List.of("adamantite_ore", "astrite_block", "adamantite_block", "meteor_block")
                : sub.equals("count") && n == 3 ? List.of("4", "8", "16") : List.of();
            case "food" -> n == 2 ? List.of("give", "selftest")
                : sub.equals("give") ? (n == 3 ? with(foods.get(), "cooking_pot", "boiled_water", "all")
                    : n == 4 ? List.of("1", "16", "64") : n == 5 ? players() : List.of())
                : List.of();
            case "thirst" -> n == 2 ? players() : n == 3 ? List.of("0", "10", "20") : List.of();
            case "relief" -> n == 2 ? players() : n == 3 ? List.of("60", "300", "600") : List.of();
            case "name" -> n == 2 ? players() : n == 3 ? List.of("reset") : List.of();
            case "title" -> n == 2 ? players()
                : n == 3 ? with(dev.shyunku.pyundlekit.achievement.TitleDefs.all().stream().map(t -> t.id()).toList(), "none") : List.of();
            case "event" -> n == 2 ? List.of("status", "json", "bloodmoon", "meteor")
                : sub.equals("bloodmoon") ? (n == 3 ? List.of("start", "stop", "chance") : n == 4 && a[2].equalsIgnoreCase("chance") ? List.of("4", "50", "100") : List.of())
                : sub.equals("meteor") ? (n == 3 ? List.of("now", "list", "age") : n == 4 && a[2].equalsIgnoreCase("now") ? players() : List.of()) : List.of();
            default -> List.of();
        };
        return filter(options, last);
    }

    private static List<String> boss(int n, String sub, String[] a) {
        if (n == 2) {
            return List.of("enter", "close", "arenas", "summon", "seal", "info", "health", "skill", "reset", "kit", "reload", "elite");
        }
        return switch (sub) {
            case "enter" -> n == 3 ? kinds() : n == 4 ? players() : List.of();
            case "summon" -> n == 3 ? kinds() : n == 4 ? List.of("1", "2", "4") : List.of();
            case "seal" -> n == 3 ? kinds() : n == 4 ? List.of("1", "4", "16") : n == 5 ? players() : List.of();
            case "health" -> n == 3 ? List.of("100", "70", "50", "25", "10", "1", "0") : List.of();
            case "skill" -> n == 3 ? SKILLS : List.of();
            case "kit" -> n == 3 ? players() : List.of();
            case "elite" -> n == 3 ? dev.shyunku.pyundlekit.boss.EliteMobs.kinds() : List.of();
            default -> List.of();
        };
    }

    private static List<String> kinds() {
        return BossKind.ALL.stream().map(BossKind::id).toList();
    }

    private static List<String> players() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    private static List<String> worlds() {
        return Bukkit.getWorlds().stream().map(w -> w.getName()).toList();
    }

    private static List<String> with(Collection<String> ids, String... extra) {
        List<String> out = new ArrayList<>(ids);
        out.addAll(List.of(extra));
        return out;
    }

    private static List<String> filter(Collection<String> options, String typed) {
        String t = typed.toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(t)).sorted().toList();
    }
}
