package mod.azure.behaviortreeapi.actions;

import mod.azure.behaviortreeapi.core.*;
import mod.azure.behaviortreeapi.util.MovementUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class WanderAction<E extends Mob> implements Action<E> {

    private static final int DESTINATION_ATTEMPTS = 16;

    private final double speed;

    private final int priority;

    private final int minDuration;

    private final int maxDuration;

    private final double radius;

    private final int[] steerBias = { 0 };

    private Vec3 destination;

    private int age;

    private int duration;

    /**
     * Creates a wander action with the given movement parameters.
     *
     * @param speed       horizontal movement speed in blocks per tick
     * @param priority    the priority of this action
     * @param radius      the maximum distance from the mob's current position to pick a destination
     * @param minDuration the minimum number of ticks to wander before succeeding
     * @param maxDuration the maximum number of ticks to wander before succeeding
     */
    public WanderAction(double speed, int priority, double radius, int minDuration, int maxDuration) {
        this.speed = speed;
        this.priority = priority;
        this.radius = radius;
        this.minDuration = minDuration;
        this.maxDuration = maxDuration;
    }

    /**
     * {@inheritDoc}
     * Resets the age counter, picks a random duration, and selects an initial wander destination.
     */
    @Override
    public void start(E mob, Blackboard blackboard, Cooldowns cooldowns) {
        this.age = 0;
        this.duration = minDuration + mob.getRandom().nextInt(maxDuration - minDuration + 1);
        this.destination = findWanderDestination(mob);
        mob.setAggressive(false);
    }

    /**
     * {@inheritDoc}
     * Interrupts if the mob is dead or a live target is present. Moves the mob toward the
     * chosen destination using safe-movement steering; retries destination selection if the
     * current one is null or reached.
     */
    @Override
    public ActionStatus tick(E mob, Blackboard blackboard, Cooldowns cooldowns) {
        if (mob.getHealth() <= 0) {
            return ActionStatus.INTERRUPTED;
        }

        var target = blackboard.get(AiKeys.TARGET, LivingEntity.class);
        if (target != null && target.isAlive()) {
            return ActionStatus.INTERRUPTED;
        }

        age++;

        if (destination == null) {
            destination = findWanderDestination(mob);
            if (destination == null) {
                return ActionStatus.RUNNING;
            }
        }

        var delta = destination.subtract(mob.position());
        if (delta.lengthSqr() < 0.5D || age >= duration) {
            return ActionStatus.SUCCESS;
        }

        var movement = delta.normalize().scale(speed);
        var safeMovement = MovementUtils.findSafeMovement(mob, movement, steerBias);

        if (safeMovement.equals(Vec3.ZERO)) {
            return ActionStatus.FAILURE;
        }

        mob.setDeltaMovement(safeMovement.x, mob.getDeltaMovement().y, safeMovement.z);
        mob.hasImpulse = true;
        faceMovementDirection(mob, safeMovement);

        return ActionStatus.RUNNING;
    }

    /**
     * {@inheritDoc}
     * Applies friction to bleed off horizontal momentum when the action ends.
     */
    @Override
    public void stop(E mob, Blackboard blackboard, ActionStatus reason) {
        mob.setDeltaMovement(
            mob.getDeltaMovement().x * 0.25D,
            mob.getDeltaMovement().y,
            mob.getDeltaMovement().z * 0.25D
        );
    }

    /**
     * {@inheritDoc}
     * Always returns {@code true}; wandering can be interrupted by a target or higher-priority action.
     */
    @Override
    public boolean isInterruptible() {
        return true;
    }

    /** {@inheritDoc} */
    @Override
    public int priority() {
        return priority;
    }

    /**
     * Rotates the mob's yaw and look target to face the given movement direction.
     *
     * @param mob      the mob to rotate
     * @param movement the movement vector indicating the desired facing direction
     */
    private void faceMovementDirection(E mob, Vec3 movement) {
        if (movement.horizontalDistanceSqr() < 0.0001D)
            return;

        var yaw = (float) (Math.atan2(movement.z, movement.x) * (180.0D / Math.PI)) - 90.0F;
        mob.setYRot(yaw);
        mob.yBodyRot = yaw;
        mob.yHeadRot = yaw;
        mob.getLookControl()
            .setLookAt(
                mob.getX() + movement.x,
                mob.getEyeY(),
                mob.getZ() + movement.z
            );
    }

    /**
     * Picks a random safe destination within the configured radius of the mob's current position.
     * Makes up to {@value #DESTINATION_ATTEMPTS} attempts before returning {@code null}.
     *
     * @param mob the mob searching for a destination
     * @return a world-center {@link Vec3} of a safe standing position, or {@code null} if none found
     */
    private Vec3 findWanderDestination(E mob) {
        var origin = mob.blockPosition();

        for (var i = 0; i < DESTINATION_ATTEMPTS; i++) {
            var xOffset = (mob.getRandom().nextDouble() * 2.0D - 1.0D) * radius;
            var zOffset = (mob.getRandom().nextDouble() * 2.0D - 1.0D) * radius;

            var candidate = BlockPos.containing(
                origin.getX() + xOffset,
                origin.getY(),
                origin.getZ() + zOffset
            );

            var ground = findSafeGround(mob, candidate);
            if (ground != null) {
                return Vec3.atCenterOf(ground);
            }
        }

        return null;
    }

    /**
     * Searches vertically around the candidate position for a valid standing position.
     *
     * @param mob       the mob that will stand at the position
     * @param candidate the block position to search around
     * @return a safe feet-level {@link BlockPos}, or {@code null} if none found
     */
    private BlockPos findSafeGround(E mob, BlockPos candidate) {
        var level = mob.level();

        for (var yOffset = 3; yOffset >= -4; yOffset--) {
            var feet = candidate.offset(0, yOffset, 0);
            var below = feet.below();
            var head = feet.above();

            if (isSafeStandPosition(level, feet, head, below)) {
                return feet;
            }
        }

        return null;
    }

    /**
     * Returns whether the given position allows a mob to stand safely.
     * Requires clear space at feet and head level, solid ground below, and no danger blocks.
     *
     * @param level the world level
     * @param feet  the feet-level block position
     * @param head  the head-level block position (one above feet)
     * @param below the ground-level block position (one below feet)
     * @return {@code true} if the position is safe to stand on
     */
    private boolean isSafeStandPosition(Level level, BlockPos feet, BlockPos head, BlockPos below) {
        if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty())
            return false;

        if (!level.getBlockState(head).getCollisionShape(level, head).isEmpty())
            return false;

        if (level.getBlockState(below).getCollisionShape(level, below).isEmpty())
            return false;

        return MovementUtils.isSafeBlock(level, feet)
            && MovementUtils.isSafeBlock(level, head);
    }
}
