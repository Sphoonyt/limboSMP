package me.limbo.smp.darkness.ocean;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.*;
import me.limbo.smp.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/**
 * R - four raindrops circle your head for 15s. Right click drinks one, left click shoots one. Crouch + right click
 * converges what is left into a compressed drop; left click then breaks it into a pressure beam.
 */
public final class Raindrops extends Channel {
    private static final int LIFE = 300, DELAY_MS = 800, CHARGE = 100, HOLD = 200, BEAM = 100;
    private static final long COOLDOWN = 120_000L, CONVERGE_COOLDOWN = 200_000L;

    private enum Mode { DROPS, CHARGING, CHARGED, BEAM }

    private static final class State {
        Mode mode = Mode.DROPS;
        final List<ItemDisplay> drops = new ArrayList<>();
        ItemDisplay big;
        int ticks, modeTicks;
        long nextUse;
        boolean empowered, cursed;
        Vector aim;
        BukkitRunnable task;
    }

    private final Map<UUID, State> states = new HashMap<>();

    public Raindrops() {
        super("raindrops", "Raindrops", "Four raindrops to drink, shoot or converge.", ChannelInput.R, COOLDOWN);
    }

    @Override public boolean usesCustomCooldown() { return true; }
    @Override public boolean isActive(UUID id) { return states.containsKey(id); }

    @Override
    public boolean execute(ChannelContext ctx) {
        Player p = ctx.player();
        State s = new State();
        s.cursed = ctx.cursed();
        s.nextUse = System.currentTimeMillis() + DELAY_MS;
        Block water = nearbySource(p.getLocation());
        if (water != null) {
            water.setType(Material.AIR);
            s.empowered = true;
            p.getWorld().spawnParticle(Particle.SPLASH, water.getLocation().add(0.5, 1, 0.5), 60, 0.4, 0.3, 0.4);
        }
        for (int i = 0; i < 4; i++) s.drops.add(drop(p.getLocation().add(0, 2.5, 0), 0.35f));
        Sfx.play(p.getLocation(), Sound.ITEM_BUCKET_FILL, 1f, 1.4f, Sfx.Theme.OCEAN);
        states.put(p.getUniqueId(), s);
        s.task = new BukkitRunnable() {
            @Override public void run() { tick(p, s); }
        };
        s.task.runTaskTimer(LimboPlugin.get(), 0L, 1L);
        return true;
    }

    /** Takes over R, CR, L, CL and H while the drops are out, which also locks out Wave Rider. */
    @Override
    public boolean intercept(ChannelContext ctx) {
        Player p = ctx.player();
        State s = states.get(p.getUniqueId());
        if (s == null) return false;
        boolean left = ctx.input() == ChannelInput.L || ctx.input() == ChannelInput.CL || ctx.input() == ChannelInput.H;
        if (s.mode == Mode.CHARGED && left) { startBeam(p, s); return true; }
        if (s.mode != Mode.DROPS) return true;
        if (ctx.input() == ChannelInput.CR) { converge(p, s); return true; }
        long now = System.currentTimeMillis();
        if (now < s.nextUse || s.drops.isEmpty()) return true;
        s.nextUse = now + DELAY_MS;
        boolean strong = s.empowered;
        s.empowered = false;
        FlatFx.remove(s.drops.remove(s.drops.size() - 1));
        if (left) shoot(p, strong); else drink(p, strong);
        if (s.drops.isEmpty()) end(p, s, COOLDOWN);
        return true;
    }

    private void tick(Player p, State s) {
        LimboPlugin pl = LimboPlugin.get();
        if (!p.isOnline() || p.isDead() || pl.data().isLocked(p.getUniqueId()) || pl.status().isSilenced(p.getUniqueId())
                || !OceanDarkness.ID.equals(pl.data().getDarknessId(p.getUniqueId()))) {
            end(p, s, s.mode == Mode.DROPS ? COOLDOWN : CONVERGE_COOLDOWN);
            return;
        }
        s.ticks++;
        s.modeTicks++;
        switch (s.mode) {
            case DROPS -> {
                if (s.ticks >= LIFE) { end(p, s, COOLDOWN); return; }
                Location head = p.getLocation().add(0, 2.4, 0);
                for (int i = 0; i < s.drops.size(); i++) {
                    double a = s.ticks * 0.15 + i * Math.PI * 2 / 4;
                    FlatFx.move(s.drops.get(i), head.clone().add(Math.cos(a) * 0.7, 0, Math.sin(a) * 0.7), 2);
                }
            }
            case CHARGING, CHARGED -> {
                Location at = front(p);
                float size = s.mode == Mode.CHARGING ? 0.2f + 0.9f * s.modeTicks / CHARGE : 1.1f;
                FlatFx.move(s.big, at, 2);
                FlatFx.shape(s.big, new Vector3f(size, size, size), new Quaternionf(), new Quaternionf(), 2);
                at.getWorld().spawnParticle(Particle.BUBBLE_POP, at, 6, 0.4, 0.4, 0.4, 0.01);
                if (s.mode == Mode.CHARGING && s.modeTicks >= CHARGE) {
                    s.mode = Mode.CHARGED;
                    s.modeTicks = 0;
                    Sfx.play(at, Sound.BLOCK_CONDUIT_ACTIVATE, 1f, 1.4f, Sfx.Theme.OCEAN);
                } else if (s.mode == Mode.CHARGED && s.modeTicks >= HOLD) {
                    end(p, s, CONVERGE_COOLDOWN);
                }
            }
            case BEAM -> {
                if (s.modeTicks >= BEAM) { end(p, s, CONVERGE_COOLDOWN); return; }
                beam(p, s);
            }
        }
    }

    private void converge(Player p, State s) {
        if (s.drops.isEmpty()) return;
        s.drops.forEach(FlatFx::remove);
        s.drops.clear();
        s.mode = Mode.CHARGING;
        s.modeTicks = 0;
        s.big = drop(front(p), 0.2f);
        Sfx.sweep(p.getLocation(), Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_INSIDE, 1f, 0.5f, 1.8f, CHARGE);
    }

    private void startBeam(Player p, State s) {
        FlatFx.remove(s.big);
        s.mode = Mode.BEAM;
        s.modeTicks = 0;
        s.aim = p.getEyeLocation().getDirection().normalize();
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, BEAM, 254, false, false, true));
        modifier(p, Attribute.JUMP_STRENGTH, true);
        p.setCooldown(Material.WIND_CHARGE, BEAM);
        Sfx.play(p.getLocation(), Sound.ENTITY_GENERIC_SPLASH, 1f, 0.6f, Sfx.Theme.OCEAN);
    }

    private void beam(Player p, State s) {
        // follows the crosshair a little behind
        s.aim = s.aim.multiply(0.78).add(p.getEyeLocation().getDirection().multiply(0.22)).normalize();
        Location from = p.getEyeLocation().subtract(0, 0.35, 0);
        World w = from.getWorld();
        Set<UUID> touched = new HashSet<>();
        Particle.DustOptions blue = new Particle.DustOptions(OceanDarkness.COLOR, 1.8f);
        for (double d = 0.8; d <= 20; d += 0.5) {
            Location at = from.clone().add(s.aim.clone().multiply(d));
            Block b = at.getBlock();
            if (b.getType() == Material.COBWEB) b.breakNaturally();
            else if (b.getType().isSolid() && !b.isPassable()) {
                w.spawnParticle(Particle.SPLASH, at, 20, 0.3, 0.3, 0.3);
                break;
            }
            w.spawnParticle(Particle.DUST, at, 2, 0.12, 0.12, 0.12, 0, blue, true);
            w.spawnParticle(Particle.BUBBLE_POP, at, 1, 0.15, 0.15, 0.15, 0);
            if (d % 2 < 0.5) w.spawnParticle(Particle.SPLASH, at, 3, 0.2, 0.2, 0.2);
            for (LivingEntity v : Targeting.nearby(p, at, 0.9)) {
                if (!touched.add(v.getUniqueId())) continue;
                if (s.modeTicks % 10 == 0) TrueDamage.apply(p, v, 1.5); // 0.75 hearts every half second
                if (!LimboPlugin.get().status().isKnockbackImmune(v.getUniqueId())) {
                    v.setVelocity(v.getVelocity().add(s.aim.clone().multiply(0.09)));
                }
            }
        }
        if (s.modeTicks % 5 == 0) w.playSound(from, Sound.WEATHER_RAIN_ABOVE, 1f, 1.6f);
    }

    private void drink(Player p, boolean strong) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 120, strong ? 2 : 1));
        p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 120, strong ? 1 : 0));
        p.getWorld().spawnParticle(Particle.SPLASH, p.getLocation().add(0, 1.2, 0), 50, 0.3, 0.6, 0.3);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GENERIC_DRINK, 1f, 1.3f);
    }

    private void shoot(Player p, boolean strong) {
        Location pos = p.getEyeLocation();
        Vector dir = pos.getDirection().normalize();
        ItemDisplay d = drop(pos.clone().add(dir), 0.5f);
        p.getWorld().playSound(pos, Sound.ENTITY_PLAYER_SPLASH, 1f, 1.6f);
        new BukkitRunnable() {
            double travelled = 0;
            @Override public void run() {
                RayTraceResult hit = pos.getWorld().rayTrace(pos, dir, 1.8, FluidCollisionMode.NEVER, true, 0.3,
                        x -> x instanceof LivingEntity l && Targeting.canHarm(p, l));
                if (hit != null && hit.getHitEntity() instanceof LivingEntity v) {
                    TrueDamage.apply(p, v, strong ? 4.0 : 3.0); // 2 / 1.5 hearts
                    v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 80, 2));
                    v.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 80, 2));
                    Feedback.affected(v, "Raindrops", p);
                }
                travelled += 1.8;
                if (hit != null || travelled > 32) {
                    pos.getWorld().spawnParticle(Particle.SPLASH, hit != null ? hit.getHitPosition().toLocation(pos.getWorld()) : pos, 40, 0.3, 0.3, 0.3);
                    FlatFx.remove(d);
                    cancel();
                    return;
                }
                pos.add(dir.clone().multiply(1.8));
                FlatFx.move(d, pos, 1);
                pos.getWorld().spawnParticle(Particle.BUBBLE_POP, pos, 6, 0.1, 0.1, 0.1, 0);
            }
        }.runTaskTimer(LimboPlugin.get(), 0L, 1L);
    }

    private static ItemDisplay drop(Location at, float size) {
        ItemDisplay d = FlatFx.spawn(at, FlatFx.RAINDROP, Display.Billboard.CENTER);
        FlatFx.shape(d, new Vector3f(size, size, size), new Quaternionf(), new Quaternionf(), 0);
        return d;
    }

    private static Location front(Player p) {
        return p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(1.8));
    }

    private static Block nearbySource(Location at) {
        for (int r = 0; r <= 4; r++)
            for (int x = -r; x <= r; x++)
                for (int y = -r; y <= r; y++)
                    for (int z = -r; z <= r; z++) {
                        Block b = at.getBlock().getRelative(x, y, z);
                        if (b.getType() == Material.WATER && b.getBlockData() instanceof Levelled l && l.getLevel() == 0
                                && b.getLocation().add(0.5, 0.5, 0.5).distanceSquared(at) <= 16) return b;
                    }
        return null;
    }

    private static void modifier(Player p, Attribute attr, boolean on) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        NamespacedKey key = new NamespacedKey(LimboPlugin.get(), "ocean_beam");
        for (AttributeModifier m : new ArrayList<>(inst.getModifiers())) if (key.equals(m.getKey())) inst.removeModifier(m);
        if (on) inst.addTransientModifier(new AttributeModifier(key, -1.0, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
    }

    private void end(Player p, State s, long cooldown) {
        cleanup(p, s);
        states.remove(p.getUniqueId());
        LimboPlugin.get().dispatcher().startCooldown(p.getUniqueId(), OceanDarkness.ID, this, cooldown, s.cursed);
    }

    private void cleanup(Player p, State s) {
        if (s.task != null) s.task.cancel();
        s.drops.forEach(FlatFx::remove);
        FlatFx.remove(s.big);
        if (s.mode == Mode.BEAM) {
            modifier(p, Attribute.JUMP_STRENGTH, false);
            p.removePotionEffect(PotionEffectType.SLOWNESS);
        }
    }

    @Override public void onCooldownReset(UUID id) {
        State s = states.remove(id);
        Player p = Bukkit.getPlayer(id);
        if (s != null && p != null) cleanup(p, s);
    }

    @Override public void onShutdown() {
        for (UUID id : new ArrayList<>(states.keySet())) onCooldownReset(id);
    }
}
