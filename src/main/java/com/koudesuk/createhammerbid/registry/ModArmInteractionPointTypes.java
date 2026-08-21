package com.koudesuk.createhammerbid.registry;

import com.koudesuk.createhammerbid.CreateHammerBid;
import com.simibubi.create.api.registry.CreateRegistries;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPoint;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPointType;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Lets Mechanical Arms select our machines as take/deposit targets. The base
 * {@link ArmInteractionPoint} moves items through the block's regular ItemHandler capability,
 * so the same rules the funnels obey (core: insert while idle, extract results only; station:
 * extract-only queue) apply to arms with no extra logic.
 */
public final class ModArmInteractionPointTypes {
    public static final DeferredRegister<ArmInteractionPointType> ARM_POINT_TYPES =
            DeferredRegister.create(CreateRegistries.ARM_INTERACTION_POINT_TYPE, CreateHammerBid.MODID);

    static {
        ARM_POINT_TYPES.register("containment_chamber_core",
                () -> new BlockBoundType(ModBlocks.CONTAINMENT_CHAMBER_CORE.get()));
        ARM_POINT_TYPES.register("auction_packing_station",
                () -> new BlockBoundType(ModBlocks.AUCTION_PACKING_STATION.get()));
    }

    /** One type per machine block; the default point behaviour is exactly what we need. */
    private static class BlockBoundType extends ArmInteractionPointType {
        private final Block block;

        BlockBoundType(Block block) {
            this.block = block;
        }

        @Override
        public boolean canCreatePoint(Level level, BlockPos pos, BlockState state) {
            return state.is(block);
        }

        @Override
        public ArmInteractionPoint createPoint(Level level, BlockPos pos, BlockState state) {
            return new ArmInteractionPoint(this, level, pos, state);
        }
    }

    private ModArmInteractionPointTypes() {}

    public static void register() {}
}
