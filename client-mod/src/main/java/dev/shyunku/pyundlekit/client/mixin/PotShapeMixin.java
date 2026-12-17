package dev.shyunku.pyundlekit.client.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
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
 * The cooking pot (#44) lives in a bottom or top petrified oak slab. Its outline follows the pot (14x14x10 and the
 * handles) and it hides no neighbour faces, so the ground under it still draws.
 */
@Mixin(SlabBlock.class)
public abstract class PotShapeMixin {
    private static final VoxelShape POT = Shapes.or(Block.box(1, 0, 1, 15, 10, 15), Block.box(0, 7, 6, 16, 9, 10));

    private static boolean pot(BlockState state) {
        return state.is(Blocks.PETRIFIED_OAK_SLAB) && state.getValue(SlabBlock.TYPE) != SlabType.DOUBLE;
    }

    @Inject(method = "getShape", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$potShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        if (pot(state)) {
            cir.setReturnValue(POT);
        }
    }

    @Inject(method = "useShapeForLightOcclusion", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$potLight(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (pot(state)) {
            cir.setReturnValue(false);
        }
    }
}
