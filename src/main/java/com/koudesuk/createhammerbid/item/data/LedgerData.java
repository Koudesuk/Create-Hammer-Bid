package com.koudesuk.createhammerbid.item.data;

import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Identity of a registered Auctioneer Ledger; never stores prices, escrow or balances.
 * {@code boundCase} links the ledger to the display case currently holding the owner's item, which
 * lets the owner open the auction GUI from anywhere; it is dropped lazily once the case no longer
 * holds their item.
 */
public record LedgerData(UUID owner, String ownerName, Optional<GlobalPos> receivingVault,
        Optional<GlobalPos> boundCase) {

    public static final Codec<LedgerData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("owner").forGetter(LedgerData::owner),
            Codec.STRING.fieldOf("owner_name").forGetter(LedgerData::ownerName),
            GlobalPos.CODEC.optionalFieldOf("receiving_vault").forGetter(LedgerData::receivingVault),
            GlobalPos.CODEC.optionalFieldOf("bound_case").forGetter(LedgerData::boundCase)
    ).apply(instance, LedgerData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, LedgerData> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, LedgerData::owner,
            ByteBufCodecs.STRING_UTF8, LedgerData::ownerName,
            ByteBufCodecs.optional(GlobalPos.STREAM_CODEC), LedgerData::receivingVault,
            ByteBufCodecs.optional(GlobalPos.STREAM_CODEC), LedgerData::boundCase,
            LedgerData::new
    );

    public LedgerData withReceivingVault(GlobalPos vault) {
        return new LedgerData(owner, ownerName, Optional.of(vault), boundCase);
    }

    public LedgerData withoutReceivingVault() {
        return new LedgerData(owner, ownerName, Optional.empty(), boundCase);
    }

    public LedgerData withBoundCase(GlobalPos casePos) {
        return new LedgerData(owner, ownerName, receivingVault, Optional.of(casePos));
    }

    public LedgerData withoutBoundCase() {
        return new LedgerData(owner, ownerName, receivingVault, Optional.empty());
    }
}
