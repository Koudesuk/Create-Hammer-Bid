package com.koudesuk.createhammerbid.blockentity;

import java.util.UUID;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.registry.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Minimal identity payload carried with a pull head while Create moves it. */
public class DraperyHeadBE extends BlockEntity {
    @Nullable
    private BlockPos controllerPos;
    @Nullable
    private UUID structureId;
    private int orphanTicks;

    public DraperyHeadBE(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DRAPERY_HEAD.get(), pos, state);
    }

    public void initialize(BlockPos controllerPos, UUID structureId) {
        this.controllerPos = controllerPos.immutable();
        this.structureId = structureId;
        setChanged();
        if (level != null && !level.isClientSide)
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
    }

    @Nullable
    public BlockPos getControllerPos() {
        return controllerPos;
    }

    @Nullable
    public UUID getStructureId() {
        return structureId;
    }

    @Nullable
    public DraperyControllerBE getController() {
        if (level == null || controllerPos == null || structureId == null)
            return null;
        if (!(level.getBlockEntity(controllerPos) instanceof DraperyControllerBE controller))
            return null;
        return structureId.equals(controller.getStructureId()) ? controller : null;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, DraperyHeadBE head) {
        if (level.isClientSide || head.controllerPos == null || !level.hasChunkAt(head.controllerPos))
            return;
        if (head.getController() != null) {
            head.orphanTicks = 0;
            return;
        }
        if (++head.orphanTicks > 2)
            level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_MOVE_BY_PISTON);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (controllerPos != null)
            tag.put("Controller", NbtUtils.writeBlockPos(controllerPos));
        if (structureId != null)
            tag.putUUID("StructureId", structureId);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        controllerPos = NbtUtils.readBlockPos(tag, "Controller").orElse(null);
        structureId = tag.hasUUID("StructureId") ? tag.getUUID("StructureId") : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
