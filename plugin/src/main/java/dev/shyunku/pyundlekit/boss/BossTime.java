package dev.shyunku.pyundlekit.boss;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.ElderGuardian;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Whether a player is in a boss fight (#96: no path on the ground then). A dragon or a wither shows its health bar to
 * everybody around, so being near one is enough. A warden or an elder guardian has no bar and may just live there: it
 * counts for a while after it hit the player or was hit.
 */
public final class BossTime implements Listener {
    private static final double NEAR = 64;
    private static final long LINGER_MILLIS = 10_000;

    private final BossService fights;
    private final Map<UUID, Long> until = new HashMap<>();

    public BossTime(BossService fights) {
        this.fights = fights;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity by = event.getDamageSource().getCausingEntity();
        if (event.getEntity() instanceof Player player && quiet(by)) {
            until.put(player.getUniqueId(), System.currentTimeMillis() + LINGER_MILLIS);
        } else if (by instanceof Player player && quiet(event.getEntity())) {
            until.put(player.getUniqueId(), System.currentTimeMillis() + LINGER_MILLIS);
        }
    }

    private static boolean quiet(Entity entity) {
        return entity instanceof Warden || entity instanceof ElderGuardian;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        until.remove(event.getPlayer().getUniqueId());
    }

    public boolean fighting(Player player) {
        if (ArenaWorld.is(player.getWorld()) || fights != null && fights.nearFight(player)) {
            return true;
        }
        if (until.getOrDefault(player.getUniqueId(), 0L) > System.currentTimeMillis()) {
            return true;
        }
        for (Entity entity : player.getNearbyEntities(NEAR, NEAR, NEAR)) {
            if ((entity instanceof Wither || entity instanceof EnderDragon) && !entity.isDead()) {
                return true;
            }
        }
        return false;
    }
}
