package mod.azure.behaviortreeapi.util;

import mod.azure.behaviortreeapi.CommonMod;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;

public final class MovementUtils {

    private static final double DEFAULT_LOOK_AHEAD = 1.25D;

    private static final int[] STEER_ANGLES = { 30, -30, 60, -60, 90, -90, 120, -120, 150, -150 };

    private MovementUtils() {}

    /**
     * Returns whether the block at the given position is free of danger blocks and danger fluids.
     *
     * @param level the world level
     * @param pos   the block position to check
     * @return {@code true} if the block is safe to occupy
     */
    public static boolean isSafeBlock(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.is(CommonMod.DANGER_BLOCKS))
            return false;
        return !state.getFluidState().is(CommonMod.DANGER_FLUIDS);
    }

    /**
     * Returns whether there is a safe, solid ground block within the given vertical drop distance
     * below the feet position.
     *
     * @param level    the world level
     * @param feetPos  the starting feet position
     * @param maxDrop  the maximum number of blocks to check downward
     * @return {@code true} if safe ground exists within the drop range
     */
    private static boolean hasGroundWithinDrop(Level level, BlockPos feetPos, int maxDrop) {
        for (var drop = 1; drop <= maxDrop; drop++) {
            var ground = feetPos.below(drop);

            if (
                !level.getBlockState(ground).getCollisionShape(level, ground).isEmpty()
                    && isSafeBlock(level, ground)
            ) {
                return true;
            }
        }

        return false;
    }

    /**
     * Returns whether the path ahead of the mob in the given direction is safe to travel.
     * Checks feet, head, and ground positions across the mob's width at regular intervals
     * up to {@code distance} blocks ahead.
     *
     * @param mob      the mob planning to move
     * @param forward  the normalized horizontal direction to check
     * @param distance how far ahead to scan in blocks
     * @return {@code true} if the entire scanned path is safe
     */
    public static boolean isSafeAhead(Mob mob, Vec3 forward, double distance) {
        var level = mob.level();
        var feetY = mob.getBoundingBox().minY;
        var side = new Vec3(-forward.z, 0.0D, forward.x);
        var halfW = (mob.getBbWidth() / 2.0D) + 0.15D;

        for (var d = 0.25D; d <= distance; d += 0.25D) {
            var center = mob.position().add(forward.scale(d));

            for (var s = -halfW; s <= halfW; s += halfW / 2.0D) {
                var sample = center.add(side.scale(s));

                var feetPos = BlockPos.containing(sample.x, feetY, sample.z);
                var groundPos = feetPos.below();
                var headPos = feetPos.above();

                if (!isSafeBlock(level, feetPos))
                    return false;

                if (!isSafeBlock(level, headPos))
                    return false;

                if (!level.getBlockState(feetPos).getCollisionShape(level, feetPos).isEmpty())
                    return false;

                if (!level.getBlockState(headPos).getCollisionShape(level, headPos).isEmpty())
                    return false;

                if (!hasGroundWithinDrop(level, feetPos, 9))
                    return false;

                if (level.getBlockState(feetPos).getFluidState().is(FluidTags.LAVA))
                    return false;
                if (level.getBlockState(groundPos).getFluidState().is(FluidTags.LAVA))
                    return false;
            }
        }

        return true;
    }

    /**
     * Finds the safest movement vector close to the desired movement by trying progressively
     * larger steering angles. Maintains a bias toward the previously successful steering side
     * to improve wall-following behavior. Returns {@link Vec3#ZERO} if no safe direction exists.
     *
     * @param mob             the mob attempting to move
     * @param desiredMovement the preferred movement vector
     * @param steerBias       a single-element array holding the current steering bias
     *                        ({@code 0} = no preference, {@code 1} = right, {@code -1} = left);
     *                        updated in-place when a safe direction is found
     * @return the safest available movement vector, or {@link Vec3#ZERO} if none found
     */
    public static Vec3 findSafeMovement(Mob mob, Vec3 desiredMovement, int[] steerBias) {
        var horizontal = new Vec3(desiredMovement.x, 0.0D, desiredMovement.z);
        var length = horizontal.length();

        if (length < 0.001D)
            return desiredMovement;

        var forward = horizontal.normalize();

        if (isSafeAhead(mob, forward, DEFAULT_LOOK_AHEAD)) {
            steerBias[0] = 0;
            return desiredMovement;
        }

        var angles = sortByBias(steerBias[0]);

        for (var angleDeg : angles) {
            var rotated = rotate(forward, angleDeg);
            if (isSafeAhead(mob, rotated, DEFAULT_LOOK_AHEAD)) {
                steerBias[0] = angleDeg > 0 ? 1 : -1;
                return rotated.scale(length);
            }
        }

        if (steerBias[0] != 0) {
            var wallFollow = rotate(forward, steerBias[0] > 0 ? 90 : -90);
            if (isSafeAhead(mob, wallFollow, DEFAULT_LOOK_AHEAD * 0.5D)) {
                return wallFollow.scale(length);
            }
        }

        return Vec3.ZERO;
    }

    /**
     * Rotates the given horizontal forward vector by the specified angle in degrees.
     *
     * @param forward  the normalized horizontal direction vector
     * @param angleDeg the rotation angle in degrees (positive = clockwise when viewed from above)
     * @return the rotated direction vector
     */
    private static Vec3 rotate(Vec3 forward, int angleDeg) {
        var radians = Math.toRadians(angleDeg);
        var cos = Math.cos(radians);
        var sin = Math.sin(radians);
        return new Vec3(
            forward.x * cos - forward.z * sin,
            0.0D,
            forward.x * sin + forward.z * cos
        );
    }

    /**
     * Returns the steering angle array sorted so that angles matching the given bias direction
     * are tried first, reducing oscillation when following walls.
     *
     * @param bias the current steering bias ({@code 0} = no preference, positive = prefer right,
     *             negative = prefer left)
     * @return the sorted array of candidate steering angles
     */
    private static int[] sortByBias(int bias) {
        if (bias == 0)
            return MovementUtils.STEER_ANGLES;

        var preferred = new ArrayList<Integer>();
        var other = new ArrayList<Integer>();

        for (var a : MovementUtils.STEER_ANGLES) {
            if ((bias > 0 && a > 0) || (bias < 0 && a < 0)) {
                preferred.add(a);
            } else {
                other.add(a);
            }
        }

        preferred.addAll(other);
        return preferred.stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * Calculates a repulsion vector pushing the mob away from nearby danger entities.
     * Each danger entity within the danger radius contributes a weighted offset inversely
     * proportional to distance.
     *
     * @param mob the mob to calculate repulsion for
     * @return an accumulated repulsion vector, or {@link Vec3#ZERO} if no danger entities are nearby
     */
    public static Vec3 getDangerEntityRepulsion(Mob mob) {
        final var dangerRadius = 5.0D;
        final var dangerRadiusSqr = dangerRadius * dangerRadius;
        final var avoidStrength = 1.25D;

        var away = Vec3.ZERO;
        var box = mob.getBoundingBox().inflate(dangerRadius);

        for (var entity : mob.level().getEntities(mob, box)) {
            if (!entity.getType().is(CommonMod.DANGER_ENTITIES)) {
                continue;
            }

            var offset = mob.position().subtract(entity.position());
            var distSqr = offset.lengthSqr();

            if (distSqr > dangerRadiusSqr) {
                continue;
            }

            if (distSqr < 0.0001D) {
                offset = Vec3.directionFromRotation(0.0F, mob.getYRot()).scale(-1.0D);
                distSqr = 0.0001D;
            }

            var distance = Math.sqrt(distSqr);
            var weight = 1.0D - distance / dangerRadius;

            away = away.add(offset.normalize().scale(weight * avoidStrength));
        }

        return away;
    }

    /**
     * Blends the desired movement with a repulsion vector away from nearby danger entities.
     * If no danger is present the desired movement is returned unchanged. If the desired
     * speed is negligible, returns a slow escape vector in the repulsion direction.
     *
     * @param mob             the mob to steer
     * @param desiredMovement the originally desired movement vector
     * @return a blended movement vector that steers away from danger while preserving speed
     */
    public static Vec3 steerAwayFromDangerEntities(Mob mob, Vec3 desiredMovement) {
        var away = getDangerEntityRepulsion(mob);

        if (away.lengthSqr() < 0.0001D) {
            return desiredMovement;
        }

        var desiredHorizontal = new Vec3(desiredMovement.x, 0.0D, desiredMovement.z);
        var desiredLength = desiredHorizontal.length();

        if (desiredLength < 0.001D) {
            return away.normalize().scale(0.12D);
        }

        var blended = desiredHorizontal.add(away);

        if (blended.lengthSqr() < 0.0001D) {
            return away.normalize().scale(desiredLength);
        }

        return blended.normalize().scale(desiredLength);
    }

    /**
     * Returns whether the mob would have a safe landing spot if it leaped in the given
     * direction for approximately the given horizontal distance.
     *
     * @param mob       the mob that would leap
     * @param direction the intended leap direction (Y component is ignored)
     * @param distance  the horizontal distance to project forward
     * @return {@code true} if the projected landing position is safe and has ground within 4 blocks below
     */
    public static boolean hasSafeLandingAfterLeap(Mob mob, Vec3 direction, double distance) {
        if (direction.lengthSqr() < 0.0001D) {
            return false;
        }

        var level = mob.level();
        var forward = new Vec3(direction.x, 0.0D, direction.z).normalize();

        var landingCenter = mob.position().add(forward.scale(distance));
        var feetY = mob.getBoundingBox().minY;

        var feetPos = BlockPos.containing(
            landingCenter.x,
            feetY,
            landingCenter.z
        );

        var headPos = feetPos.above();

        if (!isSafeBlock(level, feetPos)) {
            return false;
        }

        if (!isSafeBlock(level, headPos)) {
            return false;
        }

        if (!level.getBlockState(feetPos).getCollisionShape(level, feetPos).isEmpty()) {
            return false;
        }

        if (!level.getBlockState(headPos).getCollisionShape(level, headPos).isEmpty()) {
            return false;
        }

        return hasGroundWithinDrop(level, feetPos, 4);
    }

    /**
     * Returns whether any danger entity is close enough to exert repulsion on the mob.
     *
     * @param mob the mob to check
     * @return {@code true} if at least one danger entity is within repulsion range
     */
    public static boolean hasNearbyDangerEntity(Mob mob) {
        return getDangerEntityRepulsion(mob).lengthSqr() > 0.0001D;
    }
}
