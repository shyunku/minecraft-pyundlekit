package dev.shyunku.pyundlekit.gun;

import java.util.List;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** The pistol and bullet numbers (#35), read from config.yml "guns". Defaults follow docs/tasks/0035.md. */
public final class GunSettings {
    public boolean enabled = true;
    /** Logs every trigger and shot (local tests). */
    public boolean debug;
    public double pvpMultiplier = 1.0;
    public double bossMultiplier = 1.0;
    public int respawnProtectTicks = 200;
    public double underwaterRange = 4;
    public int bulletsPerCraft = 4;

    public double damage = 5;
    public int cooldownTicks = 10;
    public int magazine = 8;
    public int reloadTicks = 20;
    public double range = 96;
    public int durability = 300;
    public double soundRange = 48;

    // spread in degrees (half-angle of the cone)
    // one value per state (owner, 2026-12-20); aiming settles from the hip value to the aim value
    public double hipSpread = 1.2;
    public double aimSpread = 0.25;
    public int aimSettleTicks = 5;
    public double moveSpread = 6;
    public double aimMoveSpread = 0.6;
    public double airSpread = 9;
    public double moveAirSpread = 12;
    /** Elytra flight: fixed spread, aiming does not narrow it. */
    public double glideSpread = 20;
    /** Shots on the head (eyes and up) do this much more, on players and mobs alike. */
    public double headshotMultiplier = 1.25;
    public double perShotSpread = 0.5;
    public int perShotResetTicks = 10;

    // aiming (right click held): vanilla item use with these effects
    public float aimMoveSpeed = 0.2f;
    public int aimZoomPercent = 10;

    // enchantments (anvil + book only): Power, Quick Charge, Piercing, Flame, Punch, Unbreaking, Mending
    public double powerPerLevel = 0.4;
    public int quickChargeTicksPerLevel = 4;
    public int flameTicks = 80;
    public double punchPerLevel = 0.6;

    /** I iron ingot, C copper ingot, M cylinder, K pistol part, S stick, A adamantite fragment, N iron nugget, F flint and steel, W planks. */
    public List<String> pistolShape = List.of("III", "KMK", "S  ");
    public List<String> partShape = List.of("ANA");
    public List<String> cylinderShape = List.of(" I ", "ICI", " I ");

    public static GunSettings load(FileConfiguration config, Logger log) {
        GunSettings s = new GunSettings();
        ConfigurationSection g = config.getConfigurationSection("guns");
        if (g == null) {
            return s;
        }
        s.enabled = g.getBoolean("enabled", s.enabled);
        s.debug = g.getBoolean("debug", false);
        s.pvpMultiplier = g.getDouble("pvpMultiplier", s.pvpMultiplier);
        s.bossMultiplier = g.getDouble("bossMultiplier", s.bossMultiplier);
        s.respawnProtectTicks = (int) Math.round(g.getDouble("respawnProtectSeconds", s.respawnProtectTicks / 20.0) * 20);
        s.underwaterRange = g.getDouble("underwaterRange", s.underwaterRange);
        s.bulletsPerCraft = Math.max(1, g.getInt("ammo.perCraft", s.bulletsPerCraft));
        ConfigurationSection p = g.getConfigurationSection("pistol");
        if (p != null) {
            s.damage = p.getDouble("damage", s.damage);
            s.cooldownTicks = Math.max(1, p.getInt("cooldownTicks", s.cooldownTicks));
            s.magazine = Math.max(1, p.getInt("magazine", s.magazine));
            s.reloadTicks = Math.max(0, p.getInt("reloadTicks", s.reloadTicks));
            s.range = Math.max(1, p.getDouble("range", s.range));
            s.durability = Math.max(1, p.getInt("durability", s.durability));
            s.soundRange = p.getDouble("soundRange", s.soundRange);
            s.hipSpread = p.getDouble("spread.hip", s.hipSpread);
            s.aimSpread = p.getDouble("spread.aim", s.aimSpread);
            s.aimSettleTicks = Math.max(0, p.getInt("spread.aimSettleTicks", s.aimSettleTicks));
            s.moveSpread = p.getDouble("spread.move", s.moveSpread);
            s.airSpread = p.getDouble("spread.air", s.airSpread);
            s.aimMoveSpread = p.getDouble("spread.aimMove", s.aimMoveSpread);
            s.moveAirSpread = p.getDouble("spread.moveAir", s.moveAirSpread);
            s.glideSpread = p.getDouble("spread.glide", s.glideSpread);
            s.headshotMultiplier = p.getDouble("headshot", s.headshotMultiplier);
            s.perShotSpread = p.getDouble("spread.perShot", s.perShotSpread);
            s.perShotResetTicks = Math.max(1, p.getInt("spread.perShotResetTicks", s.perShotResetTicks));
            s.aimMoveSpeed = (float) p.getDouble("aim.moveSpeed", s.aimMoveSpeed);
            s.aimZoomPercent = p.getInt("aim.zoomPercent", s.aimZoomPercent);
            s.powerPerLevel = p.getDouble("enchant.powerPerLevel", s.powerPerLevel);
            s.quickChargeTicksPerLevel = Math.max(0, p.getInt("enchant.quickChargeTicksPerLevel", s.quickChargeTicksPerLevel));
            s.flameTicks = Math.max(0, p.getInt("enchant.flameTicks", s.flameTicks));
            s.punchPerLevel = p.getDouble("enchant.punchPerLevel", s.punchPerLevel);
            List<String> shape = p.getStringList("recipe");
            if (!shape.isEmpty()) {
                s.pistolShape = shape;
            }
            List<String> part = p.getStringList("partRecipe");
            if (!part.isEmpty()) {
                s.partShape = part;
            }
            List<String> cylinder = p.getStringList("cylinderRecipe");
            if (!cylinder.isEmpty()) {
                s.cylinderShape = cylinder;
            }
        }
        // the cap (docs/tasks/0035.md): one shot at most 9, burst at most the Quick Charge III crossbow
        double burst = s.damage * 20 / s.cooldownTicks;
        if (s.damage > 9 || burst > 16) {
            log.warning("[gun] pistol is over the cap: damage " + s.damage + ", burst " + String.format("%.1f", burst) + "/s");
        }
        return s;
    }
}
