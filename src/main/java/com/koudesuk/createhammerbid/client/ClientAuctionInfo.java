package com.koudesuk.createhammerbid.client;

import java.util.HashMap;
import java.util.Map;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.network.AuctionInfoPayload;

import net.minecraft.core.BlockPos;

/**
 * Client-side holder for the latest {@link AuctionInfoPayload} per display-case controller
 * position. Screens render from this instead of caching auction state themselves.
 */
public final class ClientAuctionInfo {
    private static final Map<BlockPos, AuctionInfoPayload> INFOS = new HashMap<>();

    public static void accept(AuctionInfoPayload payload) {
        if (payload.present())
            INFOS.put(payload.pos(), payload);
        else
            INFOS.remove(payload.pos());
    }

    @Nullable
    public static AuctionInfoPayload get(BlockPos pos) {
        return INFOS.get(pos);
    }

    private ClientAuctionInfo() {}
}
