package com.koudesuk.createhammerbid.menu;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.network.PlayerFeedback;
import com.koudesuk.createhammerbid.registry.ModMenus;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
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
        //    The field inside the frame is exactly this 16x16 box, so the hover highlight fills it
        //    (ContentGameTests checks it).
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
                return refusal(player, true) == null && super.mayPlace(stack);
            }

            @Override
            public boolean mayPickup(Player player) {
                return refusal(player, false) == null && super.mayPickup(player);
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

    /**
     * Why this player may not change the display right now, or null if they may. Only placing needs
     * a Packing Station with room: an item can always be taken back out.
     */
    @Nullable
    private Component refusal(Player player, boolean placing) {
        if (blockEntity.isDisplayLocked())
            return Component.translatable("message.create_hammer_bid.config.already_active");
        if (!blockEntity.mayEditDisplay(player.getUUID()))
            return Component.translatable("message.create_hammer_bid.case_owned_by", blockEntity.getOwnerName());
        if (placing && !blockEntity.hasPackingStation())
            return Component.translatable("message.create_hammer_bid.config.no_station");
        if (placing && blockEntity.isStationLocked())
            return Component.translatable("message.create_hammer_bid.config.station_locked");
        return null;
    }

    /** The slot silently ignores a click it refuses, so the reason has to come from here. */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (player instanceof ServerPlayer) {
            boolean placing = triesToPlace(slotId, button, clickType, player);
            Component reason = placing || triesToTake(slotId, clickType) ? refusal(player, placing) : null;
            if (reason != null)
                PlayerFeedback.deny(player, reason, true);
        }
        super.clicked(slotId, button, clickType, player);
    }

    private boolean triesToPlace(int slotId, int button, ClickType clickType, Player player) {
        return switch (clickType) {
            case PICKUP -> slotId == 0 && !getCarried().isEmpty();
            case SWAP -> slotId == 0 && (Inventory.isHotbarSlot(button) || button == Inventory.SLOT_OFFHAND)
                    && !player.getInventory().getItem(button).isEmpty();
            case QUICK_MOVE -> slotId > 0 && slotId < slots.size() && slots.get(slotId).hasItem();
            default -> false;
        };
    }

    private boolean triesToTake(int slotId, ClickType clickType) {
        return slotId == 0 && slots.get(0).hasItem() && switch (clickType) {
            case PICKUP, QUICK_MOVE, SWAP, THROW -> true;
            default -> false;
        };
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
