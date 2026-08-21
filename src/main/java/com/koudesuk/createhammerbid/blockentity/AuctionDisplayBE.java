package com.koudesuk.createhammerbid.blockentity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.block.AuctionDisplayBlock;
import com.koudesuk.createhammerbid.menu.AuctionDisplayMenu;
import com.koudesuk.createhammerbid.registry.ModBlockEntities;
import com.koudesuk.createhammerbid.registry.ModBlocks;

import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.items.ItemStackHandler;

import org.joml.Vector3f;

import com.koudesuk.createhammerbid.item.SpecimenCapsuleItem;

/**
 * Block entity for the Auction Display Case multiblock.
 *
 * <p>Unlike Create's {@code ConnectivityHandler} (which forms volume-maximising,
 * position-agnostic <em>cuboids</em>), this case forms <em>cubes</em> of side 1, 2 or 3 that must
 * stay put once formed. We therefore use a small, self-contained, deterministic algorithm:
 * flood-fill the face-connected region of cases, then tile it greedily preferring the lowest
 * corner and the largest cube size. That tiling is a pure function of the block geometry, so it is
 * stable (adding blocks that do not complete a bigger cube never shifts an existing one) and has no
 * special cases.</p>
 */
public class AuctionDisplayBE extends BlockEntity implements MenuProvider {
    private static final int MAX_SIZE = 3;
    /** Hard cap on a connected region; far beyond any realistic build, guards against pathological scans. */
    private static final int MAX_REGION = 4096;

    /** Guards against re-entrant connectivity updates triggered by our own block-state writes. */
    private static boolean recomputing = false;

    protected final ItemStackHandler inventory = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            super.onContentsChanged(slot);
            // Empty case = public case: ownership lives exactly as long as the displayed item.
            if (getStackInSlot(0).isEmpty()) {
                ownerUuid = null;
                ownerName = "";
            }
            setChanged();
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
            }
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }
    };

    private BlockPos controller; // null => this block is the controller
    private BlockPos lastKnownPos;
    private int size = 1;        // cube side length (1, 2 or 3)
    private boolean needsUpdate = true;
    private boolean isRemoving = false;

    /** Running auction on this case; controller-only, synced to clients for slot locking. */
    @Nullable
    private UUID auctionId;
    /** One-shot guard: re-check the referenced auction with the manager after loading. */
    private boolean auctionReconciled = false;
    /** Throttles the once-per-second check for packages waiting on a packing station. */
    private int flushCounter;

    /**
     * Player who placed the displayed item; controller-only, synced for client-side slot checks.
     * Cleared automatically whenever the display slot empties (item taken back, sold item claimed,
     * auction cancelled and retrieved) - the case is public exactly while it is empty.
     */
    @Nullable
    private UUID ownerUuid;
    private String ownerName = "";

    public AuctionDisplayBE(BlockPos pos, BlockState state) {
        this(ModBlockEntities.AUCTION_DISPLAY_CASE.get(), pos, state);
    }

    public AuctionDisplayBE(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    // ------------------------------------------------------------------------
    // Public API used by the block, renderer and menu
    // ------------------------------------------------------------------------

    public boolean isController() {
        return controller == null || worldPosition.equals(controller);
    }

    public BlockPos getController() {
        return isController() ? worldPosition : controller;
    }

    public AuctionDisplayBE getControllerBE() {
        if (isController())
            return this;
        if (level == null)
            return null;
        return level.getBlockEntity(controller) instanceof AuctionDisplayBE be ? be : null;
    }

    /** Cube side length of the structure this block belongs to (1, 2 or 3). */
    public int getWidth() {
        return size;
    }

    /** Inventory that should be displayed/interacted with: always the controller's single slot. */
    public ItemStackHandler getInventory() {
        if (isController())
            return inventory;
        AuctionDisplayBE controllerBE = getControllerBE();
        return controllerBE != null ? controllerBE.getInventory() : inventory;
    }

    /** This block's own slot regardless of controller; used when dropping contents on removal. */
    public ItemStackHandler getOwnInventory() {
        return inventory;
    }

    public ItemStack getDisplayedItem() {
        return getInventory().getStackInSlot(0);
    }

    // ------------------------------------------------------------------------
    // Auction link (controller only)
    // ------------------------------------------------------------------------

    /** Raw auction id stored on this block; resolve the controller first for lookups. */
    @Nullable
    public UUID getAuctionId() {
        return auctionId;
    }

    public void setAuction(UUID id) {
        auctionId = id;
        auctionReconciled = true;
        setChanged();
        if (level != null && !level.isClientSide)
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
    }

    public void clearAuction() {
        if (auctionId == null)
            return;
        auctionId = null;
        setChanged();
        if (level != null && !level.isClientSide)
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
    }

    /** Empties the display slot after a settlement; the item now belongs to the auction winner. */
    public void clearDisplaySlot() {
        getInventory().setStackInSlot(0, ItemStack.EMPTY);
    }

    /** True while an auction occupies this case; the display slot must not be touched then. */
    public boolean isDisplayLocked() {
        AuctionDisplayBE controllerBE = getControllerBE();
        return controllerBE != null && controllerBE.auctionId != null;
    }

    // ------------------------------------------------------------------------
    // Packing station attachment (any face of the multiblock counts)
    // ------------------------------------------------------------------------

    /** Every position directly adjacent to the cube's outer shell, in deterministic order. */
    private static List<BlockPos> shellNeighbors(BlockPos origin, int n) {
        List<BlockPos> result = new ArrayList<>(6 * n * n);
        for (int a = 0; a < n; a++) {
            for (int b = 0; b < n; b++) {
                result.add(origin.offset(a, -1, b));
                result.add(origin.offset(a, n, b));
                result.add(origin.offset(a, b, -1));
                result.add(origin.offset(a, b, n));
                result.add(origin.offset(-1, a, b));
                result.add(origin.offset(n, a, b));
            }
        }
        return result;
    }

    /** True if at least one Auction Packing Station touches this multiblock. Works client-side. */
    public boolean hasPackingStation() {
        AuctionDisplayBE controllerBE = getControllerBE();
        if (controllerBE == null || level == null)
            return false;
        for (BlockPos pos : shellNeighbors(controllerBE.worldPosition, controllerBE.size))
            if (level.getBlockState(pos).is(ModBlocks.AUCTION_PACKING_STATION.get()))
                return true;
        return false;
    }

    /** All packing stations attached to this multiblock, in deterministic scan order. */
    public List<AuctionPackingStationBE> findAttachedStations() {
        AuctionDisplayBE controllerBE = getControllerBE();
        if (controllerBE == null || level == null)
            return List.of();
        List<AuctionPackingStationBE> stations = new ArrayList<>();
        for (BlockPos pos : shellNeighbors(controllerBE.worldPosition, controllerBE.size))
            if (level.getBlockEntity(pos) instanceof AuctionPackingStationBE station)
                stations.add(station);
        return stations;
    }

    /** First attached station that can still take a package; null when none can. */
    @Nullable
    public AuctionPackingStationBE findStationWithSpace() {
        for (AuctionPackingStationBE station : findAttachedStations())
            if (!station.isFull())
                return station;
        return null;
    }

    /**
     * True while this case must refuse new display items and new auctions: every attached station
     * is stuffed (8 packages each), or a finished sale is still waiting to hand its package over.
     * A case with no station at all is not "locked" - that is the separate no-station gate.
     */
    public boolean isStationLocked() {
        AuctionDisplayBE controllerBE = getControllerBE();
        if (controllerBE == null || level == null)
            return false;
        if (level instanceof ServerLevel serverLevel
                && AuctionManager.get(serverLevel.getServer()).hasPendingPackages(
                        GlobalPos.of(level.dimension(), controllerBE.worldPosition.immutable())))
            return true;
        List<AuctionPackingStationBE> stations = findAttachedStations();
        if (stations.isEmpty())
            return false;
        for (AuctionPackingStationBE station : stations)
            if (!station.isFull())
                return false;
        return true;
    }

    // ------------------------------------------------------------------------
    // Display item ownership (controller only)
    // ------------------------------------------------------------------------

    /** UUID of whoever placed the displayed item; null while the case is empty (= public). */
    @Nullable
    public UUID getOwnerUuid() {
        AuctionDisplayBE controllerBE = getControllerBE();
        return controllerBE != null ? controllerBE.ownerUuid : null;
    }

    public String getOwnerName() {
        AuctionDisplayBE controllerBE = getControllerBE();
        return controllerBE != null ? controllerBE.ownerName : "";
    }

    public void setOwner(UUID uuid, String name) {
        AuctionDisplayBE controllerBE = getControllerBE();
        if (controllerBE == null)
            return;
        controllerBE.ownerUuid = uuid;
        controllerBE.ownerName = name;
        controllerBE.setChanged();
        if (level != null && !level.isClientSide)
            level.sendBlockUpdated(controllerBE.worldPosition, controllerBE.getBlockState(),
                    controllerBE.getBlockState(), Block.UPDATE_ALL);
    }

    /** True if {@code player} may take or replace the displayed item right now. */
    public boolean mayEditDisplay(UUID player) {
        UUID owner = getOwnerUuid();
        return owner == null || owner.equals(player);
    }

    public void setRemoving() {
        this.isRemoving = true;
    }

    /** Marks this block for a connectivity re-evaluation on the next server tick. */
    public void requestUpdate() {
        if (recomputing)
            return;
        needsUpdate = true;
        setChanged();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.create_hammer_bid.auction_display_case");
    }

    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory playerInventory, Player player) {
        return new AuctionDisplayMenu(windowId, playerInventory, this);
    }

    // ------------------------------------------------------------------------
    // Ticking
    // ------------------------------------------------------------------------

    public static void tick(Level level, BlockPos pos, BlockState state, AuctionDisplayBE be) {
        if (level.isClientSide) {
            if (be.isController())
                be.spawnOvercompressedParticles(level, pos);
            return;
        }

        if (be.lastKnownPos == null) {
            be.lastKnownPos = pos.immutable();
        } else if (!be.lastKnownPos.equals(pos)) {
            // Moved (e.g. by a piston); re-evaluate the new neighbourhood.
            be.needsUpdate = true;
            be.lastKnownPos = pos.immutable();
        }

        if (be.needsUpdate)
            recompute(level, pos);

        // The settlement may have happened while this chunk was unloaded; sync up once per load.
        if (!be.auctionReconciled && be.isController()) {
            be.auctionReconciled = true;
            if (be.auctionId != null && level instanceof ServerLevel serverLevel)
                AuctionManager.get(serverLevel.getServer()).reconcileDisplay(be);
        }

        // Hand packages held back by settlement (no station / station full / chunk unloaded) to an
        // attached station as soon as one has space again.
        if (be.isController() && level instanceof ServerLevel serverLevel && ++be.flushCounter >= 20) {
            be.flushCounter = 0;
            AuctionManager manager = AuctionManager.get(serverLevel.getServer());
            if (manager.hasPendingPackages(GlobalPos.of(level.dimension(), pos.immutable())))
                manager.flushPendingPackages(serverLevel.getServer(), be);
        }
    }

    /**
     * Over-compressed specimens are the collector pieces of the auction house, so a case holding
     * one hums with a slow rainbow halo plus the odd rising spark. Client-only decoration: it
     * reads the displayed stack and nothing else, and never runs for ordinary items.
     */
    private void spawnOvercompressedParticles(Level level, BlockPos pos) {
        ItemStack stack = getDisplayedItem();
        if (stack.isEmpty() || !SpecimenCapsuleItem.isOvercompressed(stack))
            return;

        int size = getWidth();
        double centerX = pos.getX() + size / 2.0;
        double centerY = pos.getY() + size * 0.5;
        double centerZ = pos.getZ() + size / 2.0;
        long time = level.getGameTime();

        // Two motes on opposite ends of a slowly turning, gently bobbing ring.
        if (time % 2 == 0) {
            double radius = size * 0.34;
            double angle = time * 0.08;
            double bob = Math.sin(time * 0.06) * size * 0.12;
            for (int i = 0; i < 2; i++) {
                double a = angle + i * Math.PI;
                int rgb = Mth.hsvToRgb(((time % 160L) / 160f + i * 0.5f) % 1f, 0.85f, 1f);
                DustParticleOptions dust = new DustParticleOptions(new Vector3f(
                        ((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f),
                        0.6f * size);
                level.addParticle(dust, centerX + Math.cos(a) * radius, centerY + bob,
                        centerZ + Math.sin(a) * radius, 0, 0, 0);
            }
        }

        if (level.random.nextInt(6) == 0)
            level.addParticle(ParticleTypes.END_ROD,
                    centerX + (level.random.nextDouble() - 0.5) * size * 0.5,
                    pos.getY() + size * 0.2,
                    centerZ + (level.random.nextDouble() - 0.5) * size * 0.5,
                    0, 0.015 * size, 0);
    }

    // ------------------------------------------------------------------------
    // Connectivity: deterministic cube tiling
    // ------------------------------------------------------------------------

    /** Re-tiles the whole face-connected region of cases that contains {@code seed}. Server only. */
    private static void recompute(Level level, BlockPos seed) {
        if (level.isClientSide)
            return;

        Set<BlockPos> region = collectRegion(level, seed);
        if (region.isEmpty())
            return;

        Map<BlockPos, BlockPos> controllerOf = new HashMap<>(); // cube member -> controller (cube min corner)
        Map<BlockPos, Integer> sizeOf = new HashMap<>();        // cube member -> cube side
        Set<BlockPos> claimed = new HashSet<>();

        // Phase 1 - keep already-formed cubes anchored where they are. A formed cube only ever
        // changes by (a) losing a member (it is no longer complete, so it dissolves and is re-tiled
        // below) or (b) growing into a bigger complete cube. It NEVER shifts just because blocks were
        // placed next to it. This is what locks the structure's position.
        Map<BlockPos, Integer> existing = new HashMap<>();
        for (BlockPos pos : region) {
            if (level.getBlockEntity(pos) instanceof AuctionDisplayBE be && be.isController() && be.getWidth() >= 2)
                existing.put(pos, be.getWidth());
        }
        List<BlockPos> existingCorners = new ArrayList<>(existing.keySet());
        existingCorners.sort(Comparator
                .<BlockPos>comparingInt(c -> -existing.get(c)) // largest existing cube first
                .thenComparingInt(BlockPos::getX)
                .thenComparingInt(BlockPos::getY)
                .thenComparingInt(BlockPos::getZ));

        for (BlockPos corner : existingCorners) {
            int n = existing.get(corner);
            if (!cubeAvailable(region, claimed, corner, n))
                continue; // a member was removed (or it was absorbed) -> let it dissolve / be re-tiled

            BlockPos target = corner;
            int targetSize = n;
            for (int m = MAX_SIZE; m > n; m--) {
                BlockPos grown = findGrowthCorner(region, claimed, corner, n, m);
                if (grown != null) {
                    target = grown;
                    targetSize = m;
                    break;
                }
            }
            claimCube(controllerOf, sizeOf, claimed, target, targetSize);
        }

        // Phase 2 - form brand-new cubes from the remaining (freshly placed) blocks: lowest corner
        // first, largest size first.
        List<BlockPos> corners = new ArrayList<>(region);
        corners.sort(Comparator.<BlockPos>comparingInt(BlockPos::getX)
                .thenComparingInt(BlockPos::getY)
                .thenComparingInt(BlockPos::getZ));
        for (BlockPos corner : corners) {
            if (claimed.contains(corner))
                continue;
            for (int n = MAX_SIZE; n >= 2; n--) {
                if (cubeAvailable(region, claimed, corner, n)) {
                    claimCube(controllerOf, sizeOf, claimed, corner, n);
                    break;
                }
            }
        }

        recomputing = true;
        try {
            for (BlockPos pos : region) {
                if (!(level.getBlockEntity(pos) instanceof AuctionDisplayBE be))
                    continue;
                BlockPos origin = controllerOf.getOrDefault(pos, pos);
                int cubeSize = sizeOf.getOrDefault(pos, 1);
                be.apply(origin, cubeSize);
            }
            consolidateInventories(level, controllerOf);
            migrateAuctions(level, region, controllerOf);
        } finally {
            recomputing = false;
        }
    }

    /**
     * Re-tiling may demote a controller that carries a running auction into a member of a bigger
     * cube; the auction link must follow the item to the new controller (design doc 6.10).
     */
    private static void migrateAuctions(Level level, Set<BlockPos> region, Map<BlockPos, BlockPos> controllerOf) {
        if (!(level instanceof ServerLevel serverLevel))
            return;
        for (BlockPos pos : region) {
            if (!(level.getBlockEntity(pos) instanceof AuctionDisplayBE be) || be.auctionId == null)
                continue;
            BlockPos controllerPos = controllerOf.getOrDefault(pos, pos);
            if (controllerPos.equals(pos))
                continue; // still its own controller, nothing to migrate

            UUID id = be.auctionId;
            be.clearAuction();
            AuctionManager manager = AuctionManager.get(serverLevel.getServer());
            if (level.getBlockEntity(controllerPos) instanceof AuctionDisplayBE target
                    && target.auctionId == null) {
                target.setAuction(id);
                manager.onControllerMoved(id, GlobalPos.of(serverLevel.dimension(), controllerPos.immutable()));
            } else {
                // Two auctions merged into one cube: refund and drop the incoming one.
                manager.cancelAuctionById(serverLevel.getServer(), id);
            }
        }
    }

    private static Set<BlockPos> collectRegion(Level level, BlockPos seed) {
        Set<BlockPos> region = new HashSet<>();
        BlockPos start = seed.immutable();
        if (!(level.getBlockEntity(start) instanceof AuctionDisplayBE))
            return region;

        Deque<BlockPos> stack = new ArrayDeque<>();
        region.add(start);
        stack.push(start);
        while (!stack.isEmpty() && region.size() < MAX_REGION) {
            BlockPos current = stack.pop();
            for (Direction dir : Direction.values()) {
                BlockPos next = current.relative(dir).immutable();
                if (region.contains(next))
                    continue;
                if (level.getBlockEntity(next) instanceof AuctionDisplayBE) {
                    region.add(next);
                    stack.push(next);
                }
            }
        }
        return region;
    }

    /** True if every block of the {@code n}-cube at {@code corner} is present and not yet claimed. */
    private static boolean cubeAvailable(Set<BlockPos> region, Set<BlockPos> claimed, BlockPos corner, int n) {
        for (int dx = 0; dx < n; dx++) {
            for (int dy = 0; dy < n; dy++) {
                for (int dz = 0; dz < n; dz++) {
                    BlockPos pos = corner.offset(dx, dy, dz);
                    if (!region.contains(pos) || claimed.contains(pos))
                        return false;
                }
            }
        }
        return true;
    }

    private static void claimCube(Map<BlockPos, BlockPos> controllerOf, Map<BlockPos, Integer> sizeOf,
            Set<BlockPos> claimed, BlockPos corner, int n) {
        for (int dx = 0; dx < n; dx++) {
            for (int dy = 0; dy < n; dy++) {
                for (int dz = 0; dz < n; dz++) {
                    BlockPos member = corner.offset(dx, dy, dz);
                    claimed.add(member);
                    controllerOf.put(member, corner);
                    sizeOf.put(member, n);
                }
            }
        }
    }

    /**
     * Finds a corner for an {@code outerSize}-cube that fully contains the existing
     * {@code innerSize}-cube at {@code inner} and is itself complete and unclaimed. Prefers keeping
     * the existing corner (no controller movement); otherwise returns the lowest valid corner, or
     * {@code null} if the cube cannot grow.
     */
    private static BlockPos findGrowthCorner(Set<BlockPos> region, Set<BlockPos> claimed,
            BlockPos inner, int innerSize, int outerSize) {
        int span = outerSize - innerSize;
        BlockPos best = null;
        for (int dx = 0; dx <= span; dx++) {
            for (int dy = 0; dy <= span; dy++) {
                for (int dz = 0; dz <= span; dz++) {
                    BlockPos candidate = inner.offset(-dx, -dy, -dz);
                    if (!cubeAvailable(region, claimed, candidate, outerSize))
                        continue;
                    if (dx == 0 && dy == 0 && dz == 0)
                        return candidate; // keep the existing corner: zero controller movement
                    best = lowestCorner(best, candidate);
                }
            }
        }
        return best;
    }

    private static BlockPos lowestCorner(BlockPos a, BlockPos b) {
        if (a == null)
            return b;
        if (b.getX() != a.getX())
            return b.getX() < a.getX() ? b : a;
        if (b.getY() != a.getY())
            return b.getY() < a.getY() ? b : a;
        return b.getZ() < a.getZ() ? b : a;
    }

    /** Moves displayed items from cube members into their controller, dropping any overflow. */
    private static void consolidateInventories(Level level, Map<BlockPos, BlockPos> controllerOf) {
        for (Map.Entry<BlockPos, BlockPos> entry : controllerOf.entrySet()) {
            BlockPos memberPos = entry.getKey();
            BlockPos controllerPos = entry.getValue();
            if (memberPos.equals(controllerPos))
                continue;
            if (!(level.getBlockEntity(memberPos) instanceof AuctionDisplayBE memberBE))
                continue;

            ItemStack stack = memberBE.inventory.getStackInSlot(0);
            if (stack.isEmpty())
                continue;

            // Carry the item's ownership along with the item itself (the member used to be a
            // controller in a previous tiling, so it may hold both).
            UUID memberOwner = memberBE.ownerUuid;
            String memberOwnerName = memberBE.ownerName;
            memberBE.inventory.setStackInSlot(0, ItemStack.EMPTY);
            if (level.getBlockEntity(controllerPos) instanceof AuctionDisplayBE controllerBE
                    && controllerBE.inventory.getStackInSlot(0).isEmpty()) {
                controllerBE.inventory.setStackInSlot(0, stack);
                if (controllerBE.ownerUuid == null && memberOwner != null) {
                    controllerBE.ownerUuid = memberOwner;
                    controllerBE.ownerName = memberOwnerName;
                    controllerBE.setChanged();
                }
            } else {
                Containers.dropItemStack(level, controllerPos.getX(), controllerPos.getY(), controllerPos.getZ(), stack);
            }
        }
    }

    /** Applies the tiling result to this block: controller pointer, cube size and visual part state. */
    private void apply(BlockPos origin, int cubeSize) {
        needsUpdate = false;

        BlockPos newController = origin.equals(worldPosition) ? null : origin.immutable();
        boolean changed = false;
        if (!Objects.equals(controller, newController)) {
            controller = newController;
            changed = true;
        }
        if (size != cubeSize) {
            size = cubeSize;
            changed = true;
        }
        if (changed)
            setChanged();

        applyPartState(cubeSize,
                worldPosition.getX() - origin.getX(),
                worldPosition.getY() - origin.getY(),
                worldPosition.getZ() - origin.getZ());

        if (changed && level != null && !level.isClientSide)
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    private void applyPartState(int cubeSize, int x, int y, int z) {
        if (level == null || isRemoving || isRemoved())
            return;
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof AuctionDisplayBlock))
            return;

        BlockState desired = state
                .setValue(AuctionDisplayBlock.SIZE, cubeSize)
                .setValue(AuctionDisplayBlock.PART_X, x)
                .setValue(AuctionDisplayBlock.PART_Y, y)
                .setValue(AuctionDisplayBlock.PART_Z, z);
        if (desired != state)
            level.setBlock(worldPosition, desired,
                    Block.UPDATE_CLIENTS | Block.UPDATE_INVISIBLE | Block.UPDATE_KNOWN_SHAPE);
    }

    // ------------------------------------------------------------------------
    // Persistence & sync
    // ------------------------------------------------------------------------

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);

        needsUpdate = tag.contains("Uninitialized");
        lastKnownPos = tag.contains("LastKnownPos") ? NbtUtils.readBlockPos(tag, "LastKnownPos").orElse(null) : null;
        controller = tag.contains("Controller") ? NbtUtils.readBlockPos(tag, "Controller").orElse(null) : null;
        size = isController() ? Math.max(1, Math.min(MAX_SIZE, tag.getInt("Size"))) : 1;
        auctionId = isController() && tag.hasUUID("AuctionId") ? tag.getUUID("AuctionId") : null;
        auctionReconciled = false;
        ownerUuid = isController() && tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");

        if (tag.contains("Inventory"))
            inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        if (needsUpdate)
            tag.putBoolean("Uninitialized", true);
        if (lastKnownPos != null)
            tag.put("LastKnownPos", NbtUtils.writeBlockPos(lastKnownPos));
        if (!isController()) {
            tag.put("Controller", NbtUtils.writeBlockPos(controller));
        } else {
            tag.putInt("Size", size);
            tag.put("Inventory", inventory.serializeNBT(registries));
            if (auctionId != null)
                tag.putUUID("AuctionId", auctionId);
            if (ownerUuid != null) {
                tag.putUUID("Owner", ownerUuid);
                tag.putString("OwnerName", ownerName);
            }
        }
        super.saveAdditional(tag, registries);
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
