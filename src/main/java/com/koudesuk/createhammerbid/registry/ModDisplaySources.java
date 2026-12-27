package com.koudesuk.createhammerbid.registry;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.compat.AuctionStatusDisplaySource;
import com.koudesuk.createhammerbid.compat.MarketBoardDisplaySource;
import com.koudesuk.createhammerbid.compat.MarketPriceDisplaySource;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;

import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModDisplaySources {
    public static final DeferredRegister<DisplaySource> DISPLAY_SOURCES =
            DeferredRegister.create(CreateRegistries.DISPLAY_SOURCE, CreateHammerBid.MODID);

    public static final DeferredHolder<DisplaySource, AuctionStatusDisplaySource> AUCTION_STATUS =
            DISPLAY_SOURCES.register("auction_status", AuctionStatusDisplaySource::new);

    public static final DeferredHolder<DisplaySource, MarketPriceDisplaySource> MARKET_PRICE =
            DISPLAY_SOURCES.register("market_price", MarketPriceDisplaySource::new);

    public static final DeferredHolder<DisplaySource, MarketBoardDisplaySource> MARKET_BOARD =
            DISPLAY_SOURCES.register("market_board", MarketBoardDisplaySource::new);

    private ModDisplaySources() {}

    public static void register() {}
}
