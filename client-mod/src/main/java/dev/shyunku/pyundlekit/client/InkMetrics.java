package dev.shyunku.pyundlekit.client;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The real ink height of a label in the mod's ttf faces (Oxanium first, Noto Sans KR for what Oxanium
 * lacks, as in the font providers), so a label can sit in the middle of its background by the glyphs it
 * actually has instead of the line height. Korean reaches higher and lower than Latin capitals and digits.
 */
public final class InkMetrics {
    /**
     * How far below the y it is drawn at the game puts a ttf face's baseline: measured against the real
     * ink at GUI scales 1 to 4 (LabelShots in the ping and sight live tests).
     */
    public static final double TTF_BASELINE = 7.0;

    private static Font latin;
    private static Font korean;
    private static boolean loaded;
    private static final Map<String, double[]> CACHE = new ConcurrentHashMap<>();
    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, true);

    private InkMetrics() {
    }

    /** {top, bottom} of the text's ink relative to the baseline, per em (top negative: above). */
    public static double[] ink(String text) {
        return CACHE.computeIfAbsent(text, InkMetrics::measure);
    }

    /**
     * The y to draw the text at (as for {@code g.text}) so its ink is centred in a box from {@code top}
     * with height {@code height}, at the face size {@code size} (GUI units per em), snapped to a pixel.
     */
    public static double drawY(String text, double size, double top, double height) {
        double[] ink = ink(text);
        double baseline = top + height / 2 - (ink[0] + ink[1]) / 2 * size;
        return FontScale.snap(baseline - TTF_BASELINE);
    }

    /** A label background on whole screen pixels at any GUI scale. */
    public static void box(net.minecraft.client.gui.GuiGraphicsExtractor g, double x, double y, double w, double h, int color) {
        if ((color >>> 24) == 0) {
            return;
        }
        int scale = FontScale.guiScale();
        g.pose().pushMatrix();
        g.pose().scale(1F / scale, 1F / scale);
        int x0 = (int) Math.round(x * scale);
        int y0 = (int) Math.round(y * scale);
        g.fill(x0, y0, x0 + Math.max(1, (int) Math.round(w * scale)), y0 + (int) Math.round(h * scale), color);
        g.pose().popMatrix();
    }

    private static double[] measure(String text) {
        load();
        double top = 0;
        double bottom = 0;
        boolean any = false;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isWhitespace(cp)) {
                continue;
            }
            Font face = latin != null && latin.canDisplay(cp) ? latin : korean;
            if (face == null) {
                continue;
            }
            GlyphVector glyph = face.createGlyphVector(CONTEXT, new String(Character.toChars(cp)));
            Rectangle2D box = glyph.getVisualBounds();
            if (box.isEmpty()) {
                continue;
            }
            // the faces are loaded at 1000 units per em
            double t = box.getMinY() / 1000;
            double b = box.getMaxY() / 1000;
            if (!any) {
                top = t;
                bottom = b;
                any = true;
            } else {
                top = Math.min(top, t);
                bottom = Math.max(bottom, b);
            }
        }
        // nothing measurable (fonts missing): Oxanium-like capitals
        return any ? new double[] {top, bottom} : new double[] {-0.7, 0};
    }

    private static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        latin = read("/assets/pyundlekit/font/oxanium-400.ttf");
        korean = read("/assets/pyundlekit/font/noto-sans-kr.ttf");
    }

    private static Font read(String path) {
        try (InputStream in = InkMetrics.class.getResourceAsStream(path)) {
            return in == null ? null : Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(1000F);
        } catch (Exception exception) {
            return null;
        }
    }
}
