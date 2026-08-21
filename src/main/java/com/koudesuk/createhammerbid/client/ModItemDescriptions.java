package com.koudesuk.createhammerbid.client;

import java.util.List;

import com.koudesuk.createhammerbid.registry.ModItems;
import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.foundation.item.KineticStats;
import com.simibubi.create.foundation.item.TooltipModifier;

import net.createmod.catnip.lang.FontHelper;
import net.minecraft.world.item.Item;

/**
 * Create-style expandable tooltips ("Hold Shift for Summary"), driven by Create's global
 * ItemTooltipEvent hook. Lines come from lang keys following Create's convention:
 * {@code <descriptionId>.tooltip.summary} / {@code .condition<n>} / {@code .behaviour<n>}.
 * <p>
 * The modifier chain is the same one Create builds for its own items, so anything of ours that
 * happens to be a kinetic block also picks up Create's "Kinetic Stress Impact" section, drawn
 * and worded exactly like a Mechanical Arm's. {@link KineticStats#create} returns null for items
 * that are not kinetic blocks and {@link TooltipModifier#mapNull} turns that into a no-op, so the
 * chain needs no per-item branching.
 */
public final class ModItemDescriptions {
    private ModItemDescriptions() {}

    public static void register() {
        List<Item> items = List.of(
                ModItems.AUCTION_DISPLAY_CASE.get(),
                ModItems.AUCTIONEER_LEDGER.get(),
                ModItems.BIDDER_PADDLE.get(),
                ModItems.VAULT_ACCOUNT_CARD.get(),
                ModItems.CONTAINMENT_CHAMBER_CORE.get(),
                ModItems.ANDESITE_SPECIMEN_CAPSULE.get(),
                ModItems.BRASS_SPECIMEN_CAPSULE.get(),
                ModItems.STURDY_SPECIMEN_CAPSULE.get(),
                ModItems.NETHERITE_SPECIMEN_CAPSULE.get());
        for (Item item : items)
            TooltipModifier.REGISTRY.register(item,
                    new ItemDescription.Modifier(item, FontHelper.Palette.STANDARD_CREATE)
                            .andThen(TooltipModifier.mapNull(KineticStats.create(item))));
    }
}
