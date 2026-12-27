package com.koudesuk.createhammerbid.item;

import java.util.ArrayList;
import java.util.List;

import com.koudesuk.createhammerbid.auction.AuctionManager;
import com.koudesuk.createhammerbid.item.data.VaultCardData;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Vault-backed payment source. Sneak-right-click any block of an Item Vault to bind the card to
 * that vault's <em>controller</em> (design doc 6.5). The card stores identity only - the server
 * checks the actual vault contents on every payment.
 */
public class VaultAccountCardItem extends Item {

    private static final int LINK_CHECK_INTERVAL_TICKS = 100;

    public VaultAccountCardItem(Properties properties) {
        super(properties);
    }

    /** The bound cards of {@code player} they carry themselves, in inventory order with the offhand last. */
    public static List<VaultCardData> ownedCards(Player player) {
        List<VaultCardData> cards = new ArrayList<>();
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            VaultCardData data = inventory.getItem(slot).get(ModDataComponents.VAULT_CARD_DATA.get());
            if (data != null && data.owner().equals(player.getUUID()))
                cards.add(data);
        }
        return cards;
    }

    /** Glint while bound to a vault. */
    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(ModDataComponents.VAULT_CARD_DATA.get());
    }

    /** Sneak + right-click into the air unbinds the card (owner only) and frees the vault. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        VaultCardData data = stack.get(ModDataComponents.VAULT_CARD_DATA.get());
        if (!player.isSecondaryUseActive() || data == null)
            return InteractionResultHolder.pass(stack);
        if (!level.isClientSide) {
            if (!data.owner().equals(player.getUUID())) {
                PlayerFeedback.deny(player,
                        Component.translatable("message.create_hammer_bid.not_owner"), true);
                return InteractionResultHolder.fail(stack);
            }
            stack.remove(ModDataComponents.VAULT_CARD_DATA.get());
            AuctionManager.get(level.getServer()).releaseVault(data.vaultController(), data.owner());
            player.displayClientMessage(
                    Component.translatable("message.create_hammer_bid.card_unbound"), false);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /**
     * Auto-unbinds once the bound vault is verifiably gone (its chunk loaded, no vault there).
     * Also keeps this card's claim asserted in the registry - bindings made before the claims
     * registry existed are backfilled here, and a card whose vault is claimed by someone else
     * unbinds itself.
     */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (level.isClientSide || (level.getGameTime() + slotId) % LINK_CHECK_INTERVAL_TICKS != 0)
            return;
        VaultCardData data = stack.get(ModDataComponents.VAULT_CARD_DATA.get());
        if (data == null)
            return;

        String claimedBy = AuctionManager.get(level.getServer())
                .claimVault(data.vaultController(), data.owner(), data.ownerName());
        if (claimedBy != null) {
            stack.remove(ModDataComponents.VAULT_CARD_DATA.get());
            if (entity instanceof Player player)
                player.displayClientMessage(Component.translatable(
                        "message.create_hammer_bid.vault_lost", claimedBy), false);
            return;
        }

        ServerLevel vaultLevel = level.getServer().getLevel(data.vaultController().dimension());
        if (vaultLevel == null || !vaultLevel.isLoaded(data.vaultController().pos()))
            return; // unloaded != destroyed; never force-load to find out
        if (!(vaultLevel.getBlockEntity(data.vaultController().pos()) instanceof ItemVaultBlockEntity)) {
            stack.remove(ModDataComponents.VAULT_CARD_DATA.get());
            AuctionManager.get(level.getServer()).releaseVault(data.vaultController(), data.owner());
            if (entity instanceof Player player)
                player.displayClientMessage(
                        Component.translatable("message.create_hammer_bid.card_link_broken"), false);
        }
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

        if (!(context.getPlayer() instanceof ServerPlayer player))
            return InteractionResult.PASS;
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
        VaultCardData previous = context.getItemInHand().get(ModDataComponents.VAULT_CARD_DATA.get());
        if (previous != null && previous.owner().equals(player.getUUID())
                && !previous.vaultController().equals(vaultPos))
            manager.releaseVault(previous.vaultController(), player.getUUID());

        context.getItemInHand().set(ModDataComponents.VAULT_CARD_DATA.get(), new VaultCardData(
                player.getUUID(), player.getName().getString(), vaultPos, level.getGameTime()));
        player.displayClientMessage(Component.translatable(
                "message.create_hammer_bid.card_bound",
                vaultPos.pos().getX(), vaultPos.pos().getY(), vaultPos.pos().getZ()), false);
        level.playSound(null, context.getClickedPos(), SoundEvents.IRON_TRAPDOOR_CLOSE,
                SoundSource.PLAYERS, 0.5F, 1.5F);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        VaultCardData data = stack.get(ModDataComponents.VAULT_CARD_DATA.get());
        if (data == null) {
            tooltip.add(Component.translatable("tooltip.create_hammer_bid.card.unbound")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.owner", data.ownerName())
                .withStyle(ChatFormatting.GOLD));
        // Live online/offline status is server-only knowledge; the Bid screen reports it instead.
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.card.vault",
                data.vaultController().pos().getX(), data.vaultController().pos().getY(),
                data.vaultController().pos().getZ()).withStyle(ChatFormatting.GRAY));
    }
}
