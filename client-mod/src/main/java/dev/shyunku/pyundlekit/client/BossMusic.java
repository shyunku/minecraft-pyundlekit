package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

/**
 * Boss fight music (#36): the arena HUD message names the track ("bgm": "gk", "p3": true for phase 3). It loops in
 * the music category while the fight runs, vanilla music stays quiet, phase 3 crossfades to the _p3 track, and the
 * music fades out when the fight ends or the HUD messages stop (kill, fail, leaving).
 */
public final class BossMusic {
    private static final int FADE_TICKS = 30;
    private static final long HUD_TIMEOUT_MS = 1500;

    private static String wanted;
    private static long lastAt;
    private static final List<Track> tracks = new ArrayList<>();

    private BossMusic() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(BossMusic::tick);
    }

    /** From every arenaHud message. */
    public static void handle(JsonObject m) {
        lastAt = System.currentTimeMillis();
        if (m.has("bgm")) {
            boolean p3 = m.has("p3") && m.get("p3").getAsBoolean();
            wanted = "boss.bgm_" + m.get("bgm").getAsString() + (p3 ? "_p3" : "");
        } else {
            wanted = null;
        }
    }

    /** True while boss music plays or fades: vanilla music waits. */
    public static boolean playing() {
        return !tracks.isEmpty();
    }

    /** The track that is not fading out, for tests. */
    public static String current() {
        for (Track t : tracks) {
            if (!t.leaving) {
                return t.name;
            }
        }
        return null;
    }

    private static void tick(Minecraft client) {
        String target = wanted;
        if (client.level == null || System.currentTimeMillis() - lastAt > HUD_TIMEOUT_MS) {
            target = null;
        }
        boolean have = false;
        for (Track t : tracks) {
            if (!t.leaving && !t.name.equals(target)) {
                t.leaving = true;
            }
            if (!t.leaving) {
                have = true;
            }
        }
        if (target != null && !have) {
            if (tracks.isEmpty()) {
                client.getMusicManager().stopPlaying();
            }
            Track t = new Track(target);
            tracks.add(t);
            var result = client.getSoundManager().play(t);
            org.slf4j.LoggerFactory.getLogger("pyundlekit/music").info("[BossMusic] {} -> {} (music {}, master {})", target, result,
                client.options.getSoundSourceVolume(SoundSource.MUSIC), client.options.getSoundSourceVolume(SoundSource.MASTER));
        }
        // the fade runs here, not in the sound's own tick, so a track that never started still goes away
        for (Track t : tracks) {
            t.step();
            if (t.done) {
                client.getSoundManager().stop(t);
            }
        }
        tracks.removeIf(t -> t.done);
    }

    private static final class Track extends AbstractTickableSoundInstance {
        final String name;
        boolean leaving;
        boolean done;
        private int level;

        Track(String name) {
            super(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("pyundlekit", name)),
                SoundSource.MUSIC, RandomSource.create());
            this.name = name;
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.001f;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
        }

        void step() {
            level += leaving ? -1 : 1;
            if (level > FADE_TICKS) {
                level = FADE_TICKS;
            }
            if (level <= 0 && leaving) {
                done = true;
                return;
            }
            volume = Math.max(0.001f, level / (float) FADE_TICKS);
        }
    }
}
