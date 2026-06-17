package com.koudesuk.createhammerbid.block;

import com.koudesuk.createhammerbid.blockentity.AuctionPackingStationBE;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Holding block for the auction package output queue. All behaviour lives in
 * {@link AuctionPackingStationBE}; attachment to a display case is resolved by the case itself
 * (any face of the multiblock counts, there is no placement restriction here).
 */
public class AuctionPackingStationBlock extends Block implements EntityBlock {

    public AuctionPackingStationBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AuctionPackingStationBE(pos, state);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof AuctionPackingStationBE station) {
            ItemStackHandler queue = station.getQueue();
            for (int slot = 0; slot < queue.getSlots(); slot++) {
                ItemStack box = queue.getStackInSlot(slot);
                if (!box.isEmpty())
                    Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), box);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
