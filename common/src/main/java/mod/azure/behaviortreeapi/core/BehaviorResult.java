package mod.azure.behaviortreeapi.core;

public record BehaviorResult<E>(
    Action<E> action,
    int priority,
    boolean success
) {

    /**
     * Returns a result indicating that no action was selected this tick.
     *
     * @param <E> the mob type
     * @return a {@link BehaviorResult} with no action and {@code success} set to {@code false}
     */
    public static <E> BehaviorResult<E> none() {
        return new BehaviorResult<>(null, 0, false);
    }

    /**
     * Returns a result indicating that the given action should be executed.
     *
     * @param <E>      the mob type
     * @param action   the action to run
     * @param priority the priority of the action
     * @return a {@link BehaviorResult} with the given action and {@code success} set to {@code true}
     */
    public static <E> BehaviorResult<E> run(Action<E> action, int priority) {
        return new BehaviorResult<>(action, priority, true);
    }
}
