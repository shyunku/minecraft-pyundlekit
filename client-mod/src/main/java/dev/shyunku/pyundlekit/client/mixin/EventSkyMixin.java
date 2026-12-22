package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.EventSky;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Blood moon (#39.4): the camera's sky, fog and light colours. */
@Mixin(EnvironmentAttributeProbe.class)
public abstract class EventSkyMixin {
    @Inject(method = "getValue", at = @At("RETURN"), cancellable = true)
    private <V> void pyundlekit$bloodMoon(EnvironmentAttribute<V> attribute, float partial, CallbackInfoReturnable<V> cir) {
        V value = cir.getReturnValue();
        V turned = EventSky.value(attribute, value);
        if (turned != value) {
            cir.setReturnValue(turned);
        }
    }
}
