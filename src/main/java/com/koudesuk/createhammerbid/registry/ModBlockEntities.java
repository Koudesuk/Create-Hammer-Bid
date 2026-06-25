package com.koudesuk.createhammerbid.registry;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.blockentity.AuctionDisplayBE;
import com.koudesuk.createhammerbid.blockentity.AuctionPackingStationBE;
import com.koudesuk.createhammerbid.blockentity.DraperyControllerBE;
import com.koudesuk.createhammerbid.blockentity.DraperyHeadBE;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateHammerBid.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AuctionDisplayBE>> AUCTION_DISPLAY_CASE =
            BLOCK_ENTITIES.register("auction_display_case",
                    () -> BlockEntityType.Builder.of(AuctionDisplayBE::new, ModBlocks.AUCTION_DISPLAY_CASE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AuctionPackingStationBE>> AUCTION_PACKING_STATION =
            BLOCK_ENTITIES.register("auction_packing_station",
                    () -> BlockEntityType.Builder.of(AuctionPackingStationBE::new, ModBlocks.AUCTION_PACKING_STATION.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DraperyControllerBE>> DRAPERY_CONTROLLER =
            BLOCK_ENTITIES.register("auction_drapery_controller",
                    () -> BlockEntityType.Builder.of(DraperyControllerBE::new,
                            ModBlocks.DRAPERY_CONTROLLER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DraperyHeadBE>> DRAPERY_HEAD =
            BLOCK_ENTITIES.register("auction_drapery_head",
                    () -> BlockEntityType.Builder.of(DraperyHeadBE::new,
                            ModBlocks.DRAPERY_HEAD.get()).build(null));

    private ModBlockEntities() {}

    public static void register() {}
}
