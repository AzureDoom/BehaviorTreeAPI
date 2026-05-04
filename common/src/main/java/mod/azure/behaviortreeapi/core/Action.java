package mod.azure.behaviortreeapi.core;

public interface Action<E> {

    /**
     * Called once when this action is first selected and becomes the active action.
     *
     * @param mob        the entity executing this action
     * @param blackboard shared data storage for the behavior tree
     * @param cooldowns  cooldown tracker for the behavior tree
     */
    void start(E mob, Blackboard blackboard, Cooldowns cooldowns);

    /**
     * Called every tick while this action is active.
     *
     * @param mob        the entity executing this action
     * @param blackboard shared data storage for the behavior tree
     * @param cooldowns  cooldown tracker for the behavior tree
     * @return the current {@link ActionStatus} of this action
     */
    ActionStatus tick(E mob, Blackboard blackboard, Cooldowns cooldowns);

    /**
     * Called when this action ends, either by completing, failing, or being interrupted.
     *
     * @param mob        the entity that was executing this action
     * @param blackboard shared data storage for the behavior tree
     * @param reason     the {@link ActionStatus} describing why the action stopped
     */
    void stop(E mob, Blackboard blackboard, ActionStatus reason);

    /**
     * Returns whether this action can be preempted by a higher-priority action mid-execution.
     *
     * @return {@code true} if this action may be interrupted, {@code false} if it must run to completion
     */
    boolean isInterruptible();

    /**
     * Returns the priority of this action. Higher values preempt lower-priority active actions.
     *
     * @return the integer priority
     */
    int priority();
}
