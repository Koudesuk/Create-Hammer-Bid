package com.koudesuk.createhammerbid.registry;

import com.koudesuk.createhammerbid.network.AuctionActionPayload;
import com.koudesuk.createhammerbid.network.AuctionInfoPayload;
import com.koudesuk.createhammerbid.network.PlaceBidPayload;
import com.koudesuk.createhammerbid.network.SubmitAuctionConfigPayload;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModPackets {

    /** Registered on the mod event bus from the mod constructor. Handlers run on the main thread. */
    public static void register(final RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(SubmitAuctionConfigPayload.TYPE, SubmitAuctionConfigPayload.STREAM_CODEC,
                SubmitAuctionConfigPayload::handle);
        registrar.playToServer(AuctionActionPayload.TYPE, AuctionActionPayload.STREAM_CODEC,
                AuctionActionPayload::handle);
        registrar.playToServer(PlaceBidPayload.TYPE, PlaceBidPayload.STREAM_CODEC,
                PlaceBidPayload::handle);
        registrar.playToClient(AuctionInfoPayload.TYPE, AuctionInfoPayload.STREAM_CODEC,
                AuctionInfoPayload::handle);
    }

    private ModPackets() {}
}
