package dev.shyunku.pyundlekit.gametest.mixin;

import com.mojang.blaze3d.platform.Window;
import org.lwjgl.sdl.SDLVideo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Test client only: creates the game window hidden, moves it to a fixed spot (by default on the
 * right monitor) and only then shows it, so it never appears on the main monitor.
 * PYUNDLE_WINDOW_POS="x,y" overrides the spot; "off" keeps the vanilla behaviour.
 */
@Mixin(Window.class)
public abstract class TestWindowPlacementMixin {
    private static final long SDL_WINDOW_HIDDEN = 0x8L;

    @Shadow
    @Final
    private long handle;

    private static int[] pyundle$target() {
        String value = System.getenv().getOrDefault("PYUNDLE_WINDOW_POS", "2640,53").trim();
        if (value.equalsIgnoreCase("off")) {
            return null;
        }
        String[] parts = value.split(",");
        return new int[] {Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim())};
    }

    @ModifyArg(
        method = "createWindow",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"),
        index = 3
    )
    private long pyundle$createHidden(long flags) {
        return pyundle$target() == null ? flags : flags | SDL_WINDOW_HIDDEN;
    }

    @Inject(
        method = "<init>(Lcom/mojang/blaze3d/platform/WindowEventHandler;Lcom/mojang/blaze3d/platform/DisplayData;Ljava/lang/String;ZLjava/lang/String;Lcom/mojang/blaze3d/platform/MonitorManager;Lcom/mojang/renderpearl/api/device/GpuBackend;I)V",
        at = @At("TAIL")
    )
    private void pyundle$placeAndShow(CallbackInfo ci) {
        int[] target = pyundle$target();
        if (target == null) {
            return;
        }
        SDLVideo.SDL_SetWindowPosition(handle, target[0], target[1]);
        SDLVideo.SDL_ShowWindow(handle);
    }
}
