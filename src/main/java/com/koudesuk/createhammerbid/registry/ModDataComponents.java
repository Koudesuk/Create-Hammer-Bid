package com.koudesuk.createhammerbid.registry;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.item.data.AuctionPackageData;
import com.koudesuk.createhammerbid.item.data.DraperyColorData;
import com.koudesuk.createhammerbid.item.data.LedgerData;
import com.koudesuk.createhammerbid.item.data.PaddleData;
import com.koudesuk.createhammerbid.item.data.SpecimenData;
import com.koudesuk.createhammerbid.item.data.TicketData;
import com.koudesuk.createhammerbid.item.data.VaultCardData;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModDataComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, CreateHammerBid.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<LedgerData>> LEDGER_DATA =
            COMPONENTS.registerComponentType("ledger_data",
                    builder -> builder.persistent(LedgerData.CODEC).networkSynchronized(LedgerData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PaddleData>> PADDLE_DATA =
            COMPONENTS.registerComponentType("paddle_data",
                    builder -> builder.persistent(PaddleData.CODEC).networkSynchronized(PaddleData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<VaultCardData>> VAULT_CARD_DATA =
            COMPONENTS.registerComponentType("vault_card_data",
                    builder -> builder.persistent(VaultCardData.CODEC).networkSynchronized(VaultCardData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TicketData>> TICKET_DATA =
            COMPONENTS.registerComponentType("ticket_data",
                    builder -> builder.persistent(TicketData.CODEC).networkSynchronized(TicketData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AuctionPackageData>> AUCTION_PACKAGE_DATA =
            COMPONENTS.registerComponentType("auction_package_data",
                    builder -> builder.persistent(AuctionPackageData.CODEC)
                            .networkSynchronized(AuctionPackageData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DraperyColorData>> DRAPERY_COLOR =
            COMPONENTS.registerComponentType("drapery_color",
                    builder -> builder.persistent(DraperyColorData.CODEC)
                            .networkSynchronized(DraperyColorData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SpecimenData>> SPECIMEN_DATA =
            COMPONENTS.registerComponentType("specimen_data",
                    builder -> builder.persistent(SpecimenData.CODEC)
                            .networkSynchronized(SpecimenData.STREAM_CODEC));

    private ModDataComponents() {}

    public static void register() {}
}
