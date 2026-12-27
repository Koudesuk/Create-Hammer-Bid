package com.koudesuk.createhammerbid.gametest;

import static com.koudesuk.createhammerbid.gametest.Scene.CASE;
import static com.koudesuk.createhammerbid.gametest.Scene.STATION;
import static com.koudesuk.createhammerbid.gametest.Scene.VAULT;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.EMPTY;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.count;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.countItem;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.diamonds;

import java.util.List;

import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.auction.AuctionTerms;
import com.koudesuk.createhammerbid.auction.ReserveStatus;
import com.koudesuk.createhammerbid.auction.payment.PaymentSourceType;
import com.koudesuk.createhammerbid.blockentity.AuctionPackingStationBE;
import com.koudesuk.createhammerbid.item.AuctioneerLedgerItem;
import com.koudesuk.createhammerbid.item.data.PaddleData;
import com.koudesuk.createhammerbid.menu.AuctioneerControlMenu;
import com.koudesuk.createhammerbid.menu.BidMenu;
import com.koudesuk.createhammerbid.network.AuctionActionPayload;
import com.koudesuk.createhammerbid.network.AuctionInfoPayload;
import com.koudesuk.createhammerbid.network.PlaceBidPayload;
import com.koudesuk.createhammerbid.network.SubmitAuctionConfigPayload;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Auctioneer Ledger and Bidder Paddle screens, seen from the server: their menus and the
 * packets behind their buttons. Packets take the real way in, so a modified client gets no further
 * than these tests do.
 */
@GameTestHolder(CreateHammerBid.MODID)
@PrefixGameTestTemplate(false)
public final class MenuGameTests {
    /** Ledger menu slots: 27 inventory slots, the hotbar, then the payment item. */
    private static final int FIRST_HOTBAR_SLOT = 27;
    private static final int PAYMENT_SLOT = 36;

    private static final AuctionTerms TERMS = new AuctionTerms(10, 2, 50, 30);

    private MenuGameTests() {}

    // ------------------------------------------------------------------------
    // Ledger: starting an auction
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void ledgerScreenStartsAnAuction(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            scene.own(seller);
            AuctioneerControlMenu menu = openLedger(scene, seller);
            helper.assertFalse(menu.isLocked(), "nothing runs yet");
            helper.assertFalse(infos(scene, seller).getLast().present(), "the screen must learn that nothing runs");
            choosePayment(menu, seller, new ItemStack(Items.DIAMOND, 5));
            scene.told(seller);

            submit(scene, seller, TERMS, 1200);
            Auction auction = scene.manager.getAuction(scene.displayCase().getAuctionId());
            helper.assertTrue(auction != null, "the auction must run");
            helper.assertValueEqual(auction.terms, TERMS, "terms");
            helper.assertValueEqual(auction.sellerUuid, seller.getUUID(), "seller");
            helper.assertValueEqual(auction.endGameTime - auction.startGameTime, 1200L, "duration");
            helper.assertTrue(ItemStack.matches(auction.paymentItem, new ItemStack(Items.DIAMOND)), "payment item");
            helper.assertTrue(auction.displayItem.is(Items.NETHERITE_INGOT), "auctioned item");
            helper.assertTrue(menu.isLocked(), "the screen must lock its inputs");
            AuctionInfoPayload info = infos(scene, seller).getLast();
            helper.assertTrue(info.isActive(), "the screen must switch to the running auction");
            helper.assertValueEqual(info.terms(), TERMS, "terms on the seller's screen");
            scene.assertTold(seller, "message.config.started");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void ledgerScreenExplainsWhatIsMissing(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            AuctionPackingStationBE station = scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            scene.own(seller);
            AuctioneerControlMenu menu = openLedger(scene, seller);

            assertRefused(scene, seller, TERMS, "message.config.no_payment_item");
            choosePayment(menu, seller, new ItemStack(Items.DIAMOND));
            assertRefused(scene, seller, new AuctionTerms(10, 1, 9, 0), "message.config.buyout_too_low");
            assertRefused(scene, seller, new AuctionTerms(10, 1, 20, 30), "message.config.buyout_too_low");

            ItemStack ledger = seller.getMainHandItem();
            seller.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            assertRefused(scene, seller, TERMS, "message.config.no_ledger");
            seller.setItemInHand(InteractionHand.MAIN_HAND, ledger);

            station.tryEnqueue(ModItems.AUCTION_PACKAGE.get().getDefaultInstance());
            TestPlayers.withConfig(Config.PACKING_STATION_CAPACITY, 1,
                    () -> assertRefused(scene, seller, TERMS, "message.config.station_locked"));
            helper.setBlock(STATION, Blocks.AIR);
            assertRefused(scene, seller, TERMS, "message.config.no_station");
            scene.displayCase().clearDisplaySlot();
            assertRefused(scene, seller, TERMS, "message.config.no_item");
        }
        helper.succeed();
    }

    /** The vault is only used if the seller asks for it, even when the ledger has one. */
    @GameTest(template = EMPTY)
    public static void sellerChoosesWhereTheMoneyGoes(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack diamond = new ItemStack(Items.DIAMOND);
            scene.placeStation();
            var vault = scene.placeVault(ItemStack.EMPTY);
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            ItemStack ledger = new ItemStack(ModItems.AUCTIONEER_LEDGER.get());
            for (boolean payToVault : new boolean[] {true, false}) {
                scene.displayCase().getInventory().setStackInSlot(0, new ItemStack(Items.NETHERITE_INGOT));
                scene.own(seller);
                scene.click(seller, ledger, CASE);
                choosePayment((AuctioneerControlMenu) seller.containerMenu, seller, diamond);
                if (payToVault) {
                    scene.told(seller);
                    submit(scene, seller, TERMS, 1200, true);
                    scene.assertDenied(seller, "message.config.no_receiving_vault");
                    helper.assertFalse(scene.displayCase().isDisplayLocked(), "no auction without the vault");
                    scene.sneakClick(seller, ledger, VAULT);
                }
                submit(scene, seller, TERMS, 1200, payToVault);
                scene.bid(alice, scene.manager.getAuction(scene.displayCase().getAuctionId()), 30);
                act(scene, seller, AuctionActionPayload.END_EARLY);
                helper.assertValueEqual(count(vault, diamond), 30, "diamonds in the vault");
                helper.assertValueEqual(diamonds(seller), payToVault ? 0 : 30, "diamonds of the seller");
            }
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void onlyOneAuctionRunsPerCase(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            scene.own(seller);
            choosePayment(openLedger(scene, seller), seller, new ItemStack(Items.DIAMOND));
            submit(scene, seller, TERMS, 1200);
            Auction first = scene.manager.getAuction(scene.displayCase().getAuctionId());
            scene.told(seller);
            submit(scene, seller, TERMS, 1200);
            scene.assertDenied(seller, "message.config.already_active");
            helper.assertValueEqual(scene.displayCase().getAuctionId(), first.auctionId, "running auction");
        }
        helper.succeed();
    }

    /** Regression: an open screen could sell the item of somebody else's case after merging into it. */
    @GameTest(template = EMPTY)
    public static void mergedCasesProtectTheirOwner(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer owner = scene.join("owner");
            ServerPlayer seller = scene.join("seller");
            scene.own(owner);
            BlockPos sellersCase = new BlockPos(2, 1, 1);
            DisplayCaseGameTests.placeCase(scene, sellersCase, Items.GOLD_INGOT)
                    .setOwner(seller.getUUID(), "seller");
            helper.setBlock(new BlockPos(3, 1, 1), ModBlocks.AUCTION_PACKING_STATION.get());
            choosePayment(openLedger(scene, seller, sellersCase), seller, new ItemStack(Items.DIAMOND));

            DisplayCaseGameTests.placeCube(helper, CASE, 2);
            scene.tickCase();
            helper.assertTrue(scene.displayCase(sellersCase).getControllerBE() == scene.displayCase(),
                    "the seller's case must be part of the owner's");
            scene.told(seller);
            scene.send(seller, SubmitAuctionConfigPayload.STREAM_CODEC,
                    new SubmitAuctionConfigPayload(helper.absolutePos(sellersCase), TERMS, 1200, false));
            scene.assertDenied(seller, "message.case_owned_by");
            helper.assertFalse(scene.displayCase().isDisplayLocked(), "nobody may sell the owner's item");
            helper.assertTrue(scene.displayCase().mayEditDisplay(owner.getUUID()), "the owner keeps the item");
        }
        helper.succeed();
    }

    /** The screen limits its inputs, but only the server's limits count. */
    @GameTest(template = EMPTY)
    public static void submittedValuesAreClamped(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            scene.own(seller);
            for (long duration : new long[] {-1, Long.MAX_VALUE}) {
                choosePayment(openLedger(scene, seller), seller, new ItemStack(Items.DIAMOND));
                submit(scene, seller, new AuctionTerms(-7, 0, -1, -1), duration);
                Auction auction = scene.manager.getAuction(scene.displayCase().getAuctionId());
                helper.assertTrue(auction != null, "the auction must run");
                helper.assertValueEqual(auction.terms, new AuctionTerms(1, 1, 0, 0), "terms");
                helper.assertValueEqual(auction.endGameTime - auction.startGameTime,
                        duration < 0 ? AuctionManager.MIN_DURATION_TICKS : AuctionManager.MAX_DURATION_TICKS,
                        "duration");
                scene.manager.cancelAuction(scene.server, auction);
            }
        }
        helper.succeed();
    }

    /** Packets only count while the right screen for the right case is open. */
    @GameTest(template = EMPTY)
    public static void packetsNeedTheirScreen(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            scene.own(seller);
            submit(scene, seller, TERMS, 1200);
            helper.assertFalse(scene.displayCase().isDisplayLocked(), "no screen is open");

            choosePayment(openLedger(scene, seller), seller, new ItemStack(Items.DIAMOND));
            scene.send(seller, SubmitAuctionConfigPayload.STREAM_CODEC,
                    new SubmitAuctionConfigPayload(helper.absolutePos(STATION), TERMS, 1200, false));
            helper.assertFalse(scene.displayCase().isDisplayLocked(), "the screen belongs to another block");
            seller.closeContainer();

            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), TERMS);
            alice.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.BIDDER_PADDLE.get()));
            placeBid(scene, alice, 10, PaymentSourceType.PLAYER_INVENTORY);
            helper.assertValueEqual(auction.getCurrentBid(), 0L, "bid without the bid screen");
            act(scene, seller, AuctionActionPayload.CANCEL);
            helper.assertTrue(scene.manager.getAuction(auction.auctionId) != null, "cancelling without the screen");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Ledger: the payment slot
    // ------------------------------------------------------------------------

    /** The payment slot only remembers an item; it never takes one from the player. */
    @GameTest(template = EMPTY)
    public static void paymentSlotOnlyCopiesItems(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ItemStack diamond = new ItemStack(Items.DIAMOND);
            ServerPlayer seller = scene.joinWithDiamonds("seller", 64);
            scene.own(seller);
            AuctioneerControlMenu menu = openLedger(scene, seller);

            menu.setCarried(new ItemStack(Items.EMERALD, 5));
            menu.clicked(PAYMENT_SLOT, 0, ClickType.PICKUP, seller);
            helper.assertTrue(ItemStack.matches(payment(menu), new ItemStack(Items.EMERALD)), "one emerald");
            helper.assertValueEqual(menu.getCarried().getCount(), 5, "emeralds on the cursor");
            menu.setCarried(ItemStack.EMPTY);
            menu.clicked(PAYMENT_SLOT, 0, ClickType.PICKUP, seller);
            helper.assertTrue(payment(menu).isEmpty(), "an empty cursor clears the slot");

            menu.clicked(FIRST_HOTBAR_SLOT, 0, ClickType.QUICK_MOVE, seller);
            helper.assertTrue(ItemStack.matches(payment(menu), diamond), "one diamond by shift-clicking");
            helper.assertValueEqual(diamonds(seller), 64, "diamonds of the player");

            submit(scene, seller, TERMS, 1200);
            menu.setCarried(new ItemStack(Items.DIRT));
            menu.clicked(PAYMENT_SLOT, 0, ClickType.PICKUP, seller);
            scene.assertDenied(seller, "message.config.already_active");
            helper.assertTrue(ItemStack.matches(payment(menu), diamond), "the item is fixed while the auction runs");
            menu.setCarried(ItemStack.EMPTY);

            seller.closeContainer();
            helper.assertTrue(ItemStack.matches(payment(openLedger(scene, seller)), diamond),
                    "a reopened screen must show the payment item");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Ledger: ending an auction
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void sellerCancelsFromTheScreen(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);

            openLedger(scene, seller);
            act(scene, seller, AuctionActionPayload.CANCEL);
            scene.assertTold(seller, "message.auction_cancelled");
            scene.assertItemReturned(auction);
            helper.assertValueEqual(diamonds(alice), 64, "diamonds refunded to the bidder");
            helper.assertTrue(seller.containerMenu == seller.inventoryMenu, "the screen must close");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void sellerEndsEarlyFromTheScreen(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            AuctionPackingStationBE station = scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);

            openLedger(scene, seller);
            act(scene, seller, AuctionActionPayload.END_EARLY);
            scene.assertTold(seller, "message.auction_ended_early", "endmsg.sold_title");
            helper.assertValueEqual(diamonds(seller), 10, "diamonds paid to the seller");
            helper.assertValueEqual(station.packageCount(), 1, "packages in the station");
            scene.assertGone(auction);
        }
        helper.succeed();
    }

    /** Regression: "Cancel" on a sold item claimed that the auction was cancelled and refunded. */
    @GameTest(template = EMPTY)
    public static void screenTellsSoldFromRunning(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);
            scene.manager.endAuction(scene.server, auction); // no station: the package is held

            openLedger(scene, seller);
            helper.assertFalse(infos(scene, seller).getLast().isActive(), "the screen must not offer it as running");
            act(scene, seller, AuctionActionPayload.END_EARLY);
            scene.assertDenied(seller, "message.bid.not_active");
            act(scene, seller, AuctionActionPayload.CANCEL);
            List<String> told = scene.told(seller);
            helper.assertTrue(told.contains("message.sale_closed"), "the seller must hear what really happened");
            helper.assertFalse(told.contains("message.auction_cancelled"), "nothing was cancelled");
            helper.assertValueEqual(countItem(alice, ModItems.AUCTION_PACKAGE.get().getDefaultInstance()), 1,
                    "packages of the winner");
            helper.assertValueEqual(diamonds(seller), 10, "diamonds the seller keeps");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void strangersCannotEndAnAuction(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer stranger = scene.join("stranger");
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            AuctioneerLedgerItem.openControlMenu(stranger, scene.displayCase(), auction);
            for (byte action : new byte[] {AuctionActionPayload.CANCEL, AuctionActionPayload.END_EARLY}) {
                act(scene, stranger, action);
                scene.assertDenied(stranger, "message.not_seller");
            }
            helper.assertTrue(scene.manager.getAuction(auction.auctionId) != null, "the auction must go on");
        }
        helper.succeed();
    }

    /** A bound ledger works from everywhere, so its screen only closes with the case itself. */
    @GameTest(template = EMPTY)
    public static void ledgerScreenIgnoresTheDistance(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            scene.own(seller);
            AuctioneerControlMenu menu = openLedger(scene, seller);
            scene.moveTo(seller, 500, 1, 500);
            helper.assertTrue(menu.stillValid(seller), "far away");
            helper.setBlock(CASE, Blocks.AIR);
            helper.assertFalse(menu.stillValid(seller), "the case is gone");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Paddle
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void bidScreenPlacesBids(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), TERMS);
            openPaddle(scene, alice);
            AuctionInfoPayload before = infos(scene, alice).getLast();
            helper.assertTrue(before.isActive(), "the screen must show the running auction");
            helper.assertValueEqual(before.nextMinBid(), 10L, "minimum bid on the screen");
            helper.assertValueEqual(before.terms().buyoutPrice(), 50L, "buyout price on the screen");
            helper.assertValueEqual(before.terms().reservePrice(), 0L, "the reserve price stays secret");
            helper.assertValueEqual(before.reserve(), ReserveStatus.NOT_MET, "reserve status on the screen");
            scene.told(alice);

            placeBid(scene, alice, 9, PaymentSourceType.PLAYER_INVENTORY);
            scene.assertDenied(alice, "message.bid.too_low");
            placeBid(scene, alice, 65, PaymentSourceType.VAULT_CARD);
            scene.assertDenied(alice, "message.bid.no_card");
            placeBid(scene, alice, 30, PaymentSourceType.PLAYER_INVENTORY);
            AuctionInfoPayload after = infos(scene, alice).getLast();
            helper.assertFalse(scene.heardDeny(alice), "a good bid must not sound like a mistake");
            scene.assertTold(alice, "message.bid.success", "message.paddle.joined");
            helper.assertValueEqual(after.currentBid(), 30L, "current bid on the screen");
            helper.assertValueEqual(after.nextMinBid(), 32L, "next minimum bid on the screen");
            helper.assertValueEqual(after.reserve(), ReserveStatus.MET, "reserve status on the screen");
            helper.assertTrue(after.youAreHighest(), "the screen must say who leads");
            helper.assertValueEqual(diamonds(alice), 34, "diamonds after the bid");
            PaddleData paddle = alice.getMainHandItem().get(ModDataComponents.PADDLE_DATA.get());
            helper.assertValueEqual(paddle.activeAuction().orElseThrow(), auction.auctionId, "joined auction");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void bidScreenNeedsAPaddle(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            openPaddle(scene, alice);
            alice.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            placeBid(scene, alice, 10, PaymentSourceType.PLAYER_INVENTORY);
            scene.assertDenied(alice, "message.paddle.not_held");
            helper.assertValueEqual(auction.getCurrentBid(), 0L, "bid without a paddle");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void bidScreenPaysFromTheVault(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            var vault = scene.placeVault(new ItemStack(Items.DIAMOND, 64));
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            scene.giveCard(alice);
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            openPaddle(scene, alice);
            placeBid(scene, alice, 10, PaymentSourceType.VAULT_CARD);
            helper.assertValueEqual(auction.getCurrentBid(), 10L, "current bid");
            helper.assertValueEqual(count(vault, new ItemStack(Items.DIAMOND)), 54, "diamonds in the vault");
            helper.assertValueEqual(diamonds(alice), 64, "diamonds in the inventory");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void buyoutClosesTheBidScreen(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), TERMS);
            openPaddle(scene, alice);
            placeBid(scene, alice, 60, PaymentSourceType.PLAYER_INVENTORY);
            scene.assertTold(alice, "message.bid.success", "endmsg.won_title");
            helper.assertTrue(alice.containerMenu == alice.inventoryMenu, "the screen must close");
            helper.assertValueEqual(diamonds(alice), 14, "diamonds after paying the buyout price");
            scene.assertGone(auction);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void bidScreenClosesOutOfReach(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.join("alice");
            scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            BidMenu menu = openPaddle(scene, alice);
            helper.assertTrue(menu.stillValid(alice), "next to the case");
            scene.moveTo(alice, 1.5, 1, 11);
            helper.assertFalse(menu.stillValid(alice), "more than eight blocks away");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Live updates
    // ------------------------------------------------------------------------

    /** Everybody with the auction on screen sees each bid at once - and nobody else gets the packet. */
    @GameTest(template = EMPTY)
    public static void openScreensFollowTheAuction(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.join("alice");
            ServerPlayer bob = scene.joinWithDiamonds("bob", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), TERMS);
            openLedger(scene, seller);
            openPaddle(scene, alice);
            for (ServerPlayer player : List.of(seller, alice, bob))
                scene.told(player);

            scene.bid(bob, auction, 10);
            AuctionInfoPayload onLedger = infos(scene, seller).getLast();
            AuctionInfoPayload onPaddle = infos(scene, alice).getLast();
            helper.assertValueEqual(onLedger.currentBid(), 10L, "bid on the seller's screen");
            helper.assertValueEqual(onLedger.terms().reservePrice(), 30L, "reserve price on the seller's screen");
            helper.assertValueEqual(onPaddle.highestBidderName(), "bob", "highest bidder on the other screen");
            helper.assertFalse(onPaddle.youAreHighest(), "somebody else leads");
            helper.assertTrue(infos(scene, bob).isEmpty(), "players without the screen get no packet");

            scene.manager.cancelAuction(scene.server, auction);
            helper.assertFalse(infos(scene, alice).getLast().present(), "the screen must notice the end");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void auctionInfoSurvivesTheNetwork(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), TERMS);
            scene.bid(alice, auction, 30);
            AuctionInfoPayload sent = AuctionInfoPayload.of(auction, seller);
            AuctionInfoPayload received = scene.transmit(AuctionInfoPayload.STREAM_CODEC, sent);
            helper.assertValueEqual(received.pos(), helper.absolutePos(CASE), "position");
            helper.assertTrue(received.isActive(), "state");
            helper.assertTrue(ItemStack.matches(received.paymentItem(), sent.paymentItem()), "payment item");
            helper.assertValueEqual(received.terms(), TERMS, "terms");
            helper.assertValueEqual(received.reserve(), ReserveStatus.MET, "reserve status");
            helper.assertValueEqual(received.currentBid(), 30L, "current bid");
            helper.assertValueEqual(received.highestBidderName(), "alice", "highest bidder");
            helper.assertValueEqual(received.sellerName(), "seller", "seller");
            helper.assertValueEqual(received.endGameTime(), auction.endGameTime, "end time");
            helper.assertFalse(received.youAreHighest(), "the seller does not lead");

            AuctionInfoPayload removed = scene.transmit(AuctionInfoPayload.STREAM_CODEC,
                    AuctionInfoPayload.removed(BlockPos.ZERO));
            helper.assertFalse(removed.present(), "a finished auction");
            helper.assertTrue(removed.paymentItem().isEmpty(), "no payment item without an auction");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------

    /** Clicks the case with a ledger of the player's own. */
    private static AuctioneerControlMenu openLedger(Scene scene, ServerPlayer player) {
        return openLedger(scene, player, CASE);
    }

    private static AuctioneerControlMenu openLedger(Scene scene, ServerPlayer player, BlockPos pos) {
        scene.click(player, new ItemStack(ModItems.AUCTIONEER_LEDGER.get()), pos);
        scene.helper.assertTrue(player.containerMenu instanceof AuctioneerControlMenu, "the ledger must open its menu");
        return (AuctioneerControlMenu) player.containerMenu;
    }

    private static BidMenu openPaddle(Scene scene, ServerPlayer player) {
        scene.click(player, new ItemStack(ModItems.BIDDER_PADDLE.get()), CASE);
        scene.helper.assertTrue(player.containerMenu instanceof BidMenu, "the paddle must open its menu");
        return (BidMenu) player.containerMenu;
    }

    private static ItemStack payment(AuctioneerControlMenu menu) {
        return menu.ghostInventory.getStackInSlot(0);
    }

    private static void choosePayment(AuctioneerControlMenu menu, ServerPlayer player, ItemStack stack) {
        menu.setCarried(stack);
        menu.clicked(PAYMENT_SLOT, 0, ClickType.PICKUP, player);
        menu.setCarried(ItemStack.EMPTY);
    }

    private static void submit(Scene scene, ServerPlayer player, AuctionTerms terms, long duration) {
        submit(scene, player, terms, duration, false);
    }

    private static void submit(Scene scene, ServerPlayer player, AuctionTerms terms, long duration,
            boolean payToVault) {
        scene.send(player, SubmitAuctionConfigPayload.STREAM_CODEC,
                new SubmitAuctionConfigPayload(scene.helper.absolutePos(CASE), terms, duration, payToVault));
    }

    private static void assertRefused(Scene scene, ServerPlayer player, AuctionTerms terms, String reason) {
        scene.told(player);
        submit(scene, player, terms, 1200);
        scene.assertDenied(player, reason);
        scene.helper.assertFalse(scene.displayCase().isDisplayLocked(), "no auction may start: " + reason);
    }

    private static void placeBid(Scene scene, ServerPlayer player, long amount, PaymentSourceType source) {
        scene.send(player, PlaceBidPayload.STREAM_CODEC,
                new PlaceBidPayload(scene.helper.absolutePos(CASE), amount, source));
    }

    private static void act(Scene scene, ServerPlayer player, byte action) {
        scene.send(player, AuctionActionPayload.STREAM_CODEC,
                new AuctionActionPayload(scene.helper.absolutePos(CASE), action));
    }

    /** What the server sent to the player's auction screen since the last look at the messages. */
    private static List<AuctionInfoPayload> infos(Scene scene, ServerPlayer player) {
        return scene.received(player, ClientboundCustomPayloadPacket.class).stream()
                .map(ClientboundCustomPayloadPacket::payload)
                .filter(AuctionInfoPayload.class::isInstance)
                .map(AuctionInfoPayload.class::cast)
                .toList();
    }
}
