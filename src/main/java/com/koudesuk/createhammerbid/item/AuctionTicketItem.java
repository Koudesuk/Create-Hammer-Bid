package com.koudesuk.createhammerbid.item;

import java.util.List;
import java.util.Objects;

import com.koudesuk.createhammerbid.auction.Auction;
import com.koudesuk.createhammerbid.item.data.TicketData;
import com.koudesuk.createhammerbid.registry.ModDataComponents;
import com.koudesuk.createhammerbid.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Receipt produced by a successful settlement. The sold item itself ships as an Auction Package
 * through the case's Packing Station; this ticket only documents the sale. Not craftable.
 */
public class AuctionTicketItem extends Item {

    public AuctionTicketItem(Properties properties) {
        super(properties);
    }

    public static ItemStack create(Auction auction) {
        ItemStack stack = new ItemStack(ModItems.AUCTION_TICKET.get());
        stack.set(ModDataComponents.TICKET_DATA.get(), new TicketData(
                auction.auctionId,
                Objects.requireNonNull(auction.getHighestBidder()),
                auction.getHighestBidderName(),
                auction.sellerName,
                auction.displayItem.copy(),
                auction.paymentItem.copy(),
                auction.getCurrentBid(),
                auction.endGameTime));
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        TicketData data = stack.get(ModDataComponents.TICKET_DATA.get());
        if (data == null)
            return;
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.ticket.item",
                data.soldItem().getHoverName()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.ticket.price",
                data.finalPrice(), data.paymentItem().getHoverName()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.ticket.seller",
                data.sellerName()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.ticket.winner",
                data.winnerName()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.create_hammer_bid.ticket.claim_hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
