package dev.shyunku.pyundlekit.event;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.PyundleKitPlugin;
import dev.shyunku.pyundlekit.achievement.AchievementService;
import dev.shyunku.pyundlekit.achievement.PlacedBlocks;
import dev.shyunku.pyundlekit.menu.MenuChannel;
import dev.shyunku.pyundlekit.ore.OreBlocks;
import java.io.File;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/** Server events (#39): meteors and blood moons. Runs both once a second and tells the client mod what to draw. */
public final class EventService implements Listener {
    private final PyundleKitPlugin plugin;
    private final AchievementService activity;
    private final EventSettings settings;
    private final EventState state;
    private final BloodMoon bloodMoon;
    private final Meteors meteors;
    /** Players whose client has been told the current state since it said hello. */
    private final Set<UUID> synced = new HashSet<>();
    private int seconds;

    /** activity and placed may be null (achievements off): then nobody counts as away and no block as placed. */
    public EventService(PyundleKitPlugin plugin, OreBlocks blocks, AchievementService activity, PlacedBlocks placed) {
        this.plugin = plugin;
        this.activity = activity;
        this.settings = EventSettings.load(plugin.getConfig());
        this.state = new EventState(new File(plugin.getDataFolder(), "events.yml"), plugin.getLogger(), settings.bloodBase());
        this.bloodMoon = new BloodMoon(plugin, this, settings, state);
        this.meteors = new Meteors(plugin, this, settings, state, blocks, placed);
    }

    public void enable() {
        state.load();
        var pm = Bukkit.getPluginManager();
        pm.registerEvents(this, plugin);
        pm.registerEvents(bloodMoon, plugin);
        pm.registerEvents(meteors, plugin);
        meteors.enable();
        bloodMoon.enable();
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, meteors::effects, 20L, 4L);
    }

    public void disable() {
        meteors.disable();
        bloodMoon.disable();
        state.save();
    }

    World world() {
        return Bukkit.getWorlds().get(0);
    }

    EventLog log() {
        return plugin.getEventLog();
    }

    /** How many times more often a natural spawn becomes an elite here now. */
    public double eliteFactor(World world) {
        return bloodMoon.eliteFactor(world);
    }

    /** Whether a blood moon is up in this world now. */
    public boolean bloodMoonIn(World world) {
        return bloodMoon.active(world);
    }

    /** Survival players who did something lately; only they count for events. */
    List<Player> awake() {
        List<Player> list = new ArrayList<>();
        Instant since = Instant.now().minus(Duration.ofMinutes(settings.afkMinutes()));
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE) {
                continue;
            }
            Instant last = activity == null ? null : activity.getLastActivity(p);
            if (last == null || last.isAfter(since)) {
                list.add(p);
            }
        }
        return list;
    }

    private void second() {
        if (Bukkit.getOnlinePlayers().isEmpty()) {
            return;
        }
        state.clock += 20;
        seconds++;
        meteors.second();
        bloodMoon.second();
        MenuChannel channel = plugin.getMenuChannel();
        if (channel == null) {
            return;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (channel.hasMod(p) && (synced.add(p.getUniqueId()) || state.bloodActive && seconds % 5 == 0)) {
                sendBlood(p);
            }
        }
        if (seconds % 60 == 0) {
            state.save();
        }
    }

    void send(Player p, JsonObject message) {
        MenuChannel channel = plugin.getMenuChannel();
        if (channel != null && channel.hasMod(p)) {
            channel.sendRaw(p, message);
        }
    }

    void syncBlood() {
        Bukkit.getOnlinePlayers().forEach(this::sendBlood);
    }

    /** on, how long it has been up and how long is left (ticks). */
    private void sendBlood(Player p) {
        JsonObject m = new JsonObject();
        long time = EventRules.timeOfDay(world().getFullTime());
        m.addProperty("t", "event");
        m.addProperty("a", "blood");
        m.addProperty("on", state.bloodActive);
        m.addProperty("age", Math.max(0, time - EventRules.NIGHT_START));
        m.addProperty("left", Math.max(0, EventRules.NIGHT_END - time));
        send(p, m);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        synced.remove(event.getPlayer().getUniqueId());
    }

    // ---- /pyundle event ----

    private static boolean say(CommandSender to, String text, NamedTextColor color) {
        to.sendMessage(Component.text(text, color));
        return true;
    }

    public boolean command(CommandSender sender, String[] args) {
        String what = args.length < 2 ? "status" : args[1].toLowerCase(Locale.ROOT);
        String action = args.length < 3 ? "" : args[2].toLowerCase(Locale.ROOT);
        switch (what) {
            case "status" -> status(sender);
            case "json" -> sender.sendMessage(Component.text(json().toString()));
            case "bloodmoon" -> {
                switch (action) {
                    case "start" -> {
                        if (!EventRules.night(world().getFullTime())) {
                            return say(sender, "밤(12000~23000)에만 시작할 수 있습니다. 먼저 시간을 밤으로 바꾸세요.", NamedTextColor.RED);
                        }
                        bloodMoon.start();
                    }
                    case "stop" -> bloodMoon.stop(false);
                    case "chance" -> {
                        try {
                            state.bloodChance = Math.clamp(Double.parseDouble(args.length < 4 ? "" : args[3]) / 100, 0, 1);
                            state.save();
                        } catch (NumberFormatException e) {
                            return say(sender, "퍼센트를 숫자로 입력하세요.", NamedTextColor.RED);
                        }
                        return say(sender, String.format("다음 밤 블러드문 확률: %.0f%%", state.bloodChance * 100), NamedTextColor.GREEN);
                    }
                    default -> {
                        return say(sender, "/pyundle event bloodmoon start | stop | chance <퍼센트>", NamedTextColor.YELLOW);
                    }
                }
            }
            case "meteor" -> {
                return meteors.command(sender, action, args);
            }
            default -> {
                return say(sender, "/pyundle event status | bloodmoon | meteor", NamedTextColor.YELLOW);
            }
        }
        return true;
    }

    /** What the admin page's event tab shows (#52). Meteor places and times are left out on purpose. */
    private JsonObject json() {
        long now = world().getFullTime();
        JsonObject blood = new JsonObject();
        blood.addProperty("on", state.bloodActive);
        blood.addProperty("night", EventRules.night(now));
        blood.addProperty("left", state.bloodActive ? Math.max(0, EventRules.NIGHT_END - EventRules.timeOfDay(now)) / 20 : 0);
        blood.addProperty("chance", Math.round(state.bloodChance * 100));
        blood.addProperty("unlocked", bloodMoon.unlocked());
        JsonObject meteor = new JsonObject();
        meteor.addProperty("today", state.meteorAt >= 0 ? "planned" : state.meteorToday ? "fallen" : "none");
        meteor.addProperty("cores", state.sites.stream().filter(s -> s.core).count());
        meteor.addProperty("falling", meteors.falling());
        JsonObject root = new JsonObject();
        root.add("blood", blood);
        root.add("meteor", meteor);
        root.add("arenas", plugin.getBossService() == null ? new JsonArray() : plugin.getBossService().arenasJson());
        root.addProperty("overworld", world().getPlayers().size());
        return root;
    }

    private void status(CommandSender sender) {
        long now = world().getFullTime();
        say(sender, String.format("게임 %d일째, 시각 %d, 확률에 세는 접속자 %d명", EventRules.day(now), EventRules.timeOfDay(now), awake().size()), NamedTextColor.AQUA);
        say(sender, "운석: " + (state.meteorAt >= 0 ? "예정됨 (" + Math.max(0, state.meteorAt - now) / 20 + "초 뒤)" : state.meteorToday ? "오늘 떨어짐" : "오늘 없음")
            + String.format(", 하루 확률 %.0f%%", 100 * EventRules.meteorChance(awake().size(), settings.meteorPerPlayer(), settings.meteorMax()))
            + (meteors.unlocked() ? "" : " (아직 엔더 드래곤을 안 잡음)"), NamedTextColor.AQUA);
        say(sender, "블러드문: " + (state.bloodActive ? "떠 있음 (" + (EventRules.NIGHT_END - EventRules.timeOfDay(now)) / 20 + "초 남음)" : "없음")
            + String.format(", 다음 밤 확률 %.0f%%", state.bloodChance * 100) + (bloodMoon.unlocked() ? "" : " (아직 아무도 네더에 안 감)"), NamedTextColor.AQUA);
        meteors.list(sender);
    }
}
