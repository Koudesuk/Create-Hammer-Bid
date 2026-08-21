package com.koudesuk.createhammerbid.registry;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

public final class ModCapabilities {

    public static void register(RegisterCapabilitiesEvent event) {
        // Extract-only view of the packing station queue, for funnels / arms / hoppers.
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,
                ModBlockEntities.AUCTION_PACKING_STATION.get(),
                (station, side) -> station.getExposedHandler());

        // Capsule slot of the Containment Chamber Core: insert while idle, extract results.
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,
                ModBlockEntities.CONTAINMENT_CHAMBER_CORE.get(),
                (core, side) -> core.getExposedHandler());
    }

    private ModCapabilities() {}
}
