package com.koudesuk.createhammerbid.compat;

import java.util.List;

import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.auction.MarketPrice;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;

import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;

/** Average prices of the most traded items, one per row, independent of the case's content. */
public class MarketBoardDisplaySource extends DisplaySource {

    @Override
    public List<MutableComponent> provideText(DisplayLinkContext context, DisplayTargetStats stats) {
        if (!(context.level() instanceof ServerLevel level))
            return EMPTY;
        List<MutableComponent> lines = AuctionManager.get(level.getServer()).getSaleHistory()
                .mostTraded(Math.max(1, stats.maxRows())).stream()
                .map(price -> MarketPriceDisplaySource.translate("entry", price.item().getHoverName(),
                        MarketPrice.format(price.average()), price.payment().getHoverName()))
                .toList();
        return lines.isEmpty() ? List.of(MarketPriceDisplaySource.translate("no_sales")) : lines;
    }
}
