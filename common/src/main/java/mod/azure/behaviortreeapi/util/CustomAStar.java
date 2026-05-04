package mod.azure.behaviortreeapi.util;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;

import java.util.*;

public final class CustomAStar {

    private CustomAStar() {}

    private record Node(
        BlockPos pos,
        double g,
        double f,
        Node parent
    ) {}

    /**
     * Finds a walkable path from {@code start} to {@code goal} using A* search.
     * If the goal cannot be reached within the search budget, returns the partial path
     * to the closest node found. Returns an empty list if no useful partial path exists.
     *
     * @param mob        the mob that will walk the path (used for size and safety checks)
     * @param start      the starting block position
     * @param goal       the target block position
     * @param maxRange   the maximum Manhattan distance from start that nodes may be explored
     * @param goalRadius the horizontal block radius within which the goal is considered reached
     * @return an ordered list of {@link BlockPos} waypoints from start to goal (or best partial),
     *         or an empty list if no path was found
     */
    public static List<BlockPos> findPath(Mob mob, BlockPos start, BlockPos goal, int maxRange, int goalRadius) {
        var level = mob.level();

        var open = new PriorityQueue<>(Comparator.comparingDouble(Node::f));
        Map<BlockPos, Double> bestCost = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();

        var startFeet = normalizeFeet(start);
        var goalFeet = normalizeFeet(goal);

        open.add(new Node(startFeet, 0.0D, heuristic(startFeet, goalFeet), null));
        bestCost.put(startFeet, 0.0D);

        var searched = 0;
        var maxSearched = 2000;
        Node bestPartial = null;
        var bestPartialScore = Double.MAX_VALUE;

        while (!open.isEmpty() && searched++ < maxSearched) {
            var current = open.poll();

            var partialScore = heuristic(current.pos(), goalFeet);

            if (partialScore < bestPartialScore) {
                bestPartialScore = partialScore;
                bestPartial = current;
            }

            if (!closed.add(current.pos())) {
                continue;
            }

            if (isCloseEnoughToGoal(current.pos(), goalFeet, goalRadius)) {
                return reconstruct(current);
            }

            for (var next : neighbors(level, mob, current.pos())) {

                if (closed.contains(next)) {
                    continue;
                }

                if (next.distManhattan(startFeet) > maxRange) {
                    continue;
                }

                var stepCost = movementCost(level, mob, current.pos(), next);

                if (stepCost >= 9999.0D) {
                    continue;
                }

                var newG = current.g() + stepCost;
                var oldG = bestCost.getOrDefault(next, Double.MAX_VALUE);

                if (newG < oldG) {
                    bestCost.put(next, newG);
                    var f = newG + heuristic(next, goalFeet);
                    open.add(new Node(next, newG, f, current));
                }
            }
        }
        if (bestPartial != null && bestPartial.parent() != null) {
            return reconstruct(bestPartial);
        }

        return Collections.emptyList();
    }

    /**
     * Returns whether the given position is within the goal radius horizontally and within
     * 2 blocks vertically of the goal.
     *
     * @param pos        the position to test
     * @param goal       the goal position
     * @param goalRadius the allowed horizontal radius
     * @return {@code true} if the position is close enough to the goal
     */
    private static boolean isCloseEnoughToGoal(BlockPos pos, BlockPos goal, int goalRadius) {
        var dx = pos.getX() - goal.getX();
        var dz = pos.getZ() - goal.getZ();

        return dx * dx + dz * dz <= goalRadius * goalRadius
            && Math.abs(pos.getY() - goal.getY()) <= 2;
    }

    /**
     * Reconstructs the path from the start to the given node by following parent links.
     *
     * @param node the terminal node of the path
     * @return an ordered list of {@link BlockPos} from start to {@code node}
     */
    private static List<BlockPos> reconstruct(Node node) {
        LinkedList<BlockPos> result = new LinkedList<>();

        var current = node;
        while (current != null) {
            result.addFirst(current.pos());
            current = current.parent();
        }

        return result;
    }

    /**
     * Computes the heuristic cost estimate between two positions. Uses a weighted Manhattan
     * distance that penalizes vertical movement more than horizontal movement.
     *
     * @param a the source position
     * @param b the destination position
     * @return the estimated cost from {@code a} to {@code b}
     */
    private static double heuristic(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX())
            + Math.abs(a.getY() - b.getY()) * 1.5D
            + Math.abs(a.getZ() - b.getZ());
    }

    /**
     * Returns all walkable neighbor positions reachable from the given position, including
     * same-level, one-block-up, and up-to-three-blocks-down variants in the four cardinal directions.
     *
     * @param level the world level
     * @param mob   the mob navigating the path
     * @param pos   the current feet position
     * @return a list of reachable neighboring {@link BlockPos} values
     */
    private static List<BlockPos> neighbors(Level level, Mob mob, BlockPos pos) {
        List<BlockPos> result = new ArrayList<>();

        int[][] dirs = {
            { 1, 0 },
            { -1, 0 },
            { 0, 1 },
            { 0, -1 }
        };

        for (var dir : dirs) {
            var base = pos.offset(dir[0], 0, dir[1]);

            tryAdd(level, mob, result, base);

            tryAdd(level, mob, result, base.above());

            for (int drop = 1; drop <= 3; drop++) {
                tryAdd(level, mob, result, base.below(drop));
            }
        }

        return result;
    }

    /**
     * Adds the given position to the result list if the mob can stand there.
     *
     * @param level  the world level
     * @param mob    the mob navigating the path
     * @param result the list to add to
     * @param feet   the candidate feet position
     */
    private static void tryAdd(Level level, Mob mob, List<BlockPos> result, BlockPos feet) {
        if (canStandAt(level, mob, feet)) {
            result.add(feet);
        }
    }

    /**
     * Returns whether the mob can safely stand at the given feet position.
     *
     * @param level the world level
     * @param mob   the mob to check
     * @param feet  the feet-level block position
     * @return {@code true} if the position passes the footprint safety check
     */
    private static boolean canStandAt(Level level, Mob mob, BlockPos feet) {
        return isSafeForMobFootprint(level, mob, feet);
    }

    /**
     * Calculates the movement cost from one block to the next. Returns a very high cost
     * for unsafe destination blocks. Adds a penalty for upward steps, a small bonus for
     * downward steps, and extra cost for blocks near danger zones.
     *
     * @param level the world level
     * @param mob   the mob navigating the path
     * @param from  the source block position
     * @param to    the destination block position
     * @return the movement cost, or {@code 9999.0} if the destination is impassable
     */
    private static double movementCost(Level level, Mob mob, BlockPos from, BlockPos to) {
        if (!MovementUtils.isSafeBlock(level, to)) {
            return 9999.0D;
        }

        if (!MovementUtils.isSafeBlock(level, to.below())) {
            return 9999.0D;
        }

        var cost = 1.0D;

        var dy = to.getY() - from.getY();

        if (dy > 0) {
            cost += 1.5D;
        } else if (dy < 0) {
            cost += 0.5D;
        }

        var dangerPaddingBlocks = Math.max(1, Mth.ceil(mob.getBbWidth() / 2.0D));

        for (
            var near : BlockPos.betweenClosed(
                to.offset(-dangerPaddingBlocks, -1, -dangerPaddingBlocks),
                to.offset(dangerPaddingBlocks, 1, dangerPaddingBlocks)
            )
        ) {
            if (!MovementUtils.isSafeBlock(level, near)) {
                cost += 4.0D;
            }
        }

        return cost;
    }

    /**
     * Normalizes the given position to a feet-level block position.
     * Currently, a no-op; present as an extension point for future snapping logic.
     *
     * @param pos the position to normalize
     * @return the normalized feet position
     */
    private static BlockPos normalizeFeet(BlockPos pos) {
        return pos;
    }

    /**
     * Returns whether the mob can safely stand at the given feet position, accounting for
     * the mob's full horizontal footprint. Checks that every column covered by the mob's
     * bounding box has clear feet and headspace, solid ground below, and no danger blocks.
     *
     * @param level the world level
     * @param mob   the mob whose footprint is checked
     * @param feet  the center feet-level block position
     * @return {@code true} if the entire footprint is safe to stand in
     */
    private static boolean isSafeForMobFootprint(Level level, Mob mob, BlockPos feet) {
        var padding = 0.10D;
        var radius = (mob.getBbWidth() / 2.0D) + padding;

        var centerX = feet.getX() + 0.5D;
        var centerZ = feet.getZ() + 0.5D;

        var minX = Mth.floor(centerX - radius);
        var maxX = Mth.floor(centerX + radius);
        var minZ = Mth.floor(centerZ - radius);
        var maxZ = Mth.floor(centerZ + radius);

        for (var x = minX; x <= maxX; x++) {
            for (var z = minZ; z <= maxZ; z++) {
                var checkFeet = new BlockPos(x, feet.getY(), z);
                var checkHead = checkFeet.above();
                var checkGround = checkFeet.below();

                if (!MovementUtils.isSafeBlock(level, checkFeet)) {
                    return false;
                }

                if (!MovementUtils.isSafeBlock(level, checkHead)) {
                    return false;
                }

                if (!level.getBlockState(checkFeet).getCollisionShape(level, checkFeet).isEmpty()) {
                    return false;
                }

                if (!level.getBlockState(checkHead).getCollisionShape(level, checkHead).isEmpty()) {
                    return false;
                }

                if (level.getBlockState(checkGround).getCollisionShape(level, checkGround).isEmpty()) {
                    return false;
                }
            }
        }

        return true;
    }
}
