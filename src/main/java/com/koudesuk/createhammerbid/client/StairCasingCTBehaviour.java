package com.koudesuk.createhammerbid.client;

import com.simibubi.create.content.decoration.encasing.EncasedCTBehaviour;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

public class StairCasingCTBehaviour extends EncasedCTBehaviour {
    public StairCasingCTBehaviour(CTSpriteShiftEntry shift) {
        super(shift);
    }

    @Override
    public boolean buildContextForOccludedDirections() {
        return true;
    }

    @Override
    public CTSpriteShiftEntry getShift(BlockState state, Direction direction, TextureAtlasSprite sprite) {
        return direction.getAxis().isVertical() ? super.getShift(state, direction, sprite) : null;
    }

    @Override
    public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter reader, BlockPos pos,
            BlockPos otherPos, Direction face) {
        return sameStairLayer(state, other);
    }

    @Override
    public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter reader, BlockPos pos,
            BlockPos otherPos, Direction face, Direction primaryOffset, Direction secondaryOffset) {
        return isValidStairOffset(state, other, face, primaryOffset, secondaryOffset);
    }

    private static boolean isValidStairOffset(BlockState state, BlockState other, Direction face,
            Direction primaryOffset, Direction secondaryOffset) {
        if (!sameStairLayer(state, other))
            return false;

        if (face.getAxis().isHorizontal()
                && (isVertical(primaryOffset) || isVertical(secondaryOffset)))
            return false;

        return true;
    }

    private static boolean sameStairLayer(BlockState state, BlockState other) {
        if (state.getBlock() != other.getBlock())
            return false;
        if (!state.hasProperty(StairBlock.HALF) || !other.hasProperty(StairBlock.HALF))
            return false;
        return state.getValue(StairBlock.HALF) == other.getValue(StairBlock.HALF);
    }

    private static boolean isVertical(Direction direction) {
        return direction != null && direction.getAxis().isVertical();
    }

}
