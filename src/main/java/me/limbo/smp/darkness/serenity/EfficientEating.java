package me.limbo.smp.darkness.serenity;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.FluxPassive;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Efficient Eating (flux): you eat food 20% faster. While you are eating, the moment 80% of the eating time has
 * passed the food is finished early (completeUsingActiveItem), so every food and drink is 20% quicker.
 */
public final class EfficientEating implements FluxPassive {
    private static final double SHARE = 0.8; // eat in 80% of the usual time

    private final Map<UUID, BukkitTask> tasks = new HashMap<>();

    @Override public String id() { return "efficient_eating"; }
    @Override public String name() { return "Efficient Eating"; }
    @Override public String description() { return "You eat food 20% faster."; }

    @Override
    public void onActivate(Player p) {
        UUID id = p.getUniqueId();
        stop(id);
        tasks.put(id, Bukkit.getScheduler().runTaskTimer(LimboPlugin.get(), () -> {
            Player pl = Bukkit.getPlayer(id);
            if (pl == null || !pl.isOnline() || !pl.isHandRaised()) return;
            var item = pl.getActiveItem();
            if (item == null || item.getType().isAir() || !item.getType().isEdible()) return; // food and drinks only
            int used = pl.getActiveItemUsedTime();
            int total = used + pl.getActiveItemRemainingTime();
            if (total > 0 && used >= total * SHARE) pl.completeUsingActiveItem();
        }, 1L, 1L));
    }

    @Override public void onDeactivate(Player p) { stop(p.getUniqueId()); }

    @Override
    public void onShutdown() {
        for (UUID id : new java.util.ArrayList<>(tasks.keySet())) stop(id);
    }

    private void stop(UUID id) {
        BukkitTask t = tasks.remove(id);
        if (t != null) t.cancel();
    }
}
