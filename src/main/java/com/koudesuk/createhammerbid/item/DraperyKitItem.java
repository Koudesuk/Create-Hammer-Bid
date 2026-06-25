package com.koudesuk.createhammerbid.item;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.List;

import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.block.DraperyControllerBlock;
import com.koudesuk.createhammerbid.block.DraperyHeadBlock;
import com.koudesuk.createhammerbid.block.DraperyPartBlock;
import com.koudesuk.createhammerbid.block.DraperySide;
import com.koudesuk.createhammerbid.block.DraperyStructure;
import com.koudesuk.createhammerbid.blockentity.DraperyControllerBE;
import com.koudesuk.createhammerbid.blockentity.DraperyHeadBE;
import com.koudesuk.createhammerbid.item.data.DraperyColorData;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModTriggers;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.gantry.GantryCarriageBlock;
import com.simibubi.create.content.kinetics.gantry.GantryShaftBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** One-click, fixed-width Drapery structure placer. */
public class DraperyKitItem extends Item {
    private final int width;

    public DraperyKitItem(int width, Properties properties) {
        super(properties);
        this.width = width;
    }

    public int getWidth() {
        return width;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        DyeColor color = stack
                .getOrDefault(ModDataComponents.DRAPERY_COLOR.get(), new DraperyColorData(DyeColor.WHITE)).color();
        tooltip.add(Component.translatable("color.minecraft." + color.getName()));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null)
            return InteractionResult.FAIL;

        BlockPos clickedPos = context.getClickedPos();
        BlockState clickedCarriage = level.getBlockState(clickedPos);
        if (context.getClickedFace() != Direction.DOWN
                || !AllBlocks.GANTRY_CARRIAGE.has(clickedCarriage)
                || clickedCarriage.getValue(GantryCarriageBlock.FACING) != Direction.DOWN) {
            return fail(player, "message.create_hammer_bid.drapery.click_left_carriage");
        }

        if (level.isClientSide)
            return InteractionResult.SUCCESS;

        // Pair the two carriages from the rail geometry instead of the player's look direction. The
        // carriage's own state tells us the shaft axis, so the kit no longer fails just because the
        // player happened to face along a long rail while clicking.
        Direction.Axis railAxis = GantryCarriageBlock.getValidGantryShaftAxis(clickedCarriage);
        if (railAxis == Direction.Axis.Y)
            return fail(player, "message.create_hammer_bid.drapery.needs_two_carriages");

        Direction facing = frontTowardPlayer(player, clickedPos, railAxis);
        Direction right = facing.getCounterClockWise();
        Direction left = right.getOpposite();

        // Exactly one rail-axis neighbour is the partner carriage; that fixes which side is left/right.
        BlockPos leftCarriagePos;
        BlockPos rightCarriagePos;
        if (isDownCarriage(level, clickedPos.relative(right))) {
            leftCarriagePos = clickedPos;
            rightCarriagePos = clickedPos.relative(right);
        } else if (isDownCarriage(level, clickedPos.relative(left))) {
            leftCarriagePos = clickedPos.relative(left);
            rightCarriagePos = clickedPos;
        } else {
            return fail(player, "message.create_hammer_bid.drapery.needs_two_carriages");
        }

        if (!validateRails(level, leftCarriagePos, rightCarriagePos, left, right))
            return fail(player, "message.create_hammer_bid.drapery.invalid_rails");

        BlockPos leftHead = leftCarriagePos.below();
        BlockPos topLeft = leftHead.relative(left, width / 2 - 1);
        BlockPos leftOpen = topLeft.relative(left);
        BlockPos rightOpen = topLeft.relative(right, width);
        if (!isAvailable(level, player, leftOpen, context.getItemInHand())
                || !isAvailable(level, player, rightOpen, context.getItemInHand()))
            return fail(player, "message.create_hammer_bid.drapery.head_clearance");

        int height = detectHeight(level, player, topLeft, right, context.getItemInHand());
        if (height < 0)
            return fail(player, "message.create_hammer_bid.drapery.unloaded");
        if (height == 0)
            return fail(player, "message.create_hammer_bid.drapery.width_blocked", width);
        if (height < 2)
            return fail(player, "message.create_hammer_bid.drapery.height_blocked");

        DyeColor color = context.getItemInHand()
                .getOrDefault(ModDataComponents.DRAPERY_COLOR.get(), new DraperyColorData(DyeColor.WHITE)).color();
        if (!placeStructure(level, topLeft, right, facing, height, color))
            return fail(player, "message.create_hammer_bid.drapery.place_failed");

        if (player instanceof ServerPlayer serverPlayer)
            ModTriggers.PLACED_DRAPERY.get().trigger(serverPlayer);

        if (!player.isCreative())
            context.getItemInHand().shrink(1);
        return InteractionResult.SUCCESS;
    }

    private static boolean isDownCarriage(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return AllBlocks.GANTRY_CARRIAGE.has(state)
                && state.getValue(GantryCarriageBlock.FACING) == Direction.DOWN;
    }

    /** Horizontal direction perpendicular to the rail that points at the player, so the curtain faces them. */
    private static Direction frontTowardPlayer(Player player, BlockPos carriage, Direction.Axis railAxis) {
        Direction.Axis frontAxis = railAxis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
        double delta = frontAxis == Direction.Axis.X
                ? player.getX() - (carriage.getX() + 0.5)
                : player.getZ() - (carriage.getZ() + 0.5);
        Direction.AxisDirection axisDirection = delta < 0
                ? Direction.AxisDirection.NEGATIVE
                : Direction.AxisDirection.POSITIVE;
        return Direction.fromAxisAndDirection(frontAxis, axisDirection);
    }

    private boolean validateRails(Level level, BlockPos leftCarriage, BlockPos rightCarriage,
            Direction left, Direction right) {
        for (int step = 0; step <= width / 2; step++) {
            BlockPos leftShaftPos = leftCarriage.relative(left, step).above();
            BlockPos rightShaftPos = rightCarriage.relative(right, step).above();
            if (!level.hasChunkAt(leftShaftPos) || !level.hasChunkAt(rightShaftPos))
                return false;
            BlockState leftShaft = level.getBlockState(leftShaftPos);
            BlockState rightShaft = level.getBlockState(rightShaftPos);
            if (!AllBlocks.GANTRY_SHAFT.has(leftShaft) || !AllBlocks.GANTRY_SHAFT.has(rightShaft)
                    || leftShaft.getValue(GantryShaftBlock.FACING) != left
                    || rightShaft.getValue(GantryShaftBlock.FACING) != right
                    || step == 0 && (!GantryCarriageBlock.isValidGantryShaftAxis(
                            level.getBlockState(leftCarriage), leftShaft)
                            || !GantryCarriageBlock.isValidGantryShaftAxis(
                                    level.getBlockState(rightCarriage), rightShaft)))
                return false;
        }
        return true;
    }

    /** Returns -1 for unloaded/out-of-world, otherwise the largest complete free rectangle. */
    private int detectHeight(Level level, Player player, BlockPos topLeft, Direction right, ItemStack stack) {
        int max = Config.MAX_DRAPERY_HEIGHT.get();
        int height = 0;
        for (int row = 0; row < max; row++) {
            boolean clear = true;
            for (int column = 0; column < width; column++) {
                BlockPos pos = topLeft.relative(right, column).below(row);
                if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos))
                    return -1;
                if (!isAvailable(level, player, pos, stack)) {
                    clear = false;
                    break;
                }
            }
            if (!clear)
                break;
            height++;
        }
        return height;
    }

    private static boolean isAvailable(Level level, Player player, BlockPos pos, ItemStack stack) {
        return level.getBlockState(pos).canBeReplaced()
                && level.mayInteract(player, pos)
                && player.mayUseItemAt(pos, Direction.UP, stack);
    }

    private boolean placeStructure(Level level, BlockPos topLeft, Direction right, Direction facing,
            int height, DyeColor color) {
        return DraperyStructure.suppressCallbacks(
                () -> placeStructureSuppressed(level, topLeft, right, facing, height, color));
    }

    private boolean placeStructureSuppressed(Level level, BlockPos topLeft, Direction right, Direction facing,
            int height, DyeColor color) {
        Map<BlockPos, BlockState> originals = new LinkedHashMap<>();
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                BlockPos pos = topLeft.relative(right, column).below(row);
                originals.put(pos, level.getBlockState(pos));
            }
        }

        int flags = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS;
        BlockState part = ModBlocks.DRAPERY_PART.get().defaultBlockState()
                .setValue(DraperyPartBlock.FACING, facing);
        for (BlockPos pos : originals.keySet()) {
            if (!level.setBlock(pos, part, flags)) {
                rollback(level, originals);
                return false;
            }
        }

        UUID structureId = UUID.randomUUID();
        BlockPos controllerPos = topLeft.below(height - 1);
        BlockPos leftHeadPos = topLeft.relative(right, width / 2 - 1);
        BlockPos rightHeadPos = leftHeadPos.relative(right);
        BlockState controllerState = ModBlocks.DRAPERY_CONTROLLER.get().defaultBlockState()
                .setValue(DraperyControllerBlock.FACING, facing);
        BlockState leftHeadState = ModBlocks.DRAPERY_HEAD.get().defaultBlockState()
                .setValue(DraperyHeadBlock.FACING, facing)
                .setValue(DraperyHeadBlock.SIDE, DraperySide.LEFT);
        BlockState rightHeadState = leftHeadState.setValue(DraperyHeadBlock.SIDE, DraperySide.RIGHT);

        if (!level.setBlock(controllerPos, controllerState, flags)
                || !level.setBlock(leftHeadPos, leftHeadState, flags)
                || !level.setBlock(rightHeadPos, rightHeadState, flags)
                || !(level.getBlockEntity(controllerPos) instanceof DraperyControllerBE controller)
                || !(level.getBlockEntity(leftHeadPos) instanceof DraperyHeadBE leftHead)
                || !(level.getBlockEntity(rightHeadPos) instanceof DraperyHeadBE rightHead)) {
            rollback(level, originals);
            return false;
        }

        controller.initialize(structureId, width, height, color);
        leftHead.initialize(controllerPos, structureId);
        rightHead.initialize(controllerPos, structureId);
        return true;
    }

    private static void rollback(Level level, Map<BlockPos, BlockState> originals) {
        int flags = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS;
        originals.forEach((pos, state) -> level.setBlock(pos, state, flags));
    }

    private static InteractionResult fail(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args), true);
        return InteractionResult.FAIL;
    }
}
