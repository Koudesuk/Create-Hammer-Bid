package com.koudesuk.createhammerbid.client;

import java.util.List;

import com.koudesuk.createhammerbid.registry.ModItems;
import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.foundation.item.TooltipModifier;

import net.createmod.catnip.lang.FontHelper;
import net.minecraft.world.item.Item;

/**
 * Create-style expandable tooltips ("Hold Shift for Summary"), driven by Create's global
 * ItemTooltipEvent hook. Lines come from lang keys following Create's convention:
 * {@code <descriptionId>.tooltip.summary} / {@code .condition<n>} / {@code .behaviour<n>}.
 */
public final class ModItemDescriptions {
    private ModItemDescriptions() {}

    public static void register() {
        List<Item> items = List.of(
                ModItems.AUCTION_DISPLAY_CASE.get(),
                ModItems.AUCTIONEER_LEDGER.get(),
                ModItems.BIDDER_PADDLE.get(),
                ModItems.VAULT_ACCOUNT_CARD.get());
        for (Item item : items)
            TooltipModifier.REGISTRY.register(item,
                    new ItemDescription.Modifier(item, FontHelper.Palette.STANDARD_CREATE));
    }
}
