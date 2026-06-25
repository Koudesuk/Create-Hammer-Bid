package com.koudesuk.createhammerbid.block;

import java.util.UUID;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.blockentity.DraperyControllerBE;
import com.koudesuk.createhammerbid.blockentity.DraperyHeadBE;
import com.koudesuk.createhammerbid.item.data.DraperyColorData;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModItems;
import com.koudesuk.createhammerbid.registry.ModTriggers;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Bounded structure lookup and all-or-nothing mutation helpers. */
public final class DraperyStructure {
    private static final int MAX_WIDTH = 14;
    private static final int MAX_HEIGHT = 16;
    private static final ThreadLocal<Boolean> REMOVING = ThreadLocal.withInitial(() -> false);

    private DraperyStructure() {}

    public static boolean isRemoving() {
        return REMOVING.get();
    }

    public static <T> T suppressCallbacks(Supplier<T> action) {
        boolean previous = REMOVING.get();
        REMOVING.set(true);
        try {
            return action.get();
        } finally {
            REMOVING.set(previous);
        }
    }

    @Nullable
    public static DraperyControllerBE findController(BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof DraperyControllerBE controller)
            return controller;
        if (level.getBlockEntity(pos) instanceof DraperyHeadBE head)
            return head.getController();

        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Direction right = facing.getCounterClockWise();
            for (int down = 0; down < MAX_HEIGHT; down++) {
                for (int left = 0; left < MAX_WIDTH; left++) {
                    BlockPos candidate = pos.below(down).relative(right.getOpposite(), left);
                    if (level instanceof Level loadedLevel && !loadedLevel.hasChunkAt(candidate))
                        continue;
                    if (!(level.getBlockEntity(candidate) instanceof DraperyControllerBE possible))
                        continue;
                    if (possible.contains(pos))
                        return possible;
                }
            }
        }
        return null;
    }

    public static ItemInteractionResult dyeAt(Level level, BlockPos pos, Player player, ItemStack dye,
            DyeColor color) {
        DraperyControllerBE controller = findController(level, pos);
        if (controller == null)
            return ItemInteractionResult.FAIL;
        if (controller.getColor() == color)
            return ItemInteractionResult.SUCCESS;
        if (!level.isClientSide) {
            controller.setColor(color);
            if (player instanceof ServerPlayer serverPlayer)
                ModTriggers.DYED_DRAPERY.get().trigger(serverPlayer);
            if (!player.isCreative())
                dye.shrink(1);
        }
        return ItemInteractionResult.SUCCESS;
    }

    public static void destroyAt(Level level, BlockPos sourcePos, BlockPos dropPos, boolean dropKit) {
        if (isRemoving())
            return;
        DraperyControllerBE controller = findController(level, sourcePos);
        if (controller == null)
            return;

        ItemStack kit = createKitStack(controller);
        UUID structureId = controller.getStructureId();
        BlockPos topLeft = controller.getTopLeft();
        Direction right = controller.getRightDirection();
        suppressCallbacks(() -> {
            int flags = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS;
            for (int row = 0; row < controller.getHeight(); row++) {
                for (int column = 0; column < controller.getWidth(); column++) {
                    BlockPos pos = topLeft.relative(right, column).below(row);
                    BlockState state = level.getBlockState(pos);
                    if (isDrapery(state))
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
                }
            }
            for (int column = -1; column <= controller.getWidth(); column++) {
                BlockPos pos = topLeft.relative(right, column);
                if (!(level.getBlockEntity(pos) instanceof DraperyHeadBE head)
                        || !structureId.equals(head.getStructureId()))
                    continue;
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
            }
            return null;
        });

        if (dropKit)
            Block.popResource(level, dropPos, kit);
    }

    public static ItemStack createKitStack(DraperyControllerBE controller) {
        ItemStack stack = new ItemStack(ModItems.getDraperyKit(controller.getWidth()));
        if (controller.getColor() != DyeColor.WHITE)
            stack.set(ModDataComponents.DRAPERY_COLOR.get(), new DraperyColorData(controller.getColor()));
        return stack;
    }

    public static void clearForMovingHead(Level level, BlockPos pos, DraperyControllerBE controller) {
        if (level.isClientSide || !controller.contains(pos)
                || !level.getBlockState(pos).is(ModBlocks.DRAPERY_PART.get()))
            return;
        suppressCallbacks(() -> {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_MOVE_BY_PISTON);
            return null;
        });
    }

    public static boolean isDrapery(BlockState state) {
        return state.is(ModBlocks.DRAPERY_CONTROLLER.get())
                || state.is(ModBlocks.DRAPERY_PART.get())
                || state.is(ModBlocks.DRAPERY_HEAD.get());
    }
}
