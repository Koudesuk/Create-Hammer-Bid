package com.koudesuk.createhammerbid.containment;

import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The interior of a validated Containment Chamber. Never persisted — rebuilt by
 * {@link ChamberValidator} whenever it is needed; only the volume survives as an int on the
 * block entity for stress accounting across reloads.
 */
public record ChamberShape(Set<BlockPos> interior, BlockPos min, BlockPos max) {

    public int volume() {
        return interior.size();
    }

    public int sizeX() {
        return max.getX() - min.getX() + 1;
    }

    public int sizeY() {
        return max.getY() - min.getY() + 1;
    }

    public int sizeZ() {
        return max.getZ() - min.getZ() + 1;
    }

    /** Full interior bounds, for entity queries. */
    public AABB toAABB() {
        return new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1);
    }

    /**
     * Whether a creature counts as being in this chamber.
     * <p>
     * Chambers may be any shape, so the interior cell set is the authority and {@link #toAABB()}
     * is only the broad phase for the entity query. The rule is simply "does it occupy any of my
     * interior cells": demanding that a whole hitbox fit strictly between the walls used to drop
     * anything leaning on a door or standing on a carpet, and the chamber has to be sealed before
     * any of this is asked, so nothing outside can be overlapping the inside anyway.
     */
    public boolean contains(Entity entity) {
        AABB bounds = entity.getBoundingBox();
        for (BlockPos cell : BlockPos.betweenClosed(
                BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ)))
            if (interior.contains(cell))
                return true;
        return false;
    }

    /** Release anchor: horizontal centre, snapped to the chamber floor. */
    public Vec3 center() {
        return new Vec3((min.getX() + max.getX() + 1) / 2.0, min.getY(), (min.getZ() + max.getZ() + 1) / 2.0);
    }

    /** Whether an entity of the given dimensions could stand inside at all. */
    public boolean fits(float width, float height) {
        return width <= sizeX() && width <= sizeZ() && height <= sizeY();
    }
}
