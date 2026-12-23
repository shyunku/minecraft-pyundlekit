package dev.shyunku.pyundlekit.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.shyunku.pyundlekit.client.VoiceKorean;
import java.util.List;
import java.util.Map;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puts the voice chat's Korean over the language just read (see VoiceKorean). Only a nicety: the game starts without it. */
@Mixin(ClientLanguage.class)
public abstract class VoiceKoreanMixin {
    @Inject(method = "loadFrom", require = 0, at = @At(value = "INVOKE", target = "Ljava/util/Map;copyOf(Ljava/util/Map;)Ljava/util/Map;"))
    private static void pyundlekit$voiceInKorean(ResourceManager resources, List<String> codes, boolean rightToLeft,
                                                 CallbackInfoReturnable<ClientLanguage> cir, @Local Map<String, String> lines) {
        VoiceKorean.apply(resources, lines);
    }
}
