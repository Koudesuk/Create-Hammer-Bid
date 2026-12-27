package com.koudesuk.createhammerbid.menu;

import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.network.PlayerFeedback;
import com.koudesuk.createhammerbid.registry.ModMenus;
import com.simibubi.create.foundation.gui.menu.GhostItemMenu;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * Seller-side menu for configuring and supervising an auction. The single ghost slot (menu index
 * 36 - Create's {@link GhostItemMenu} hard-codes player slots at 0-35) holds the payment item
 * template; the vanilla container click path keeps it in sync, so the server simply reads it when
 * the config payload arrives.
 */
public class AuctioneerControlMenu extends GhostItemMenu<AuctionDisplayBE> {

    public AuctioneerControlMenu(int id, Inventory inv, RegistryFriendlyByteBuf extraData) {
        super(ModMenus.AUCTIONEER_CONTROL.get(), id, inv, extraData);
    }

    public AuctioneerControlMenu(int id, Inventory inv, AuctionDisplayBE contentHolder) {
        super(ModMenus.AUCTIONEER_CONTROL.get(), id, inv, contentHolder);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected AuctionDisplayBE createOnClient(RegistryFriendlyByteBuf extraData) {
        BlockPos pos = extraData.readBlockPos();
        if (Minecraft.getInstance().level.getBlockEntity(pos) instanceof AuctionDisplayBE be)
            return be;
        // Opened remotely via a bound ledger: the case may be outside the client's view (or in
        // another dimension). A detached stand-in carries the position; live data comes from
        // ClientAuctionInfo and the server-side menu, which always wraps the real block entity.
        return new AuctionDisplayBE(pos,
                com.koudesuk.createhammerbid.registry.ModBlocks.AUCTION_DISPLAY_CASE.get().defaultBlockState());
    }

    @Override
    protected ItemStackHandler createGhostInventory() {
        return new ItemStackHandler(1);
    }

    @Override
    protected boolean allowRepeats() {
        return false;
    }

    @Override
    protected void initAndReadInventory(AuctionDisplayBE contentHolder) {
        super.initAndReadInventory(contentHolder);
        // Reopening the menu on a running auction shows its payment item in the ghost slot.
        if (contentHolder != null && contentHolder.getLevel() instanceof ServerLevel level) {
            Auction auction = AuctionManager.get(level.getServer()).getAuction(contentHolder.getAuctionId());
            if (auction != null)
                ghostInventory.setStackInSlot(0, auction.paymentItem.copy());
        }
    }

    /**
     * Item area of the small gold-framed square on the custom ledger GUI texture (the big square
     * above it showcases the displayed item instead). The recess is local x195-210 / y91-106, i.e.
     * exactly the 16x16 a vanilla slot occupies - keep it that way: the hover highlight is drawn
     * over the same box, so any mismatch spills visibly onto the gold frame.
     */
    public static final int GHOST_SLOT_X = 195;
    public static final int GHOST_SLOT_Y = 91;

    @Override
    protected void addSlots() {
        addPlayerSlots(36, 172);
        addSlot(new SlotItemHandler(ghostInventory, 0, GHOST_SLOT_X, GHOST_SLOT_Y));
    }

    @Override
    protected void saveData(AuctionDisplayBE contentHolder) {}

    @Override
    public void clicked(int slotId, int dragType, ClickType clickType, Player player) {
        // The payment item is immutable while the auction runs (design doc 6.7).
        if (slotId >= 36 && isLocked()) {
            if (player instanceof ServerPlayer)
                PlayerFeedback.deny(player,
                        Component.translatable("message.create_hammer_bid.config.already_active"), true);
            return;
        }
        super.clicked(slotId, dragType, clickType, player);
    }

    public boolean isLocked() {
        return contentHolder != null && contentHolder.isDisplayLocked();
    }

    @Override
    public boolean stillValid(Player player) {
        // No distance check: a bound Auctioneer Ledger may open this menu from anywhere.
        return contentHolder != null && !contentHolder.isRemoved();
    }
}
