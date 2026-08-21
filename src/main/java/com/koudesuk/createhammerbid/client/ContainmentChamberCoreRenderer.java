package com.koudesuk.createhammerbid.client;

import com.koudesuk.createhammerbid.blockentity.ContainmentChamberCoreBlockEntity;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;

import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Renders the rotating shaft stub on the back of the Containment Chamber Core, reusing
 * Create's shaft-half partial exactly like the Encased Fan does. When Flywheel is active the
 * base class skips this path automatically.
 */
public class ContainmentChamberCoreRenderer extends KineticBlockEntityRenderer<ContainmentChamberCoreBlockEntity> {

    public ContainmentChamberCoreRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected SuperByteBuffer getRotatedModel(ContainmentChamberCoreBlockEntity be, BlockState state) {
        Direction back = state.getValue(HorizontalKineticBlock.HORIZONTAL_FACING).getOpposite();
        return CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, state, back);
    }
}
