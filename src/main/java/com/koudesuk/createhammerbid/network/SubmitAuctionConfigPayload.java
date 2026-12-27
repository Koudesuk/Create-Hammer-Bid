package com.koudesuk.createhammerbid.network;

import java.util.Optional;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.auction.AuctionTerms;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.item.AuctioneerLedgerItem;
import com.koudesuk.createhammerbid.item.data.LedgerData;
import com.koudesuk.createhammerbid.menu.AuctioneerControlMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client -&gt; server: "start the auction with these settings". The block position only locates the
 * open menu; every condition is re-validated server-side (design doc 6.2). The payment template is
 * read from the menu's ghost slot, which the vanilla container click path already synced.
 *
 * @param payToVault whether the proceeds go to the ledger's receiving vault or to the seller
 */
public record SubmitAuctionConfigPayload(BlockPos pos, AuctionTerms terms, long durationTicks, boolean payToVault)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SubmitAuctionConfigPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID, "submit_auction_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SubmitAuctionConfigPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, SubmitAuctionConfigPayload::pos,
                    AuctionTerms.STREAM_CODEC, SubmitAuctionConfigPayload::terms,
                    ByteBufCodecs.VAR_LONG, SubmitAuctionConfigPayload::durationTicks,
                    ByteBufCodecs.BOOL, SubmitAuctionConfigPayload::payToVault,
                    SubmitAuctionConfigPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SubmitAuctionConfigPayload payload, IPayloadContext context) {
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
        if (controller.getAuctionId() != null) {
            fail(player, "message.create_hammer_bid.config.already_active");
            return;
        }
        if (controller.getDisplayedItem().isEmpty()) {
            fail(player, "message.create_hammer_bid.config.no_item");
            return;
        }
        // The case may have merged into somebody else's since the menu was opened.
        if (!controller.mayEditDisplay(player.getUUID())) {
            fail(player, "message.create_hammer_bid.case_owned_by", controller.getOwnerName());
            return;
        }
        if (!controller.hasPackingStation()) {
            fail(player, "message.create_hammer_bid.config.no_station");
            return;
        }
        if (controller.isStationLocked()) {
            fail(player, "message.create_hammer_bid.config.station_locked");
            return;
        }
        ItemStack paymentTemplate = menu.ghostInventory.getStackInSlot(0);
        if (paymentTemplate.isEmpty()) {
            fail(player, "message.create_hammer_bid.config.no_payment_item");
            return;
        }
        LedgerData ledger = AuctioneerLedgerItem.heldLedgerOf(player);
        if (ledger == null) {
            fail(player, "message.create_hammer_bid.config.no_ledger");
            return;
        }
        Optional<GlobalPos> receivingVault = payload.payToVault() ? ledger.receivingVault() : Optional.empty();
        if (payload.payToVault() && receivingVault.isEmpty()) {
            fail(player, "message.create_hammer_bid.config.no_receiving_vault");
            return;
        }

        AuctionTerms terms = payload.terms().clamped();
        if (!terms.isBuyoutValid()) {
            fail(player, "message.create_hammer_bid.config.buyout_too_low");
            return;
        }
        long duration = Mth.clamp(payload.durationTicks(),
                AuctionManager.MIN_DURATION_TICKS, AuctionManager.MAX_DURATION_TICKS);

        Auction auction = manager.createAuction(player, controller, paymentTemplate,
                terms, duration, receivingVault);
        player.displayClientMessage(Component.translatable(
                "message.create_hammer_bid.config.started",
                terms.startPrice(), paymentTemplate.getHoverName()), false);
        AuctionNetwork.sendInfo(player.server, auction);
    }

    private static void fail(ServerPlayer player, String key, Object... args) {
        PlayerFeedback.deny(player, Component.translatable(key, args), false);
    }
}
