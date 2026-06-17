package com.koudesuk.createhammerbid.network;

import java.util.Optional;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.item.data.LedgerData;
import com.koudesuk.createhammerbid.menu.AuctioneerControlMenu;
import com.koudesuk.createhammerbid.registry.ModDataComponents;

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
 */
public record SubmitAuctionConfigPayload(BlockPos pos, long startPrice, long minIncrement,
        long durationTicks) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SubmitAuctionConfigPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID, "submit_auction_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SubmitAuctionConfigPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, SubmitAuctionConfigPayload::pos,
                    ByteBufCodecs.VAR_LONG, SubmitAuctionConfigPayload::startPrice,
                    ByteBufCodecs.VAR_LONG, SubmitAuctionConfigPayload::minIncrement,
                    ByteBufCodecs.VAR_LONG, SubmitAuctionConfigPayload::durationTicks,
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
        LedgerData ledger = heldLedger(player);
        if (ledger == null) {
            fail(player, "message.create_hammer_bid.config.no_ledger");
            return;
        }

        long startPrice = Mth.clamp(payload.startPrice(), 1, AuctionManager.MAX_PRICE);
        long minIncrement = Mth.clamp(payload.minIncrement(), 1, AuctionManager.MAX_PRICE);
        long duration = Mth.clamp(payload.durationTicks(),
                AuctionManager.MIN_DURATION_TICKS, AuctionManager.MAX_DURATION_TICKS);
        Optional<GlobalPos> receivingVault = ledger.receivingVault();

        Auction auction = manager.createAuction(player, controller, paymentTemplate,
                startPrice, minIncrement, duration, receivingVault);
        player.displayClientMessage(Component.translatable(
                "message.create_hammer_bid.config.started",
                startPrice, paymentTemplate.getHoverName()), false);
        AuctionNetwork.sendInfo(player.server, auction);
    }

    @Nullable
    private static LedgerData heldLedger(ServerPlayer player) {
        LedgerData main = player.getMainHandItem().get(ModDataComponents.LEDGER_DATA.get());
        if (main != null && main.owner().equals(player.getUUID()))
            return main;
        LedgerData off = player.getOffhandItem().get(ModDataComponents.LEDGER_DATA.get());
        return off != null && off.owner().equals(player.getUUID()) ? off : null;
    }

    private static void fail(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(key), false);
    }
}
