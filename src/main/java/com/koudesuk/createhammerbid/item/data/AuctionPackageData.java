package com.koudesuk.createhammerbid.item.data;

import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * Identity of an Auction Package: which auction produced it and who may unwrap it. The prize
 * itself lives in Create's {@code PACKAGE_CONTENTS} component, never here.
 */
public record AuctionPackageData(UUID auctionId, UUID winner, String winnerName, String sellerName,
        ItemStack paymentItem, long finalPrice) {

    public static final Codec<AuctionPackageData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("auction_id").forGetter(AuctionPackageData::auctionId),
            UUIDUtil.CODEC.fieldOf("winner").forGetter(AuctionPackageData::winner),
            Codec.STRING.fieldOf("winner_name").forGetter(AuctionPackageData::winnerName),
            Codec.STRING.fieldOf("seller_name").forGetter(AuctionPackageData::sellerName),
            ItemStack.OPTIONAL_CODEC.fieldOf("payment_item").forGetter(AuctionPackageData::paymentItem),
            Codec.LONG.fieldOf("final_price").forGetter(AuctionPackageData::finalPrice)
    ).apply(instance, AuctionPackageData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, AuctionPackageData> STREAM_CODEC = StreamCodec.of(
            (buf, data) -> {
                UUIDUtil.STREAM_CODEC.encode(buf, data.auctionId());
                UUIDUtil.STREAM_CODEC.encode(buf, data.winner());
                buf.writeUtf(data.winnerName());
                buf.writeUtf(data.sellerName());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, data.paymentItem());
                buf.writeVarLong(data.finalPrice());
            },
            buf -> new AuctionPackageData(
                    UUIDUtil.STREAM_CODEC.decode(buf),
                    UUIDUtil.STREAM_CODEC.decode(buf),
                    buf.readUtf(),
                    buf.readUtf(),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                    buf.readVarLong()
            )
    );
}
