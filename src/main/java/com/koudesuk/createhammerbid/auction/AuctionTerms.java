package com.koudesuk.createhammerbid.auction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

/**
 * The price rules a seller picks when starting an auction, shared by the server, the packets and
 * the screens so they can never disagree. A buyout or reserve price of 0 means "not used".
 */
public record AuctionTerms(long startPrice, long minIncrement, long buyoutPrice, long reservePrice) {
    public static final long MAX_PRICE = 1_000_000_000L;
    public static final AuctionTerms NONE = new AuctionTerms(0, 0, 0, 0);

    /** Flat inside the auction record, so saves from before buyout and reserve prices still load. */
    public static final MapCodec<AuctionTerms> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.LONG.fieldOf("start_price").forGetter(AuctionTerms::startPrice),
            Codec.LONG.fieldOf("min_increment").forGetter(AuctionTerms::minIncrement),
            Codec.LONG.optionalFieldOf("buyout_price", 0L).forGetter(AuctionTerms::buyoutPrice),
            Codec.LONG.optionalFieldOf("reserve_price", 0L).forGetter(AuctionTerms::reservePrice)
    ).apply(instance, AuctionTerms::new));

    public static final StreamCodec<ByteBuf, AuctionTerms> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, AuctionTerms::startPrice,
            ByteBufCodecs.VAR_LONG, AuctionTerms::minIncrement,
            ByteBufCodecs.VAR_LONG, AuctionTerms::buyoutPrice,
            ByteBufCodecs.VAR_LONG, AuctionTerms::reservePrice,
            AuctionTerms::new);

    /** Client-supplied prices forced into their legal ranges. */
    public AuctionTerms clamped() {
        return new AuctionTerms(Mth.clamp(startPrice, 1, MAX_PRICE), Mth.clamp(minIncrement, 1, MAX_PRICE),
                Mth.clamp(buyoutPrice, 0, MAX_PRICE), Mth.clamp(reservePrice, 0, MAX_PRICE));
    }

    /** A buyout below the start or reserve price could never end in a sale. */
    public boolean isBuyoutValid() {
        return !hasBuyout() || buyoutPrice >= Math.max(startPrice, reservePrice);
    }

    /** What bidders may know: everything but the reserve price. */
    public AuctionTerms withoutReserve() {
        return new AuctionTerms(startPrice, minIncrement, buyoutPrice, 0);
    }

    public boolean hasBuyout() {
        return buyoutPrice > 0;
    }

    /** True if a bid of this amount buys the item on the spot. */
    public boolean isBuyout(long amount) {
        return hasBuyout() && amount >= buyoutPrice;
    }

    /** Nobody ever pays more than the buyout price. */
    public long capToBuyout(long amount) {
        return hasBuyout() ? Math.min(amount, buyoutPrice) : amount;
    }

    /** Smallest amount the next bid must reach; {@code currentBid} is 0 before the first bid. */
    public long nextMinBid(long currentBid) {
        return capToBuyout(currentBid == 0 ? startPrice : currentBid + minIncrement);
    }

    public ReserveStatus reserveStatus(long currentBid) {
        if (reservePrice == 0)
            return ReserveStatus.NONE;
        return currentBid >= reservePrice ? ReserveStatus.MET : ReserveStatus.NOT_MET;
    }
}
