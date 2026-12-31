package me.limbo.smp.darkness.wealth;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.*;
import me.limbo.smp.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

/** R - 6s of strong effects for you and allies. Land 3 hits or take 4 hearts of true damage. */
public final class Investment extends Channel implements Listener {
    private static final long WIN_COOLDOWN = 35_000L, FAIL_COOLDOWN = 80_000L;
    private final Map<UUID, Integer> hits = new HashMap<>();

    public Investment() {
        super("investment", "Investment", "A burst of power. Land 3 hits or pay for it.", ChannelInput.R, FAIL_COOLDOWN);
    }

    @Override public boolean usesCustomCooldown() { return true; }
    @Override public boolean isActive(UUID id) { return hits.containsKey(id); }

    @Override
    public boolean execute(ChannelContext ctx) {
        Player p = ctx.player();
        UUID id = p.getUniqueId();
        if (hits.containsKey(id)) return false;
        hits.put(id, 0);
        List<Player> team = new ArrayList<>(List.of(p));
        for (Player o : p.getWorld().getPlayers()) {
            if (o != p && o.getGameMode() != GameMode.SPECTATOR && o.getLocation().distanceSquared(p.getLocation()) <= 36
                    && LimboPlugin.get().trust().isTrusting(id, o.getUniqueId())) team.add(o);
        }
        for (Player o : team) {
            for (PotionEffectType type : List.of(PotionEffectType.STRENGTH, PotionEffectType.SPEED, PotionEffectType.RESISTANCE,
                    PotionEffectType.HASTE, PotionEffectType.SATURATION, PotionEffectType.REGENERATION)) {
                o.addPotionEffect(new PotionEffect(type, 120, 1));
            }
            o.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, o.getLocation().add(0, 1, 0), 25, 0.5, 0.8, 0.5);
        }
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
        new BukkitRunnable() {
            @Override public void run() { settle(p, ctx.cursed()); }
        }.runTaskLater(LimboPlugin.get(), 120L);
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (TrueDamage.isApplying() || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(e.getDamager() instanceof Player p) || !hits.containsKey(p.getUniqueId())) return;
        if (!Targeting.isEnemy(e.getEntity()) || !Targeting.canHarm(p, e.getEntity()) || e.getFinalDamage() <= 0) return;
        int n = hits.merge(p.getUniqueId(), 1, Integer::sum);
        if (n <= 3) p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 0.8f + 0.3f * n);
        if (n == 3) p.sendActionBar(Component.text("Investment paid off!", NamedTextColor.GREEN));
    }

    private void settle(Player p, boolean cursed) {
        Integer n = hits.remove(p.getUniqueId());
        if (n == null) return;
        boolean won = n >= 3;
        LimboPlugin.get().dispatcher().startCooldown(p.getUniqueId(), WealthDarkness.ID, this,
                won ? WIN_COOLDOWN : FAIL_COOLDOWN, cursed);
        if (won || !p.isOnline() || p.isDead()) return;
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.6f);
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        double left = 8.0;
        double absorbed = Math.min(left, p.getAbsorptionAmount());
        p.setAbsorptionAmount(p.getAbsorptionAmount() - absorbed);
        left -= absorbed;
        p.damage(0.01);
        if (p.getHealth() <= left) {
            if (!LimboPlugin.get().totemGuard().tryUndying(p)) p.setHealth(0);
        } else {
            p.setHealth(p.getHealth() - left);
        }
    }

    @Override public void onCooldownReset(UUID id) { hits.remove(id); }
    @Override public void onShutdown() { hits.clear(); }
}
