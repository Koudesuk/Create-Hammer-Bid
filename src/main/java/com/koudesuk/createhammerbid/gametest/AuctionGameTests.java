package com.koudesuk.createhammerbid.gametest;

import static com.koudesuk.createhammerbid.gametest.Scene.CASE;
import static com.koudesuk.createhammerbid.gametest.Scene.LINK;
import static com.koudesuk.createhammerbid.gametest.Scene.UNLOADED;
import static com.koudesuk.createhammerbid.gametest.Scene.VAULT;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.EMPTY;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.count;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.countItem;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.diamonds;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.keyOf;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.withConfig;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.auction.AuctionState;
import com.koudesuk.createhammerbid.auction.AuctionTerms;
import com.koudesuk.createhammerbid.auction.BidResult;
import com.koudesuk.createhammerbid.auction.MarketPrice;
import com.koudesuk.createhammerbid.auction.ReserveStatus;
import com.koudesuk.createhammerbid.auction.SaleHistory;
import com.koudesuk.createhammerbid.auction.SaleRecord;
import com.koudesuk.createhammerbid.auction.payment.PaymentSourceType;
import com.koudesuk.createhammerbid.blockentity.AuctionPackingStationBE;
import com.koudesuk.createhammerbid.item.BidderPaddleItem;
import com.koudesuk.createhammerbid.network.AuctionInfoPayload;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModDisplaySources;
import com.koudesuk.createhammerbid.registry.ModItems;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkBlock;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkBlockEntity;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * Regression tests for every path that moves player property through {@link AuctionManager}. Run
 * them with the {@code gameTestServer} run configuration, or {@code /test runall} in a dev world.
 *
 * <p>This package is stripped from the released jar (see the {@code jar} task in build.gradle), so
 * nothing outside of it may ever reference it. NeoForge finds the class through
 * {@link GameTestHolder} alone, which is why there is no {@code RegisterGameTestsEvent} listener.</p>
 */
@GameTestHolder(CreateHammerBid.MODID)
@PrefixGameTestTemplate(false)
public final class AuctionGameTests {
    private AuctionGameTests() {}

    // ------------------------------------------------------------------------
    // Payment items with components
    // ------------------------------------------------------------------------

    /** An empty shulker box must never turn into the filled one the seller used as the template. */
    @GameTest(template = EMPTY)
    public static void filledShulkerPaymentIsNotDuplicated(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack filled = new ItemStack(Items.SHULKER_BOX);
            filled.set(DataComponents.CONTAINER,
                    ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 64))));
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.join("alice");
            alice.getInventory().add(new ItemStack(Items.SHULKER_BOX));

            Auction auction = scene.start(seller, filled, 1, 1);
            BidResult result = scene.bid(alice, auction, 1);
            scene.manager.endAuction(scene.server, auction);

            helper.assertValueEqual(diamondsInShulkers(seller) + diamondsInShulkers(alice), 0,
                    "diamonds created by paying with an empty shulker box");
            helper.assertValueEqual(result, BidResult.INSUFFICIENT_FUNDS, "bid with an empty shulker box");
            helper.assertValueEqual(count(alice, new ItemStack(Items.SHULKER_BOX)), 1,
                    "empty shulker boxes the bidder keeps");
        }
        helper.succeed();
    }

    /** Whatever happens to a renamed item in an auction, its name must survive. */
    @GameTest(template = EMPTY)
    public static void renamedItemsKeepTheirComponents(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack renamed = new ItemStack(Items.DIAMOND, 10);
            renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Heirloom"));
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.join("alice");
            alice.getInventory().add(renamed.copy());

            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            BidResult result = scene.bid(alice, auction, 10);
            scene.manager.cancelAuction(scene.server, auction);

            helper.assertValueEqual(count(alice, renamed), 10, "renamed diamonds after the cancellation");
            helper.assertValueEqual(result, BidResult.INSUFFICIENT_FUNDS, "bid with renamed diamonds");
        }
        helper.succeed();
    }

    /** A Healing price is paid with Healing, even when a water bottle sits in an earlier slot. */
    @GameTest(template = EMPTY)
    public static void onlyMatchingComponentsArePaid(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
            ItemStack healing = PotionContents.createItemStack(Items.POTION, Potions.HEALING);
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.join("alice");
            alice.getInventory().add(water.copy());
            alice.getInventory().add(healing.copy());

            Auction auction = scene.start(seller, healing, 1, 1);
            helper.assertValueEqual(scene.bid(alice, auction, 1), BidResult.SUCCESS, "bid with a healing potion");
            helper.assertValueEqual(count(alice, water), 1, "water bottles the bidder keeps");
            helper.assertValueEqual(count(alice, healing), 0, "healing potions the bidder keeps");

            scene.manager.endAuction(scene.server, auction);
            helper.assertValueEqual(count(seller, healing), 1, "healing potions paid to the seller");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void vaultPaymentMatchesComponents(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.join("alice");
            IItemHandler vault = scene.placeVault(water.copy());
            scene.giveCard(alice);

            Auction auction = scene.start(seller, PotionContents.createItemStack(Items.POTION, Potions.HEALING), 1, 1);
            helper.assertValueEqual(scene.manager.tryPlaceBid(alice, auction, 1, PaymentSourceType.VAULT_CARD),
                    BidResult.INSUFFICIENT_FUNDS, "vault bid with a water bottle");
            helper.assertValueEqual(count(vault, water), 1, "water bottles left in the vault");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Bidding, refunds, cancellation
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void bidTakesTheFullAmount(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 5);

            helper.assertValueEqual(scene.bid(seller, auction, 10), BidResult.SELLER_CANNOT_BID, "seller's bid");
            helper.assertValueEqual(scene.bid(alice, auction, 9), BidResult.TOO_LOW, "bid below the start price");
            helper.assertValueEqual(scene.bid(alice, auction, 65), BidResult.INSUFFICIENT_FUNDS,
                    "bid beyond the funds");
            helper.assertValueEqual(diamonds(alice), 64, "diamonds after rejected bids");

            helper.assertValueEqual(scene.bid(alice, auction, 10), BidResult.SUCCESS, "valid bid");
            helper.assertValueEqual(diamonds(alice), 54, "diamonds after the bid");
            helper.assertValueEqual(auction.getCurrentBid(), 10L, "current bid");
            helper.assertValueEqual(auction.getHighestBidder(), alice.getUUID(), "highest bidder");
            helper.assertValueEqual(auction.nextMinBid(), 15L, "next minimum bid");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void outbidIsRefunded(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            ServerPlayer bob = scene.joinWithDiamonds("bob", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);

            scene.bid(alice, auction, 10);
            helper.assertValueEqual(scene.bid(alice, auction, 20), BidResult.SUCCESS, "raise of the own bid");
            helper.assertValueEqual(diamonds(alice), 44, "diamonds after raising the own bid");

            helper.assertValueEqual(scene.bid(bob, auction, 30), BidResult.SUCCESS, "outbidding");
            helper.assertValueEqual(diamonds(alice), 64, "diamonds of the outbid player");
            helper.assertValueEqual(diamonds(bob), 34, "diamonds of the highest bidder");
        }
        helper.succeed();
    }

    /** Regression: the whole new amount was due before the old bid came back, so 64 diamonds could not raise 40. */
    @GameTest(template = EMPTY)
    public static void raisingTheOwnBidCostsTheDifference(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), new AuctionTerms(10, 1, 64, 0));
            scene.bid(alice, auction, 40);
            helper.assertValueEqual(scene.bid(alice, auction, 60), BidResult.SUCCESS, "raise beyond the rest");
            helper.assertValueEqual(diamonds(alice), 4, "diamonds after the raise");
            helper.assertValueEqual(scene.bid(alice, auction, 64), BidResult.SUCCESS, "buyout with the last diamonds");
            helper.assertValueEqual(diamonds(alice), 0, "diamonds after the buyout");
            helper.assertValueEqual(diamonds(seller), 64, "diamonds paid to the seller");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void cancelRefundsAndReleasesTheItem(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);

            scene.manager.cancelAuction(scene.server, auction);
            helper.assertValueEqual(diamonds(alice), 64, "diamonds after the cancellation");
            helper.assertValueEqual(diamonds(seller), 0, "diamonds the seller received");
            scene.assertItemReturned(auction);
        }
        helper.succeed();
    }

    /** Regression: this told the winner about a refund that never happened. */
    @GameTest(template = EMPTY)
    public static void cancellingASaleHandsThePackageOver(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);
            scene.manager.endAuction(scene.server, auction);
            scene.told(alice);

            scene.manager.cancelAuction(scene.server, auction);
            List<String> told = scene.told(alice);
            helper.assertTrue(told.contains("message.notify.package_handed_over"), "the winner must hear about it");
            helper.assertFalse(told.contains("endmsg.cancelled_title"), "nothing was cancelled");
            helper.assertValueEqual(countItem(alice, ModItems.AUCTION_PACKAGE.get().getDefaultInstance()), 1,
                    "packages handed over");
            helper.assertValueEqual(diamonds(alice), 54, "diamonds of the winner");
            helper.assertValueEqual(diamonds(seller), 10, "diamonds of the seller");
            helper.assertFalse(scene.displayCase().isDisplayLocked(), "the case must be free again");
            scene.assertGone(auction);
        }
        helper.succeed();
    }

    /** The record only keeps the latest bids; the current one must never fall out of it. */
    @GameTest(template = EMPTY)
    public static void bidHistoryIsLimited(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 1, 1);
            int bids = Auction.MAX_BID_HISTORY + 5;
            for (int amount = 1; amount <= bids; amount++)
                helper.assertValueEqual(scene.bid(alice, auction, amount), BidResult.SUCCESS, "bid " + amount);
            helper.assertValueEqual(auction.bidHistory.size(), Auction.MAX_BID_HISTORY, "remembered bids");
            helper.assertValueEqual(auction.getCurrentBid(), (long) bids, "current bid");
            helper.assertValueEqual(diamonds(alice), 64 - bids, "diamonds in escrow");
        }
        helper.succeed();
    }

    /** Breaking the case mid-auction is a cancellation too. */
    @GameTest(template = EMPTY)
    public static void breakingTheCaseRefunds(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);

            helper.setBlock(CASE, Blocks.AIR);
            helper.assertValueEqual(diamonds(alice), 64, "diamonds after the case broke");
            scene.assertGone(auction);
            scene.assertTold(seller, "message.notify.case_destroyed");
            scene.assertTold(alice, "endmsg.cancelled_title", "endmsg.cancelled_line");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Timing
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void lateBidExtendsTheAuction(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            long window = Config.ANTI_SNIPE_SECONDS.get() * 20L;
            helper.assertTrue(window > 1, "antiSnipeSeconds must be enabled for this test");
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);

            long exactlyInTime = scene.now() + window;
            auction.endGameTime = exactlyInTime;
            scene.bid(alice, auction, 10);
            helper.assertValueEqual(auction.endGameTime, exactlyInTime, "end time after a bid outside the window");

            long lastTick = scene.now() + 1;
            auction.endGameTime = lastTick;
            scene.bid(alice, auction, 5);
            helper.assertValueEqual(auction.endGameTime, lastTick, "end time after a rejected bid");
            helper.assertValueEqual(scene.bid(alice, auction, 20), BidResult.SUCCESS, "bid in the last tick");
            helper.assertValueEqual(auction.endGameTime, lastTick + window, "end time after a late bid");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void antiSnipingCanBeSwitchedOff(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            long lastTick = scene.now() + 1;
            auction.endGameTime = lastTick;
            withConfig(Config.ANTI_SNIPE_SECONDS, 0, () -> scene.bid(alice, auction, 10));
            helper.assertValueEqual(auction.getCurrentBid(), 10L, "current bid");
            helper.assertValueEqual(auction.endGameTime, lastTick, "end time without anti-sniping");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void expiredAuctionSettlesItself(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);

            auction.endGameTime = scene.now();
            helper.assertValueEqual(scene.bid(alice, auction, 20), BidResult.ENDED, "bid after the end");
            // The manager only looks at the clock on every 20th tick.
            for (int tick = 0; tick < 20; tick++)
                scene.manager.serverTick(scene.server);
            helper.assertValueEqual(diamonds(seller), 10, "diamonds paid to the seller");
            helper.assertTrue(scene.manager.getAuction(auction.auctionId) == null, "the auction record must be gone");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Buyout and reserve price
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void buyoutSellsAtOnceForItsPrice(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            ServerPlayer bob = scene.joinWithDiamonds("bob", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), new AuctionTerms(10, 100, 50, 50));
            scene.bid(alice, auction, 10);
            helper.assertValueEqual(auction.nextMinBid(), 50L, "next minimum bid, capped to the buyout price");

            helper.assertValueEqual(scene.bid(bob, auction, 64), BidResult.SUCCESS, "bid above the buyout price");
            helper.assertValueEqual(diamonds(bob), 14, "diamonds left to the buyer");
            helper.assertValueEqual(diamonds(alice), 64, "diamonds of the outbid player");
            helper.assertValueEqual(diamonds(seller), 50, "diamonds paid to the seller");
            helper.assertTrue(scene.manager.getAuction(auction.auctionId) == null, "the auction record must be gone");
            helper.assertValueEqual(scene.bid(alice, auction, 60), BidResult.NOT_ACTIVE, "bid after the buyout");

            ItemStack paddle = ModItems.BIDDER_PADDLE.get().getDefaultInstance();
            BidderPaddleItem.bindIfNeeded(paddle, bob);
            BidderPaddleItem.joinAuction(bob, paddle, auction);
            helper.assertTrue(paddle.get(ModDataComponents.PADDLE_DATA.get()).activeAuction().isEmpty(),
                    "a paddle must not join an auction that is over");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void missedReserveRefundsTheBidder(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), new AuctionTerms(10, 1, 0, 30));
            scene.bid(alice, auction, 29);
            helper.assertValueEqual(auction.reserveStatus(), ReserveStatus.NOT_MET, "status below the reserve");

            scene.manager.endAuction(scene.server, auction);
            helper.assertValueEqual(diamonds(alice), 64, "diamonds refunded to the bidder");
            helper.assertValueEqual(diamonds(seller), 0, "diamonds the seller received");
            scene.assertItemReturned(auction);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void metReserveSells(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), new AuctionTerms(10, 1, 0, 30));
            scene.bid(alice, auction, 30);
            helper.assertValueEqual(auction.reserveStatus(), ReserveStatus.MET, "status at the reserve");

            scene.manager.endAuction(scene.server, auction);
            helper.assertValueEqual(diamonds(seller), 30, "diamonds paid to the seller");
        }
        helper.succeed();
    }

    /** The reserve price is a secret: a modified client must not find it in the packet either. */
    @GameTest(template = EMPTY)
    public static void onlyTheSellerSeesTheReserve(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.join("alice");
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), new AuctionTerms(10, 1, 50, 30));

            helper.assertValueEqual(AuctionInfoPayload.of(auction, seller).terms(), auction.terms, "seller's terms");
            AuctionInfoPayload seen = AuctionInfoPayload.of(auction, alice);
            helper.assertValueEqual(seen.terms(), new AuctionTerms(10, 1, 50, 0), "bidder's terms");
            helper.assertValueEqual(seen.reserve(), ReserveStatus.NOT_MET, "bidder's reserve status");
        }
        helper.succeed();
    }

    /** Auctions saved before buyout and reserve prices existed keep running after the update. */
    @GameTest(template = EMPTY)
    public static void termsStayCompatibleWithOldSaves(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            AuctionTerms terms = new AuctionTerms(10, 3, 50, 30);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), terms);
            helper.assertValueEqual(scene.reloadManager().getAuction(auction.auctionId).terms, terms, "loaded terms");

            RegistryOps<Tag> ops = scene.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            CompoundTag saved = (CompoundTag) Auction.CODEC.encodeStart(ops, auction).getOrThrow();
            helper.assertValueEqual(saved.getLong("start_price"), 10L, "start price where 1.2.0 stored it");
            helper.assertValueEqual(saved.getLong("min_increment"), 3L, "increment where 1.2.0 stored it");
            saved.remove("buyout_price");
            saved.remove("reserve_price");
            helper.assertValueEqual(Auction.CODEC.parse(ops, saved).getOrThrow().terms,
                    new AuctionTerms(10, 3, 0, 0), "terms loaded from a 1.2.0 save");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void clientTermsAreValidated(GameTestHelper helper) {
        helper.assertValueEqual(new AuctionTerms(-5, 0, -1, Long.MAX_VALUE).clamped(),
                new AuctionTerms(1, 1, 0, AuctionTerms.MAX_PRICE), "clamped terms");
        helper.assertTrue(new AuctionTerms(10, 1, 0, 30).isBuyoutValid(), "no buyout price is always fine");
        helper.assertTrue(new AuctionTerms(10, 1, 30, 30).isBuyoutValid(), "buyout equal to the reserve is fine");
        helper.assertFalse(new AuctionTerms(10, 1, 9, 0).isBuyoutValid(), "buyout below the start price");
        helper.assertFalse(new AuctionTerms(10, 1, 20, 30).isBuyoutValid(), "buyout below the reserve price");
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Settlement
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void settlementPaysAndPacks(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            AuctionPackingStationBE station = scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);

            scene.manager.endAuction(scene.server, auction);
            helper.assertValueEqual(diamonds(seller), 10, "diamonds paid to the seller");
            helper.assertValueEqual(diamonds(alice), 54, "diamonds left to the winner");
            helper.assertValueEqual(countItem(alice, ModItems.AUCTION_TICKET.get().getDefaultInstance()), 1, "tickets");
            helper.assertValueEqual(station.packageCount(), 1, "packages in the station");
            helper.assertTrue(PackageItem.getContents(station.getQueue().getStackInSlot(0))
                    .getStackInSlot(0).is(Items.NETHERITE_INGOT), "the package must hold the prize");
            helper.assertTrue(scene.displayCase().getDisplayedItem().isEmpty(), "the case must be empty");
            helper.assertTrue(scene.displayCase().getAuctionId() == null, "the case must be unlocked");
            helper.assertTrue(scene.manager.getAuction(auction.auctionId) == null, "the auction record must be gone");
        }
        helper.succeed();
    }

    /** Without a station the package is held, and breaking the case hands it to the winner. */
    @GameTest(template = EMPTY)
    public static void heldPackageReachesTheWinner(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);

            scene.manager.endAuction(scene.server, auction);
            helper.assertValueEqual(auction.state, AuctionState.SOLD, "state while the package is held");
            helper.assertTrue(scene.manager.hasPendingPackages(auction.displayCasePos), "the package must be held");
            helper.assertTrue(scene.displayCase().isDisplayLocked(), "the case must stay locked");

            ItemStack box = ModItems.AUCTION_PACKAGE.get().getDefaultInstance();
            helper.assertValueEqual(countItem(alice, box), 0, "packages before the case breaks");
            helper.setBlock(CASE, Blocks.AIR);
            helper.assertValueEqual(countItem(alice, box), 1, "packages after the case broke");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void endingWithoutBidsReturnsTheItem(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            scene.manager.endAuction(scene.server, auction);
            scene.assertItemReturned(auction);
        }
        helper.succeed();
    }

    /** Records from before the packing station: the prize still sits in the auction itself. */
    @GameTest(template = EMPTY)
    public static void oldUnclaimedPrizesArePacked(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);

            auction.state = AuctionState.SOLD;
            auction.displayCleared = true;
            AuctionManager restarted = scene.reloadManager();
            auction.state = AuctionState.ACTIVE; // the live auction goes on as if nothing happened
            for (int tick = 0; tick < 40; tick++)
                restarted.serverTick(scene.server);

            helper.assertValueEqual(countItem(alice, ModItems.AUCTION_PACKAGE.get().getDefaultInstance()), 1,
                    "packages made from the old record");
            helper.assertTrue(restarted.getAuction(auction.auctionId) == null, "the old record must be gone");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // What players hear about it
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void newAuctionsAreAnnounced(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.join("alice");
            ItemStack diamond = new ItemStack(Items.DIAMOND);
            withConfig(Config.BROADCAST_AUCTION_START, true, () -> {
                scene.manager.cancelAuction(scene.server, scene.start(seller, diamond, 10, 1));
                scene.assertTold(alice, "broadcast.title", "broadcast.item", "item.minecraft.netherite_ingot",
                        "broadcast.price", "item.minecraft.diamond", "broadcast.place", "broadcast.time",
                        "broadcast.hint");
                scene.manager.cancelAuction(scene.server, scene.start(seller, diamond, new AuctionTerms(10, 1, 50, 0)));
                scene.assertTold(alice, "broadcast.price", "broadcast.buyout", "broadcast.place");
            });
            withConfig(Config.BROADCAST_AUCTION_START, false, () -> {
                scene.manager.cancelAuction(scene.server, scene.start(seller, diamond, 10, 1));
                helper.assertFalse(scene.told(alice).contains("broadcast.title"), "the announcement is switched off");
            });
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void everybodyHearsAboutTheSale(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            ServerPlayer bob = scene.joinWithDiamonds("bob", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);
            scene.bid(bob, auction, 11);
            scene.assertTold(alice, "message.notify.outbid");

            scene.manager.endAuction(scene.server, auction);
            scene.assertTold(bob, "endmsg.won_title", "endmsg.item", "endmsg.final_price", "endmsg.claim_hint");
            scene.assertTold(seller, "endmsg.sold_title", "endmsg.item", "endmsg.final_price", "endmsg.winner");
            scene.assertTold(alice, "endmsg.ended_title", "endmsg.item", "endmsg.outbid_line", "endmsg.refunded");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void everybodyHearsWhyNothingWasSold(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack diamond = new ItemStack(Items.DIAMOND);
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            scene.manager.endAuction(scene.server, scene.start(seller, diamond, 10, 1));
            scene.assertTold(seller, "endmsg.no_bids_title", "endmsg.no_bids_line");

            Auction auction = scene.start(seller, diamond, new AuctionTerms(10, 1, 0, 30));
            scene.bid(alice, auction, 10);
            scene.manager.endAuction(scene.server, auction);
            scene.assertTold(seller, "endmsg.reserve_not_met_title", "endmsg.reserve_not_met_line");
            scene.assertTold(alice, "endmsg.reserve_not_met_title", "endmsg.cancelled_line");
        }
        helper.succeed();
    }

    /** Every bid result a player can run into has a message of its own. */
    @GameTest(template = EMPTY)
    public static void bidResultsAreTranslated(GameTestHelper helper) {
        TestPlayers.assertTranslated(helper, Arrays.stream(BidResult.values()).map(BidResult::translationKey).toList());
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void auctionsEarnAdvancements(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            ServerPlayer bob = scene.joinWithDiamonds("bob", 2000);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            helper.assertTrue(scene.hasAdvancement(seller, "auctioneer_debut"), "started an auction");
            helper.assertFalse(scene.hasAdvancement(alice, "going_once"), "has not bid yet");
            scene.bid(alice, auction, 10);
            helper.assertTrue(scene.hasAdvancement(alice, "going_once"), "placed a bid");
            helper.assertFalse(scene.hasAdvancement(alice, "sniped"), "not outbid yet");
            scene.bid(bob, auction, 255);
            helper.assertTrue(scene.hasAdvancement(alice, "sniped"), "was outbid");

            scene.manager.endAuction(scene.server, auction);
            helper.assertTrue(scene.hasAdvancement(seller, "sold"), "sold something");
            helper.assertFalse(scene.hasAdvancement(seller, "cha_ching"), "sold for less than 256");
            helper.assertTrue(scene.hasAdvancement(bob, "winner_winner"), "won an auction");
            helper.assertFalse(scene.hasAdvancement(bob, "big_spender"), "won for less than 1024");
            helper.assertFalse(scene.hasAdvancement(alice, "winner_winner"), "lost the auction");
            scene.manager.cancelAuction(scene.server, auction);

            scene.displayUniqueItem();
            Auction expensive = scene.start(seller, new ItemStack(Items.DIAMOND), 1024, 1);
            helper.assertValueEqual(scene.bid(bob, expensive, 1024), BidResult.SUCCESS, "expensive bid");
            scene.manager.endAuction(scene.server, expensive);
            helper.assertTrue(scene.hasAdvancement(seller, "cha_ching"), "sold for more than 256");
            helper.assertTrue(scene.hasAdvancement(bob, "big_spender"), "won for 1024");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Sale history and market prices
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void averagePriceOfRecentSales(GameTestHelper helper) {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        ItemStack diamond = new ItemStack(Items.DIAMOND);
        SaleHistory history = new SaleHistory();
        history.add(new SaleRecord(sword, 1000, diamond, 0)); // the 11th sale back is too old to count
        for (int price = 1; price <= 10; price++) {
            history.add(new SaleRecord(sword, 500, new ItemStack(Items.EMERALD), 0)); // other currency
            history.add(new SaleRecord(sword, price, diamond, 0));
        }
        MarketPrice price = history.priceOf(sword).orElseThrow();
        helper.assertValueEqual(price.average(), 5.5, "average price");
        helper.assertValueEqual(price.latest(), 10.0, "latest price");
        helper.assertValueEqual(price.sales(), 10, "sales in the average");
        helper.assertTrue(price.payment().is(Items.DIAMOND), "the latest sale decides the currency");

        ItemStack renamed = sword.copy();
        renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Excalibur"));
        helper.assertTrue(history.priceOf(renamed).isEmpty(), "other components have a price of their own");

        ItemStack stone = new ItemStack(Items.COBBLESTONE, 64);
        history.add(new SaleRecord(stone, 32, diamond, 0));
        helper.assertValueEqual(history.priceOf(stone).orElseThrow().average(), 0.5, "price of one item of a stack");
        helper.assertTrue(history.mostTraded(1).getFirst().item().is(Items.IRON_SWORD), "the sword sold most often");
        helper.assertValueEqual(history.mostTraded(5).size(), 2, "traded items");

        for (int i = 0; i < SaleHistory.MAX_RECORDS; i++)
            history.add(new SaleRecord(stone, 32, diamond, 0));
        helper.assertTrue(history.priceOf(sword).isEmpty(), "the oldest sales must be forgotten");

        helper.assertValueEqual(MarketPrice.format(5.5), "5.5", "formatted fraction");
        helper.assertValueEqual(MarketPrice.format(100), "100", "formatted whole number");
        helper.assertValueEqual(MarketPrice.format(1 / 3.0), "0.33", "formatted repeating fraction");
        helper.succeed();
    }

    /** Also covers "end early" on a sold auction whose package still waits for a station. */
    @GameTest(template = EMPTY)
    public static void onlySettlementsAreRecordedAndOnlyOnce(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack diamond = new ItemStack(Items.DIAMOND);
            ItemStack prize = scene.displayUniqueItem();
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);

            Auction unsold = scene.start(seller, diamond, new AuctionTerms(10, 1, 0, 30));
            scene.bid(alice, unsold, 10);
            scene.manager.endAuction(scene.server, unsold);
            helper.assertTrue(scene.manager.getSaleHistory().priceOf(prize).isEmpty(), "an unsold item has no price");

            Auction sold = scene.start(seller, diamond, 10, 1);
            scene.bid(alice, sold, 12);
            scene.manager.endAuction(scene.server, sold);
            helper.assertValueEqual(sold.state, AuctionState.SOLD, "state while the package is held");
            scene.manager.endAuction(scene.server, sold);
            helper.assertValueEqual(countItem(alice, ModItems.AUCTION_TICKET.get().getDefaultInstance()), 1,
                    "tickets after ending twice");
            helper.assertValueEqual(diamonds(seller), 12, "diamonds paid to the seller");
            helper.assertValueEqual(scene.manager.getSaleHistory().priceOf(prize).orElseThrow().sales(), 1,
                    "recorded sales");
            helper.assertValueEqual(scene.reloadManager().getSaleHistory().priceOf(prize).orElseThrow().average(),
                    12.0, "average price read from the save");

            helper.setBlock(CASE, Blocks.AIR);
            helper.assertValueEqual(countItem(alice, ModItems.AUCTION_PACKAGE.get().getDefaultInstance()), 1,
                    "packages after ending twice");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void displayLinksShowMarketPrices(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            helper.assertTrue(DisplaySource.getAll(scene.level, helper.absolutePos(CASE)).containsAll(List.of(
                    ModDisplaySources.AUCTION_STATUS.get(), ModDisplaySources.MARKET_PRICE.get(),
                    ModDisplaySources.MARKET_BOARD.get())), "the case must offer all three display sources");
            helper.setBlock(LINK, AllBlocks.DISPLAY_LINK.get().defaultBlockState()
                    .setValue(DisplayLinkBlock.FACING, Direction.UP));
            DisplayLinkBlockEntity link = helper.getBlockEntity(LINK);
            DisplayLinkContext context = new DisplayLinkContext(scene.level, link);
            DisplayTargetStats board = new DisplayTargetStats(8, 40, null);
            DisplayTargetStats singleRow = new DisplayTargetStats(1, 40, null);
            DisplaySource source = ModDisplaySources.MARKET_PRICE.get();

            ItemStack prize = scene.displayUniqueItem();
            helper.assertValueEqual(keyOf(source.provideText(context, singleRow).getFirst()), "no_sales",
                    "line for an item that never sold");

            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 12);
            scene.manager.endAuction(scene.server, auction);
            helper.assertValueEqual(keyOf(source.provideText(context, board).getFirst()), "no_item",
                    "line for an empty case");

            scene.displayCase().getInventory().setStackInSlot(0, prize);
            List<MutableComponent> lines = source.provideText(context, board);
            helper.assertValueEqual(lines.size(), 4, "lines on a large board");
            helper.assertValueEqual(lines.getFirst().getString(), prize.getHoverName().getString(), "first line");
            helper.assertValueEqual(keyOf(lines.get(1)), "average", "second line");
            helper.assertValueEqual(keyOf(source.provideText(context, singleRow).getFirst()), "average",
                    "the only line on a single row");

            List<MutableComponent> table = ModDisplaySources.MARKET_BOARD.get().provideText(context, singleRow);
            helper.assertValueEqual(table.size(), 1, "rows of a table with room for one");
            helper.assertValueEqual(keyOf(table.getFirst()), "entry", "table row");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void displayLinksShowTheRunningAuction(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            helper.setBlock(LINK, AllBlocks.DISPLAY_LINK.get().defaultBlockState()
                    .setValue(DisplayLinkBlock.FACING, Direction.UP));
            DisplayLinkBlockEntity link = helper.getBlockEntity(LINK);
            DisplayLinkContext context = new DisplayLinkContext(scene.level, link);
            DisplaySource source = ModDisplaySources.AUCTION_STATUS.get();
            DisplayTargetStats board = new DisplayTargetStats(8, 40, null);

            assertLines(helper, source.provideText(context, board), "netherite_ingot", "not_started");
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), new AuctionTerms(10, 1, 50, 30));
            assertLines(helper, source.provideText(context, board),
                    "netherite_ingot", "start", "no_bids", "time", "buyout", "reserve_not_met");
            scene.bid(alice, auction, 10);
            assertLines(helper, source.provideText(context, board),
                    "netherite_ingot", "bid", "bidder", "time", "buyout", "reserve_not_met");
            scene.bid(alice, auction, 30);
            assertLines(helper, source.provideText(context, board),
                    "netherite_ingot", "bid", "bidder", "time", "buyout", "reserve_met");
            assertLines(helper, source.provideText(context, new DisplayTargetStats(2, 40, null)),
                    "netherite_ingot", "bid");

            scene.manager.endAuction(scene.server, auction);
            assertLines(helper, source.provideText(context, board), "no_auction");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Offline players and persistence
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void offlineRefundWaitsForLogin(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            ServerPlayer bob = scene.joinWithDiamonds("bob", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);

            scene.leave(alice);
            scene.bid(bob, auction, 20);
            AuctionManager restarted = scene.reloadManager();

            ServerPlayer back = scene.rejoin(alice);
            helper.assertValueEqual(diamonds(back), 64, "diamonds after logging back in");
            // The same debt must also have been in the save file. Collecting it from the reloaded
            // copy on top is only a way to look inside: the live manager has already paid out.
            restarted.deliverPending(back);
            helper.assertValueEqual(diamonds(back), 74, "diamonds including the claim read from the save");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void offlineSellerIsPaidOnLogin(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);

            scene.leave(seller);
            scene.manager.endAuction(scene.server, auction);
            helper.assertValueEqual(diamonds(scene.rejoin(seller)), 10, "diamonds paid to the returning seller");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void runningAuctionSurvivesARestart(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 3);
            scene.bid(alice, auction, 10);
            scene.bid(alice, auction, 15);

            AuctionManager restarted = scene.reloadManager();
            Auction loaded = restarted.getAuction(auction.auctionId);
            helper.assertTrue(loaded != null, "the auction must be in the save");
            helper.assertValueEqual(loaded.state, AuctionState.ACTIVE, "loaded state");
            helper.assertValueEqual(loaded.getCurrentBid(), 15L, "loaded bid");
            helper.assertValueEqual(loaded.nextMinBid(), 18L, "loaded next minimum bid");
            helper.assertValueEqual(loaded.endGameTime, auction.endGameTime, "loaded end time");
            helper.assertTrue(ItemStack.matches(loaded.paymentItem, auction.paymentItem), "loaded payment item");
            restarted.cancelAuction(scene.server, loaded);
            helper.assertValueEqual(diamonds(alice), 64, "diamonds including both parts of the loaded escrow");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Vaults
    // ------------------------------------------------------------------------

    /** Vault bids leave from, return to and settle into vaults without touching inventories. */
    @GameTest(template = EMPTY)
    public static void vaultBidRoundTrip(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack diamond = new ItemStack(Items.DIAMOND);
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.join("alice");
            ServerPlayer bob = scene.joinWithDiamonds("bob", 64);
            IItemHandler vault = scene.placeVault(new ItemStack(Items.DIAMOND, 64));
            scene.giveCard(alice);

            Auction auction = scene.start(seller, scene.displayCase(), diamond, new AuctionTerms(10, 1, 0, 0),
                    Optional.of(scene.vaultPos()));
            helper.assertValueEqual(scene.manager.tryPlaceBid(alice, auction, 10, PaymentSourceType.VAULT_CARD),
                    BidResult.SUCCESS, "vault bid");
            helper.assertValueEqual(count(vault, diamond), 54, "diamonds in the vault after the bid");

            scene.bid(bob, auction, 20);
            helper.assertValueEqual(count(vault, diamond), 64, "diamonds in the vault after being outbid");
            helper.assertValueEqual(diamonds(alice), 0, "diamonds refunded past the vault");

            scene.manager.endAuction(scene.server, auction);
            helper.assertValueEqual(count(vault, diamond), 84, "diamonds in the receiving vault");
            helper.assertValueEqual(diamonds(seller), 0, "diamonds paid past the vault");
            helper.assertFalse(scene.told(seller).stream().anyMatch(key -> key.contains("payout")),
                    "nothing to explain when the vault got everything");
        }
        helper.succeed();
    }

    /** A vault that cannot pay is an answer of its own, not "too few items". */
    @GameTest(template = EMPTY)
    public static void vaultBidsExplainWhatIsWrong(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            helper.assertValueEqual(vaultBid(scene, alice, auction), BidResult.NO_CARD, "bid without a card");
            scene.giveCard(alice);
            helper.assertValueEqual(vaultBid(scene, alice, auction), BidResult.VAULT_BROKEN, "bid without a vault");

            ServerPlayer bob = scene.join("bob");
            bob.getInventory().add(scene.cardOf(bob, UNLOADED));
            helper.assertValueEqual(vaultBid(scene, bob, auction), BidResult.VAULT_OFFLINE, "bid on an unloaded vault");

            scene.placeVault(new ItemStack(Items.DIAMOND, 9));
            helper.assertValueEqual(vaultBid(scene, alice, auction), BidResult.INSUFFICIENT_FUNDS,
                    "bid beyond the vault");
            helper.assertValueEqual(diamonds(alice), 64, "diamonds taken from the inventory instead");
        }
        helper.succeed();
    }

    /** Regression: only the first card was ever asked, so a poor vault hid a rich one behind it. */
    @GameTest(template = EMPTY)
    public static void vaultsPayTogether(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack diamond = new ItemStack(Items.DIAMOND);
            BlockPos richPos = new BlockPos(1, 1, 3);
            IItemHandler poor = scene.placeVault(diamond.copyWithCount(5));
            IItemHandler rich = scene.placeVault(richPos, diamond.copyWithCount(40));
            ServerPlayer alice = scene.join("alice");
            ServerPlayer bob = scene.joinWithDiamonds("bob", 64);
            Auction auction = scene.start(scene.join("seller"), diamond, 10, 1);

            scene.giveCard(alice);
            alice.getInventory().add(scene.cardOf(bob, helper.absolutePos(richPos)));
            helper.assertValueEqual(vaultBid(scene, alice, auction), BidResult.INSUFFICIENT_FUNDS,
                    "bid with somebody else's card");
            alice.getInventory().add(scene.cardOf(alice, UNLOADED));
            helper.assertValueEqual(vaultBid(scene, alice, auction), BidResult.VAULT_OFFLINE,
                    "the money may be in the unloaded vault");

            alice.setItemInHand(InteractionHand.OFF_HAND, scene.cardOf(alice, helper.absolutePos(richPos)));
            helper.assertValueEqual(vaultBid(scene, alice, auction, 46), BidResult.VAULT_OFFLINE, "bid beyond both");
            helper.assertValueEqual(count(poor, diamond), 5, "diamonds in the first vault after the refusal");
            helper.assertValueEqual(count(rich, diamond), 40, "diamonds in the last vault after the refusal");

            helper.assertValueEqual(vaultBid(scene, alice, auction, 42), BidResult.SUCCESS, "bid only both can pay");
            helper.assertValueEqual(count(poor, diamond), 0, "diamonds left in the first vault");
            helper.assertValueEqual(count(rich, diamond), 3, "diamonds left in the last vault");

            scene.bid(bob, auction, 50);
            helper.assertValueEqual(count(poor, diamond), 5, "diamonds back in the first vault");
            helper.assertValueEqual(count(rich, diamond), 40, "diamonds back in the last vault");
            helper.assertValueEqual(diamonds(alice), 0, "diamonds refunded past the vaults");
        }
        helper.succeed();
    }

    /** Two cards of one vault see the same diamonds twice, but can only spend them once. */
    @GameTest(template = EMPTY)
    public static void twoCardsDoNotDoubleTheVault(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack diamond = new ItemStack(Items.DIAMOND);
            ServerPlayer alice = scene.join("alice");
            IItemHandler vault = scene.placeVault(diamond.copyWithCount(12));
            scene.giveCard(alice);
            alice.setItemInHand(InteractionHand.OFF_HAND, scene.cardOf(alice, helper.absolutePos(VAULT)));
            Auction auction = scene.start(scene.join("seller"), diamond, 10, 1);
            helper.assertValueEqual(vaultBid(scene, alice, auction, 20), BidResult.INSUFFICIENT_FUNDS,
                    "bid beyond the vault");
            helper.assertValueEqual(count(vault, diamond), 12, "diamonds in the vault after the refusal");
            helper.assertValueEqual(diamonds(alice), 0, "diamonds that left the vault");
            helper.assertValueEqual(auction.getCurrentBid(), 0L, "current bid");

            helper.assertValueEqual(vaultBid(scene, alice, auction), BidResult.SUCCESS, "bid within the vault");
            helper.assertValueEqual(count(vault, diamond), 2, "diamonds left in the vault");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void everyPartReturnsToItsSource(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack diamond = new ItemStack(Items.DIAMOND);
            ServerPlayer alice = scene.joinWithDiamonds("alice", 20);
            ServerPlayer bob = scene.joinWithDiamonds("bob", 64);
            IItemHandler vault = scene.placeVault(diamond.copyWithCount(12));
            scene.giveCard(alice);
            Auction auction = scene.start(scene.join("seller"), diamond, 10, 1);
            helper.assertValueEqual(vaultBid(scene, alice, auction), BidResult.SUCCESS, "vault bid");
            helper.assertValueEqual(scene.bid(alice, auction, 25), BidResult.SUCCESS, "raise from the inventory");
            helper.assertValueEqual(count(vault, diamond), 2, "diamonds left in the vault");
            helper.assertValueEqual(diamonds(alice), 5, "diamonds left in the inventory");

            scene.bid(bob, auction, 30);
            helper.assertValueEqual(count(vault, diamond), 12, "diamonds back in the vault");
            helper.assertValueEqual(diamonds(alice), 20, "diamonds back in the inventory");
        }
        helper.succeed();
    }

    /** Offline bidders read it on their return, and once for all the raises paid from the same vault. */
    @GameTest(template = EMPTY)
    public static void bidderLearnsWhyTheVaultWasSkipped(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.join("alice");
            ServerPlayer bob = scene.joinWithDiamonds("bob", 64);
            scene.placeVault(new ItemStack(Items.DIAMOND, 15));
            scene.giveCard(alice);
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            helper.assertValueEqual(vaultBid(scene, alice, auction), BidResult.SUCCESS, "vault bid");
            helper.assertValueEqual(vaultBid(scene, alice, auction, 15), BidResult.SUCCESS, "raise from the vault");

            scene.leave(alice);
            helper.setBlock(VAULT, Blocks.AIR);
            scene.bid(bob, auction, 20);
            ServerPlayer back = scene.rejoin(alice);
            helper.assertValueEqual(diamonds(back), 15, "refund without the vault");
            List<String> told = scene.told(back);
            helper.assertTrue(told.contains("message.notify.pending_delivered"), "the refund must be announced");
            helper.assertValueEqual(Collections.frequency(told, "message.notify.refund_vault_missing"), 1,
                    "explanations");
        }
        helper.succeed();
    }

    /** Money must never vanish with the vault it was meant for. */
    @GameTest(template = EMPTY)
    public static void lostVaultsPayIntoTheInventory(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.join("alice");
            ServerPlayer bob = scene.joinWithDiamonds("bob", 64);
            scene.placeVault(new ItemStack(Items.DIAMOND, 10));
            scene.giveCard(alice);
            Auction auction = scene.start(seller, scene.displayCase(), new ItemStack(Items.DIAMOND),
                    new AuctionTerms(10, 1, 0, 0), Optional.of(scene.vaultPos()));
            helper.assertValueEqual(vaultBid(scene, alice, auction), BidResult.SUCCESS, "vault bid");

            helper.setBlock(VAULT, Blocks.AIR);
            scene.bid(bob, auction, 20);
            helper.assertValueEqual(diamonds(alice), 10, "refund without the vault");
            scene.assertTold(alice, "message.notify.outbid", "message.notify.refund_vault_missing");
            scene.manager.endAuction(scene.server, auction);
            helper.assertValueEqual(diamonds(seller), 20, "payment without the receiving vault");
            scene.assertTold(seller, "message.notify.payout_vault_missing");
        }
        helper.succeed();
    }

    /** Regression: money that could not reach the chosen vault turned up in the inventory without a word. */
    @GameTest(template = EMPTY)
    public static void sellerLearnsWhyTheVaultWasSkipped(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            GlobalPos unloaded = GlobalPos.of(scene.level.dimension(), UNLOADED);
            scene.manager.endAuction(scene.server, sellFor(scene, seller, alice, 10, unloaded));
            helper.assertValueEqual(diamonds(seller), 10, "payment without a loaded vault");
            scene.assertTold(seller, "message.notify.payout_vault_unloaded");

            IItemHandler vault = scene.placeVault(ItemStack.EMPTY);
            ItemStack dirt = new ItemStack(Items.DIRT, 64);
            while (ItemHandlerHelper.insertItemStacked(vault, dirt.copy(), false).isEmpty())
                continue;
            scene.manager.endAuction(scene.server, sellFor(scene, seller, alice, 10, scene.vaultPos()));
            helper.assertValueEqual(diamonds(seller), 20, "payment beside a full vault");
            scene.assertTold(seller, "message.notify.payout_vault_full");

            // The usual case: without its owner nobody keeps the base loaded.
            Auction offline = sellFor(scene, seller, alice, 10, unloaded);
            scene.leave(seller);
            scene.manager.endAuction(scene.server, offline);
            AuctionManager restarted = scene.reloadManager();
            ServerPlayer back = scene.rejoin(seller);
            helper.assertValueEqual(diamonds(back), 30, "payment on return");
            scene.assertTold(back, "message.notify.pending_delivered", "message.notify.payout_vault_unloaded");
            restarted.deliverPending(back);
            scene.assertTold(back, "message.notify.pending_delivered", "message.notify.payout_vault_unloaded");

            scene.leave(back);
            helper.assertFalse(scene.told(scene.rejoin(back)).contains("message.notify.payout_vault_unloaded"),
                    "once is enough");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------

    /** An auction with one bid, whose proceeds are meant for {@code vault}. */
    private static Auction sellFor(Scene scene, ServerPlayer seller, ServerPlayer bidder, long price, GlobalPos vault) {
        scene.displayCase().getInventory().setStackInSlot(0, new ItemStack(Items.NETHERITE_INGOT));
        Auction auction = scene.start(seller, scene.displayCase(), new ItemStack(Items.DIAMOND),
                new AuctionTerms(price, 1, 0, 0), Optional.of(vault));
        scene.helper.assertValueEqual(scene.bid(bidder, auction, price), BidResult.SUCCESS, "bid");
        return auction;
    }

    private static BidResult vaultBid(Scene scene, ServerPlayer bidder, Auction auction) {
        return vaultBid(scene, bidder, auction, 10);
    }

    private static BidResult vaultBid(Scene scene, ServerPlayer bidder, Auction auction, long amount) {
        return scene.manager.tryPlaceBid(bidder, auction, amount, PaymentSourceType.VAULT_CARD);
    }

    /** Compares the last parts of the translation keys and checks that they are translated. */
    private static void assertLines(GameTestHelper helper, List<MutableComponent> lines, String... keys) {
        helper.assertValueEqual(lines.stream().map(TestPlayers::keyOf).toList(), List.of(keys), "lines on the board");
        for (MutableComponent line : lines)
            TestPlayers.assertTranslated(helper, TestPlayers.keysOf(line));
    }

    private static int diamondsInShulkers(ServerPlayer player) {
        int total = 0;
        for (ItemStack box : player.getInventory().items)
            for (ItemStack inside : box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
                    .nonEmptyItems())
                if (inside.is(Items.DIAMOND))
                    total += inside.getCount() * box.getCount();
        return total;
    }
}
