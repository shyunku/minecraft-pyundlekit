package dev.shyunku.pyundlekit.client;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/**
 * Draws an item as a black silhouette. GUI items are first rendered into the item atlas (an
 * off-screen texture) and then copied to the screen with a premultiplied-alpha blit; marked items
 * get a black blit colour, which keeps the item's alpha and turns every pixel black.
 */
public final class Silhouette {
    private static final Set<Object> MARKED = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));
    private static boolean marking;

    private Silhouette() {
    }

    public static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        marking = true;
        try {
            g.item(stack, x, y);
        } finally {
            marking = false;
        }
    }

    /** Called when an item's GUI render state is created. */
    public static void created(Object state) {
        if (marking) {
            MARKED.add(state);
        }
    }

    public static boolean marked(Object state) {
        return MARKED.contains(state);
    }
}
