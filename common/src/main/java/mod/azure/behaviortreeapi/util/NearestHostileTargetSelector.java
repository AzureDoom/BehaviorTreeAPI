package mod.azure.behaviortreeapi.util;

import mod.azure.behaviortreeapi.core.AiKeys;
import mod.azure.behaviortreeapi.core.Blackboard;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.Comparator;

public final class NearestHostileTargetSelector<E extends Mob> implements TargetSelector<E> {

    private final double range;

    /**
     * Creates a selector that searches for targets within the given radius.
     *
     * @param range the search radius in blocks
     */
    public NearestHostileTargetSelector(double range) {
        this.range = range;
    }

    /**
     * {@inheritDoc}
     * Re-uses the current blackboard target if it is still valid; otherwise searches the
     * surrounding area for the nearest entity that passes the {@link TargetingUtils#validTarget}
     * filter within the configured range.
     */
    @Override
    public LivingEntity findTarget(E mob, Blackboard blackboard) {
        var current = blackboard.get(AiKeys.TARGET, LivingEntity.class);

        if (TargetingUtils.validTarget(mob).test(current)) {
            return current;
        }

        return mob.level()
            .getEntitiesOfClass(
                LivingEntity.class,
                mob.getBoundingBox().inflate(range),
                entity -> TargetingUtils.validTarget(mob).test(entity)
            )
            .stream()
            .min(Comparator.comparingDouble(mob::distanceToSqr))
            .orElse(null);
    }
}
