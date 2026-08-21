package com.koudesuk.createhammerbid.containment;

import java.util.List;

import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.CreateHammerBid;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Every balance rule of the Containment Chamber in one place. Difficulty comes from datapack
 * entity-type tags with a config fallback, so servers can retune everything without code.
 */
public final class ContainmentRules {

    /** Blocks that may form the chamber shell (datapack extensible). */
    public static final TagKey<net.minecraft.world.level.block.Block> CONTAINMENT_WALL =
            BlockTags.create(rl("containment_wall"));

    public static final TagKey<EntityType<?>> BOSS = entityTag("containment/boss");
    public static final TagKey<EntityType<?>> BLACKLISTED = entityTag("containment/blacklisted");

    /** Difficulty tiers, checked highest first so an entity in several tags gets the hardest. */
    private static final List<DifficultyTier> DIFFICULTY_TIERS = List.of(
            new DifficultyTier(entityTag("containment/tier_256"), 256),
            new DifficultyTier(entityTag("containment/tier_128"), 128),
            new DifficultyTier(entityTag("containment/tier_64"), 64),
            new DifficultyTier(entityTag("containment/tier_32"), 32),
            new DifficultyTier(entityTag("containment/tier_16"), 16));

    private record DifficultyTier(TagKey<EntityType<?>> tag, int requiredRpm) {}

    /** RPM the capture power must reach for this entity type. */
    public static int requiredRpm(EntityType<?> type) {
        for (DifficultyTier tier : DIFFICULTY_TIERS)
            if (type.is(tier.tag()))
                return tier.requiredRpm();
        return Config.CONTAINMENT_DEFAULT_DIFFICULTY.get();
    }

    /** Players are never capturable; everything else is unless blacklisted by datapack. */
    public static boolean isCapturable(LivingEntity entity) {
        return !(entity instanceof Player) && entity.isAlive() && !entity.getType().is(BLACKLISTED);
    }

    public static boolean needsNetherite(EntityType<?> type) {
        return type.is(BOSS);
    }

    public static float capturePower(float speed, CapsuleTier tier) {
        return Math.abs(speed) * tier.powerMultiplier;
    }

    public static boolean isOvercompressed(float speed, int requiredRpm) {
        return Math.abs(speed) >= requiredRpm * Config.CONTAINMENT_OVERCOMPRESSION_FACTOR.get();
    }

    /** Largest interior volume the pressure field can stabilize at the given speed. */
    public static int maxStableVolume(float speed) {
        float rpm = Math.abs(speed);
        if (rpm >= 256) return 11 * 11 * 11;
        if (rpm >= 128) return 9 * 9 * 9;
        if (rpm >= 64) return 7 * 7 * 7;
        if (rpm >= 32) return 5 * 5 * 5;
        if (rpm >= 16) return 3 * 3 * 3;
        return 0;
    }

    /**
     * A block seals the chamber when it is tagged as containment wall and, if it has the
     * generic OPEN property (doors, trapdoors, gates), is currently closed. Keying on the
     * property instead of our door class lets datapacks tag any modded door and have it work.
     */
    public static boolean isSealing(BlockState state) {
        if (!state.is(CONTAINMENT_WALL))
            return false;
        return !(state.hasProperty(BlockStateProperties.OPEN) && state.getValue(BlockStateProperties.OPEN));
    }

    /**
     * Interior cells are anything a creature can occupy: air or blocks without a collision
     * shape (torches, buttons). Blocks with collision that are not sealing walls mean the
     * shell is illegal, handled by the validator. An open containment door lands here too:
     * not sealing, but its leftover collision panel keeps it impassable — a leak.
     */
    public static boolean isInteriorPassable(net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos,
            BlockState state) {
        return state.isAir() || state.getCollisionShape(level, pos).isEmpty();
    }

    private static TagKey<EntityType<?>> entityTag(String path) {
        return TagKey.create(Registries.ENTITY_TYPE, rl(path));
    }

    private static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(CreateHammerBid.MODID, path);
    }

    private ContainmentRules() {}
}
