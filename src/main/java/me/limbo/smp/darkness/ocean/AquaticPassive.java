package me.limbo.smp.darkness.ocean;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.FluxPassive;
import me.limbo.smp.darkness.OceanDarkness;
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

/** Every fully charged hit is a critical hit while you are in water. Rain doesn't count and nothing lingers. */
public final class AquaticPassive implements FluxPassive, Listener {
    @Override public String id() { return "aquatic"; }
    @Override public String name() { return "Aquatic"; }
    @Override public String description() { return "Your hits are critical hits while you are in water."; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (TrueDamage.isApplying() || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity v)) return;
        if (e.isCritical() || !p.isInWater() || p.getAttackCooldown() < 0.9f) return;
        if (!LimboPlugin.get().fluxActive(p, OceanDarkness.ID) || !Targeting.canHarm(p, v)) return;
        e.setDamage(e.getDamage() * 1.5);
        v.getWorld().spawnParticle(Particle.CRIT, v.getLocation().add(0, 1.2, 0), 14, 0.3, 0.4, 0.3, 0.2);
        p.getWorld().playSound(v.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1f);
    }
}
