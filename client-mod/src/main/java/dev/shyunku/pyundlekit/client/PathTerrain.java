package dev.shyunku.pyundlekit.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The loaded land around a player as {@link PathSearch} wants to see it. Made on the game's thread, read on another: the
 * chunks may change meanwhile, which at worst gives a way that is wrong for a second.
 */
public final class PathTerrain implements PathSearch.Terrain {
    /** What each block state is, worked out once. */
    private static final java.util.Map<BlockState, Integer> SORTS = new java.util.concurrent.ConcurrentHashMap<>();

    private final ChunkAccess[] chunks;
    private final int minX;
    private final int minZ;
    private final int size;
    private final int bottom;
    private final int top;
    private final int high;
    /** What was looked at before, plus one: 16 by 16 by 16 blocks each, made when the first block in them is asked for. */
    private final short[][] seen;
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    /** chunks: size by size, row by row in z; null where nothing is loaded. */
    public PathTerrain(ChunkAccess[] chunks, int minChunkX, int minChunkZ, int size, int bottom, int top) {
        this.chunks = chunks;
        this.minX = minChunkX;
        this.minZ = minChunkZ;
        this.size = size;
        this.bottom = bottom;
        this.top = top;
        high = (top - bottom >> 4) + 1;
        seen = new short[chunks.length * high][];
    }

    private ChunkAccess chunk(int x, int z) {
        int cx = (x >> 4) - minX;
        int cz = (z >> 4) - minZ;
        return cx < 0 || cz < 0 || cx >= size || cz >= size ? null : chunks[cz * size + cx];
    }

    @Override
    public boolean known(int x, int z) {
        return chunk(x, z) != null;
    }

    @Override
    public int at(int x, int y, int z) {
        if (y < bottom) {
            return PathSearch.BAD;
        }
        if (y > top) {
            return PathSearch.OPEN;
        }
        int cx = (x >> 4) - minX;
        int cz = (z >> 4) - minZ;
        if (cx < 0 || cz < 0 || cx >= size || cz >= size || chunks[cz * size + cx] == null) {
            return PathSearch.UNKNOWN;
        }
        int part = (cz * size + cx) * high + (y - bottom >> 4);
        short[] blocks = seen[part];
        if (blocks == null) {
            blocks = new short[4096];
            seen[part] = blocks;
        }
        int spot = (y - bottom & 15) << 8 | (z & 15) << 4 | x & 15;
        int sort = blocks[spot] - 1;
        if (sort < 0) {
            sort = SORTS.computeIfAbsent(chunks[cz * size + cx].getBlockState(pos.set(x, y, z)), PathTerrain::sort);
            blocks[spot] = (short) (sort + 1);
        }
        return sort;
    }

    /** What a block is to somebody on foot, and whether it can be dug away: nothing that holds things or takes very long. */
    static int sort(BlockState state) {
        float hard = state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        boolean dig = hard >= 0 && hard <= 25 && !state.hasBlockEntity() && state.getFluidState().isEmpty();
        int sort = kind(state);
        return switch (sort & 15) {
            case PathSearch.SOLID, PathSearch.LOW, PathSearch.TALL -> dig ? sort | PathSearch.DIG : sort;
            default -> sort;
        };
    }

    private static int kind(BlockState state) {
        if (state.isAir()) {
            return PathSearch.OPEN;
        }
        Block block = state.getBlock();
        if (state.getFluidState().is(FluidTags.LAVA) || state.is(BlockTags.FIRE) || state.is(BlockTags.CAMPFIRES) || block == Blocks.CACTUS
            || block == Blocks.SWEET_BERRY_BUSH || block == Blocks.POWDER_SNOW || block == Blocks.WITHER_ROSE || block == Blocks.COBWEB
            || block == Blocks.MAGMA_BLOCK || block == Blocks.END_PORTAL || block == Blocks.NETHER_PORTAL) {
            return PathSearch.BAD;
        }
        if (block == Blocks.POINTED_DRIPSTONE) {
            // hurts to land on: around it, not over it
            return PathSearch.TALL;
        }
        if (block instanceof DoorBlock door) {
            return state.getValue(DoorBlock.OPEN) || door.type().canOpenByHand() ? PathSearch.OPEN : PathSearch.TALL;
        }
        if (block instanceof FenceGateBlock) {
            return PathSearch.OPEN;
        }
        if (block instanceof TrapDoorBlock && state.getValue(TrapDoorBlock.OPEN)) {
            return PathSearch.OPEN;
        }
        if (state.is(BlockTags.CLIMBABLE)) {
            return PathSearch.CLIMB;
        }
        VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (shape.isEmpty()) {
            return state.getFluidState().is(FluidTags.WATER) ? PathSearch.WATER : PathSearch.OPEN;
        }
        int height = (int) Math.ceil(shape.max(Direction.Axis.Y) * 16 - 0.01);
        return height > 16 ? PathSearch.TALL : PathSearch.block(height <= 9 ? PathSearch.LOW : PathSearch.SOLID, height);
    }
}
