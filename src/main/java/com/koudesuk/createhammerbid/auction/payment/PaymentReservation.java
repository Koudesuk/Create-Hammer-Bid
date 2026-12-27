package com.koudesuk.createhammerbid.auction.payment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.ItemStack;

/**
 * Escrowed payment for the current highest bid, or for a part of it: whoever raises their own bid
 * only pays the difference, and every part returns to where it came from. A reservation existing in
 * {@code AuctionManager#reservations} means RESERVED; it is removed on refund or settlement, and
 * any items that could not be returned land in the pending-claims queue instead.
 *
 * <p>{@code reservedStacks} only ever contains non-empty stacks of &le; max stack size, which keeps
 * them within what {@link ItemStack#CODEC} accepts.</p>
 */
public record PaymentReservation(UUID reservationId, UUID auctionId, UUID bidder, String bidderName,
        PaymentSourceType sourceType, Optional<GlobalPos> vaultPos, long amount,
        List<ItemStack> reservedStacks) {

    public static final Codec<PaymentReservation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(PaymentReservation::reservationId),
            UUIDUtil.CODEC.fieldOf("auction").forGetter(PaymentReservation::auctionId),
            UUIDUtil.CODEC.fieldOf("bidder").forGetter(PaymentReservation::bidder),
            Codec.STRING.fieldOf("bidder_name").forGetter(PaymentReservation::bidderName),
            PaymentSourceType.CODEC.fieldOf("source_type").forGetter(PaymentReservation::sourceType),
            GlobalPos.CODEC.optionalFieldOf("vault_pos").forGetter(PaymentReservation::vaultPos),
            Codec.LONG.fieldOf("amount").forGetter(PaymentReservation::amount),
            ItemStack.CODEC.listOf().fieldOf("stacks").forGetter(PaymentReservation::reservedStacks)
    ).apply(instance, PaymentReservation::new));
}
