package dev.shyunku.pyundlekit.event;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * What the events must remember over a restart: plugins/PyundleKit/events.yml. {@link #clock} counts ticks while
 * somebody is online; crater ages use it, so a crater neither cools nor stops smoking while the server is empty.
 */
final class EventState {
    /** One fallen meteor. x, y, z is the core block; core is false once it was mined, fires once they are out. */
    static final class Site {
        final long id;
        final String world;
        final int x;
        final int y;
        final int z;
        final long landed;
        boolean core;
        boolean fires;

        Site(long id, String world, int x, int y, int z, long landed, boolean core, boolean fires) {
            this.id = id;
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.landed = landed;
            this.core = core;
            this.fires = fires;
        }
    }

    private final File file;
    private final Logger log;
    long clock;
    /** The game day the meteor was last drawn for, whether that day has one, and when it falls (-1: none left). */
    long meteorDay = Long.MIN_VALUE;
    boolean meteorToday;
    long meteorAt = -1;
    long nextId = 1;
    /** The game day the blood moon was last drawn for, the chance of the next night, and whether one is up now. */
    long bloodDay = Long.MIN_VALUE;
    double bloodChance;
    boolean bloodActive;
    final List<Site> sites = new ArrayList<>();

    EventState(File file, Logger log, double bloodBase) {
        this.file = file;
        this.log = log;
        this.bloodChance = bloodBase;
    }

    void load() {
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        clock = y.getLong("clock");
        meteorDay = y.getLong("meteor.day", Long.MIN_VALUE);
        meteorToday = y.getBoolean("meteor.today");
        meteorAt = y.getLong("meteor.at", -1);
        nextId = y.getLong("meteor.nextId", 1);
        bloodDay = y.getLong("bloodMoon.day", Long.MIN_VALUE);
        bloodChance = y.getDouble("bloodMoon.chance", bloodChance);
        bloodActive = y.getBoolean("bloodMoon.active");
        for (Map<?, ?> m : y.getMapList("meteor.sites")) {
            sites.add(new Site(num(m, "id"), String.valueOf(m.get("world")), (int) num(m, "x"), (int) num(m, "y"), (int) num(m, "z"),
                num(m, "landed"), Boolean.TRUE.equals(m.get("core")), Boolean.TRUE.equals(m.get("fires"))));
        }
    }

    private static long num(Map<?, ?> m, String key) {
        return m.get(key) instanceof Number n ? n.longValue() : 0;
    }

    void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("clock", clock);
        y.set("meteor.day", meteorDay);
        y.set("meteor.today", meteorToday);
        y.set("meteor.at", meteorAt);
        y.set("meteor.nextId", nextId);
        y.set("bloodMoon.day", bloodDay);
        y.set("bloodMoon.chance", bloodChance);
        y.set("bloodMoon.active", bloodActive);
        List<Map<String, Object>> list = new ArrayList<>();
        for (Site s : sites) {
            list.add(new java.util.LinkedHashMap<>(Map.of("id", s.id, "world", s.world, "x", s.x, "y", s.y, "z", s.z, "landed", s.landed, "core", s.core, "fires", s.fires)));
        }
        y.set("meteor.sites", list);
        try {
            y.save(file);
        } catch (IOException e) {
            log.warning("events.yml: " + e.getMessage());
        }
    }
}
