package com.koudesuk.createhammerbid.network;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.auction.AuctionState;
import com.koudesuk.createhammerbid.auction.BidResult;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.menu.AuctioneerControlMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -&gt; server seller actions on a running auction: cancel or end early. */
public record AuctionActionPayload(BlockPos pos, byte action) implements CustomPacketPayload {
    public static final byte CANCEL = 0;
    public static final byte END_EARLY = 1;

    public static final CustomPacketPayload.Type<AuctionActionPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID, "auction_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AuctionActionPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, AuctionActionPayload::pos,
                    ByteBufCodecs.BYTE, AuctionActionPayload::action,
                    AuctionActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(AuctionActionPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player))
            return;
        if (!(player.containerMenu instanceof AuctioneerControlMenu menu))
            return;
        AuctionDisplayBE be = menu.contentHolder;
        if (be == null || be.isRemoved() || !be.getBlockPos().equals(payload.pos()))
            return;
        AuctionDisplayBE controller = be.getControllerBE();
        if (controller == null)
            return;

        AuctionManager manager = AuctionManager.get(player.server);
        Auction auction = manager.getAuction(controller.getAuctionId());
        if (auction == null)
            return;
        if (!player.getUUID().equals(auction.sellerUuid)) {
            PlayerFeedback.deny(player,
                    Component.translatable("message.create_hammer_bid.not_seller"), false);
            return;
        }

        // The menu also opens on a sold auction whose package still waits for a station.
        boolean running = auction.state == AuctionState.ACTIVE;
        if (payload.action() == CANCEL) {
            manager.cancelAuction(player.server, auction);
            player.displayClientMessage(Component.translatable(running
                    ? "message.create_hammer_bid.auction_cancelled"
                    : "message.create_hammer_bid.sale_closed"), false);
        } else if (payload.action() == END_EARLY) {
            manager.endAuction(player.server, auction);
            if (running)
                player.displayClientMessage(
                        Component.translatable("message.create_hammer_bid.auction_ended_early"), false);
            else
                PlayerFeedback.deny(player, Component.translatable(BidResult.NOT_ACTIVE.translationKey()), false);
        }
    }
}
