package dev.shyunku.pyundlekit.gametest.mixin;

import dev.shyunku.pyundlekit.gametest.TestRecorder;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Test client only: notes the sounds and chat lines the server sends, so a test can check them with the sound off. */
@Mixin(ClientPacketListener.class)
public abstract class TestRecorderMixin {
    @Inject(method = "handleSoundEvent", at = @At("TAIL"))
    private void pyundle$sound(ClientboundSoundPacket packet, CallbackInfo ci) {
        TestRecorder.sound(packet.getSound().value().location().toString());
    }

    @Inject(method = "handleSystemChat", at = @At("TAIL"))
    private void pyundle$chat(ClientboundSystemChatPacket packet, CallbackInfo ci) {
        TestRecorder.chat(packet.content().getString());
    }
}
