package mod.azure.behaviortreeapi.util;

import mod.azure.behaviortreeapi.core.Blackboard;
import net.minecraft.world.entity.LivingEntity;

@FunctionalInterface
public interface TargetSelector<E> {

    /**
     * Searches for and returns the most appropriate target for the given mob.
     *
     * @param mob        the mob that needs a target
     * @param blackboard shared data storage that may contain the current target or other context
     * @return the selected {@link LivingEntity} target, or {@code null} if no valid target exists
     */
    LivingEntity findTarget(E mob, Blackboard blackboard);
}
