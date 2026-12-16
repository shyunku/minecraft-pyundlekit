package dev.shyunku.pyundlekit.achievement;

import dev.shyunku.pyundlekit.PyundleKitPlugin;
import java.sql.SQLException;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

public final class LeaderboardService {
    private static final String OBJECTIVE_ID = "pyundle_score";
    private static final String SEPARATOR = ChatColor.DARK_GRAY + "------------";
    private static final List<String> ENTRIES = List.of(
        ChatColor.BLACK.toString(),
        ChatColor.DARK_BLUE.toString(),
        ChatColor.DARK_GREEN.toString(),
        ChatColor.DARK_AQUA.toString(),
        ChatColor.DARK_RED.toString(),
        ChatColor.DARK_PURPLE.toString(),
        ChatColor.GOLD.toString()
    );

    private final PyundleKitPlugin plugin;
    private final AchievementRepository repository;
    private final Map<UUID, Scoreboard> sidebars = new ConcurrentHashMap<>();

    public LeaderboardService(PyundleKitPlugin plugin, AchievementRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    public void refreshAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (plugin.isRegisteredPlayer(player)) {
                refresh(player);
                continue;
            }

            clear(player);
        }
    }

    public void refresh(Player player) {
        if (!plugin.isRegisteredPlayer(player)) {
            clear(player);
            return;
        }

        try {
            List<LeaderboardEntry> topEntries = repository.getTopLeaderboardEntries(5);
            List<LeaderboardEntry> allEntries = repository.getAllLeaderboardEntries();
            LeaderboardEntry selfEntry = repository.getLeaderboardEntry(plugin.getPlayerKey(player));
            Set<String> onlinePlayerKeys = getOnlineRegisteredPlayerKeys();
            Component title = formatTitle(onlinePlayerKeys.size(), allEntries.size());

            Scoreboard scoreboard = sidebars.computeIfAbsent(player.getUniqueId(), ignored -> Bukkit.getScoreboardManager().getNewScoreboard());
            syncRegisteredNameTags(scoreboard);
            if (!plugin.getConfig().getBoolean("leaderboard.sidebar", false)) {
                // Ranking is shown only in the client menu; keep the board for name tags only.
                Objective old = scoreboard.getObjective(OBJECTIVE_ID);
                if (old != null) {
                    old.unregister();
                }
                scoreboard.clearSlot(DisplaySlot.SIDEBAR);
                if (player.getScoreboard() != scoreboard) {
                    player.setScoreboard(scoreboard);
                }
                return;
            }
            Objective objective = scoreboard.getObjective(OBJECTIVE_ID);
            if (objective == null) {
                objective = scoreboard.registerNewObjective(OBJECTIVE_ID, "dummy", title);
                objective.setDisplaySlot(DisplaySlot.SIDEBAR);
                objective.numberFormat(NumberFormat.blank());
            } else {
                objective.displayName(title);
                objective.setDisplaySlot(DisplaySlot.SIDEBAR);
                objective.numberFormat(NumberFormat.blank());
            }

            String viewerKey = plugin.getPlayerKey(player);
            int lineIndex = 0;
            int scoreValue = ENTRIES.size();
            for (LeaderboardEntry entry : topEntries) {
                setLine(scoreboard, objective, ENTRIES.get(lineIndex), formatTopRankLine(entry, viewerKey, onlinePlayerKeys.contains(entry.playerKey())));
                objective.getScore(ENTRIES.get(lineIndex)).setScore(scoreValue--);
                lineIndex++;
            }

            setLine(scoreboard, objective, ENTRIES.get(lineIndex), SEPARATOR);
            objective.getScore(ENTRIES.get(lineIndex)).setScore(scoreValue--);
            lineIndex++;

            String myRankLine = selfEntry == null
                ? ChatColor.GRAY + "순위 정보 없음"
                : formatSelfRankLine(selfEntry);
            setLine(scoreboard, objective, ENTRIES.get(lineIndex), myRankLine);
            objective.getScore(ENTRIES.get(lineIndex)).setScore(scoreValue--);
            lineIndex++;

            for (int index = lineIndex; index < ENTRIES.size(); index++) {
                scoreboard.resetScores(ENTRIES.get(index));
                Team team = scoreboard.getTeam("line_" + index);
                if (team != null) {
                    team.prefix(net.kyori.adventure.text.Component.empty());
                    team.suffix(net.kyori.adventure.text.Component.empty());
                }
            }

            if (player.getScoreboard() != scoreboard) {
                player.setScoreboard(scoreboard);
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to refresh leaderboard: " + exception.getMessage());
        }
    }

    public void clear(Player player) {
        Scoreboard scoreboard = sidebars.remove(player.getUniqueId());
        if (scoreboard == null) {
            return;
        }

        player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }

    private Component formatTitle(int onlineCount, int totalCount) {
        return Component.text("편들 랭킹 ", NamedTextColor.WHITE)
            .append(Component.text("(", NamedTextColor.GRAY))
            .append(Component.text(Integer.toString(onlineCount), NamedTextColor.GREEN))
            .append(Component.text("/" + totalCount + ")", NamedTextColor.GRAY));
    }

    private void setLine(Scoreboard scoreboard, Objective objective, String entryKey, String line) {
        Team team = scoreboard.getTeam(teamName(entryKey));
        if (team == null) {
            team = scoreboard.registerNewTeam(teamName(entryKey));
            team.addEntry(entryKey);
        }

        team.prefix(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(line));
        if (objective.getScore(entryKey).isScoreSet()) {
            return;
        }

        objective.getScore(entryKey).setScore(0);
    }

    private void syncRegisteredNameTags(Scoreboard scoreboard) {
        Set<String> activeTeamNames = new HashSet<>();

        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (!plugin.isRegisteredPlayer(onlinePlayer)) {
                continue;
            }

            String registeredName = plugin.getRegisteredDisplayName(onlinePlayer);
            if (registeredName == null || registeredName.isBlank()) {
                continue;
            }

            String teamName = registeredPlayerTeamName(onlinePlayer.getUniqueId());
            activeTeamNames.add(teamName);

            Team team = scoreboard.getTeam(teamName);
            if (team == null) {
                team = scoreboard.registerNewTeam(teamName);
            }

            // No prefix: the client mod draws the display name on name tags itself, and a prefix would
            // also show up in death messages next to the replaced name.
            team.prefix(Component.empty());
            team.suffix(Component.empty());

            String entry = onlinePlayer.getName();
            if (!team.hasEntry(entry)) {
                for (Team existingTeam : scoreboard.getTeams()) {
                    if (existingTeam.getName().startsWith("reg_") && existingTeam.hasEntry(entry)) {
                        existingTeam.removeEntry(entry);
                    }
                }
                team.addEntry(entry);
            }
        }

        for (Team team : scoreboard.getTeams()) {
            if (team.getName().startsWith("reg_") && !activeTeamNames.contains(team.getName())) {
                team.unregister();
            }
        }
    }

    private String formatTopRankLine(LeaderboardEntry entry, String viewerKey, boolean online) {
        ChatColor rankColor = online ? getRankColor(entry.rank()) : ChatColor.DARK_GRAY;
        ChatColor nameColor = online ? getRankColor(entry.rank()) : ChatColor.DARK_GRAY;
        if (online && viewerKey.equals(entry.playerKey())) {
            nameColor = ChatColor.GREEN;
        }
        // Scores are shown only inside the Pyundle menu, not in the sidebar.
        return rankColor.toString() + entry.rank() + "위. "
            + nameColor + entry.playerName();
    }

    private String formatSelfRankLine(LeaderboardEntry entry) {
        ChatColor rankColor = getRankColor(entry.rank());
        return ChatColor.GRAY + "내 순위 "
            + rankColor + entry.rank() + "위";
    }

    private ChatColor getRankColor(int rank) {
        return switch (rank) {
            case 1 -> ChatColor.RED;
            case 2 -> ChatColor.GOLD;
            case 3 -> ChatColor.YELLOW;
            default -> ChatColor.WHITE;
        };
    }

    private String teamName(String entryKey) {
        return "line_" + Integer.toHexString(entryKey.hashCode()).replace('-', '0');
    }

    private Set<String> getOnlineRegisteredPlayerKeys() {
        Set<String> keys = new HashSet<>();
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (!plugin.isRegisteredPlayer(onlinePlayer)) {
                continue;
            }
            keys.add(plugin.getPlayerKey(onlinePlayer));
        }
        return keys;
    }

    private String registeredPlayerTeamName(UUID playerId) {
        String compactUuid = playerId.toString().replace("-", "");
        return "reg_" + compactUuid.substring(compactUuid.length() - 12);
    }
}
