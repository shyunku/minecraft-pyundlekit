package dev.shyunku.pyundlekit.boss;

import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.bukkit.event.BukkitEventApplication;
import kr.toxicity.model.api.event.ModelSpawnAtPlayerEvent;
import kr.toxicity.model.api.nms.PacketBundler;
import kr.toxicity.model.api.platform.PlatformPlayer;
import kr.toxicity.model.api.tracker.Tracker;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Keeps a boss from staying invisible for one player (#65). BetterModel sends a model in two parts: the pieces from the
 * server thread, and the item each piece shows from its own thread, which runs every 50 ms. When that thread runs just
 * before the pieces go out, the client gets the items for pieces it does not know yet and drops them, so the pieces stay
 * empty until the next hit. The items are sent once more a moment later; a client that already has them sees no change.
 */
final class ModelResend {
    private static final long DELAY_TICKS = 3;

    private ModelResend() {
    }

    static void register(JavaPlugin plugin) {
        BetterModel.eventBus().subscribe(BukkitEventApplication.of(plugin), ModelSpawnAtPlayerEvent.class, event -> {
            Tracker tracker = event.getTracker();
            PlatformPlayer player = event.getPlayer();
            Bukkit.getScheduler().runTaskLater(plugin, () -> resend(tracker, player), DELAY_TICKS);
        });
    }

    private static void resend(Tracker tracker, PlatformPlayer player) {
        if (tracker.isClosed() || !tracker.isSpawned(player) || tracker.isHide(player) || Bukkit.getPlayer(player.uuid()) == null) {
            return;
        }
        PacketBundler items = tracker.getPipeline().createBundler();
        tracker.getPipeline().forEach(bone -> bone.forceUpdate(items));
        if (items.isNotEmpty()) {
            items.send(player);
        }
    }
}
