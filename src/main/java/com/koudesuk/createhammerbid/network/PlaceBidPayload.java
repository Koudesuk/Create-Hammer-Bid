package com.koudesuk.createhammerbid.network;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.auction.AuctionState;
import com.koudesuk.createhammerbid.auction.BidResult;
import com.koudesuk.createhammerbid.auction.payment.PaymentSourceType;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.item.BidderPaddleItem;
import com.koudesuk.createhammerbid.menu.BidMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client -&gt; server bid request from the Bid Menu. Everything that matters - paddle ownership,
 * auction state, distance (via {@code stillValid}), funds - is re-derived server-side.
 */
public record PlaceBidPayload(BlockPos pos, long amount, PaymentSourceType sourceType)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<PlaceBidPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID, "place_bid"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PlaceBidPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, PlaceBidPayload::pos,
                    ByteBufCodecs.VAR_LONG, PlaceBidPayload::amount,
                    PaymentSourceType.STREAM_CODEC, PlaceBidPayload::sourceType,
                    PlaceBidPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(PlaceBidPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player))
            return;
        if (!(player.containerMenu instanceof BidMenu menu))
            return;
        AuctionDisplayBE be = menu.contentHolder;
        if (be == null || be.isRemoved() || !be.getBlockPos().equals(payload.pos()))
            return;
        AuctionDisplayBE controller = be.getControllerBE();
        if (controller == null)
            return;
        ItemStack paddle = BidderPaddleItem.heldPaddleOf(player);
        if (paddle == null) {
            PlayerFeedback.deny(player,
                    Component.translatable("message.create_hammer_bid.paddle.not_held"), true);
            return;
        }

        AuctionManager manager = AuctionManager.get(player.server);
        Auction auction = manager.getAuction(controller.getAuctionId());
        if (auction != null && BidderPaddleItem.isBusyElsewhere(player, paddle, auction))
            return;
        BidResult result = manager.tryPlaceBid(player, auction, payload.amount(), payload.sourceType());
        if (result == BidResult.SUCCESS && auction != null)
            BidderPaddleItem.joinAuction(player, paddle, auction);
        sendFeedback(player, result, auction);
        // Bought out: there is nothing left to bid on.
        if (result == BidResult.SUCCESS && auction != null && auction.state != AuctionState.ACTIVE)
            player.closeContainer();
    }

    public static void sendFeedback(ServerPlayer player, BidResult result, @Nullable Auction auction) {
        Component message = switch (result) {
            // The amount actually paid: a bid above the buyout price is capped to it.
            case SUCCESS -> Component.translatable(result.translationKey(),
                    auction != null ? auction.getCurrentBid() : 0,
                    auction != null ? auction.paymentItem.getHoverName() : Component.empty());
            case TOO_LOW -> Component.translatable(result.translationKey(),
                    auction != null ? auction.nextMinBid() : 0);
            default -> Component.translatable(result.translationKey());
        };
        if (result == BidResult.SUCCESS)
            player.displayClientMessage(message, true);
        else
            PlayerFeedback.deny(player, message, true);
    }

}
