package com.koudesuk.createhammerbid.blockentity;

import java.util.UUID;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.block.DraperyHeadBlock;
import com.koudesuk.createhammerbid.block.DraperySide;
import com.koudesuk.createhammerbid.block.DraperyStructure;
import com.koudesuk.createhammerbid.registry.ModBlockEntities;
import com.koudesuk.createhammerbid.registry.ModBlocks;
import com.simibubi.create.content.contraptions.gantry.GantryContraptionEntity;
import com.simibubi.create.foundation.blockEntity.SyncedBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Sole owner of one generated Drapery rectangle. */
public class DraperyControllerBE extends SyncedBlockEntity {
    private static final int HEAD_SEARCH_PADDING = 1;

    private UUID structureId = UUID.randomUUID();
    private int width = 4;
    private int height = 2;
    private DyeColor color = DyeColor.WHITE;

    private Vec3 leftHead;
    private Vec3 previousLeftHead;
    private Vec3 rightHead;
    private Vec3 previousRightHead;
    // While a head rides a Gantry contraption we keep a live handle to it so the renderer can sample
    // the exact same interpolated transform Create uses for the carriage itself, frame for frame.
    @Nullable
    private GantryContraptionEntity leftCarrier;
    @Nullable
    private GantryContraptionEntity rightCarrier;
    @Nullable
    private BlockPos leftCarrierLocal;
    @Nullable
    private BlockPos rightCarrierLocal;
    private long leftReportTick = Long.MIN_VALUE;
    private long rightReportTick = Long.MIN_VALUE;
    private boolean initialized;
    private int repairDelay;
    private boolean leftMoving;
    private boolean rightMoving;
    private boolean headSyncPending;
    private int auditGrace = 40;

    public DraperyControllerBE(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DRAPERY_CONTROLLER.get(), pos, state);
    }

    public void initialize(UUID structureId, int width, int height, DyeColor color) {
        this.structureId = structureId;
        this.width = sanitizeWidth(width);
        this.height = Mth.clamp(height, 2, 16);
        this.color = color;
        this.leftHead = Vec3.atCenterOf(getClosedHeadPos(DraperySide.LEFT));
        this.previousLeftHead = leftHead;
        this.rightHead = Vec3.atCenterOf(getClosedHeadPos(DraperySide.RIGHT));
        this.previousRightHead = rightHead;
        this.initialized = true;
        setChangedAndSync();
    }

    public UUID getStructureId() {
        return structureId;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public DyeColor getColor() {
        return color;
    }

    public Direction getFacing() {
        return getBlockState().getValue(com.koudesuk.createhammerbid.block.DraperyControllerBlock.FACING);
    }

    public Direction getRightDirection() {
        return getFacing().getCounterClockWise();
    }

    public BlockPos getTopLeft() {
        return worldPosition.above(height - 1);
    }

    public BlockPos getClosedHeadPos(DraperySide side) {
        int offset = side == DraperySide.LEFT ? width / 2 - 1 : width / 2;
        return getTopLeft().relative(getRightDirection(), offset);
    }

    public BlockPos getOpenHeadPos(DraperySide side) {
        return side == DraperySide.LEFT
                ? getTopLeft().relative(getRightDirection().getOpposite())
                : getTopLeft().relative(getRightDirection(), width);
    }

    public Vec3 getHeadPosition(DraperySide side, float partialTick) {
        // Riding a contraption: sample its transform at the real render partialTick. toGlobalVector's
        // anchor is NOT interpolated (it returns the current tick position regardless of partialTick),
        // so we blend the previous-anchor and current-anchor results ourselves - exactly the lerp the
        // contraption renderer applies to the carriage, giving identical buttery motion with no lag.
        GantryContraptionEntity carrier = side == DraperySide.LEFT ? leftCarrier : rightCarrier;
        BlockPos local = side == DraperySide.LEFT ? leftCarrierLocal : rightCarrierLocal;
        if (carrier != null && !carrier.isRemoved() && carrier.getContraption() != null && local != null) {
            Vec3 center = Vec3.atCenterOf(local);
            Vec3 previousAnchor = carrier.toGlobalVector(center, partialTick, true);
            Vec3 currentAnchor = carrier.toGlobalVector(center, partialTick, false);
            return previousAnchor.lerp(currentAnchor, partialTick);
        }

        Vec3 current = side == DraperySide.LEFT ? leftHead : rightHead;
        Vec3 previous = side == DraperySide.LEFT ? previousLeftHead : previousRightHead;
        if (current == null)
            current = Vec3.atCenterOf(getClosedHeadPos(side));
        if (previous == null)
            previous = current;
        return previous.lerp(current, partialTick);
    }

    public boolean contains(BlockPos pos) {
        BlockPos topLeft = getTopLeft();
        int dy = topLeft.getY() - pos.getY();
        if (dy < 0 || dy >= height)
            return false;
        Direction right = getRightDirection();
        int dx = pos.getX() - topLeft.getX();
        int dz = pos.getZ() - topLeft.getZ();
        int along = dx * right.getStepX() + dz * right.getStepZ();
        int normal = dx * getFacing().getStepX() + dz * getFacing().getStepZ();
        return normal == 0 && along >= 0 && along < width;
    }

    public boolean isVisibleAt(BlockPos pos) {
        if (!contains(pos))
            return true;
        BlockPos topLeft = getTopLeft();
        Direction right = getRightDirection();
        int dx = pos.getX() - topLeft.getX();
        int dz = pos.getZ() - topLeft.getZ();
        int along = dx * right.getStepX() + dz * right.getStepZ();
        Vec3 origin = Vec3.atCenterOf(topLeft);
        Vec3 left = getHeadPosition(DraperySide.LEFT, 1);
        Vec3 rightHeadPos = getHeadPosition(DraperySide.RIGHT, 1);
        double leftAlong = left.subtract(origin).dot(Vec3.atLowerCornerOf(right.getNormal()));
        double rightAlong = rightHeadPos.subtract(origin).dot(Vec3.atLowerCornerOf(right.getNormal()));
        float epsilon = 0.001F;
        return along < leftAlong + 1 - epsilon || along + 1 > rightAlong + epsilon;
    }

    public void setColor(DyeColor color) {
        if (this.color == color)
            return;
        this.color = color;
        setChangedAndSync();
    }

    public void reportHead(DraperySide side, Vec3 position) {
        boolean changed;
        if (side == DraperySide.LEFT) {
            changed = hasMoved(leftHead, position);
            repairPreviousHeadCell(leftHead, position);
            if (changed) {
                previousLeftHead = leftHead == null ? position : leftHead;
                leftHead = position;
            }
            leftReportTick = level == null ? 0 : level.getGameTime();
        } else {
            changed = hasMoved(rightHead, position);
            repairPreviousHeadCell(rightHead, position);
            if (changed) {
                previousRightHead = rightHead == null ? position : rightHead;
                rightHead = position;
            }
            rightReportTick = level == null ? 0 : level.getGameTime();
        }
        repairDelay = 2;
        if (changed && level != null && !level.isClientSide) {
            setChanged();
            headSyncPending = true;
        }
    }

    private static boolean hasMoved(@Nullable Vec3 current, Vec3 next) {
        return current == null || current.distanceToSqr(next) > 0.000001;
    }

    private void repairPreviousHeadCell(@Nullable Vec3 previous, Vec3 current) {
        if (level == null || level.isClientSide || previous == null)
            return;
        BlockPos oldPos = BlockPos.containing(previous);
        if (oldPos.equals(BlockPos.containing(current)) || !contains(oldPos) || !level.getBlockState(oldPos).isAir())
            return;
        level.setBlock(oldPos, ModBlocks.DRAPERY_PART.get().defaultBlockState()
                .setValue(com.koudesuk.createhammerbid.block.DraperyPartBlock.FACING, getFacing()),
                Block.UPDATE_ALL);
    }

    public void queueRepair() {
        repairDelay = Math.max(repairDelay, 2);
    }

    public void settleHead(DraperySide side, Vec3 position) {
        reportHead(side, position);
    }

    public void setHeadMoving(DraperySide side, boolean moving) {
        if (side == DraperySide.LEFT)
            leftMoving = moving;
        else
            rightMoving = moving;
        queueRepair();
    }

    public static void tick(Level level, BlockPos pos, BlockState state, DraperyControllerBE controller) {
        if (!controller.initialized)
            return;

        controller.findMovingHeads();
        controller.findStationaryHeads();
        if (!level.isClientSide && controller.headSyncPending) {
            controller.headSyncPending = false;
            controller.setChangedAndSync();
        }
        if (controller.auditGrace > 0)
            controller.auditGrace--;
        if (controller.repairDelay > 0) {
            controller.repairDelay--;
            if (controller.repairDelay == 0 && !level.isClientSide)
                controller.repairVacatedHeadCells();
        }
        if (!level.isClientSide && controller.auditGrace == 0
                && !controller.leftMoving && !controller.rightMoving && controller.repairDelay == 0
                && level.getGameTime() % 20 == Math.floorMod(pos.hashCode(), 20)
                && !controller.isRectangleIntact())
            DraperyStructure.destroyAt(level, pos, pos, false);
    }

    /**
     * MovementBehaviour is useful for actor-side collision handling, but it is not
     * a reliable identity channel for a world-owned renderer. The moving
     * contraption already owns the authoritative block transform, so read it
     * directly and match the captured head by structure id.
     */
    private void findMovingHeads() {
        if (level == null)
            return;

        boolean foundLeft = false;
        boolean foundRight = false;
        BlockPos topLeft = getTopLeft();
        BlockPos topRight = topLeft.relative(getRightDirection(), width - 1);
        AABB searchBounds = new AABB(topLeft).minmax(new AABB(topRight));
        // A head parked on a longer rail can sit well outside the structure footprint. Grow the search
        // to wherever the heads last were, so when the carriage re-assembles to close we catch the
        // contraption immediately instead of the curtain snapping once it re-enters the footprint.
        if (leftHead != null)
            searchBounds = searchBounds.minmax(new AABB(BlockPos.containing(leftHead)));
        if (rightHead != null)
            searchBounds = searchBounds.minmax(new AABB(BlockPos.containing(rightHead)));
        searchBounds = searchBounds.inflate(2);

        for (GantryContraptionEntity entity : level.getEntitiesOfClass(
                GantryContraptionEntity.class, searchBounds)) {
            if (entity.getContraption() == null)
                continue;
            for (var info : entity.getContraption().getBlocks().values()) {
                if (!info.state().is(ModBlocks.DRAPERY_HEAD.get()))
                    continue;
                CompoundTag data = info.nbt();
                if (data == null || !data.hasUUID("StructureId")
                        || !structureId.equals(data.getUUID("StructureId")))
                    continue;

                DraperySide side = info.state().getValue(DraperyHeadBlock.SIDE);
                BlockPos local = info.pos();
                Vec3 position = entity.toGlobalVector(Vec3.atCenterOf(local), 1);
                reportHead(side, position);
                if (side == DraperySide.LEFT) {
                    foundLeft = true;
                    leftCarrier = entity;
                    leftCarrierLocal = local;
                } else {
                    foundRight = true;
                    rightCarrier = entity;
                    rightCarrierLocal = local;
                }
            }
        }

        leftMoving = foundLeft;
        rightMoving = foundRight;
        if (!foundLeft) {
            leftCarrier = null;
            leftCarrierLocal = null;
        }
        if (!foundRight) {
            rightCarrier = null;
            rightCarrierLocal = null;
        }
    }

    private void findStationaryHeads() {
        if (level == null)
            return;
        Direction right = getRightDirection();
        BlockPos topLeft = getTopLeft();
        for (int i = -HEAD_SEARCH_PADDING; i <= width; i++) {
            BlockPos candidate = topLeft.relative(right, i);
            BlockState state = level.getBlockState(candidate);
            if (!state.is(ModBlocks.DRAPERY_HEAD.get())
                    || !(level.getBlockEntity(candidate) instanceof DraperyHeadBE head)
                    || !structureId.equals(head.getStructureId()))
                continue;
            DraperySide side = state.getValue(DraperyHeadBlock.SIDE);
            if (side == DraperySide.LEFT ? leftMoving : rightMoving)
                continue;
            long last = side == DraperySide.LEFT ? leftReportTick : rightReportTick;
            if (level.getGameTime() - last > 2) {
                Vec3 position = Vec3.atCenterOf(candidate);
                Vec3 current = side == DraperySide.LEFT ? leftHead : rightHead;
                if (current == null || current.distanceToSqr(position) > 0.0001)
                    settleHead(side, position);
                else
                    reportHead(side, position);
            }
        }
    }

    private void repairVacatedHeadCells() {
        if (level == null)
            return;
        BlockPos topLeft = getTopLeft();
        Direction right = getRightDirection();
        for (int i = 0; i < width; i++) {
            BlockPos pos = topLeft.relative(right, i);
            if (level.getBlockState(pos).isAir())
                level.setBlock(pos, ModBlocks.DRAPERY_PART.get().defaultBlockState()
                        .setValue(com.koudesuk.createhammerbid.block.DraperyPartBlock.FACING, getFacing()),
                        Block.UPDATE_ALL);
        }
    }

    private boolean isRectangleIntact() {
        if (level == null)
            return true;
        BlockPos topLeft = getTopLeft();
        Direction right = getRightDirection();
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                BlockState state = level.getBlockState(topLeft.relative(right, column).below(row));
                // Pull heads temporarily clear their current top-row cell while mounted.
                if (row == 0 && state.isAir())
                    continue;
                if (!DraperyStructure.isDrapery(state))
                    return false;
            }
        }
        return true;
    }

    private void setChangedAndSync() {
        notifyUpdate();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putUUID("StructureId", structureId);
        tag.putInt("Width", width);
        tag.putInt("Height", height);
        tag.putInt("Color", color.getId());
        tag.putBoolean("Initialized", initialized);
        writeVec(tag, "LeftHead", leftHead);
        writeVec(tag, "RightHead", rightHead);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        boolean interpolate = initialized && level != null && level.isClientSide;
        Vec3 oldLeftHead = leftHead;
        Vec3 oldRightHead = rightHead;
        structureId = tag.hasUUID("StructureId") ? tag.getUUID("StructureId") : UUID.randomUUID();
        width = sanitizeWidth(tag.getInt("Width"));
        height = Mth.clamp(tag.getInt("Height"), 2, 16);
        color = DyeColor.byId(tag.getInt("Color"));
        initialized = tag.getBoolean("Initialized");
        leftHead = readVec(tag, "LeftHead", Vec3.atCenterOf(getClosedHeadPos(DraperySide.LEFT)));
        previousLeftHead = interpolate && oldLeftHead != null ? oldLeftHead : leftHead;
        rightHead = readVec(tag, "RightHead", Vec3.atCenterOf(getClosedHeadPos(DraperySide.RIGHT)));
        previousRightHead = interpolate && oldRightHead != null ? oldRightHead : rightHead;
    }

    private static void writeVec(CompoundTag tag, String key, @Nullable Vec3 value) {
        if (value == null)
            return;
        tag.putDouble(key + "X", value.x);
        tag.putDouble(key + "Y", value.y);
        tag.putDouble(key + "Z", value.z);
    }

    private static Vec3 readVec(CompoundTag tag, String key, Vec3 fallback) {
        return tag.contains(key + "X")
                ? new Vec3(tag.getDouble(key + "X"), tag.getDouble(key + "Y"), tag.getDouble(key + "Z"))
                : fallback;
    }

    private static int sanitizeWidth(int width) {
        return switch (width) {
            case 4, 6, 8, 10, 12, 14 -> width;
            default -> 4;
        };
    }

}
