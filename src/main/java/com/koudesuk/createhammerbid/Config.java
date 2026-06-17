package com.koudesuk.createhammerbid;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Gameplay settings. Registered as a SERVER config so the values live with the world and are
 * synced to clients in multiplayer (the packing station capacity is read on both sides for the
 * goggle overlay and slot lock prediction).
 */
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue PACKING_STATION_CAPACITY = BUILDER
            .comment("How many Auction Packages a single Auction Packing Station can hold.",
                    "While every station attached to a Display Case is full, that case stays locked until packages are removed.")
            .defineInRange("packingStationCapacity", 8, 1, 64);

    public static final ModConfigSpec.BooleanValue BROADCAST_AUCTION_START = BUILDER
            .comment("Whether starting an auction announces it to every online player in chat.")
            .define("broadcastAuctionStart", true);

    static final ModConfigSpec SPEC = BUILDER.build();
}
