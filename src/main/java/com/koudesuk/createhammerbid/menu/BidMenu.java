package com.koudesuk.createhammerbid.menu;

import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.registry.ModMenus;
import com.simibubi.create.foundation.gui.menu.MenuBase;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Bidder-side menu. It has no item slots at all - it exists to anchor "this player is looking at
 * this auction from close enough" so {@code PlaceBidPayload} has something server-side to verify
 * against; all live data arrives via {@code AuctionInfoPayload}.
 */
public class BidMenu extends MenuBase<AuctionDisplayBE> {

    public BidMenu(int id, Inventory inv, RegistryFriendlyByteBuf extraData) {
        super(ModMenus.BID.get(), id, inv, extraData);
    }

    public BidMenu(int id, Inventory inv, AuctionDisplayBE contentHolder) {
        super(ModMenus.BID.get(), id, inv, contentHolder);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected AuctionDisplayBE createOnClient(RegistryFriendlyByteBuf extraData) {
        BlockPos pos = extraData.readBlockPos();
        if (Minecraft.getInstance().level.getBlockEntity(pos) instanceof AuctionDisplayBE be)
            return be;
        throw new IllegalStateException("Block entity is not an AuctionDisplayBE at " + pos);
    }

    @Override
    protected void initAndReadInventory(AuctionDisplayBE contentHolder) {}

    @Override
    protected void addSlots() {}

    @Override
    protected void saveData(AuctionDisplayBE contentHolder) {}

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return contentHolder != null && !contentHolder.isRemoved()
                && player.distanceToSqr(Vec3.atCenterOf(contentHolder.getBlockPos())) <= 64;
    }
}
