package dev.shyunku.pyundlekit.client;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.shyunku.pyundlekit.client.mixin.RenderPipelinesAccessor;
import dev.shyunku.pyundlekit.client.mixin.RenderTypeInvoker;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * Smoother GUI text for the mod's ttf fonts: a text pipeline whose shader uses glyph coverage as
 * alpha only and keeps faint edge pixels (assets/pyundlekit/shaders/core/smooth_text.fsh), and
 * light (vertical only) hinting so glyph shapes are not squeezed onto the pixel grid sideways.
 * Vanilla fonts keep the game's own pipeline and hinting.
 */
public final class SmoothText {
    /** FT_LOAD_TARGET_LIGHT. */
    public static final int LOAD_TARGET_LIGHT = 0x10000;
    private static final int LOAD_TARGET_MASK = 0xF0000;

    private static RenderPipeline pipeline;
    private static RenderPipeline seeThroughPipeline;
    private static final Set<Long> FACES = ConcurrentHashMap.newKeySet();
    private static final ThreadLocal<Boolean> LOADING_OWN = ThreadLocal.withInitial(() -> false);

    private SmoothText() {
    }

    public static synchronized RenderPipeline pipeline() {
        if (pipeline == null) {
            pipeline = RenderPipelinesAccessor.pyundlekit$register(RenderPipeline.builder(RenderPipelinesAccessor.pyundlekit$guiTextSnippet())
                .withLocation(Identifier.fromNamespaceAndPath("pyundlekit", "pipeline/gui_text_smooth"))
                .withFragmentShader(Identifier.fromNamespaceAndPath("pyundlekit", "core/smooth_text"))
                .build());
        }
        return pipeline;
    }

    /**
     * The see-through layer of name tags for a glyph sheet of ours. The game (26.3) draws this layer without blending
     * for ttf fonts, which leaves dark letters behind the real ones.
     */
    public static synchronized RenderType seeThrough(Identifier texture) {
        if (seeThroughPipeline == null) {
            seeThroughPipeline = RenderPipelinesAccessor.pyundlekit$register(RenderPipeline.builder(RenderPipelinesAccessor.pyundlekit$textSnippet())
                .withLocation(Identifier.fromNamespaceAndPath("pyundlekit", "pipeline/text_smooth_see_through"))
                .withShaderDefine("IS_SEE_THROUGH")
                .withFragmentShader(Identifier.fromNamespaceAndPath("pyundlekit", "core/smooth_text"))
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(Optional.empty())
                .build());
        }
        return RenderTypeInvoker.pyundlekit$create("pyundlekit_text_see_through",
            RenderSetup.builder(seeThroughPipeline).withTexture("Sampler0", texture).useLightmap().createRenderSetup());
    }

    public static boolean ownTexture(Identifier texture) {
        return "pyundlekit".equals(texture.getNamespace());
    }

    /** Marks the ttf faces created while one of the mod's font files loads on this thread. */
    public static void loading(boolean own) {
        LOADING_OWN.set(own);
    }

    public static void faceCreated(long face) {
        if (LOADING_OWN.get()) {
            FACES.add(face);
        }
    }

    public static void faceClosed(long face) {
        FACES.remove(face);
    }

    /** Glyph load flags for a face: light hinting for the mod's faces. */
    public static int loadFlags(long face, int flags) {
        return FACES.contains(face) ? (flags & ~LOAD_TARGET_MASK) | LOAD_TARGET_LIGHT : flags;
    }
}
