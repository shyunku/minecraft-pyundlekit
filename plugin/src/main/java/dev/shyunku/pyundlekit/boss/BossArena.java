package dev.shyunku.pyundlekit.boss;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/**
 * One boss arena run (#36 plan 3): the slot is built, the party is counted down and moved in, the boss comes, and
 * the run ends with the kill (everyone back on their feet, out 30 s later), a wipe or the time limit (out at once).
 * Each player has a number of lives; a death costs one and puts them in spectator mode until they come back at the
 * arena edge (8 s, then 16 s). Leaving the game during the fight costs a life too.
 */
public final class BossArena {
    public enum State { OPENING, FIGHT, DONE }

    /** One player in the run. */
    static final class Entry {
        final UUID id;
        final String name;
        int lives;
        int deaths;
        /** Waiting to come back (spectator). */
        boolean down;
        BukkitTask respawn;
        /** Seconds until the player comes back, while down. */
        int backIn;

        Entry(UUID id, String name, int lives) {
            this.id = id;
            this.name = name;
            this.lives = lives;
        }
    }

    private final JavaPlugin plugin;
    private final BossService service;
    private final ArenaWorld arenaWorld;
    private final BossSettings settings;
    public final BossKind kind;
    public final int slot;
    public final Location center;
    final UUID leader;
    final ItemStack seal;
    private final Map<UUID, Entry> entries = new LinkedHashMap<>();
    private final List<BukkitTask> tasks = new ArrayList<>();
    private State state = State.OPENING;
    private BossFight fight;
    private boolean built;
    private int countdown;
    private int fightSeconds;
    private boolean closed;

    BossArena(JavaPlugin plugin, BossService service, ArenaWorld arenaWorld, BossKind kind, UUID leader, ItemStack seal,
              List<Player> players) {
        this.plugin = plugin;
        this.service = service;
        this.arenaWorld = arenaWorld;
        this.settings = service.settings();
        this.kind = kind;
        this.leader = leader;
        this.seal = seal;
        this.slot = arenaWorld.claim();
        this.center = arenaWorld.center(slot);
        for (Player p : players) {
            entries.put(p.getUniqueId(), new Entry(p.getUniqueId(), BossService.nameOf(plugin, p.getUniqueId()), settings.arenaLives));
        }
    }

    // ---- opening ----

    /** Builds the arena while the players count down, then moves them in. */
    void open() {
        arenaWorld.magmaShare = settings.emberMagmaShare;
        tasks.add(arenaWorld.build(slot, kind, settings.arenaRadius(), settings.arenaHeight, () -> built = true));
        countdown = settings.arenaCountdownSeconds;
        for (Player p : online()) {
            loading(p, true);
            service.shield(p);
        }
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::second, 0L, 20L));
    }

    private dev.shyunku.pyundlekit.menu.MenuChannel channel() {
        return plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit ? kit.getMenuChannel() : null;
    }

    private boolean mod(Player p) {
        return channel() != null && channel().hasMod(p);
    }

    /**
     * The loading screen of players with the client mod (arena mock round 2): the arena's blurred picture, the place's name and a bar
     * over the countdown; the client keeps it up until it stands in the arena. on false takes it down (nobody goes).
     */
    private void loading(Player p, boolean on) {
        if (!mod(p)) {
            return;
        }
        com.google.gson.JsonObject m = new com.google.gson.JsonObject();
        m.addProperty("t", "arenaLoad");
        if (on) {
            m.addProperty("boss", kind.id());
            m.addProperty("name", kind.arenaName());
            m.addProperty("color", kind.mood());
            m.addProperty("seconds", countdown);
        } else {
            m.addProperty("off", true);
        }
        channel().sendRaw(p, m);
    }

    private void second() {
        if (closed) {
            return;
        }
        switch (state) {
            case OPENING -> {
                if (countdown > 0) {
                    for (Player p : online()) {
                        if (mod(p)) {
                            continue;
                        }
                        p.showTitle(Title.title(Component.text(kind.arenaName(), NamedTextColor.RED),
                            Component.text(countdown + "초 뒤 아레나로 들어갑니다", NamedTextColor.GRAY),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(1200), Duration.ofMillis(200))));
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, SoundCategory.PLAYERS, 1f, 1f);
                    }
                    countdown--;
                } else if (built) {
                    enter();
                }
            }
            case FIGHT -> {
                if (fight != null) {
                    fightSeconds++;
                    if (fightSeconds >= settings.arenaTimeLimitSeconds) {
                        fail("제한 시간이 지났습니다.");
                    }
                }
            }
            case DONE -> {
            }
        }
    }

    private void enter() {
        state = State.FIGHT;
        List<Player> in = new ArrayList<>();
        for (Entry e : entries.values()) {
            Player p = Bukkit.getPlayer(e.id);
            if (p == null || p.isDead() || service.arenaOf(p) != this) {
                continue;
            }
            service.saveOrigin(p);
            in.add(p);
        }
        for (Entry e : entries.values()) {
            Player p = Bukkit.getPlayer(e.id);
            if (p != null && !in.contains(p)) {
                loading(p, false);
                service.unshield(p);
            }
        }
        if (in.isEmpty()) {
            // everyone left during the countdown: the seal goes back
            close(BossFight.End.RESET);
            return;
        }
        for (int i = 0; i < in.size(); i++) {
            Player p = in.get(i);
            service.shield(p);
            service.teleport(p, edge(i, in.size()));
            p.setGameMode(GameMode.SURVIVAL);
            p.setFallDistance(0);
            p.setFireTicks(0);
        }
        // entries that never came in drop out
        entries.values().removeIf(e -> in.stream().noneMatch(p -> p.getUniqueId().equals(e.id)));
        for (Player p : in) {
            p.playSound(p.getLocation(), "pyundlekit:boss.cm_arena_enter", SoundCategory.HOSTILE, 1f, 1f);
        }
        tasks.add(Bukkit.getScheduler().runTaskLater(plugin, this::spawnBoss, settings.arenaBossDelayTicks));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::hud, 1L, 5L));
    }

    /**
     * The arena HUD of players with the client mod (#36 HUD mock round 3): the boss's name, health and time left
     * for the bar at the top, and every entry's lives, health and state for the list on the left.
     */
    private void hud() {
        if (closed || state == State.OPENING) {
            return;
        }
        com.google.gson.JsonObject m = new com.google.gson.JsonObject();
        m.addProperty("t", "arenaHud");
        m.addProperty("name", kind.label());
        // after a kill or a wipe only the leave button stays on the client (#36 leave mock, owner 2026-12-21)
        m.addProperty("done", state == State.DONE);
        if (fight != null && !fight.ended()) {
            m.addProperty("hp", Math.max(0, Math.ceil(fight.health())));
            m.addProperty("max", Math.ceil(fight.maxHealth()));
            // the fight music: the client loops boss.bgm_<boss>[_p3] while this is here
            m.addProperty("bgm", kind.sound());
            m.addProperty("p3", fight.brain() != null && fight.brain().stage() >= 3);
        }
        m.addProperty("limit", settings.arenaTimeLimitSeconds);
        m.addProperty("left", Math.max(0, settings.arenaTimeLimitSeconds - fightSeconds));
        m.addProperty("maxLives", settings.arenaLives);
        com.google.gson.JsonArray party = new com.google.gson.JsonArray();
        for (Entry e : entries.values()) {
            Player p = Bukkit.getPlayer(e.id);
            com.google.gson.JsonObject row = new com.google.gson.JsonObject();
            row.addProperty("u", e.id.toString());
            row.addProperty("n", e.name);
            row.addProperty("lives", Math.max(0, e.lives));
            boolean down = e.down || p == null || e.lives <= 0;
            row.addProperty("hp", down || p.isDead() ? 0 : p.getHealth());
            row.addProperty("maxHp", p == null ? 20 : p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue());
            if (p == null) {
                row.addProperty("off", true);
            } else if (e.down && e.lives > 0) {
                row.addProperty("back", e.backIn);
            }
            party.add(row);
        }
        m.add("party", party);
        for (Player p : online()) {
            if (mod(p)) {
                channel().sendRaw(p, m);
            }
        }
    }

    private void spawnBoss() {
        if (closed || state != State.FIGHT) {
            return;
        }
        fight = service.startArenaFight(this);
        if (fight == null) {
            close(BossFight.End.RESET);
            return;
        }
        fight.forcePlayers(Math.max(1, entries.size()));
        for (Player p : online()) {
            p.showTitle(Title.title(Component.text(kind.label(), NamedTextColor.RED), Component.empty(),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1500), Duration.ofMillis(500))));
        }
    }

    /** Spot i of n around the edge, facing the middle. */
    Location edge(int i, int n) {
        double angle = Math.PI * 2 * i / Math.max(1, n) + Math.PI / 2;
        double r = settings.arenaRadius() - 3;
        Location at = center.clone().add(Math.cos(angle) * r, 0, Math.sin(angle) * r);
        Vector toCenter = center.toVector().subtract(at.toVector()).setY(0);
        return at.setDirection(toCenter);
    }

    private Location randomEdge() {
        return edge((int) (Math.random() * 360), 360);
    }

    // ---- during the fight ----

    /** A death in the arena (the death itself is cancelled by the service). */
    void onDeath(Player p) {
        Entry e = entries.get(p.getUniqueId());
        if (e == null) {
            service.teleport(p, randomEdge());
            return;
        }
        heal(p);
        if (state != State.FIGHT) {
            service.teleport(p, randomEdge());
            return;
        }
        loseLife(e, p);
    }

    /** Leaving the game during the fight costs a life. */
    void onQuit(Player p) {
        Entry e = entries.get(p.getUniqueId());
        if (e == null || state != State.FIGHT || e.down) {
            return;
        }
        e.lives--;
        e.deaths++;
        if (fight != null) {
            fight.log("%s left the game: %d lives left", e.name, e.lives);
        }
        checkWipe();
    }

    /** Back in the game while the run goes on: at the edge again, or watching when no life is left. */
    void onJoin(Player p) {
        Entry e = entries.get(p.getUniqueId());
        if (e == null) {
            service.sendHome(p);
            return;
        }
        service.shield(p);
        if (state == State.DONE) {
            service.teleport(p, randomEdge());
            p.setGameMode(GameMode.SURVIVAL);
            return;
        }
        if (e.down && e.lives > 0 && e.backIn > 0) {
            // was waiting to come back: the rest of the wait is still to go, watching
            p.setGameMode(GameMode.SPECTATOR);
            service.teleport(p, center.clone().add(0, 6, 0));
            return;
        }
        if (e.lives > 0) {
            e.down = false;
            standUp(p);
            p.sendMessage(Component.text("다시 들어왔습니다. 목숨 " + e.lives + "개 남음.", NamedTextColor.YELLOW));
        } else {
            e.down = true;
            p.setGameMode(GameMode.SPECTATOR);
            service.teleport(p, center.clone().add(0, 6, 0));
            p.sendMessage(Component.text("남은 목숨이 없어 관전합니다.", NamedTextColor.GRAY));
        }
    }

    private void loseLife(Entry e, Player p) {
        e.lives--;
        e.deaths++;
        e.down = true;
        p.setGameMode(GameMode.SPECTATOR);
        if (fight != null) {
            fight.log("%s died: %d lives left", e.name, e.lives);
        }
        if (e.lives <= 0) {
            p.showTitle(Title.title(Component.text("목숨을 모두 잃었습니다", NamedTextColor.RED),
                Component.text("끝날 때까지 관전합니다", NamedTextColor.GRAY)));
            checkWipe();
            return;
        }
        int[] wait = settings.arenaRespawnSeconds;
        int seconds = wait[Math.min(e.deaths - 1, wait.length - 1)];
        int[] left = {seconds};
        e.backIn = seconds;
        e.respawn = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (closed || state != State.FIGHT) {
                e.respawn.cancel();
                return;
            }
            // the wait runs on while the player is out of the game; onJoin puts them back up when it is over
            Player now = Bukkit.getPlayer(e.id);
            e.backIn = left[0];
            if (left[0] <= 0) {
                e.respawn.cancel();
                if (now != null) {
                    e.down = false;
                    standUp(now);
                }
                return;
            }
            left[0]--;
            if (now == null) {
                return;
            }
            now.showTitle(Title.title(Component.text(e.backIn + "", NamedTextColor.YELLOW),
                Component.text("부활까지 · 목숨 " + e.lives + "개 남음", NamedTextColor.GRAY),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(1200), Duration.ZERO)));
        }, 0L, 20L);
        checkWipe();
    }

    /** At the edge, on foot, and untouchable for a moment. */
    private void standUp(Player p) {
        heal(p);
        service.teleport(p, randomEdge());
        p.setGameMode(GameMode.SURVIVAL);
        p.setInvulnerable(true);
        p.setNoDamageTicks(settings.arenaInvulnerableTicks);
        Bukkit.getScheduler().runTaskLater(plugin, () -> p.setInvulnerable(false), settings.arenaInvulnerableTicks);
    }

    private static void heal(Player p) {
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20 : max.getValue());
        p.setFireTicks(0);
        p.setFreezeTicks(0);
        p.setFallDistance(0);
        for (PotionEffect effect : p.getActivePotionEffects()) {
            p.removePotionEffect(effect.getType());
        }
    }

    /** Waiting for a second "leave" while the fight is on (the time it was asked). */
    private final Map<UUID, Long> leaveAsked = new java.util.HashMap<>();

    /** The chat line with a clickable [바로 나가기] that runs /boss leave. */
    static Component leaveLink() {
        return Component.text("[바로 나가기]", NamedTextColor.AQUA)
            .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/boss leave"))
            .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(Component.text("아레나에서 바로 나갑니다")));
    }

    /**
     * Leaves the run on the spot (#36, owner 2026-12-21: a quick way out when giving up or after the end). After the end
     * or with no life left it is at once; during the fight it asks once more (the seal stays spent, there is no coming
     * back to this run, and whoever gives up gets no reward even if the others win). The last one out fails the run.
     */
    void leave(Player p, boolean confirmed) {
        Entry e = entries.get(p.getUniqueId());
        if (e == null) {
            return;
        }
        if (state == State.OPENING) {
            p.sendMessage(Component.text("전투가 시작된 뒤에 나갈 수 있습니다.", NamedTextColor.GRAY));
            return;
        }
        // the boss may be dead already (its death animation is playing): nothing to give up then
        boolean givesUp = state == State.FIGHT && e.lives > 0 && (fight == null || !fight.ended());
        if (givesUp && !confirmed) {
            Long asked = leaveAsked.get(p.getUniqueId());
            if (asked == null || System.currentTimeMillis() - asked > 10_000) {
                leaveAsked.put(p.getUniqueId(), System.currentTimeMillis());
                p.sendMessage(Component.text("포기하면 보상도 인장도 받지 못하고, 이번 판엔 다시 들어올 수 없습니다. ", NamedTextColor.YELLOW)
                    .append(Component.text("[정말 나가기]", NamedTextColor.RED)
                        .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/boss leave confirm")))
                    .append(Component.text(" (10초 안에 한 번 더 눌러도 나감)", NamedTextColor.GRAY)));
                return;
            }
        }
        leaveAsked.remove(p.getUniqueId());
        entries.remove(p.getUniqueId());
        if (e.respawn != null) {
            e.respawn.cancel();
        }
        if (fight != null) {
            if (givesUp) {
                fight.giveUp(p);
            }
            fight.log("%s %s", e.name, givesUp ? "gave up" : "left the arena");
        }
        service.sendHome(p);
        p.sendMessage(Component.text(givesUp ? "포기하고 아레나에서 나왔습니다. 이번 판 보상은 없습니다." : "아레나에서 나왔습니다.", NamedTextColor.GRAY));
        for (Player o : online()) {
            o.sendMessage(Component.text(e.name + " 님이 아레나에서 나갔습니다.", NamedTextColor.GRAY));
        }
        if (state == State.FIGHT) {
            checkWipe();
        }
    }

    /** Nobody left who can fight: the run fails. */
    private void checkWipe() {
        if (fight != null && fight.ended()) {
            return; // the boss is already dead (its death animation is playing): the run is won, not failed
        }
        for (Entry e : entries.values()) {
            if (e.lives > 0 && Bukkit.getPlayer(e.id) != null) {
                return;
            }
        }
        fail("모두 쓰러졌습니다.");
    }

    private void fail(String why) {
        if (state == State.DONE) {
            return;
        }
        state = State.DONE;
        for (Player p : online()) {
            p.sendMessage(Component.text("곧 아레나에서 나갑니다. ", NamedTextColor.YELLOW).append(leaveLink()));
            p.showTitle(Title.title(Component.text("실패", NamedTextColor.RED), Component.text(why, NamedTextColor.GRAY)));
            // the defeat sting (#36, not decided yet: remove this line to drop it)
            p.playSound(p.getLocation(), "pyundlekit:boss.cm_defeat", SoundCategory.HOSTILE, 1f, 1f);
        }
        if (fight != null) {
            fight.end(BossFight.End.LEFT);
        }
        tasks.add(Bukkit.getScheduler().runTaskLater(plugin, () -> close(BossFight.End.LEFT), settings.arenaFailExitTicks));
    }

    /** The fight is over (the service has handed out rewards or the seal). */
    void onFightEnded(BossFight.End end) {
        if (closed) {
            return; // the server stopped during the death animation: everyone is home already
        }
        switch (end) {
            case KILLED -> {
                state = State.DONE;
                for (Entry e : entries.values()) {
                    if (e.respawn != null) {
                        e.respawn.cancel();
                    }
                    Player p = Bukkit.getPlayer(e.id);
                    if (p != null && e.down) {
                        e.down = false;
                        standUp(p);
                    }
                }
                int seconds = settings.arenaExitSeconds;
                for (Player p : online()) {
                    p.sendMessage(Component.text(seconds + "초 뒤 아레나에서 나갑니다. ", NamedTextColor.YELLOW).append(leaveLink()));
                }
                tasks.add(Bukkit.getScheduler().runTaskLater(plugin, () -> close(BossFight.End.KILLED), seconds * 20L));
            }
            case RESET -> close(BossFight.End.RESET);
            case SHUTDOWN -> close(BossFight.End.SHUTDOWN);
            case LEFT -> {
                if (state != State.DONE) {
                    fail("제한 시간이 지났습니다.");
                }
            }
        }
    }

    /** Everyone goes home, the blocks go away. RESET before the fight gives the seal back (the fight does it later). */
    void close(BossFight.End why) {
        if (closed) {
            return;
        }
        closed = true;
        if (state == State.OPENING) {
            for (Player p : online()) {
                loading(p, false);
            }
        }
        state = State.DONE;
        for (BukkitTask t : tasks) {
            t.cancel();
        }
        for (Entry e : entries.values()) {
            if (e.respawn != null) {
                e.respawn.cancel();
            }
        }
        if (fight != null && !fight.ended()) {
            fight.end(why == BossFight.End.SHUTDOWN ? BossFight.End.SHUTDOWN : BossFight.End.RESET);
        } else if (fight == null && why != BossFight.End.LEFT && why != BossFight.End.KILLED) {
            service.returnSeal(leader, seal);
        }
        for (UUID id : entries.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                service.sendHome(p);
            }
        }
        service.closeArena(this);
        service.returnThrown(arenaWorld.takeThrown(slot, settings.arenaRadius(), settings.arenaHeight));
        arenaWorld.clear(slot, settings.arenaRadius(), settings.arenaHeight);
    }

    // ---- read ----

    public State state() {
        return state;
    }

    public boolean has(UUID player) {
        return entries.containsKey(player);
    }

    public List<UUID> players() {
        return new ArrayList<>(entries.keySet());
    }

    public int lives(UUID player) {
        Entry e = entries.get(player);
        return e == null ? 0 : e.lives;
    }

    /** The fight is on (not counting down, not over). */
    boolean fighting() {
        return state == State.FIGHT;
    }

    public BossFight fight() {
        return fight;
    }

    /** "12:34" left, or null before the fight. */
    public String timeLeft() {
        if (fight == null) {
            return null;
        }
        int left = Math.max(0, settings.arenaTimeLimitSeconds - fightSeconds);
        return String.format("%d:%02d", left / 60, left % 60);
    }

    private List<Player> online() {
        List<Player> list = new ArrayList<>();
        for (UUID id : entries.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                list.add(p);
            }
        }
        return list;
    }

    List<String> names() {
        return entries.values().stream().map(e -> e.name).toList();
    }

    public String info() {
        StringBuilder s = new StringBuilder(String.format("#%d %s %s", slot, kind.label(), state));
        if (timeLeft() != null) {
            s.append(" 남은 ").append(timeLeft());
        }
        for (Entry e : entries.values()) {
            s.append("  ").append(e.name).append("(목숨 ").append(e.lives).append(e.down ? ", 대기" : "").append(')');
        }
        return s.toString();
    }
}
