package mod.azure.behaviortreeapi.core;

import java.util.HashMap;
import java.util.Map;

public final class Cooldowns {

    private final Map<String, Integer> cooldowns = new HashMap<>();

    /**
     * Advances all active cooldowns by one tick, removing any that expire.
     */
    public void tick() {
        cooldowns.entrySet().removeIf(entry -> {
            int next = entry.getValue() - 1;
            entry.setValue(next);
            return next <= 0;
        });
    }

    /**
     * Returns whether the given key has no active cooldown.
     *
     * @param key the cooldown key to check
     * @return {@code true} if the cooldown is not active
     */
    public boolean ready(String key) {
        return !cooldowns.containsKey(key);
    }

    /**
     * Returns whether the given key currently has an active cooldown.
     *
     * @param key the cooldown key to check
     * @return {@code true} if the cooldown is still active
     */
    public boolean isOnCooldown(String key) {
        return !ready(key);
    }

    /**
     * Sets a cooldown for the given key that expires after the specified number of ticks.
     *
     * @param key   the cooldown key
     * @param ticks the number of ticks before the cooldown expires
     */
    public void set(String key, int ticks) {
        cooldowns.put(key, ticks);
    }
}
