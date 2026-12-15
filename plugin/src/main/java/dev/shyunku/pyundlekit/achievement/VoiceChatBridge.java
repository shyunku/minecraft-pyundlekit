package dev.shyunku.pyundlekit.achievement;

import de.maxhenkel.voicechat.api.BukkitVoicechatService;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import dev.shyunku.pyundlekit.PyundleKitPlugin;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * The only class that uses the Simple Voice Chat API. Loaded by VoiceChatAchievements
 * when the voicechat plugin is enabled.
 */
public final class VoiceChatBridge implements VoicechatPlugin {
    /** One microphone packet carries 20 ms of audio. */
    private static final int PACKET_MILLIS = 20;
    private static final double SILENT_NEIGHBOUR_DISTANCE = 16.0D;
    private static final int SILENT_SECONDS = 3600;

    private final PyundleKitPlugin plugin;
    private final AchievementService service;
    private final Map<UUID, AtomicInteger> packets = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> spokenMillis = new HashMap<>();
    private final Map<UUID, Integer> silentSeconds = new HashMap<>();
    private final Set<String> marked = new HashSet<>();
    private volatile VoicechatServerApi api;
    private int tickCount;

    private VoiceChatBridge(PyundleKitPlugin plugin, AchievementService service) {
        this.plugin = plugin;
        this.service = service;
    }

    public static void register(PyundleKitPlugin plugin, AchievementService service) {
        BukkitVoicechatService voicechat = Bukkit.getServicesManager().load(BukkitVoicechatService.class);
        if (voicechat == null) {
            throw new IllegalStateException("BukkitVoicechatService is not registered");
        }
        VoiceChatBridge bridge = new VoiceChatBridge(plugin, service);
        voicechat.registerPlugin(bridge);
        Bukkit.getScheduler().runTaskTimer(plugin, bridge::tick, 20L, 20L);
    }

    @Override
    public String getPluginId() {
        return "pyundlekit";
    }

    @Override
    public void initialize(VoicechatApi voicechatApi) {
        if (voicechatApi instanceof VoicechatServerApi serverApi) {
            api = serverApi;
        }
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, event -> api = event.getVoicechat());
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
    }

    /** Voice thread: only records; achievements are decided on the main thread in tick(). */
    private void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection sender = event.getSenderConnection();
        byte[] audio = event.getPacket().getOpusEncodedData();
        if (sender == null || audio == null || audio.length == 0) {
            return;
        }
        UUID player = sender.getPlayer().getUuid();
        VoiceChatAchievements.spoke(player);
        packets.computeIfAbsent(player, ignored -> new AtomicInteger()).incrementAndGet();
    }

    private void tick() {
        tickCount++;
        VoicechatServerApi serverApi = api;
        if (serverApi == null) {
            return;
        }
        double range = serverApi.getBroadcastRange();
        List<Player> players = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (plugin.isAchievementEligible(player) && service.isTracked(player)) {
                players.add(player);
            }
        }

        Map<UUID, List<Player>> groups = new HashMap<>();
        for (Player player : players) {
            UUID id = player.getUniqueId();
            int count = packets.containsKey(id) ? packets.get(id).getAndSet(0) : 0;
            VoicechatConnection connection = serverApi.getConnectionOf(id);
            Group group = connection == null ? null : connection.getGroup();
            if (group != null) {
                groups.computeIfAbsent(group.getId(), ignored -> new ArrayList<>()).add(player);
            }
            boolean listener = hasNeighbour(player, players, range);

            if (count > 0 && (listener || group != null)) {
                mark(player, "voice_first");
            }
            if (count > 0 && listener) {
                int millis = spokenMillis.getOrDefault(id, 0) + count * PACKET_MILLIS;
                if (millis >= 1000) {
                    service.addStat(player, "voice_near_seconds", millis / 1000);
                    millis %= 1000;
                }
                spokenMillis.put(id, millis);
            }

            boolean voiceReady = connection != null && connection.isInstalled() && connection.isConnected() && !connection.isDisabled();
            if (count > 0 || !voiceReady) {
                silentSeconds.remove(id);
            } else if (hasNeighbour(player, players, SILENT_NEIGHBOUR_DISTANCE)) {
                int silent = silentSeconds.merge(id, 1, Integer::sum);
                if (silent >= SILENT_SECONDS) {
                    mark(player, "voice_silent");
                }
            }
        }

        if (tickCount % 5 == 0) {
            for (List<Player> members : groups.values()) {
                if (members.size() >= 3) {
                    members.forEach(member -> mark(member, "voice_group"));
                }
            }
        }
        spokenMillis.keySet().retainAll(players.stream().map(Player::getUniqueId).toList());
        silentSeconds.keySet().retainAll(players.stream().map(Player::getUniqueId).toList());
    }

    private static boolean hasNeighbour(Player player, List<Player> players, double distance) {
        for (Player other : players) {
            if (!other.equals(player) && other.getWorld().equals(player.getWorld())
                && other.getLocation().distanceSquared(player.getLocation()) <= distance * distance) {
                return true;
            }
        }
        return false;
    }

    private void mark(Player player, String statKey) {
        if (marked.add(player.getUniqueId() + ":" + statKey)) {
            service.markStat(player, statKey);
        }
    }
}
