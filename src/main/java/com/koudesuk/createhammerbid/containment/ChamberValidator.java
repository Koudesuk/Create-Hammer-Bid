package com.koudesuk.createhammerbid.containment;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import javax.annotation.Nullable;

import com.koudesuk.createhammerbid.Config;
import com.koudesuk.createhammerbid.block.ContainmentChamberCoreBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Flood-fill legality check for player-built Containment Chambers. The Core is part of the
 * wall shell (it is in the containment_wall tag itself), so the fill starts one block in
 * front of its facing and treats the Core like any other wall — no special case.
 */
public final class ChamberValidator {

    public enum Problem {
        OK, NO_INTERIOR, NOT_SEALED, TOO_SMALL, TOO_LARGE, MULTIPLE_CORES
    }

    public record Result(@Nullable ChamberShape shape, Problem problem, @Nullable BlockPos problemPos) {
        public boolean ok() {
            return problem == Problem.OK;
        }

        static Result fail(Problem problem, @Nullable BlockPos pos) {
            return new Result(null, problem, pos);
        }
    }

    public static Result validate(Level level, BlockPos corePos, Direction coreFacing) {
        BlockPos start = corePos.relative(coreFacing);
        BlockState startState = level.getBlockState(start);
        if (!ContainmentRules.isInteriorPassable(level, start, startState))
            return Result.fail(Problem.NO_INTERIOR, start);

        int maxSize = Config.CONTAINMENT_MAX_INTERIOR_SIZE.get();
        int minSize = Config.CONTAINMENT_MIN_INTERIOR_SIZE.get();
        int budget = maxSize * maxSize * maxSize;

        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        visited.add(start);
        queue.add(start);

        int minX = start.getX(), minY = start.getY(), minZ = start.getZ();
        int maxX = minX, maxY = minY, maxZ = minZ;

        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (visited.contains(next))
                    continue;

                BlockState state = level.getBlockState(next);
                if (ContainmentRules.isSealing(state)) {
                    // Exactly one Core may drive a chamber; a second one in the shell is an error.
                    if (state.getBlock() instanceof ContainmentChamberCoreBlock && !next.equals(corePos))
                        return Result.fail(Problem.MULTIPLE_CORES, next);
                    continue;
                }
                if (!ContainmentRules.isInteriorPassable(level, next, state))
                    return Result.fail(Problem.NOT_SEALED, next);

                int newMinX = Math.min(minX, next.getX()), newMaxX = Math.max(maxX, next.getX());
                int newMinY = Math.min(minY, next.getY()), newMaxY = Math.max(maxY, next.getY());
                int newMinZ = Math.min(minZ, next.getZ()), newMaxZ = Math.max(maxZ, next.getZ());
                if (newMaxX - newMinX + 1 > maxSize || newMaxY - newMinY + 1 > maxSize
                        || newMaxZ - newMinZ + 1 > maxSize || visited.size() >= budget)
                    return Result.fail(Problem.TOO_LARGE, next);

                minX = newMinX; maxX = newMaxX;
                minY = newMinY; maxY = newMaxY;
                minZ = newMinZ; maxZ = newMaxZ;
                visited.add(next);
                queue.add(next);
            }
        }

        if (maxX - minX + 1 < minSize || maxY - minY + 1 < minSize || maxZ - minZ + 1 < minSize)
            return Result.fail(Problem.TOO_SMALL, null);

        return new Result(new ChamberShape(Set.copyOf(visited), new BlockPos(minX, minY, minZ),
                new BlockPos(maxX, maxY, maxZ)), Problem.OK, null);
    }

    private ChamberValidator() {}
}
