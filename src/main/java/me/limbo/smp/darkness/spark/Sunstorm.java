package me.limbo.smp.darkness.spark;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.*;
import me.limbo.smp.util.*;
import org.bukkit.*;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.*;

/** L - 1s charge, then 10s in which every hit strikes, burns, locks wind charges and slashes wide. */
public final class Sunstorm extends Channel implements Listener {
    private static final int CHARGE = 20, DURATION = 200;
    private final ShockingStrike strike;
    private final Map<UUID, Long> active = new HashMap<>();
    private boolean slashing;

    public Sunstorm(ShockingStrike strike) {
        super("sunstorm", "Sunstorm", "10s of lightning, fire and wide slashes.", ChannelInput.L, 100_000L);
        this.strike = strike;
    }

    @Override
    public boolean execute(ChannelContext ctx) {
        Player p = ctx.player();
        UUID id = p.getUniqueId();
        Sfx.sweep(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1f, 0.6f, 1.8f, CHARGE);
        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                if (!p.isOnline() || p.isDead() || t > CHARGE + DURATION) { active.remove(id); cancel(); return; }
                Location l = p.getLocation().add(0, 1, 0);
                if (t < CHARGE) {
                    double r = 2.0 * (1.0 - t / (double) CHARGE) + 0.3;
                    ParticleUtil.ring(l, r, 16, SparkDarkness.COLOR);
                    p.getWorld().spawnParticle(Particle.FLAME, l, 6, r, 0.6, r, 0);
                } else if (t == CHARGE) {
                    active.put(id, System.currentTimeMillis() + DURATION * 50L);
                    p.getWorld().strikeLightningEffect(p.getLocation());
                    Sfx.play(l, Sound.ITEM_TRIDENT_THUNDER, 1f, 1.2f, Sfx.Theme.SPARK);
                } else if (t % 2 == 0) {
                    p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, l, 4, 0.4, 0.7, 0.4, 0.05);
                    p.getWorld().spawnParticle(Particle.FLAME, l, 2, 0.35, 0.6, 0.35, 0.01);
                }
                t++;
            }
        }.runTaskTimer(LimboPlugin.get(), 0L, 1L);
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (slashing || TrueDamage.isApplying() || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity v)) return;
        if (active.getOrDefault(p.getUniqueId(), 0L) < System.currentTimeMillis() || !Targeting.canHarm(p, v)) return;
        double dealt = e.getDamage();
        Bukkit.getScheduler().runTask(LimboPlugin.get(), () -> {
            afflict(p, v);
            slash(p, v, dealt);
        });
    }

    private void afflict(Player p, LivingEntity v) {
        strike.strike(p, v);
        v.setFireTicks(Math.max(v.getFireTicks(), me.limbo.smp.darkness.wealth.GoodAsGold.shorten(v, 80)));
        if (v instanceof Player pv) {
            pv.setCooldown(Material.WIND_CHARGE,
                    Math.max(pv.getCooldown(Material.WIND_CHARGE), me.limbo.smp.darkness.wealth.GoodAsGold.shorten(pv, 60)));
        }
    }

    /** A wide arc in front of you. The enemy you actually hit is left out, so nobody is hit twice. */
    private void slash(Player p, LivingEntity primary, double damage) {
        Vector look = p.getLocation().getDirection().setY(0);
        if (look.lengthSquared() < 1e-4) return;
        look.normalize();
        Location c = p.getLocation().add(0, 1, 0);
        Particle.DustOptions gold = new Particle.DustOptions(SparkDarkness.COLOR, 1.6f);
        for (double a = -1.2; a <= 1.2; a += 0.08) {
            Vector d = look.clone().rotateAroundY(a).multiply(3.2);
            c.getWorld().spawnParticle(Particle.DUST, c.clone().add(d), 1, 0, 0, 0, 0, gold, true);
        }
        c.getWorld().spawnParticle(Particle.SWEEP_ATTACK, c.clone().add(look.clone().multiply(2)), 3, 0.8, 0.1, 0.8, 0);
        slashing = true;
        try {
            for (LivingEntity other : Targeting.nearby(p, c, 4.0)) {
                if (other.equals(primary) || !Targeting.isEnemy(other)) continue;
                Vector to = other.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
                if (to.lengthSquared() > 1e-4 && to.normalize().dot(look) < 0.3) continue;
                Targeting.damage(p, other, damage);
                afflict(p, other);
            }
        } finally {
            slashing = false;
        }
    }

    @Override public void onShutdown() { active.clear(); }
}
