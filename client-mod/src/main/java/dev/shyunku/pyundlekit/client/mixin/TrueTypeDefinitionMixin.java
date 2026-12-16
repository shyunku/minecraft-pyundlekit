package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.SmoothText;
import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notes which ttf faces belong to the mod's font files, for light hinting. */
@Mixin(TrueTypeGlyphProviderDefinition.class)
abstract class TrueTypeDefinitionMixin {
    @Shadow
    public abstract net.minecraft.resources.Identifier location();

    @Inject(method = "load", at = @At("HEAD"))
    private void pyundlekit$start(ResourceManager resources, CallbackInfoReturnable<com.mojang.blaze3d.font.GlyphProvider> info) {
        SmoothText.loading("pyundlekit".equals(location().getNamespace()));
    }

    @Inject(method = "load", at = @At("RETURN"))
    private void pyundlekit$end(ResourceManager resources, CallbackInfoReturnable<com.mojang.blaze3d.font.GlyphProvider> info) {
        SmoothText.loading(false);
    }
}
