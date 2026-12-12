package ru.dfcraft;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class FlyerBlock extends BushBlock {
    public static final MapCodec<FlyerBlock> CODEC = simpleCodec(FlyerBlock::new);
    public FlyerBlock(BlockBehaviour.Properties properties) { super(properties); }
    @Override protected MapCodec<? extends BushBlock> codec() { return CODEC; }
}
