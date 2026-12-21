package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.EliteLook;
import dev.shyunku.pyundlekit.client.Elites;
import net.minecraft.client.renderer.entity.layers.DrownedOuterLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** The deep drowned's outer layer (coral clothes) has its own skin too. */
@Mixin(DrownedOuterLayer.class)
public class EliteDrownedOuterMixin {
    @ModifyArgs(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/ZombieRenderState;FF)V",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/DrownedOuterLayer;coloredCutoutModelCopyLayerRender(Lnet/minecraft/client/model/Model;Lnet/minecraft/resources/Identifier;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;II)V"))
    private void pyundlekit$eliteOuter(Args args) {
        LivingEntityRenderState state = args.get(5);
        String kind = ((EliteLook) state).pyundlekit$elite();
        if (kind != null) {
            args.set(1, (Identifier) Elites.texture(kind + "_outer"));
        }
    }
}
