package com.koudesuk.createhammerbid.menu;

import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.registry.ModMenus;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

public class AuctionDisplayMenu extends AbstractContainerMenu {
    private final AuctionDisplayBE blockEntity;
    private final Player player;

    // Server-side constructor
    public AuctionDisplayMenu(int windowId, Inventory playerInventory, AuctionDisplayBE blockEntity) {
        super(ModMenus.AUCTION_DISPLAY.get(), windowId);
        this.blockEntity = blockEntity;
        this.player = playerInventory.player;

        // 1. Single Display Slot (gold-framed showcase slot of the custom GUI texture).
        //    The recess is local x105-126 / y56-77 - both spans even, so this 16x16 box sits dead
        //    center with a 3px margin all round; keep the recess even if the texture is redrawn.
        //    Locked while an auction runs - the displayed item is the auction's subject.
        //    Placing an item claims the case for that player until the slot empties again.
        this.addSlot(new SlotItemHandler(blockEntity.getInventory(), 0, 108, 59) {
            @Override
            public int getMaxStackSize() {
                return 1;
            }

            @Override
            public int getMaxStackSize(ItemStack stack) {
                return 1;
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return !blockEntity.isDisplayLocked()
                        && blockEntity.mayEditDisplay(player.getUUID())
                        && blockEntity.hasPackingStation()
                        && !blockEntity.isStationLocked()
                        && super.mayPlace(stack);
            }

            @Override
            public boolean mayPickup(Player player) {
                return !blockEntity.isDisplayLocked()
                        && blockEntity.mayEditDisplay(player.getUUID())
                        && super.mayPickup(player);
            }

            @Override
            public void setByPlayer(ItemStack newStack, ItemStack oldStack) {
                super.setByPlayer(newStack, oldStack);
                // Every player-driven insert path (click, drag, shift-click) lands here.
                if (!newStack.isEmpty() && !player.level().isClientSide)
                    blockEntity.setOwner(player.getUUID(), player.getName().getString());
            }
        });

        // 2. Player Inventory slots (aligned with renderPlayerInventory(x + 28, y + 128))
        for (int row = 0; row < 3; ++row) {
            for (int col = 0; col < 9; ++col) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 36 + col * 18, 146 + row * 18));
            }
        }

        // 3. Player Hotbar slots
        for (int col = 0; col < 9; ++col) {
            this.addSlot(new Slot(playerInventory, col, 36 + col * 18, 204));
        }
    }

    // Client-side constructor (invoked by IContainerFactory)
    public AuctionDisplayMenu(int windowId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(windowId, playerInventory, getBlockEntity(playerInventory, extraData));
    }

    private static AuctionDisplayBE getBlockEntity(Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        BlockPos pos = extraData.readBlockPos();
        if (playerInventory.player.level().getBlockEntity(pos) instanceof AuctionDisplayBE be) {
            return be;
        }
        throw new IllegalStateException("Block entity is not an AuctionDisplayBE at " + pos);
    }

    @Override
    public boolean stillValid(Player player) {
        return AbstractContainerMenu.stillValid(
                net.minecraft.world.inventory.ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos()),
                player,
                blockEntity.getBlockState().getBlock()
        );
    }

    public AuctionDisplayBE getBlockEntity() {
        return blockEntity;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack itemstack1 = slot.getItem();
            itemstack = itemstack1.copy();
            if (index == 0) { // Moving out of display slot
                if (!slot.mayPickup(player)) {
                    return ItemStack.EMPTY;
                }
                if (!this.moveItemStackTo(itemstack1, 1, 37, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(itemstack1, itemstack);
            } else { // Moving into display slot
                // Because display slot only accepts max size 1, let's copy with count 1
                ItemStack toInsert = itemstack1.copy();
                toInsert.setCount(1);
                
                if (this.slots.get(0).mayPlace(toInsert)) {
                    if (!this.moveItemStackTo(toInsert, 0, 1, false)) {
                        return ItemStack.EMPTY;
                    }
                    // Decrease count in player inventory accordingly
                    itemstack1.shrink(1 - toInsert.getCount());
                } else {
                    return ItemStack.EMPTY;
                }
            }

            if (itemstack1.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (itemstack1.getCount() == itemstack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, itemstack1);
        }
        return itemstack;
    }
}
