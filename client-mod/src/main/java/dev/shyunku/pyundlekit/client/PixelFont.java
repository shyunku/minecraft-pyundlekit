package dev.shyunku.pyundlekit.client;

import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Small 4x6 digits and compass letters for the compass strip and progress numbers. Drawn with
 * whole GUI pixels, so it stays sharp at every GUI scale.
 */
public final class PixelFont {
    public static final int HEIGHT = 6;
    private static final Map<Character, String[]> GLYPHS = Map.ofEntries(
        Map.entry('0', rows("0110 1001 1011 1101 1001 0110")),
        Map.entry('1', rows("0100 1100 0100 0100 0100 1110")),
        Map.entry('2', rows("0110 1001 0010 0100 1000 1111")),
        Map.entry('3', rows("1110 0001 0110 0001 0001 1110")),
        Map.entry('4', rows("0010 0110 1010 1111 0010 0010")),
        Map.entry('5', rows("1111 1000 1110 0001 1001 0110")),
        Map.entry('6', rows("0110 1000 1110 1001 1001 0110")),
        Map.entry('7', rows("1111 0001 0010 0100 0100 0100")),
        Map.entry('8', rows("0110 1001 0110 1001 1001 0110")),
        Map.entry('9', rows("0110 1001 1001 0111 0001 0110")),
        Map.entry('k', rows("1000 1001 1010 1100 1010 1001")),
        Map.entry('.', rows("0 0 0 0 0 1")),
        Map.entry('/', rows("0001 0001 0010 0100 1000 1000")),
        Map.entry('N', rows("1001 1101 1011 1001 1001 1001")),
        Map.entry('E', rows("1111 1000 1110 1000 1000 1111")),
        Map.entry('S', rows("0111 1000 0110 0001 0001 1110")),
        Map.entry('W', rows("1001 1001 1001 1111 1111 1001")));

    private PixelFont() {
    }

    private static String[] rows(String spec) {
        return spec.split(" ");
    }

    private static int glyphWidth(char ch) {
        String[] glyph = GLYPHS.get(ch);
        return glyph == null ? 3 : glyph[0].length();
    }

    public static int width(String text) {
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            width += glyphWidth(text.charAt(i)) + 1;
        }
        return Math.max(0, width - 1);
    }

    public static void draw(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        int cx = x;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            String[] glyph = GLYPHS.get(ch);
            if (glyph != null) {
                for (int row = 0; row < glyph.length; row++) {
                    for (int col = 0; col < glyph[row].length(); col++) {
                        if (glyph[row].charAt(col) == '1') {
                            g.fill(cx + col, y + row, cx + col + 1, y + row + 1, color);
                        }
                    }
                }
            }
            cx += glyphWidth(ch) + 1;
        }
    }
}
