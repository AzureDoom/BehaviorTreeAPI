package mod.azure.behaviortreeapi.util;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;

import java.util.function.Predicate;

public final class TargetingUtils {

    private TargetingUtils() {}

    /**
     * Returns a combined predicate that accepts only entities passing all targeting filters:
     * base validity, non-annoying mobs, non-exploding mobs, and line-of-sight/range.
     *
     * @param mob the mob doing the targeting
     * @return a {@link Predicate} that returns {@code true} for fully valid targets
     */
    public static Predicate<LivingEntity> validTarget(Mob mob) {
        return baseValid(mob)
            .and(notAnnoyingMobs())
            .and(notExploding())
            .and(inRangeOrVisible(mob));
    }

    /**
     * Returns a predicate that accepts entities which are alive, not spectators, not the mob
     * itself, not creative/spectator players, and not the same entity type as the mob.
     *
     * @param mob the mob doing the targeting
     * @return a {@link Predicate} for base target validity
     */
    public static Predicate<LivingEntity> baseValid(Mob mob) {
        return e -> e != null &&
            e.isAlive() &&
            e != mob &&
            !e.isSpectator() &&
            !(e instanceof Player p && (p.isCreative() || p.isSpectator())) &&
            e.getType() != mob.getType();
    }

    /**
     * Returns a predicate that excludes bats, water animals, and entities currently in water.
     *
     * @return a {@link Predicate} that rejects nuisance mob types
     */
    public static Predicate<LivingEntity> notAnnoyingMobs() {
        return e -> !(e instanceof Bat) &&
            !(e instanceof WaterAnimal) &&
            !e.isInWater();
    }

    /**
     * Returns a predicate that excludes creepers that are currently ignited or swelling.
     *
     * @return a {@link Predicate} that rejects exploding creepers
     */
    public static Predicate<LivingEntity> notExploding() {
        return e -> !(e instanceof Creeper c && (c.isIgnited() || c.getSwellDir() > 0));
    }

    /**
     * Returns a predicate that accepts entities for which the mob has a direct line of sight.
     *
     * @param mob the mob performing the visibility check
     * @return a {@link Predicate} that accepts visible entities
     */
    public static Predicate<LivingEntity> inRangeOrVisible(Mob mob) {
        return e -> {
            double dist = mob.distanceToSqr(e);
            return mob.hasLineOfSight(e);
        };
    }

    /**
     * Returns whether the target's bounding box intersects the mob's bounding box
     * inflated by the given reach distance.
     *
     * @param mob    the attacking mob
     * @param target the entity to test
     * @param reach  the extra reach distance added to the mob's bounding box
     * @return {@code true} if the target is within melee reach
     */
    public static boolean isInAttackRange(Mob mob, LivingEntity target, double reach) {
        return mob.getBoundingBox()
            .inflate(reach)
            .intersects(target.getBoundingBox());
    }
}
