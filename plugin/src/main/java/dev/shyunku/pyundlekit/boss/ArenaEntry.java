package dev.shyunku.pyundlekit.boss;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.menu.MenuChannel;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Asking before an arena (#36 arena mock round 2). The one who used the seal gets the entry window; with a party,
 * pressing enter shows every member a ready window, and the party goes only when all of them press ready within
 * {@link #READY_SECONDS}. Anyone saying no, leaving or running out of time cancels it for all. The seal is used only
 * when the party actually goes. Players with the client mod get windows ("arenaAsk"); others get chat buttons.
 */
final class ArenaEntry {
    static final int READY_SECONDS = 20;
    private static final int CONFIRM_SECONDS = 60;

    private final class Pending {
        final long id;
        final UUID leader;
        final BossKind kind;
        final List<UUID> members;
        final Set<UUID> ready = new LinkedHashSet<>();
        boolean readyStage;
        BukkitTask timeout;

        Pending(long id, UUID leader, BossKind kind, List<UUID> members) {
            this.id = id;
            this.leader = leader;
            this.kind = kind;
            this.members = members;
        }
    }

    private final JavaPlugin plugin;
    private final java.util.function.Supplier<BossSettings> settings;
    /** Goes ahead with the players who were asked; the caller checks again and takes the seal. */
    interface Go {
        void go(Player leader, BossKind kind, List<UUID> asked);
    }

    private final Go go;
    private final Map<Long, Pending> pending = new HashMap<>();
    private long nextId = 1;

    ArenaEntry(JavaPlugin plugin, java.util.function.Supplier<BossSettings> settings, Go go) {
        this.plugin = plugin;
        this.settings = settings;
        this.go = go;
    }

    /** The seal was used: asks the leader. who is the leader and the party members who would come along. */
    void ask(Player leader, BossKind kind, List<Player> who) {
        Pending old = of(leader.getUniqueId());
        if (old != null) {
            cancel(old, null);
        }
        List<UUID> ids = new ArrayList<>();
        for (Player p : who) {
            ids.add(p.getUniqueId());
        }
        if (!ids.contains(leader.getUniqueId())) {
            ids.addFirst(leader.getUniqueId());
        }
        Pending p = new Pending(nextId++, leader.getUniqueId(), kind, ids);
        pending.put(p.id, p);
        p.timeout = Bukkit.getScheduler().runTaskLater(plugin, () -> cancel(p, null), CONFIRM_SECONDS * 20L);
        show(leader, p, "leader");
    }

    /** Those of the party (as it is now) who were asked: whoever joined it since has not said yes. */
    static List<Player> asked(List<Player> party, List<UUID> asked) {
        return party.stream().filter(p -> asked.contains(p.getUniqueId())).toList();
    }

    /** An answer from a window ("arena" message: a = enter, ready, cancel; id). */
    void answer(Player player, JsonObject payload) {
        long id = payload.has("id") ? payload.get("id").getAsLong() : -1;
        String a = payload.has("a") ? payload.get("a").getAsString() : "";
        Pending p = pending.get(id);
        if (p == null || !p.members.contains(player.getUniqueId())) {
            close(player, id);
            return;
        }
        switch (a) {
            case "enter" -> enter(player, p);
            case "ready" -> ready(player, p);
            default -> cancel(p, player.getUniqueId().equals(p.leader) && !p.readyStage ? null
                : BossService.nameOf(plugin, player.getUniqueId()) + "님이 입장을 취소했습니다.");
        }
    }

    /** Someone left the game: a pending entry that waits on them is off. */
    void onQuit(Player player) {
        for (Pending p : new ArrayList<>(pending.values())) {
            if (p.members.contains(player.getUniqueId())) {
                cancel(p, p.readyStage || !player.getUniqueId().equals(p.leader) ? BossService.nameOf(plugin, player.getUniqueId()) + "님이 게임을 나가 입장이 취소되었습니다." : null);
            }
        }
    }

    private void enter(Player player, Pending p) {
        if (!player.getUniqueId().equals(p.leader) || p.readyStage) {
            return;
        }
        if (p.members.size() == 1) {
            finish(p);
            return;
        }
        p.readyStage = true;
        p.ready.add(p.leader);
        p.timeout.cancel();
        p.timeout = Bukkit.getScheduler().runTaskLater(plugin,
            () -> cancel(p, "시간 안에 준비하지 않은 사람이 있어 입장이 취소되었습니다."), READY_SECONDS * 20L);
        for (UUID id : p.members) {
            Player m = Bukkit.getPlayer(id);
            if (m == null) {
                cancel(p, "파티원이 접속해 있지 않아 입장이 취소되었습니다.");
                return;
            }
            if (!id.equals(p.leader)) {
                show(m, p, "member");
            }
        }
        update(p);
    }

    private void ready(Player player, Pending p) {
        if (!p.readyStage || !p.ready.add(player.getUniqueId())) {
            return;
        }
        if (p.ready.containsAll(p.members)) {
            finish(p);
        } else {
            update(p);
        }
    }

    private void finish(Pending p) {
        drop(p);
        for (UUID id : p.members) {
            Player m = Bukkit.getPlayer(id);
            if (m != null) {
                close(m, p.id);
            }
        }
        Player leader = Bukkit.getPlayer(p.leader);
        if (leader != null) {
            go.go(leader, p.kind, p.members);
        }
    }

    /** why null: quietly (the leader closed the first window). */
    private void cancel(Pending p, String why) {
        if (pending.get(p.id) != p) {
            return;
        }
        drop(p);
        for (UUID id : p.members) {
            Player m = Bukkit.getPlayer(id);
            if (m == null) {
                continue;
            }
            close(m, p.id);
            if (why != null) {
                m.sendMessage(Component.text(why, NamedTextColor.GRAY));
            } else if (id.equals(p.leader)) {
                m.sendMessage(Component.text("입장을 취소했습니다.", NamedTextColor.GRAY));
            }
        }
    }

    private void drop(Pending p) {
        pending.remove(p.id);
        if (p.timeout != null) {
            p.timeout.cancel();
        }
    }

    private Pending of(UUID leader) {
        for (Pending p : pending.values()) {
            if (p.leader.equals(leader)) {
                return p;
            }
        }
        return null;
    }

    // ---- what the players see ----

    private MenuChannel channel() {
        return plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit ? kit.getMenuChannel() : null;
    }

    private boolean mod(Player p) {
        MenuChannel c = channel();
        return c != null && c.hasMod(p);
    }

    /** role: leader (enter / cancel) or member (ready / cancel). */
    private void show(Player p, Pending pend, String role) {
        if (mod(p)) {
            JsonObject m = window(pend);
            m.addProperty("t", "arenaAsk");
            m.addProperty("role", role);
            channel().sendRaw(p, m);
            return;
        }
        boolean leader = role.equals("leader");
        ClickCallback.Options once = ClickCallback.Options.builder().uses(1)
            .lifetime(Duration.ofSeconds(leader ? CONFIRM_SECONDS : READY_SECONDS)).build();
        Component yes = Component.text(leader ? "[입장]" : "[준비]", NamedTextColor.GREEN)
            .clickEvent(ClickEvent.callback(a -> answerLater(a, pend.id, leader ? "enter" : "ready"), once));
        Component no = Component.text("[취소]", NamedTextColor.GRAY)
            .clickEvent(ClickEvent.callback(a -> answerLater(a, pend.id, "cancel"), once));
        int n = pend.members.size();
        String line = leader
            ? pend.kind.label() + " 아레나에 " + (n == 1 ? "혼자" : "파티 " + n + "명이") + " 들어갑니다. 인장 1개를 씁니다. "
            : BossService.nameOf(plugin, pend.leader) + "님이 " + pend.kind.label() + " 아레나에 들어가려 합니다. "
                + READY_SECONDS + "초 안에 준비해 주세요. ";
        p.sendMessage(Component.text(line, NamedTextColor.YELLOW).append(yes).append(Component.text(" ")).append(no));
    }

    private void answerLater(net.kyori.adventure.audience.Audience audience, long id, String a) {
        if (audience instanceof Player p) {
            JsonObject m = new JsonObject();
            m.addProperty("id", id);
            m.addProperty("a", a);
            Bukkit.getScheduler().runTask(plugin, () -> answer(p, m));
        }
    }

    private JsonObject window(Pending p) {
        JsonObject m = new JsonObject();
        m.addProperty("id", p.id);
        m.addProperty("boss", p.kind.id());
        m.addProperty("name", p.kind.label());
        m.addProperty("color", p.kind.mood());
        m.addProperty("lives", settings.get().arenaLives);
        m.addProperty("minutes", Math.max(1, settings.get().arenaTimeLimitSeconds / 60));
        m.addProperty("readySeconds", READY_SECONDS);
        m.addProperty("leader", BossService.nameOf(plugin, p.leader));
        JsonArray members = new JsonArray();
        for (UUID id : p.members) {
            JsonObject row = new JsonObject();
            row.addProperty("u", id.toString());
            row.addProperty("n", BossService.nameOf(plugin, id));
            row.addProperty("leader", id.equals(p.leader));
            row.addProperty("ready", p.ready.contains(id));
            members.add(row);
        }
        m.add("members", members);
        m.addProperty("stage", p.readyStage ? "ready" : "confirm");
        return m;
    }

    /** Everyone's window shows who is ready. */
    private void update(Pending p) {
        for (UUID id : p.members) {
            Player m = Bukkit.getPlayer(id);
            if (m != null && mod(m)) {
                JsonObject msg = window(p);
                msg.addProperty("t", "arenaAsk");
                msg.addProperty("role", id.equals(p.leader) ? "leader" : "member");
                msg.addProperty("update", true);
                channel().sendRaw(m, msg);
            }
        }
    }

    private void close(Player p, long id) {
        if (mod(p)) {
            JsonObject m = new JsonObject();
            m.addProperty("t", "arenaAsk");
            m.addProperty("id", id);
            m.addProperty("close", true);
            channel().sendRaw(p, m);
        }
    }
}
