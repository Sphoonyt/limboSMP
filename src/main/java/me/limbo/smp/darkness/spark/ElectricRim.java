package me.limbo.smp.darkness.spark;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.FluxPassive;
import me.limbo.smp.darkness.SparkDarkness;
import me.limbo.smp.util.Targeting;
import me.limbo.smp.util.TrueDamage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;

import java.util.*;

/** An enemy hitting your raised shield is struck by lightning and burns for 3s, unless that hit disabled it. 2s cooldown. */
public final class ElectricRim implements FluxPassive, Listener {
    private final Map<UUID, Long> ready = new HashMap<>();

    @Override public String id() { return "electric_rim"; }
    @Override public String name() { return "Electric Rim"; }
    @Override public String description() { return "Enemies who hit your shield are struck by lightning and set on fire."; }

    @SuppressWarnings("deprecation") // DamageModifier is the only way to see that the shield took the hit
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlock(EntityDamageByEntityEvent e) {
        if (TrueDamage.isApplying()) return;
        if (!(e.getEntity() instanceof Player p) || !(e.getDamager() instanceof LivingEntity attacker)) return;
        if (!p.isBlocking() || !e.isApplicable(EntityDamageEvent.DamageModifier.BLOCKING)
                || e.getDamage(EntityDamageEvent.DamageModifier.BLOCKING) >= 0) return;
        if (!LimboPlugin.get().fluxActive(p, SparkDarkness.ID) || !Targeting.canHarm(p, attacker)) return;
        Bukkit.getScheduler().runTask(LimboPlugin.get(), () -> {
            if (p.getCooldown(Material.SHIELD) > 0) return; // they disabled it
            long now = System.currentTimeMillis();
            if (ready.getOrDefault(p.getUniqueId(), 0L) > now) return;
            ready.put(p.getUniqueId(), now + 2000L);
            attacker.getWorld().strikeLightningEffect(attacker.getLocation());
            attacker.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, attacker.getLocation().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.3);
            TrueDamage.apply(p, attacker, 1.5);
            attacker.setFireTicks(Math.max(attacker.getFireTicks(),
                    me.limbo.smp.darkness.wealth.GoodAsGold.shorten(attacker, 60)));
        });
    }
}
