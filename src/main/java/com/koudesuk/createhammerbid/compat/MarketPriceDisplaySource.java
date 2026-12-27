package com.koudesuk.createhammerbid.compat;

import java.util.List;
import java.util.Optional;

import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.auction.MarketPrice;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** What the item inside the display case recently sold for, whether or not it is on auction. */
public class MarketPriceDisplaySource extends DisplaySource {

    @Override
    public List<MutableComponent> provideText(DisplayLinkContext context, DisplayTargetStats stats) {
        if (!(context.getSourceBlockEntity() instanceof AuctionDisplayBE be)
                || !(context.level() instanceof ServerLevel level))
            return EMPTY;
        ItemStack item = be.getDisplayedItem();
        if (item.isEmpty())
            return List.of(translate("no_item"));

        MutableComponent name = item.getHoverName().copy();
        Optional<MarketPrice> found = AuctionManager.get(level.getServer()).getSaleHistory().priceOf(item);
        List<MutableComponent> lines = found.map(price -> List.of(name,
                translate("average", MarketPrice.format(price.average()), price.payment().getHoverName()),
                translate("latest", MarketPrice.format(price.latest()), price.payment().getHoverName()),
                translate("sales", price.sales())))
                .orElseGet(() -> List.of(name, translate("no_sales")));

        // On a single row the price matters more than the name of an item everybody can see.
        int first = stats.maxRows() > 1 ? 0 : 1;
        return lines.subList(first, Math.min(lines.size(), first + Math.max(1, stats.maxRows())));
    }

    static MutableComponent translate(String key, Object... args) {
        return Component.translatable("display_source.create_hammer_bid.market." + key, args);
    }
}
