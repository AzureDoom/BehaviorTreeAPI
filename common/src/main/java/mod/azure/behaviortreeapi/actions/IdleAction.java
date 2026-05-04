package mod.azure.behaviortreeapi.actions;

import mod.azure.behaviortreeapi.core.*;
import mod.azure.behaviortreeapi.util.MovementUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public final class IdleAction<E extends Mob> implements Action<E> {

    private final int minDuration;

    private final int maxDuration;

    private final int priority;

    private int age;

    private int duration;

    /**
     * Creates an idle action with the given timing and priority.
     *
     * @param minDuration the minimum number of ticks to idle
     * @param maxDuration the maximum number of ticks to idle
     * @param priority    the priority of this action
     */
    public IdleAction(int minDuration, int maxDuration, int priority) {
        this.minDuration = minDuration;
        this.maxDuration = maxDuration;
        this.priority = priority;
    }

    /**
     * {@inheritDoc}
     * Resets the age counter and picks a random duration within the configured range.
     */
    @Override
    public void start(E mob, Blackboard blackboard, Cooldowns cooldowns) {
        this.age = 0;
        this.duration = minDuration + mob.getRandom().nextInt(maxDuration - minDuration + 1);
        mob.setAggressive(false);
    }

    /**
     * {@inheritDoc}
     * Interrupts immediately if the mob is dead or a live target exists. Steers away from
     * danger entities while idle, and randomly rotates the mob every second.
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

        var dangerMove = MovementUtils.steerAwayFromDangerEntities(mob, Vec3.ZERO);

        if (dangerMove.lengthSqr() > 0.0001D) {
            var safe = MovementUtils.findSafeMovement(mob, dangerMove, new int[] { 0 });

            if (!safe.equals(Vec3.ZERO)) {
                mob.setDeltaMovement(safe.x, mob.getDeltaMovement().y, safe.z);
                mob.hasImpulse = true;
                return ActionStatus.RUNNING;
            }
        }

        age++;

        if (age % 20 == 0) {
            mob.setYRot((float) (mob.getRandom().nextDouble() * 360.0));
        }

        return age >= duration ? ActionStatus.SUCCESS : ActionStatus.RUNNING;
    }

    /** {@inheritDoc} */
    @Override
    public void stop(E mob, Blackboard blackboard, ActionStatus reason) {}

    /**
     * {@inheritDoc}
     * Always returns {@code true}; idle can be interrupted by a target or higher-priority action.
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
}
