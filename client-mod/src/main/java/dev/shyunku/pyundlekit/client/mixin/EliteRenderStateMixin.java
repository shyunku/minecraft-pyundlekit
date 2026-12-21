package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.EliteLook;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Carries the elite kind from extractRenderState to the texture lookup. */
@Mixin(EntityRenderState.class)
public class EliteRenderStateMixin implements EliteLook {
    @Unique
    private String pyundlekit$eliteKind;

    @Override
    public String pyundlekit$elite() {
        return pyundlekit$eliteKind;
    }

    @Override
    public void pyundlekit$setElite(String kind) {
        pyundlekit$eliteKind = kind;
    }
}
