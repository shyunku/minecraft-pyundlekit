package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.ThirstHud;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tells the thirst bar when a use click did something, so the same press does not also drink water. */
@Mixin(MultiPlayerGameMode.class)
public class UseResultMixin {
    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void pyundlekit$usedOnBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        ThirstHud.onUse(player, hand, cir.getReturnValue());
    }

    @Inject(method = "useItem", at = @At("RETURN"))
    private void pyundlekit$usedItem(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        ThirstHud.onUse(player, hand, cir.getReturnValue());
    }

    @Inject(method = "interact", at = @At("RETURN"))
    private void pyundlekit$usedOnEntity(Player player, Entity entity, EntityHitResult hit, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        ThirstHud.onUse(player, hand, cir.getReturnValue());
    }
}
