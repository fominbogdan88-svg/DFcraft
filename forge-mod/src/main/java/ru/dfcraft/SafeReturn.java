package ru.dfcraft;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** Finds a nearby, loaded, dry two-block-high standing position for a player return. */
final class SafeReturn {
    private static final int[] VERTICAL_OFFSETS = {0, 1, -1, 2, -2, 3, -3, 4, -4};

    private SafeReturn() { }

    static BlockPos find(ServerLevel level, double x, double y, double z, int horizontalRadius) {
        BlockPos origin = BlockPos.containing(x, y, z);
        for (int radius = 0; radius <= horizontalRadius; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    for (int dy : VERTICAL_OFFSETS) {
                        BlockPos feet = origin.offset(dx, dy, dz);
                        if (safe(level, feet)) return feet;
                    }
                }
            }
        }
        return null;
    }

    private static boolean safe(ServerLevel level, BlockPos feet) {
        BlockPos head = feet.above();
        BlockPos floor = feet.below();
        if (!level.getWorldBorder().isWithinBounds(feet) || !level.hasChunkAt(feet) ||
            !level.hasChunkAt(head) || !level.hasChunkAt(floor) ||
            !level.isEmptyBlock(feet) || !level.isEmptyBlock(head)) return false;
        var support = level.getBlockState(floor);
        return support.blocksMotion() && support.isSolidRender(level, floor) && support.getFluidState().isEmpty() &&
            !support.is(Blocks.MAGMA_BLOCK) && !support.is(Blocks.CAMPFIRE) &&
            !support.is(Blocks.SOUL_CAMPFIRE) && !support.is(Blocks.CACTUS);
    }
}
