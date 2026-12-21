package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;

/**
 * Elite mobs in view (#36 plan 2.4). The server sends {"t":"elite","id":entity id,"k":kind} when one comes into
 * view and "k":"" when it leaves; their renderers then draw the elite skin (textures/entity/elite/&lt;kind&gt;.png).
 */
public final class Elites {
    private static final Map<Integer, String> KINDS = new ConcurrentHashMap<>();
    private static final Map<String, Identifier> TEXTURES = new ConcurrentHashMap<>();

    private Elites() {
    }

    public static void handle(JsonObject m) {
        if (!m.has("id")) {
            return;
        }
        int id = m.get("id").getAsInt();
        String kind = m.has("k") ? m.get("k").getAsString() : "";
        if (kind.isEmpty()) {
            KINDS.remove(id);
        } else {
            KINDS.put(id, kind);
        }
    }

    public static void clear() {
        KINDS.clear();
    }

    public static String kindOf(int entityId) {
        return KINDS.get(entityId);
    }

    public static Identifier texture(String kind) {
        return TEXTURES.computeIfAbsent(kind,
            k -> Identifier.fromNamespaceAndPath("pyundlekit", "textures/entity/elite/" + k + ".png"));
    }
}
