package dev.shyunku.pyundlekit.client.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The cooking pot (#44): no occlusion, so faces around it still draw, and the slab's own collision, so walking
 * on it matches the server.
 */
@Mixin(BlockBehaviour.class)
public abstract class PotOcclusionMixin {
    private static final VoxelShape BOTTOM = Block.box(0, 0, 0, 16, 8, 16);
    private static final VoxelShape TOP = Block.box(0, 8, 0, 16, 16, 16);

    @Inject(method = "getOcclusionShape", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$potOcclusion(BlockState state, CallbackInfoReturnable<VoxelShape> cir) {
        if (state.is(Blocks.PETRIFIED_OAK_SLAB) && state.getValue(SlabBlock.TYPE) != SlabType.DOUBLE) {
            cir.setReturnValue(Shapes.empty());
        }
    }

    @Inject(method = "getCollisionShape", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$potCollision(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        if (state.is(Blocks.PETRIFIED_OAK_SLAB) && state.getValue(SlabBlock.TYPE) != SlabType.DOUBLE) {
            cir.setReturnValue(state.getValue(SlabBlock.TYPE) == SlabType.TOP ? TOP : BOTTOM);
        }
    }
}
