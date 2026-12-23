package dev.shyunku.pyundlekit.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import net.fabricmc.loader.api.FabricLoader;

/** Personal settings from the menu's settings tab, saved in config/pyundlekit-client.json. */
public final class ClientSettings {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientSettings instance;

    /** auto, small, normal, large */
    public String menuSize = "auto";
    /** Panel background opacity in percent (30..100). */
    public int opacity = 90;
    public boolean netherStar = true;
    /** Other players' server-first unlocks in chat. */
    public boolean achievementAlerts = true;
    /** My own unlocks as a card at the top right (off: a chat line, as before 0.4.1). */
    public boolean achievementToast = true;
    public boolean shareAlerts = true;
    public boolean joinQuitAlerts = true;
    public boolean navArriveAlerts = true;
    /** 0.4.0 compass strip at the top of the screen. */
    public boolean compassStrip = true;
    public boolean friendMarkers = true;
    public boolean navFlag = true;
    public boolean aimMenu = true;
    /** #33 location pings: mine and friends' on screen. */
    public boolean pingShow = true;
    /** Ping input: "alt" (Alt + left click) or "wheel" (mouse wheel click). */
    public String pingKey = "alt";
    /** Ping sound volume in percent (0 = off). */
    public int pingVolume = 70;
    /** Set once the old End default of the menu key has been moved to M. */
    public boolean menuKeyFixed;
    /** Set once the menu key has been moved from M to Tab (0.4.1). */
    public boolean menuKeyTab;

    public static ClientSettings get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("pyundlekit-client.json");
    }

    private static ClientSettings load() {
        try {
            Path path = file();
            if (Files.exists(path)) {
                ClientSettings loaded = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), ClientSettings.class);
                if (loaded != null) {
                    loaded.normalize();
                    return loaded;
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // fall back to defaults
        }
        return new ClientSettings();
    }

    private void normalize() {
        if (!java.util.List.of("auto", "small", "normal", "large").contains(menuSize)) {
            menuSize = "auto";
        }
        opacity = Math.max(30, Math.min(100, opacity));
        if (!"wheel".equals(pingKey)) {
            pingKey = "alt";
        }
        pingVolume = Math.max(0, Math.min(100, pingVolume));
    }

    /** Written beside the file and then put in its place, so the game or the PC going off meanwhile leaves the old file whole. */
    public void save() {
        normalize();
        Path path = file();
        Path next = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(next, GSON.toJson(this), StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE, StandardOpenOption.DSYNC);
            Files.move(next, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
            // settings still apply for this session
        }
    }

    /** Tells the server the parts it applies (alerts, nether star). */
    public void sendToServer() {
        JsonObject message = new JsonObject();
        message.addProperty("t", "prefs");
        message.addProperty("netherStar", netherStar);
        message.addProperty("achievement", achievementAlerts);
        message.addProperty("achievementToast", true);
        message.addProperty("share", shareAlerts);
        message.addProperty("joinQuit", joinQuitAlerts);
        message.addProperty("navArrive", navArriveAlerts);
        PyundleKitClient.send(message);
    }
}
