package com.koudesuk.createhammerbid.block;

import com.koudesuk.createhammerbid.registry.ModBlockEntities;
import com.simibubi.create.content.decoration.slidingDoor.SlidingDoorBlock;
import com.simibubi.create.content.decoration.slidingDoor.SlidingDoorBlockEntity;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.pathfinder.PathType;

/**
 * The chamber's airtight door, animated like Create's train doors: the panel slides aside
 * instead of swinging. Sealing is not special-cased to this class — the validator only looks
 * at the containment_wall tag and the generic OPEN property, so datapacks can substitute any
 * door. Non-folding, so the renderer just translates the door's own block model; no partial
 * models are needed.
 */
public class ContainmentDoorBlock extends SlidingDoorBlock {

    public static final BlockSetType CONTAINMENT_SET_TYPE = BlockSetType.register(new BlockSetType(
            "create_hammer_bid:containment", true, true, true,
            BlockSetType.PressurePlateSensitivity.MOBS, SoundType.NETHERITE_BLOCK,
            net.minecraft.sounds.SoundEvents.IRON_DOOR_CLOSE, net.minecraft.sounds.SoundEvents.IRON_DOOR_OPEN,
            net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE, net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_OPEN,
            net.minecraft.sounds.SoundEvents.STONE_PRESSURE_PLATE_CLICK_OFF,
            net.minecraft.sounds.SoundEvents.STONE_PRESSURE_PLATE_CLICK_ON,
            net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_OFF,
            net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_ON));

    public ContainmentDoorBlock(Properties properties) {
        super(properties, CONTAINMENT_SET_TYPE, false);
    }

    @Override
    public BlockEntityType<? extends SlidingDoorBlockEntity> getBlockEntityType() {
        return ModBlockEntities.CONTAINMENT_DOOR.get();
    }

    /**
     * An airtight door is not a mob door. Vanilla derives the path type from
     * {@link net.minecraft.world.level.block.state.properties.BlockSetType#canOpenByHand()},
     * which has to stay true so players can still operate it by hand - but that also marks the
     * closed door as a wooden one, and pathfinders (villagers above all) then route straight into
     * it hunting for a way out. They cannot actually open it, so they end up wedged in the
     * doorway, half outside the chamber and out of the Core's reach. Reporting it as an iron door
     * keeps them where they belong: inside.
     */
    @Override
    public PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob) {
        return state.getValue(OPEN) ? PathType.DOOR_OPEN : PathType.DOOR_IRON_CLOSED;
    }
}
