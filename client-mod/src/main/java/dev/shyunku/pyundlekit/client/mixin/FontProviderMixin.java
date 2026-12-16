package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.FontScale;
import net.minecraft.network.chat.FontDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Sends lookups of the mod's fonts to the variant rasterized for the current GUI scale. */
@Mixin(targets = "net.minecraft.client.gui.font.FontManager$CachedFontProvider")
abstract class FontProviderMixin {
    @ModifyVariable(method = "glyphs", at = @At("HEAD"), argsOnly = true)
    private FontDescription pyundlekit$scaledFont(FontDescription description) {
        return FontScale.scaled(description);
    }
}
