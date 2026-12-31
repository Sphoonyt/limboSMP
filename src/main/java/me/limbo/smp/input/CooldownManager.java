package me.limbo.smp.input;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class CooldownManager {
    private final Map<UUID, Map<String, Long>> expiries = new HashMap<>();

    private final Map<UUID, Map<String, Long>> totals = new HashMap<>();

    /** The full length the running cooldown started with (for the HUD bars). */
    public long total(UUID id, String key) {
        Map<String, Long> m = totals.get(id);
        return m == null ? 0 : m.getOrDefault(key, 0L);
    }

    public long remaining(UUID id, String key) {
        Map<String, Long> m = expiries.get(id);
        if (m == null) return 0;
        Long until = m.get(key);
        if (until == null) return 0;
        long left = until - System.currentTimeMillis();
        if (left <= 0) { m.remove(key); return 0; }
        return left;
    }

    public void set(UUID id, String key, long millis) {
        totals.computeIfAbsent(id, k -> new HashMap<>()).put(key, millis);
        expiries.computeIfAbsent(id, k -> new HashMap<>()).put(key, System.currentTimeMillis() + millis);
    }

    /** Every cooldown the player currently has: key -> milliseconds left. */
    public Map<String, Long> active(UUID id) {
        Map<String, Long> out = new java.util.LinkedHashMap<>();
        Map<String, Long> m = expiries.get(id);
        if (m == null) return out;
        long now = System.currentTimeMillis();
        m.values().removeIf(until -> until <= now);
        for (Map.Entry<String, Long> e : m.entrySet()) out.put(e.getKey(), e.getValue() - now);
        return out;
    }

    /** Removes one cooldown (e.g. Black Flash being brought off cooldown). */
    public void clear(UUID id, String key) {
        Map<String, Long> m = expiries.get(id);
        if (m != null) m.remove(key);
    }

    public void clear(UUID id) { expiries.remove(id); }

    /** Takes `millis` off every cooldown the player has. */
    public void reduceAll(UUID id, long millis) {
        Map<String, Long> m = expiries.get(id);
        if (m == null) return;
        long now = System.currentTimeMillis();
        m.replaceAll((k, until) -> until - millis);
        m.values().removeIf(until -> until <= now);
    }
}
