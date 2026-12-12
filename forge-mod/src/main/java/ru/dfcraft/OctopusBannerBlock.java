package ru.dfcraft;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A standing decorative OCTOPUS banner, with its own block model. */
public final class OctopusBannerBlock extends BushBlock {
    public static final MapCodec<OctopusBannerBlock> CODEC = simpleCodec(OctopusBannerBlock::new);
    private static final VoxelShape SHAPE = box(2, 0, 6, 14, 16, 10);
    public OctopusBannerBlock(BlockBehaviour.Properties properties) { super(properties); }
    @Override protected MapCodec<? extends BushBlock> codec() { return CODEC; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
}
