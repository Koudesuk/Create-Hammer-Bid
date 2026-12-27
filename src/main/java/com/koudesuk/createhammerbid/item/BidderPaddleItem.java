package com.koudesuk.createhammerbid.item;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.auction.AuctionState;
import com.koudesuk.createhammerbid.auction.BidResult;
import com.koudesuk.createhammerbid.auction.payment.PaymentSourceType;
import com.koudesuk.createhammerbid.block.AuctionDisplayBlock;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.item.data.PaddleData;
import com.koudesuk.createhammerbid.network.PlaceBidPayload;
import com.koudesuk.createhammerbid.network.PlayerFeedback;
import com.koudesuk.createhammerbid.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * The bidder's identity item. First use registers it to the player. Bidding on an auction joins the
 * paddle to it: a paddle number is issued for that auction, the paddle gains an enchanted glint and
 * cannot bid in other auctions until its auction ends - then it cleans itself up automatically
 * (detected every couple of seconds in {@link #inventoryTick}) and is free to join the next one.
 */
public class BidderPaddleItem extends Item {

    private static final int CLEANUP_INTERVAL_TICKS = 40;

    public BidderPaddleItem(Properties properties) {
        super(properties);
    }

    /** Glint while the paddle is participating in a running auction. */
    @Override
    public boolean isFoil(ItemStack stack) {
        PaddleData data = stack.get(ModDataComponents.PADDLE_DATA.get());
        return data != null && data.activeAuction().isPresent();
    }

    /** Auto-detects that the joined auction ended and frees the paddle for the next one. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (level.isClientSide || (level.getGameTime() + slotId) % CLEANUP_INTERVAL_TICKS != 0)
            return;
        PaddleData data = stack.get(ModDataComponents.PADDLE_DATA.get());
        if (data == null || data.activeAuction().isEmpty())
            return;
        AuctionManager manager = AuctionManager.get(level.getServer());
        Auction auction = manager.getAuction(data.activeAuction().get());
        if (auction == null || auction.state != AuctionState.ACTIVE) {
            stack.set(ModDataComponents.PADDLE_DATA.get(), data.cleared());
            if (entity instanceof ServerPlayer player)
                player.displayClientMessage(
                        Component.translatable("message.create_hammer_bid.paddle.freed"), true);
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer)
            bindIfNeeded(stack, serverPlayer);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        // Sneaking with an item skips the block's useItemOn entirely, so the quick-bid shortcut
        // has to live here on the item side.
        if (!context.isSecondaryUseActive())
            return InteractionResult.PASS;
        Level level = context.getLevel();
        if (!(level.getBlockState(context.getClickedPos()).getBlock() instanceof AuctionDisplayBlock))
            return InteractionResult.PASS;
        if (level.isClientSide)
            return InteractionResult.SUCCESS;
        if (!(context.getPlayer() instanceof ServerPlayer player))
            return InteractionResult.PASS;
        if (!(level.getBlockEntity(context.getClickedPos()) instanceof AuctionDisplayBE be))
            return InteractionResult.PASS;
        AuctionDisplayBE controller = be.getControllerBE();
        if (controller == null)
            return InteractionResult.PASS;

        ItemStack stack = context.getItemInHand();
        PaddleData data = bindIfNeeded(stack, player);
        if (!data.owner().equals(player.getUUID())) {
            PlayerFeedback.deny(player,
                    Component.translatable("message.create_hammer_bid.not_owner"), true);
            return InteractionResult.FAIL;
        }

        AuctionManager manager = AuctionManager.get(player.server);
        manager.deliverPending(player);
        Auction auction = manager.getAuction(controller.getAuctionId());
        if (auction == null) {
            PlayerFeedback.deny(player,
                    Component.translatable("message.create_hammer_bid.no_auction"), true);
            return InteractionResult.SUCCESS;
        }
        if (isBusyElsewhere(player, stack, auction))
            return InteractionResult.SUCCESS;

        long amount = auction.nextMinBid();
        BidResult result = manager.tryPlaceBid(player, auction, amount, PaymentSourceType.PLAYER_INVENTORY);
        PlaceBidPayload.sendFeedback(player, result, auction);
        if (result == BidResult.SUCCESS) {
            joinAuction(player, stack, auction);
            level.playSound(null, context.getClickedPos(), SoundEvents.NOTE_BLOCK_BELL.value(),
                    SoundSource.PLAYERS, 0.6F, 1.4F);
        }
        return InteractionResult.SUCCESS;
    }

    /** Registers the paddle to {@code player} on first use; returns the (possibly new) data. */
    public static PaddleData bindIfNeeded(ItemStack stack, ServerPlayer player) {
        PaddleData data = stack.get(ModDataComponents.PADDLE_DATA.get());
        if (data != null)
            return data;
        data = new PaddleData(UUID.randomUUID(), player.getUUID(), player.getName().getString(),
                0, Optional.empty());
        stack.set(ModDataComponents.PADDLE_DATA.get(), data);
        player.displayClientMessage(
                Component.translatable("message.create_hammer_bid.paddle_registered"), false);
        return data;
    }

    /**
     * One auction per paddle: blocks bids on {@code target} while the paddle is joined to a
     * different auction that is still running. Stale links to finished auctions clean themselves.
     *
     * @return true if the bid must be rejected
     */
    public static boolean isBusyElsewhere(ServerPlayer player, ItemStack paddleStack, Auction target) {
        PaddleData data = paddleStack.get(ModDataComponents.PADDLE_DATA.get());
        if (data == null || data.activeAuction().isEmpty()
                || data.activeAuction().get().equals(target.auctionId))
            return false;
        AuctionManager manager = AuctionManager.get(player.server);
        Auction joined = manager.getAuction(data.activeAuction().get());
        if (joined == null || joined.state != AuctionState.ACTIVE) {
            paddleStack.set(ModDataComponents.PADDLE_DATA.get(), data.cleared());
            return false;
        }
        PlayerFeedback.deny(player,
                Component.translatable("message.create_hammer_bid.paddle.busy"), true);
        return true;
    }

    /**
     * Joins the paddle to an auction after its first successful bid there, issuing a number. A
     * buyout ends the auction with that very bid, which leaves nothing to join.
     */
    public static void joinAuction(ServerPlayer player, ItemStack paddleStack, Auction auction) {
        if (auction.state != AuctionState.ACTIVE)
            return;
        PaddleData data = paddleStack.get(ModDataComponents.PADDLE_DATA.get());
        if (data == null || data.activeAuction().map(auction.auctionId::equals).orElse(false))
            return;
        // Numbers are per auction (001, 002, ...), not a global ever-growing counter.
        int number = auction.issuePaddleNumber();
        AuctionManager.get(player.server).setDirty();
        paddleStack.set(ModDataComponents.PADDLE_DATA.get(), data.joining(auction.auctionId, number));
        player.displayClientMessage(Component.translatable(
                "message.create_hammer_bid.paddle.joined", String.format("%03d", number)), false);
    }

    @Nullable
    public static ItemStack heldPaddleOf(ServerPlayer player) {
        PaddleData main = player.getMainHandItem().get(ModDataComponents.PADDLE_DATA.get());
        if (main != null && main.owner().equals(player.getUUID()))
            return player.getMainHandItem();
        PaddleData off = player.getOffhandItem().get(ModDataComponents.PADDLE_DATA.get());
        return off != null && off.owner().equals(player.getUUID()) ? player.getOffhandItem() : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        PaddleData data = stack.get(ModDataComponents.PADDLE_DATA.get());
        if (data == null) {
            tooltip.add(Component.translatable("tooltip.create_hammer_bid.paddle.unbound")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.owner", data.ownerName())
                .withStyle(ChatFormatting.GOLD));
        if (data.activeAuction().isPresent())
            tooltip.add(Component.translatable("tooltip.create_hammer_bid.paddle.number",
                    String.format("%03d", data.paddleNumber())).withStyle(ChatFormatting.AQUA));
        else
            tooltip.add(Component.translatable("tooltip.create_hammer_bid.paddle.ready")
                    .withStyle(ChatFormatting.GRAY));
    }
}
