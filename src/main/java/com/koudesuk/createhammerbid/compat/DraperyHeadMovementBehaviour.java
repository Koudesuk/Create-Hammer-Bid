package com.koudesuk.createhammerbid.compat;

import java.util.UUID;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.block.DraperyHeadBlock;
import com.koudesuk.createhammerbid.block.DraperyStructure;
import com.koudesuk.createhammerbid.block.DraperySide;
import com.koudesuk.createhammerbid.blockentity.DraperyControllerBE;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

/** Reports a moving pull head through Create's supported actor API. */
public class DraperyHeadMovementBehaviour implements MovementBehaviour {
    @Override
    public void startMoving(MovementContext context) {
        DraperyControllerBE controller = resolveController(context);
        if (controller != null) {
            controller.setHeadMoving(context.state.getValue(DraperyHeadBlock.SIDE), true);
            controller.queueRepair();
        }
    }

    @Override
    public void tick(MovementContext context) {
        if (context.data.getBoolean("Orphaned") || context.position == null)
            return;

        DraperyControllerBE controller = resolveController(context);
        if (controller == null) {
            removeOrphanIfLoaded(context);
            return;
        }
        context.stall = false;

        DraperySide side = context.state.getValue(DraperyHeadBlock.SIDE);
        controller.setHeadMoving(side, true);
        controller.reportHead(side, context.position);

        BlockPos occupied = BlockPos.containing(context.position);
        var state = context.world.getBlockState(occupied);
        if (DraperyStructure.isDrapery(state)) {
            DraperyControllerBE occupiedController = DraperyStructure.findController(context.world, occupied);
            if (occupiedController == null
                    || !controller.getStructureId().equals(occupiedController.getStructureId())) {
                context.stall = true;
                return;
            }
        }
        if (state.is(ModBlocks.DRAPERY_PART.get())) {
            DraperyStructure.clearForMovingHead(context.world, occupied, controller);
            state = context.world.getBlockState(occupied);
        }
        if (!state.isAir() && !state.canBeReplaced()
                && !DraperyStructure.isDrapery(state))
            context.stall = true;
    }

    @Override
    public void stopMoving(MovementContext context) {
        DraperyControllerBE controller = resolveController(context);
        if (controller == null)
            return;
        if (context.position != null)
            controller.settleHead(context.state.getValue(DraperyHeadBlock.SIDE), context.position);
        controller.setHeadMoving(context.state.getValue(DraperyHeadBlock.SIDE), false);
        controller.queueRepair();
    }

    @Nullable
    private static DraperyControllerBE resolveController(MovementContext context) {
        CompoundTag data = context.blockEntityData;
        if (data == null)
            return null;
        BlockPos controllerPos = NbtUtils.readBlockPos(data, "Controller").orElse(null);
        UUID structureId = data.hasUUID("StructureId") ? data.getUUID("StructureId") : null;
        if (controllerPos == null || structureId == null || !context.world.hasChunkAt(controllerPos))
            return null;
        if (!(context.world.getBlockEntity(controllerPos) instanceof DraperyControllerBE controller))
            return null;
        return structureId.equals(controller.getStructureId()) ? controller : null;
    }

    private static void removeOrphanIfLoaded(MovementContext context) {
        CompoundTag data = context.blockEntityData;
        if (data == null)
            return;
        BlockPos controllerPos = NbtUtils.readBlockPos(data, "Controller").orElse(null);
        if (controllerPos == null || !context.world.hasChunkAt(controllerPos))
            return;
        context.data.putBoolean("Orphaned", true);
        if (!context.world.isClientSide && context.contraption.entity != null)
            context.contraption.entity.setBlock(context.localPos,
                    new StructureBlockInfo(context.localPos, Blocks.AIR.defaultBlockState(), null));
    }
}
