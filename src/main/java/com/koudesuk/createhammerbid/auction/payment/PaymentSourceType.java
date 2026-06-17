package com.koudesuk.createhammerbid.auction.payment;

import java.util.Locale;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

/** Where a bidder's payment items come from. */
public enum PaymentSourceType implements StringRepresentable {
    PLAYER_INVENTORY,
    VAULT_CARD;

    public static final Codec<PaymentSourceType> CODEC = StringRepresentable.fromEnum(PaymentSourceType::values);
    public static final StreamCodec<ByteBuf, PaymentSourceType> STREAM_CODEC =
            ByteBufCodecs.BYTE.map(b -> values()[b], type -> (byte) type.ordinal());

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
