package mod.azure.behaviortreeapi.actions;

import mod.azure.behaviortreeapi.core.*;
import mod.azure.behaviortreeapi.util.MovementUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

public final class TimedAttackAction<E extends Mob> implements Action<E> {

    private static final double HIT_INFLATE = 2.5D;

    private static final int LUNGE_FORWARD_START_TICK = 4;

    private static final int LUNGE_FORWARD_END_TICK = 8;

    private static final int LUNGE_BACK_START_TICK = 9;

    private static final int LUNGE_BACK_END_TICK = 13;

    private static final double LUNGE_FORWARD_SPEED = 0.22D;

    private static final double LUNGE_BACK_SPEED = 0.16D;

    private final String cooldownKey;

    private final int cooldownTicks;

    private final int totalTicks;

    private final int damageTick;

    private final int priority;

    private final Consumer<E> animationTrigger;

    private int age;

    /**
     * Creates a timed attack action with a forward-lunge and backward-retreat movement pattern.
     *
     * @param cooldownKey      the {@link Cooldowns} key set after the attack completes
     * @param cooldownTicks    the number of ticks to wait before this attack can trigger again
     * @param totalTicks       the total duration of the attack animation in ticks
     * @param damageTick       the tick within the animation on which damage is applied
     * @param priority         the priority of this action
     * @param animationTrigger an optional callback invoked on {@link #start} to play the attack animation
     */
    public TimedAttackAction(
        String cooldownKey,
        int cooldownTicks,
        int totalTicks,
        int damageTick,
        int priority,
        @Nullable Consumer<E> animationTrigger
    ) {
        this.cooldownKey = cooldownKey;
        this.cooldownTicks = cooldownTicks;
        this.totalTicks = totalTicks;
        this.damageTick = damageTick;
        this.priority = priority;
        this.animationTrigger = animationTrigger;
    }

    /**
     * {@inheritDoc}
     * Resets the age counter, sets the impulse flag, and optionally fires the animation trigger.
     */
    @Override
    public void start(E mob, Blackboard blackboard, Cooldowns cooldowns) {
        this.age = 0;
        mob.hasImpulse = true;
        if (animationTrigger != null)
            animationTrigger.accept(mob);
    }

    /**
     * {@inheritDoc}
     * Applies danger-entity avoidance or lunge movement each tick. At {@code damageTick},
     * deals standard attack damage if the target is within bounding-box range. Sets the
     * cooldown and returns {@link ActionStatus#SUCCESS} when the animation completes.
     */
    @Override
    public ActionStatus tick(E mob, Blackboard blackboard, Cooldowns cooldowns) {
        age++;

        if (mob.getHealth() <= 0) {
            mob.setAggressive(false);
            return ActionStatus.INTERRUPTED;
        }

        var target = blackboard.get(AiKeys.TARGET, LivingEntity.class);
        if (target == null || !target.isAlive()) {
            return ActionStatus.FAILURE;
        }

        mob.getLookControl().setLookAt(target, 30.0F, 30.0F);

        var dangerMove = MovementUtils.steerAwayFromDangerEntities(mob, Vec3.ZERO);

        if (dangerMove.lengthSqr() > 0.0001D) {
            var safe = MovementUtils.findSafeMovement(mob, dangerMove, new int[] { 0 });

            if (!safe.equals(Vec3.ZERO)) {
                mob.setDeltaMovement(safe.x, mob.getDeltaMovement().y, safe.z);
            } else {
                mob.setDeltaMovement(dangerMove.x, mob.getDeltaMovement().y, dangerMove.z);
            }
        } else {
            var lungeMove = getLungeMovement(mob, target);
            mob.setDeltaMovement(lungeMove.x, mob.getDeltaMovement().y, lungeMove.z);
        }
        mob.hasImpulse = true;

        if (age == damageTick) {
            if (mob.getBoundingBox().inflate(HIT_INFLATE).intersects(target.getBoundingBox())) {
                mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
                mob.doHurtTarget(target);

                if (!target.isAlive()) {
                    blackboard.set(AiKeys.TARGET, null);
                    mob.setTarget(null);
                    mob.setAggressive(false);
                    cooldowns.set(cooldownKey, cooldownTicks);
                    return ActionStatus.SUCCESS;
                }
            }
        }

        if (age >= totalTicks) {
            cooldowns.set(cooldownKey, cooldownTicks);
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            return ActionStatus.SUCCESS;
        }

        return ActionStatus.RUNNING;
    }

    /**
     * Calculates the lunge movement vector for the current tick. The mob lunges forward
     * during ticks {@value #LUNGE_FORWARD_START_TICK}–{@value #LUNGE_FORWARD_END_TICK}
     * and retreats during ticks {@value #LUNGE_BACK_START_TICK}–{@value #LUNGE_BACK_END_TICK}.
     *
     * @param mob    the attacking mob
     * @param target the attack target
     * @return the horizontal movement {@link Vec3} for this tick, or {@link Vec3#ZERO} outside lunge windows
     */
    private Vec3 getLungeMovement(E mob, LivingEntity target) {
        var direction = target.position().subtract(mob.position());
        direction = new Vec3(direction.x, 0.0D, direction.z);

        if (direction.lengthSqr() < 0.0001D) {
            return Vec3.ZERO;
        }

        direction = direction.normalize();

        if (age >= LUNGE_FORWARD_START_TICK && age <= LUNGE_FORWARD_END_TICK) {
            return direction.scale(LUNGE_FORWARD_SPEED);
        }

        if (age >= LUNGE_BACK_START_TICK && age <= LUNGE_BACK_END_TICK) {
            return direction.scale(-LUNGE_BACK_SPEED);
        }

        return Vec3.ZERO;
    }

    /** {@inheritDoc} */
    @Override
    public void stop(E mob, Blackboard blackboard, ActionStatus reason) {}

    /**
     * {@inheritDoc}
     * Always returns {@code false}; the attack animation must complete before being preempted.
     */
    @Override
    public boolean isInterruptible() {
        return false;
    }

    /** {@inheritDoc} */
    @Override
    public int priority() {
        return priority;
    }
}
