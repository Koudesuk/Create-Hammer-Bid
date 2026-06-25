package com.koudesuk.createhammerbid.ponder;

import com.koudesuk.createhammerbid.blockentity.DraperyControllerBE;
import com.koudesuk.createhammerbid.registry.ModItems;
import com.simibubi.create.content.logistics.box.PackageEntity;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Ponder storyboards. Text is written inline for ponder's editing mode; the shipped lang files
 * carry the same lines under {@code create_hammer_bid.ponder.<scene>.text_<n>} (numbered in the
 * order the showText calls execute - keep both in sync). Text panels stay in ponder's side column
 * (no placeNearTarget) so they never cover the structure, while each pointer line ends exactly on
 * the block it describes.
 */
public class AuctionPonderScenes {

    public static void auctionBasics(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("auction_basics", "Auctioning items with the Auction Display Case");
        scene.configureBasePlate(0, 0, 5);
        scene.world().showSection(util.select().layer(0), Direction.UP);
        scene.idle(10);

        BlockPos casePos = util.grid().at(2, 1, 2);
        BlockPos stationPos = util.grid().at(3, 1, 2);
        Selection caseSel = util.select().position(2, 1, 2);
        Selection stationSel = util.select().position(3, 1, 2);

        scene.world().showSection(caseSel, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(100)
                .attachKeyFrame()
                .pointAt(util.vector().topOf(casePos))
                .text("The Auction Display Case puts an item up for everyone to bid on");
        scene.idle(110);

        scene.world().showSection(stationSel, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(110)
                .attachKeyFrame()
                .pointAt(util.vector().topOf(stationPos))
                .text("Before anything can go on display, an Auction Packing Station needs to touch the case");
        scene.idle(120);

        scene.overlay().showControls(util.vector().blockSurface(casePos, Direction.WEST), Pointing.LEFT, 80)
                .rightClick()
                .withItem(new ItemStack(ModItems.AUCTIONEER_LEDGER.get()));
        scene.overlay().showText(110)
                .attachKeyFrame()
                .pointAt(util.vector().blockSurface(casePos, Direction.WEST))
                .text("Holding an Auctioneer Ledger, the seller chooses the payment item, the price and how long the auction runs");
        scene.idle(120);

        scene.overlay().showControls(util.vector().blockSurface(casePos, Direction.NORTH), Pointing.RIGHT, 80)
                .rightClick()
                .withItem(new ItemStack(ModItems.BIDDER_PADDLE.get()));
        scene.overlay().showText(110)
                .pointAt(util.vector().blockSurface(casePos, Direction.NORTH))
                .text("Bidders join in with a registered Bidder Paddle. Their payment is held in escrow the moment they place a bid");
        scene.idle(120);

        scene.overlay().showText(120)
                .attachKeyFrame()
                .colored(PonderPalette.GREEN)
                .pointAt(util.vector().topOf(stationPos))
                .text("When time runs out, the prize is sealed into a golden Auction Package inside the station");
        scene.idle(130);

        scene.overlay().showText(130)
                .pointAt(util.vector().blockSurface(stationPos, Direction.EAST))
                .text("Funnels and belts can then ship it away. Frogports deliver it by the winner's name, and only the winner can open it");
        scene.idle(140);

        scene.markAsFinished();
    }

    public static void vaultCard(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("vault_card", "Paying with the Vault Account Card");
        scene.configureBasePlate(0, 0, 5);
        scene.world().showSection(util.select().layer(0), Direction.UP);
        scene.idle(10);

        BlockPos vaultPos = util.grid().at(2, 1, 2);
        scene.world().showSection(util.select().position(2, 1, 2), Direction.DOWN);
        scene.idle(15);

        scene.overlay().showText(100)
                .attachKeyFrame()
                .pointAt(util.vector().topOf(vaultPos))
                .text("The Vault Account Card lets you pay for auctions straight out of an Item Vault");
        scene.idle(110);

        scene.overlay().showControls(util.vector().blockSurface(vaultPos, Direction.WEST), Pointing.LEFT, 80)
                .rightClick()
                .whileSneaking()
                .withItem(new ItemStack(ModItems.VAULT_ACCOUNT_CARD.get()));
        scene.overlay().showText(100)
                .attachKeyFrame()
                .pointAt(util.vector().blockSurface(vaultPos, Direction.WEST))
                .text("Sneak + right-click an Item Vault to bind the card to it");
        scene.idle(110);

        scene.overlay().showText(110)
                .attachKeyFrame()
                .colored(PonderPalette.GREEN)
                .pointAt(util.vector().topOf(vaultPos))
                .text("Choose the card as your payment source when bidding. Escrowed payments and refunds will then move in and out of the bound vault on their own");
        scene.idle(120);

        scene.overlay().showText(110)
                .colored(PonderPalette.RED)
                .pointAt(util.vector().topOf(vaultPos))
                .text("Keep in mind that a vault only serves one owner, and it has to stay loaded. Otherwise the card will show it as Offline");
        scene.idle(120);

        scene.markAsFinished();
    }

    public static void packingStation(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("packing_station", "Shipping prizes with the Auction Packing Station");
        scene.configureBasePlate(0, 0, 5);
        scene.world().showSection(util.select().layer(0), Direction.UP);
        scene.idle(10);

        BlockPos casePos = util.grid().at(2, 1, 2);
        BlockPos stationPos = util.grid().at(3, 1, 2);

        scene.world().showSection(util.select().position(2, 1, 2), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(100)
                .attachKeyFrame()
                .colored(PonderPalette.RED)
                .pointAt(util.vector().topOf(casePos))
                .text("A Display Case on its own refuses to take any items. It needs a Packing Station first");
        scene.idle(110);

        scene.world().showSection(util.select().position(3, 1, 2), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(100)
                .attachKeyFrame()
                .pointAt(util.vector().topOf(stationPos))
                .text("The station can attach to any face of the case. Sides, top or bottom all work just fine");
        scene.idle(110);

        scene.overlay().showText(110)
                .attachKeyFrame()
                .colored(PonderPalette.GREEN)
                .pointAt(util.vector().topOf(stationPos))
                .text("Every finished auction seals its prize into a golden Auction Package inside the station's queue");
        scene.idle(120);

        scene.overlay().showText(110)
                .colored(PonderPalette.RED)
                .pointAt(util.vector().topOf(stationPos))
                .text("The queue only holds a limited number of packages (8 by default). While every attached station is full, the case above stays locked");
        scene.idle(120);

        scene.overlay().showText(110)
                .pointAt(util.vector().blockSurface(stationPos, Direction.EAST))
                .text("Funnels and Mechanical Arms can pull packages out, but nothing can ever be pushed in from outside");
        scene.idle(120);

        scene.overlay().showText(110)
                .pointAt(util.vector().topOf(stationPos))
                .text("Breaking the station simply drops its packages. They stay sealed, safe from prying hands");
        scene.idle(120);

        scene.markAsFinished();
    }

    public static void auctionPackage(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("auction_package", "Delivering the Auction Package");
        scene.configureBasePlate(0, 0, 5);
        scene.world().showSection(util.select().layer(0), Direction.UP);
        scene.idle(10);

        scene.world().createEntity(level -> PackageEntity.fromItemStack(level,
                util.vector().centerOf(2, 1, 2), new ItemStack(ModItems.AUCTION_PACKAGE.get())));
        scene.idle(15);

        scene.overlay().showText(100)
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(2, 1, 2))
                .text("The Packing Station seals every won auction into an Auction Package, addressed to the winner");
        scene.idle(110);

        scene.overlay().showText(110)
                .pointAt(util.vector().centerOf(2, 1, 2))
                .text("It rides belts, chutes, chain conveyors and Frogports like any other Create package");
        scene.idle(120);

        scene.overlay().showText(110)
                .attachKeyFrame()
                .colored(PonderPalette.GREEN)
                .pointAt(util.vector().centerOf(2, 1, 2))
                .text("A Frogport named after the winner will collect their package all by itself");
        scene.idle(120);

        scene.overlay().showText(110)
                .colored(PonderPalette.RED)
                .pointAt(util.vector().centerOf(2, 1, 2))
                .text("Only the winner can unwrap it. Punches, arrows and explosions won't even scratch it");
        scene.idle(120);

        scene.overlay().showText(110)
                .pointAt(util.vector().centerOf(2, 1, 2))
                .text("The Auction Ticket handed out after the sale serves as the receipt of the purchase");
        scene.idle(120);

        scene.markAsFinished();
    }

    public static void draperySetup(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("drapery_setup", "Hanging an Auction Drapery");
        scene.configureBasePlate(0, 0, 7);
        scene.world().showSection(util.select().layer(0), Direction.UP);
        scene.idle(10);

        Selection rail = util.select().fromTo(0, 5, 3, 5, 5, 3);
        Selection carriages = util.select().fromTo(2, 4, 3, 3, 4, 3);
        BlockPos railTip = util.grid().at(0, 5, 3);
        BlockPos leftCarriage = util.grid().at(2, 4, 3);
        BlockPos curtainMid = util.grid().at(2, 2, 3);

        scene.world().showSection(rail, Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(carriages, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(120)
                .attachKeyFrame()
                .pointAt(util.vector().topOf(railTip))
                .text("Mount two downward Gantry Carriages on a Gantry Shaft rail whose two halves run outward in opposite directions");
        scene.idle(130);

        scene.overlay().showControls(util.vector().blockSurface(leftCarriage, Direction.DOWN), Pointing.UP, 80)
                .rightClick()
                .withItem(new ItemStack(ModItems.AUCTION_DRAPERY_4_WIDE.get()));
        scene.overlay().showText(120)
                .attachKeyFrame()
                .pointAt(util.vector().blockSurface(leftCarriage, Direction.DOWN))
                .text("Right-click the underside of a carriage with a Drapery Kit. One click hangs the whole curtain, as wide as the kit");
        scene.idle(130);

        scene.world().showSection(util.select().position(1, 1, 3), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(110)
                .pointAt(util.vector().centerOf(2, 2, 3))
                .text("The curtain drops from the carriages down to the first obstruction, so its height fits the gap on its own");
        scene.idle(120);

        scene.overlay().showText(120)
                .attachKeyFrame()
                .colored(PonderPalette.GREEN)
                .pointAt(util.vector().topOf(leftCarriage))
                .text("Power the Gantry to slide the carriages apart and the curtain parts down the middle. Reverse it to draw the curtain closed");
        scene.idle(130);

        scene.overlay().showText(110)
                .colored(PonderPalette.RED)
                .pointAt(util.vector().centerOf(curtainMid))
                .text("Break the curtain to get the kit back. It remembers both its colour and its width");
        scene.idle(120);

        scene.markAsFinished();
    }

    public static void draperyColor(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("drapery_color", "Recolouring an Auction Drapery");
        scene.configureBasePlate(0, 0, 7);
        scene.world().showSection(util.select().layer(0), Direction.UP);
        scene.idle(10);

        BlockPos controllerPos = util.grid().at(1, 1, 3);
        BlockPos curtainMid = util.grid().at(2, 2, 3);
        Selection above = util.select().fromTo(0, 4, 3, 5, 5, 3).add(util.select().position(1, 1, 3));

        scene.world().showSection(above, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(100)
                .attachKeyFrame()
                .pointAt(util.vector().centerOf(curtainMid))
                .text("Every Drapery starts out white, but it does not have to stay that way");
        scene.idle(110);

        scene.overlay().showControls(util.vector().blockSurface(curtainMid, Direction.SOUTH), Pointing.UP, 80)
                .rightClick()
                .withItem(new ItemStack(Items.CYAN_DYE));
        scene.overlay().showText(110)
                .attachKeyFrame()
                .pointAt(util.vector().blockSurface(curtainMid, Direction.SOUTH))
                .text("Right-click the hung curtain with any of the 16 dyes to recolour it on the spot");
        scene.idle(45);
        scene.world().modifyBlockEntity(controllerPos, DraperyControllerBE.class, be -> be.setColor(DyeColor.CYAN));
        scene.idle(75);

        scene.overlay().showText(120)
                .colored(PonderPalette.GREEN)
                .pointAt(util.vector().centerOf(curtainMid))
                .text("That costs just the one dye. Take the curtain down and its kit keeps the new colour for next time");
        scene.idle(130);

        scene.markAsFinished();
    }
}
