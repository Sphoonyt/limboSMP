package me.limbo.smp.darkness.ocean;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.*;
import me.limbo.smp.util.*;
import org.bukkit.*;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

/** L - ride a wave for 1.5s wherever you look, dragging nearby enemies with you. Fills your empty buckets. */
public final class WaveRider extends Channel {
    public WaveRider() {
        super("wave_rider", "Wave Rider", "Ride a wave and drag your enemies along.", ChannelInput.L, 35_000L);
    }

    @Override
    public boolean execute(ChannelContext ctx) {
        Player p = ctx.player();
        fillBuckets(p);
        Sfx.play(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_2, 1f, 0.9f, Sfx.Theme.OCEAN);
        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                if (t++ >= 30 || !p.isOnline() || p.isDead()) {
                    p.setFallDistance(0f);
                    cancel();
                    return;
                }
                Vector look = p.getEyeLocation().getDirection().normalize();
                Vector v = look.clone().multiply(0.85);
                p.setVelocity(v);
                p.setFallDistance(0f);
                Location base = p.getLocation();
                Vector side = new Vector(-look.getZ(), 0, look.getX());
                if (side.lengthSquared() < 1e-4) side = new Vector(1, 0, 0);
                side.normalize();
                Particle.DustOptions blue = new Particle.DustOptions(OceanDarkness.COLOR, 2.0f);
                for (double o = -1.8; o <= 1.8; o += 0.4) {
                    double crest = 1.2 - o * o * 0.3;
                    Location l = base.clone().add(side.clone().multiply(o)).add(0, Math.max(0, crest) * 0.6, 0);
                    base.getWorld().spawnParticle(Particle.DUST, l, 2, 0.1, 0.2, 0.1, 0, blue, true);
                    base.getWorld().spawnParticle(Particle.SPLASH, l, 3, 0.15, 0.1, 0.15);
                }
                for (LivingEntity e : Targeting.nearby(p, base, 4.0)) {
                    if (!Targeting.isEnemy(e) || LimboPlugin.get().status().isKnockbackImmune(e.getUniqueId())) continue;
                    Vector pull = base.toVector().add(look.clone().multiply(1.5)).subtract(e.getLocation().toVector()).multiply(0.15);
                    e.setVelocity(v.clone().add(pull));
                    e.setFallDistance(0f);
                }
                if (t % 6 == 0) base.getWorld().playSound(base, Sound.ENTITY_PLAYER_SWIM, 1f, 0.7f);
            }
        }.runTaskTimer(LimboPlugin.get(), 0L, 1L);
        return true;
    }

    private static void fillBuckets(Player p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i <= 40; i++) {
            if (i >= 36 && i <= 39) continue;
            ItemStack s = inv.getItem(i);
            if (s == null || s.getType() != Material.BUCKET || s.hasItemMeta()) continue;
            int extra = s.getAmount() - 1;
            inv.setItem(i, new ItemStack(Material.WATER_BUCKET));
            while (extra > 0 && inv.firstEmpty() >= 0) { // water buckets don't stack
                inv.setItem(inv.firstEmpty(), new ItemStack(Material.WATER_BUCKET));
                extra--;
            }
            if (extra > 0) inv.addItem(new ItemStack(Material.BUCKET, extra))
                    .values().forEach(left -> p.getWorld().dropItemNaturally(p.getLocation(), left));
        }
    }
}
