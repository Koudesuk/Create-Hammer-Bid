package com.koudesuk.createhammerbid.gametest;

import static com.koudesuk.createhammerbid.gametest.TestPlayers.LARGE;

import java.util.List;
import java.util.UUID;

import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.block.DraperyHeadBlock;
import com.koudesuk.createhammerbid.block.DraperySide;
import com.koudesuk.createhammerbid.block.DraperyStructure;
import com.koudesuk.createhammerbid.blockentity.DraperyControllerBE;
import com.koudesuk.createhammerbid.blockentity.DraperyHeadBE;
import com.koudesuk.createhammerbid.item.data.DraperyColorData;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModItems;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.gantry.GantryCarriageBlock;
import com.simibubi.create.content.kinetics.gantry.GantryShaftBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Auction Drapery: kits, curtains and the gantry that opens them. The rails run just below the
 * ceiling of the test area, which leaves twelve free rows under the two carriages.
 */
@GameTestHolder(CreateHammerBid.MODID)
@PrefixGameTestTemplate(false)
public final class DraperyGameTests {
    /** The carriage on the west (or north) side; its partner hangs right next to it. */
    private static final BlockPos CARRIAGE = new BlockPos(8, 13, 4);
    private static final BlockPos HEAD = CARRIAGE.below();
    private static final int FREE_ROWS = 12;

    private DraperyGameTests() {}

    // ------------------------------------------------------------------------
    // Hanging a curtain
    // ------------------------------------------------------------------------

    @GameTest(template = LARGE)
    public static void everyKitHangsItsCurtain(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            ServerPlayer player = join(players, Direction.SOUTH);
            for (int width = 4; width <= 14; width += 2) {
                buildRails(helper, width, Direction.Axis.X);
                ItemStack kits = new ItemStack(ModItems.getDraperyKit(width), 2);
                helper.assertValueEqual(hang(players, player, kits), InteractionResult.SUCCESS, width + " wide kit");
                helper.assertValueEqual(kits.getCount(), 1, "kits left in the hand");

                DraperyControllerBE curtain = curtain(helper);
                helper.assertValueEqual(curtain.getWidth(), width, "width");
                helper.assertValueEqual(curtain.getHeight(), Config.MAX_DRAPERY_HEIGHT.getDefault(), "height");
                helper.assertValueEqual(curtain.getColor(), DyeColor.WHITE, "colour of a plain kit");
                assertComplete(helper, curtain);
                for (DraperySide side : DraperySide.values()) {
                    BlockState head = helper.getLevel().getBlockState(curtain.getClosedHeadPos(side));
                    helper.assertTrue(head.is(ModBlocks.DRAPERY_HEAD.get())
                            && head.getValue(DraperyHeadBlock.SIDE) == side, side + " head of the closed curtain");
                }
                takeDown(helper, curtain);
                clearRails(helper, width, Direction.Axis.X);
            }
            helper.assertTrue(players.hasAdvancement(player, "setting_the_stage"), "advancement");
        }
        helper.succeed();
    }

    /** The curtain faces the player, whichever way the rails run and whichever carriage was clicked. */
    @GameTest(template = LARGE)
    public static void curtainsFaceThePlayer(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            for (Direction front : Direction.Plane.HORIZONTAL) {
                Direction.Axis axis = front.getClockWise().getAxis();
                BlockPos partner = CARRIAGE.relative(Direction.fromAxisAndDirection(axis,
                        Direction.AxisDirection.POSITIVE));
                ServerPlayer player = join(players, front);
                buildRails(helper, 4, axis);
                for (BlockPos clicked : List.of(CARRIAGE, partner)) {
                    ItemStack kit = new ItemStack(ModItems.getDraperyKit(4));
                    helper.assertValueEqual(players.click(player, kit, clicked, Direction.DOWN, false),
                            InteractionResult.SUCCESS, "hanging it from the " + front);
                    DraperyControllerBE curtain = curtain(helper);
                    helper.assertValueEqual(curtain.getFacing(), front, "front of the curtain");
                    assertComplete(helper, curtain);
                    takeDown(helper, curtain);
                }
                clearRails(helper, 4, axis);
                players.leave(player);
            }
        }
        helper.succeed();
    }

    /** As long as possible, but no longer than the config allows. */
    @GameTest(template = LARGE)
    public static void curtainsFillTheRoomBelow(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            ServerPlayer player = join(players, Direction.SOUTH);
            buildRails(helper, 4, Direction.Axis.X);
            helper.setBlock(HEAD.below(FREE_ROWS), Blocks.STONE); // below the test structure is one more row of air
            for (int limit : new int[] {6, 16})
                TestPlayers.withConfig(Config.MAX_DRAPERY_HEIGHT, limit, () -> {
                    hang(players, player, new ItemStack(ModItems.getDraperyKit(4)));
                    helper.assertValueEqual(curtain(helper).getHeight(), Math.min(limit, FREE_ROWS),
                            "height with a limit of " + limit);
                    takeDown(helper, curtain(helper));
                });
            helper.setBlock(HEAD.below(4), Blocks.STONE);
            hang(players, player, new ItemStack(ModItems.getDraperyKit(4)));
            helper.assertValueEqual(curtain(helper).getHeight(), 4, "height above an obstacle");
            helper.assertBlockPresent(Blocks.STONE, HEAD.below(4));
        }
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void kitsExplainWhatIsMissing(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            ServerPlayer player = join(players, Direction.SOUTH);
            helper.setBlock(CARRIAGE, Blocks.STONE);
            assertRefused(players, player, 4, Direction.DOWN, "click_left_carriage");

            buildRails(helper, 4, Direction.Axis.X);
            assertRefused(players, player, 4, Direction.SOUTH, "click_left_carriage");
            assertRefused(players, player, 6, Direction.DOWN, "invalid_rails");
            for (BlockPos obstacle : List.of(HEAD.west(2), HEAD.east(3))) {
                helper.setBlock(obstacle, Blocks.STONE);
                assertRefused(players, player, 4, Direction.DOWN, "head_clearance");
                helper.setBlock(obstacle, Blocks.AIR);
            }
            helper.setBlock(HEAD, Blocks.STONE);
            assertRefused(players, player, 4, Direction.DOWN, "width_blocked");
            helper.setBlock(HEAD, Blocks.AIR);
            helper.setBlock(HEAD.below(), Blocks.STONE);
            assertRefused(players, player, 4, Direction.DOWN, "height_blocked");
            helper.setBlock(HEAD.below(), Blocks.AIR);
            helper.setBlock(CARRIAGE.east(), Blocks.AIR);
            assertRefused(players, player, 4, Direction.DOWN, "needs_two_carriages");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Colours
    // ------------------------------------------------------------------------

    @GameTest(template = LARGE)
    public static void dyesColourTheWholeCurtain(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            ServerPlayer player = join(players, Direction.SOUTH);
            DraperyControllerBE curtain = hangCurtain(players, player, DyeColor.WHITE);
            ItemStack red = new ItemStack(DyeItem.byColor(DyeColor.RED), 3);
            players.click(player, red, HEAD.below(3));
            helper.assertValueEqual(curtain.getColor(), DyeColor.RED, "colour after dyeing a part");
            helper.assertValueEqual(red.getCount(), 2, "dyes left");
            players.click(player, red, HEAD);
            helper.assertValueEqual(red.getCount(), 2, "the same colour again costs nothing");
            helper.assertTrue(players.hasAdvancement(player, "dye_another_day"), "advancement");

            players.click(player, new ItemStack(Items.STICK), HEAD);
            helper.assertValueEqual(curtain.getColor(), DyeColor.RED, "colour after a click with a stick");
            player.setGameMode(GameType.CREATIVE);
            ItemStack blue = new ItemStack(DyeItem.byColor(DyeColor.BLUE));
            players.click(player, blue, HEAD);
            helper.assertValueEqual(curtain.getColor(), DyeColor.BLUE, "colour after dyeing a head");
            helper.assertValueEqual(blue.getCount(), 1, "dyes are free in creative mode");
        }
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void kitsRememberTheirColour(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            ItemStack kit = kit(DyeColor.PURPLE);
            helper.assertValueEqual(players.tooltip(kit), List.of("color.minecraft.purple"), "tooltip of a dyed kit");
            helper.assertValueEqual(players.tooltip(kit(DyeColor.WHITE)), List.of("color.minecraft.white"),
                    "tooltip of a plain kit");
            players.assertSurvives(kit);

            DraperyControllerBE curtain = hangCurtain(players, join(players, Direction.SOUTH), DyeColor.PURPLE);
            helper.assertValueEqual(curtain.getColor(), DyeColor.PURPLE, "colour of the curtain");
            BlockPos part = helper.absolutePos(HEAD.below(2));
            ItemStack picked = ModBlocks.DRAPERY_PART.get().getCloneItemStack(helper.getLevel(), part,
                    helper.getLevel().getBlockState(part));
            helper.assertTrue(ItemStack.matches(picked, kit), "pick block must return the kit");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Taking it down
    // ------------------------------------------------------------------------

    @GameTest(template = LARGE)
    public static void brokenCurtainsReturnTheirKit(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            ServerPlayer player = join(players, Direction.SOUTH);
            for (GameType mode : List.of(GameType.SURVIVAL, GameType.CREATIVE))
                for (int target = 0; target < 3; target++) {
                    DraperyControllerBE curtain = hangCurtain(players, player, DyeColor.RED);
                    BlockPos broken = List.of(curtain.getBlockPos(), helper.absolutePos(HEAD),
                            helper.absolutePos(HEAD.below(2))).get(target);
                    player.setGameMode(mode);
                    player.gameMode.destroyBlock(broken);
                    player.setGameMode(GameType.SURVIVAL);
                    assertNoCurtain(helper);

                    List<ItemEntity> drops = helper.getEntities(EntityType.ITEM);
                    helper.assertValueEqual(drops.size(), mode == GameType.SURVIVAL ? 1 : 0, "drops in " + mode);
                    for (ItemEntity drop : drops) {
                        helper.assertTrue(ItemStack.matches(drop.getItem(), kit(DyeColor.RED)), "the dyed kit");
                        drop.discard();
                    }
                }
        }
        helper.succeed();
    }

    /** Pistons, explosions or commands may take out one block; the rest must not stay behind. */
    @GameTest(template = LARGE)
    public static void replacedBlocksTakeTheCurtainDown(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            hangCurtain(players, join(players, Direction.SOUTH), DyeColor.WHITE);
            helper.setBlock(HEAD.below(2), Blocks.STONE);
            assertNoCurtain(helper);
            helper.assertBlockPresent(Blocks.STONE, HEAD.below(2));
            helper.assertEntitiesPresent(EntityType.ITEM, 0);
        }
        helper.succeed();
    }

    /** The same if nobody noticed the loss, as after a chunk was damaged. */
    @GameTest(template = LARGE, timeoutTicks = 120)
    public static void damagedCurtainsDisappear(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            hangCurtain(players, join(players, Direction.SOUTH), DyeColor.WHITE);
        }
        DraperyStructure.suppressCallbacks(() -> {
            helper.setBlock(HEAD.below(2), Blocks.AIR);
            return null;
        });
        helper.succeedWhen(() -> assertNoCurtain(helper));
    }

    @GameTest(template = LARGE)
    public static void lostHeadsDisappear(GameTestHelper helper) {
        BlockPos lost = new BlockPos(5, 1, 4);
        helper.setBlock(lost, ModBlocks.DRAPERY_HEAD.get());
        DraperyHeadBE head = helper.getBlockEntity(lost);
        head.initialize(helper.absolutePos(lost.east()), UUID.randomUUID());
        helper.succeedWhen(() -> helper.assertBlockPresent(Blocks.AIR, lost));
    }

    // ------------------------------------------------------------------------
    // The hanging curtain
    // ------------------------------------------------------------------------

    @GameTest(template = LARGE)
    public static void curtainsStopNobody(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            hangCurtain(players, join(players, Direction.SOUTH), DyeColor.WHITE);
            for (int row = 0; row < 3; row++) {
                BlockPos pos = helper.absolutePos(HEAD.below(row));
                BlockState state = helper.getLevel().getBlockState(pos);
                helper.assertTrue(state.getCollisionShape(helper.getLevel(), pos).isEmpty(), "players walk through");
                helper.assertFalse(state.getShape(helper.getLevel(), pos).isEmpty(), "but can click it");
            }
        }
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void curtainsSurviveASave(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            DraperyControllerBE curtain = hangCurtain(players, join(players, Direction.SOUTH), DyeColor.GREEN);
            var registries = helper.getLevel().registryAccess();
            CompoundTag saved = curtain.saveWithoutMetadata(registries);
            DraperyControllerBE loaded = new DraperyControllerBE(curtain.getBlockPos(), curtain.getBlockState());
            loaded.loadWithComponents(saved, registries);
            helper.assertValueEqual(loaded.getColor(), DyeColor.GREEN, "colour");
            helper.assertValueEqual(loaded.getStructureId(), curtain.getStructureId(), "id the heads look for");
            helper.assertValueEqual(loaded.saveWithoutMetadata(registries), saved, "everything else");
        }
        helper.succeed();
    }

    /** The show itself: rotation pulls both heads apart, and the other direction closes the curtain again. */
    @GameTest(template = LARGE, timeoutTicks = 300)
    public static void gantryOpensAndClosesTheCurtain(GameTestHelper helper) {
        TestPlayers players = new TestPlayers(helper);
        players.closeWhenDone();
        DraperyControllerBE curtain = hangCurtain(players, join(players, Direction.SOUTH), DyeColor.RED);
        // Behind the outer end of the western rail, turning so that both carriages move outwards.
        BlockPos motorPos = CARRIAGE.above().west(3);
        helper.setBlock(motorPos, AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(CreativeMotorBlock.FACING, Direction.EAST));
        CreativeMotorBlockEntity motor = helper.getBlockEntity(motorPos);
        motor.generatedSpeed.value = -64; // picked up by its first tick, like the value from a save

        BlockPos middle = helper.absolutePos(HEAD.below(5));
        helper.startSequence()
                .thenWaitUntil(() -> {
                    for (DraperySide side : DraperySide.values())
                        assertHeadAt(helper, curtain, side, curtain.getOpenHeadPos(side));
                })
                .thenExecute(() -> {
                    helper.assertTrue(helper.getLevel().getBlockState(middle).getShape(helper.getLevel(), middle)
                            .isEmpty(), "nothing may be in the way of clicks through an open curtain");
                    motor.generatedSpeed.setValue(64);
                })
                .thenWaitUntil(() -> {
                    for (DraperySide side : DraperySide.values())
                        assertHeadAt(helper, curtain, side, curtain.getClosedHeadPos(side));
                    assertComplete(helper, curtain);
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------

    /** A player standing on that side of the carriages. */
    private static ServerPlayer join(TestPlayers players, Direction side) {
        ServerPlayer player = players.join("player");
        Vec3 spot = Vec3.atBottomCenterOf(CARRIAGE.atY(1).relative(side, 3));
        players.moveTo(player, spot.x, spot.y, spot.z);
        return player;
    }

    /** Two carriages below gantry shafts that lead outwards, just far enough for a curtain of this width. */
    private static void buildRails(GameTestHelper helper, int width, Direction.Axis axis) {
        for (Direction.AxisDirection half : Direction.AxisDirection.values()) {
            Direction outwards = Direction.fromAxisAndDirection(axis, half);
            for (int step = 0; step <= width / 2; step++) {
                GantryShaftBlock.Part part = step == 0 ? GantryShaftBlock.Part.START
                        : step == width / 2 ? GantryShaftBlock.Part.END : GantryShaftBlock.Part.MIDDLE;
                helper.setBlock(carriage(outwards).above().relative(outwards, step),
                        AllBlocks.GANTRY_SHAFT.getDefaultState()
                                .setValue(GantryShaftBlock.FACING, outwards)
                                .setValue(GantryShaftBlock.PART, part));
            }
            BlockState carriage = AllBlocks.GANTRY_CARRIAGE.getDefaultState()
                    .setValue(GantryCarriageBlock.FACING, Direction.DOWN);
            if (GantryCarriageBlock.getValidGantryShaftAxis(carriage) != axis)
                carriage = carriage.cycle(GantryCarriageBlock.AXIS_ALONG_FIRST_COORDINATE);
            helper.setBlock(carriage(outwards), carriage);
        }
    }

    private static void clearRails(GameTestHelper helper, int width, Direction.Axis axis) {
        for (Direction.AxisDirection half : Direction.AxisDirection.values()) {
            Direction outwards = Direction.fromAxisAndDirection(axis, half);
            helper.setBlock(carriage(outwards), Blocks.AIR);
            for (int step = 0; step <= width / 2; step++)
                helper.setBlock(carriage(outwards).above().relative(outwards, step), Blocks.AIR);
        }
    }

    private static BlockPos carriage(Direction outwards) {
        return outwards.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? CARRIAGE
                : CARRIAGE.relative(outwards);
    }

    private static ItemStack kit(DyeColor color) {
        ItemStack kit = new ItemStack(ModItems.getDraperyKit(4));
        if (color != DyeColor.WHITE)
            kit.set(ModDataComponents.DRAPERY_COLOR.get(), new DraperyColorData(color));
        return kit;
    }

    private static InteractionResult hang(TestPlayers players, ServerPlayer player, ItemStack kit) {
        return players.click(player, kit, CARRIAGE, Direction.DOWN, false);
    }

    /** A four blocks wide curtain with everything it needs. */
    private static DraperyControllerBE hangCurtain(TestPlayers players, ServerPlayer player, DyeColor color) {
        buildRails(players.helper, 4, Direction.Axis.X);
        players.helper.assertValueEqual(hang(players, player, kit(color)), InteractionResult.SUCCESS, "hanging it");
        return curtain(players.helper);
    }

    private static DraperyControllerBE curtain(GameTestHelper helper) {
        DraperyControllerBE curtain = DraperyStructure.findController(helper.getLevel(), helper.absolutePos(HEAD));
        helper.assertTrue(curtain != null, "a curtain must hang below the carriages");
        return curtain;
    }

    private static void takeDown(GameTestHelper helper, DraperyControllerBE curtain) {
        DraperyStructure.destroyAt(helper.getLevel(), curtain.getBlockPos(), curtain.getBlockPos(), false);
        assertNoCurtain(helper);
    }

    private static void assertRefused(TestPlayers players, ServerPlayer player, int width, Direction face,
            String reason) {
        ItemStack kit = new ItemStack(ModItems.getDraperyKit(width));
        players.told(player);
        players.helper.assertValueEqual(players.click(player, kit, CARRIAGE, face, false), InteractionResult.FAIL,
                reason);
        players.assertTold(player, "message.drapery." + reason);
        players.helper.assertValueEqual(kit.getCount(), 1, "kits left after " + reason);
        assertNoCurtain(players.helper);
    }

    /** Every block of the rectangle is there and knows its curtain. */
    private static void assertComplete(GameTestHelper helper, DraperyControllerBE curtain) {
        for (int row = 0; row < curtain.getHeight(); row++)
            for (int column = 0; column < curtain.getWidth(); column++) {
                BlockPos pos = curtain.getTopLeft().relative(curtain.getRightDirection(), column).below(row);
                helper.assertTrue(DraperyStructure.isDrapery(helper.getLevel().getBlockState(pos))
                        && DraperyStructure.findController(helper.getLevel(), pos) == curtain,
                        "row " + row + ", column " + column + " must belong to the curtain");
            }
    }

    private static void assertNoCurtain(GameTestHelper helper) {
        BlockPos.betweenClosed(0, 1, 0, 17, FREE_ROWS, 8).forEach(pos ->
                helper.assertFalse(DraperyStructure.isDrapery(helper.getBlockState(pos)), "drapery left at " + pos));
    }

    private static void assertHeadAt(GameTestHelper helper, DraperyControllerBE curtain, DraperySide side,
            BlockPos pos) {
        BlockState state = helper.getLevel().getBlockState(pos);
        helper.assertTrue(state.is(ModBlocks.DRAPERY_HEAD.get()) && state.getValue(DraperyHeadBlock.SIDE) == side,
                side + " head must have arrived");
        helper.assertTrue(curtain.getHeadPosition(side, 1).distanceTo(Vec3.atCenterOf(pos)) < 0.01,
                "the curtain must follow its " + side + " head");
    }
}
