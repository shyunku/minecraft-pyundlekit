package dev.shyunku.pyundlekit.boss;

/** A boss's pattern logic. {@link BossFight} owns the shared rules and calls this every tick. */
public interface BossBrain {
    /** Called every tick while the fight runs. */
    void tick();

    /** Short phase label for the boss bar ("1단계"), or null for none. */
    default String phase() {
        return null;
    }

    /** The phase number (1-3) for the fight music: phase 3 plays the harder track. */
    default int stage() {
        return 1;
    }

    /** The boss took this much virtual damage (after all the shared rules). */
    default void onHurt(double amount) {
    }

    /** True while the brain plays an animation it must not be interrupted in (no idle or walk switch). */
    default boolean busy() {
        return false;
    }

    /** A ranged hit landed (arrow, trident, pistol). {@code at} is where the projectile was, null for pistol shots. */
    default void onRangedHit(org.bukkit.entity.Player attacker, org.bukkit.Location at) {
    }

    /**
     * Extra multiplier for one hit before the per-hit cap (a weak spot, for example). {@code at} is the projectile's
     * position, null for melee and pistol shots.
     */
    default double damageMultiplier(org.bukkit.entity.Player attacker, org.bukkit.Location at, boolean ranged) {
        return 1.0;
    }

    /** While true the boss takes no damage at all (it is under the ground, for example). */
    default boolean invulnerable() {
        return false;
    }

    /**
     * True while the boss focuses (shows an attack area and stands still, #36 plan 3, owner 2026-12-20 23:27): no
     * damage, and a hit shows that it was blocked. Brains also return true from {@link #invulnerable()} then.
     */
    default boolean focusing() {
        return false;
    }

    /**
     * A player's hit reached the boss, before any immunity (so a part like the Gravekeeper's lantern can be hit
     * while the boss itself takes nothing). {@code at} is the projectile's position, null for melee and pistol shots.
     */
    default void onAnyHit(org.bukkit.entity.Player attacker, org.bukkit.Location at, boolean ranged) {
    }

    /** Admin and tests: use this skill next (its name in the brain). False when there is no such skill. */
    default boolean force(String skill) {
        return false;
    }

    /** The fight is over (killed, reset or left). */
    default void onEnd(BossFight.End end) {
    }
}
