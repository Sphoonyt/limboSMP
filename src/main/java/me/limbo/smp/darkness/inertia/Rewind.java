package me.limbo.smp.darkness.inertia;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.Channel;
import me.limbo.smp.darkness.ChannelContext;
import me.limbo.smp.darkness.ChannelInput;
import me.limbo.smp.darkness.InertiaDarkness;
import me.limbo.smp.util.Feedback;
import me.limbo.smp.util.Targeting;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * L - Rewind. You retrace your exact movements back to where you were 5 seconds ago, at 5x speed (the replay is 1 second
 * long), passing through every block on the way. Enemies you pass through get Slowness V for 10 seconds. 50s cooldown.
 * Every player's position is recorded once a tick (the last 5 seconds) by a small background task.
 */
public final class Rewind extends Channel implements Listener {
    private static final String NAME = "Rewind";
    private static final int HISTORY_TICKS = 100;   // 5s
    private static final int REPLAY_TICKS = 20;     // 1s = 5x speed
    private static final double TOUCH = 1.6;        // how close you pass to an enemy to slow them

    private final Map<UUID, ArrayDeque<Location>> history = new HashMap<>();
    private final Set<UUID> rewinding = new HashSet<>();
    private BukkitTask recorder;

    public Rewind() {
        super("rewind", NAME, "Retrace your movement back 5 seconds, through blocks. Slows enemies you pass.", ChannelInput.L, 50_000L);
        recorder = Bukkit.getScheduler().runTaskTimer(LimboPlugin.get(), () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.isDead() || rewinding.contains(p.getUniqueId())) continue;
                ArrayDeque<Location> q = history.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
                q.addLast(p.getLocation().clone());
                while (q.size() > HISTORY_TICKS) q.pollFirst();
            }
        }, 1L, 1L);
    }

    @Override
    public boolean execute(ChannelContext ctx) {
        Player p = ctx.player();
        UUID id = p.getUniqueId();
        ArrayDeque<Location> q = history.get(id);
        if (q == null || q.size() < 20 || rewinding.contains(id)) return false; // not enough to go back to yet
        List<Location> path = new java.util.ArrayList<>(q);
        // replay newest -> oldest in REPLAY_TICKS steps
        final int total = path.size();
        final double perTick = (double) total / REPLAY_TICKS;
        rewinding.add(id);
        Set<UUID> slowed = new HashSet<>();

        me.limbo.smp.util.Sfx.sweep(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.9f, 1.8f, 0.5f, REPLAY_TICKS);
        me.limbo.smp.util.Sfx.play(p.getLocation(), Sound.ITEM_TRIDENT_RETURN, 1f, 0.7f, me.limbo.smp.util.Sfx.Theme.INERTIA);

        new BukkitRunnable() {
            int step = 0;
            @Override public void run() {
                if (!p.isOnline() || p.isDead()) { rewinding.remove(id); cancel(); return; }
                step++;
                int idx = Math.max(0, total - 1 - (int) Math.round(step * perTick));
                Location to = path.get(idx).clone();
                if (to.getWorld() == p.getWorld()) {
                    p.teleport(to); // a teleport ignores collision, so this goes straight through blocks
                    p.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
                    p.setFallDistance(0f);
                }
                p.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, p.getLocation().add(0, 1, 0), 10, 0.3, 0.6, 0.3, 0,
                        new Particle.DustTransition(InertiaDarkness.DARK, InertiaDarkness.LIGHT, 1.2f), true);
                for (LivingEntity e : p.getWorld().getNearbyLivingEntities(p.getLocation().add(0, 1, 0), TOUCH)) {
                    if (e.equals(p) || slowed.contains(e.getUniqueId())) continue;
                    if (!Targeting.canHarm(p, e) || !Targeting.isEnemy(e)) continue;
                    slowed.add(e.getUniqueId());
                    e.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 200, 4, false, true, true)); // Slowness V, 10s
                    Feedback.affected(e, NAME, p);
                }
                if (step >= REPLAY_TICKS || idx == 0) {
                    rewinding.remove(id);
                    history.remove(id); // the path you just walked is not a past you can return to
                    p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.4f);
                    cancel();
                }
            }
        }.runTaskTimer(LimboPlugin.get(), 0L, 1L);
        return true;
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) { history.remove(e.getPlayer().getUniqueId()); rewinding.remove(e.getPlayer().getUniqueId()); }
    @EventHandler public void onDeath(PlayerDeathEvent e) { history.remove(e.getEntity().getUniqueId()); }

    @Override
    public void onShutdown() {
        if (recorder != null) recorder.cancel();
        history.clear();
        rewinding.clear();
    }
}
