package me.limbo.smp.darkness.entropy;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.EntropyDarkness;
import me.limbo.smp.darkness.FluxPassive;
import me.limbo.smp.util.Msg;
import me.limbo.smp.util.ParticleUtil;
import me.limbo.smp.util.Targeting;
import me.limbo.smp.util.TrueDamage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.util.Vector;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;

import java.util.UUID;

/**
 * Backstab an enemy (orb held): +1.5 attack damage for 5 seconds and 5 seconds off all of your cooldowns.
 * 30s internal cooldown. Tip: keep the orb in the offhand and a weapon in the main hand.
 */
public final class SpinecutterFlux implements FluxPassive, Listener {
    private static final String CD_KEY = "entropy:spinecutter";
    private static final long COOLDOWN_MS = 30_000L;
    private static final long BONUS_TICKS = 100;          // 5s
    private static final double BONUS_ATTACK = 1.5;
    private static final long CDR_MS = 5_000L;
    private static final double BACK_DOT = -0.5;  // attacker within the rear 120 degree arc

    private final NamespacedKey bonusKey = new NamespacedKey(LimboPlugin.get(), "spinecutter_bonus");
    private final java.util.Map<UUID, org.bukkit.scheduler.BukkitTask> ends = new java.util.HashMap<>();

    @Override public String id() { return "spinecutter"; }
    @Override public String name() { return "Spinecutter"; }
    @Override public String description() { return "Backstabbing an enemy gives you 1.5 extra attack damage for 5 seconds and takes 5 seconds off your cooldowns. 30s internal cooldown."; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (TrueDamage.isApplying()) return;
        if (e.getCause() != DamageCause.ENTITY_ATTACK) return;
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity v)) return;
        LimboPlugin pl = LimboPlugin.get();
        if (!pl.fluxActive(p, EntropyDarkness.ID)) return;
        if (!Targeting.canHarm(p, v) || !Targeting.isEnemy(v)) return;
        if (!inBack(p, v)) return;

        UUID id = p.getUniqueId();
        if (pl.dispatcher().cooldowns().remaining(id, CD_KEY) > 0) return;
        pl.dispatcher().cooldowns().set(id, CD_KEY, COOLDOWN_MS);

        // 5 seconds off every cooldown, including the charge channels' own timers
        pl.dispatcher().cooldowns().reduceAll(id, CDR_MS);
        for (var c : pl.registry().all()) for (var ch : c.channels()) ch.reduceCooldown(id, CDR_MS);

        // +1.5 attack damage for 5s (refreshes if it is already on)
        AttributeInstance atk = p.getAttribute(Attribute.ATTACK_DAMAGE);
        if (atk != null) {
            for (AttributeModifier m : new java.util.ArrayList<>(atk.getModifiers())) if (m.getKey().equals(bonusKey)) atk.removeModifier(m);
            atk.addTransientModifier(new AttributeModifier(bonusKey, BONUS_ATTACK, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
        }
        var old = ends.remove(id);
        if (old != null) old.cancel();
        ends.put(id, Bukkit.getScheduler().runTaskLater(pl, () -> endBonus(id), BONUS_TICKS));

        Location mark = v.getLocation().add(0, v.getHeight() * 0.6, 0);
        ParticleUtil.burst(mark, EntropyDarkness.COLOR, 20);
        me.limbo.smp.util.Sfx.play(mark, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 0.6f, me.limbo.smp.util.Sfx.Theme.ENTROPY);
        p.playSound(p.getLocation(), Sound.ENTITY_WITHER_HURT, 0.5f, 1.8f);
    }

    private void endBonus(UUID id) {
        ends.remove(id);
        Player p = Bukkit.getPlayer(id);
        if (p == null) return;
        AttributeInstance atk = p.getAttribute(Attribute.ATTACK_DAMAGE);
        if (atk != null) for (AttributeModifier m : new java.util.ArrayList<>(atk.getModifiers())) if (m.getKey().equals(bonusKey)) atk.removeModifier(m);
    }

    @Override public void onDeactivate(Player p) { endBonus(p.getUniqueId()); }

    @Override
    public void onShutdown() {
        for (UUID id : new java.util.ArrayList<>(ends.keySet())) endBonus(id);
    }

    private boolean inBack(Player attacker, LivingEntity victim) {
        Vector facing = victim.getLocation().getDirection().setY(0);
        Vector toAttacker = attacker.getLocation().toVector().subtract(victim.getLocation().toVector()).setY(0);
        if (facing.lengthSquared() < 1e-6 || toAttacker.lengthSquared() < 1e-6) return false;
        return facing.normalize().dot(toAttacker.normalize()) < BACK_DOT;
    }
}
