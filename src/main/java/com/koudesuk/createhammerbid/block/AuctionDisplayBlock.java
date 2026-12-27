package com.koudesuk.createhammerbid.block;

import java.util.function.Consumer;

import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.item.AuctioneerLedgerItem;
import com.koudesuk.createhammerbid.item.BidderPaddleItem;
import com.koudesuk.createhammerbid.item.VaultAccountCardItem;
import com.koudesuk.createhammerbid.item.data.LedgerData;
import com.koudesuk.createhammerbid.item.data.PaddleData;
import com.koudesuk.createhammerbid.network.AuctionNetwork;
import com.koudesuk.createhammerbid.network.PlayerFeedback;
import com.koudesuk.createhammerbid.registry.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import com.koudesuk.createhammerbid.menu.BidMenu;

public class AuctionDisplayBlock extends Block implements EntityBlock {
    public static final IntegerProperty SIZE = IntegerProperty.create("size", 1, 3);
    public static final IntegerProperty PART_X = IntegerProperty.create("part_x", 0, 2);
    public static final IntegerProperty PART_Y = IntegerProperty.create("part_y", 0, 2);
    public static final IntegerProperty PART_Z = IntegerProperty.create("part_z", 0, 2);

    private static final int MAX_SIZE = 3;

    public AuctionDisplayBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(SIZE, 1)
                .setValue(PART_X, 0)
                .setValue(PART_Y, 0)
                .setValue(PART_Z, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SIZE, PART_X, PART_Y, PART_Z);
    }

    @Override
    public boolean skipRendering(BlockState state, BlockState adjacentBlockState, Direction side) {
        return isConnectedPart(state, adjacentBlockState, side) || super.skipRendering(state, adjacentBlockState, side);
    }

    /**
     * Interaction dispatch (design doc section 4): ledger opens the auctioneer menu, paddle opens
     * the bid menu, anything else falls through to the plain display menu. All auction logic
     * targets the multiblock <em>controller</em> (doc 6.10). Sneak interactions (quick bid, vault
     * binding) never reach this method - vanilla routes them to the items' {@code useOn} instead.
     * Sold items ship as Auction Packages through the attached Packing Station; the ticket is a
     * plain receipt and no longer claims anything here.
     */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        boolean handled = stack.getItem() instanceof AuctioneerLedgerItem
                || stack.getItem() instanceof BidderPaddleItem
                || stack.getItem() instanceof VaultAccountCardItem;
        if (!handled)
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide)
            return ItemInteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer serverPlayer)
                || !(level.getBlockEntity(pos) instanceof AuctionDisplayBE displayBE))
            return ItemInteractionResult.CONSUME;
        AuctionDisplayBE controller = displayBE.getControllerBE();
        if (controller == null)
            return ItemInteractionResult.CONSUME;

        AuctionManager manager = AuctionManager.get(serverPlayer.server);
        if (stack.getItem() instanceof AuctioneerLedgerItem)
            openAuctioneerMenu(serverPlayer, controller, stack, manager);
        else if (stack.getItem() instanceof BidderPaddleItem)
            openBidMenu(serverPlayer, controller, stack, manager);
        else
            PlayerFeedback.deny(serverPlayer,
                    Component.translatable("message.create_hammer_bid.card_hint"), true);
        return ItemInteractionResult.CONSUME;
    }

    private static void openAuctioneerMenu(ServerPlayer player, AuctionDisplayBE controller,
            ItemStack ledgerStack, AuctionManager manager) {
        LedgerData data = AuctioneerLedgerItem.bindIfNeeded(ledgerStack, player);
        if (!data.owner().equals(player.getUUID())) {
            PlayerFeedback.deny(player, Component.translatable("message.create_hammer_bid.not_owner"), true);
            return;
        }
        Auction auction = manager.getAuction(controller.getAuctionId());
        if (auction != null && !player.getUUID().equals(auction.sellerUuid)) {
            PlayerFeedback.deny(player, Component.translatable("message.create_hammer_bid.not_seller"), true);
            return;
        }
        // An empty case is public and cannot be configured - nothing to auction yet.
        if (auction == null && controller.getDisplayedItem().isEmpty()) {
            PlayerFeedback.deny(player,
                    Component.translatable("message.create_hammer_bid.config.no_item"), true);
            return;
        }
        // Only whoever placed the displayed item may run its auction.
        if (auction == null && !controller.mayEditDisplay(player.getUUID())) {
            PlayerFeedback.deny(player, Component.translatable(
                    "message.create_hammer_bid.case_owned_by", controller.getOwnerName()), true);
            return;
        }
        // New auctions need a Packing Station with room for the eventual package. Managing a
        // running or settling auction stays possible regardless.
        if (auction == null && !controller.hasPackingStation()) {
            PlayerFeedback.deny(player,
                    Component.translatable("message.create_hammer_bid.config.no_station"), true);
            return;
        }
        if (auction == null && controller.isStationLocked()) {
            PlayerFeedback.deny(player,
                    Component.translatable("message.create_hammer_bid.config.station_locked"), true);
            return;
        }

        // Bind the ledger to this case so its GUI can be reopened from anywhere (lazy-unbound
        // once the case no longer holds this player's item).
        AuctioneerLedgerItem.bindCase(ledgerStack, data, controller);

        AuctioneerLedgerItem.openControlMenu(player, controller, auction);
    }

    private static void openBidMenu(ServerPlayer player, AuctionDisplayBE controller,
            ItemStack paddleStack, AuctionManager manager) {
        PaddleData data = BidderPaddleItem.bindIfNeeded(paddleStack, player);
        if (!data.owner().equals(player.getUUID())) {
            PlayerFeedback.deny(player, Component.translatable("message.create_hammer_bid.not_owner"), true);
            return;
        }
        manager.deliverPending(player);
        Auction auction = manager.getAuction(controller.getAuctionId());
        if (auction == null) {
            PlayerFeedback.deny(player, Component.translatable("message.create_hammer_bid.no_auction"), true);
            return;
        }

        player.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> new BidMenu(id, inv, controller),
                Component.translatable("gui.create_hammer_bid.bid.title")),
                buf -> buf.writeBlockPos(controller.getBlockPos()));
        AuctionNetwork.sendTo(player, auction);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof AuctionDisplayBE displayBE) {
            AuctionDisplayBE controller = displayBE.getControllerBE();
            if (controller != null) {
                if (controller.isStationLocked()) {
                    // Stuffed stations (or a sale still waiting to hand over its package) freeze
                    // the case completely until logistics clears the backlog.
                    PlayerFeedback.deny(player,
                            Component.translatable("message.create_hammer_bid.config.station_locked"), true);
                    return InteractionResult.CONSUME;
                }
                // Without a station the menu still opens (items can be taken back out), but
                // nothing can be put on display - hint at the missing block.
                if (!controller.hasPackingStation() && controller.getDisplayedItem().isEmpty())
                    player.displayClientMessage(
                            Component.translatable("message.create_hammer_bid.config.no_station"), true);
                player.openMenu(controller, buffer -> buffer.writeBlockPos(controller.getBlockPos()));
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (state.is(oldState.getBlock()))
            return;
        if (movedByPiston)
            return;

        // The whole connected region is re-tiled on the next tick from any dirty member.
        requestNearbyConnectivityUpdate(level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.hasBlockEntity() || (state.getBlock() == newState.getBlock() && newState.hasBlockEntity()))
            return;

        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof AuctionDisplayBE displayBE))
            return;

        // A controller carrying an auction must settle with the manager first: an active auction
        // is cancelled and refunded; after a sale the item belongs to the winner and must not drop.
        boolean dropItem = true;
        if (displayBE.getAuctionId() != null && level instanceof ServerLevel serverLevel)
            dropItem = AuctionManager.get(serverLevel.getServer())
                    .onDisplayCaseRemoved(serverLevel.getServer(), displayBE.getAuctionId());

        // Only the controller actually holds the displayed item (members are kept empty by
        // consolidation), so dropping this block's own slot drops exactly what belongs here.
        net.neoforged.neoforge.items.ItemStackHandler inv = displayBE.getOwnInventory();
        ItemStack stack = inv.getStackInSlot(0);
        if (!stack.isEmpty() && dropItem)
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);

        displayBE.setRemoving();
        level.removeBlockEntity(pos);
        requestNearbyConnectivityUpdate(level, pos);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        withBlockEntityDo(level, pos, AuctionDisplayBE::requestUpdate);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AuctionDisplayBE(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (blockEntityType != ModBlockEntities.AUCTION_DISPLAY_CASE.get())
            return null;
        return createTicker();
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> BlockEntityTicker<T> createTicker() {
        return (BlockEntityTicker<T>) (BlockEntityTicker<AuctionDisplayBE>) AuctionDisplayBE::tick;
    }

    private static void requestNearbyConnectivityUpdate(Level level, BlockPos center) {
        if (level.isClientSide)
            return;

        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-MAX_SIZE, -MAX_SIZE, -MAX_SIZE),
                center.offset(MAX_SIZE, MAX_SIZE, MAX_SIZE))) {
            BlockPos immutablePos = pos.immutable();
            withBlockEntityDo(level, immutablePos, AuctionDisplayBE::requestUpdate);
        }
    }

    private static void withBlockEntityDo(LevelAccessor level, BlockPos pos, Consumer<AuctionDisplayBE> action) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof AuctionDisplayBE displayBE)
            action.accept(displayBE);
    }

    public static boolean isConnectedPart(BlockState state, BlockState other, Direction direction) {
        return isConnectedPart(state, other, direction.getStepX(), direction.getStepY(), direction.getStepZ());
    }

    public static boolean isConnectedPart(BlockState state, BlockState other, int dx, int dy, int dz) {
        if (!other.is(state.getBlock()))
            return false;

        int size = state.getValue(SIZE);
        if (size <= 1 || other.getValue(SIZE) != size)
            return false;
        if (!hasValidPart(state, size) || !hasValidPart(other, size))
            return false;

        return other.getValue(PART_X) == state.getValue(PART_X) + dx
                && other.getValue(PART_Y) == state.getValue(PART_Y) + dy
                && other.getValue(PART_Z) == state.getValue(PART_Z) + dz;
    }

    private static boolean hasValidPart(BlockState state, int size) {
        return state.getValue(PART_X) < size
                && state.getValue(PART_Y) < size
                && state.getValue(PART_Z) < size;
    }

}
