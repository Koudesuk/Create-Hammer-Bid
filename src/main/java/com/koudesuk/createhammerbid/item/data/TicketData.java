package com.koudesuk.createhammerbid.item.data;

import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** Receipt of a finished auction; proof that {@code winner} may claim {@code soldItem}. */
public record TicketData(UUID auctionId, UUID winner, String winnerName, String sellerName,
        ItemStack soldItem, ItemStack paymentItem, long finalPrice, long soldGameTime) {

    public static final Codec<TicketData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("auction_id").forGetter(TicketData::auctionId),
            UUIDUtil.CODEC.fieldOf("winner").forGetter(TicketData::winner),
            Codec.STRING.fieldOf("winner_name").forGetter(TicketData::winnerName),
            Codec.STRING.fieldOf("seller_name").forGetter(TicketData::sellerName),
            ItemStack.OPTIONAL_CODEC.fieldOf("sold_item").forGetter(TicketData::soldItem),
            ItemStack.OPTIONAL_CODEC.fieldOf("payment_item").forGetter(TicketData::paymentItem),
            Codec.LONG.fieldOf("final_price").forGetter(TicketData::finalPrice),
            Codec.LONG.fieldOf("sold_game_time").forGetter(TicketData::soldGameTime)
    ).apply(instance, TicketData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, TicketData> STREAM_CODEC = StreamCodec.of(
            (buf, data) -> {
                UUIDUtil.STREAM_CODEC.encode(buf, data.auctionId());
                UUIDUtil.STREAM_CODEC.encode(buf, data.winner());
                buf.writeUtf(data.winnerName());
                buf.writeUtf(data.sellerName());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, data.soldItem());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, data.paymentItem());
                buf.writeVarLong(data.finalPrice());
                buf.writeVarLong(data.soldGameTime());
            },
            buf -> new TicketData(
                    UUIDUtil.STREAM_CODEC.decode(buf),
                    UUIDUtil.STREAM_CODEC.decode(buf),
                    buf.readUtf(),
                    buf.readUtf(),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                    buf.readVarLong(),
                    buf.readVarLong()
            )
    );
}
