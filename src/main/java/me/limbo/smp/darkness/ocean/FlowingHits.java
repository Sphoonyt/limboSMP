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
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

/** Hit one enemy twice, then another within 4s: that hit deals 30% more and gives Mining Fatigue I for 3s. */
public final class FlowingHits implements FluxPassive, Listener {
    private static final class State { UUID target; int count; long until; }
    private final Map<UUID, State> states = new HashMap<>();

    @Override public String id() { return "flowing_hits"; }
    @Override public String name() { return "Flowing Hits"; }
    @Override public String description() { return "Two hits on one enemy empower your next hit on another."; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (TrueDamage.isApplying() || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity v)) return;
        if (!LimboPlugin.get().fluxActive(p, OceanDarkness.ID) || !Targeting.canHarm(p, v) || !Targeting.isEnemy(v)) return;
        State s = states.computeIfAbsent(p.getUniqueId(), k -> new State());
        long now = System.currentTimeMillis();
        if (s.until < now) { s.count = 0; s.target = null; }
        if (s.count >= 2 && !v.getUniqueId().equals(s.target)) {
            e.setDamage(e.getDamage() * 1.3);
            v.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 60, 0));
            v.getWorld().spawnParticle(Particle.SPLASH, v.getLocation().add(0, 1, 0), 40, 0.4, 0.5, 0.4);
            p.getWorld().playSound(v.getLocation(), org.bukkit.Sound.ENTITY_DOLPHIN_SPLASH, 1f, 1.2f);
            s.count = 0; // the empowered hit does not count towards the next one
            s.target = null;
            return;
        }
        s.count = v.getUniqueId().equals(s.target) ? s.count + 1 : 1;
        s.target = v.getUniqueId();
        s.until = now + 4000L;
    }
}
