package com.koudesuk.createhammerbid.registry;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.koudesuk.createhammerbid.block.AuctionDisplayBlock;
import com.koudesuk.createhammerbid.block.AuctionPackingStationBlock;
import com.koudesuk.createhammerbid.block.ConnectedGlassCasingBlock;
import com.koudesuk.createhammerbid.block.ContainmentChamberCoreBlock;
import com.koudesuk.createhammerbid.block.ContainmentDoorBlock;
import com.koudesuk.createhammerbid.block.ContainmentGlassBlock;
import com.koudesuk.createhammerbid.block.DraperyControllerBlock;
import com.koudesuk.createhammerbid.block.DraperyHeadBlock;
import com.koudesuk.createhammerbid.block.DraperyPartBlock;
import com.simibubi.create.content.decoration.encasing.CasingBlock;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;

public final class ModBlocks {
    public static final DeferredBlock<DraperyControllerBlock> DRAPERY_CONTROLLER = CreateHammerBid.BLOCKS.registerBlock(
            "auction_drapery_controller",
            DraperyControllerBlock::new,
            draperyProperties()
    );

    public static final DeferredBlock<DraperyPartBlock> DRAPERY_PART = CreateHammerBid.BLOCKS.registerBlock(
            "auction_drapery_part",
            DraperyPartBlock::new,
            draperyProperties()
    );

    public static final DeferredBlock<DraperyHeadBlock> DRAPERY_HEAD = CreateHammerBid.BLOCKS.registerBlock(
            "auction_drapery_head",
            DraperyHeadBlock::new,
            draperyProperties()
    );

    public static final DeferredBlock<AuctionDisplayBlock> AUCTION_DISPLAY_CASE = CreateHammerBid.BLOCKS.registerBlock(
            "auction_display_case",
            AuctionDisplayBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.GLASS)
                    .noOcclusion()
    );

    public static final DeferredBlock<AuctionPackingStationBlock> AUCTION_PACKING_STATION = CreateHammerBid.BLOCKS.registerBlock(
            "auction_packing_station",
            AuctionPackingStationBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.WOOD)
    );

    public static final DeferredBlock<CasingBlock> BRASS_FRAMED_WOOD = CreateHammerBid.BLOCKS.registerBlock(
            "brass_framed_wood",
            CasingBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.WOOD)
    );

    public static final DeferredBlock<CasingBlock> BRASS_FRAMED_PLANKS = CreateHammerBid.BLOCKS.registerBlock(
            "brass_framed_planks",
            CasingBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.WOOD)
    );

    public static final DeferredBlock<CasingBlock> BRASS_FRAMED_TRIM = CreateHammerBid.BLOCKS.registerBlock(
            "brass_framed_trim",
            CasingBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.WOOD)
    );

    public static final DeferredBlock<CasingBlock> BRASS_FRAMED_PILLAR = CreateHammerBid.BLOCKS.registerBlock(
            "brass_framed_pillar",
            CasingBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.WOOD)
    );

    public static final DeferredBlock<ConnectedGlassCasingBlock> BRASS_FRAMED_GLASS = CreateHammerBid.BLOCKS.registerBlock(
            "brass_framed_glass",
            ConnectedGlassCasingBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .strength(0.3F)
                    .sound(SoundType.GLASS)
                    .noOcclusion()
                    .isValidSpawn((state, level, pos, entityType) -> false)
                    .isRedstoneConductor(ModBlocks::never)
                    .isSuffocating(ModBlocks::never)
                    .isViewBlocking(ModBlocks::never)
    );

    public static final DeferredBlock<StairBlock> BRASS_FRAMED_STAIRS = CreateHammerBid.BLOCKS.registerBlock(
            "brass_framed_stairs",
            properties -> new StairBlock(BRASS_FRAMED_WOOD.get().defaultBlockState(), properties),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.WOOD)
    );

    public static final DeferredBlock<SlabBlock> BRASS_FRAMED_SLAB = CreateHammerBid.BLOCKS.registerBlock(
            "brass_framed_slab",
            SlabBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.WOOD)
    );

    public static final DeferredBlock<ContainmentChamberCoreBlock> CONTAINMENT_CHAMBER_CORE =
            CreateHammerBid.BLOCKS.registerBlock(
                    "containment_chamber_core",
                    ContainmentChamberCoreBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.0F, 8.0F)
                            .sound(SoundType.NETHERITE_BLOCK)
                            .noOcclusion()
    );

    public static final DeferredBlock<Block> CONTAINMENT_WALL = CreateHammerBid.BLOCKS.registerBlock(
            "containment_wall",
            Block::new,
            containmentProperties()
    );

    public static final DeferredBlock<Block> CONTAINMENT_VENT = CreateHammerBid.BLOCKS.registerBlock(
            "containment_vent",
            Block::new,
            containmentProperties()
    );

    // A redstone-controllable light for chamber interiors; vanilla's lamp logic fits exactly.
    public static final DeferredBlock<RedstoneLampBlock> CONTAINMENT_LAMP = CreateHammerBid.BLOCKS.registerBlock(
            "containment_lamp",
            RedstoneLampBlock::new,
            containmentProperties()
                    .lightLevel(state -> state.getValue(RedstoneLampBlock.LIT) ? 15 : 0)
    );

    public static final DeferredBlock<ContainmentGlassBlock> CONTAINMENT_GLASS = CreateHammerBid.BLOCKS.registerBlock(
            "containment_glass",
            ContainmentGlassBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .strength(3.0F, 8.0F)
                    .sound(SoundType.GLASS)
                    .noOcclusion()
                    .isValidSpawn((state, level, pos, entityType) -> false)
                    .isRedstoneConductor(ModBlocks::never)
                    .isSuffocating(ModBlocks::never)
                    .isViewBlocking(ModBlocks::never)
    );

    public static final DeferredBlock<ContainmentDoorBlock> CONTAINMENT_DOOR = CreateHammerBid.BLOCKS.registerBlock(
            "containment_door",
            ContainmentDoorBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.0F, 8.0F)
                    .sound(SoundType.NETHERITE_BLOCK)
                    .noOcclusion()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
    );

    private ModBlocks() {}

    private static BlockBehaviour.Properties containmentProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(3.0F, 8.0F)
                .sound(SoundType.NETHERITE_BLOCK);
    }

    private static BlockBehaviour.Properties draperyProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.WOOL)
                .strength(0.8F)
                .sound(SoundType.WOOL)
                .noCollission()
                .noOcclusion()
                .dynamicShape()
                .isValidSpawn((state, level, pos, type) -> false)
                .isRedstoneConductor(ModBlocks::never)
                .isSuffocating(ModBlocks::never)
                .isViewBlocking(ModBlocks::never);
    }

    private static boolean never(BlockState state, BlockGetter level, net.minecraft.core.BlockPos pos) {
        return false;
    }

    public static void register() {}
}
