package me.limbo.smp.darkness.wealth;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.WealthDarkness;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectTypeCategory;

/** Shortens technique durations against a holder of Wealth. */
public final class GoodAsGold implements Listener {
    private final LimboPlugin plugin;
    private boolean applying;

    public GoodAsGold(LimboPlugin plugin) { this.plugin = plugin; }

    public static int shorten(LivingEntity victim, int ticks) {
        if (ticks > 0 && victim instanceof Player p && LimboPlugin.get().fluxActive(p, WealthDarkness.ID)) {
            return Math.max(1, ticks * 2 / 3);
        }
        return ticks;
    }

    /** Harmful potion effects applied by plugin code (that is, by techniques). Potions and mobs are left alone. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEffect(EntityPotionEffectEvent e) {
        if (applying || e.getCause() != EntityPotionEffectEvent.Cause.PLUGIN || !(e.getEntity() instanceof Player p)) return;
        PotionEffect n = e.getNewEffect();
        if (n == null || n.getDuration() <= 20 || n.getType().getCategory() != PotionEffectTypeCategory.HARMFUL) return;
        int shorter = shorten(p, n.getDuration());
        if (shorter == n.getDuration()) return;
        e.setCancelled(true);
        applying = true;
        try {
            p.addPotionEffect(new PotionEffect(n.getType(), shorter, n.getAmplifier(), n.isAmbient(), n.hasParticles(), n.hasIcon()));
        } finally {
            applying = false;
        }
    }
}
