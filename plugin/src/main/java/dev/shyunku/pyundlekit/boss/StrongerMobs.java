package dev.shyunku.pyundlekit.boss;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.ElderGuardian;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Warden;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** The Warden and the Elder Guardian only have more health than in vanilla (#83, owner 2026-12-23). */
public final class StrongerMobs implements Listener {
    private static final double WARDEN_HEALTH = 800;
    private static final double ELDER_HEALTH = 100;

    /** Fires for every way in: summoned, spawned with its monument, or back with its chunk. */
    @EventHandler
    public void onAdd(EntityAddToWorldEvent event) {
        if (event.getEntity() instanceof Warden warden) {
            raise(warden, WARDEN_HEALTH);
        } else if (event.getEntity() instanceof ElderGuardian elder) {
            raise(elder, ELDER_HEALTH);
        }
    }

    /** Keeps the share of health it had; does nothing the second time. */
    private static void raise(LivingEntity mob, double health) {
        var max = mob.getAttribute(Attribute.MAX_HEALTH);
        if (max == null || max.getBaseValue() >= health) {
            return;
        }
        double share = mob.getHealth() / max.getValue();
        max.setBaseValue(health);
        mob.setHealth(Math.max(0, Math.min(max.getValue(), max.getValue() * share)));
    }
}
