package dev.shyunku.pyundlekit.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

/**
 * Optional bridge to Simple Voice Chat (mod id "voicechat"), used by the voice settings tab
 * (docs/designs/previous/pc-0.2.0-voice-settings-mock.html).
 *
 * <p>SVC's public client API is read-only, so changing settings goes through its internal
 * classes by reflection. Nothing here links against SVC at compile time: when SVC is missing
 * the tab is hidden, and when an internal member is missing (after an SVC update) each
 * method returns null / false and the menu hides just that row.
 */
public final class VoiceChatBridge {
    private static final String PKG = "de.maxhenkel.voicechat.";
    private static Boolean loaded;

    private VoiceChatBridge() {
    }

    /** True when SVC is installed; the voice tab is shown only then. */
    public static boolean available() {
        if (loaded == null) {
            loaded = Boolean.getBoolean("pyundlekit.test.voiceTab") || FabricLoader.getInstance().isModLoaded("voicechat");
        }
        return loaded;
    }

    // ------------------------------------------------------------ player state

    private static Object stateManager() {
        try {
            return Class.forName(PKG + "voice.client.ClientManager").getMethod("getPlayerStateManager").invoke(null);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }

    private static Boolean stateFlag(String getter) {
        Object manager = stateManager();
        if (manager == null) {
            return null;
        }
        try {
            return (Boolean) manager.getClass().getMethod(getter).invoke(manager);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static boolean setStateFlag(String setter, boolean value) {
        Object manager = stateManager();
        if (manager == null) {
            return false;
        }
        try {
            manager.getClass().getMethod(setter, boolean.class).invoke(manager, value);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** Connected to the voice server; null when unknown. */
    public static Boolean connected() {
        Boolean disconnected = stateFlag("isDisconnected");
        return disconnected == null ? null : !disconnected;
    }

    /** Microphone on (not muted); null when unknown. */
    public static Boolean micOn() {
        Boolean muted = stateFlag("isMuted");
        return muted == null ? null : !muted;
    }

    public static boolean setMicOn(boolean on) {
        return setStateFlag("setMuted", !on);
    }

    /** Hearing other players (voice chat not disabled); null when unknown. */
    public static Boolean soundOn() {
        Boolean disabled = stateFlag("isDisabled");
        return disabled == null ? null : !disabled;
    }

    public static boolean setSoundOn(boolean on) {
        return setStateFlag("setDisabled", !on);
    }

    /**
     * True until the player finishes SVC's first-run setup (microphone, speaker, talk key).
     * Until then SVC keeps voice chat off and ignores the toggles; null when unknown.
     */
    public static Boolean onboarding() {
        try {
            return (Boolean) Class.forName(PKG + "gui.onboarding.OnboardingManager").getMethod("isOnboarding").invoke(null);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }

    /** SVC's first-run setup screen, returning to parent when done. */
    public static Screen onboardingScreen(Screen parent) {
        try {
            return (Screen) Class.forName(PKG + "gui.onboarding.OnboardingManager")
                .getMethod("getOnboardingScreen", Screen.class).invoke(null, parent);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }

    // ------------------------------------------------------------ client config

    private static Object configEntry(String name) {
        try {
            Object config = Class.forName(PKG + "VoicechatClient").getField("CLIENT_CONFIG").get(null);
            if (config == null) {
                return null;
            }
            Field field = config.getClass().getField(name);
            return field.get(config);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }

    private static Object entryGet(Object entry) {
        try {
            return entry.getClass().getMethod("get").invoke(entry);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static boolean entrySet(Object entry, Object value) {
        try {
            Method set = entry.getClass().getMethod("set", Object.class);
            set.invoke(entry, value);
            entry.getClass().getMethod("save").invoke(entry);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** True for push-to-talk, false for voice activation; null when unknown. */
    public static Boolean pushToTalk() {
        Object entry = configEntry("microphoneActivationType");
        Object value = entry == null ? null : entryGet(entry);
        return value instanceof Enum<?> type ? "PTT".equals(type.name()) : null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean setPushToTalk(boolean ptt) {
        Object entry = configEntry("microphoneActivationType");
        if (entry == null) {
            return false;
        }
        try {
            Class enumType = Class.forName(PKG + "voice.client.MicrophoneActivationType");
            return entrySet(entry, Enum.valueOf(enumType, ptt ? "PTT" : "VOICE"));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return false;
        }
    }

    /** Other players' volume as a multiplier (SVC range 0..3, 1 = 100%); null when unknown. */
    public static Double volume() {
        Object entry = configEntry("voiceChatVolume");
        return entry != null && entryGet(entry) instanceof Double value ? value : null;
    }

    public static boolean setVolume(double value) {
        Object entry = configEntry("voiceChatVolume");
        return entry != null && entrySet(entry, Math.max(0D, Math.min(3D, value)));
    }

    // ------------------------------------------------------------ keys and screens

    /** SVC's push-to-talk key binding, listed in vanilla key settings. */
    public static KeyMapping pushToTalkKey() {
        try {
            Object key = Class.forName(PKG + "voice.client.KeyEvents").getField("KEY_PTT").get(null);
            return key instanceof KeyMapping mapping ? mapping : null;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }

    /** SVC's own settings screen (devices, mic test, sensitivity, noise suppression...). */
    public static Screen settingsScreen(Screen parent) {
        try {
            return (Screen) Class.forName(PKG + "gui.VoiceChatSettingsScreen").getConstructor(Screen.class).newInstance(parent);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }

    /** SVC's main screen (per-player volume, groups). */
    public static Screen mainScreen() {
        try {
            return (Screen) Class.forName(PKG + "gui.VoiceChatScreen").getConstructor().newInstance();
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }
}
