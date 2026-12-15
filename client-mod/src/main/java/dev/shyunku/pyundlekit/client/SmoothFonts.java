package dev.shyunku.pyundlekit.client;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Glyph sheet views of the mod's own TTF fonts, which GUI text samples with a linear filter. */
public final class SmoothFonts {
    private static final Set<Object> VIEWS = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));

    private SmoothFonts() {
    }

    public static void add(Object view) {
        if (view != null) {
            VIEWS.add(view);
        }
    }

    public static boolean has(Object view) {
        return VIEWS.contains(view);
    }
}
