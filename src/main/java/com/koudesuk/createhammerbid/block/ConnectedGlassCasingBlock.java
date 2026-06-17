package com.koudesuk.createhammerbid.block;

import com.simibubi.create.content.decoration.encasing.CasingBlock;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

public class ConnectedGlassCasingBlock extends CasingBlock {
    public ConnectedGlassCasingBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentBlockState, Direction side) {
        return adjacentBlockState.is(this) || super.skipRendering(state, adjacentBlockState, side);
    }
}
