package dev.shyunku.pyundlekit.server;

import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Stops the day and weather cycles while nobody is online (#55), so in-game days (blood moon, meteors, the
 * elite mob start) only pass while people play. Vanilla pause-when-empty is not used: it stops every tick,
 * plugin tasks included.
 *
 * <p>Before turning a rule off, the world remembers its value in its PDC and is marked as paused; the first join
 * puts the remembered values back. Admin changes to these two rules while paused go to the remembered value
 * ({@link #isPaused}, {@link #remember}), and the plugin restores the worlds when it is disabled.
 */
public final class EmptyServerPause implements Listener {
    /** The two rules we pause. */
    private static final List<GameRule<Boolean>> RULES = List.of(GameRule.DO_DAYLIGHT_CYCLE, GameRule.DO_WEATHER_CYCLE);

    private final Plugin plugin;
    private final boolean enabled;
    private final NamespacedKey pausedKey;

    public EmptyServerPause(Plugin plugin, boolean enabled) {
        this.plugin = plugin;
        this.enabled = enabled;
        this.pausedKey = new NamespacedKey(plugin, "empty_paused");
    }

    /** Pauses now if nobody is online, or restores worlds left paused while people are on (plugin reload). */
    public void start() {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (enabled && Bukkit.getOnlinePlayers().isEmpty()) {
                pauseAll();
            } else {
                resumeAll();
            }
        });
    }

    /** Puts the remembered values back so the saved worlds stay normal without the plugin. */
    public void stop() {
        resumeAll();
    }

    public static boolean covers(GameRule<Boolean> rule) {
        return RULES.contains(rule);
    }

    public boolean isPaused(World world) {
        return world.getPersistentDataContainer().has(pausedKey, PersistentDataType.BYTE);
    }

    /** The value the rule goes back to on the next join. */
    public Boolean remembered(World world, GameRule<Boolean> rule) {
        Byte value = world.getPersistentDataContainer().get(savedKey(rule), PersistentDataType.BYTE);
        return value == null ? null : value != 0;
    }

    public void remember(World world, GameRule<Boolean> rule, boolean value) {
        world.getPersistentDataContainer().set(savedKey(rule), PersistentDataType.BYTE, (byte) (value ? 1 : 0));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        resumeAll();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        // the leaving player still counts as online during the event
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (enabled && Bukkit.getOnlinePlayers().isEmpty()) {
                pauseAll();
            }
        });
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        if (enabled && Bukkit.getOnlinePlayers().isEmpty()) {
            pause(event.getWorld());
        }
    }

    private void pauseAll() {
        Bukkit.getWorlds().forEach(this::pause);
    }

    private void resumeAll() {
        Bukkit.getWorlds().forEach(this::resume);
    }

    private void pause(World world) {
        if (isPaused(world)) {
            return;
        }
        for (GameRule<Boolean> rule : RULES) {
            Boolean value = world.getGameRuleValue(rule);
            remember(world, rule, value == null || value);
            world.setGameRule(rule, false);
        }
        world.getPersistentDataContainer().set(pausedKey, PersistentDataType.BYTE, (byte) 1);
    }

    private void resume(World world) {
        if (!isPaused(world)) {
            return;
        }
        PersistentDataContainer data = world.getPersistentDataContainer();
        for (GameRule<Boolean> rule : RULES) {
            Boolean value = remembered(world, rule);
            if (value != null) {
                world.setGameRule(rule, value);
            }
            data.remove(savedKey(rule));
        }
        data.remove(pausedKey);
    }

    private NamespacedKey savedKey(GameRule<Boolean> rule) {
        return new NamespacedKey(plugin, "empty_saved_" + (rule == GameRule.DO_DAYLIGHT_CYCLE ? "daylight" : "weather"));
    }
}
