package com.koudesuk.createhammerbid.item;

import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.item.data.LedgerData;
import com.koudesuk.createhammerbid.menu.AuctioneerControlMenu;
import com.koudesuk.createhammerbid.network.AuctionNetwork;
import com.koudesuk.createhammerbid.network.PlayerFeedback;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * The auctioneer's control item. First use registers it to the player; right-clicking an Auction
 * Display Case holding the player's own item opens the control menu and binds the ledger to that
 * case - from then on, right-clicking <em>anywhere</em> reopens the same menu until the case no
 * longer holds the player's item (sold &amp; claimed, or retrieved). Sneak-clicking an Item Vault
 * sets the seller's receiving vault, which also gives the ledger its enchanted glint.
 */
public class AuctioneerLedgerItem extends Item {

    public AuctioneerLedgerItem(Properties properties) {
        super(properties);
    }

    private static final int CASE_CHECK_INTERVAL_TICKS = 40;

    /** Glint while a receiving vault is bound. */
    @Override
    public boolean isFoil(ItemStack stack) {
        LedgerData data = stack.get(ModDataComponents.LEDGER_DATA.get());
        return data != null && data.receivingVault().isPresent();
    }

    /**
     * Auto-unbinds from the display case once its auction is over (no manual click needed), and
     * keeps the receiving-vault claim asserted in the registry - bindings that predate the claims
     * registry are backfilled here, and a binding whose vault is claimed by someone else releases
     * itself.
     */
    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity,
            int slotId, boolean isSelected) {
        if (level.isClientSide || (level.getGameTime() + slotId) % CASE_CHECK_INTERVAL_TICKS != 0)
            return;
        LedgerData data = stack.get(ModDataComponents.LEDGER_DATA.get());
        if (data == null)
            return;

        if (data.receivingVault().isPresent()) {
            String claimedBy = AuctionManager.get(level.getServer())
                    .claimVault(data.receivingVault().get(), data.owner(), data.ownerName());
            if (claimedBy != null) {
                data = data.withoutReceivingVault();
                stack.set(ModDataComponents.LEDGER_DATA.get(), data);
                if (entity instanceof ServerPlayer player && player.getUUID().equals(data.owner()))
                    player.displayClientMessage(Component.translatable(
                            "message.create_hammer_bid.vault_lost", claimedBy), false);
            }
        }

        if (data.boundCase().isEmpty())
            return;
        GlobalPos casePos = data.boundCase().get();
        ServerLevel caseLevel = level.getServer().getLevel(casePos.dimension());
        if (caseLevel == null || !caseLevel.isLoaded(casePos.pos()))
            return; // cannot verify an unloaded case; keep the binding
        AuctionDisplayBE controller = caseLevel.getBlockEntity(casePos.pos()) instanceof AuctionDisplayBE be
                ? be.getControllerBE() : null;
        Auction auction = controller != null
                ? AuctionManager.get(level.getServer()).getAuction(controller.getAuctionId()) : null;
        if (!isStillMine(data.owner(), controller, auction)) {
            stack.set(ModDataComponents.LEDGER_DATA.get(), data.withoutBoundCase());
            if (entity instanceof ServerPlayer player && player.getUUID().equals(data.owner()))
                player.displayClientMessage(
                        Component.translatable("message.create_hammer_bid.ledger.case_unbound"), false);
        }
    }

    /** The binding lives exactly as long as the case holds the owner's item (or their auction). */
    private static boolean isStillMine(java.util.UUID owner, @Nullable AuctionDisplayBE controller,
            @Nullable Auction auction) {
        if (controller == null)
            return false; // case destroyed
        if (auction != null)
            return owner.equals(auction.sellerUuid);
        return !controller.getDisplayedItem().isEmpty() && owner.equals(controller.getOwnerUuid());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            LedgerData data = bindIfNeeded(stack, serverPlayer);
            if (data.owner().equals(serverPlayer.getUUID()) && data.boundCase().isPresent())
                openFromAnywhere(serverPlayer, stack, data);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!context.isSecondaryUseActive())
            return InteractionResult.PASS;
        Level level = context.getLevel();
        if (!(level.getBlockEntity(context.getClickedPos()) instanceof ItemVaultBlockEntity vault))
            return InteractionResult.PASS;
        if (level.isClientSide)
            return InteractionResult.SUCCESS;

        ItemStack stack = context.getItemInHand();
        if (!(context.getPlayer() instanceof ServerPlayer player))
            return InteractionResult.PASS;

        LedgerData data = bindIfNeeded(stack, player);
        if (!data.owner().equals(player.getUUID())) {
            PlayerFeedback.deny(player,
                    Component.translatable("message.create_hammer_bid.not_owner"), true);
            return InteractionResult.FAIL;
        }

        ItemVaultBlockEntity controller = vault.getControllerBE();
        if (controller == null)
            return InteractionResult.FAIL;
        GlobalPos vaultPos = GlobalPos.of(level.dimension(), controller.getBlockPos().immutable());

        // A vault serves exactly one player; binding one claimed by someone else is refused.
        AuctionManager manager = AuctionManager.get(player.server);
        String boundBy = manager.tryClaimVault(vaultPos, player);
        if (boundBy != null) {
            PlayerFeedback.deny(player, Component.translatable(
                    "message.create_hammer_bid.vault_claimed_by", boundBy), true);
            return InteractionResult.FAIL;
        }
        data.receivingVault().ifPresent(previous -> {
            if (!previous.equals(vaultPos))
                manager.releaseVault(previous, player.getUUID());
        });

        stack.set(ModDataComponents.LEDGER_DATA.get(), data.withReceivingVault(vaultPos));
        player.displayClientMessage(Component.translatable(
                "message.create_hammer_bid.receiving_vault_set",
                vaultPos.pos().getX(), vaultPos.pos().getY(), vaultPos.pos().getZ()), false);
        level.playSound(null, context.getClickedPos(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 1);
        return InteractionResult.SUCCESS;
    }

    /** Registers the ledger to {@code player} on first use; returns the (possibly new) data. */
    public static LedgerData bindIfNeeded(ItemStack stack, Player player) {
        LedgerData data = stack.get(ModDataComponents.LEDGER_DATA.get());
        if (data != null)
            return data;
        data = new LedgerData(player.getUUID(), player.getName().getString(),
                Optional.empty(), Optional.empty());
        stack.set(ModDataComponents.LEDGER_DATA.get(), data);
        player.displayClientMessage(
                Component.translatable("message.create_hammer_bid.ledger_registered"), false);
        return data;
    }

    /** The data of the player's own ledger in either hand, or null. */
    @Nullable
    public static LedgerData heldLedgerOf(Player player) {
        LedgerData main = player.getMainHandItem().get(ModDataComponents.LEDGER_DATA.get());
        if (main != null && main.owner().equals(player.getUUID()))
            return main;
        LedgerData off = player.getOffhandItem().get(ModDataComponents.LEDGER_DATA.get());
        return off != null && off.owner().equals(player.getUUID()) ? off : null;
    }

    /** Links the ledger to a display case (always the controller position, kept fresh on reopen). */
    public static void bindCase(ItemStack stack, LedgerData data, AuctionDisplayBE controller) {
        GlobalPos casePos = GlobalPos.of(controller.getLevel().dimension(),
                controller.getBlockPos().immutable());
        if (data.boundCase().map(bound -> !bound.equals(casePos)).orElse(true)) {
            stack.set(ModDataComponents.LEDGER_DATA.get(), data.withBoundCase(casePos));
            if (controller.getLevel().getServer() != null) {
                ServerPlayer owner = controller.getLevel().getServer().getPlayerList()
                        .getPlayer(data.owner());
                if (owner != null)
                    owner.displayClientMessage(Component.translatable(
                            "message.create_hammer_bid.ledger.case_bound",
                            casePos.pos().getX(), casePos.pos().getY(), casePos.pos().getZ()), true);
            }
        }
    }

    /**
     * Reopens the bound case's control menu from anywhere. The binding is validated lazily here:
     * once the case no longer holds the owner's item (claimed, retrieved, destroyed), it unbinds
     * itself and tells the player.
     */
    private static void openFromAnywhere(ServerPlayer player, ItemStack stack, LedgerData data) {
        GlobalPos casePos = data.boundCase().orElseThrow();
        ServerLevel level = player.server.getLevel(casePos.dimension());
        if (level == null || !level.isLoaded(casePos.pos())) {
            PlayerFeedback.deny(player,
                    Component.translatable("message.create_hammer_bid.ledger.case_unloaded"), true);
            return; // keep the binding; the chunk may simply not be loaded right now
        }

        AuctionDisplayBE controller = level.getBlockEntity(casePos.pos()) instanceof AuctionDisplayBE be
                ? be.getControllerBE() : null;
        AuctionManager manager = AuctionManager.get(player.server);
        Auction auction = controller != null ? manager.getAuction(controller.getAuctionId()) : null;

        if (!isStillMine(player.getUUID(), controller, auction)) {
            stack.set(ModDataComponents.LEDGER_DATA.get(), data.withoutBoundCase());
            PlayerFeedback.deny(player,
                    Component.translatable("message.create_hammer_bid.ledger.case_unbound"), false);
            return;
        }

        // Re-tiling may have moved the controller since binding; keep the stored position fresh.
        bindCase(stack, data, controller);
        openControlMenu(player, controller, auction);
    }

    /** Opens the Auctioneer Control Menu and pushes a fresh auction snapshot right after. */
    public static void openControlMenu(ServerPlayer player, AuctionDisplayBE controller,
            @Nullable Auction auction) {
        player.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> new AuctioneerControlMenu(id, inv, controller),
                Component.translatable("gui.create_hammer_bid.auctioneer.title")),
                buf -> buf.writeBlockPos(controller.getBlockPos()));
        if (auction != null)
            AuctionNetwork.sendTo(player, auction);
        else
            AuctionNetwork.sendRemovedTo(player, controller.getBlockPos());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        LedgerData data = stack.get(ModDataComponents.LEDGER_DATA.get());
        if (data == null) {
            tooltip.add(Component.translatable("tooltip.create_hammer_bid.ledger.unbound")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.owner", data.ownerName())
                .withStyle(ChatFormatting.GOLD));
        if (data.boundCase().isPresent()) {
            GlobalPos pos = data.boundCase().get();
            tooltip.add(Component.translatable("tooltip.create_hammer_bid.ledger.bound_case",
                    pos.pos().getX(), pos.pos().getY(), pos.pos().getZ()).withStyle(ChatFormatting.AQUA));
        }
        if (data.receivingVault().isPresent()) {
            GlobalPos pos = data.receivingVault().get();
            tooltip.add(Component.translatable("tooltip.create_hammer_bid.ledger.receiving_vault",
                    pos.pos().getX(), pos.pos().getY(), pos.pos().getZ()).withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.create_hammer_bid.ledger.no_receiving_vault")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
