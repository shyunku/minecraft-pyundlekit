package dev.shyunku.pyundlekit;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;

/**
 * /pyundle as a Brigadier tree, so the chat shows argument names (&lt;boss&gt; &lt;player&gt; ...) above the input.
 * Every node runs the same old handler with the typed words; suggestions come from {@link PyundleTab}.
 */
final class PyundleBrigadier {

    /** Each line is one path; &lt;name&gt; is a word argument, &lt;name...&gt; takes the rest of the line. */
    private static final List<String> PATHS = List.of(
        "give <item> <amount> <player>",
        "recipes",
        "boss enter <boss> <leader>",
        "boss close", "boss arenas", "boss info", "boss reset", "boss reload",
        "boss summon <boss> <players> <x> <y> <z> <world>",
        "boss seal <boss> <amount> <player>",
        "boss health <percent>",
        "boss skill <skill>",
        "boss kit <player>",
        "boss elite <kind>",
        "gun give <item> <amount> <player>",
        "gun info <player>",
        "gun trace <world> <x> <y> <z> <yaw> <pitch>",
        "ore give <item> <amount> <player>",
        "ore place <block>",
        "ore mark", "ore unmark", "ore rescan", "ore selftest",
        "ore count <chunks> <chunkX> <chunkZ>",
        "food give <item> <amount> <player>",
        "food selftest",
        "thirst <player> <thirst>",
        "relief <player> <seconds>",
        "name <player> <display...>",
        "title <player> <title>",
        "event status", "event json",
        "event bloodmoon start", "event bloodmoon stop", "event bloodmoon chance <percent>",
        "event meteor now <target> <z>", "event meteor list", "event meteor age <id> <seconds>",
        "reload");

    private PyundleBrigadier() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> tree(String permission, PyundleTab tab,
                                                          BiFunction<CommandSourceStack, String[], Boolean> run,
                                                          List<String> testPaths) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("pyundle")
            .requires(src -> src.getSender().hasPermission(permission));
        Node top = new Node(root);
        List<String> paths = new java.util.ArrayList<>(PATHS);
        paths.addAll(testPaths);
        for (String path : paths) {
            Node at = top;
            for (String word : path.split(" ")) {
                at = at.child(word, tab);
            }
        }
        top.build(run);
        return root;
    }

    private static String[] words(CommandContext<CommandSourceStack> ctx) {
        String in = ctx.getInput().trim();
        String[] all = in.split(" +");
        return Arrays.copyOfRange(all, 1, all.length);
    }

    /** A builder plus its children, so the same literal from two paths becomes one node. */
    private static final class Node {
        final ArgumentBuilder<CommandSourceStack, ?> builder;
        final java.util.LinkedHashMap<String, Node> children = new java.util.LinkedHashMap<>();

        Node(ArgumentBuilder<CommandSourceStack, ?> builder) {
            this.builder = builder;
        }

        Node child(String word, PyundleTab tab) {
            return children.computeIfAbsent(word, w -> {
                if (!w.startsWith("<")) {
                    return new Node(Commands.literal(w));
                }
                boolean rest = w.endsWith("...>");
                String name = w.substring(1, w.length() - (rest ? 4 : 1));
                SuggestionProvider<CommandSourceStack> suggest = (ctx, b) -> {
                    String typed = b.getInput().substring(0, b.getStart()) + b.getRemaining();
                    String[] all = typed.replaceFirst("^/", "").split(" ", -1);
                    for (String s : tab.complete(Arrays.copyOfRange(all, 1, all.length))) {
                        b.suggest(s);
                    }
                    return b.buildFuture();
                };
                return new Node(Commands.argument(name, rest ? StringArgumentType.greedyString() : StringArgumentType.word())
                    .suggests(suggest));
            });
        }

        void build(BiFunction<CommandSourceStack, String[], Boolean> run) {
            builder.executes(ctx -> {
                run.apply(ctx.getSource(), words(ctx));
                return 1;
            });
            for (Node c : children.values()) {
                c.build(run);
                builder.then(c.builder);
            }
        }
    }
}
