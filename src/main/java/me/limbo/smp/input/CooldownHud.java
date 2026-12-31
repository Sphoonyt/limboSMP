package me.limbo.smp.input;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.Channel;
import me.limbo.smp.darkness.Darkness;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.UUID;

/**
 * Two small XP-style bars over the hunger bar, in the technique's colour: left = first channel, right = second.
 * Full = ready; after use it fills back up. Drawn on the action bar with the limbo:hud font (tools/gen_hud.py).
 */
public final class CooldownHud {
    private static final Key FONT = Key.key("limbo", "hud");
    private static final int STEPS = 38;
    private static final char LEAD = '\uE150', BLANK = '\uE152', BAR = '\uE200', BAR_RAISED = '\uE240';
    private static final TextColor LOCKED = TextColor.color(0x777777);

    private final LimboPlugin plugin;
    private BukkitTask task;

    public CooldownHud(LimboPlugin plugin) { this.plugin = plugin; }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) show(p);
        }, 10L, 4L);
    }

    public void shutdown() {
        if (task != null) task.cancel();
        task = null;
    }

    private boolean hasNullTotem(Player p) {
        for (ItemStack s : p.getInventory().getContents()) if (s != null && plugin.items().isOrb(s)) return true;
        return plugin.items().isOrb(p.getInventory().getItemInOffHand());
    }

    private void show(Player p) {
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) return;
        boolean totem = hasNullTotem(p);
        boolean cursed = !totem && plugin.cursed().isHoldingActive(p);
        if (!totem && !cursed) return;
        Darkness d = plugin.data().getDarkness(p);
        if (d == null) return;
        List<Channel> channels = d.channels();
        if (channels.isEmpty()) return;
        UUID id = p.getUniqueId();

        boolean raised = p.isUnderWater() || p.getRemainingAir() < p.getMaximumAir() || p.getVehicle() instanceof LivingEntity;
        boolean blocked = plugin.data().isLocked(id) || plugin.status().isSilenced(id);
        TextColor colour = blocked ? LOCKED : TextColor.color(d.color().asRGB());

        String text = String.valueOf(LEAD) + glyph(d, channels.get(0), id, blocked, raised)
                + (channels.size() > 1 && !cursed ? glyph(d, channels.get(1), id, blocked, raised) : String.valueOf(BLANK));
        p.sendActionBar(Component.text(text).font(FONT).color(colour).shadowColor(ShadowColor.none()));
    }

    private String glyph(Darkness d, Channel c, UUID id, boolean blocked, boolean raised) {
        String key = d.id() + ":" + c.id();
        long left = plugin.dispatcher().cooldowns().remaining(id, key);
        long total = plugin.dispatcher().cooldowns().total(id, key);
        double filled = blocked || c.isActive(id) ? 0 : left <= 0 || total <= 0 ? 1 : 1.0 - Math.min(1.0, left / (double) total);
        // only a ready ability shows a completely full bar
        int level = filled >= 1 ? STEPS : (int) Math.min(STEPS - 1, Math.floor(filled * STEPS));
        return String.valueOf((char) ((raised ? BAR_RAISED : BAR) + level));
    }
}
