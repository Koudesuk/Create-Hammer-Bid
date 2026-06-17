package com.koudesuk.createhammerbid.item.data;

import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Identity of a registered Bidder Paddle: who bids, never how much they can pay.
 * A paddle joins one auction at a time: {@code activeAuction} plus the {@code paddleNumber} issued
 * for that auction; both clear automatically once the auction ends ({@code paddleNumber == 0}
 * means "not in any auction").
 */
public record PaddleData(UUID paddleId, UUID owner, String ownerName, int paddleNumber,
        Optional<UUID> activeAuction) {

    public static final Codec<PaddleData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("paddle_id").forGetter(PaddleData::paddleId),
            UUIDUtil.CODEC.fieldOf("owner").forGetter(PaddleData::owner),
            Codec.STRING.fieldOf("owner_name").forGetter(PaddleData::ownerName),
            Codec.INT.optionalFieldOf("paddle_number", 0).forGetter(PaddleData::paddleNumber),
            UUIDUtil.CODEC.optionalFieldOf("active_auction").forGetter(PaddleData::activeAuction)
    ).apply(instance, PaddleData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, PaddleData> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, PaddleData::paddleId,
            UUIDUtil.STREAM_CODEC, PaddleData::owner,
            ByteBufCodecs.STRING_UTF8, PaddleData::ownerName,
            ByteBufCodecs.VAR_INT, PaddleData::paddleNumber,
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), PaddleData::activeAuction,
            PaddleData::new
    );

    public PaddleData joining(UUID auctionId, int number) {
        return new PaddleData(paddleId, owner, ownerName, number, Optional.of(auctionId));
    }

    public PaddleData cleared() {
        return new PaddleData(paddleId, owner, ownerName, 0, Optional.empty());
    }
}
