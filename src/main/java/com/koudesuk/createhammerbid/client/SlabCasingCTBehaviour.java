package com.koudesuk.createhammerbid.client;

import com.simibubi.create.content.decoration.encasing.EncasedCTBehaviour;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;

public class SlabCasingCTBehaviour extends EncasedCTBehaviour {
    public SlabCasingCTBehaviour(CTSpriteShiftEntry shift) {
        super(shift);
    }

    @Override
    public boolean buildContextForOccludedDirections() {
        return true;
    }

    @Override
    public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter reader, BlockPos pos,
            BlockPos otherPos, Direction face) {
        return sameSlabLayer(state, other);
    }

    @Override
    public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter reader, BlockPos pos,
            BlockPos otherPos, Direction face, Direction primaryOffset, Direction secondaryOffset) {
        return sameSlabLayer(state, other);
    }

    private static boolean sameSlabLayer(BlockState state, BlockState other) {
        if (state.getBlock() != other.getBlock())
            return false;
        if (!state.hasProperty(SlabBlock.TYPE) || !other.hasProperty(SlabBlock.TYPE))
            return false;
        return state.getValue(SlabBlock.TYPE) == other.getValue(SlabBlock.TYPE);
    }
}
