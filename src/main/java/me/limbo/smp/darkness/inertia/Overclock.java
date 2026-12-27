package me.limbo.smp.darkness.inertia;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.Channel;
import me.limbo.smp.darkness.ChannelContext;
import me.limbo.smp.darkness.ChannelInput;
import me.limbo.smp.darkness.InertiaDarkness;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * R - Overclock. For 8 seconds time runs 40% faster for you (the reverse of Temporal Repose: your client's tick rate is
 * raised, and attack and mining speed with it) and you take no knockback at all. Coloured afterimages of you are
 * left behind as you move. 60s cooldown.
 */
public final class Overclock extends Channel {
    private static final String NAME = "Overclock";
    private static final int DURATION_TICKS = 160; // 8s
    private static final double SCALE = 1.4;

    private final Map<UUID, BukkitRunnableHolder> running = new HashMap<>();

    private static final class BukkitRunnableHolder { BukkitRunnable task; }

    public Overclock() {
        super("overclock", NAME, "8s of 40% faster time and no knockback, with afterimages.", ChannelInput.R, 60_000L);
    }

    @Override
    public boolean execute(ChannelContext ctx) {
        Player p = ctx.player();
        UUID id = p.getUniqueId();
        LimboPlugin pl = LimboPlugin.get();
        stop(id);

        pl.status().speedUpTime(p, DURATION_TICKS, SCALE);
        pl.status().knockbackImmunity(p, DURATION_TICKS);
        me.limbo.smp.util.Sfx.play(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1.8f, me.limbo.smp.util.Sfx.Theme.INERTIA);
        me.limbo.smp.util.Sfx.sweep(p.getLocation(), Sound.ENTITY_ALLAY_AMBIENT_WITH_ITEM, 0.7f, 0.8f, 2.0f, 8);

        BukkitRunnableHolder h = new BukkitRunnableHolder();
        h.task = new BukkitRunnable() {
            int t = 0;
            final List<Location> trail = new ArrayList<>();

            @Override public void run() {
                if (!p.isOnline() || p.isDead() || t >= DURATION_TICKS) { stop(id); return; }
                // every 3 ticks leave an afterimage: a silhouette of coloured dust, a different hue each time
                if (t % 3 == 0) {
                    Color c = Color.fromRGB(java.awt.Color.HSBtoRGB((t * 0.017f) % 1f, 0.75f, 1f) & 0xFFFFFF);
                    afterimage(p.getLocation(), c);
                }
                t++;
            }
        };
        h.task.runTaskTimer(pl, 0L, 1L);
        running.put(id, h);
        return true;
    }

    /** A body-shaped outline made of dust: head, shoulders, torso and legs. */
    private static void afterimage(Location at, Color c) {
        var w = at.getWorld();
        Particle.DustOptions d = new Particle.DustOptions(c, 1.1f);
        double yaw = Math.toRadians(at.getYaw());
        double rx = Math.cos(yaw), rz = Math.sin(yaw); // shoulder axis
        for (double y = 0.0; y <= 1.8; y += 0.2) {
            double half = y > 1.4 ? (y > 1.6 ? 0.12 : 0.1) : (y > 0.8 ? 0.3 : 0.12); // legs, torso+arms, head
            for (int s = -1; s <= 1; s += 2) {
                w.spawnParticle(Particle.DUST, at.getX() + rx * half * s, at.getY() + y, at.getZ() + rz * half * s, 1, 0, 0, 0, 0, d, true);
            }
        }
    }

    private void stop(UUID id) {
        BukkitRunnableHolder h = running.remove(id);
        if (h != null && h.task != null) { try { h.task.cancel(); } catch (IllegalStateException ignored) {} }
    }

    @Override
    public void onShutdown() {
        for (UUID id : new ArrayList<>(running.keySet())) stop(id);
    }
}
