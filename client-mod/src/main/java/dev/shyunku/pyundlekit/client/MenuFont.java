package dev.shyunku.pyundlekit.client;

import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

/**
 * Fonts of the mod's own screens. Text drawn with these in the default style uses one of the mod's
 * font definitions (assets/pyundlekit/font/*.json: Oxanium for Latin and digits, then Noto Sans KR
 * for Hangul, then the game font), so plain strings need no style.
 */
public final class MenuFont {
    public static final FontDescription MENU = new FontDescription.Resource(Identifier.fromNamespaceAndPath("pyundlekit", "menu"));

    private static final FontDescription SEARCH = new FontDescription.Resource(Identifier.fromNamespaceAndPath("pyundlekit", "search"));

    private static Font menu;
    private static Font search;
    private static Font base;

    private MenuFont() {
    }

    /** The menu font: the game font with its default face swapped for the menu face. */
    public static Font menu() {
        load();
        return menu;
    }

    /** The menu font a little smaller, for the search box of the market window. */
    public static Font search() {
        load();
        return search;
    }

    private static void load() {
        Font game = Minecraft.getInstance().font;
        if (menu == null || base != game) {
            base = game;
            menu = swapDefault(game, MENU);
            search = swapDefault(game, SEARCH);
        }
    }

    private static Font swapDefault(Font game, FontDescription face) {
        Font.Provider inner = provider(game);
        if (inner == null) {
            return game;
        }
        return new Font(new Font.Provider() {
            @Override
            public GlyphSource glyphs(FontDescription description) {
                return inner.glyphs(FontDescription.DEFAULT.equals(description) ? face : description);
            }

            @Override
            public EffectGlyph effect() {
                return inner.effect();
            }
        });
    }

    private static Font.Provider provider(Font font) {
        try {
            Field field = Font.class.getDeclaredField("provider");
            field.setAccessible(true);
            return (Font.Provider) field.get(font);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            org.slf4j.LoggerFactory.getLogger("pyundlekit").warn("Menu font unavailable, using the game font", exception);
            return null;
        }
    }
}
