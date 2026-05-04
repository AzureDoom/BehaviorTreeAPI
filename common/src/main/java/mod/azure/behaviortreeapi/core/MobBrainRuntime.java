package mod.azure.behaviortreeapi.core;

import mod.azure.behaviortreeapi.util.TargetingSystem;
import net.minecraft.world.entity.Mob;

public final class MobBrainRuntime<E extends Mob> {

    private final E mob;

    private final Blackboard blackboard = new Blackboard();

    private final Cooldowns cooldowns = new Cooldowns();

    private final TargetingSystem<E> targetingSystem;

    private final BehaviorNode<E> root;

    private Action<E> currentAction;

    /**
     * Creates a new runtime for the given mob.
     *
     * @param mob             the mob this runtime controls
     * @param targetingSystem the system responsible for selecting and updating the mob's target
     * @param root            the root node of the behavior tree
     */
    public MobBrainRuntime(E mob, TargetingSystem<E> targetingSystem, BehaviorNode<E> root) {
        this.mob = mob;
        this.targetingSystem = targetingSystem;
        this.root = root;
    }

    /**
     * Advances the brain by one tick: decrements cooldowns, updates the target, and evaluates
     * the behavior tree. Switches to a higher-priority action if one becomes available, and
     * stops the current action if it completes or the current action is interruptible.
     */
    public void tick() {
        cooldowns.tick();
        targetingSystem.tick(mob, blackboard);

        if (currentAction != null) {
            var status = currentAction.tick(mob, blackboard, cooldowns);

            if (status == ActionStatus.RUNNING && !currentAction.isInterruptible()) {
                return;
            }

            if (status != ActionStatus.RUNNING) {
                currentAction.stop(mob, blackboard, status);
                currentAction = null;
            }
        }

        var result = root.tick(mob, blackboard, cooldowns);

        if (result.action() != null) {
            var shouldSwitch = currentAction == null
                || result.priority() > currentAction.priority();

            if (shouldSwitch) {
                if (currentAction != null) {
                    currentAction.stop(mob, blackboard, ActionStatus.INTERRUPTED);
                }
                currentAction = result.action();
                currentAction.start(mob, blackboard, cooldowns);
            }
        }
    }

    /**
     * Returns the shared blackboard used by this runtime's behavior tree.
     *
     * @return the {@link Blackboard}
     */
    public Blackboard getBlackboard() {
        return blackboard;
    }

    /**
     * Returns the cooldown tracker used by this runtime's behavior tree.
     *
     * @return the {@link Cooldowns}
     */
    public Cooldowns getCooldowns() {
        return cooldowns;
    }

    /**
     * Returns the action currently being executed, or {@code null} if no action is active.
     *
     * @return the active {@link Action}, or {@code null}
     */
    public Action<E> getCurrentAction() {
        return currentAction;
    }
}
