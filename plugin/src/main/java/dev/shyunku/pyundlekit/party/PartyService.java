package dev.shyunku.pyundlekit.party;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.OfflineMembers;
import dev.shyunku.pyundlekit.boss.ArenaWorld;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Parties for the boss arenas (#36 plan 3): invite, accept or decline, leave, kick, hand over the lead. Kept in memory
 * only (a restart breaks every party). Who disconnects leaves the party, and a party without a change of members or a boss
 * entry for some minutes breaks up (#67). Members of a party of two or more get "partyHud" twice a second. The party leader enters an arena for the whole party. Only friends can be
 * invited (arena mock round 1). Command: /파티 (/party); the menu's party tab sends the same actions.
 */
public final class PartyService implements Listener {
    public static final int MAX_SIZE = 10;
    private static final long INVITE_MILLIS = 60_000;

    /** One party: the leader first, then the others in the order they joined. */
    public static final class Party {
        private UUID leader;
        private final Set<UUID> members = new LinkedHashSet<>();
        /** The last change of the party or boss entry; too long ago breaks it up. */
        private long usedAt = System.currentTimeMillis();

        public UUID leader() {
            return leader;
        }

        public List<UUID> members() {
            return new ArrayList<>(members);
        }

        public List<Player> online() {
            List<Player> list = new ArrayList<>();
            for (UUID id : members) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    list.add(p);
                }
            }
            return list;
        }
    }

    private record Invite(UUID party, UUID from, long until) {
    }

    private final JavaPlugin plugin;
    private final Map<UUID, Party> byPlayer = new HashMap<>();
    /** Invited player -> invites, newest last. */
    private final Map<UUID, List<Invite>> invites = new HashMap<>();
    private final Map<UUID, Party> byId = new HashMap<>();
    private Runnable onChange = () -> {
    };
    /** Whether two players are friends (the social service); everyone is until it is set. */
    private BiPredicate<UUID, UUID> friends = (a, b) -> true;
    /** The name to show for a player (the social service, as on the other screens); the account name until it is set. */
    private Function<UUID, String> names = PartyService::accountName;
    private double idleMinutes = 5;
    private BukkitTask task;
    /** Players whose mod shows the party panel now. */
    private final Set<UUID> shown = new HashSet<>();

    public PartyService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        idleMinutes = plugin.getConfig().getDouble("party.idleMinutes", 5);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 10L, 10L);
        Command command = new Command("파티", "파티 초대·수락·나가기", "/파티 <초대|수락|거절|나가기|내보내기|넘기기> [이름]", List.of("party")) {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("플레이어만 쓸 수 있습니다.");
                    return true;
                }
                command(player, args);
                return true;
            }

            @Override
            public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
                if (args.length == 1) {
                    return filter(List.of("초대", "수락", "거절", "나가기", "내보내기", "넘기기", "목록"), args[0]);
                }
                if (args.length == 2) {
                    List<String> names = new ArrayList<>();
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        boolean invite = args[0].equals("초대") || args[0].equals("invite");
                        if (!invite || (sender instanceof Player me && !p.equals(me) && friends.test(me.getUniqueId(), p.getUniqueId()))) {
                            names.add(p.getName());
                        }
                    }
                    return filter(names, args[1]);
                }
                return List.of();
            }
        };
        plugin.getServer().getCommandMap().register("pyundlekit", command);
    }

    public void disable() {
        HandlerList.unregisterAll(this);
        if (task != null) {
            task.cancel();
        }
    }

    /** Called after any party change (the menu refreshes). */
    public void onChange(Runnable onChange) {
        this.onChange = onChange;
    }

    public void friendCheck(BiPredicate<UUID, UUID> friends) {
        this.friends = friends;
    }

    public void names(Function<UUID, String> names) {
        this.names = names;
    }

    public Party partyOf(UUID player) {
        return byPlayer.get(player);
    }

    /** Pending invites to this player (still valid), oldest first. */
    public List<UUID> invitesFrom(UUID player) {
        List<UUID> from = new ArrayList<>();
        for (Invite invite : valid(player)) {
            from.add(invite.from);
        }
        return from;
    }

    // ---- actions (also used by the menu) ----

    public void invite(Player from, Player to) {
        if (to == null || to.equals(from)) {
            tell(from, "초대할 사람을 찾을 수 없습니다.", NamedTextColor.RED);
            return;
        }
        Party party = byPlayer.get(from.getUniqueId());
        if (party != null && !party.leader.equals(from.getUniqueId())) {
            tell(from, "파티장만 초대할 수 있습니다.", NamedTextColor.RED);
            return;
        }
        if (!friends.test(from.getUniqueId(), to.getUniqueId())) {
            tell(from, "친구만 파티에 초대할 수 있습니다.", NamedTextColor.RED);
            return;
        }
        if (byPlayer.containsKey(to.getUniqueId())) {
            tell(from, nameOf(to.getUniqueId()) + "님은 이미 다른 파티에 있습니다.", NamedTextColor.RED);
            return;
        }
        if (party == null) {
            party = new Party();
            party.leader = from.getUniqueId();
            party.members.add(from.getUniqueId());
            byPlayer.put(from.getUniqueId(), party);
            byId.put(from.getUniqueId(), party);
        }
        if (party.members.size() >= MAX_SIZE) {
            tell(from, "파티는 " + MAX_SIZE + "명까지입니다.", NamedTextColor.RED);
            return;
        }
        party.usedAt = System.currentTimeMillis();
        UUID partyId = idOf(party);
        List<Invite> list = invites.computeIfAbsent(to.getUniqueId(), k -> new ArrayList<>());
        list.removeIf(i -> i.party.equals(partyId));
        list.add(new Invite(partyId, from.getUniqueId(), System.currentTimeMillis() + INVITE_MILLIS));
        tell(from, nameOf(to.getUniqueId()) + "님을 파티에 초대했습니다.", NamedTextColor.GREEN);
        to.sendMessage(Component.text(nameOf(from.getUniqueId()) + "님이 파티에 초대했습니다. ", NamedTextColor.YELLOW)
            .append(button("[수락]", NamedTextColor.GREEN, "/파티 수락 " + from.getName()))
            .append(Component.text(" "))
            .append(button("[거절]", NamedTextColor.RED, "/파티 거절 " + from.getName())));
        // a card at the bottom right too; M opens the party tab (arena mock round 2)
        if (plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit && kit.getMenuChannel() != null) {
            kit.getMenuChannel().toast(to, "minecraft:totem_of_undying", nameOf(from.getUniqueId()) + "님이 파티에 초대",
                "파티 탭에서 수락·거절 · 60초", "party");
        }
        onChange.run();
    }

    public void accept(Player player, String fromName) {
        Invite invite = pick(player, fromName);
        if (invite == null) {
            tell(player, "받은 파티 초대가 없습니다.", NamedTextColor.RED);
            return;
        }
        if (byPlayer.containsKey(player.getUniqueId())) {
            tell(player, "먼저 지금 파티에서 나가야 합니다.", NamedTextColor.RED);
            return;
        }
        Party party = byId.get(invite.party);
        if (party == null || party.members.isEmpty()) {
            tell(player, "그 파티는 이제 없습니다.", NamedTextColor.RED);
            invites.get(player.getUniqueId()).remove(invite);
            return;
        }
        if (party.members.size() >= MAX_SIZE) {
            tell(player, "파티가 꽉 찼습니다.", NamedTextColor.RED);
            return;
        }
        invites.remove(player.getUniqueId());
        party.members.add(player.getUniqueId());
        party.usedAt = System.currentTimeMillis();
        byPlayer.put(player.getUniqueId(), party);
        tellParty(party, nameOf(player.getUniqueId()) + "님이 파티에 들어왔습니다.", NamedTextColor.GREEN);
        onChange.run();
    }

    public void decline(Player player, String fromName) {
        Invite invite = pick(player, fromName);
        if (invite == null) {
            tell(player, "받은 파티 초대가 없습니다.", NamedTextColor.RED);
            return;
        }
        invites.get(player.getUniqueId()).remove(invite);
        tell(player, "파티 초대를 거절했습니다.", NamedTextColor.GRAY);
        Player from = Bukkit.getPlayer(invite.from);
        if (from != null) {
            tell(from, nameOf(player.getUniqueId()) + "님이 파티 초대를 거절했습니다.", NamedTextColor.GRAY);
        }
        onChange.run();
    }

    public void leave(Player player) {
        Party party = byPlayer.get(player.getUniqueId());
        if (party == null) {
            tell(player, "파티에 있지 않습니다.", NamedTextColor.RED);
            return;
        }
        remove(party, player.getUniqueId());
        tell(player, "파티에서 나왔습니다.", NamedTextColor.GRAY);
        tellParty(party, nameOf(player.getUniqueId()) + "님이 파티에서 나갔습니다.", NamedTextColor.GRAY);
        onChange.run();
    }

    public void kick(Player leader, String name) {
        Party party = byPlayer.get(leader.getUniqueId());
        if (party == null || !party.leader.equals(leader.getUniqueId())) {
            tell(leader, "파티장만 내보낼 수 있습니다.", NamedTextColor.RED);
            return;
        }
        UUID target = memberNamed(party, name);
        if (target == null || target.equals(leader.getUniqueId())) {
            tell(leader, "파티에 그 사람이 없습니다.", NamedTextColor.RED);
            return;
        }
        remove(party, target);
        Player p = Bukkit.getPlayer(target);
        if (p != null) {
            tell(p, "파티에서 내보내졌습니다.", NamedTextColor.RED);
        }
        tellParty(party, nameOf(target) + "님을 파티에서 내보냈습니다.", NamedTextColor.GRAY);
        onChange.run();
    }

    public void promote(Player leader, String name) {
        Party party = byPlayer.get(leader.getUniqueId());
        if (party == null || !party.leader.equals(leader.getUniqueId())) {
            tell(leader, "파티장만 넘길 수 있습니다.", NamedTextColor.RED);
            return;
        }
        UUID target = memberNamed(party, name);
        if (target == null || target.equals(leader.getUniqueId())) {
            tell(leader, "파티에 그 사람이 없습니다.", NamedTextColor.RED);
            return;
        }
        setLeader(party, target);
        tellParty(party, nameOf(target) + "님이 파티장이 되었습니다.", NamedTextColor.YELLOW);
        onChange.run();
    }

    // ---- menu ----

    /** A party-tab button: a = invite, accept, decline, leave, kick, promote; target = the other player's UUID. */
    public void handleMenu(Player player, JsonObject payload) {
        String action = payload.has("a") ? payload.get("a").getAsString() : "";
        UUID target = null;
        try {
            target = payload.has("target") ? UUID.fromString(payload.get("target").getAsString()) : null;
        } catch (IllegalArgumentException ignored) {
            // bad target: the actions below say so
        }
        String name = target == null ? "" : accountName(target);
        switch (action) {
            case "invite" -> invite(player, target == null ? null : Bukkit.getPlayer(target));
            case "accept" -> accept(player, target == null ? null : name);
            case "decline" -> decline(player, target == null ? null : name);
            case "leave" -> leave(player);
            case "kick" -> kick(player, name);
            case "promote" -> promote(player, name);
            default -> {
            }
        }
    }

    /**
     * The party tab: my party (leader first), invites waiting for my answer, and my friends with what an invite to
     * them would do. friendKeys are my friends' UUIDs.
     */
    public JsonObject buildSnapshot(Player player, Set<String> friendKeys) {
        UUID me = player.getUniqueId();
        Party party = byPlayer.get(me);
        JsonObject out = new JsonObject();
        out.addProperty("max", MAX_SIZE);
        out.addProperty("role", party == null ? "none" : party.leader.equals(me) ? "leader" : "member");
        JsonArray members = new JsonArray();
        if (party != null) {
            for (UUID id : party.members) {
                JsonObject row = new JsonObject();
                row.addProperty("u", id.toString());
                row.addProperty("n", nameOf(id));
                row.addProperty("online", Bukkit.getPlayer(id) != null);
                row.addProperty("leader", id.equals(party.leader));
                members.add(row);
            }
        }
        out.add("members", members);
        long now = System.currentTimeMillis();
        JsonArray received = new JsonArray();
        for (Invite invite : valid(me)) {
            Party from = byId.get(invite.party);
            JsonObject row = new JsonObject();
            row.addProperty("u", invite.from.toString());
            row.addProperty("n", nameOf(invite.from));
            row.addProperty("size", from == null ? 1 : from.members.size());
            row.addProperty("left", Math.max(1, (invite.until - now + 999) / 1000));
            received.add(row);
        }
        out.add("invites", received);
        UUID partyId = party == null ? null : idOf(party);
        JsonArray friendRows = new JsonArray();
        for (String key : friendKeys) {
            UUID id;
            try {
                id = UUID.fromString(key);
            } catch (IllegalArgumentException exception) {
                continue;
            }
            if (party != null && party.members.contains(id)) {
                continue;
            }
            JsonObject row = new JsonObject();
            row.addProperty("u", key);
            row.addProperty("n", nameOf(id));
            row.addProperty("online", Bukkit.getPlayer(id) != null);
            if (byPlayer.containsKey(id)) {
                row.addProperty("busy", true);
            }
            if (partyId != null) {
                for (Invite invite : valid(id)) {
                    if (invite.party.equals(partyId)) {
                        row.addProperty("invited", Math.max(1, (invite.until - now + 999) / 1000));
                    }
                }
            }
            friendRows.add(row);
        }
        out.add("friends", friendRows);
        return out;
    }

    // ---- command ----

    private void command(Player player, String[] args) {
        String sub = args.length == 0 ? "목록" : args[0];
        String name = args.length >= 2 ? args[1] : null;
        switch (sub) {
            case "초대", "invite" -> invite(player, name == null ? null : Bukkit.getPlayerExact(name));
            case "수락", "accept" -> accept(player, name);
            case "거절", "decline" -> decline(player, name);
            case "나가기", "leave" -> leave(player);
            case "내보내기", "kick" -> kick(player, name == null ? "" : name);
            case "넘기기", "promote" -> promote(player, name == null ? "" : name);
            default -> list(player);
        }
    }

    private void list(Player player) {
        Party party = byPlayer.get(player.getUniqueId());
        if (party == null) {
            tell(player, "파티에 있지 않습니다. /파티 초대 <이름> 으로 파티를 만듭니다.", NamedTextColor.GRAY);
            return;
        }
        StringBuilder line = new StringBuilder("파티 (" + party.members.size() + "명): ");
        boolean first = true;
        for (UUID id : party.members) {
            line.append(first ? "" : ", ").append(nameOf(id)).append(id.equals(party.leader) ? " (파티장)" : "")
                .append(Bukkit.getPlayer(id) == null ? " (접속 안 함)" : "");
            first = false;
        }
        tell(player, line.toString(), NamedTextColor.YELLOW);
    }

    // ---- keeping it tidy ----

    /** Leaving the game is leaving the party (owner 2026-12-23, #67). */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        shown.remove(id);
        Party party = byPlayer.get(id);
        if (party == null) {
            return;
        }
        tellParty(party, nameOf(id) + "님이 접속을 끊어 파티에서 나갔습니다.", NamedTextColor.GRAY);
        remove(party, id);
        onChange.run();
    }

    /** A boss is about to be entered: the party counts as used. */
    public void used(UUID player) {
        Party party = byPlayer.get(player);
        if (party != null) {
            party.usedAt = System.currentTimeMillis();
        }
    }

    /** Whether a party last used then is broken up now; 0 minutes = never. */
    static boolean idle(long usedAt, long now, double minutes) {
        return minutes > 0 && now - usedAt >= minutes * 60_000;
    }

    /** The party as one member sees it: themselves first, then the others in the party's order. */
    static List<UUID> seenBy(List<UUID> members, UUID viewer) {
        List<UUID> list = new ArrayList<>(members);
        if (list.remove(viewer)) {
            list.add(0, viewer);
        }
        return list;
    }

    private void tick() {
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Party party : new ArrayList<>(byId.values())) {
            List<Player> online = party.online();
            if (online.stream().anyMatch(p -> ArenaWorld.is(p.getWorld()))) {
                party.usedAt = now; // the time starts when the arena is over
            } else if (idle(party.usedAt, now, idleMinutes)) {
                tellParty(party, "한동안 파티원 변경이나 보스 입장이 없어 파티가 해산되었습니다.", NamedTextColor.GRAY);
                party.members.forEach(byPlayer::remove);
                party.members.clear();
                byId.values().removeIf(p -> p == party);
                changed = true;
            }
        }
        if (changed) {
            onChange.run();
        }
        sendHud();
    }

    /** The party panel and the red names of the mod: everybody's health, and the world of those who are elsewhere. */
    private void sendHud() {
        if (!(plugin instanceof dev.shyunku.pyundlekit.PyundleKitPlugin kit) || kit.getMenuChannel() == null) {
            return;
        }
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Party party = byPlayer.get(viewer.getUniqueId());
            boolean show = party != null && party.members.size() > 1 && kit.getMenuChannel().hasMod(viewer);
            if (!show && !shown.remove(viewer.getUniqueId())) {
                continue;
            }
            JsonArray rows = new JsonArray();
            if (show) {
                shown.add(viewer.getUniqueId());
                for (UUID id : seenBy(party.members(), viewer.getUniqueId())) {
                    Player p = Bukkit.getPlayer(id);
                    if (p == null) {
                        continue;
                    }
                    JsonObject row = new JsonObject();
                    row.addProperty("u", id.toString());
                    row.addProperty("n", nameOf(id));
                    row.addProperty("hp", p.isDead() ? 0 : p.getHealth());
                    row.addProperty("maxHp", p.getAttribute(Attribute.MAX_HEALTH).getValue());
                    if (!p.getWorld().equals(viewer.getWorld())) {
                        row.addProperty("w", worldName(p.getWorld()));
                    }
                    rows.add(row);
                }
            }
            JsonObject m = new JsonObject();
            m.addProperty("t", "partyHud");
            m.add("party", rows);
            kit.getMenuChannel().sendRaw(viewer, m);
        }
    }

    private static String worldName(World world) {
        if (ArenaWorld.is(world)) {
            return "보스 아레나";
        }
        return switch (world.getEnvironment()) {
            case NETHER -> "네더";
            case THE_END -> "엔드";
            default -> "오버월드";
        };
    }

    private void remove(Party party, UUID who) {
        party.usedAt = System.currentTimeMillis();
        party.members.remove(who);
        byPlayer.remove(who);
        if (party.members.size() <= 1) {
            // a party of one is no party
            for (UUID m : party.members) {
                byPlayer.remove(m);
                Player p = Bukkit.getPlayer(m);
                if (p != null) {
                    tell(p, "파티가 해산되었습니다.", NamedTextColor.GRAY);
                }
            }
            party.members.clear();
            byId.values().removeIf(p -> p == party);
            return;
        }
        if (party.leader.equals(who)) {
            UUID next = party.members.iterator().next();
            for (UUID m : party.members) {
                if (Bukkit.getPlayer(m) != null) {
                    next = m;
                    break;
                }
            }
            setLeader(party, next);
            tellParty(party, nameOf(next) + "님이 파티장이 되었습니다.", NamedTextColor.YELLOW);
        }
    }

    private void setLeader(Party party, UUID leader) {
        party.leader = leader;
        party.usedAt = System.currentTimeMillis();
        // the leader is listed first
        List<UUID> rest = new ArrayList<>(party.members);
        rest.remove(leader);
        party.members.clear();
        party.members.add(leader);
        party.members.addAll(rest);
    }

    private UUID idOf(Party party) {
        for (Map.Entry<UUID, Party> e : byId.entrySet()) {
            if (e.getValue() == party) {
                return e.getKey();
            }
        }
        UUID id = UUID.randomUUID();
        byId.put(id, party);
        return id;
    }

    private List<Invite> valid(UUID player) {
        List<Invite> list = invites.get(player);
        if (list == null) {
            return List.of();
        }
        long now = System.currentTimeMillis();
        list.removeIf(i -> i.until < now || !byId.containsKey(i.party));
        return list;
    }

    private Invite pick(Player player, String fromName) {
        List<Invite> list = valid(player.getUniqueId());
        if (list.isEmpty()) {
            return null;
        }
        if (fromName == null) {
            return list.get(list.size() - 1);
        }
        UUID from = named(list.stream().map(Invite::from).toList(), fromName);
        return list.stream().filter(invite -> invite.from.equals(from)).findFirst().orElse(null);
    }

    private UUID memberNamed(Party party, String name) {
        return named(party.members, name);
    }

    /** Who a command means: the account name, which nobody shares, or else the name that is shown. */
    private UUID named(Collection<UUID> ids, String name) {
        for (UUID id : ids) {
            if (accountName(id).equalsIgnoreCase(name)) {
                return id;
            }
        }
        for (UUID id : ids) {
            if (nameOf(id).equalsIgnoreCase(name)) {
                return id;
            }
        }
        return null;
    }

    private String nameOf(UUID id) {
        return names.apply(id);
    }

    private static String accountName(UUID id) {
        String name = OfflineMembers.name(id);
        return name == null ? id.toString().substring(0, 8) : name;
    }

    private static void tell(Player p, String text, NamedTextColor color) {
        p.sendMessage(Component.text(text, color));
    }

    private static void tellParty(Party party, String text, NamedTextColor color) {
        for (Player p : party.online()) {
            tell(p, text, color);
        }
    }

    private static Component button(String text, NamedTextColor color, String command) {
        return Component.text(text, color).clickEvent(ClickEvent.runCommand(command))
            .hoverEvent(HoverEvent.showText(Component.text(command, NamedTextColor.GRAY)));
    }

    private static List<String> filter(List<String> options, String prefix) {
        List<String> out = new ArrayList<>();
        for (String o : options) {
            if (o.toLowerCase().startsWith(prefix.toLowerCase())) {
                out.add(o);
            }
        }
        return out;
    }
}
