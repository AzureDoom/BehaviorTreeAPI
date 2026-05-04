package mod.azure.behaviortreeapi.util;

import mod.azure.behaviortreeapi.core.AiKeys;
import mod.azure.behaviortreeapi.core.Blackboard;
import net.minecraft.world.entity.LivingEntity;

public final class TargetingSystem<E> {

    private final TargetSelector<E> selector;

    private final int retargetInterval;

    private int age;

    /**
     * Creates a targeting system that queries the given selector on a fixed interval.
     *
     * @param selector          the strategy used to find a target
     * @param retargetInterval  the number of ticks between full retarget queries
     */
    public TargetingSystem(TargetSelector<E> selector, int retargetInterval) {
        this.selector = selector;
        this.retargetInterval = retargetInterval;
    }

    /**
     * Advances the targeting system by one tick. Updates the last-known target position
     * whenever the current target is alive, then re-evaluates the target on every
     * {@code retargetInterval} tick or when the current target is gone.
     *
     * @param mob        the mob whose target is being managed
     * @param blackboard the shared data store where the target and last-known position are written
     */
    public void tick(E mob, Blackboard blackboard) {
        age++;

        var current = blackboard.get(AiKeys.TARGET, LivingEntity.class);

        if (current != null && current.isAlive()) {
            blackboard.set(AiKeys.LAST_KNOWN_TARGET_POS, current.blockPosition());
        }

        if (age % retargetInterval != 0 && current != null && current.isAlive()) {
            return;
        }

        var target = selector.findTarget(mob, blackboard);

        if (target != null) {
            blackboard.set(AiKeys.TARGET, target);
        } else {
            blackboard.remove(AiKeys.TARGET);
        }
    }
}
