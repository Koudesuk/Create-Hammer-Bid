package com.koudesuk.createhammerbid.auction;

import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;

/** A single accepted bid; the last entry of an auction's history is always the highest bid. */
public record Bid(UUID bidder, String bidderName, long amount, long gameTime) {

    public static final Codec<Bid> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("bidder").forGetter(Bid::bidder),
            Codec.STRING.fieldOf("bidder_name").forGetter(Bid::bidderName),
            Codec.LONG.fieldOf("amount").forGetter(Bid::amount),
            Codec.LONG.fieldOf("game_time").forGetter(Bid::gameTime)
    ).apply(instance, Bid::new));
}
