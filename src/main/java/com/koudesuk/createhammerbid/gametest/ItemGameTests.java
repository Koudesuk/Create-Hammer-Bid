package com.koudesuk.createhammerbid.gametest;

import static com.koudesuk.createhammerbid.gametest.Scene.CASE;
import static com.koudesuk.createhammerbid.gametest.Scene.UNLOADED;
import static com.koudesuk.createhammerbid.gametest.Scene.VAULT;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.EMPTY;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.diamonds;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionTerms;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.blockentity.AuctionPackingStationBE;
import com.koudesuk.createhammerbid.item.data.LedgerData;
import com.koudesuk.createhammerbid.item.data.PaddleData;
import com.koudesuk.createhammerbid.item.data.VaultCardData;
import com.koudesuk.createhammerbid.menu.AuctioneerControlMenu;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModItems;
import com.simibubi.create.AllBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The three hand-held items of an auction: Auctioneer Ledger, Bidder Paddle and Vault Account Card. */
@GameTestHolder(CreateHammerBid.MODID)
@PrefixGameTestTemplate(false)
public final class ItemGameTests {
    /** Far outside of every loaded chunk, but still inside the world. */

    private ItemGameTests() {}

    // ------------------------------------------------------------------------
    // Auctioneer Ledger
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void ledgerBelongsToItsFirstUser(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer owner = scene.join("owner");
            ServerPlayer thief = scene.join("thief");
            ItemStack ledger = new ItemStack(ModItems.AUCTIONEER_LEDGER.get());
            helper.assertValueEqual(scene.tooltip(ledger), List.of("tooltip.ledger.unbound"),
                    "tooltip of a new ledger");

            scene.use(owner, ledger, false);
            scene.assertTold(owner, "message.ledger_registered");
            helper.assertValueEqual(ledgerData(ledger).owner(), owner.getUUID(), "owner");
            helper.assertValueEqual(scene.tooltip(ledger),
                    List.of("tooltip.owner", "tooltip.ledger.no_receiving_vault"), "tooltip");

            scene.click(thief, ledger, CASE);
            scene.assertDenied(thief, "message.not_owner");
            scene.placeVault(ItemStack.EMPTY);
            helper.assertValueEqual(scene.sneakClick(thief, ledger, VAULT), InteractionResult.FAIL, "stolen ledger");
            scene.assertDenied(thief, "message.not_owner");
            helper.assertValueEqual(ledgerData(ledger).owner(), owner.getUUID(), "owner after the theft");
        }
        helper.succeed();
    }

    /** What has to be in place before the ledger opens its screen, one step after the other. */
    @GameTest(template = EMPTY)
    public static void ledgerChecksTheCaseFirst(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer other = scene.join("other");
            ItemStack ledger = new ItemStack(ModItems.AUCTIONEER_LEDGER.get());
            scene.displayCase().clearDisplaySlot();
            scene.click(seller, ledger, CASE);
            scene.assertDenied(seller, "message.config.no_item");

            scene.displayCase().getInventory().setStackInSlot(0, new ItemStack(Items.NETHERITE_INGOT));
            scene.own(other);
            scene.click(seller, ledger, CASE);
            scene.assertDenied(seller, "message.case_owned_by");

            scene.own(seller);
            scene.click(seller, ledger, CASE);
            scene.assertDenied(seller, "message.config.no_station");

            AuctionPackingStationBE station = scene.placeStation();
            station.tryEnqueue(ModItems.AUCTION_PACKAGE.get().getDefaultInstance());
            TestPlayers.withConfig(Config.PACKING_STATION_CAPACITY, 1, () -> {
                scene.click(seller, ledger, CASE);
                scene.assertDenied(seller, "message.config.station_locked");
            });
            helper.assertTrue(seller.containerMenu == seller.inventoryMenu, "no screen may open so far");
            helper.assertTrue(ledgerData(ledger).boundCase().isEmpty(), "the ledger must not bind so far");

            scene.click(seller, ledger, CASE);
            scene.assertTold(seller, "message.ledger.case_bound");
            helper.assertTrue(seller.containerMenu instanceof AuctioneerControlMenu, "now the screen must open");

            scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.click(other, new ItemStack(ModItems.AUCTIONEER_LEDGER.get()), CASE);
            scene.assertDenied(other, "message.not_seller");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void boundLedgerOpensFromAnywhere(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            scene.own(seller);
            ItemStack ledger = new ItemStack(ModItems.AUCTIONEER_LEDGER.get());
            scene.click(seller, ledger, CASE);
            seller.closeContainer();
            helper.assertValueEqual(ledgerData(ledger).boundCase().orElseThrow().pos(), helper.absolutePos(CASE),
                    "bound case");
            helper.assertTrue(scene.tooltip(ledger).contains("tooltip.ledger.bound_case"), "the tooltip must tell");

            scene.moveTo(seller, 300, 1, 300);
            scene.use(seller, ledger, false);
            helper.assertTrue(seller.containerMenu instanceof AuctioneerControlMenu menu
                    && menu.contentHolder == scene.displayCase(), "the ledger must open the bound case");
            seller.closeContainer();

            LedgerData bound = ledgerData(ledger);
            ledger.set(ModDataComponents.LEDGER_DATA.get(),
                    bound.withBoundCase(GlobalPos.of(scene.level.dimension(), UNLOADED)));
            scene.use(seller, ledger, false);
            scene.assertDenied(seller, "message.ledger.case_unloaded");
            helper.assertTrue(ledgerData(ledger).boundCase().isPresent(), "an unloaded case may come back");

            ledger.set(ModDataComponents.LEDGER_DATA.get(), bound);
            scene.displayCase().clearDisplaySlot();
            scene.use(seller, ledger, false);
            scene.assertDenied(seller, "message.ledger.case_unbound");
            helper.assertTrue(ledgerData(ledger).boundCase().isEmpty(), "an empty case releases the ledger");
            helper.assertTrue(seller.containerMenu == seller.inventoryMenu, "no screen for an empty case");
        }
        helper.succeed();
    }

    /** Nobody has to click anything after a sale: the ledger in the pocket notices by itself. */
    @GameTest(template = EMPTY)
    public static void carriedLedgerForgetsFinishedCases(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            scene.own(seller);
            ItemStack ledger = new ItemStack(ModItems.AUCTIONEER_LEDGER.get());
            scene.click(seller, ledger, CASE);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);
            scene.carry(seller, ledger);
            helper.assertTrue(ledgerData(ledger).boundCase().isPresent(), "bound during the auction");

            scene.manager.endAuction(scene.server, auction);
            scene.told(seller);
            scene.carry(seller, ledger);
            scene.assertTold(seller, "message.ledger.case_unbound");
            helper.assertTrue(ledgerData(ledger).boundCase().isEmpty(), "released after the sale");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void ledgerBindsAReceivingVault(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeVault(ItemStack.EMPTY);
            ServerPlayer seller = scene.join("seller");
            ServerPlayer other = scene.join("other");
            ItemStack ledger = new ItemStack(ModItems.AUCTIONEER_LEDGER.get());
            helper.assertFalse(ledger.hasFoil(), "no glint without a vault");
            helper.assertValueEqual(scene.sneakClick(seller, ledger, VAULT), InteractionResult.SUCCESS, "binding");
            scene.assertTold(seller, "message.receiving_vault_set");
            helper.assertValueEqual(ledgerData(ledger).receivingVault().orElseThrow(), scene.vaultPos(), "vault");
            helper.assertTrue(ledger.hasFoil(), "glint with a vault");
            helper.assertTrue(scene.tooltip(ledger).contains("tooltip.ledger.receiving_vault"), "tooltip");
            scene.assertSurvives(ledger);

            ItemStack second = new ItemStack(ModItems.AUCTIONEER_LEDGER.get());
            helper.assertValueEqual(scene.sneakClick(other, second, VAULT), InteractionResult.FAIL, "taken vault");
            scene.assertDenied(other, "message.vault_claimed_by");
            helper.assertTrue(ledgerData(second).receivingVault().isEmpty(), "a taken vault must not be bound");

            // A ledger from an old save may still point at a vault that belongs to somebody else by now.
            scene.manager.releaseVault(scene.vaultPos(), seller.getUUID());
            scene.manager.tryClaimVault(scene.vaultPos(), other);
            scene.carry(seller, ledger);
            scene.assertTold(seller, "message.vault_lost");
            helper.assertTrue(ledgerData(ledger).receivingVault().isEmpty(), "the lost vault must be released");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Bidder Paddle
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void paddleBelongsToItsFirstUser(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer owner = scene.join("owner");
            ServerPlayer thief = scene.joinWithDiamonds("thief", 64);
            ItemStack paddle = new ItemStack(ModItems.BIDDER_PADDLE.get());
            helper.assertValueEqual(scene.tooltip(paddle), List.of("tooltip.paddle.unbound"),
                    "tooltip of a new paddle");
            scene.use(owner, paddle, false);
            scene.assertTold(owner, "message.paddle_registered");
            helper.assertValueEqual(paddleData(paddle).owner(), owner.getUUID(), "owner");
            helper.assertValueEqual(scene.tooltip(paddle), List.of("tooltip.owner", "tooltip.paddle.ready"), "tooltip");

            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            scene.click(thief, paddle, CASE);
            scene.assertDenied(thief, "message.not_owner");
            scene.sneakClick(thief, paddle, CASE);
            scene.assertDenied(thief, "message.not_owner");
            helper.assertValueEqual(auction.getCurrentBid(), 0L, "bid with a stolen paddle");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void paddleNeedsAnAuction(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.join("alice");
            ItemStack paddle = new ItemStack(ModItems.BIDDER_PADDLE.get());
            scene.click(alice, paddle, CASE);
            scene.assertDenied(alice, "message.no_auction");
            scene.sneakClick(alice, paddle, CASE);
            scene.assertDenied(alice, "message.no_auction");
            helper.assertTrue(alice.containerMenu == alice.inventoryMenu, "no screen without an auction");
        }
        helper.succeed();
    }

    /** Sneak-clicking the case bids the minimum; every auction numbers its paddles from 001. */
    @GameTest(template = EMPTY)
    public static void sneakClickBidsTheMinimum(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            ServerPlayer bob = scene.joinWithDiamonds("bob", 64);
            ServerPlayer poor = scene.join("poor");
            ItemStack first = new ItemStack(ModItems.BIDDER_PADDLE.get());
            ItemStack second = new ItemStack(ModItems.BIDDER_PADDLE.get());
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 5);

            scene.sneakClick(poor, new ItemStack(ModItems.BIDDER_PADDLE.get()), CASE);
            scene.assertDenied(poor, "message.bid.insufficient_funds");
            helper.assertFalse(first.hasFoil(), "no glint before the first bid");
            scene.sneakClick(alice, first, CASE);
            scene.assertTold(alice, "message.bid.success", "message.paddle.joined");
            helper.assertValueEqual(auction.getCurrentBid(), 10L, "first bid");
            helper.assertValueEqual(paddleData(first).paddleNumber(), 1, "number of the first paddle");
            helper.assertTrue(first.hasFoil(), "glint while bidding");
            helper.assertTrue(scene.tooltip(first).contains("tooltip.paddle.number"), "tooltip while bidding");
            scene.assertSurvives(first);

            scene.sneakClick(bob, second, CASE);
            helper.assertValueEqual(auction.getCurrentBid(), 15L, "second bid");
            helper.assertValueEqual(paddleData(second).paddleNumber(), 2, "number of the second paddle");
            scene.sneakClick(alice, first, CASE);
            helper.assertValueEqual(auction.getCurrentBid(), 20L, "third bid");
            helper.assertValueEqual(paddleData(first).paddleNumber(), 1, "the paddle keeps its number");
            helper.assertValueEqual(diamonds(alice), 44, "diamonds of the highest bidder");
            helper.assertValueEqual(diamonds(bob), 64, "diamonds of the outbid player");
        }
        helper.succeed();
    }

    /** One auction per paddle, until that auction is over. */
    @GameTest(template = EMPTY)
    public static void paddleJoinsOneAuctionAtATime(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            BlockPos otherCase = new BlockPos(1, 1, 3);
            helper.setBlock(otherCase, ModBlocks.AUCTION_DISPLAY_CASE.get());
            AuctionDisplayBE other = scene.displayCase(otherCase);
            other.getInventory().setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            ItemStack paddle = new ItemStack(ModItems.BIDDER_PADDLE.get());
            Auction first = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            Auction second = scene.start(seller, other, new ItemStack(Items.DIAMOND), new AuctionTerms(10, 1, 0, 0),
                    Optional.empty());

            scene.sneakClick(alice, paddle, CASE);
            scene.sneakClick(alice, paddle, otherCase);
            scene.assertDenied(alice, "message.paddle.busy");
            helper.assertValueEqual(second.getCurrentBid(), 0L, "bid while the paddle is busy");
            scene.carry(alice, paddle);
            helper.assertValueEqual(paddleData(paddle).activeAuction().orElseThrow(), first.auctionId,
                    "joined auction");

            scene.manager.cancelAuction(scene.server, first);
            scene.carry(alice, paddle);
            scene.assertTold(alice, "message.paddle.freed");
            helper.assertTrue(paddleData(paddle).activeAuction().isEmpty(), "the paddle must be free");
            helper.assertFalse(paddle.hasFoil(), "the glint must be gone");
            scene.sneakClick(alice, paddle, otherCase);
            helper.assertValueEqual(second.getCurrentBid(), 10L, "bid in the next auction");
            helper.assertValueEqual(paddleData(paddle).paddleNumber(), 1, "number in the next auction");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Vault Account Card
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void cardBindsAndReleasesAVault(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeVault(ItemStack.EMPTY);
            ServerPlayer owner = scene.join("owner");
            ServerPlayer other = scene.join("other");
            ItemStack card = new ItemStack(ModItems.VAULT_ACCOUNT_CARD.get());
            ItemStack otherCard = new ItemStack(ModItems.VAULT_ACCOUNT_CARD.get());
            helper.assertValueEqual(scene.tooltip(card), List.of("tooltip.card.unbound"), "tooltip of a new card");
            helper.assertFalse(card.hasFoil(), "no glint on a new card");

            helper.assertValueEqual(scene.sneakClick(owner, card, VAULT), InteractionResult.SUCCESS, "binding");
            scene.assertTold(owner, "message.card_bound");
            helper.assertValueEqual(cardData(card).vaultController(), scene.vaultPos(), "vault");
            helper.assertValueEqual(cardData(card).owner(), owner.getUUID(), "owner");
            helper.assertValueEqual(scene.tooltip(card), List.of("tooltip.owner", "tooltip.card.vault"), "tooltip");
            helper.assertTrue(card.hasFoil(), "glint on a bound card");
            scene.assertSurvives(card);

            helper.assertValueEqual(scene.sneakClick(other, otherCard, VAULT), InteractionResult.FAIL, "taken vault");
            scene.assertDenied(other, "message.vault_claimed_by");
            helper.assertTrue(cardData(otherCard) == null, "a taken vault must not be bound");
            scene.use(other, card, true);
            scene.assertDenied(other, "message.not_owner");
            helper.assertTrue(cardData(card) != null, "only the owner may release the card");

            scene.use(owner, card, false);
            helper.assertTrue(cardData(card) != null, "releasing needs sneaking");
            scene.use(owner, card, true);
            scene.assertTold(owner, "message.card_unbound");
            helper.assertTrue(cardData(card) == null, "the card must be blank again");
            helper.assertValueEqual(scene.sneakClick(other, otherCard, VAULT), InteractionResult.SUCCESS,
                    "binding the released vault");
        }
        helper.succeed();
    }

    /** Vault claims are what keeps two players from paying out of the same vault, even after a restart. */
    @GameTest(template = EMPTY)
    public static void vaultClaimsAreExclusive(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer owner = scene.join("owner");
            ServerPlayer other = scene.join("other");
            helper.assertTrue(scene.manager.tryClaimVault(scene.vaultPos(), owner) == null, "first claim");
            helper.assertTrue(scene.manager.tryClaimVault(scene.vaultPos(), owner) == null, "claiming it again");
            helper.assertValueEqual(scene.manager.tryClaimVault(scene.vaultPos(), other), "owner", "holder");
            helper.assertValueEqual(scene.reloadManager().tryClaimVault(scene.vaultPos(), other), "owner",
                    "holder after a restart");
            scene.manager.releaseVault(scene.vaultPos(), other.getUUID());
            helper.assertValueEqual(scene.manager.tryClaimVault(scene.vaultPos(), other), "owner",
                    "holder after a stranger tried to release it");
            scene.manager.releaseVault(scene.vaultPos(), owner.getUUID());
            helper.assertTrue(scene.manager.tryClaimVault(scene.vaultPos(), other) == null, "claim after the release");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void rebindingReleasesTheOldVault(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            BlockPos newVault = new BlockPos(1, 1, 3);
            scene.placeVault(ItemStack.EMPTY);
            helper.setBlock(newVault, AllBlocks.ITEM_VAULT.get());
            ServerPlayer owner = scene.join("owner");
            ServerPlayer other = scene.join("other");
            ItemStack card = new ItemStack(ModItems.VAULT_ACCOUNT_CARD.get());
            scene.sneakClick(owner, card, VAULT);
            scene.sneakClick(owner, card, newVault);
            GlobalPos newPos = GlobalPos.of(scene.level.dimension(), helper.absolutePos(newVault));
            helper.assertValueEqual(cardData(card).vaultController(), newPos, "vault");
            helper.assertTrue(scene.manager.tryClaimVault(scene.vaultPos(), other) == null, "the old vault is free");
            helper.assertValueEqual(scene.manager.tryClaimVault(newPos, other), "owner", "the new vault is taken");
            scene.manager.releaseVault(newPos, owner.getUUID());
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void carriedCardNoticesLostVaults(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeVault(ItemStack.EMPTY);
            ServerPlayer owner = scene.join("owner");
            ItemStack card = new ItemStack(ModItems.VAULT_ACCOUNT_CARD.get());
            scene.sneakClick(owner, card, VAULT);
            scene.carry(owner, card);
            helper.assertTrue(cardData(card) != null, "nothing happened to the vault yet");

            helper.setBlock(VAULT, Blocks.AIR);
            scene.carry(owner, card);
            scene.assertTold(owner, "message.card_link_broken");
            helper.assertTrue(cardData(card) == null, "the card of a broken vault must be blank");
            UUID next = UUID.randomUUID();
            helper.assertTrue(scene.manager.claimVault(scene.vaultPos(), next, "next") == null,
                    "the place of a broken vault must be free");
            scene.manager.releaseVault(scene.vaultPos(), next);
        }
        helper.succeed();
    }

    /** Old saves know cards but no claims; the first one to be checked keeps the vault. */
    @GameTest(template = EMPTY)
    public static void carriedCardLosesATakenVault(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeVault(ItemStack.EMPTY);
            ServerPlayer owner = scene.join("owner");
            ServerPlayer other = scene.join("other");
            ItemStack card = new ItemStack(ModItems.VAULT_ACCOUNT_CARD.get());
            card.set(ModDataComponents.VAULT_CARD_DATA.get(),
                    new VaultCardData(owner.getUUID(), "owner", scene.vaultPos(), 0));
            scene.carry(owner, card);
            helper.assertValueEqual(scene.manager.tryClaimVault(scene.vaultPos(), other), "owner",
                    "claim of an old card");

            scene.manager.releaseVault(scene.vaultPos(), owner.getUUID());
            scene.manager.tryClaimVault(scene.vaultPos(), other);
            scene.carry(owner, card);
            scene.assertTold(owner, "message.vault_lost");
            helper.assertTrue(cardData(card) == null, "the card must let go of the vault");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void cardOnTheCaseShowsAHint(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer player = scene.join("player");
            scene.click(player, new ItemStack(ModItems.VAULT_ACCOUNT_CARD.get()), CASE);
            scene.assertDenied(player, "message.card_hint");
            helper.assertTrue(player.containerMenu == player.inventoryMenu, "the card opens no screen");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------

    private static LedgerData ledgerData(ItemStack stack) {
        return stack.get(ModDataComponents.LEDGER_DATA.get());
    }

    private static PaddleData paddleData(ItemStack stack) {
        return stack.get(ModDataComponents.PADDLE_DATA.get());
    }

    private static VaultCardData cardData(ItemStack stack) {
        return stack.get(ModDataComponents.VAULT_CARD_DATA.get());
    }
}
