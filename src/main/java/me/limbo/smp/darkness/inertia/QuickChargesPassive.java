package me.limbo.smp.darkness.inertia;

import me.limbo.smp.darkness.FluxPassive;
import me.limbo.smp.util.EffectUtil;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

/**
 * Inertia's flux passive (totem held): your wind charges have half the cooldown they normally do (whole seconds, rounded down: a 5 second cooldown
 * becomes 2). The cooldown itself is applied by WindChargeCooldown, which asks whether this flux passive is running.
 */
public final class QuickChargesPassive implements FluxPassive { // shown to players as "Fast Paced"
    @Override public String id() { return "quick_charges"; }
    @Override public String name() { return "Fast Paced"; }
    @Override public String description() { return "Permanent Speed II, and your wind charges have half the cooldown (rounded down to whole seconds)."; }

    @Override public void onActivate(Player p) { EffectUtil.pulse(p, PotionEffectType.SPEED, 1, true); }
    @Override public void onTick(Player p) { EffectUtil.pulse(p, PotionEffectType.SPEED, 1); }
}
