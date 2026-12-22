package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.TitleLook;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Carries a player's title from the name tag extraction to the drawing. */
@Mixin(EntityRenderState.class)
public class TitleRenderStateMixin implements TitleLook {
    @Unique
    private Component pyundlekit$titleLine;

    @Override
    public Component pyundlekit$title() {
        return pyundlekit$titleLine;
    }

    @Override
    public void pyundlekit$setTitle(Component title) {
        pyundlekit$titleLine = title;
    }
}
