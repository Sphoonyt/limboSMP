package me.limbo.smp.data;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.Darkness;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** players.yml: darkness assignment, spirit (lives), the 48h darkness lock, rerolls and unclaimed null totems (epoch millis, real-time, survives restarts). */
public final class PlayerDataManager {
    private static final class Entry {
        String darkness;
        int spirit = 5;
        long lockLeft;    // millis of darkness lock still to serve
        long lockStamp;   // when lockLeft was last brought up to date
        int rerolls;
        int totemClaims;
    }

    private final LimboPlugin plugin;
    private final File file;
    private final Map<UUID, Entry> entries = new HashMap<>();
    private boolean dirty;

    public PlayerDataManager(LimboPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "players.yml");
    }

    public void load() {
        entries.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = y.getConfigurationSection("players");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                Entry e = new Entry();
                e.darkness = plugin.registry().normalize(sec.getString(key + ".darkness")); // legacy ids -> renamed ids
                e.spirit = Math.max(1, Math.min(8, sec.getInt(key + ".spirit", 5)));
                e.lockLeft = sec.getLong(key + ".lock-left", 0L);
                e.lockStamp = sec.getLong(key + ".lock-stamp", System.currentTimeMillis());
                e.rerolls = sec.getInt(key + ".rerolls", 0);
                e.totemClaims = sec.getInt(key + ".totem-claims", 0);
                entries.put(id, e);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Bad UUID in players.yml: " + key);
            }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Entry> me : entries.entrySet()) {
            String base = "players." + me.getKey();
            y.set(base + ".darkness", me.getValue().darkness);
            y.set(base + ".spirit", me.getValue().spirit);
            if (me.getValue().lockLeft > 0) { y.set(base + ".lock-left", me.getValue().lockLeft); y.set(base + ".lock-stamp", me.getValue().lockStamp); }
            if (me.getValue().rerolls > 0) y.set(base + ".rerolls", me.getValue().rerolls);
            if (me.getValue().totemClaims > 0) y.set(base + ".totem-claims", me.getValue().totemClaims);
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save players.yml: " + ex.getMessage());
        }
    }

    public void saveIfDirty() { if (dirty) save(); }

    private Entry entry(UUID id) {
        return entries.computeIfAbsent(id, k -> new Entry());
    }

    // ---- darkness ----

    public String getDarknessId(UUID id) {
        Entry e = entries.get(id);
        return e == null ? null : e.darkness;
    }

    public Darkness getDarkness(Player p) { return getDarkness(p.getUniqueId()); }

    public Darkness getDarkness(UUID id) {
        return plugin.registry().get(getDarknessId(id));
    }

    public void setDarkness(UUID id, String darknessId) {
        entry(id).darkness = darknessId;
        dirty = true;
    }

    /** Completely random pick among registered darknesses. Returns null if none registered. */
    public Darkness assignRandom(UUID id) {
        List<Darkness> all = new java.util.ArrayList<>(plugin.registry().rollable());
        Darkness current = getDarkness(id);
        if (current != null && all.size() > 1) all.remove(current); // a reroll never lands on what you already have
        if (all.isEmpty()) return null;
        Darkness d = all.get(ThreadLocalRandom.current().nextInt(all.size()));
        setDarkness(id, d.id());
        return d;
    }

    /** @return true if a new darkness was assigned. */
    public boolean assignIfMissing(Player p) {
        if (getDarknessId(p.getUniqueId()) != null) return false;
        return assignRandom(p.getUniqueId()) != null;
    }

    // ---- spirit (lives) ----

    public static final int SPIRIT_MIN = 1, SPIRIT_MAX = 8, SPIRIT_START = 5;

    public int getSpirit(UUID id) {
        Entry e = entries.get(id);
        return e == null ? SPIRIT_START : e.spirit;
    }

    /** Sets spirit (clamped 1..8). The darkness lock is brought up to date first, since its speed depends on spirit. */
    public void setSpirit(UUID id, int spirit) {
        Entry e = entry(id);
        settleLock(e);
        e.spirit = Math.max(SPIRIT_MIN, Math.min(SPIRIT_MAX, spirit));
        dirty = true;
    }

    // ---- darkness lock (spirit 1, killed by a player: no darkness for 48h; runs 10x faster at spirit 2+) ----

    private static final long LOCK_SPEEDUP = 10L;

    private void settleLock(Entry e) {
        long now = System.currentTimeMillis();
        if (e.lockLeft > 0) {
            long rate = e.spirit >= 2 ? LOCK_SPEEDUP : 1L;
            e.lockLeft = Math.max(0L, e.lockLeft - Math.max(0L, now - e.lockStamp) * rate);
        }
        e.lockStamp = now;
    }

    /** Real-world time (at the current speed) until the darkness is back; 0 = not locked. */
    public long lockRemaining(UUID id) {
        Entry e = entries.get(id);
        if (e == null || e.lockLeft <= 0) return 0L;
        settleLock(e);
        return e.lockLeft;
    }

    public boolean isLocked(UUID id) { return lockRemaining(id) > 0; }

    /** How long the lock will really take from now, given the player's current spirit. */
    public long lockRealTimeRemaining(UUID id) {
        long left = lockRemaining(id);
        return getSpirit(id) >= 2 ? left / LOCK_SPEEDUP : left;
    }

    public void lock(UUID id, long durationMillis) {
        Entry e = entry(id);
        e.lockLeft = durationMillis;
        e.lockStamp = System.currentTimeMillis();
        dirty = true;
    }

    public void clearLock(UUID id) {
        Entry e = entries.get(id);
        if (e != null && e.lockLeft != 0) {
            e.lockLeft = 0;
            dirty = true;
        }
    }

    // ---- rerolls + unclaimed null totems (rewards) ----

    public int getRerolls(UUID id) {
        Entry e = entries.get(id);
        return e == null ? 0 : e.rerolls;
    }

    public void addRerolls(UUID id, int amount) {
        Entry e = entry(id);
        e.rerolls = Math.max(0, e.rerolls + amount);
        dirty = true;
    }

    /** @return true if the player had a reroll to spend. */
    public boolean takeReroll(UUID id) {
        Entry e = entries.get(id);
        if (e == null || e.rerolls <= 0) return false;
        e.rerolls--;
        dirty = true;
        return true;
    }

    public int getTotemClaims(UUID id) {
        Entry e = entries.get(id);
        return e == null ? 0 : e.totemClaims;
    }

    public void addTotemClaims(UUID id, int amount) {
        Entry e = entry(id);
        e.totemClaims = Math.max(0, e.totemClaims + amount);
        dirty = true;
    }
}
