package me.limbo.smp.darkness.spark;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.FluxPassive;
import me.limbo.smp.darkness.SparkDarkness;
import me.limbo.smp.util.Targeting;
import me.limbo.smp.util.TrueDamage;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;

import java.util.*;

/** Every 12th melee hit strikes lightning on the enemy for 0.75 hearts of true damage. */
public final class ShockingStrike implements FluxPassive, Listener {
    private static final int EVERY = 12;
    private static final double DAMAGE = 1.5; // health points = 0.75 hearts

    private final Map<UUID, Integer> hits = new HashMap<>();
    /** Players whose own dash is running: its collision must not count as a hit. */
    final Set<UUID> ignored = new HashSet<>();

    @Override public String id() { return "shocking_strike"; }
    @Override public String name() { return "Shocking Strike"; }
    @Override public String description() { return "Every 12th hit strikes lightning: 0.75 hearts true damage."; }

    /** The shared lightning: visual only (no vanilla fire or damage) plus the true damage. */
    void strike(Player caster, LivingEntity victim) {
        if (!Targeting.canHarm(caster, victim)) return;
        victim.getWorld().strikeLightningEffect(victim.getLocation());
        victim.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, victim.getLocation().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.3);
        TrueDamage.apply(caster, victim, DAMAGE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (TrueDamage.isApplying() || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity v)) return;
        if (ignored.contains(p.getUniqueId()) || e.getFinalDamage() <= 0) return;
        if (!LimboPlugin.get().fluxActive(p, SparkDarkness.ID) || !Targeting.canHarm(p, v)) return;
        if (hits.merge(p.getUniqueId(), 1, Integer::sum) < EVERY) return;
        hits.remove(p.getUniqueId());
        org.bukkit.Bukkit.getScheduler().runTask(LimboPlugin.get(), () -> strike(p, v));
    }
}
