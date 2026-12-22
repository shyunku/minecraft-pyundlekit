package dev.shyunku.pyundlekit.ore;

import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.keys.tags.DamageTypeTagKeys;
import io.papermc.paper.registry.tag.Tag;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** Set bonuses and weapon effects (#34). Tool reach and fire immunity are on the items themselves. */
public final class OreEffects implements Listener {
    /** Scoreboard tag that elite mobs (#36) will carry. */
    public static final String ELITE_TAG = "pyundle_elite";
    /** Scoreboard tag of the new bosses (#36, boss/BossFight). */
    public static final String BOSS_TAG = "pyundle_boss";
    private static final Set<EntityType> BOSSES = Set.of(EntityType.ENDER_DRAGON, EntityType.WITHER, EntityType.ELDER_GUARDIAN, EntityType.WARDEN);
    private static final NamespacedKey SET_SPEED = new NamespacedKey(OreItems.NS, "astrite_set_speed");
    private static final NamespacedKey SET_FALL = new NamespacedKey(OreItems.NS, "astrite_set_fall");

    /** Told about the effects as they happen (the achievements, #46). */
    public interface Watcher {
        /** The Adamantite set stopped a hit of this mob or player completely. */
        void guarded(Player player, LivingEntity attacker);

        /** The damage thrown back by the Astrite set killed this mob. */
        void reflectKill(Player wearer, LivingEntity mob);

        /** An Astrite weapon gave this much health back (what was really gained). */
        void healed(Player player, double health);
    }

    private final Plugin plugin;
    private final Watcher watcher;
    private final Tag<DamageType> bypassesArmor;
    private boolean reflecting;

    /** watcher: may be null. */
    public OreEffects(Plugin plugin, Watcher watcher) {
        this.plugin = plugin;
        this.watcher = watcher;
        this.bypassesArmor = RegistryAccess.registryAccess().getRegistry(RegistryKey.DAMAGE_TYPE).getTag(DamageTypeTagKeys.BYPASSES_ARMOR);
    }

    public static boolean fullSet(LivingEntity entity, OreItems.Mat mat) {
        if (entity.getEquipment() == null) {
            return false;
        }
        ItemStack[] armor = entity.getEquipment().getArmorContents();
        for (ItemStack piece : armor) {
            OreItems.Def def = OreItems.def(piece);
            if (def == null || def.kind() != OreItems.Kind.ARMOR || def.mat() != mat) {
                return false;
            }
        }
        return armor.length == 4;
    }

    // ---------- Astrite armor: speed and fall damage ----------

    public void refresh(Player player) {
        boolean on = fullSet(player, OreItems.Mat.ASTRITE);
        set(player.getAttribute(Attribute.MOVEMENT_SPEED), SET_SPEED, on, 0.10, AttributeModifier.Operation.ADD_SCALAR);
        set(player.getAttribute(Attribute.FALL_DAMAGE_MULTIPLIER), SET_FALL, on, -0.20, AttributeModifier.Operation.ADD_NUMBER);
    }

    private static void set(AttributeInstance attr, NamespacedKey key, boolean on, double amount, AttributeModifier.Operation op) {
        if (attr == null) {
            return;
        }
        boolean has = attr.getModifier(key) != null;
        if (on && !has) {
            attr.addTransientModifier(new AttributeModifier(key, amount, op));
        } else if (!on && has) {
            attr.removeModifier(key);
        }
    }

    @EventHandler
    public void onArmor(PlayerArmorChangeEvent event) {
        Bukkit.getScheduler().runTask(plugin, () -> refresh(event.getPlayer()));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        refresh(event.getPlayer());
    }

    // ---------- Adamantite armor: first damage -1 ----------

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !fullSet(player, OreItems.Mat.ADAMANTITE)) {
            return;
        }
        DamageType type = event.getDamageSource().getDamageType();
        if (bypassesArmor.contains(TypedKey.create(RegistryKey.DAMAGE_TYPE, type.getKey()))) {
            return;
        }
        // only hits: an entity, a projectile or an explosion. Ticking damage (thirst, hunger, fire, poison, cactus,
        // ...) of 1 would otherwise never get through
        if (!(event instanceof EntityDamageByEntityEvent) && event.getCause() != EntityDamageEvent.DamageCause.BLOCK_EXPLOSION) {
            return;
        }
        double after = event.getDamage() - 1;
        if (after <= 0) {
            // the clang only when the set really stopped something: not for hits that were 0 anyway
            // (Resistance V and up makes every hit 0, and the clang came out of nowhere)
            boolean real = event.getDamage() > 0 && event.getFinalDamage() > 0;
            event.setCancelled(true);
            if (real) {
                player.getWorld().playSound(player.getLocation(), Sound.ITEM_SHIELD_BLOCK, SoundCategory.PLAYERS, 1f, 1f);
                LivingEntity attacker = event instanceof EntityDamageByEntityEvent hit ? attacker(hit) : null;
                if (watcher != null && attacker != null && attacker != player) {
                    watcher.guarded(player, attacker);
                }
            }
        } else {
            event.setDamage(after);
        }
    }

    // ---------- Astrite weapons and armor thorns ----------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity victim)) {
            return;
        }
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (event.getDamager() instanceof Player attacker
            && (cause == EntityDamageEvent.DamageCause.ENTITY_ATTACK || cause == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK)) {
            OreItems.Def weapon = OreItems.def(attacker.getInventory().getItemInMainHand());
            if (weapon != null && weapon.mat() == OreItems.Mat.ASTRITE && OreItems.WEAPONS.contains(weapon.part())) {
                double bonus = 0;
                if (BOSSES.contains(victim.getType()) || victim.getScoreboardTags().contains(ELITE_TAG)
                    || victim.getScoreboardTags().contains(BOSS_TAG)) {
                    bonus += 0.20;
                }
                if (isNight(victim.getWorld())) {
                    bonus += 0.20;
                }
                if (bonus > 0) {
                    event.setDamage(event.getDamage() * (1 + bonus));
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity victim)) {
            return;
        }
        // lifesteal: 3% of the damage that went through armor
        if (event.getDamager() instanceof Player attacker
            && (event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK || event.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK)) {
            OreItems.Def weapon = OreItems.def(attacker.getInventory().getItemInMainHand());
            if (weapon != null && weapon.mat() == OreItems.Mat.ASTRITE && OreItems.WEAPONS.contains(weapon.part())) {
                double dealt = Math.min(event.getFinalDamage(), victim.getHealth() + victim.getAbsorptionAmount());
                AttributeInstance max = attacker.getAttribute(Attribute.MAX_HEALTH);
                if (dealt > 0 && max != null) {
                    double before = attacker.getHealth();
                    attacker.setHealth(Math.min(max.getValue(), before + dealt * 0.03));
                    if (watcher != null && attacker.getHealth() > before) {
                        watcher.healed(attacker, attacker.getHealth() - before);
                    }
                }
            }
        }
        // Astrite armor set: 10% chance to hurt the attacker for 2
        if (reflecting || !(victim instanceof Player wearer) || !fullSet(wearer, OreItems.Mat.ASTRITE)) {
            return;
        }
        LivingEntity source = attacker(event);
        if (source == null || source == wearer || ThreadLocalRandom.current().nextDouble() >= 0.10) {
            return;
        }
        boolean alive = !source.isDead();
        reflecting = true;
        try {
            source.damage(2.0, wearer);
        } finally {
            reflecting = false;
        }
        if (watcher != null && alive && source.isDead() && !(source instanceof Player)) {
            watcher.reflectKill(wearer, source);
        }
    }

    /** The mob or player behind a hit: the damager itself or the shooter of a projectile. */
    private static LivingEntity attacker(EntityDamageByEntityEvent event) {
        return event.getDamager() instanceof LivingEntity living ? living
            : event.getDamager() instanceof Projectile p && p.getShooter() instanceof LivingEntity shooter ? shooter : null;
    }

    static boolean isNight(World world) {
        if (world.getEnvironment() != World.Environment.NORMAL) {
            return false;
        }
        long time = world.getTime() % 24000;
        return time >= 13000 && time < 23000;
    }
}
