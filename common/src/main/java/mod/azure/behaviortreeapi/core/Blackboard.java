package mod.azure.behaviortreeapi.core;

import java.util.HashMap;
import java.util.Map;

public final class Blackboard {

    private final Map<String, Object> values = new HashMap<>();

    /**
     * Stores a value under the given key, replacing any existing entry.
     *
     * @param key   the lookup key
     * @param value the value to store
     * @param <T>   the type of the value
     */
    public <T> void set(String key, T value) {
        values.put(key, value);
    }

    /**
     * Retrieves the value stored under the given key, cast to the specified type.
     * Returns {@code null} if the key is absent or the stored value is not an instance of {@code type}.
     *
     * @param key  the lookup key
     * @param type the expected class of the stored value
     * @param <T>  the expected type
     * @return the stored value cast to {@code T}, or {@code null} if absent or type mismatch
     */
    @SuppressWarnings("unchecked")
    public <T> T get(String key, Class<T> type) {
        var value = values.get(key);
        return type.isInstance(value) ? (T) value : null;
    }

    /**
     * Returns whether a value is currently stored under the given key.
     *
     * @param key the lookup key
     * @return {@code true} if a value exists for {@code key}
     */
    public boolean has(String key) {
        return values.containsKey(key);
    }

    /**
     * Removes the entry for the given key, if present.
     *
     * @param key the lookup key to remove
     */
    public void remove(String key) {
        values.remove(key);
    }
}
