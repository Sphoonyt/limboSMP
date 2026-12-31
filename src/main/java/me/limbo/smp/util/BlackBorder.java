package me.limbo.smp.util;

import me.limbo.smp.LimboPlugin;
import org.bukkit.*;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/**
 * A solid black wall on the world border. A shader alone can't do it: the border is drawn additively, so black
 * adds nothing. Instead each player gets up to four black planes (only they can see them), one per nearby edge.
 * The entity stays beside the player so it is always tracked, and the plane is offset out to the edge.
 */
public final class BlackBorder {
    private static final double RANGE = 224, HEIGHT = 512, MAX_LENGTH = 1024;

    private record Wall(ItemDisplay display, Location anchor, double edge, double size) {}

    private final LimboPlugin plugin;
    private final Map<UUID, Wall[]> walls = new HashMap<>();
    private BukkitTask task;

    public BlackBorder(LimboPlugin plugin) { this.plugin = plugin; }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            walls.entrySet().removeIf(e -> {
                if (Bukkit.getPlayer(e.getKey()) != null) return false;
                for (Wall w : e.getValue()) if (w != null) w.display.remove();
                return true;
            });
            Bukkit.getOnlinePlayers().forEach(this::update);
        }, 10L, 5L);
    }

    public void shutdown() {
        if (task != null) task.cancel();
        walls.values().forEach(a -> { for (Wall w : a) if (w != null) w.display.remove(); });
        walls.clear();
    }

    private void update(Player p) {
        Wall[] mine = walls.computeIfAbsent(p.getUniqueId(), k -> new Wall[4]);
        WorldBorder b = p.getWorld().getWorldBorder();
        double half = b.getSize() / 2, cx = b.getCenter().getX(), cz = b.getCenter().getZ();
        Location at = p.getLocation();
        for (int i = 0; i < 4; i++) {
            boolean alongZ = i < 2; // edges 0/1 are x = const, 2/3 are z = const
            double sign = i % 2 == 0 ? -1 : 1;
            double edge = (alongZ ? cx : cz) + sign * (half - 0.02);
            double dist = Math.abs((alongZ ? at.getX() : at.getZ()) - edge);
            Wall w = mine[i];
            if (dist > RANGE) {
                if (w != null) { w.display.remove(); mine[i] = null; }
                continue;
            }
            if (w != null && w.display.isValid() && w.display.getWorld() == p.getWorld() && w.edge == edge
                    && w.size == b.getSize() && w.anchor.distanceSquared(at) < 256) continue;
            if (w != null) w.display.remove();
            mine[i] = build(p, alongZ, edge, alongZ ? cz : cx, half, b.getSize());
        }
    }

    private Wall build(Player p, boolean alongZ, double edge, double middle, double half, double size) {
        Location anchor = p.getLocation();
        anchor.setYaw(0f);
        anchor.setPitch(0f);
        double length = Math.min(size, MAX_LENGTH);
        double along = alongZ ? anchor.getZ() : anchor.getX();
        along = Math.max(middle - half + length / 2, Math.min(middle + half - length / 2, along));
        Vector3f offset = new Vector3f(
                (float) ((alongZ ? edge : along) - anchor.getX()), 0f,
                (float) ((alongZ ? along : edge) - anchor.getZ()));
        Quaternionf turn = alongZ ? new Quaternionf().rotateY((float) (Math.PI / 2)) : new Quaternionf();
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta m = item.getItemMeta();
        m.setItemModel(NamespacedKey.fromString("limbo:effects/black_wall"));
        item.setItemMeta(m);
        float len = (float) length;
        ItemDisplay d = p.getWorld().spawn(anchor, ItemDisplay.class, e -> {
            e.setVisibleByDefault(false);
            e.setItemStack(item);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setTransformation(new org.bukkit.util.Transformation(offset, turn,
                    new Vector3f(len, (float) HEIGHT, 1f), new Quaternionf()));
            e.setBrightness(new Display.Brightness(0, 0));
            e.setViewRange(16f);
            e.setPersistent(false);
        });
        p.showEntity(plugin, d);
        return new Wall(d, anchor, edge, size);
    }
}
