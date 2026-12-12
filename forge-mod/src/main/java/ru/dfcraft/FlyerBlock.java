package ru.dfcraft;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Legacy flyer ID, now a thin decorative OCTOPUS carpet. */
public final class FlyerBlock extends BushBlock {
    public static final MapCodec<FlyerBlock> CODEC = simpleCodec(FlyerBlock::new);
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 1, 16);
    public FlyerBlock(BlockBehaviour.Properties properties) { super(properties); }
    @Override protected MapCodec<? extends BushBlock> codec() { return CODEC; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
}
