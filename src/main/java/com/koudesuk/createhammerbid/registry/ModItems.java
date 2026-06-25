package com.koudesuk.createhammerbid.registry;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.item.AuctionPackageItem;
import com.koudesuk.createhammerbid.item.AuctionTicketItem;
import com.koudesuk.createhammerbid.item.AuctioneerLedgerItem;
import com.koudesuk.createhammerbid.item.BidderPaddleItem;
import com.koudesuk.createhammerbid.item.DraperyKitItem;
import com.koudesuk.createhammerbid.item.VaultAccountCardItem;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;

public final class ModItems {
    public static final DeferredItem<DraperyKitItem> AUCTION_DRAPERY_4_WIDE = draperyKit(4);
    public static final DeferredItem<DraperyKitItem> AUCTION_DRAPERY_6_WIDE = draperyKit(6);
    public static final DeferredItem<DraperyKitItem> AUCTION_DRAPERY_8_WIDE = draperyKit(8);
    public static final DeferredItem<DraperyKitItem> AUCTION_DRAPERY_10_WIDE = draperyKit(10);
    public static final DeferredItem<DraperyKitItem> AUCTION_DRAPERY_12_WIDE = draperyKit(12);
    public static final DeferredItem<DraperyKitItem> AUCTION_DRAPERY_14_WIDE = draperyKit(14);

    /** Crafting material: woven from wool, the building block of every Drapery Kit. */
    public static final DeferredItem<Item> DRAPERY_FABRIC = CreateHammerBid.ITEMS.register(
            "drapery_fabric", () -> new Item(new Item.Properties()));

    public static final DeferredItem<BlockItem> AUCTION_DISPLAY_CASE = CreateHammerBid.ITEMS.registerSimpleBlockItem(
            "auction_display_case",
            ModBlocks.AUCTION_DISPLAY_CASE
    );

    public static final DeferredItem<BlockItem> AUCTION_PACKING_STATION = CreateHammerBid.ITEMS.registerSimpleBlockItem(
            "auction_packing_station",
            ModBlocks.AUCTION_PACKING_STATION
    );

    public static final DeferredItem<BlockItem> BRASS_FRAMED_WOOD = CreateHammerBid.ITEMS.registerSimpleBlockItem(
            "brass_framed_wood",
            ModBlocks.BRASS_FRAMED_WOOD
    );

    public static final DeferredItem<BlockItem> BRASS_FRAMED_PLANKS = CreateHammerBid.ITEMS.registerSimpleBlockItem(
            "brass_framed_planks",
            ModBlocks.BRASS_FRAMED_PLANKS
    );

    public static final DeferredItem<BlockItem> BRASS_FRAMED_TRIM = CreateHammerBid.ITEMS.registerSimpleBlockItem(
            "brass_framed_trim",
            ModBlocks.BRASS_FRAMED_TRIM
    );

    public static final DeferredItem<BlockItem> BRASS_FRAMED_PILLAR = CreateHammerBid.ITEMS.registerSimpleBlockItem(
            "brass_framed_pillar",
            ModBlocks.BRASS_FRAMED_PILLAR
    );

    public static final DeferredItem<BlockItem> BRASS_FRAMED_GLASS = CreateHammerBid.ITEMS.registerSimpleBlockItem(
            "brass_framed_glass",
            ModBlocks.BRASS_FRAMED_GLASS
    );

    public static final DeferredItem<BlockItem> BRASS_FRAMED_STAIRS = CreateHammerBid.ITEMS.registerSimpleBlockItem(
            "brass_framed_stairs",
            ModBlocks.BRASS_FRAMED_STAIRS
    );

    public static final DeferredItem<BlockItem> BRASS_FRAMED_SLAB = CreateHammerBid.ITEMS.registerSimpleBlockItem(
            "brass_framed_slab",
            ModBlocks.BRASS_FRAMED_SLAB
    );

    public static final DeferredItem<AuctioneerLedgerItem> AUCTIONEER_LEDGER = CreateHammerBid.ITEMS.register(
            "auctioneer_ledger", () -> new AuctioneerLedgerItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<BidderPaddleItem> BIDDER_PADDLE = CreateHammerBid.ITEMS.register(
            "bidder_paddle", () -> new BidderPaddleItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<VaultAccountCardItem> VAULT_ACCOUNT_CARD = CreateHammerBid.ITEMS.register(
            "vault_account_card", () -> new VaultAccountCardItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<AuctionTicketItem> AUCTION_TICKET = CreateHammerBid.ITEMS.register(
            "auction_ticket", () -> new AuctionTicketItem(new Item.Properties().stacksTo(1)));

    // stacksTo(1) matches Create's own package items (BuilderTransformers.packageItem).
    public static final DeferredItem<AuctionPackageItem> AUCTION_PACKAGE = CreateHammerBid.ITEMS.register(
            "auction_package", () -> new AuctionPackageItem(new Item.Properties().stacksTo(1)));

    private ModItems() {}

    private static DeferredItem<DraperyKitItem> draperyKit(int width) {
        return CreateHammerBid.ITEMS.register("auction_drapery_" + width + "_wide",
                () -> new DraperyKitItem(width, new Item.Properties().stacksTo(16)));
    }

    public static Item getDraperyKit(int width) {
        return switch (width) {
            case 4 -> AUCTION_DRAPERY_4_WIDE.get();
            case 6 -> AUCTION_DRAPERY_6_WIDE.get();
            case 8 -> AUCTION_DRAPERY_8_WIDE.get();
            case 10 -> AUCTION_DRAPERY_10_WIDE.get();
            case 12 -> AUCTION_DRAPERY_12_WIDE.get();
            case 14 -> AUCTION_DRAPERY_14_WIDE.get();
            default -> throw new IllegalArgumentException("Unsupported Drapery width: " + width);
        };
    }

    public static void register() {}
}
