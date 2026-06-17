package com.koudesuk.createhammerbid.item.data;

import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Binding of a Vault Account Card: only identity and the vault <em>controller</em> position.
 * Balances are never stored on the card - the server checks the actual vault every time
 * (design doc 6.1).
 */
public record VaultCardData(UUID owner, String ownerName, GlobalPos vaultController, long boundGameTime) {

    public static final Codec<VaultCardData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("owner").forGetter(VaultCardData::owner),
            Codec.STRING.fieldOf("owner_name").forGetter(VaultCardData::ownerName),
            GlobalPos.CODEC.fieldOf("vault_controller").forGetter(VaultCardData::vaultController),
            Codec.LONG.fieldOf("bound_game_time").forGetter(VaultCardData::boundGameTime)
    ).apply(instance, VaultCardData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, VaultCardData> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, VaultCardData::owner,
            ByteBufCodecs.STRING_UTF8, VaultCardData::ownerName,
            GlobalPos.STREAM_CODEC, VaultCardData::vaultController,
            ByteBufCodecs.VAR_LONG, VaultCardData::boundGameTime,
            VaultCardData::new
    );
}
