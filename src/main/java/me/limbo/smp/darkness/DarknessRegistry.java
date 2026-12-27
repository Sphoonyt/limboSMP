package me.limbo.smp.darkness;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class DarknessRegistry {
    /** 7 darknesses: the original six plus Chimera; one slot is left open. */
    public static final int MAX_SLOTS = 8;

    /** Old ids from before the renames; players.yml / souls using them keep working. */
    private static final Map<String, String> ALIASES = Map.of("ignition", "incendiary", "serenity", "vitality");

    private final Map<String, Darkness> darknesses = new LinkedHashMap<>();

    public void register(Darkness d) {
        if (darknesses.size() >= MAX_SLOTS) throw new IllegalStateException("Darkness registry is full (" + MAX_SLOTS + ")");
        if (darknesses.putIfAbsent(d.id(), d) != null) throw new IllegalStateException("Duplicate darkness id: " + d.id());
    }

    public String normalize(String id) {
        if (id == null) return null;
        String l = id.toLowerCase();
        return ALIASES.getOrDefault(l, l);
    }

    public Darkness get(String id) { return id == null ? null : darknesses.get(normalize(id)); }
    public List<Darkness> all() { return new ArrayList<>(darknesses.values()); }
    /** Darknesses that can be rolled / given as rewards. Incendiary and Reflection are switched off (still implemented, /limbo set works). */
    private static final java.util.Set<String> DISABLED_FOR_ROLLS = java.util.Set.of("incendiary", "reflection");

    public List<Darkness> rollable() {
        List<Darkness> out = new ArrayList<>();
        for (Darkness d : darknesses.values()) if (!DISABLED_FOR_ROLLS.contains(d.id())) out.add(d);
        return out;
    }

    public List<String> ids() { return new ArrayList<>(darknesses.keySet()); }
    public int freeSlots() { return MAX_SLOTS - darknesses.size(); }
}
