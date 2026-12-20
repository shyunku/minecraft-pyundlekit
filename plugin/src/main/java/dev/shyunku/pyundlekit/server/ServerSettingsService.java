package dev.shyunku.pyundlekit.server;

import dev.shyunku.pyundlekit.PyundleKitPlugin;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.command.ConsoleCommandSender;

public final class ServerSettingsService {
    private static final PlainTextComponentSerializer PLAIN_TEXT = PlainTextComponentSerializer.plainText();
    private static final Path SERVER_PROPERTIES_PATH = Path.of("/data/server.properties");

    public static final List<String> BOOLEAN_KEYS = List.of(
        "keepInventory",
        "pvp",
        "doMobSpawning",
        "mobGriefing",
        "doDaylightCycle",
        "doWeatherCycle",
        "doFireTick",
        "tntExplodes",
        "naturalRegeneration",
        "showCoordinates",
        "doImmediateRespawn",
        "showDeathMessages",
        "doMobLoot",
        "doTileDrops",
        "fallDamage",
        "fireDamage",
        "drowningDamage",
        "disableRaids",
        "sendCommandFeedback",
        "freezeDamage"
    );

    public static final List<String> INTEGER_KEYS = List.of(
        "randomTickSpeed",
        "spawnRadius"
    );

    private final PyundleKitPlugin plugin;

    public ServerSettingsService(PyundleKitPlugin plugin) {
        this.plugin = plugin;
    }

    public ServerStateSnapshot snapshot() {
        World world = primaryWorld();
        Map<String, Boolean> booleanGamerules = new LinkedHashMap<>();
        Map<String, Integer> integerGamerules = new LinkedHashMap<>();

        for (String key : BOOLEAN_KEYS) {
            booleanGamerules.put(key, readBooleanRule(world, key));
        }

        for (String key : INTEGER_KEYS) {
            integerGamerules.put(key, readIntegerRule(world, key));
        }

        return new ServerStateSnapshot(
            world.getDifficulty().name().toLowerCase(Locale.ROOT),
            booleanGamerules,
            integerGamerules
        );
    }

    public boolean applyBooleanSetting(String key, boolean value) {
        if ("pvp".equals(key)) {
            return applyPvp(value);
        }

        if ("showCoordinates".equals(key)) {
            return false;
        }

        GameRule<Boolean> rule = resolveBooleanRule(key);
        if (rule == null) {
            return false;
        }

        EmptyServerPause pause = plugin.getEmptyServerPause();
        boolean changed = false;
        for (World world : Bukkit.getWorlds()) {
            if (dev.shyunku.pyundlekit.boss.ArenaWorld.is(world)) {
                // the boss arena keeps its own rules (#36)
                continue;
            }
            if (pause != null && EmptyServerPause.covers(rule) && pause.isPaused(world)) {
                // nobody online: the rule is held off; change what it goes back to on the next join
                Boolean remembered = pause.remembered(world, rule);
                if (remembered == null || remembered != value) {
                    pause.remember(world, rule, value);
                    changed = true;
                }
                continue;
            }
            Boolean current = world.getGameRuleValue(rule);
            if (current != null && current == value) {
                continue;
            }

            world.setGameRule(rule, value);
            changed = true;
        }
        return changed;
    }

    public boolean applyIntegerSetting(String key, int value) {
        GameRule<Integer> rule = resolveIntegerRule(key);
        if (rule == null) {
            return false;
        }

        boolean changed = false;
        for (World world : Bukkit.getWorlds()) {
            if (dev.shyunku.pyundlekit.boss.ArenaWorld.is(world)) {
                continue;
            }
            Integer current = world.getGameRuleValue(rule);
            if (current != null && current == value) {
                continue;
            }

            world.setGameRule(rule, value);
            changed = true;
        }
        return changed;
    }

    public boolean applyDifficulty(String value) {
        Difficulty difficulty;
        try {
            difficulty = Difficulty.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return false;
        }

        boolean changed = false;
        for (World world : Bukkit.getWorlds()) {
            if (world.getDifficulty() == difficulty) {
                continue;
            }

            world.setDifficulty(difficulty);
            changed = true;
        }

        boolean persisted = persistServerProperty("difficulty", value.toLowerCase(Locale.ROOT));
        return changed || persisted;
    }

    public void broadcastSystemNotice(String message) {
        Component prefix = Component.text("[시스템]", NamedTextColor.RED, TextDecoration.BOLD);
        Component content = Component.text(" " + message, NamedTextColor.WHITE);
        Component broadcast = Component.empty().append(prefix).append(content);

        Bukkit.broadcast(broadcast);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                plugin.getBackendApiClient().notifyNoticeBroadcast(message);
            } catch (Exception exception) {
                plugin.getLogger().warning("Failed to notify notice broadcast: " + exception.getMessage());
            }
        });
    }

    private boolean readBooleanRule(World world, String key) {
        if ("pvp".equals(key)) {
            return world.getPVP();
        }

        if ("showCoordinates".equals(key)) {
            return false;
        }

        GameRule<Boolean> rule = resolveBooleanRule(key);
        if (rule == null) {
            return false;
        }

        EmptyServerPause pause = plugin.getEmptyServerPause();
        if (pause != null && EmptyServerPause.covers(rule) && pause.isPaused(world)) {
            Boolean remembered = pause.remembered(world, rule);
            return remembered != null && remembered;
        }
        Boolean value = world.getGameRuleValue(rule);
        return value != null && value;
    }

    private int readIntegerRule(World world, String key) {
        GameRule<Integer> rule = resolveIntegerRule(key);
        if (rule == null) {
            return 0;
        }

        Integer value = world.getGameRuleValue(rule);
        return value == null ? 0 : value;
    }

    private World primaryWorld() {
        return Bukkit.getWorlds().getFirst();
    }

    private boolean applyPvp(boolean value) {
        boolean changed = false;
        for (World world : Bukkit.getWorlds()) {
            if (world.getPVP() == value) {
                continue;
            }

            world.setPVP(value);
            changed = true;
        }
        return changed;
    }

    private GameRule<Boolean> resolveBooleanRule(String key) {
        return switch (key) {
            case "keepInventory" -> GameRule.KEEP_INVENTORY;
            case "doMobSpawning" -> GameRule.DO_MOB_SPAWNING;
            case "mobGriefing" -> GameRule.MOB_GRIEFING;
            case "doDaylightCycle" -> GameRule.DO_DAYLIGHT_CYCLE;
            case "doWeatherCycle" -> GameRule.DO_WEATHER_CYCLE;
            case "doFireTick" -> GameRule.DO_FIRE_TICK;
            case "tntExplodes" -> GameRule.TNT_EXPLODES;
            case "naturalRegeneration" -> GameRule.NATURAL_REGENERATION;
            case "doImmediateRespawn" -> GameRule.DO_IMMEDIATE_RESPAWN;
            case "showDeathMessages" -> GameRule.SHOW_DEATH_MESSAGES;
            case "doMobLoot" -> GameRule.DO_MOB_LOOT;
            case "doTileDrops" -> GameRule.DO_TILE_DROPS;
            case "fallDamage" -> GameRule.FALL_DAMAGE;
            case "fireDamage" -> GameRule.FIRE_DAMAGE;
            case "drowningDamage" -> GameRule.DROWNING_DAMAGE;
            case "disableRaids" -> GameRule.DISABLE_RAIDS;
            case "sendCommandFeedback" -> GameRule.SEND_COMMAND_FEEDBACK;
            case "freezeDamage" -> GameRule.FREEZE_DAMAGE;
            default -> null;
        };
    }

    private GameRule<Integer> resolveIntegerRule(String key) {
        return switch (key) {
            case "randomTickSpeed" -> GameRule.RANDOM_TICK_SPEED;
            case "spawnRadius" -> GameRule.SPAWN_RADIUS;
            default -> null;
        };
    }

    public void announceGameruleChange(String key, String value) {
        Component prefix = Component.text("[시스템]", NamedTextColor.RED, TextDecoration.BOLD);
        Component message = Component.empty()
            .append(prefix)
            .append(Component.text(" ", NamedTextColor.WHITE))
            .append(Component.text(key, NamedTextColor.GOLD))
            .append(Component.text("가 ", NamedTextColor.WHITE))
            .append(Component.text(value, NamedTextColor.AQUA))
            .append(Component.text(resolveDirectionalParticle(value) + " 변경되었습니다.", NamedTextColor.WHITE));
        Bukkit.broadcast(message);
    }

    public void announceDifficultyChange(String value) {
        Component prefix = Component.text("[시스템]", NamedTextColor.RED, TextDecoration.BOLD);
        Component message = Component.empty()
            .append(prefix)
            .append(Component.text(" ", NamedTextColor.WHITE))
            .append(Component.text("난이도", NamedTextColor.GOLD))
            .append(Component.text("가 ", NamedTextColor.WHITE))
            .append(Component.text(value, NamedTextColor.AQUA))
            .append(Component.text(resolveDirectionalParticle(value) + " 변경되었습니다.", NamedTextColor.WHITE));
        Bukkit.broadcast(message);
    }

    private boolean persistServerProperty(String key, String value) {
        Properties properties = new Properties();
        try (InputStream inputStream = Files.newInputStream(SERVER_PROPERTIES_PATH)) {
            properties.load(inputStream);
        } catch (IOException exception) {
            plugin.getLogger().warning("Failed to read server.properties: " + exception.getMessage());
            return false;
        }

        String previousValue = properties.getProperty(key);
        if (Objects.equals(previousValue, value)) {
            return false;
        }

        properties.setProperty(key, value);
        try (OutputStream outputStream = Files.newOutputStream(SERVER_PROPERTIES_PATH)) {
            properties.store(outputStream, "Minecraft server properties");
            return true;
        } catch (IOException exception) {
            plugin.getLogger().warning("Failed to write server.properties: " + exception.getMessage());
            return false;
        }
    }

    public CommandExecutionResult executeConsoleCommand(String rawCommand) {
        String command = rawCommand == null ? "" : rawCommand.trim();
        if (command.isBlank()) {
            return new CommandExecutionResult(false, "명령어가 비어 있습니다.");
        }

        if (command.startsWith("/")) {
            command = command.substring(1).trim();
        }

        if (command.isBlank()) {
            return new CommandExecutionResult(false, "명령어가 비어 있습니다.");
        }

        try {
            FeedbackCapturingConsoleSender sender = createFeedbackCapturingConsoleSender(Bukkit.getConsoleSender());
            boolean success = Bukkit.dispatchCommand(sender.proxy(), command);
            String feedback = sender.feedbackMessage();
            boolean failedByFeedback = indicatesFailureFeedback(feedback);

            return new CommandExecutionResult(
                success && !failedByFeedback,
                success && !failedByFeedback
                    ? "명령어를 실행했습니다."
                    : humanizeCommandFailure(feedback)
            );
        } catch (Exception exception) {
            return new CommandExecutionResult(
                false,
                exception.getMessage() == null ? "명령어 실행 중 오류가 발생했습니다." : exception.getMessage()
            );
        }
    }

    private String resolveDirectionalParticle(String value) {
        if (value == null || value.isBlank()) {
            return "으로";
        }

        int lastCodePoint = value.codePointBefore(value.length());
        if (lastCodePoint < 128) {
            return "으로";
        }

        if (lastCodePoint < 0xAC00 || lastCodePoint > 0xD7A3) {
            return "으로";
        }

        int jong = (lastCodePoint - 0xAC00) % 28;
        if (jong == 0 || jong == 8) {
            return "로";
        }

        return "으로";
    }

    private FeedbackCapturingConsoleSender createFeedbackCapturingConsoleSender(ConsoleCommandSender delegate) {
        List<String> feedbackLines = new ArrayList<>();
        ConsoleCommandSender proxy = (ConsoleCommandSender) Proxy.newProxyInstance(
            ConsoleCommandSender.class.getClassLoader(),
            new Class<?>[]{ConsoleCommandSender.class},
            (instance, method, args) -> {
                if (method.getDeclaringClass() == Object.class) {
                    return switch (method.getName()) {
                        case "toString" -> "FeedbackCapturingConsoleSender";
                        case "hashCode" -> System.identityHashCode(instance);
                        case "equals" -> instance == args[0];
                        default -> method.invoke(delegate, args);
                    };
                }

                if (isFeedbackMethod(method.getName())) {
                    captureFeedback(feedbackLines, args);
                    return null;
                }

                try {
                    return method.invoke(delegate, args);
                } catch (InvocationTargetException exception) {
                    throw exception.getTargetException();
                }
            }
        );

        return new FeedbackCapturingConsoleSender(proxy, feedbackLines);
    }

    private boolean isFeedbackMethod(String methodName) {
        return Objects.equals(methodName, "sendMessage")
            || Objects.equals(methodName, "sendRichMessage")
            || Objects.equals(methodName, "sendPlainMessage")
            || Objects.equals(methodName, "sendActionBar");
    }

    private void captureFeedback(List<String> feedbackLines, Object[] args) {
        if (args == null) {
            return;
        }

        for (Object argument : args) {
            String extracted = extractFeedbackText(argument);
            if (extracted == null || extracted.isBlank()) {
                continue;
            }

            for (String line : extracted.split("\\R+")) {
                String normalized = ChatColor.stripColor(line).trim();
                if (!normalized.isBlank()) {
                    feedbackLines.add(normalized);
                }
            }
        }
    }

    private String extractFeedbackText(Object argument) {
        if (argument == null || argument instanceof UUID || argument instanceof Boolean || argument instanceof Number) {
            return null;
        }

        if (argument instanceof String value) {
            return value;
        }

        if (argument instanceof String[] values) {
            return String.join("\n", values);
        }

        if (argument instanceof Component component) {
            return PLAIN_TEXT.serialize(component);
        }

        if (argument instanceof Component[] components) {
            return String.join(
                "\n",
                java.util.Arrays.stream(components)
                    .map(PLAIN_TEXT::serialize)
                    .toList()
            );
        }

        return null;
    }

    private boolean indicatesFailureFeedback(String feedback) {
        if (feedback == null || feedback.isBlank()) {
            return false;
        }

        String normalized = feedback.toLowerCase(Locale.ROOT);
        return normalized.startsWith("usage:")
            || normalized.startsWith("unknown or incomplete command")
            || normalized.startsWith("unknown command")
            || normalized.startsWith("no player was found")
            || normalized.startsWith("no entity was found")
            || normalized.contains("incorrect argument")
            || normalized.contains("cannot parse")
            || normalized.contains("expected ")
            || normalized.contains("must be at least")
            || normalized.contains("must not be more than")
            || normalized.contains("out of range");
    }

    private String humanizeCommandFailure(String feedback) {
        if (feedback == null || feedback.isBlank()) {
            return "명령 실행에 실패했습니다.";
        }

        String normalized = ChatColor.stripColor(feedback).trim();
        String lower = normalized.toLowerCase(Locale.ROOT);

        if (lower.startsWith("usage:")) {
            return "인자가 잘못되었습니다. 사용법: " + normalized.substring("Usage:".length()).trim();
        }

        if (lower.startsWith("unknown or incomplete command")) {
            return "인자가 잘못되었거나 부족합니다.";
        }

        if (lower.startsWith("unknown command")) {
            return "알 수 없는 명령어입니다.";
        }

        if (lower.startsWith("no player was found") || lower.startsWith("no entity was found")) {
            return "대상 플레이어나 엔티티를 찾을 수 없습니다.";
        }

        if (lower.contains("incorrect argument") || lower.contains("cannot parse") || lower.contains("expected ")) {
            return "인자가 잘못되었습니다.";
        }

        if (lower.contains("must be at least") || lower.contains("must not be more than") || lower.contains("out of range")) {
            return "인자 값 범위가 잘못되었습니다.";
        }

        if (lower.contains("already set") || lower.contains("nothing changed")) {
            return "이미 같은 값으로 설정되어 있습니다.";
        }

        return normalized;
    }

    private record FeedbackCapturingConsoleSender(ConsoleCommandSender proxy, List<String> feedbackLines) {
        private String feedbackMessage() {
            if (feedbackLines.isEmpty()) {
                return "";
            }

            return feedbackLines.stream()
                .filter(line -> !line.isBlank())
                .distinct()
                .findFirst()
                .orElse("");
        }
    }

    public record CommandExecutionResult(boolean success, String message) {
    }
}
