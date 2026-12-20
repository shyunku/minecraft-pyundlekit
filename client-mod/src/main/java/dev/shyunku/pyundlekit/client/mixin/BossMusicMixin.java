package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.BossMusic;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla music stays quiet while boss music plays (#36). */
@Mixin(MusicManager.class)
public class BossMusicMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$bossMusic(CallbackInfo ci) {
        if (BossMusic.playing()) {
            ((MusicManager) (Object) this).stopPlaying();
            ci.cancel();
        }
    }
}
