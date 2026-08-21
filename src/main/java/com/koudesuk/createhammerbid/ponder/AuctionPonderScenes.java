package com.koudesuk.createhammerbid.ponder;

import java.util.Optional;

import com.koudesuk.createhammerbid.blockentity.DraperyControllerBE;
import com.koudesuk.createhammerbid.item.data.SpecimenData;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModItems;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.decoration.slidingDoor.SlidingDoorBlock;
import com.simibubi.create.content.decoration.slidingDoor.SlidingDoorBlockEntity;
import com.simibubi.create.content.logistics.box.PackageEntity;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.EntityElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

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

    // ---- Containment Chamber -------------------------------------------------------------

    /**
     * The chamber schematic seen from a storyboard's point of view: the camera framing, every
     * position the containment chapters address, and the handful of moves they share. All five
     * containment scenes play on this one stage, so the player reads them as one place revisited
     * rather than five unrelated rooms.
     */
    private static final class Chamber {

        final CreateSceneBuilder scene;
        final SceneBuildingUtil util;

        /** Core in the west wall, door in the north wall - the two faces the camera starts on. */
        final BlockPos core, motor, doorLower, interiorCenter;
        final Vec3 coreFace, motorFace, doorFace, interiorVec;
        final Selection shell, motorSel, drive, doorSel, nearWalls;

        Chamber(SceneBuilder builder, SceneBuildingUtil util, String sceneId, String title) {
            this.scene = new CreateSceneBuilder(builder);
            this.util = util;

            scene.title(sceneId, title);
            scene.configureBasePlate(0, 0, 7);
            // 7x7x6 is far beyond the default frame; zoom out and drop the pivot so the whole
            // chamber fits on screen (Create's own large scenes use the same pair of calls).
            scene.scaleSceneView(0.75f);
            scene.setSceneOffsetY(-1f);

            core = util.grid().at(1, 3, 3);
            motor = util.grid().at(0, 3, 3);
            doorLower = util.grid().at(3, 2, 1);
            interiorCenter = util.grid().at(3, 3, 3);
            coreFace = util.vector().blockSurface(core, Direction.WEST);
            motorFace = util.vector().blockSurface(motor, Direction.WEST);
            doorFace = util.vector().blockSurface(doorLower, Direction.NORTH);
            interiorVec = util.vector().centerOf(interiorCenter);
            // The doorstep outside the door belongs to the shell section, or it is never revealed.
            shell = util.select().fromTo(1, 1, 1, 5, 5, 5).add(util.select().position(3, 1, 0));
            motorSel = util.select().position(0, 3, 3);
            // Speed has to reach the Core as well: it drives the shaft stub it renders and the
            // speed the rotation indicator reads. The Core itself is revealed with the shell.
            drive = util.select().fromTo(0, 3, 3, 1, 3, 3);
            doorSel = util.select().fromTo(3, 2, 1, 3, 3, 1);
            // The two wall planes the camera looks through, keeping the door and the Core.
            nearWalls = util.select().fromTo(1, 2, 1, 5, 4, 1)
                    .add(util.select().fromTo(1, 2, 1, 1, 4, 5))
                    .substract(doorSel)
                    .substract(util.select().position(1, 3, 3));

            scene.world().showSection(util.select().layer(0), Direction.UP);
            scene.idle(10);
        }

        void showChamber() {
            scene.world().showSection(shell, Direction.DOWN);
            scene.idle(15);
        }

        /**
         * Cuts the two camera-facing walls away, leaving the door and the Core standing.
         * <p>
         * Ponder buffers entities after every chunk layer and flushes them last, and every chunk
         * layer writes depth - Containment Glass included, because the depth test runs before
         * blending. A creature behind any block face is therefore discarded outright rather than
         * showing through, so the only way to actually demonstrate what happens inside the room
         * is to take the near side off. Chapter one shows the room whole; the chapters that put a
         * creature on stage show it in section.
         */
        void openCutaway() {
            scene.world().hideSection(nearWalls, Direction.NORTH);
            scene.idle(20);
        }

        /** Reveals the drive train, already turning at the given speed (0 for a dead shaft). */
        void showDrive(float rpm) {
            scene.world().setKineticSpeed(drive, rpm);
            scene.world().showSection(motorSel, Direction.EAST);
            scene.idle(15);
        }

        void setSpeed(float rpm) {
            scene.world().setKineticSpeed(drive, rpm);
            scene.effects().rotationSpeedIndicator(core);
            scene.idle(10);
        }

        /**
         * Slides the two-block door open or shut. Ponder's SchematicLevel keeps the block entity
         * across a state change but never refreshes its cached state, so the sliding animation
         * only starts once we hand the fresh state back to it.
         */
        void setDoorOpen(boolean open) {
            scene.world().modifyBlocks(doorSel, state -> {
                BlockState changed = state.setValue(DoorBlock.OPEN, open);
                return open ? changed.setValue(SlidingDoorBlock.VISIBLE, false) : changed;
            }, false);
            for (BlockPos pos : new BlockPos[] { doorLower, doorLower.above() })
                scene.world().modifyBlockEntity(pos, SlidingDoorBlockEntity.class,
                        be -> be.setBlockState(be.getLevel().getBlockState(pos)));
            if (!open) {
                // Let the panel finish sliding home before the plain block model takes over
                // again; in a live world the block entity does that itself, but only on the server.
                scene.idle(12);
                scene.world().modifyBlocks(doorSel, state -> state.setValue(SlidingDoorBlock.VISIBLE, true),
                        false);
            }
        }

        /**
         * A pig standing on top of the given grid cell. Ponder renders entities behind the
         * structure, so a creature overlapping any block is simply painted over by it - every
         * spawn and every walk here stays in open air.
         */
        ElementLink<EntityElement> spawnPig(int x, int y, int z, float yRot) {
            return scene.world().createEntity(level -> {
                LivingEntity entity = EntityType.PIG.create(level);
                Vec3 v = util.vector().topOf(util.grid().at(x, y, z));
                entity.setPos(v.x, v.y, v.z);
                entity.xo = v.x;
                entity.yo = v.y;
                entity.zo = v.z;
                entity.setYRot(yRot);
                entity.yRotO = yRot;
                face(entity, yRot);
                return entity;
            });
        }

        /** Walks southward one tick at a time so ponder's render lerp has something to work with. */
        void walk(ElementLink<EntityElement> entity, int steps, double dz) {
            for (int i = 0; i < steps; i++) {
                scene.world().modifyEntity(entity, e -> e.setPos(e.getX(), e.getY(), e.getZ() + dz));
                scene.idle(1);
            }
        }

        /** Ends a walk: freezes the walk animation and turns the creature towards the camera. */
        void settle(ElementLink<EntityElement> entity, float yRot) {
            scene.world().modifyEntity(entity, e -> {
                e.xo = e.getX();
                e.yo = e.getY();
                e.zo = e.getZ();
                e.setYRot(yRot);
                e.yRotO = yRot;
                if (e instanceof LivingEntity living)
                    face(living, yRot);
            });
        }

        /** The containment field the Core throws into the chamber while it is working. */
        void emitField(int cycles) {
            scene.effects().emitParticles(util.vector().centerOf(util.grid().at(2, 3, 3)),
                    scene.effects().particleEmitterWithinBlockSpace(ParticleTypes.PORTAL,
                            util.vector().of(0, 0, 0)),
                    3, cycles);
        }

        /** The puff of a capsule giving up under insufficient power. */
        void emitSmoke() {
            scene.effects().emitParticles(util.vector().centerOf(util.grid().at(2, 3, 3)),
                    scene.effects().particleEmitterWithinBlockSpace(ParticleTypes.LARGE_SMOKE,
                            util.vector().of(0, 0, 0)),
                    8, 10);
        }

        /** Points head and body the same way on both the current and previous tick, so nothing lerps. */
        private void face(LivingEntity entity, float yRot) {
            entity.yHeadRot = yRot;
            entity.yHeadRotO = yRot;
            entity.yBodyRot = yRot;
            entity.yBodyRotO = yRot;
        }
    }

    /** Chapter 1: what makes a chamber, and what rotational force buys inside it. */
    public static void containmentChamber(SceneBuilder builder, SceneBuildingUtil util) {
        Chamber stage = new Chamber(builder, util, "containment_chamber", "Building a Containment Chamber");
        CreateSceneBuilder scene = stage.scene;

        stage.showChamber();
        scene.overlay().showText(100)
                .attachKeyFrame()
                .pointAt(stage.interiorVec)
                .text("Any fully sealed room built from Containment Blocks forms a Containment Chamber");
        scene.idle(110);

        // The drive arrives dead: the chapter has to show what no rotation looks like before it
        // can show what rotation buys.
        stage.showDrive(0);
        scene.overlay().showText(100)
                .attachKeyFrame()
                .pointAt(stage.coreFace)
                .text("The Chamber Core is part of that shell, and takes power on the socket at its back");
        scene.idle(110);

        scene.overlay().showText(100)
                .attachKeyFrame()
                .colored(PonderPalette.RED)
                .pointAt(stage.motorFace)
                .text("With the shaft standing still nothing happens at all, the Core simply holds the capsule and waits");
        scene.idle(110);

        stage.setSpeed(32);
        scene.overlay().showText(100)
                .attachKeyFrame()
                .colored(PonderPalette.FAST)
                .pointAt(stage.motorFace)
                .text("The speed decides everything that follows");
        scene.idle(110);

        scene.overlay().showText(110)
                .attachKeyFrame()
                .pointAt(stage.interiorVec)
                .text("Higher speeds also stabilize larger chambers, 16 RPM handles a 3x3x3 interior, 256 RPM up to 11x11x11");
        scene.idle(120);

        scene.markAsFinished();
    }

    /** Chapter 2: getting exactly one creature inside and sealing it in. */
    public static void containmentSealing(SceneBuilder builder, SceneBuildingUtil util) {
        Chamber stage = new Chamber(builder, util, "containment_sealing",
                "Sealing a creature into the Containment Chamber");
        CreateSceneBuilder scene = stage.scene;

        stage.showChamber();
        stage.showDrive(32);
        stage.openCutaway();

        stage.setDoorOpen(true);
        scene.idle(10);
        scene.overlay().showText(90)
                .attachKeyFrame()
                .pointAt(stage.doorFace)
                .text("Open the Containment Door and lead a single creature inside");
        scene.idle(30);

        // From the doorstep straight to the middle, at one constant height and never inside a block.
        ElementLink<EntityElement> pig = stage.spawnPig(3, 1, 0, 180);
        scene.idle(10);
        stage.walk(pig, 24, 0.125);
        stage.settle(pig, 210);
        scene.idle(10);

        stage.setDoorOpen(false);
        scene.idle(15);
        scene.overlay().showText(100)
                .attachKeyFrame()
                .pointAt(stage.doorFace)
                .text("Shut it again\nthe chamber only counts as sealed while every door in the shell is closed");
        scene.idle(110);

        ElementLink<EntityElement> crowd = stage.spawnPig(4, 1, 4, 300);
        scene.idle(15);
        scene.overlay().showText(110)
                .attachKeyFrame()
                .colored(PonderPalette.RED)
                .pointAt(stage.interiorVec)
                .text("Only one creature may be sealed in. With a second one inside the Core refuses to start at all");
        scene.idle(120);
        scene.world().modifyEntity(crowd, Entity::discard);
        scene.idle(20);

        scene.markAsFinished();
    }

    /** Chapter 3: the capture itself, what it costs to get it wrong, and the way back out. */
    public static void containmentCapture(SceneBuilder builder, SceneBuildingUtil util) {
        Chamber stage = new Chamber(builder, util, "containment_capture",
                "Capturing and releasing a specimen");
        CreateSceneBuilder scene = stage.scene;

        stage.showChamber();
        stage.showDrive(32);
        stage.openCutaway();
        ElementLink<EntityElement> pig = stage.spawnPig(3, 1, 3, 210);
        scene.idle(15);

        scene.overlay().showControls(stage.coreFace, Pointing.RIGHT, 80)
                .rightClick()
                .withItem(new ItemStack(ModItems.ANDESITE_SPECIMEN_CAPSULE.get()));
        scene.overlay().showText(100)
                .attachKeyFrame()
                .pointAt(stage.coreFace)
                .text("Insert an empty Specimen Capsule into the Core to begin the capture");
        scene.idle(110);

        stage.emitField(40);
        scene.overlay().showControls(stage.coreFace, Pointing.RIGHT, 60)
                .withItem(AllItems.GOGGLES.asStack());
        scene.overlay().showText(100)
                .attachKeyFrame()
                .pointAt(stage.coreFace)
                .text("Engineer's Goggles report the chamber size, the volume the current speed can stabilize, and the containment progress");
        scene.idle(110);

        // Failure first, so a shattered capsule is a lesson rather than a surprise.
        stage.setSpeed(4);
        stage.emitSmoke();
        scene.overlay().showText(110)
                .attachKeyFrame()
                .colored(PonderPalette.RED)
                .pointAt(stage.coreFace)
                .text("Capture power is judged the moment the containment completes. Too slow, or the room too large, and the capsule shatters");
        scene.idle(120);

        stage.setSpeed(32);
        stage.emitField(40);
        scene.idle(45);
        scene.world().modifyEntity(pig, Entity::discard);
        scene.effects().indicateSuccess(stage.core);
        scene.idle(10);
        scene.overlay().showText(110)
                .attachKeyFrame()
                .colored(PonderPalette.GREEN)
                .pointAt(stage.coreFace)
                .text("With power to spare the creature is preserved into the capsule, unharmed\ntougher creatures need more RPM and better capsule tiers");
        scene.idle(120);

        scene.overlay().showText(110)
                .attachKeyFrame()
                .pointAt(stage.interiorVec)
                .text("Filled capsules can be put on show in an Auction Display Case, and auctioned like any other item");
        scene.idle(120);

        scene.overlay().showControls(stage.coreFace, Pointing.RIGHT, 80)
                .rightClick()
                .withItem(filledCapsule());
        scene.overlay().showText(110)
                .attachKeyFrame()
                .pointAt(stage.coreFace)
                .text("Insert a filled capsule instead and the Core releases the specimen back into the chamber, unharmed");
        scene.idle(45);
        stage.emitField(20);
        stage.spawnPig(3, 1, 3, 150);
        scene.idle(75);

        scene.markAsFinished();
    }

    /** Chapter 4: the four capsule tiers and the arithmetic of capture power. */
    public static void specimenCapsule(SceneBuilder builder, SceneBuildingUtil util) {
        Chamber stage = new Chamber(builder, util, "specimen_capsule",
                "Specimen Capsule tiers and capture power");
        CreateSceneBuilder scene = stage.scene;

        stage.showChamber();
        stage.showDrive(32);
        scene.effects().rotationSpeedIndicator(stage.core);

        scene.overlay().showControls(stage.coreFace, Pointing.RIGHT, 60)
                .rightClick()
                .withItem(new ItemStack(ModItems.ANDESITE_SPECIMEN_CAPSULE.get()));
        scene.overlay().showText(110)
                .attachKeyFrame()
                .pointAt(stage.coreFace)
                .text("Specimen Capsules come in four tiers\nAndesite, Brass, Sturdy and Netherite\nmultiplying the shaft speed by 1x, 1.5x, 2x and 3x");
        scene.idle(120);

        scene.overlay().showText(110)
                .attachKeyFrame()
                .pointAt(stage.interiorVec)
                .text("Every creature has a containment difficulty in RPM:\nlivestock 16, common mobs 32, brutes 64, elder guardians 128, bosses 256");
        scene.idle(120);

        scene.effects().rotationSpeedIndicator(stage.core);
        scene.overlay().showText(110)
                .attachKeyFrame()
                .pointAt(stage.coreFace)
                .text("Capture power is shaft speed times the capsule multiplier, and it is judged when the containment completes - not when it starts");
        scene.idle(120);

        scene.markAsFinished();
    }

    /** Chapter 5: the three outcomes that set capsules apart - shattering, bosses, over-compression. */
    public static void specimenLimits(SceneBuilder builder, SceneBuildingUtil util) {
        Chamber stage = new Chamber(builder, util, "specimen_limits",
                "Shattered capsules, bosses and over-compression");
        CreateSceneBuilder scene = stage.scene;

        stage.showChamber();
        stage.showDrive(4);

        scene.effects().rotationSpeedIndicator(stage.core);
        stage.emitSmoke();
        scene.overlay().showText(110)
                .attachKeyFrame()
                .colored(PonderPalette.RED)
                .pointAt(stage.coreFace)
                .text("If the capture power falls short when the process completes, the capsule shatters and is lost; a breached wall merely stops the process and keeps it");
        scene.idle(120);

        stage.setSpeed(64);
        scene.overlay().showControls(stage.coreFace, Pointing.RIGHT, 60)
                .rightClick()
                .withItem(new ItemStack(ModItems.NETHERITE_SPECIMEN_CAPSULE.get()));
        scene.overlay().showText(110)
                .attachKeyFrame()
                .pointAt(stage.coreFace)
                .text("Boss-class creatures like the Warden, Wither and Ender Dragon can only be held by Netherite Capsules");
        scene.idle(120);

        stage.setSpeed(256);
        stage.emitField(30);
        scene.overlay().showText(110)
                .attachKeyFrame()
                .colored(PonderPalette.BLUE)
                .pointAt(stage.interiorVec)
                .text("Containing at four times the creature's required RPM over-compresses the specimen: it becomes the centrepiece of any auction, and its capsule is marked with a shifting rainbow");
        scene.idle(120);

        scene.markAsFinished();
    }

    /** A capsule that already holds a pig, so the release step shows the occupied capsule art. */
    private static ItemStack filledCapsule() {
        ItemStack stack = new ItemStack(ModItems.ANDESITE_SPECIMEN_CAPSULE.get());
        stack.set(ModDataComponents.SPECIMEN_DATA.get(), new SpecimenData(
                ResourceLocation.withDefaultNamespace("pig"), new CompoundTag(), Optional.empty(), false,
                Optional.empty()));
        return stack;
    }
}
