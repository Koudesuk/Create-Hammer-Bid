package com.koudesuk.createhammerbid.auction;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import javax.annotation.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.ItemStack;

/**
 * One auction record, owned and persisted by {@link AuctionManager}. The current bid, highest
 * bidder and bidder name are all derived from the last entry of {@link #bidHistory} instead of
 * being stored redundantly.
 */
public class Auction {
    public static final int MAX_BID_HISTORY = 16;

    public final UUID auctionId;
    /** Position of the display case <em>controller</em>; updated when the multiblock re-tiles. */
    public GlobalPos displayCasePos;
    public final UUID sellerUuid;
    public final String sellerName;
    /** Authoritative copy of the item being sold; emptied once the winner claims it. */
    public ItemStack displayItem;
    /** Payment item template, always count 1. */
    public final ItemStack paymentItem;
    public final long startPrice;
    public final long minIncrement;
    @Nullable
    public UUID currentReservationId;
    public Optional<GlobalPos> sellerReceivingVault;
    public final long startGameTime;
    public final long endGameTime;
    public AuctionState state;
    /** True once the display case slot has been emptied after the sale. */
    public boolean displayCleared;
    /** Per-auction paddle number counter: every auction hands out numbers starting at 001. */
    public int nextPaddleNumber;
    public final List<Bid> bidHistory;

    public static final Codec<Auction> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(a -> a.auctionId),
            GlobalPos.CODEC.fieldOf("display_pos").forGetter(a -> a.displayCasePos),
            UUIDUtil.CODEC.fieldOf("seller").forGetter(a -> a.sellerUuid),
            Codec.STRING.fieldOf("seller_name").forGetter(a -> a.sellerName),
            ItemStack.OPTIONAL_CODEC.fieldOf("display_item").forGetter(a -> a.displayItem),
            ItemStack.CODEC.fieldOf("payment_item").forGetter(a -> a.paymentItem),
            Codec.LONG.fieldOf("start_price").forGetter(a -> a.startPrice),
            Codec.LONG.fieldOf("min_increment").forGetter(a -> a.minIncrement),
            UUIDUtil.CODEC.optionalFieldOf("reservation").forGetter(a -> Optional.ofNullable(a.currentReservationId)),
            GlobalPos.CODEC.optionalFieldOf("receiving_vault").forGetter(a -> a.sellerReceivingVault),
            Codec.LONG.fieldOf("start_time").forGetter(a -> a.startGameTime),
            Codec.LONG.fieldOf("end_time").forGetter(a -> a.endGameTime),
            AuctionState.CODEC.fieldOf("state").forGetter(a -> a.state),
            Codec.BOOL.optionalFieldOf("display_cleared", false).forGetter(a -> a.displayCleared),
            Codec.INT.optionalFieldOf("next_paddle_number", 1).forGetter(a -> a.nextPaddleNumber),
            Bid.CODEC.listOf().fieldOf("bids").forGetter(a -> a.bidHistory)
    ).apply(instance, Auction::new));

    public Auction(UUID auctionId, GlobalPos displayCasePos, UUID sellerUuid, String sellerName,
            ItemStack displayItem, ItemStack paymentItem, long startPrice, long minIncrement,
            Optional<UUID> currentReservationId, Optional<GlobalPos> sellerReceivingVault,
            long startGameTime, long endGameTime, AuctionState state, boolean displayCleared,
            int nextPaddleNumber, List<Bid> bidHistory) {
        this.auctionId = auctionId;
        this.displayCasePos = displayCasePos;
        this.sellerUuid = sellerUuid;
        this.sellerName = sellerName;
        this.displayItem = displayItem;
        this.paymentItem = paymentItem;
        this.startPrice = startPrice;
        this.minIncrement = minIncrement;
        this.currentReservationId = currentReservationId.orElse(null);
        this.sellerReceivingVault = sellerReceivingVault;
        this.startGameTime = startGameTime;
        this.endGameTime = endGameTime;
        this.state = state;
        this.displayCleared = displayCleared;
        this.nextPaddleNumber = Math.max(1, nextPaddleNumber);
        this.bidHistory = new ArrayList<>(bidHistory);
    }

    /** Hands out this auction's next paddle number (001, 002, ...). Caller marks data dirty. */
    public int issuePaddleNumber() {
        return nextPaddleNumber++;
    }

    public long getCurrentBid() {
        return bidHistory.isEmpty() ? 0 : bidHistory.get(bidHistory.size() - 1).amount();
    }

    @Nullable
    public UUID getHighestBidder() {
        return bidHistory.isEmpty() ? null : bidHistory.get(bidHistory.size() - 1).bidder();
    }

    public String getHighestBidderName() {
        return bidHistory.isEmpty() ? "" : bidHistory.get(bidHistory.size() - 1).bidderName();
    }

    /** Smallest amount the next bid must reach. */
    public long nextMinBid() {
        return bidHistory.isEmpty() ? startPrice : getCurrentBid() + minIncrement;
    }

    public void pushBid(Bid bid) {
        bidHistory.add(bid);
        while (bidHistory.size() > MAX_BID_HISTORY)
            bidHistory.remove(0);
    }
}
