package com.koudesuk.createhammerbid.registry;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.advancement.AuctionValueTrigger;
import com.koudesuk.createhammerbid.advancement.SimpleAuctionTrigger;

import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Custom advancement criterion triggers fired from auction gameplay. Registered to the vanilla
 * trigger-type registry so the generated advancement JSON can reference them by id.
 */
public final class ModTriggers {
    public static final DeferredRegister<CriterionTrigger<?>> TRIGGERS =
            DeferredRegister.create(Registries.TRIGGER_TYPE, CreateHammerBid.MODID);

    /** Seller listed a brand new auction. */
    public static final DeferredHolder<CriterionTrigger<?>, SimpleAuctionTrigger> STARTED_AUCTION =
            TRIGGERS.register("started_auction", SimpleAuctionTrigger::new);

    /** A bidder placed a valid bid. */
    public static final DeferredHolder<CriterionTrigger<?>, SimpleAuctionTrigger> PLACED_BID =
            TRIGGERS.register("placed_bid", SimpleAuctionTrigger::new);

    /** A previous high bidder got outbid by someone else. */
    public static final DeferredHolder<CriterionTrigger<?>, SimpleAuctionTrigger> OUTBID =
            TRIGGERS.register("outbid", SimpleAuctionTrigger::new);

    /** Seller's auction settled with a winner (carries the final price). */
    public static final DeferredHolder<CriterionTrigger<?>, AuctionValueTrigger> SOLD_ITEM =
            TRIGGERS.register("sold_item", AuctionValueTrigger::new);

    /** Winner claimed an auction (carries the final price). */
    public static final DeferredHolder<CriterionTrigger<?>, AuctionValueTrigger> WON_AUCTION =
            TRIGGERS.register("won_auction", AuctionValueTrigger::new);

    /** A player hung a Drapery from a Gantry with a Drapery Kit. */
    public static final DeferredHolder<CriterionTrigger<?>, SimpleAuctionTrigger> PLACED_DRAPERY =
            TRIGGERS.register("placed_drapery", SimpleAuctionTrigger::new);

    /** A player recoloured a hung Drapery with a dye. */
    public static final DeferredHolder<CriterionTrigger<?>, SimpleAuctionTrigger> DYED_DRAPERY =
            TRIGGERS.register("dyed_drapery", SimpleAuctionTrigger::new);

    private ModTriggers() {}

    public static void register() {}
}
