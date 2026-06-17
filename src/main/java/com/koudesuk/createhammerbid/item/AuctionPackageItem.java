package com.koudesuk.createhammerbid.item;

import java.util.List;
import java.util.Objects;

import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.item.data.AuctionPackageData;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModItems;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.box.PackageStyles;
import com.simibubi.create.content.logistics.box.PackageStyles.PackageStyle;
import com.simibubi.create.foundation.item.ItemHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * A golden Create package produced by auction settlement. Behaves like any other Create package
 * on belts, chutes, frogports and chain conveyors, but only the auction winner may unwrap it by
 * hand (machine unpacking is not restricted - machines have no player identity).
 */
public class AuctionPackageItem extends PackageItem {

    /** Same footprint as Create's 12x10 boxes so the existing rigging model can be reused. */
    public static final PackageStyle STYLE = new PackageStyle("auction", 12, 10, 21f, false);

    public AuctionPackageItem(Properties properties) {
        super(properties, STYLE);
        // The super constructor enrolls every PackageItem into the random-box pool used by
        // Packagers (PackageStyles.getRandomBox). Auction packages must only ever come from a
        // settlement, so take ours back out. Staying in ALL_BOXES is harmless: getDefaultBox()
        // reads index 0 and Create registers its own boxes first.
        PackageStyles.STANDARD_BOXES.remove(this);
    }

    // PackageItem pins this to Create's "item.create.package" lang key.
    @Override
    public String getDescriptionId() {
        return "item.create_hammer_bid.auction_package";
    }

    /**
     * Wraps {@code prize} for the highest bidder of {@code auction}. The address is the winner's
     * player name so frogport networks can route the box to a port carrying that name.
     */
    public static ItemStack create(Auction auction, ItemStack prize) {
        ItemStack box = new ItemStack(ModItems.AUCTION_PACKAGE.get());
        ItemStackHandler contents = new ItemStackHandler(SLOTS);
        ItemHandlerHelper.insertItemStacked(contents, prize.copy(), false);
        box.set(AllDataComponents.PACKAGE_CONTENTS, ItemHelper.containerContentsFromHandler(contents));
        PackageItem.addAddress(box, auction.getHighestBidderName());
        box.set(ModDataComponents.AUCTION_PACKAGE_DATA.get(), new AuctionPackageData(
                auction.auctionId,
                Objects.requireNonNull(auction.getHighestBidder()),
                auction.getHighestBidderName(),
                auction.sellerName,
                auction.paymentItem.copy(),
                auction.getCurrentBid()));
        return box;
    }

    /**
     * PackageEntity asks the box item before taking damage ({@code hurt()} pops the box and
     * spills its contents). A punchable auction package would let anyone steal the prize - off a
     * belt, or out of a Packing Station the moment it breaks - so sealed ones shrug off damage
     * entirely. Boxes without auction data keep Create's normal behaviour.
     */
    @Override
    public boolean canBeHurtBy(ItemStack stack, DamageSource source) {
        if (stack.has(ModDataComponents.AUCTION_PACKAGE_DATA.get()))
            return false;
        return super.canBeHurtBy(stack, source);
    }

    /**
     * Both manual unwrap paths (shift-use and shift-useOn) funnel through here. A box without
     * auction data (e.g. taken from the creative menu) behaves like a plain Create package.
     */
    @Override
    public InteractionResultHolder<ItemStack> open(Level level, Player player, InteractionHand hand) {
        ItemStack box = player.getItemInHand(hand);
        AuctionPackageData data = box.get(ModDataComponents.AUCTION_PACKAGE_DATA.get());
        if (data != null && !player.getUUID().equals(data.winner())) {
            if (!level.isClientSide)
                player.displayClientMessage(Component.translatable(
                        "message.create_hammer_bid.package.not_winner", data.winnerName()), true);
            return InteractionResultHolder.fail(box);
        }
        return super.open(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        AuctionPackageData data = stack.get(ModDataComponents.AUCTION_PACKAGE_DATA.get());
        if (data == null)
            return;
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.package.winner",
                data.winnerName()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.package.seller",
                data.sellerName()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.package.price",
                data.finalPrice(), data.paymentItem().getHoverName()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.package.locked_hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
