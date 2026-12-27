package com.koudesuk.createhammerbid.gametest;

import static com.koudesuk.createhammerbid.gametest.Scene.CASE;
import static com.koudesuk.createhammerbid.gametest.Scene.STATION;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.EMPTY;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.count;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.countItem;

import java.util.ArrayList;
import java.util.List;

import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionState;
import com.koudesuk.createhammerbid.blockentity.AuctionPackingStationBE;
import com.koudesuk.createhammerbid.item.AuctionPackageItem;
import com.koudesuk.createhammerbid.item.AuctionTicketItem;
import com.koudesuk.createhammerbid.item.data.AuctionPackageData;
import com.koudesuk.createhammerbid.item.data.TicketData;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModItems;
import com.simibubi.create.AllEntityTypes;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPointType;
import com.simibubi.create.content.logistics.box.PackageEntity;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.box.PackageStyles;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

/** The Auction Packing Station and what comes out of a sale: the Auction Package and the ticket. */
@GameTestHolder(CreateHammerBid.MODID)
@PrefixGameTestTemplate(false)
public final class StationGameTests {
    private StationGameTests() {}

    // ------------------------------------------------------------------------
    // Packing station
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void stationQueuesUpToItsCapacity(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            AuctionPackingStationBE station = scene.placeStation();
            for (int capacity : List.of(1, 5, AuctionPackingStationBE.MAX_QUEUE_SIZE))
                TestPlayers.withConfig(Config.PACKING_STATION_CAPACITY, capacity, () -> {
                    while (station.packageCount() < capacity)
                        helper.assertTrue(station.tryEnqueue(plainBox()), "a free place must take a package");
                    helper.assertTrue(station.isFull(), "the station must be full at its capacity");
                    helper.assertFalse(station.tryEnqueue(plainBox()), "a full station must refuse packages");
                });

            // Lowering the setting afterwards must not cost anybody a package.
            TestPlayers.withConfig(Config.PACKING_STATION_CAPACITY, 2, () -> {
                helper.assertValueEqual(station.packageCount(), AuctionPackingStationBE.MAX_QUEUE_SIZE, "packages");
                helper.assertFalse(station.tryEnqueue(plainBox()), "an overfull station must refuse packages");
                helper.assertFalse(station.getExposedHandler().extractItem(60, 1, false).isEmpty(),
                        "packages beyond the capacity must stay reachable");
            });
            emptyStation(station);
        }
        helper.succeed();
    }

    /** Belts and arms may collect packages, but nobody may smuggle one in. */
    @GameTest(template = EMPTY)
    public static void stationOnlyGivesPackagesAway(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            AuctionPackingStationBE station = scene.placeStation();
            station.tryEnqueue(plainBox());
            for (Direction side : Direction.values()) {
                IItemHandler handler = scene.level.getCapability(Capabilities.ItemHandler.BLOCK,
                        helper.absolutePos(STATION), side);
                helper.assertTrue(handler != null, "the station must be accessible from " + side);
                helper.assertFalse(handler.isItemValid(1, plainBox()), "nothing is valid from outside");
                helper.assertValueEqual(handler.insertItem(1, plainBox(), false).getCount(), 1, "refused packages");
                helper.assertFalse(handler.extractItem(0, 1, true).isEmpty(), "the package must be visible");
            }
            helper.assertValueEqual(station.packageCount(), 1, "packages after trying all sides");
            helper.assertTrue(station.getExposedHandler().extractItem(0, 64, false)
                    .is(ModItems.AUCTION_PACKAGE.get()), "the package must come out");
            helper.assertValueEqual(station.packageCount(), 0, "packages left");

            ArmInteractionPointType arm = ArmInteractionPointType.getPrimaryType(scene.level,
                    helper.absolutePos(STATION), helper.getBlockState(STATION));
            helper.assertTrue(arm != null, "mechanical arms must be able to target the station");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void hopperEmptiesTheStation(GameTestHelper helper) {
        BlockPos hopper = new BlockPos(3, 1, 3);
        helper.setBlock(hopper, Blocks.HOPPER);
        helper.setBlock(hopper.above(), ModBlocks.AUCTION_PACKING_STATION.get());
        AuctionPackingStationBE station = helper.getBlockEntity(hopper.above());
        station.tryEnqueue(plainBox());
        helper.succeedWhen(() -> {
            helper.assertContainerContains(hopper, ModItems.AUCTION_PACKAGE.get());
            helper.assertValueEqual(station.packageCount(), 0, "packages left in the station");
        });
    }

    @GameTest(template = EMPTY)
    public static void brokenStationDropsItsPackages(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.AUCTION_PACKING_STATION.get());
        AuctionPackingStationBE station = helper.getBlockEntity(pos);
        for (int i = 0; i < 3; i++)
            station.tryEnqueue(plainBox());
        helper.setBlock(pos, Blocks.AIR);
        // Create turns dropped packages into package entities on the following tick.
        helper.succeedWhen(() -> helper.assertValueEqual(
                helper.getEntities(AllEntityTypes.PACKAGE.get()).size(), 3, "packages on the ground"));
    }

    @GameTest(template = EMPTY)
    public static void stationTellsGogglesAboutItsQueue(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            AuctionPackingStationBE station = scene.placeStation();
            ItemStack box = plainBox();
            PackageItem.addAddress(box, "alice");
            station.tryEnqueue(box);

            List<Component> lines = new ArrayList<>();
            helper.assertTrue(station.addToGoggleTooltip(lines, false), "goggles must show the tooltip");
            List<String> keys = lines.stream().flatMap(line -> TestPlayers.keysOf(line).stream()).toList();
            TestPlayers.assertTranslated(helper, keys);
            String prefix = "gui.create_hammer_bid.goggles.packing_station";
            helper.assertValueEqual(keys, List.of(prefix, prefix + ".queue", prefix + ".entry"), "goggle lines");
            emptyStation(station);
        }
        helper.succeed();
    }

    /** Older versions saved eight slots; loading them must not shrink the station. */
    @GameTest(template = EMPTY)
    public static void stationQueueSurvivesASave(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            AuctionPackingStationBE station = scene.placeStation();
            station.tryEnqueue(plainBox());
            station.tryEnqueue(plainBox());
            CompoundTag saved = station.saveWithoutMetadata(scene.level.registryAccess());
            saved.getCompound("Queue").putInt("Size", 8);

            emptyStation(station);
            station.loadWithComponents(saved, scene.level.registryAccess());
            helper.assertValueEqual(station.packageCount(), 2, "packages after loading");
            helper.assertValueEqual(station.getQueue().getSlots(), AuctionPackingStationBE.MAX_QUEUE_SIZE, "slots");
            emptyStation(station);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void salesWaitForASpaceInTheStation(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            AuctionPackingStationBE station = scene.placeStation();
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);
            TestPlayers.withConfig(Config.PACKING_STATION_CAPACITY, 1, () -> {
                station.tryEnqueue(plainBox());
                scene.manager.endAuction(scene.server, auction);
                helper.assertValueEqual(auction.state, AuctionState.SOLD, "state while the station is full");
                helper.assertTrue(scene.reloadManager().hasPendingPackages(auction.displayCasePos),
                        "the held package must be in the save file");
                scene.tickCase();
                helper.assertTrue(scene.displayCase().isDisplayLocked(), "a full station keeps the case locked");

                station.getExposedHandler().extractItem(0, 1, false);
                scene.tickCase();
                AuctionPackageData packed = station.getQueue().getStackInSlot(0)
                        .get(ModDataComponents.AUCTION_PACKAGE_DATA.get());
                helper.assertTrue(packed != null && packed.auctionId().equals(auction.auctionId),
                        "the sold item must follow as soon as there is room");
                helper.assertFalse(scene.displayCase().isDisplayLocked(), "the case must be free again");
                scene.assertGone(auction);
            });
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Auction Package
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void packageDescribesTheSale(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.join("alice");
            ItemStack box = sealedBox(scene, alice);
            helper.assertTrue(PackageItem.isPackage(box), "Create must accept it as a package");
            helper.assertValueEqual(PackageItem.getAddress(box), "alice", "address for the frogport network");
            helper.assertTrue(PackageItem.getContents(box).getStackInSlot(0).is(Items.NETHERITE_INGOT), "contents");

            AuctionPackageData data = box.get(ModDataComponents.AUCTION_PACKAGE_DATA.get());
            helper.assertValueEqual(data.winner(), alice.getUUID(), "winner");
            helper.assertValueEqual(data.winnerName(), "alice", "winner's name");
            helper.assertValueEqual(data.sellerName(), "seller", "seller's name");
            helper.assertValueEqual(data.finalPrice(), 10L, "final price");
            helper.assertTrue(data.paymentItem().is(Items.DIAMOND), "payment item");
            helper.assertValueEqual(scene.tooltip(box).stream().filter(key -> key.startsWith("tooltip")).toList(),
                    List.of("tooltip.package.winner", "tooltip.package.seller", "tooltip.package.price",
                            "tooltip.package.locked_hint"), "tooltip");
            scene.assertSurvives(box);
        }
        helper.succeed();
    }

    /** Create's packagers pick a random box for ordinary goods; ours must never be one of them. */
    @GameTest(template = EMPTY)
    public static void packagersNeverUseTheAuctionPackage(GameTestHelper helper) {
        PackageItem ours = ModItems.AUCTION_PACKAGE.get();
        helper.assertTrue(PackageStyles.ALL_BOXES.contains(ours), "Create must know the box");
        helper.assertFalse(PackageStyles.STANDARD_BOXES.contains(ours), "not among the standard boxes");
        helper.assertFalse(PackageStyles.RARE_BOXES.contains(ours), "not among the rare boxes");
        helper.assertFalse(PackageStyles.getDefaultBox().is(ours), "not the default box");
        helper.assertValueEqual(ours.getDescriptionId(), "item.create_hammer_bid.auction_package", "name");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void onlyTheWinnerOpensThePackage(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ItemStack prize = new ItemStack(Items.NETHERITE_INGOT);
            ServerPlayer alice = scene.join("alice");
            ServerPlayer thief = scene.join("thief");
            ItemStack box = sealedBox(scene, alice);

            helper.assertValueEqual(scene.use(thief, box, true), InteractionResult.FAIL, "opening it in the air");
            scene.assertTold(thief, "message.package.not_winner");
            helper.assertValueEqual(scene.sneakClick(thief, box, CASE), InteractionResult.FAIL,
                    "opening it on a block");
            scene.assertTold(thief, "message.package.not_winner");
            helper.assertValueEqual(count(thief, prize), 0, "prizes stolen");
            helper.assertTrue(thief.getMainHandItem() == box, "the package must stay closed");

            scene.use(alice, box.copy(), true);
            helper.assertValueEqual(count(alice, prize), 1, "prizes unpacked by the winner");
            helper.assertValueEqual(countItem(alice, box), 0, "packages left to the winner");

            scene.use(thief, plainBox(), true);
            helper.assertTrue(thief.getMainHandItem().isEmpty(), "a box without a sale opens for everybody");
        }
        helper.succeed();
    }

    /** Punching a package open would let anybody pick up the prize. */
    @GameTest(template = EMPTY)
    public static void sealedPackagesCannotBePunchedOpen(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer thief = scene.join("thief");
            PackageEntity sealed = placeBox(scene, sealedBox(scene, scene.join("alice")));
            sealed.hurt(scene.level.damageSources().playerAttack(thief), 100);
            sealed.hurt(scene.level.damageSources().explosion(null, null), 100);
            helper.assertTrue(sealed.isAlive(), "the sealed package must survive");
            helper.assertItemEntityNotPresent(Items.NETHERITE_INGOT, CASE, 6);
            sealed.discard();

            PackageEntity ordinary = placeBox(scene, plainBox());
            ordinary.hurt(scene.level.damageSources().playerAttack(thief), 100);
            helper.assertFalse(ordinary.isAlive(), "a package without a sale pops like any other");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Auction Ticket
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void ticketDescribesTheSale(GameTestHelper helper) {
        try (Scene scene = new Scene(helper)) {
            ServerPlayer alice = scene.joinWithDiamonds("alice", 64);
            Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
            scene.bid(alice, auction, 10);

            ItemStack ticket = AuctionTicketItem.create(auction);
            TicketData data = ticket.get(ModDataComponents.TICKET_DATA.get());
            helper.assertValueEqual(data.auctionId(), auction.auctionId, "auction");
            helper.assertValueEqual(data.winner(), alice.getUUID(), "winner");
            helper.assertValueEqual(data.sellerName(), "seller", "seller's name");
            helper.assertValueEqual(data.finalPrice(), 10L, "final price");
            helper.assertTrue(data.soldItem().is(Items.NETHERITE_INGOT), "sold item");
            helper.assertTrue(data.paymentItem().is(Items.DIAMOND), "payment item");
            helper.assertValueEqual(scene.tooltip(ticket), List.of("tooltip.ticket.item",
                    "item.minecraft.netherite_ingot", "tooltip.ticket.price", "item.minecraft.diamond",
                    "tooltip.ticket.seller", "tooltip.ticket.winner", "tooltip.ticket.claim_hint"), "tooltip");
            helper.assertTrue(scene.tooltip(ModItems.AUCTION_TICKET.get().getDefaultInstance()).isEmpty(),
                    "a blank ticket has nothing to tell");
            scene.assertSurvives(ticket);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------

    /** The box from the creative menu: ours, but without a sale behind it. */
    private static ItemStack plainBox() {
        return ModItems.AUCTION_PACKAGE.get().getDefaultInstance();
    }

    /** What the winner of an auction for the displayed netherite ingot receives. */
    private static ItemStack sealedBox(Scene scene, ServerPlayer winner) {
        winner.getInventory().add(new ItemStack(Items.DIAMOND, 10));
        Auction auction = scene.start(scene.join("seller"), new ItemStack(Items.DIAMOND), 10, 1);
        scene.bid(winner, auction, 10);
        return AuctionPackageItem.create(auction, auction.displayItem);
    }

    private static PackageEntity placeBox(Scene scene, ItemStack box) {
        Vec3 pos = scene.helper.absoluteVec(new Vec3(3.5, 1, 3.5));
        PackageEntity entity = new PackageEntity(scene.level, pos.x, pos.y, pos.z);
        entity.setBox(box);
        scene.level.addFreshEntity(entity);
        return entity;
    }

    private static void emptyStation(AuctionPackingStationBE station) {
        for (int slot = 0; slot < station.getQueue().getSlots(); slot++)
            station.getQueue().setStackInSlot(slot, ItemStack.EMPTY);
    }
}
