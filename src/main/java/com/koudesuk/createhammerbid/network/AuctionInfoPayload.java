package com.koudesuk.createhammerbid.network;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionState;
import com.koudesuk.createhammerbid.auction.AuctionTerms;
import com.koudesuk.createhammerbid.auction.ReserveStatus;
import com.koudesuk.createhammerbid.client.ClientAuctionInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server -&gt; client snapshot of one auction, pushed only when the auction actually changes.
 * Remaining time is derived client-side from {@code endGameTime} minus the (already synced) game
 * time, so no periodic packets are needed. {@code present == false} means "no auction here".
 * Only the seller receives the reserve price itself, everybody else just its {@code reserve} status.
 */
public record AuctionInfoPayload(BlockPos pos, boolean present, String state, ItemStack paymentItem,
        AuctionTerms terms, ReserveStatus reserve, long currentBid, String highestBidderName,
        String sellerName, long endGameTime, boolean youAreHighest) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<AuctionInfoPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID, "auction_info"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AuctionInfoPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeBlockPos(payload.pos());
                buf.writeBoolean(payload.present());
                buf.writeUtf(payload.state());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, payload.paymentItem());
                AuctionTerms.STREAM_CODEC.encode(buf, payload.terms());
                buf.writeEnum(payload.reserve());
                buf.writeVarLong(payload.currentBid());
                buf.writeUtf(payload.highestBidderName());
                buf.writeUtf(payload.sellerName());
                buf.writeVarLong(payload.endGameTime());
                buf.writeBoolean(payload.youAreHighest());
            },
            buf -> new AuctionInfoPayload(
                    buf.readBlockPos(),
                    buf.readBoolean(),
                    buf.readUtf(),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                    AuctionTerms.STREAM_CODEC.decode(buf),
                    buf.readEnum(ReserveStatus.class),
                    buf.readVarLong(),
                    buf.readUtf(),
                    buf.readUtf(),
                    buf.readVarLong(),
                    buf.readBoolean()
            )
    );

    public static AuctionInfoPayload of(Auction auction, ServerPlayer viewer) {
        boolean isSeller = viewer.getUUID().equals(auction.sellerUuid);
        return new AuctionInfoPayload(auction.displayCasePos.pos(), true, auction.state.getSerializedName(),
                auction.paymentItem.copy(), isSeller ? auction.terms : auction.terms.withoutReserve(),
                auction.reserveStatus(), auction.getCurrentBid(),
                auction.getHighestBidderName(), auction.sellerName, auction.endGameTime,
                viewer.getUUID().equals(auction.getHighestBidder()));
    }

    public static AuctionInfoPayload removed(BlockPos pos) {
        return new AuctionInfoPayload(pos, false, "", ItemStack.EMPTY, AuctionTerms.NONE, ReserveStatus.NONE,
                0, "", "", 0, false);
    }

    public boolean isActive() {
        return present && AuctionState.ACTIVE.getSerializedName().equals(state);
    }

    /** Smallest valid next bid according to this snapshot. */
    public long nextMinBid() {
        return terms.nextMinBid(currentBid);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(AuctionInfoPayload payload, IPayloadContext context) {
        ClientAuctionInfo.accept(payload);
    }
}
