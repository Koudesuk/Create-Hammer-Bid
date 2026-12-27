package com.koudesuk.createhammerbid.gametest;

import static com.koudesuk.createhammerbid.gametest.Scene.CASE;
import static com.koudesuk.createhammerbid.gametest.Scene.STATION;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.EMPTY;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.count;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.diamonds;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionTerms;
import com.koudesuk.createhammerbid.block.AuctionDisplayBlock;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.blockentity.AuctionPackingStationBE;
import com.koudesuk.createhammerbid.menu.AuctionDisplayMenu;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.koudesuk.createhammerbid.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Auction Display Case: how cases join into cubes, who may touch the item, and its menu. */
@GameTestHolder(CreateHammerBid.MODID)
@PrefixGameTestTemplate(false)
public final class DisplayCaseGameTests {
    /** Touches every cube whose corner is {@link Scene#CASE}, whatever its size. */
    private static final BlockPos WEST_STATION = new BlockPos(0, 1, 1);

    /** Menu slots: the display slot, then 27 inventory slots, then the hotbar. */
    private static final int DISPLAY_SLOT = 0;
    private static final int FIRST_HOTBAR_SLOT = 28;

    private DisplayCaseGameTests() {}

    // ------------------------------------------------------------------------
    // Multiblock
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void casesFormCubes(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.tickCase();
            assertCube(scene, CASE, 1);
            placeCube(helper, CASE, 2);
            scene.tickCase();
            assertCube(scene, CASE, 2);
            placeCube(helper, CASE, 3);
            scene.tickCase();
            assertCube(scene, CASE, 3);
            helper.assertTrue(scene.displayCase(new BlockPos(3, 3, 3)).getDisplayedItem().is(Items.NETHERITE_INGOT),
                    "every part must show the item of the whole cube");
        }
        helper.succeed();
    }

    /** Only a full cube counts: three cases in a row stay three cases. */
    @GameTest(template = EMPTY)
    public static void rowsOfCasesStaySeparate(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            helper.setBlock(new BlockPos(2, 1, 1), ModBlocks.AUCTION_DISPLAY_CASE.get());
            helper.setBlock(new BlockPos(3, 1, 1), ModBlocks.AUCTION_DISPLAY_CASE.get());
            scene.tickCase();
            for (int x = 1; x <= 3; x++)
                assertCube(scene, new BlockPos(x, 1, 1), 1);
        }
        helper.succeed();
    }

    /** Building next to a finished cube must not shift it, even where another tiling would fit. */
    @GameTest(template = EMPTY)
    public static void formedCubesStayAnchored(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            BlockPos corner = new BlockPos(2, 1, 1);
            placeCube(helper, corner, 2);
            scene.tickCase();
            assertCube(scene, corner, 2);

            for (BlockPos pos : List.of(new BlockPos(1, 1, 2), new BlockPos(1, 2, 1), new BlockPos(1, 2, 2)))
                helper.setBlock(pos, ModBlocks.AUCTION_DISPLAY_CASE.get());
            scene.tickCase();
            assertCube(scene, corner, 2);
            assertCube(scene, CASE, 1);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void losingAMemberDissolvesTheCube(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            placeCube(helper, CASE, 2);
            scene.tickCase();
            helper.setBlock(new BlockPos(2, 2, 2), Blocks.AIR);
            scene.tickCase();
            assertCube(scene, CASE, 1);
            assertCube(scene, new BlockPos(2, 1, 1), 1);
            helper.assertTrue(scene.displayCase().getDisplayedItem().is(Items.NETHERITE_INGOT),
                    "the item must stay in the controller");
            helper.assertTrue(scene.displayCase(new BlockPos(2, 1, 1)).getDisplayedItem().isEmpty(),
                    "the other parts must come out empty");
            helper.assertItemEntityNotPresent(Items.NETHERITE_INGOT, CASE, 4);
        }
        helper.succeed();
    }

    /** The inner glass is hidden between parts of one cube only. */
    @GameTest(template = EMPTY)
    public static void onlyPartsOfOneCubeConnect(GameTestHelper helper) {
        BlockState single = ModBlocks.AUCTION_DISPLAY_CASE.get().defaultBlockState();
        BlockState corner = single.setValue(AuctionDisplayBlock.SIZE, 2);
        BlockState east = corner.setValue(AuctionDisplayBlock.PART_X, 1);
        helper.assertTrue(AuctionDisplayBlock.isConnectedPart(corner, east, Direction.EAST), "neighbouring parts");
        helper.assertTrue(AuctionDisplayBlock.isConnectedPart(east, corner, Direction.WEST), "the way back");
        helper.assertFalse(AuctionDisplayBlock.isConnectedPart(east, corner, Direction.EAST), "two cubes in a row");
        helper.assertFalse(AuctionDisplayBlock.isConnectedPart(single, single, Direction.EAST), "two single cases");
        helper.assertFalse(AuctionDisplayBlock.isConnectedPart(corner,
                east.setValue(AuctionDisplayBlock.SIZE, 3), Direction.EAST), "cubes of different sizes");
        helper.assertFalse(AuctionDisplayBlock.isConnectedPart(corner, Blocks.GLASS.defaultBlockState(),
                Direction.EAST), "another block");
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Merging cases that hold something
    // ------------------------------------------------------------------------

    /** An auctioned case absorbed by a bigger cube: item, owner and auction move together. */
    @GameTest(template = EMPTY)
    public static void mergingMovesTheAuctionWithItsItem(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            BlockPos corner = new BlockPos(2, 1, 1);
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            scene.displayCase().clearDisplaySlot();
            placeCube(helper, corner, 2);
            scene.tickCase();
            AuctionDisplayBE before = display(scene, corner, Items.GOLD_INGOT);
            before.setOwner(seller.getUUID(), "seller");
            Auction auction = startAt(scene, before, seller);
            scene.bid(alice, auction, 10);

            placeCube(helper, CASE, 3);
            scene.tickCase();
            assertCube(scene, CASE, 3);
            AuctionDisplayBE after = scene.displayCase();
            helper.assertTrue(after.getDisplayedItem().is(Items.GOLD_INGOT), "the item must move along");
            helper.assertValueEqual(after.getAuctionId(), auction.auctionId, "auction of the new controller");
            helper.assertValueEqual(after.getOwnerUuid(), seller.getUUID(), "owner of the item");
            helper.assertValueEqual(auction.displayCasePos.pos(), helper.absolutePos(CASE), "position of the auction");
            helper.assertTrue(before.getOwnInventory().getStackInSlot(0).isEmpty(), "the old slot must be empty");
            helper.assertTrue(before.getAuctionId() == null, "the old controller must be released");

            helper.setBlock(WEST_STATION, ModBlocks.AUCTION_PACKING_STATION.get());
            scene.manager.endAuction(scene.server, auction);
            helper.assertValueEqual(stationAt(helper, WEST_STATION).packageCount(), 1, "packages");
            helper.assertTrue(after.getDisplayedItem().isEmpty(), "nothing of the sold item may stay behind");
            helper.assertItemEntityNotPresent(Items.GOLD_INGOT, CASE, 5);
        }
        helper.succeed();
    }

    /**
     * Regression: the auction used to move into the occupied case without its item. The winner got
     * a copy of the item, and the unrelated item in that case was destroyed.
     */
    @GameTest(template = EMPTY)
    public static void mergingIntoAnOccupiedCaseCancels(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            AuctionDisplayBE other = placeCase(scene, new BlockPos(2, 1, 1), Items.GOLD_INGOT);
            Auction auction = startAt(scene, other, seller);
            scene.bid(alice, auction, 10);

            placeCube(helper, CASE, 2);
            scene.tickCase();
            assertCube(scene, CASE, 2);
            scene.assertItemReturned(auction);
            helper.assertValueEqual(diamonds(alice), 64, "diamonds refunded to the bidder");
            helper.assertItemEntityCountIs(Items.GOLD_INGOT, CASE, 2, 1);
        }
        helper.succeed();
    }

    /** Regression: cancelling the losing auction used to unlock the item of the surviving one. */
    @GameTest(template = EMPTY)
    public static void mergingTwoAuctionsKeepsOneLocked(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            ServerPlayer bob = scene.joinWithDiamonds("bob", 64);
            Auction surviving = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            Auction losing = startAt(scene, placeCase(scene, new BlockPos(2, 1, 1), Items.GOLD_INGOT), seller);
            scene.bid(alice, surviving, 10);
            scene.bid(bob, losing, 10);

            placeCube(helper, CASE, 2);
            scene.tickCase();
            helper.assertValueEqual(scene.displayCase().getAuctionId(), surviving.auctionId, "remaining auction");
            helper.assertTrue(scene.displayCase().isDisplayLocked(), "the surviving item must stay locked");
            helper.assertTrue(scene.displayCase().getDisplayedItem().is(Items.NETHERITE_INGOT), "the surviving item");
            scene.assertGone(losing);
            helper.assertValueEqual(diamonds(alice), 54, "diamonds of the surviving bid stay in escrow");
            helper.assertValueEqual(diamonds(bob), 64, "diamonds of the cancelled bid");
            helper.assertItemEntityCountIs(Items.GOLD_INGOT, CASE, 2, 1);
        }
        helper.succeed();
    }

    /** Two members compete for the single slot of the new cube: the auctioned item wins. */
    @GameTest(template = EMPTY)
    public static void auctionedItemsWinTheSlot(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            scene.displayCase().clearDisplaySlot();
            placeCase(scene, new BlockPos(1, 1, 2), Items.IRON_INGOT);
            Auction auction = startAt(scene, placeCase(scene, new BlockPos(2, 1, 1), Items.GOLD_INGOT), seller);

            placeCube(helper, CASE, 2);
            scene.tickCase();
            helper.assertTrue(scene.displayCase().getDisplayedItem().is(Items.GOLD_INGOT), "the auctioned item");
            helper.assertValueEqual(scene.displayCase().getAuctionId(), auction.auctionId, "running auction");
            helper.assertItemEntityCountIs(Items.IRON_INGOT, CASE, 2, 1);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void heldPackageFollowsTheCase(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            scene.displayCase().clearDisplaySlot();
            Auction auction = startAt(scene, placeCase(scene, new BlockPos(2, 1, 1), Items.GOLD_INGOT), seller);
            scene.bid(alice, auction, 10);
            scene.manager.endAuction(scene.server, auction);
            helper.assertTrue(scene.manager.hasPendingPackages(auction.displayCasePos), "the package must be held");

            placeCube(helper, CASE, 2);
            scene.tickCase();
            helper.assertValueEqual(auction.displayCasePos.pos(), helper.absolutePos(CASE), "position of the sale");
            helper.assertTrue(scene.manager.hasPendingPackages(auction.displayCasePos), "the package must move along");

            helper.setBlock(WEST_STATION, ModBlocks.AUCTION_PACKING_STATION.get());
            scene.tickCase();
            helper.assertValueEqual(stationAt(helper, WEST_STATION).packageCount(), 1, "packages in the station");
            helper.assertFalse(scene.displayCase().isDisplayLocked(), "the case must be free again");
            scene.assertGone(auction);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Packing station attachment
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void stationsAttachToEveryFace(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            placeCube(helper, CASE, 3);
            scene.tickCase();
            AuctionDisplayBE member = scene.displayCase(new BlockPos(3, 3, 3));
            for (BlockPos face : List.of(new BlockPos(0, 1, 1), new BlockPos(4, 3, 3), new BlockPos(2, 2, 0),
                    new BlockPos(3, 1, 4), new BlockPos(2, 4, 2))) {
                helper.setBlock(face, ModBlocks.AUCTION_PACKING_STATION.get());
                helper.assertTrue(member.hasPackingStation(), "a station at " + face + " must count");
                helper.assertValueEqual(member.findAttachedStations().size(), 1, "attached stations");
                helper.setBlock(face, Blocks.AIR);
            }
            for (BlockPos edge : List.of(new BlockPos(0, 1, 0), new BlockPos(4, 4, 2))) {
                helper.setBlock(edge, ModBlocks.AUCTION_PACKING_STATION.get());
                helper.assertFalse(member.hasPackingStation(), "a station at " + edge + " only touches an edge");
                helper.setBlock(edge, Blocks.AIR);
            }
        }
        helper.succeed();
    }

    /** One station with room is enough; only when all of them are full does the case lock. */
    @GameTest(template = EMPTY)
    public static void fullStationsLockTheCase(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            AuctionDisplayBE displayCase = scene.displayCase();
            helper.assertFalse(displayCase.isStationLocked(), "a case without a station is not locked");
            AuctionPackingStationBE first = scene.placeStation();
            helper.setBlock(WEST_STATION, ModBlocks.AUCTION_PACKING_STATION.get());
            AuctionPackingStationBE second = stationAt(helper, WEST_STATION);

            TestPlayers.withConfig(Config.PACKING_STATION_CAPACITY, 1, () -> {
                first.tryEnqueue(ModItems.AUCTION_PACKAGE.get().getDefaultInstance());
                helper.assertTrue(displayCase.findStationWithSpace() == second, "the other station must be used");
                helper.assertFalse(displayCase.isStationLocked(), "one station still has room");
                second.tryEnqueue(ModItems.AUCTION_PACKAGE.get().getDefaultInstance());
                helper.assertTrue(displayCase.findStationWithSpace() == null, "no station has room");
                helper.assertTrue(displayCase.isStationLocked(), "the case must be locked");
            });
            helper.setBlock(WEST_STATION, Blocks.AIR);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Ownership, breaking, saving
    // ------------------------------------------------------------------------

    /** An empty case belongs to nobody. */
    @GameTest(template = EMPTY)
    public static void ownershipEndsWithTheItem(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            UUID owner = UUID.randomUUID();
            scene.displayCase().setOwner(owner, "owner");
            helper.assertTrue(scene.displayCase().mayEditDisplay(owner), "the owner may take the item");
            helper.assertFalse(scene.displayCase().mayEditDisplay(UUID.randomUUID()), "strangers may not");

            scene.displayCase().clearDisplaySlot();
            helper.assertTrue(scene.displayCase().getOwnerUuid() == null, "an empty case has no owner");
            helper.assertValueEqual(scene.displayCase().getOwnerName(), "", "owner's name on an empty case");
            helper.assertTrue(scene.displayCase().mayEditDisplay(UUID.randomUUID()), "an empty case is public");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void brokenCaseDropsItsItem(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            placeCube(helper, CASE, 2);
            scene.tickCase();
            helper.setBlock(new BlockPos(2, 2, 2), Blocks.AIR);
            helper.assertItemEntityNotPresent(Items.NETHERITE_INGOT, CASE, 4);
            helper.setBlock(CASE, Blocks.AIR);
            helper.assertItemEntityCountIs(Items.NETHERITE_INGOT, CASE, 2, 1);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void caseContentsSurviveASave(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer seller = scene.join("seller");
            placeCube(helper, CASE, 2);
            scene.tickCase();
            scene.own(seller);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);

            AuctionDisplayBE loaded = reload(scene, CASE);
            helper.assertTrue(loaded.isController(), "the controller must stay one");
            helper.assertValueEqual(loaded.getWidth(), 2, "size of the cube");
            helper.assertTrue(loaded.getDisplayedItem().is(Items.NETHERITE_INGOT), "displayed item");
            helper.assertValueEqual(loaded.getAuctionId(), auction.auctionId, "running auction");
            helper.assertValueEqual(loaded.getOwnerUuid(), seller.getUUID(), "owner");
            helper.assertValueEqual(loaded.getOwnerName(), "seller", "owner's name");
            helper.assertValueEqual(reload(scene, new BlockPos(2, 2, 2)).getController(), helper.absolutePos(CASE),
                    "controller of a member");
        }
        helper.succeed();
    }

    /** The auction may end while the chunk of its case is unloaded. */
    @GameTest(template = EMPTY)
    public static void loadedCaseCatchesUpWithItsAuction(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.displayCase().setAuction(UUID.randomUUID()); // cancelled in the meantime
            reload(scene, CASE);
            scene.tickCase();
            helper.assertFalse(scene.displayCase().isDisplayLocked(), "a cancelled auction must release the case");
            helper.assertTrue(scene.displayCase().getDisplayedItem().is(Items.NETHERITE_INGOT),
                    "a cancelled auction must leave the item");

            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction sold = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, sold, 10);
            scene.manager.endAuction(scene.server, sold);
            scene.displayCase().getInventory().setStackInSlot(0, new ItemStack(Items.NETHERITE_INGOT)); // stale copy
            reload(scene, CASE);
            scene.tickCase();
            helper.assertTrue(scene.displayCase().getDisplayedItem().isEmpty(), "the sold item must disappear");
            helper.assertTrue(scene.displayCase().isDisplayLocked(), "the case still waits for a station");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Menu
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void displayMenuPutsExactlyOneItemInside(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack gold = new ItemStack(Items.GOLD_INGOT);
            scene.displayCase().clearDisplaySlot();
            scene.placeStation();
            ServerPlayer owner = scene.join("owner");
            owner.getInventory().add(gold.copyWithCount(5));
            AuctionDisplayMenu menu = open(scene, owner);

            menu.clicked(FIRST_HOTBAR_SLOT, 0, ClickType.QUICK_MOVE, owner);
            helper.assertValueEqual(scene.displayCase().getDisplayedItem().getCount(), 1, "displayed items");
            helper.assertValueEqual(count(owner, gold), 4, "gold left to the player");
            helper.assertValueEqual(scene.displayCase().getOwnerUuid(), owner.getUUID(), "owner of the case");

            ServerPlayer stranger = scene.join("stranger");
            AuctionDisplayMenu other = open(scene, stranger);
            scene.told(stranger);
            for (ClickType click : List.of(ClickType.PICKUP, ClickType.QUICK_MOVE)) {
                other.clicked(DISPLAY_SLOT, 0, click, stranger);
                scene.assertDenied(stranger, "message.case_owned_by");
            }
            helper.assertTrue(other.getCarried().isEmpty(), "strangers must not pick up the item");
            helper.assertValueEqual(count(stranger, gold), 0, "gold taken by a stranger");

            menu.clicked(DISPLAY_SLOT, 0, ClickType.QUICK_MOVE, owner);
            helper.assertFalse(scene.heardDeny(owner), "nothing was refused to the owner");
            helper.assertValueEqual(count(owner, gold), 5, "gold after taking the item back");
            helper.assertTrue(scene.displayCase().getOwnerUuid() == null, "the case must be public again");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void displayMenuNeedsAStation(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.displayCase().clearDisplaySlot();
            ServerPlayer player = scene.join("player");
            player.getInventory().add(new ItemStack(Items.GOLD_INGOT));
            AuctionDisplayMenu menu = open(scene, player);
            scene.assertTold(player, "message.config.no_station");
            menu.clicked(FIRST_HOTBAR_SLOT, 0, ClickType.QUICK_MOVE, player);
            scene.assertDenied(player, "message.config.no_station");
            helper.assertTrue(scene.displayCase().getDisplayedItem().isEmpty(), "nothing can be displayed yet");

            scene.placeStation();
            menu.clicked(FIRST_HOTBAR_SLOT, 0, ClickType.QUICK_MOVE, player);
            helper.assertTrue(scene.displayCase().getDisplayedItem().is(Items.GOLD_INGOT), "the station makes it work");

            helper.setBlock(STATION, Blocks.AIR);
            menu.clicked(DISPLAY_SLOT, 0, ClickType.QUICK_MOVE, player);
            helper.assertTrue(scene.displayCase().getDisplayedItem().isEmpty(), "taking it back needs no station");
            helper.assertFalse(scene.heardDeny(player), "nothing was refused any more");

            menu.setCarried(new ItemStack(Items.GOLD_INGOT));
            menu.clicked(DISPLAY_SLOT, 0, ClickType.PICKUP, player);
            scene.assertDenied(player, "message.config.no_station");
            menu.setCarried(ItemStack.EMPTY);
            menu.clicked(DISPLAY_SLOT, 0, ClickType.PICKUP, player);
            helper.assertFalse(scene.heardDeny(player), "an empty hand on an empty slot asks for nothing");
        }
        helper.succeed();
    }

    /** Not even the seller may take the item while it is being auctioned. */
    @GameTest(template = EMPTY)
    public static void displayMenuIsLockedDuringAnAuction(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            scene.placeStation();
            ServerPlayer seller = scene.join("seller");
            scene.own(seller);
            AuctionDisplayMenu menu = open(scene, seller);
            Auction auction = scene.start(seller, new ItemStack(Items.DIAMOND), 10, 1);
            scene.told(seller);
            for (ClickType click : List.of(ClickType.PICKUP, ClickType.QUICK_MOVE, ClickType.SWAP, ClickType.THROW)) {
                menu.clicked(DISPLAY_SLOT, 0, click, seller);
                scene.assertDenied(seller, "message.config.already_active");
            }
            helper.assertTrue(scene.displayCase().getDisplayedItem().is(Items.NETHERITE_INGOT), "the item must stay");
            helper.assertItemEntityNotPresent(Items.NETHERITE_INGOT, CASE, 6);

            scene.manager.cancelAuction(scene.server, auction);
            menu.clicked(DISPLAY_SLOT, 0, ClickType.QUICK_MOVE, seller);
            helper.assertValueEqual(count(seller, new ItemStack(Items.NETHERITE_INGOT)), 1, "item after the auction");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void lockedCaseDoesNotOpen(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);
            scene.manager.endAuction(scene.server, auction);

            scene.click(alice, ItemStack.EMPTY, CASE);
            scene.assertDenied(alice, "message.config.station_locked");
            helper.assertTrue(alice.containerMenu == alice.inventoryMenu, "no menu may open");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void displayMenuClosesOutOfReach(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer player = scene.join("player");
            AuctionDisplayMenu menu = open(scene, player);
            helper.assertTrue(menu.stillValid(player), "next to the case");
            scene.moveTo(player, 40, 1, 4);
            helper.assertFalse(menu.stillValid(player), "far away");
            scene.moveTo(player, 4.5, 1, 4.5);
            helper.setBlock(CASE, Blocks.AIR);
            helper.assertFalse(menu.stillValid(player), "the case is gone");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------

    /** Fills up a cube; cases that already stand there keep their contents. */
    static void placeCube(GameTestHelper helper, BlockPos corner, int size) {
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(size - 1, size - 1, size - 1)))
            if (!helper.getBlockState(pos).is(ModBlocks.AUCTION_DISPLAY_CASE.get()))
                helper.setBlock(pos.immutable(), ModBlocks.AUCTION_DISPLAY_CASE.get());
    }

    private static void assertCube(Scene scene, BlockPos corner, int size) {
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(size - 1, size - 1, size - 1))) {
            BlockPos part = pos.subtract(corner);
            scene.helper.assertBlockProperty(pos, AuctionDisplayBlock.SIZE, size);
            scene.helper.assertBlockProperty(pos, AuctionDisplayBlock.PART_X, part.getX());
            scene.helper.assertBlockProperty(pos, AuctionDisplayBlock.PART_Y, part.getY());
            scene.helper.assertBlockProperty(pos, AuctionDisplayBlock.PART_Z, part.getZ());
            scene.helper.assertValueEqual(scene.displayCase(pos).getController(), scene.helper.absolutePos(corner),
                    "controller of the case at " + pos.toShortString());
            scene.helper.assertValueEqual(scene.displayCase(pos).getWidth(), size, "size of the cube");
        }
    }

    static AuctionDisplayBE placeCase(Scene scene, BlockPos pos, Item content) {
        scene.helper.setBlock(pos, ModBlocks.AUCTION_DISPLAY_CASE.get());
        return display(scene, pos, content);
    }

    private static AuctionDisplayBE display(Scene scene, BlockPos pos, Item content) {
        AuctionDisplayBE displayCase = scene.displayCase(pos);
        displayCase.getInventory().setStackInSlot(0, new ItemStack(content));
        return displayCase;
    }

    private static Auction startAt(Scene scene, AuctionDisplayBE displayCase, ServerPlayer seller) {
        return scene.start(seller, displayCase, new ItemStack(Items.DIAMOND), new AuctionTerms(10, 1, 0, 0),
                Optional.empty());
    }

    private static AuctionPackingStationBE stationAt(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockEntity(pos);
    }

    /** Saves and loads the block entity in place, like unloading and loading its chunk does. */
    private static AuctionDisplayBE reload(Scene scene, BlockPos pos) {
        AuctionDisplayBE displayCase = scene.displayCase(pos);
        displayCase.loadWithComponents(displayCase.saveWithoutMetadata(scene.level.registryAccess()),
                scene.level.registryAccess());
        return displayCase;
    }

    /** Right-clicks the case with an empty hand. */
    private static AuctionDisplayMenu open(Scene scene, ServerPlayer player) {
        scene.click(player, ItemStack.EMPTY, CASE);
        scene.helper.assertTrue(player.containerMenu instanceof AuctionDisplayMenu, "the case must open its menu");
        return (AuctionDisplayMenu) player.containerMenu;
    }
}
