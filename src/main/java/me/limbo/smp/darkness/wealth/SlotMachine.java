package me.limbo.smp.darkness.wealth;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.*;
import me.limbo.smp.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.*;

/** H - a 1s roll, then two random hotbar items of the enemy are locked (10s, golden apples 4s). */
public final class SlotMachine extends Channel implements Listener {
    private final Map<UUID, Map<Material, Long>> locks = new HashMap<>();

    public SlotMachine() {
        super("slot_machine", "Slot Machine", "Lock two of your enemy's hotbar items.", ChannelInput.H, 90_000L);
    }

    @Override
    public boolean execute(ChannelContext ctx) {
        if (!(ctx.target() instanceof Player v)) return false;
        Player p = ctx.player();
        Feedback.affected(v, "Slot Machine", p);
        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                if (!v.isOnline() || v.isDead()) { cancel(); return; }
                if (t < 20) {
                    if (t % 2 == 0) {
                        float pitch = 0.8f + t / 20f;
                        v.playSound(v.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, pitch);
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, pitch);
                        v.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, v.getLocation().add(0, 2.3, 0), 3, 0.3, 0.1, 0.3);
                    }
                    t++;
                    return;
                }
                cancel();
                lock(v);
                v.getWorld().playSound(v.getLocation(), Sound.BLOCK_BELL_USE, 1f, 1.6f);
            }
        }.runTaskTimer(LimboPlugin.get(), 0L, 1L);
        return true;
    }

    private void lock(Player v) {
        List<Material> hotbar = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack s = v.getInventory().getItem(i);
            if (s != null && !LimboPlugin.get().items().isOrb(s) && !hotbar.contains(s.getType())) hotbar.add(s.getType());
        }
        Collections.shuffle(hotbar);
        List<String> names = new ArrayList<>();
        for (Material m : hotbar.subList(0, Math.min(2, hotbar.size()))) {
            boolean apple = m == Material.GOLDEN_APPLE || m == Material.ENCHANTED_GOLDEN_APPLE;
            int ticks = GoodAsGold.shorten(v, apple ? 80 : 200);
            locks.computeIfAbsent(v.getUniqueId(), k -> new HashMap<>()).put(m, System.currentTimeMillis() + ticks * 50L);
            v.setCooldown(m, ticks);
            names.add(m.name().toLowerCase().replace('_', ' '));
        }
        v.showTitle(Title.title(Component.empty(), Component.text("Locked: " + String.join(" + ", names), NamedTextColor.GREEN),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ofMillis(300))));
    }

    private boolean locked(Player p, ItemStack item) {
        Map<Material, Long> m = locks.get(p.getUniqueId());
        if (m == null || item == null) return false;
        return m.getOrDefault(item.getType(), 0L) > System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent e) {
        if (locked(e.getPlayer(), e.getItem())) e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent e) {
        if (locked(e.getPlayer(), e.getItem())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (locked(e.getPlayer(), e.getItemInHand())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent e) {
        if (!TrueDamage.isApplying() && e.getDamager() instanceof Player p && locked(p, p.getInventory().getItemInMainHand())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) { release(e.getEntity().getUniqueId()); }

    private void release(UUID id) {
        Map<Material, Long> m = locks.remove(id);
        Player p = Bukkit.getPlayer(id);
        if (m != null && p != null) m.keySet().forEach(k -> p.setCooldown(k, 0));
    }

    @Override public void onShutdown() { new ArrayList<>(locks.keySet()).forEach(this::release); }
}
