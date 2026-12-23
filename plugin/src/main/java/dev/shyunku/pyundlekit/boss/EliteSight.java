package dev.shyunku.pyundlekit.boss;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTargetEvent.TargetReason;

/**
 * How every elite picks and keeps a target (#36.4, owner 2026-12-21).
 * <ul>
 * <li>It picks a target only when it can see it (no noticing players behind walls); a hit on it still makes it turn
 * on the attacker.</li>
 * <li>Once on it, it keeps the target unseen for 30 s after it last saw it (vanilla gives up after 3 s), then lets
 * it go and needs to see it again to pick it up. Seeing it again starts the 30 s over.</li>
 * <li>While it cannot see it, the frenzy blaze waits where it is (owner: no chasing); the others keep after it.</li>
 * </ul>
 */
final class EliteSight implements Listener {
    /** Owner 2026-12-21: 30 s from the last time it saw the target. */
    private static final long MEMORY_TICKS = 600;

    private final EliteMobs owner;
    private final Map<UUID, Long> seen = new HashMap<>();

    EliteSight(EliteMobs owner) {
        this.owner = owner;
    }

    void forget(UUID id) {
        seen.remove(id);
    }

    /** Every 5 ticks for an elite with a target; false when it let the target go. */
    boolean track(Mob m, String kind, long tick) {
        LivingEntity t = m.getTarget();
        UUID id = m.getUniqueId();
        if (t == null) {
            forget(id);
            return false;
        }
        if (m.hasLineOfSight(t)) {
            seen.put(id, tick);
            return true;
        }
        if (giveUp(id, tick)) {
            forget(id);
            m.setTarget(null);
            return false;
        }
        if (EliteMobs.FRENZY.equals(kind)) {
            // waits where it is instead of flying after it
            m.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, 7, 9,
                false, false, false));
        }
        return true;
    }

    private boolean giveUp(UUID id, long now) {
        return now - seen.computeIfAbsent(id, k -> now) > MEMORY_TICKS;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (!(event.getEntity() instanceof Mob m)) {
            return;
        }
        String kind = EliteMobs.kind(m);
        if (kind == null) {
            return;
        }
        UUID id = m.getUniqueId();
        long now = owner.now();
        Entity next = event.getTarget();
        if (next == null) {
            // vanilla lets an unseen target go after 3 s; keep it until the 30 s run out
            if (event.getReason() == TargetReason.FORGOT_TARGET
                && m.getTarget() instanceof LivingEntity cur && cur.isValid() && !cur.isDead()
                && cur.getWorld() == m.getWorld() && !giveUp(id, now)
                && !(cur instanceof Player p && (p.getGameMode() == GameMode.CREATIVE
                    || p.getGameMode() == GameMode.SPECTATOR))) {
                event.setCancelled(true);
            }
            return;
        }
        if (next.equals(m.getTarget()) || !(next instanceof LivingEntity le)) {
            return;
        }
        // elites never turn on each other (owner 2026-12-23)
        if (EliteMobs.kind(next) != null) {
            event.setCancelled(true);
            return;
        }
        TargetReason reason = event.getReason();
        boolean allowed = reason == TargetReason.TARGET_ATTACKED_ENTITY
            || reason == TargetReason.TARGET_ATTACKED_NEARBY_ENTITY || reason == TargetReason.CUSTOM;
        if (!allowed && !m.hasLineOfSight(le)) {
            event.setCancelled(true);
            return;
        }
        seen.put(id, now);
    }
}
