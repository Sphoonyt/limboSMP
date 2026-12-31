package me.limbo.smp.darkness.spark;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.*;
import me.limbo.smp.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.*;

/** R - a very fast riptide dash trailing a spiral of lightning and fire. */
public final class VoltDrill extends Channel {
    private static final int DELAY = 8, DASH = 10;
    private static final double SPEED = 2.4;
    private final ShockingStrike strike;

    public VoltDrill(ShockingStrike strike) {
        super("volt_drill", "Volt Drill", "A drilling dash of lightning and fire.", ChannelInput.R, 60_000L);
        this.strike = strike;
    }

    @Override
    public boolean execute(ChannelContext ctx) {
        Player p = ctx.player();
        Sfx.sweep(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1f, 0.7f, 2f, DELAY);
        new BukkitRunnable() {
            int t = 0;
            Vector dir;
            boolean grounded = false;
            final Set<UUID> hit = new HashSet<>();

            @Override public void run() {
                if (!p.isOnline() || p.isDead()) { finish(); return; }
                if (t < DELAY) {
                    p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, p.getLocation().add(0, 1, 0), 8, 0.4, 0.7, 0.4, 0.1);
                    t++;
                    return;
                }
                if (t == DELAY) {
                    dir = p.getEyeLocation().getDirection().normalize();
                    strike.ignored.add(p.getUniqueId());
                    p.startRiptideAttack(DASH, 0f, new ItemStack(Material.TRIDENT));
                    Sfx.play(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_3, 1f, 1.3f, Sfx.Theme.SPARK);
                }
                int step = t - DELAY;
                if (step >= DASH) { p.setVelocity(dir.clone().multiply(0.5)); finish(); return; }
                if (step < 3) drill(p, dir);
                p.setVelocity(dir.clone().multiply(SPEED));
                p.setFallDistance(0f);
                spiral(p.getLocation().add(0, 0.9, 0), dir, step);
                for (LivingEntity v : Targeting.nearby(p, p.getLocation().add(dir.clone().multiply(1.2)).add(0, 0.9, 0), 1.9)) {
                    if (Targeting.isEnemy(v) && hit.add(v.getUniqueId())) impact(p, v, dir);
                }
                t++;
            }

            private void finish() {
                cancel();
                // the collision attack of the riptide can arrive a tick late
                Bukkit.getScheduler().runTaskLater(LimboPlugin.get(), () -> strike.ignored.remove(p.getUniqueId()), 3L);
                p.setFallDistance(0f);
            }
        }.runTaskTimer(LimboPlugin.get(), 0L, 1L);
        return true;
    }

    /** Breaks soft blocks (glass, leaves, dirt, sand...) in the way, asking protection plugins first. */
    private static void drill(Player p, Vector dir) {
        for (double d = 0.5; d <= 3.5; d += 0.75) {
            Location c = p.getLocation().add(dir.clone().multiply(d));
            for (double y = 0.0; y <= 1.5; y += 0.75) {
                Block b = c.clone().add(0, y, 0).getBlock();
                float hard = b.getType().getHardness();
                if (b.isPassable() && hard == 0f) continue;
                if (b.isLiquid() || hard < 0f || hard > 0.8f || b.getState() instanceof TileState) continue;
                BlockBreakEvent e = new BlockBreakEvent(b, p);
                Bukkit.getPluginManager().callEvent(e);
                if (!e.isCancelled()) b.breakNaturally();
            }
        }
    }

    private static void spiral(Location at, Vector dir, int step) {
        Vector side = dir.clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 1e-4) side = new Vector(1, 0, 0);
        side.normalize();
        Vector up = side.clone().crossProduct(dir).normalize();
        Particle.DustOptions gold = new Particle.DustOptions(SparkDarkness.COLOR, 1.4f);
        for (int i = 0; i < 8; i++) {
            double a = (step * 8 + i) * 0.7;
            Location back = at.clone().subtract(dir.clone().multiply(i * SPEED / 8));
            for (int s = -1; s <= 1; s += 2) {
                Location l = back.clone().add(side.clone().multiply(Math.cos(a) * s * 0.9)).add(up.clone().multiply(Math.sin(a) * s * 0.9));
                l.getWorld().spawnParticle(s > 0 ? Particle.DUST : Particle.FLAME, l, 1, 0, 0, 0, 0, s > 0 ? gold : null, true);
                if (i % 3 == 0) l.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, l, 1, 0, 0, 0, 0.05);
            }
        }
    }

    private void impact(Player p, LivingEntity v, Vector dir) {
        boolean airborne = !v.isOnGround() && airGap(v) > 3;
        v.getWorld().strikeLightningEffect(v.getLocation());
        FlatFx.pop(v.getBoundingBox().getCenter().toLocation(v.getWorld()), FlatFx.IMPACT, Display.Billboard.CENTER, 0.5f, 4f, 6, 0.4f);
        v.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, v.getLocation().add(0, 1, 0), 60, 0.3, 0.5, 0.3, 0.8);
        v.getWorld().spawnParticle(Particle.FLAME, v.getLocation().add(0, 1, 0), 30, 0.2, 0.4, 0.2, 0.2);
        Sfx.play(v.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.8f, 1.6f, Sfx.Theme.SPARK);
        Feedback.affected(v, "Volt Drill", p);
        TrueDamage.apply(p, v, airborne ? 5.0 : 3.0); // 1.5 hearts, +1 when knocked out of the air
        if (airborne) {
            Vector down = dir.clone().setY(0);
            if (down.lengthSquared() > 1e-4) down.normalize();
            v.setVelocity(down.multiply(1.2).setY(-1.4));
        } else {
            LimboPlugin.get().status().stun(v, 20);
        }
    }

    private static int airGap(LivingEntity v) {
        Location l = v.getLocation();
        for (int i = 1; i <= 4; i++) if (l.clone().subtract(0, i, 0).getBlock().getType().isSolid()) return i - 1;
        return 4;
    }
}
