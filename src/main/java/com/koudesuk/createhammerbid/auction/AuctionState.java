package com.koudesuk.createhammerbid.auction;

import java.util.Locale;

import com.mojang.serialization.Codec;

import net.minecraft.util.StringRepresentable;

/**
 * Lifecycle of an auction. {@code EMPTY} and {@code ITEM_LOADED} are implicit display-case states
 * (no {@link Auction} record exists yet); the manager only ever stores {@code ACTIVE} and later.
 */
public enum AuctionState implements StringRepresentable {
    EMPTY,
    ITEM_LOADED,
    ACTIVE,
    ENDED,
    SOLD,
    CANCELLED,
    CLAIMED;

    public static final Codec<AuctionState> CODEC = StringRepresentable.fromEnum(AuctionState::values);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
