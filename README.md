# BehaviorTreeAPI

BehaviorTreeAPI is a lightweight behavior-tree style AI helper library for Minecraft modded mobs. It lets you build mob AI as a small decision tree that selects reusable `Action`s each server tick, instead of wiring everything through vanilla goals.

The library is centered around four concepts:

- `MobBrainRuntime` owns the mob's AI state and ticks the tree.
- `BehaviorNode` is your decision tree/root selector.
- `Action` is a reusable behavior such as moving, wandering, idling, or attacking.
- `Blackboard` and `Cooldowns` are shared state objects passed to every action.

## Package layout

Common classes:

| Class                            | Purpose                                                                               |
|----------------------------------|---------------------------------------------------------------------------------------|
| `MobBrainRuntime<E extends Mob>` | Ticks targeting, cooldowns, the current action, and your root tree.                   |
| `BehaviorNode<E>`                | Functional interface for choosing which action should run.                            |
| `BehaviorResult`                 | Returned by a `BehaviorNode`; usually `BehaviorResult.run(action, priority)`.         |
| `Action<E>`                      | Interface for implementing behaviors with `start`, `tick`, and `stop`.                |
| `ActionStatus`                   | `RUNNING`, `SUCCESS`, `FAILURE`, or `INTERRUPTED`.                                    |
| `Blackboard`                     | Shared typed key/value storage for AI state.                                          |
| `Cooldowns`                      | Named cooldown timer storage.                                                         |
| `AiKeys`                         | Built-in blackboard key constants such as `TARGET`, `DESTINATION`, and cooldown keys. |
| `TargetingSystem`                | Periodically selects and stores a target in the blackboard.                           |
| `NearestHostileTargetSelector`   | Built-in target selector for nearby valid hostile targets.                            |

## Basic setup

A typical mob integration has two files:

1. A mob class that owns a `MobBrainRuntime` and ticks it server-side.
2. A tree class that creates actions and chooses which action should run.

## Step 1: Add a brain runtime to your mob

Create a field for `MobBrainRuntime` in your mob class:

```java
public class MyMob extends PathfinderMob {

    private final MobBrainRuntime<MyMob> brainRuntime;

    public MyMob(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);

        this.brainRuntime = new MobBrainRuntime<>(
                this,
                new TargetingSystem<>(
                        new NearestHostileTargetSelector<>(32.0D),
                        10
                ),
                MyMobTree.create()
        );
    }

    @Override
    public void tick() {
        super.tick();

        if (!this.level().isClientSide()) {
            brainRuntime.tick();
        }
    }
}
```

The `TargetingSystem` runs before the tree each tick. In this example it searches for a target every 10 ticks using `NearestHostileTargetSelector`, then stores the selected target in the blackboard under `AiKeys.TARGET`.


## Custom target selectors

`NearestHostileTargetSelector` is the default target selector. It looks for the nearest `LivingEntity` inside the configured range and stores the result in the blackboard as `AiKeys.TARGET` through `TargetingSystem`.

```java
new TargetingSystem<>(
    new NearestHostileTargetSelector<>(32.0D),
    10
)
```

The built-in selector is intentionally simple. It keeps the current target if it is still valid, otherwise it searches nearby living entities and picks the closest one.

Use a custom selector when your mob should only attack specific entity types, ignore allies, prefer players, target by tags, target by faction, or apply custom mod-specific rules.

### Step 1: Implement `TargetSelector`

Create a class that implements `TargetSelector<E>`. The selector receives the mob and the shared `Blackboard`, then returns the target to store in `AiKeys.TARGET`.

```java
package com.example.examplemod.ai;

import mod.azure.behaviortreeapi.core.AiKeys;
import mod.azure.behaviortreeapi.core.Blackboard;
import mod.azure.behaviortreeapi.util.TargetSelector;
import mod.azure.behaviortreeapi.util.TargetingUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.Comparator;
import java.util.function.Predicate;

public final class MyNearestTargetSelector<E extends Mob> implements TargetSelector<E> {

    private final double range;

    public MyNearestTargetSelector(double range) {
        this.range = range;
    }

    @Override
    public LivingEntity findTarget(E mob, Blackboard blackboard) {
        var current = blackboard.get(AiKeys.TARGET, LivingEntity.class);

        if (isValidTarget(mob).test(current)) {
            return current;
        }

        return mob.level()
            .getEntitiesOfClass(
                LivingEntity.class,
                mob.getBoundingBox().inflate(range),
                entity -> isValidTarget(mob).test(entity)
            )
            .stream()
            .min(Comparator.comparingDouble(mob::distanceToSqr))
            .orElse(null);
    }

    private Predicate<LivingEntity> isValidTarget(E mob) {
        return TargetingUtils.baseValid(mob)
            .and(TargetingUtils.notExploding())
            .and(TargetingUtils.inRangeOrVisible(mob))
            .and(entity -> entity instanceof Player);
    }
}
```

This example only targets survival/adventure players. It still reuses the library's shared target checks so the mob does not target itself, dead entities, spectators, creative players, or entities of its own type.

### Step 2: Use your selector in the mob runtime

Swap the built-in selector for your custom selector when creating `MobBrainRuntime`.

```java
this.brainRuntime = new MobBrainRuntime<>(
    this,
    new TargetingSystem<>(
        new MyNearestTargetSelector<MyMob>(48.0D),
        10
    ),
    MyMobTree.create()
);
```

The second argument to `TargetingSystem` is the retarget interval in ticks. Lower values update targets more often. Higher values are cheaper but slower to react.

### Common custom targeting patterns

Target only specific entity classes:

```java
.and(entity -> entity instanceof Player || entity instanceof AbstractVillager)
```

Ignore your own mod's allied mobs:

```java
.and(entity -> !(entity instanceof MyFactionMob))
```

Target anything with a custom entity type tag:

```java
.and(entity -> entity.getType().is(MyTags.MY_MOB_TARGETS))
```

Prefer players, but allow fallback targets:

```java
return mob.level()
    .getEntitiesOfClass(
        LivingEntity.class,
        mob.getBoundingBox().inflate(range),
        entity -> isValidTarget(mob).test(entity)
    )
    .stream()
    .min(
        Comparator
            .comparing((LivingEntity entity) -> !(entity instanceof Player))
            .thenComparingDouble(mob::distanceToSqr)
    )
    .orElse(null);
```

### When to reuse `TargetingUtils`

Use `TargetingUtils.baseValid(mob)` as the starting point for most selectors. It handles common safety checks such as null targets, dead entities, self-targeting, spectators, creative players, and same-entity-type targeting.

Then add or remove extra filters depending on your mob:

```java
private Predicate<LivingEntity> isValidTarget(MyMob mob) {
    return TargetingUtils.baseValid(mob)
        .and(TargetingUtils.notAnnoyingMobs())
        .and(TargetingUtils.notExploding())
        .and(TargetingUtils.inRangeOrVisible(mob))
        .and(entity -> entity.getType().is(MyTags.MY_MOB_TARGETS));
}
```

If your mob should attack bats, water animals, or underwater targets, do not include `TargetingUtils.notAnnoyingMobs()`.

If your mob should attack ignited creepers or explosive mobs, do not include `TargetingUtils.notExploding()`.

### Clearing or keeping the current target

A good selector should usually check the current blackboard target first:

```java
var current = blackboard.get(AiKeys.TARGET, LivingEntity.class);

if (isValidTarget(mob).test(current)) {
    return current;
}
```

This prevents the mob from rapidly swapping targets every retarget tick. If your mob should constantly choose the closest valid target, skip this current-target check and always search nearby entities.

## Step 2: Create the behavior tree

A behavior tree is just a `BehaviorNode<E>` that returns the action you want to run right now.

```java
public final class MyMobTree {

    private static final String MELEE_COOLDOWN = "my_mob:melee_cooldown";

    public static BehaviorNode<MyMob> create() {
        var melee = new TimedAttackAction<MyMob>(
                MELEE_COOLDOWN,
                30,                  // cooldown ticks after the attack
                20,                  // total animation/action length
                8,                   // tick where damage happens
                100,                 // priority
                MyMob::triggerAttackAnimation
        );

        var chase = new MoveToTargetAction<MyMob>(
                2.0D,                // stop distance
                0.18D,               // movement speed
                50                   // priority
        );

        var wander = new WanderAction<MyMob>(
                0.10D,               // speed
                10,                  // priority
                12.0D,               // wander radius
                80,                  // min duration
                180                  // max duration
        );

        var idle = new IdleAction<MyMob>(40, 120, 1);

        return (mob, blackboard, cooldowns) -> {
            var target = blackboard.get(AiKeys.TARGET, LivingEntity.class);
            var hasTarget = target != null && target.isAlive();

            if (hasTarget && cooldowns.ready(MELEE_COOLDOWN) && mob.distanceToSqr(target) <= 4.0D) {
                return BehaviorResult.run(melee, 100);
            }

            if (hasTarget) {
                return BehaviorResult.run(chase, 50);
            }

            if (mob.getRandom().nextInt(5) == 0) {
                return BehaviorResult.run(idle, 1);
            }

            return BehaviorResult.run(wander, 10);
        };
    }
}
```

This tree behaves like a priority selector:

1. If a target is close and the melee cooldown is ready, attack.
2. If a target exists, chase it.
3. Sometimes idle.
4. Otherwise wander.

## How action switching works

`MobBrainRuntime` keeps track of the current action.

Each tick it:

1. Ticks cooldowns.
2. Updates targeting.
3. Ticks the current action if one exists.
4. Stops the current action if it returns `SUCCESS`, `FAILURE`, or `INTERRUPTED`.
5. Ticks your root `BehaviorNode`.
6. Starts the returned action if there is no current action, or if the new action has a higher priority than the current one.

Priority is important. Higher priority actions can interrupt lower priority actions. For example, an attack with priority `100` can interrupt wandering with priority `10`.

Non-interruptible actions block replacement while they are still `RUNNING`. This is useful for attacks and animations that should finish once started.

## Built-in actions

### `IdleAction<E extends Mob>`

Makes the mob idle for a random duration.

```java
new IdleAction<MyMob>(40, 120, 1);
```

Parameters:

| Parameter     | Meaning                     |
|---------------|-----------------------------|
| `minDuration` | Minimum idle time in ticks. |
| `maxDuration` | Maximum idle time in ticks. |
| `priority`    | Action priority.            |

### `WanderAction<E extends Mob>`

Picks a nearby safe destination and moves toward it.

```java
new WanderAction<MyMob>(0.10D, 10, 12.0D, 80, 180);
```

Parameters:

| Parameter     | Meaning                                |
|---------------|----------------------------------------|
| `speed`       | Horizontal movement speed.             |
| `priority`    | Action priority.                       |
| `radius`      | Search radius for wander destinations. |
| `minDuration` | Minimum action duration.               |
| `maxDuration` | Maximum action duration.               |

### `MoveToTargetAction<E extends Mob>`

Moves toward the entity stored in `AiKeys.TARGET`.

```java
new MoveToTargetAction<MyMob>(2.0D, 0.18D, 50);
```

Parameters:

| Parameter      | Meaning                                        |
|----------------|------------------------------------------------|
| `stopDistance` | Distance from the target where movement stops. |
| `speed`        | Horizontal movement speed.                     |
| `priority`     | Action priority.                               |

This action uses pathing helpers, safe movement steering, danger avoidance, simple stuck handling, and target-facing logic.

### `MoveToDestinationAction<E extends Mob>`

Moves toward a block destination stored in `AiKeys.DESTINATION`.

```java
blackboard.set(AiKeys.DESTINATION, someBlockPos);

new MoveToDestinationAction<MyMob>(
        1.5D,   // stop distance
        0.16D,  // speed
        40,     // priority
        2.0D,   // max leap height
        0.5D,   // min leap height
        0.6D,   // leap vertical power
        0.8D    // leap horizontal power
        );
```

Use this when the mob is moving to a specific `BlockPos` rather than an entity target.

### `TimedAttackAction<E extends Mob>`

Runs a timed attack animation and applies vanilla mob attack damage on a specific tick.

```java
new TimedAttackAction<MyMob>(
        "my_mob:attack_cooldown",
        30,
        20,
        8,
        100,
MyMob::triggerAttackAnimation
);
```

Parameters:

| Parameter          | Meaning                                        |
|--------------------|------------------------------------------------|
| `cooldownKey`      | Cooldown name to set when the attack finishes. |
| `cooldownTicks`    | Cooldown duration in ticks.                    |
| `totalTicks`       | Total action duration.                         |
| `damageTick`       | Tick where the hit should be applied.          |
| `priority`         | Action priority.                               |
| `animationTrigger` | Optional callback for starting an animation.   |

### `MeleeCloseRangeAction<E extends Mob>`

A close-range timed melee action with a damage multiplier and trigger distance.

```java
new MeleeCloseRangeAction<MyMob>(
        "my_mob:slash_cooldown",
        40,
        18,
        7,
        2.5D,
        1.25F,
        100,
MyMob::triggerSlashAnimation
);
```

### `CornerFightAction<E extends Mob>`

A non-interruptible cornered/defensive attack action.

```java
new CornerFightAction<MyMob>(
AiKeys.CORNERED_ATTACK_COOLDOWN,
        60,
        24,
        10,
        90,
MyMob::triggerCorneredAnimation
);
```

## Blackboard usage

Use the `Blackboard` for shared AI state between targeting, the tree, and actions.

```java
blackboard.set(AiKeys.DESTINATION, destinationPos);

var destination = blackboard.get(AiKeys.DESTINATION, BlockPos.class);

blackboard.remove(AiKeys.DESTINATION);
```

Built-in keys include:

| Key                               | Typical value                     |
|-----------------------------------|-----------------------------------|
| `AiKeys.TARGET`                   | `LivingEntity`                    |
| `AiKeys.LAST_KNOWN_TARGET_POS`    | `BlockPos`                        |
| `AiKeys.DESTINATION`              | `BlockPos`                        |
| `AiKeys.LEAP_COOLDOWN`            | Custom cooldown/state use         |

You can also define your own keys:

```java
public static final String BURROW_COOLDOWN = "my_mob:burrow_cooldown";
public static final String HOME_POS = "my_mob:home_pos";
```

Use namespaced strings to avoid collisions with other actions or libraries.

## Cooldown usage

Cooldowns are named timers that automatically tick down through `MobBrainRuntime`.

```java
if (cooldowns.ready(MELEE_COOLDOWN)) {
        return BehaviorResult.run(melee, 100);
}
```

Inside an action, set a cooldown when the action completes:

```java
cooldowns.set(MELEE_COOLDOWN, 40);
return ActionStatus.SUCCESS;
```

Useful methods:

```java
cooldowns.ready(key);        // true when no cooldown is active
cooldowns.isOnCooldown(key); // true while active
cooldowns.set(key, ticks);   // starts or resets a cooldown
```

## Creating a custom action

Implement `Action<E>` when built-in actions are not enough.

```java
public final class RoarAction<E extends Mob> implements Action<E> {

    private final String cooldownKey;
    private final int cooldownTicks;
    private final int totalTicks;
    private final int priority;
    private int age;

    public RoarAction(String cooldownKey, int cooldownTicks, int totalTicks, int priority) {
        this.cooldownKey = cooldownKey;
        this.cooldownTicks = cooldownTicks;
        this.totalTicks = totalTicks;
        this.priority = priority;
    }

    @Override
    public void start(E mob, Blackboard blackboard, Cooldowns cooldowns) {
        this.age = 0;
        mob.setAggressive(true);
        mob.setDeltaMovement(0.0D, mob.getDeltaMovement().y, 0.0D);
        // Trigger animation or sound here.
    }

    @Override
    public ActionStatus tick(E mob, Blackboard blackboard, Cooldowns cooldowns) {
        if (mob.getHealth() <= 0) {
            return ActionStatus.INTERRUPTED;
        }

        age++;
        mob.setDeltaMovement(0.0D, mob.getDeltaMovement().y, 0.0D);

        if (age >= totalTicks) {
            cooldowns.set(cooldownKey, cooldownTicks);
            return ActionStatus.SUCCESS;
        }

        return ActionStatus.RUNNING;
    }

    @Override
    public void stop(E mob, Blackboard blackboard, ActionStatus reason) {
        mob.setAggressive(false);
    }

    @Override
    public boolean isInterruptible() {
        return false;
    }

    @Override
    public int priority() {
        return priority;
    }
}
```

Action status guidelines:

| Status        | Meaning                                                     |
|---------------|-------------------------------------------------------------|
| `RUNNING`     | Keep this action active.                                    |
| `SUCCESS`     | Action finished normally.                                   |
| `FAILURE`     | Action cannot continue or its condition is no longer valid. |
| `INTERRUPTED` | Action was cancelled or should immediately yield.           |

## Danger avoidance tags

The library exposes common tags for danger-aware movement:

```java
CommonMod.DANGER_BLOCKS
CommonMod.DANGER_FLUIDS
CommonMod.DANGER_ENTITIES
```

These are namespaced under the library mod id:

```text
behaviortreeapi:danger_blocks
behaviortreeapi:danger_fluids
behaviortreeapi:danger_entities
```

Add blocks, fluids, or entity types to these tags from data packs or your mod data to make movement helpers avoid them where supported.

Example entity tag file:

```json
{
  "replace": false,
  "values": [
    "minecraft:creeper",
    "yourmod:explosive_mob"
  ]
}
```

## Recommended patterns

### Keep tree classes separate

Use one `SomeMobTree` class per mob type. This keeps the entity class readable and makes the AI easier to tune.

### Create action instances once

Create actions inside `create()` before returning the lambda. Do not instantiate new actions every tick inside the lambda unless the action is truly one-off.

Good:

```java
var wander = new WanderAction<MyMob>(0.10D, 10, 12.0D, 80, 180);

return (mob, blackboard, cooldowns) -> BehaviorResult.run(wander, 10);
```

Avoid:

```java
return (mob, blackboard, cooldowns) ->
        BehaviorResult.run(new WanderAction<MyMob>(0.10D, 10, 12.0D, 80, 180), 10);
```

### Use priorities consistently

A simple priority scale works well:

| Priority range | Use for                                                    |
|----------------|------------------------------------------------------------|
| `1-10`         | Idle, wander, ambient behavior.                            |
| `30-60`        | Movement, seeking, carrying, pathing.                      |
| `70-100`       | Combat, fleeing, emergency behavior.                       |
| `100+`         | Critical reactions that should override almost everything. |

### Use non-interruptible actions for animations

If an action represents an attack animation, leap, roar, or other committed move, return `false` from `isInterruptible()` so the runtime lets it finish while it is `RUNNING`.

### Store reusable state in the blackboard

Use the blackboard for state that multiple actions need to read, such as a destination, a home position, a target, or a custom mode.

### Keep client-only animation code separate

Tick `MobBrainRuntime` on the server. Use your existing animation system on the client to read movement/entity state and play the correct animation.

## Full minimal example

```java
public class MyMob extends PathfinderMob {

    private final MobBrainRuntime<MyMob> brainRuntime;

    public MyMob(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.brainRuntime = new MobBrainRuntime<>(
                this,
                new TargetingSystem<>(new NearestHostileTargetSelector<>(32.0D), 10),
                MyMobTree.create()
        );
    }

    @Override
    public void tick() {
        super.tick();

        if (!this.level().isClientSide()) {
            brainRuntime.tick();
        }
    }

    public void triggerAttackAnimation() {
        // Hook into your animation system here.
    }
}
```

```java
public final class MyMobTree {

    private static final String ATTACK_COOLDOWN = "my_mob:attack_cooldown";

    public static BehaviorNode<MyMob> create() {
        var attack = new TimedAttackAction<MyMob>(ATTACK_COOLDOWN, 30, 20, 8, 100, MyMob::triggerAttackAnimation);
        var chase = new MoveToTargetAction<MyMob>(2.0D, 0.18D, 50);
        var wander = new WanderAction<MyMob>(0.10D, 10, 12.0D, 80, 180);

        return (mob, blackboard, cooldowns) -> {
            var target = blackboard.get(AiKeys.TARGET, LivingEntity.class);

            if (target != null && target.isAlive()) {
                if (cooldowns.ready(ATTACK_COOLDOWN) && mob.distanceToSqr(target) <= 4.0D) {
                    return BehaviorResult.run(attack, 100);
                }

                return BehaviorResult.run(chase, 50);
            }

            return BehaviorResult.run(wander, 10);
        };
    }
}
```

## Troubleshooting

### My mob does nothing

Check that `brainRuntime.tick()` is called from the mob's server-side tick.

```java
if (!this.level().isClientSide()) {
        brainRuntime.tick();
}
```

Also verify that your tree always returns a fallback action such as `WanderAction` or `IdleAction`.

### My mob never attacks

Make sure:

- `AiKeys.TARGET` contains a living target.
- Your target selector range is large enough.
- The attack cooldown key is ready.
- The distance check matches your mob's hitbox and intended reach.
- The attack action's `damageTick` is less than or equal to `totalTicks`.

### My action keeps getting interrupted

Increase its priority or make it non-interruptible:

```java
@Override
public boolean isInterruptible() {
    return false;
}
```

### My action never ends

Return `SUCCESS`, `FAILURE`, or `INTERRUPTED` when the action is done. Only return `RUNNING` while it should stay active.