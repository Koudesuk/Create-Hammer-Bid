package com.koudesuk.createhammerbid.block;

import com.koudesuk.createhammerbid.blockentity.ContainmentChamberCoreBlockEntity;
import com.koudesuk.createhammerbid.item.SpecimenCapsuleItem;
import com.koudesuk.createhammerbid.registry.ModBlockEntities;
import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.foundation.block.IBE;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The one functional block of a Containment Chamber. It sits IN the player-built wall shell
 * (it is part of the containment_wall tag); its front faces the chamber interior and its back
 * takes rotational force from a shaft.
 */
public class ContainmentChamberCoreBlock extends HorizontalKineticBlock
        implements IBE<ContainmentChamberCoreBlockEntity> {

    public ContainmentChamberCoreBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // The player builds the shell from outside, so the front (interior side) points away
        // from them and the shaft input ends up on their side. A wrench can still rotate it.
        return defaultBlockState().setValue(HORIZONTAL_FACING, context.getHorizontalDirection());
    }

    @Override
    public Axis getRotationAxis(BlockState state) {
        return state.getValue(HORIZONTAL_FACING).getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face == state.getValue(HORIZONTAL_FACING).getOpposite();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!(stack.getItem() instanceof SpecimenCapsuleItem))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide)
            return ItemInteractionResult.SUCCESS;

        return onBlockEntityUseItemOn(level, pos, core -> {
            if (!core.tryStartProcess(stack.copyWithCount(1), player))
                return ItemInteractionResult.CONSUME;
            stack.shrink(1);
            return ItemInteractionResult.SUCCESS;
        });
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (level.isClientSide)
            return InteractionResult.SUCCESS;

        return onBlockEntityUse(level, pos, core -> {
            ItemStack ejected = core.ejectCapsule();
            if (ejected.isEmpty())
                return InteractionResult.PASS;
            player.getInventory().placeItemBackInInventory(ejected);
            return InteractionResult.SUCCESS;
        });
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType pathComputationType) {
        return false;
    }

    @Override
    public Class<ContainmentChamberCoreBlockEntity> getBlockEntityClass() {
        return ContainmentChamberCoreBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends ContainmentChamberCoreBlockEntity> getBlockEntityType() {
        return ModBlockEntities.CONTAINMENT_CHAMBER_CORE.get();
    }
}
