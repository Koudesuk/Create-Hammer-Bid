package com.koudesuk.createhammerbid.gametest;

import static com.koudesuk.createhammerbid.gametest.TestPlayers.EMPTY;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.LARGE;
import static com.koudesuk.createhammerbid.gametest.TestPlayers.countItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.blockentity.ContainmentChamberCoreBlockEntity;
import com.koudesuk.createhammerbid.containment.CapsuleTier;
import com.koudesuk.createhammerbid.containment.ChamberShape;
import com.koudesuk.createhammerbid.containment.ChamberValidator;
import com.koudesuk.createhammerbid.containment.ChamberValidator.Problem;
import com.koudesuk.createhammerbid.containment.ContainmentRules;
import com.koudesuk.createhammerbid.containment.ProcessState;
import com.koudesuk.createhammerbid.item.SpecimenCapsuleItem;
import com.koudesuk.createhammerbid.item.data.SpecimenData;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModItems;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Containment Chamber and Specimen Capsules. All tests use the smallest legal chamber: a 3x3x3
 * interior with the Core in its west wall and, where the machine has to run, a motor behind it.
 */
@GameTestHolder(CreateHammerBid.MODID)
@PrefixGameTestTemplate(false)
public final class ContainmentGameTests {
    private static final BoundingBox SHELL = new BoundingBox(3, 1, 2, 7, 5, 6);
    private static final BoundingBox INTERIOR = new BoundingBox(4, 2, 3, 6, 4, 5);
    private static final BlockPos CORE = new BlockPos(3, 3, 4);
    private static final BlockPos MOTOR = CORE.west();
    /** Some block of the shell, opposite of the Core. */
    private static final BlockPos WALL = new BlockPos(7, 3, 4);
    private static final Vec3 CENTER = new Vec3(5.5, 2, 4.5);

    private ContainmentGameTests() {}

    // ------------------------------------------------------------------------
    // The chamber
    // ------------------------------------------------------------------------

    @GameTest(template = LARGE)
    public static void sealedChambersAreRecognised(GameTestHelper helper) {
        buildChamber(helper);
        ChamberValidator.Result result = validate(helper);
        helper.assertValueEqual(result.problem(), Problem.OK, "problem");
        ChamberShape shape = result.shape();
        helper.assertValueEqual(shape.volume(), 27, "volume");
        helper.assertValueEqual(List.of(shape.sizeX(), shape.sizeY(), shape.sizeZ()), List.of(3, 3, 3), "size");
        helper.assertValueEqual(shape.center(), helper.absoluteVec(CENTER), "where creatures are released");
        helper.assertTrue(shape.fits(3, 3), "a creature as big as the interior fits");
        helper.assertFalse(shape.fits(3.1F, 1), "a wider creature does not fit");
        helper.assertFalse(shape.fits(1, 3.1F), "a taller creature does not fit");
        helper.assertTrue(shape.contains(spawn(helper, EntityType.COW)), "a cow inside");
        helper.assertFalse(shape.contains(helper.spawnWithNoFreeWill(EntityType.COW, new Vec3(12, 1, 4.5))),
                "a cow outside");
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void everyContainmentBlockSeals(GameTestHelper helper) {
        buildChamber(helper);
        for (Block block : List.of(ModBlocks.CONTAINMENT_WALL.get(), ModBlocks.CONTAINMENT_VENT.get(),
                ModBlocks.CONTAINMENT_LAMP.get(), ModBlocks.CONTAINMENT_GLASS.get())) {
            helper.setBlock(WALL, block);
            assertProblem(helper, Problem.OK, block.getDescriptionId());
        }
        helper.setBlock(new BlockPos(5, 2, 4), Blocks.TORCH);
        assertProblem(helper, Problem.OK, "a torch inside");
        helper.assertValueEqual(validate(helper).shape().volume(), 27, "volume with a torch inside");
        for (Block block : List.of(Blocks.STONE, ModBlocks.BRASS_FRAMED_GLASS.get(), Blocks.AIR)) {
            helper.setBlock(WALL, block);
            helper.assertFalse(validate(helper).ok(), block.getDescriptionId() + " must not seal a chamber");
        }
        helper.succeed();
    }

    /** Every problem names the block that causes it, so a player can find the leak. */
    @GameTest(template = LARGE)
    public static void chamberProblemsAreLocated(GameTestHelper helper) {
        buildChamber(helper);
        helper.setBlock(WALL, Blocks.STONE);
        assertProblemAt(helper, Problem.NOT_SEALED, WALL);
        helper.setBlock(WALL, core());
        assertProblemAt(helper, Problem.MULTIPLE_CORES, WALL);
        helper.setBlock(WALL, Blocks.AIR);
        TestPlayers.withConfig(Config.CONTAINMENT_MAX_INTERIOR_SIZE, 3,
                () -> assertProblemAt(helper, Problem.TOO_LARGE, WALL));
        helper.setBlock(WALL, ModBlocks.CONTAINMENT_WALL.get());
        TestPlayers.withConfig(Config.CONTAINMENT_MIN_INTERIOR_SIZE, 4,
                () -> assertProblem(helper, Problem.TOO_SMALL, "three blocks where four are required"));
        helper.setBlock(CORE.east(), ModBlocks.CONTAINMENT_WALL.get());
        assertProblemAt(helper, Problem.NO_INTERIOR, CORE.east());
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void doorSealsOnlyWhileClosed(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            buildChamber(helper);
            BlockPos lower = WALL.below();
            placeDoor(helper, lower);
            assertProblem(helper, Problem.OK, "closed door");
            helper.assertValueEqual(pathType(helper, lower), PathType.DOOR_IRON_CLOSED,
                    "what villagers think of a closed door");

            ServerPlayer player = joinOutside(players);
            players.click(player, ItemStack.EMPTY, lower);
            helper.assertBlockProperty(lower, DoorBlock.OPEN, true);
            helper.assertBlockProperty(WALL, DoorBlock.OPEN, true);
            assertProblem(helper, Problem.NOT_SEALED, "open door");
            helper.assertValueEqual(pathType(helper, lower), PathType.DOOR_OPEN,
                    "what villagers think of an open door");

            players.click(player, ItemStack.EMPTY, WALL);
            helper.assertBlockProperty(lower, DoorBlock.OPEN, false);
            assertProblem(helper, Problem.OK, "door closed again");
        }
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void doorFollowsRedstone(GameTestHelper helper) {
        BlockPos lower = new BlockPos(5, 1, 4);
        BlockPos signal = lower.east();
        placeDoor(helper, lower);
        helper.startSequence()
                .thenExecuteAfter(3, () -> helper.setBlock(signal, Blocks.REDSTONE_BLOCK))
                .thenWaitUntil(() -> helper.assertBlockProperty(lower, DoorBlock.OPEN, true))
                .thenExecuteAfter(3, () -> helper.setBlock(signal, Blocks.AIR))
                .thenWaitUntil(() -> helper.assertBlockProperty(lower, DoorBlock.OPEN, false))
                .thenSucceed();
    }

    @GameTest(template = LARGE)
    public static void lampFollowsRedstone(GameTestHelper helper) {
        BlockPos lamp = new BlockPos(5, 1, 4);
        helper.setBlock(lamp, ModBlocks.CONTAINMENT_LAMP.get());
        helper.assertValueEqual(helper.getBlockState(lamp).getLightEmission(helper.getLevel(),
                helper.absolutePos(lamp)), 0, "light without a signal");
        helper.setBlock(lamp.east(), Blocks.REDSTONE_BLOCK);
        helper.assertValueEqual(helper.getBlockState(lamp).getLightEmission(helper.getLevel(),
                helper.absolutePos(lamp)), 15, "light with a signal");
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Rules
    // ------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void difficultyFollowsTheTags(GameTestHelper helper) {
        Map<EntityType<?>, Integer> expected = Map.of(EntityType.COW, 16, EntityType.ZOMBIE, 32,
                EntityType.VILLAGER, 32, EntityType.IRON_GOLEM, 64, EntityType.ELDER_GUARDIAN, 128,
                EntityType.WARDEN, 256, EntityType.WITHER, 256, EntityType.ENDER_DRAGON, 256);
        expected.forEach((type, rpm) ->
                helper.assertValueEqual(ContainmentRules.requiredRpm(type), rpm, "difficulty of " + type));
        for (EntityType<?> boss : List.of(EntityType.WARDEN, EntityType.WITHER, EntityType.ENDER_DRAGON))
            helper.assertTrue(ContainmentRules.needsNetherite(boss), boss + " must need netherite");
        helper.assertFalse(ContainmentRules.needsNetherite(EntityType.ELDER_GUARDIAN), "elder guardians do not");
        TestPlayers.withConfig(Config.CONTAINMENT_DEFAULT_DIFFICULTY, 100,
                () -> helper.assertValueEqual(ContainmentRules.requiredRpm(EntityType.ARMOR_STAND), 100,
                        "difficulty of a creature without a tag"));
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void playersCannotBeCaptured(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            helper.assertFalse(ContainmentRules.isCapturable(players.join("player")), "a player");
            Cow cow = spawn(helper, EntityType.COW);
            helper.assertTrue(ContainmentRules.isCapturable(cow), "a cow");
            cow.discard();
            helper.assertFalse(ContainmentRules.isCapturable(cow), "a cow that is gone");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void speedAndCapsuleDecideThePower(GameTestHelper helper) {
        helper.assertValueEqual(ContainmentRules.capturePower(-64, CapsuleTier.ANDESITE), 64F, "andesite capsule");
        helper.assertValueEqual(ContainmentRules.capturePower(64, CapsuleTier.BRASS), 96F, "brass capsule");
        helper.assertValueEqual(ContainmentRules.capturePower(64, CapsuleTier.STURDY), 128F, "sturdy capsule");
        helper.assertValueEqual(ContainmentRules.capturePower(-64, CapsuleTier.NETHERITE), 192F, "netherite capsule");

        Map<Integer, Integer> stableVolumes = Map.of(0, 0, 15, 0, 16, 27, 32, 125, 64, 343, 128, 729, 256, 1331);
        stableVolumes.forEach((rpm, volume) -> {
            helper.assertValueEqual(ContainmentRules.maxStableVolume(rpm), volume, "volume at " + rpm + " RPM");
            helper.assertValueEqual(ContainmentRules.maxStableVolume(-rpm), volume, "volume at -" + rpm + " RPM");
        });

        helper.assertFalse(ContainmentRules.isOvercompressed(63, 16), "just below four times the difficulty");
        helper.assertTrue(ContainmentRules.isOvercompressed(-64, 16), "four times the difficulty");
        TestPlayers.withConfig(Config.CONTAINMENT_OVERCOMPRESSION_FACTOR, 2.0,
                () -> helper.assertTrue(ContainmentRules.isOvercompressed(32, 16), "with a factor of two"));
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // The Core
    // ------------------------------------------------------------------------

    @GameTest(template = LARGE)
    public static void coreHoldsOneCapsule(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            ContainmentChamberCoreBlockEntity core = buildChamber(helper);
            ServerPlayer player = joinOutside(players);
            players.click(player, new ItemStack(Items.DIAMOND), CORE);
            helper.assertTrue(core.getCapsule().isEmpty(), "diamonds are no capsules");

            ItemStack capsules = new ItemStack(ModItems.BRASS_SPECIMEN_CAPSULE.get(), 3);
            players.click(player, capsules, CORE);
            helper.assertValueEqual(capsules.getCount(), 2, "capsules left in the hand");
            helper.assertValueEqual(core.getCapsule().getCount(), 1, "capsules in the core");
            players.told(player);
            players.click(player, capsules, CORE);
            players.assertTold(player, "message.containment.occupied");
            helper.assertValueEqual(capsules.getCount(), 2, "capsules left after the second try");

            players.click(player, ItemStack.EMPTY, CORE);
            helper.assertTrue(core.getCapsule().isEmpty(), "an empty hand takes the capsule out");
            helper.assertValueEqual(countItem(player, capsules), 1, "capsules handed back");
        }
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void coreExplainsWhyItWaits(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            buildChamber(helper);
            ServerPlayer player = joinOutside(players);
            ItemStack brass = new ItemStack(ModItems.BRASS_SPECIMEN_CAPSULE.get());
            assertWaiting(players, player, brass, "no_entity");
            Cow first = spawn(helper, EntityType.COW);
            Cow second = spawn(helper, EntityType.COW);
            assertWaiting(players, player, brass, "too_many_entities");
            first.discard();
            second.discard();
            Mob warden = spawn(helper, EntityType.WARDEN);
            assertWaiting(players, player, brass, "boss_requires_netherite");
            warden.discard();

            assertWaiting(players, player, filled(BuiltInRegistries.ENTITY_TYPE.getKey(EntityType.GHAST)),
                    "entity_too_big");
            assertWaiting(players, player, filled(ResourceLocation.parse("removed_mod:creature")), "unknown_entity");

            helper.setBlock(WALL, Blocks.STONE);
            assertWaiting(players, player, brass, "not_sealed_at");
            helper.setBlock(WALL, core());
            assertWaiting(players, player, brass, "multiple_cores_at");
            helper.setBlock(WALL, Blocks.AIR);
            TestPlayers.withConfig(Config.CONTAINMENT_MAX_INTERIOR_SIZE, 3,
                    () -> assertWaiting(players, player, brass, "too_large_at"));
            helper.setBlock(WALL, ModBlocks.CONTAINMENT_WALL.get());
            TestPlayers.withConfig(Config.CONTAINMENT_MIN_INTERIOR_SIZE, 4,
                    () -> assertWaiting(players, player, brass, "too_small"));
            helper.setBlock(CORE.east(), ModBlocks.CONTAINMENT_WALL.get());
            assertWaiting(players, player, brass, "no_interior_at");
        }
        helper.succeed();
    }

    /** What funnels, hoppers and arms may do with the Core. */
    @GameTest(template = LARGE)
    public static void coreLimitsAutomation(GameTestHelper helper) {
        ContainmentChamberCoreBlockEntity core = buildChamber(helper);
        IItemHandler handler = automation(helper);
        ItemStack capsules = new ItemStack(ModItems.STURDY_SPECIMEN_CAPSULE.get(), 3);
        helper.assertValueEqual(handler.insertItem(0, new ItemStack(Items.DIAMOND), false).getCount(), 1,
                "diamonds sent back");
        helper.assertValueEqual(handler.insertItem(0, capsules, true).getCount(), 2, "capsules left by a simulation");
        helper.assertTrue(core.getCapsule().isEmpty(), "a simulation inserts nothing");
        helper.assertValueEqual(handler.insertItem(0, capsules, false).getCount(), 2, "capsules left");
        helper.assertValueEqual(handler.insertItem(0, capsules, false).getCount(), 3, "capsules sent back when full");
        helper.assertTrue(handler.extractItem(0, 1, false).is(capsules.getItem()), "a waiting capsule may be taken");

        spawn(helper, EntityType.COW);
        core.tryStartProcess(capsules.copyWithCount(1), null);
        helper.assertValueEqual(core.getProcessState(), ProcessState.PROCESSING, "state with a cow inside");
        helper.assertTrue(handler.extractItem(0, 1, false).isEmpty(), "no capsule leaves a running machine");
        helper.assertFalse(core.ejectCapsule().isEmpty(), "but a player may stop it");
        helper.assertValueEqual(core.getProcessState(), ProcessState.IDLE, "state after stopping it");
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void stressGrowsWithTheChamber(GameTestHelper helper) {
        ContainmentChamberCoreBlockEntity core = buildChamber(helper);
        float base = Config.CONTAINMENT_STRESS_BASE.get().floatValue();
        helper.assertValueEqual(core.calculateStressApplied(), base, "stress before the first look at the chamber");
        core.tryStartProcess(new ItemStack(ModItems.BRASS_SPECIMEN_CAPSULE.get()), null);
        float measured = core.calculateStressApplied() - base;
        float expected = Config.CONTAINMENT_STRESS_PER_BLOCK.get().floatValue() * 27;
        helper.assertTrue(Math.abs(measured - expected) < 0.001F,
                "27 blocks should add " + expected + " but added " + measured);
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void configSetsThePace(GameTestHelper helper) {
        ContainmentChamberCoreBlockEntity core = buildChamber(helper);
        spawn(helper, EntityType.COW);
        core.tick(); // looks for a source of rotation and finds none
        core.setSpeed(16);
        TestPlayers.withConfig(Config.CONTAINMENT_BASE_PROCESSING_TICKS, 20, () -> {
            core.tryStartProcess(new ItemStack(ModItems.ANDESITE_SPECIMEN_CAPSULE.get()), null);
            TestPlayers.withConfig(Config.CONTAINMENT_MIN_RPM, 17, () -> tick(core, 25));
            assertState(helper, core, ProcessState.PROCESSING);
            tick(core, 19);
            assertState(helper, core, ProcessState.PROCESSING);
            tick(core, 1);
            assertState(helper, core, ProcessState.SUCCESS);
        });
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void brokenCoreDropsItsCapsule(GameTestHelper helper) {
        ContainmentChamberCoreBlockEntity core = buildChamber(helper);
        core.tryStartProcess(new ItemStack(ModItems.NETHERITE_SPECIMEN_CAPSULE.get()), null);
        helper.destroyBlock(CORE);
        helper.assertItemEntityCountIs(ModItems.NETHERITE_SPECIMEN_CAPSULE.get(), CORE, 2, 1);
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void runningCoreSurvivesASave(GameTestHelper helper) {
        ContainmentChamberCoreBlockEntity core = buildChamber(helper);
        spawn(helper, EntityType.COW);
        core.tryStartProcess(new ItemStack(ModItems.BRASS_SPECIMEN_CAPSULE.get()), null);
        var registries = helper.getLevel().registryAccess();
        CompoundTag saved = core.saveWithoutMetadata(registries);
        var loaded = new ContainmentChamberCoreBlockEntity(core.getBlockPos(), core.getBlockState());
        loaded.loadWithComponents(saved, registries);
        helper.assertValueEqual(loaded.getProcessState(), ProcessState.PROCESSING, "state");
        helper.assertTrue(ItemStack.matches(loaded.getCapsule(), core.getCapsule()), "capsule");
        helper.assertValueEqual(loaded.saveWithoutMetadata(registries), saved, "everything else");
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Capturing and releasing
    // ------------------------------------------------------------------------

    /** The whole trip: into the capsule, and out of it again as the same creature. */
    @GameTest(template = LARGE, timeoutTicks = 300)
    public static void capturedCreaturesComeBackUnharmed(GameTestHelper helper) {
        TestPlayers players = startPlayers(helper);
        ServerPlayer player = joinOutside(players);
        ContainmentChamberCoreBlockEntity core = buildChamber(helper);
        IronGolem golem = spawn(helper, EntityType.IRON_GOLEM);
        golem.setCustomName(Component.literal("Rusty"));
        golem.setHealth(50);
        players.click(player, new ItemStack(ModItems.BRASS_SPECIMEN_CAPSULE.get()), CORE);
        startMotor(helper, 128);
        helper.startSequence()
                .thenWaitUntil(() -> assertState(helper, core, ProcessState.SUCCESS))
                .thenExecute(() -> {
                    players.assertTold(player, "message.containment.captured");
                    helper.assertEntitiesPresent(EntityType.IRON_GOLEM, 0);
                    helper.assertTrue(players.hasAdvancement(player, "contained"), "advancement for the capture");
                    ItemStack capsule = core.ejectCapsule();
                    SpecimenData data = capsule.get(ModDataComponents.SPECIMEN_DATA.get());
                    helper.assertTrue(data != null, "the capsule must be filled");
                    helper.assertValueEqual(data.displayName().getString(), "Rusty", "name on the capsule");
                    helper.assertFalse(data.compressed(), "128 RPM must not compress a golem");
                    players.click(player, capsule, CORE);
                    assertState(helper, core, ProcessState.PROCESSING);
                })
                .thenWaitUntil(() -> assertState(helper, core, ProcessState.SUCCESS))
                .thenExecute(() -> {
                    players.assertTold(player, "message.containment.released");
                    helper.assertTrue(players.hasAdvancement(player, "catch_and_release"),
                            "advancement for the release");
                    helper.assertFalse(SpecimenCapsuleItem.isFilled(core.getCapsule()), "the capsule must be empty");
                    List<IronGolem> released = helper.getEntities(EntityType.IRON_GOLEM);
                    helper.assertValueEqual(released.size(), 1, "golems");
                    helper.assertValueEqual(released.getFirst().getName().getString(), "Rusty", "name");
                    helper.assertValueEqual(released.getFirst().getHealth(), 50F, "health");
                })
                .thenSucceed();
    }

    @GameTest(template = LARGE, timeoutTicks = 300)
    public static void weakMachinesShatterTheCapsule(GameTestHelper helper) {
        TestPlayers players = startPlayers(helper);
        ServerPlayer player = joinOutside(players);
        ContainmentChamberCoreBlockEntity core = buildChamber(helper);
        spawn(helper, EntityType.IRON_GOLEM);
        players.click(player, new ItemStack(ModItems.ANDESITE_SPECIMEN_CAPSULE.get()), CORE);
        startMotor(helper, 32);
        helper.startSequence()
                .thenWaitUntil(() -> assertState(helper, core, ProcessState.FAILED))
                .thenExecute(() -> {
                    players.assertTold(player, "message.containment.capture_failed");
                    helper.assertTrue(core.getCapsule().isEmpty(), "the capsule must be gone");
                    helper.assertEntitiesPresent(EntityType.IRON_GOLEM, 1);
                })
                .thenWaitUntil(() -> assertState(helper, core, ProcessState.IDLE))
                .thenSucceed();
    }

    @GameTest(template = LARGE, timeoutTicks = 200)
    public static void fastMachinesCompressTheSpecimen(GameTestHelper helper) {
        TestPlayers players = startPlayers(helper);
        ServerPlayer player = joinOutside(players);
        ContainmentChamberCoreBlockEntity core = buildChamber(helper);
        spawn(helper, EntityType.COW);
        players.click(player, new ItemStack(ModItems.ANDESITE_SPECIMEN_CAPSULE.get()), CORE);
        startMotor(helper, 256);
        helper.startSequence()
                .thenWaitUntil(() -> assertState(helper, core, ProcessState.SUCCESS))
                .thenExecute(() -> {
                    helper.assertTrue(SpecimenCapsuleItem.isOvercompressed(core.getCapsule()), "must be compressed");
                    helper.assertTrue(players.hasAdvancement(player, "under_pressure"), "advancement");
                })
                .thenSucceed();
    }

    @GameTest(template = LARGE, timeoutTicks = 200)
    public static void netheriteCapsulesHoldBosses(GameTestHelper helper) {
        TestPlayers players = startPlayers(helper);
        ServerPlayer player = joinOutside(players);
        ContainmentChamberCoreBlockEntity core = buildChamber(helper);
        spawn(helper, EntityType.WARDEN);
        players.click(player, new ItemStack(ModItems.NETHERITE_SPECIMEN_CAPSULE.get()), CORE);
        startMotor(helper, 256);
        helper.startSequence()
                .thenWaitUntil(() -> assertState(helper, core, ProcessState.SUCCESS))
                .thenExecute(() -> {
                    helper.assertTrue(SpecimenCapsuleItem.isFilled(core.getCapsule()), "the warden must be inside");
                    helper.assertTrue(players.hasAdvancement(player, "boss_in_a_bottle"), "advancement");
                })
                .thenSucceed();
    }

    /** A leak never costs the capsule, and the machine carries on once it is closed. */
    @GameTest(template = LARGE, timeoutTicks = 300)
    public static void leakingChambersKeepTheCapsule(GameTestHelper helper) {
        TestPlayers players = startPlayers(helper);
        ServerPlayer player = joinOutside(players);
        ContainmentChamberCoreBlockEntity core = buildChamber(helper);
        spawn(helper, EntityType.IRON_GOLEM);
        players.click(player, new ItemStack(ModItems.BRASS_SPECIMEN_CAPSULE.get()), CORE);
        assertState(helper, core, ProcessState.PROCESSING);
        helper.setBlock(WALL, Blocks.STONE);
        startMotor(helper, 128);
        helper.startSequence()
                .thenWaitUntil(() -> assertState(helper, core, ProcessState.IDLE))
                .thenExecute(() -> {
                    players.assertTold(player, "message.containment.breached");
                    helper.assertFalse(core.getCapsule().isEmpty(), "the capsule must survive");
                    helper.assertEntitiesPresent(EntityType.IRON_GOLEM, 1);
                    helper.setBlock(WALL, ModBlocks.CONTAINMENT_WALL.get());
                })
                .thenWaitUntil(() -> assertState(helper, core, ProcessState.SUCCESS))
                .thenSucceed();
    }

    @GameTest(template = LARGE, timeoutTicks = 200)
    public static void escapedCreaturesStopTheMachine(GameTestHelper helper) {
        TestPlayers players = startPlayers(helper);
        ServerPlayer player = joinOutside(players);
        ContainmentChamberCoreBlockEntity core = buildChamber(helper);
        IronGolem golem = spawn(helper, EntityType.IRON_GOLEM);
        players.click(player, new ItemStack(ModItems.BRASS_SPECIMEN_CAPSULE.get()), CORE);
        golem.moveTo(helper.absoluteVec(new Vec3(12.5, 1, 4.5)));
        startMotor(helper, 128);
        helper.startSequence()
                .thenWaitUntil(() -> assertState(helper, core, ProcessState.IDLE))
                .thenExecute(() -> {
                    players.assertTold(player, "message.containment.escaped");
                    helper.assertFalse(core.getCapsule().isEmpty(), "the capsule must survive");
                })
                .thenSucceed();
    }

    /** No rotation, no progress. A capsule put in by a machine starts as soon as everything fits. */
    @GameTest(template = LARGE, timeoutTicks = 300)
    public static void automatedCoreWaitsForPower(GameTestHelper helper) {
        ContainmentChamberCoreBlockEntity core = buildChamber(helper);
        spawn(helper, EntityType.IRON_GOLEM);
        automation(helper).insertItem(0, new ItemStack(ModItems.BRASS_SPECIMEN_CAPSULE.get()), false);
        helper.startSequence()
                .thenWaitUntil(() -> assertState(helper, core, ProcessState.PROCESSING))
                .thenExecuteAfter(40, () -> {
                    assertState(helper, core, ProcessState.PROCESSING);
                    startMotor(helper, 128);
                })
                .thenWaitUntil(() -> assertState(helper, core, ProcessState.SUCCESS))
                .thenExecute(() -> helper.assertTrue(
                        SpecimenCapsuleItem.isFilled(automation(helper).extractItem(0, 1, false)),
                        "the filled capsule must come out again"))
                .thenSucceed();
    }

    // ------------------------------------------------------------------------
    // Capsules
    // ------------------------------------------------------------------------

    @GameTest(template = LARGE)
    public static void capsuleTooltipDescribesTheCreature(GameTestHelper helper) {
        try (TestPlayers players = new TestPlayers(helper)) {
            ItemStack empty = new ItemStack(ModItems.BRASS_SPECIMEN_CAPSULE.get());
            helper.assertValueEqual(players.tooltip(empty),
                    List.of("tooltip.capsule.empty", "tooltip.capsule.single_occupant"),
                    "tooltip of an empty capsule");
            helper.assertFalse(empty.hasFoil(), "no glint on an empty capsule");

            Wolf wolf = spawn(helper, EntityType.WOLF);
            wolf.tame(players.join("owner"));
            wolf.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1000, 1));
            ItemStack capsule = assertDescribed(players, wolf,
                    "contains", "difficulty", "health", "tamed_by", "effects");
            helper.assertTrue(capsule.hasFoil(), "glint on a filled capsule");
            helper.assertValueEqual(capsule.get(ModDataComponents.SPECIMEN_DATA.get()).ownerName().orElseThrow(),
                    "owner", "owner on the capsule");

            Cow calf = spawn(helper, EntityType.COW);
            calf.setBaby(true);
            calf.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.5);
            assertDescribed(players, calf, "juvenile", "speed");

            Villager villager = spawn(helper, EntityType.VILLAGER);
            villager.setVillagerData(villager.getVillagerData()
                    .setProfession(VillagerProfession.LIBRARIAN).setLevel(3));
            assertDescribed(players, villager, "profession");
        }
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void compressedSpecimensAreMarked(GameTestHelper helper) {
        ItemStack capsule = new ItemStack(ModItems.BRASS_SPECIMEN_CAPSULE.get());
        capsule.set(ModDataComponents.SPECIMEN_DATA.get(), SpecimenData.of(spawn(helper, EntityType.COW), true));
        List<Component> lines = new ArrayList<>();
        capsule.getItem().appendHoverText(capsule, Item.TooltipContext.of(helper.getLevel()), lines,
                TooltipFlag.NORMAL);
        String mark = Component.translatable("tooltip.create_hammer_bid.capsule.compressed").getString();
        helper.assertTrue(lines.stream().anyMatch(line -> line.getString().equals(mark)), "the tooltip must say so");
        helper.succeed();
    }

    /** A released creature is a new entity: nothing may tie it to the old one or to the old place. */
    @GameTest(template = LARGE)
    public static void specimensForgetWhereTheyWere(GameTestHelper helper) {
        Cow cow = spawn(helper, EntityType.COW);
        CompoundTag data = SpecimenData.of(cow, false).entityData();
        for (String key : List.of("UUID", "Pos", "Motion", "Rotation", "FallDistance", "PortalCooldown", "leash",
                "Passengers"))
            helper.assertFalse(data.contains(key), "a specimen must not remember its " + key);
        helper.assertTrue(data.contains("Health"), "but its health");
        helper.succeed();
    }

    // ------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------

    private static ContainmentChamberCoreBlockEntity buildChamber(GameTestHelper helper) {
        BlockPos.betweenClosedStream(SHELL).filter(pos -> !INTERIOR.isInside(pos))
                .forEach(pos -> helper.setBlock(pos, ModBlocks.CONTAINMENT_WALL.get()));
        helper.setBlock(CORE, core());
        return helper.getBlockEntity(CORE);
    }

    /** A Core looking into the chamber; its shaft sticks out of the back. */
    private static BlockState core() {
        return ModBlocks.CONTAINMENT_CHAMBER_CORE.get().defaultBlockState()
                .setValue(HorizontalKineticBlock.HORIZONTAL_FACING, Direction.EAST);
    }

    private static void startMotor(GameTestHelper helper, int rpm) {
        helper.setBlock(MOTOR, AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(CreativeMotorBlock.FACING, Direction.EAST));
        CreativeMotorBlockEntity motor = helper.getBlockEntity(MOTOR);
        motor.generatedSpeed.value = rpm; // picked up by its first tick, like the value from a save
    }

    private static void tick(ContainmentChamberCoreBlockEntity core, int ticks) {
        for (int i = 0; i < ticks; i++)
            core.tick();
    }

    private static void placeDoor(GameTestHelper helper, BlockPos lower) {
        BlockState door = ModBlocks.CONTAINMENT_DOOR.get().defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.EAST);
        helper.setBlock(lower, door);
        helper.setBlock(lower.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private static PathType pathType(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).getBlockPathType(helper.getLevel(), helper.absolutePos(pos), null);
    }

    private static <E extends Mob> E spawn(GameTestHelper helper, EntityType<E> type) {
        return helper.spawnWithNoFreeWill(type, CENTER);
    }

    private static ItemStack filled(ResourceLocation entityType) {
        ItemStack capsule = new ItemStack(ModItems.BRASS_SPECIMEN_CAPSULE.get());
        capsule.set(ModDataComponents.SPECIMEN_DATA.get(),
                new SpecimenData(entityType, new CompoundTag(), Optional.empty(), false, Optional.empty()));
        return capsule;
    }

    private static IItemHandler automation(GameTestHelper helper) {
        IItemHandler handler = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,
                helper.absolutePos(CORE), Direction.UP);
        helper.assertTrue(handler != null, "the core must accept items from machines");
        return handler;
    }

    /** A player next to the chamber, out of the way of whatever is inside. */
    private static ServerPlayer joinOutside(TestPlayers players) {
        ServerPlayer player = players.join("player");
        players.moveTo(player, 12.5, 1, 7.5);
        return player;
    }

    /** Players for a test that spans several ticks. */
    private static TestPlayers startPlayers(GameTestHelper helper) {
        TestPlayers players = new TestPlayers(helper);
        players.closeWhenDone();
        return players;
    }

    private static ChamberValidator.Result validate(GameTestHelper helper) {
        return ChamberValidator.validate(helper.getLevel(), helper.absolutePos(CORE), Direction.EAST);
    }

    private static void assertProblem(GameTestHelper helper, Problem problem, String situation) {
        helper.assertValueEqual(validate(helper).problem(), problem, situation);
    }

    private static void assertProblemAt(GameTestHelper helper, Problem problem, BlockPos pos) {
        assertProblem(helper, problem, "problem");
        helper.assertValueEqual(validate(helper).problemPos(), helper.absolutePos(pos), "position of " + problem);
    }

    private static void assertState(GameTestHelper helper, ContainmentChamberCoreBlockEntity core,
            ProcessState expected) {
        helper.assertValueEqual(core.getProcessState(), expected, "state of the core");
    }

    /** The capsule goes in and waits for the problem to be solved; the player learns what it is. */
    private static void assertWaiting(TestPlayers players, ServerPlayer player, ItemStack capsule, String reason) {
        ContainmentChamberCoreBlockEntity core = players.helper.getBlockEntity(CORE);
        players.told(player);
        players.click(player, capsule.copy(), CORE);
        players.assertTold(player, "message.containment." + reason);
        assertState(players.helper, core, ProcessState.IDLE);
        players.helper.assertFalse(core.ejectCapsule().isEmpty(), "the capsule must wait inside: " + reason);
    }

    /** Puts a snapshot of the creature into a capsule whose tooltip must contain these lines. */
    private static ItemStack assertDescribed(TestPlayers players, LivingEntity creature, String... lines) {
        ItemStack capsule = new ItemStack(ModItems.BRASS_SPECIMEN_CAPSULE.get());
        capsule.set(ModDataComponents.SPECIMEN_DATA.get(), SpecimenData.of(creature, false));
        List<String> tooltip = players.tooltip(capsule);
        for (String line : lines)
            players.helper.assertTrue(tooltip.contains("tooltip.capsule." + line),
                    "the tooltip should mention " + line + " but shows " + tooltip);
        players.assertSurvives(capsule);
        return capsule;
    }
}
