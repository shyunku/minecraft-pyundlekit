package dev.shyunku.pyundlekit.client.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RenderPipelines.class)
public interface RenderPipelinesAccessor {
    @Accessor("GUI_TEXT_SNIPPET")
    static RenderPipeline.Snippet pyundlekit$guiTextSnippet() {
        throw new AssertionError();
    }

    @Accessor("TEXT_SNIPPET")
    static RenderPipeline.Snippet pyundlekit$textSnippet() {
        throw new AssertionError();
    }

    @Invoker("register")
    static RenderPipeline pyundlekit$register(RenderPipeline pipeline) {
        throw new AssertionError();
    }
}
