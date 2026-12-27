package com.koudesuk.createhammerbid.compat;

import java.util.ArrayList;
import java.util.List;

import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.auction.AuctionState;
import com.koudesuk.createhammerbid.auction.ReserveStatus;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * Lets a Display Link attached to an Auction Display Case broadcast the live auction state to
 * Display Boards, Nixie Tubes, signs and the like: item, current bid, highest bidder, countdown.
 * Runs server-side, so it reads the AuctionManager directly.
 */
public class AuctionStatusDisplaySource extends DisplaySource {

    @Override
    public List<MutableComponent> provideText(DisplayLinkContext context, DisplayTargetStats stats) {
        if (!(context.getSourceBlockEntity() instanceof AuctionDisplayBE be)
                || !(context.level() instanceof ServerLevel serverLevel))
            return EMPTY;
        AuctionDisplayBE controller = be.getControllerBE();
        if (controller == null)
            return EMPTY;

        AuctionManager manager = AuctionManager.get(serverLevel.getServer());
        Auction auction = manager.getAuction(controller.getAuctionId());
        if (auction == null || auction.state != AuctionState.ACTIVE) {
            ItemStack shown = controller.getDisplayedItem();
            if (shown.isEmpty())
                return List.of(translate("no_auction"));
            return List.of(shown.getHoverName().copy(), translate("not_started"));
        }

        List<MutableComponent> lines = new ArrayList<>();
        lines.add(auction.displayItem.getHoverName().copy());
        if (auction.bidHistory.isEmpty()) {
            lines.add(translate("start", auction.terms.startPrice(), auction.paymentItem.getHoverName()));
            lines.add(translate("no_bids"));
        } else {
            lines.add(translate("bid", auction.getCurrentBid(), auction.paymentItem.getHoverName()));
            lines.add(translate("bidder", auction.getHighestBidderName()));
        }
        long remainingTicks = Math.max(0, auction.endGameTime - serverLevel.getServer().overworld().getGameTime());
        long seconds = remainingTicks / 20;
        lines.add(translate("time", String.format("%d:%02d", seconds / 60, seconds % 60)));
        // Optional extras go last, so boards laid out for the lines above keep their rows.
        if (auction.terms.hasBuyout())
            lines.add(translate("buyout", auction.terms.buyoutPrice(), auction.paymentItem.getHoverName()));
        if (auction.reserveStatus() != ReserveStatus.NONE)
            lines.add(translate(auction.reserveStatus() == ReserveStatus.MET ? "reserve_met" : "reserve_not_met"));

        // Trim to what the target can actually show, most important lines first.
        int maxRows = Math.max(1, stats.maxRows());
        return lines.size() <= maxRows ? lines : new ArrayList<>(lines.subList(0, maxRows));
    }

    @Override
    public int getPassiveRefreshTicks() {
        return 20; // the countdown should tick visibly
    }

    @Override
    protected String getTranslationKey() {
        return "auction_status";
    }

    private static MutableComponent translate(String key, Object... args) {
        return Component.translatable("display_source.create_hammer_bid.auction." + key, args);
    }
}
