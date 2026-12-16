package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.Pings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The ping input (#33): Alt + left click, or the mouse wheel when chosen in settings. In the world (no
 * screen, mouse grabbed) the press pings and both press and release are kept from the game, so Alt +
 * left click never attacks or breaks a block and the wheel never picks a block.
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerPingMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    public abstract boolean isMouseGrabbed();

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$ping(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (window != minecraft.getWindow().handle() || minecraft.gui.screen() != null || minecraft.player == null
            || !isMouseGrabbed() || !Pings.isPingButton(info.button(), info.hasAltDown())) {
            return;
        }
        if (action == 1) {
            org.slf4j.LoggerFactory.getLogger("pyundlekit/ping").info("ping input: button {} mods {}", info.button(), info.modifiers());
            Pings.fire(minecraft);
        }
        ci.cancel();
    }
}
