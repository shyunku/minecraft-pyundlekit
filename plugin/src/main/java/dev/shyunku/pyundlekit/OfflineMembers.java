package dev.shyunku.pyundlekit;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Names and last visits of members who are offline. Bukkit reads them from the player's saved file on every
 * call, which adds up in the menu (each member, for each player who has it open), so they are kept for a while.
 */
public final class OfflineMembers implements Listener {
    private static final long KEEP_MILLIS = 5 * 60_000L;

    /** name: null when unknown. */
    private record Member(String name, long lastSeen, long readAt) {
    }

    private static final Map<UUID, Member> MEMBERS = new ConcurrentHashMap<>();

    /** The player's name, or null when the server does not know it. */
    public static String name(UUID id) {
        OfflinePlayer online = Bukkit.getPlayer(id);
        return online != null ? online.getName() : member(id).name();
    }

    /** Epoch ms of the last visit of someone who is offline; 0 if never. */
    public static long lastSeen(UUID id) {
        return member(id).lastSeen();
    }

    private static Member member(UUID id) {
        long now = System.currentTimeMillis();
        Member known = MEMBERS.get(id);
        if (known == null || now - known.readAt() > KEEP_MILLIS) {
            OfflinePlayer player = Bukkit.getOfflinePlayer(id);
            known = new Member(player.getName(), player.getLastSeen(), now);
            MEMBERS.put(id, known);
        }
        return known;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        long now = System.currentTimeMillis();
        MEMBERS.put(event.getPlayer().getUniqueId(), new Member(event.getPlayer().getName(), now, now));
    }
}
