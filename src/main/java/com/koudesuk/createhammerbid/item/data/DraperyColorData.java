package com.koudesuk.createhammerbid.item.data;

import com.mojang.serialization.Codec;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.DyeColor;

/** Persistent colour carried by a Drapery Kit. White is represented by absence of the component. */
public record DraperyColorData(DyeColor color) {
    public static final Codec<DraperyColorData> CODEC = Codec.INT.xmap(
            id -> new DraperyColorData(DyeColor.byId(id)),
            data -> data.color().getId());

    public static final StreamCodec<RegistryFriendlyByteBuf, DraperyColorData> STREAM_CODEC = StreamCodec.of(
            (buf, data) -> buf.writeVarInt(data.color().getId()),
            buf -> new DraperyColorData(DyeColor.byId(buf.readVarInt())));
}
