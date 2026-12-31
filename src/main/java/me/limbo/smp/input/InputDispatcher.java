package me.limbo.smp.input;

import me.limbo.smp.util.Feedback;
import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.Channel;
import me.limbo.smp.darkness.ChannelContext;
import me.limbo.smp.darkness.ChannelInput;
import me.limbo.smp.darkness.Darkness;
import me.limbo.smp.util.Msg;
import me.limbo.smp.util.TimeUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Single entry point for every channel activation:
 * darkness check -> lock check -> channel lookup -> cooldown -> execute.
 */
public final class InputDispatcher {
    private final LimboPlugin plugin;
    private final CooldownManager cooldowns = new CooldownManager();
    /** Players currently inside a channel's execute(); prevents H from re-triggering via ability damage. */
    private final Set<UUID> executing = new HashSet<>();

    public InputDispatcher(LimboPlugin plugin) { this.plugin = plugin; }

    public CooldownManager cooldowns() { return cooldowns; }

    /** For channels that start their own cooldown (usesCustomCooldown): spirit and cursed scaling included. */
    public void startCooldown(UUID id, String techniqueId, Channel c, long millis, boolean cursed) {
        if (free.contains(id)) return;
        long base = cursed ? millis * 2 : millis;
        cooldowns.set(id, techniqueId + ":" + c.id(), (long) (base * plugin.spirit().cooldownMultiplier(id)));
    }

    private final Set<UUID> free = new HashSet<>();

    /** Testing tool (/limbo nocooldown). */
    public boolean toggleFree(UUID id) {
        if (free.remove(id)) return false;
        free.add(id);
        return true;
    }

    public void forget(UUID id) { executing.remove(id); }

    public void dispatch(Player p, ChannelInput input, LivingEntity target, boolean offhand) {
        UUID id = p.getUniqueId();
        if (executing.contains(id)) return;

        Darkness d = plugin.data().getDarkness(p);
        if (d == null) return;

        if (plugin.isDebug(id)) {
            Msg.send(p, "<dark_gray>[debug] <gray>input <white>" + input.shortName()
                    + (offhand ? " <gray>(offhand)" : ""));
        }

        if (plugin.data().isLocked(id)) return; // spirit 1, killed by a player: the darkness is locked

        long silenced = plugin.status().silenceRemaining(id);
        if (silenced > 0) {
            return;
        }

        ItemStack held = (offhand ? p.getInventory().getItemInOffHand() : p.getInventory().getItemInMainHand());
        for (Channel other : d.channels()) {
            if (other.intercept(new ChannelContext(p, d, input, target, held, offhand, !plugin.items().isOrb(held)))) return;
        }

        Channel c = d.channelFor(input);
        if (c == null) return;

        // A cursed item (instead of the null totem) only unlocks the FIRST channel, at double cooldown.
        ItemStack orb = (offhand ? p.getInventory().getItemInOffHand() : p.getInventory().getItemInMainHand());
        boolean cursed = !plugin.items().isOrb(orb);
        if (cursed && (!plugin.cursed().isActive(orb) || d.channels().isEmpty() || d.channels().get(0) != c)) return;

        String key = d.id() + ":" + c.id();
        long left = cooldowns.remaining(id, key);
        if (left > 0) {
            return;
        }

        ChannelContext ctx = new ChannelContext(p, d, input, target, orb, offhand, cursed);
        executing.add(id);
        try {
            if (c.execute(ctx)) {
                if (!c.usesCustomCooldown() && !free.contains(id)) {
                    long base = cursed ? c.cooldownMillis() * 2 : c.cooldownMillis();
                    cooldowns.set(id, key, (long) (base * plugin.spirit().cooldownMultiplier(id))); // spirit: 0.9x .. 1.5x
                }
                Feedback.activated(p, c.name());
                if (!free.contains(id)) plugin.fatigue().record(p, d, c);
            }
        } catch (Throwable t) {
            plugin.getLogger().severe("Channel " + key + " threw: " + t);
            t.printStackTrace();
        } finally {
            executing.remove(id);
        }
    }
}
