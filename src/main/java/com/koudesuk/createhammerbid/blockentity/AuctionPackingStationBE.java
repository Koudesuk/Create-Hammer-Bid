package com.koudesuk.createhammerbid.blockentity;

import java.util.List;

import com.koudesuk.createhammerbid.registry.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.logistics.box.PackageItem;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Output buffer between an Auction Display Case and Create logistics. Settlement drops finished
 * Auction Packages into {@link #queue}; funnels, mechanical arms or hoppers pull them out through
 * the exposed item handler, which is strictly extract-only - nothing can be pushed in from
 * outside, so the queue never fills with foreign items.
 */
public class AuctionPackingStationBE extends BlockEntity implements IHaveGoggleInformation {
    /** Backing slot count; the usable amount is the (lower) configurable {@link #capacity()}. */
    public static final int MAX_QUEUE_SIZE = 64;

    /** Configured queue capacity (server-synced, 1..64). */
    public static int capacity() {
        return com.koudesuk.createhammerbid.Config.PACKING_STATION_CAPACITY.get();
    }

    private final ItemStackHandler queue = new ItemStackHandler(MAX_QUEUE_SIZE) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public void setSize(int size) {
            // deserializeNBT calls this with the saved "Size"; older saves carried 8 slots.
            // Always keep the full backing array so capacity changes never truncate items.
            super.setSize(MAX_QUEUE_SIZE);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            // The goggle overlay and the display case's lock checks read the queue client-side.
            if (level != null && !level.isClientSide)
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    };

    private final IItemHandler exposed = new IItemHandler() {
        @Override
        public int getSlots() {
            return queue.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return queue.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return queue.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return queue.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    };

    public AuctionPackingStationBE(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AUCTION_PACKING_STATION.get(), pos, state);
    }

    public IItemHandler getExposedHandler() {
        return exposed;
    }

    /** Settlement-side access; the only path that may insert packages. */
    public ItemStackHandler getQueue() {
        return queue;
    }

    public int packageCount() {
        int count = 0;
        for (int slot = 0; slot < queue.getSlots(); slot++)
            if (!queue.getStackInSlot(slot).isEmpty())
                count++;
        return count;
    }

    public boolean isFull() {
        return packageCount() >= capacity();
    }

    /** Puts {@code box} into the first free slot within capacity; false when the queue is full. */
    public boolean tryEnqueue(ItemStack box) {
        if (isFull())
            return false;
        for (int slot = 0; slot < Math.min(queue.getSlots(), capacity()); slot++) {
            if (queue.getStackInSlot(slot).isEmpty()) {
                queue.setStackInSlot(slot, box);
                setChanged();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component
                .translatable("gui.create_hammer_bid.goggles.packing_station")
                .withStyle(ChatFormatting.WHITE)));
        tooltip.add(Component.literal("    ").append(Component
                .translatable("gui.create_hammer_bid.goggles.packing_station.queue",
                        packageCount(), capacity())
                .withStyle(isFull() ? ChatFormatting.RED : ChatFormatting.GOLD)));
        for (int slot = 0; slot < queue.getSlots(); slot++) {
            ItemStack box = queue.getStackInSlot(slot);
            if (box.isEmpty())
                continue;
            tooltip.add(Component.literal("     ").append(Component
                    .translatable("gui.create_hammer_bid.goggles.packing_station.entry",
                            PackageItem.getAddress(box))
                    .withStyle(ChatFormatting.GRAY)));
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Queue", queue.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Queue"))
            queue.deserializeNBT(registries, tag.getCompound("Queue"));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
