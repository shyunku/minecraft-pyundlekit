package dev.shyunku.pyundlekit.backend;

import com.google.gson.Gson;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Collections;
import java.util.List;

/**
 * HTTP client for the optional admin backend. When the backend is disabled,
 * every call is a no-op so the plugin runs standalone.
 */
public final class BackendApiClient {
    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final Gson gson = new Gson();
    private final String backendBaseUrl;
    private final boolean enabled;

    public BackendApiClient(boolean enabled, String backendBaseUrl) {
        this.enabled = enabled;
        this.backendBaseUrl = backendBaseUrl.endsWith("/")
            ? backendBaseUrl.substring(0, backendBaseUrl.length() - 1)
            : backendBaseUrl;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void notifyPlayerEvent(String type, String playerName, String uuid, String nickname) throws IOException, InterruptedException {
        if (!enabled) {
            return;
        }
        String body = gson.toJson(new PlayerEventPayload(type, playerName, uuid, nickname));
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(backendBaseUrl + "/api/plugin/player-events"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();

        httpClient.send(request, HttpResponse.BodyHandlers.discarding());
    }

    public List<PlayerActionResponse> pullPendingPlayerActions() throws IOException, InterruptedException {
        if (!enabled) {
            return Collections.emptyList();
        }
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(backendBaseUrl + "/api/plugin/player-actions"))
            .GET()
            .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        PlayerActionsResponse payload = gson.fromJson(response.body(), PlayerActionsResponse.class);
        if (payload == null || payload.items() == null) {
            return Collections.emptyList();
        }

        return payload.items();
    }

    public List<ServerActionResponse> pullPendingServerActions() throws IOException, InterruptedException {
        if (!enabled) {
            return Collections.emptyList();
        }
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(backendBaseUrl + "/api/plugin/server-actions"))
            .GET()
            .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        ServerActionsResponse payload = gson.fromJson(response.body(), ServerActionsResponse.class);
        if (payload == null || payload.items() == null) {
            return Collections.emptyList();
        }

        return payload.items();
    }

    public void syncOnlinePlayers(List<OnlinePlayerPayload> items) throws IOException, InterruptedException {
        if (!enabled) {
            return;
        }
        String body = gson.toJson(new PlayerSnapshotPayload(items));
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(backendBaseUrl + "/api/plugin/player-snapshot"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();

        httpClient.send(request, HttpResponse.BodyHandlers.discarding());
    }

    public MemberSummaryResponse fetchMemberSummary() throws IOException, InterruptedException {
        if (!enabled) {
            return null;
        }
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(backendBaseUrl + "/api/plugin/members/summary"))
            .GET()
            .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        return gson.fromJson(response.body(), MemberSummaryResponse.class);
    }

    public List<RegisteredMemberResponse> fetchRegisteredMembers() throws IOException, InterruptedException {
        if (!enabled) {
            return Collections.emptyList();
        }
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(backendBaseUrl + "/api/plugin/members/registered"))
            .GET()
            .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        RegisteredMembersPayload payload = gson.fromJson(response.body(), RegisteredMembersPayload.class);
        if (payload == null || payload.items() == null) {
            return Collections.emptyList();
        }

        return payload.items();
    }

    public void syncServerState(ServerStatePayload payload) throws IOException, InterruptedException {
        if (!enabled) {
            return;
        }
        String body = gson.toJson(payload);
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(backendBaseUrl + "/api/plugin/server-state"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();

        httpClient.send(request, HttpResponse.BodyHandlers.discarding());
    }

    public void notifyNoticeBroadcast(String message) throws IOException, InterruptedException {
        if (!enabled) {
            return;
        }
        String body = gson.toJson(new NoticePayload(message));
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(backendBaseUrl + "/api/plugin/notices"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();

        httpClient.send(request, HttpResponse.BodyHandlers.discarding());
    }

    public void queueNotice(String message) throws IOException, InterruptedException {
        if (!enabled) {
            return;
        }
        String body = gson.toJson(new NoticePayload(message));
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(backendBaseUrl + "/api/server/notice"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();

        httpClient.send(request, HttpResponse.BodyHandlers.discarding());
    }

    public void notifyCommandExecutionResult(String requestId, String command, boolean success, String message) throws IOException, InterruptedException {
        if (!enabled) {
            return;
        }
        String body = gson.toJson(new CommandResultPayload(requestId, command, success, message));
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(backendBaseUrl + "/api/plugin/command-results"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();

        httpClient.send(request, HttpResponse.BodyHandlers.discarding());
    }

    public void notifyAchievementUpdated(String achievementId) throws IOException, InterruptedException {
        if (!enabled) {
            return;
        }
        String body = gson.toJson(new AchievementUpdatePayload(achievementId));
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(backendBaseUrl + "/api/plugin/achievements/updated"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();

        httpClient.send(request, HttpResponse.BodyHandlers.discarding());
    }

    private record PlayerEventPayload(String type, String playerName, String uuid, String nickname) {
    }

    private record NoticePayload(String message) {
    }

    private record CommandResultPayload(String requestId, String command, boolean success, String message) {
    }

    private record AchievementUpdatePayload(String achievementId) {
    }

    public record OnlinePlayerPayload(
        String playerName,
        String uuid,
        String nickname,
        String world,
        double x,
        double y,
        double z,
        double health,
        int foodLevel
    ) {
    }

    private record PlayerSnapshotPayload(List<OnlinePlayerPayload> items) {
    }

    private record RegisteredMembersPayload(List<RegisteredMemberResponse> items) {
    }

    private record ServerActionsResponse(List<ServerActionResponse> items) {
    }

    public record MemberSummaryResponse(
        int totalMembers,
        int registeredMembers,
        int unregisteredMembers,
        int codePendingMembers,
        int onlineMembers,
        int totalOnlineMembers
    ) {
    }

    public record RegisteredMemberResponse(
        String playerName,
        String uuid
    ) {
    }

    public record ServerActionResponse(
        long id,
        String actionType,
        String payload,
        String createdAt
    ) {
    }

    public record ServerStatePayload(
        String difficulty,
        java.util.Map<String, Boolean> booleanGamerules,
        java.util.Map<String, Integer> integerGamerules
    ) {
    }
}
