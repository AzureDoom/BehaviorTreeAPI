package mod.azure.behaviortreeapi.core;

@FunctionalInterface
public interface BehaviorNode<E> {

    /**
     * Evaluates this node and returns the best {@link BehaviorResult} for the current tick.
     *
     * @param mob        the entity being controlled
     * @param blackboard shared data storage for the behavior tree
     * @param cooldowns  cooldown tracker for the behavior tree
     * @return the resulting {@link BehaviorResult}, or {@link BehaviorResult#none()} if no action applies
     */
    BehaviorResult<E> tick(E mob, Blackboard blackboard, Cooldowns cooldowns);
}
