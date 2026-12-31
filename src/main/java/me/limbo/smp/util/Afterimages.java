package me.limbo.smp.util;

import me.limbo.smp.LimboPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Coloured, translucent player-shaped ghosts: six tinted boxes (limbo:effects/ghost) as item displays.
 * No dependency needed; the colour is any RGB, passed through custom_model_data.
 */
public final class Afterimages {
    private static final String TAG = "limbo_ghost";

    /** part = centre (x, y, z) from the feet facing +Z, then size. */
    private static final float[][] PARTS = {
            {0f, 1.64f, 0f, 0.47f, 0.47f, 0.47f},       // head
            {0f, 1.05f, 0f, 0.47f, 0.70f, 0.235f},      // body
            {-0.355f, 1.05f, 0f, 0.235f, 0.70f, 0.235f},
            {0.355f, 1.05f, 0f, 0.235f, 0.70f, 0.235f},
            {-0.12f, 0.35f, 0f, 0.235f, 0.70f, 0.235f},
            {0.12f, 0.35f, 0f, 0.235f, 0.70f, 0.235f}};

    private Afterimages() {}

    public static void spawn(Location feet, boolean sneaking, Color color, int ticks) {
        World w = feet.getWorld();
        if (w == null) return;
        Location base = feet.clone();
        float yaw = (float) Math.toRadians(-feet.getYaw());
        base.setYaw(0f);
        base.setPitch(0f);
        Quaternionf turn = new Quaternionf().rotateY(yaw);

        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta m = item.getItemMeta();
        m.setItemModel(NamespacedKey.fromString("limbo:effects/ghost"));
        CustomModelDataComponent cmd = m.getCustomModelDataComponent();
        cmd.setColors(List.of(color));
        m.setCustomModelDataComponent(cmd);
        item.setItemMeta(m);

        List<ItemDisplay> parts = new ArrayList<>(PARTS.length);
        for (float[] p : PARTS) {
            Vector3f offset = turn.transform(new Vector3f(p[0], p[1] - (sneaking ? 0.2f : 0f), p[2]));
            parts.add(w.spawn(base, ItemDisplay.class, d -> {
                d.setItemStack(item);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setTransformation(new Transformation(offset, turn, new Vector3f(p[3], p[4], p[5]), new Quaternionf()));
                d.setBrightness(new Display.Brightness(15, 15));
                d.setPersistent(false);
                d.addScoreboardTag(TAG);
            }));
        }
        Bukkit.getScheduler().runTaskLater(LimboPlugin.get(), () -> parts.forEach(FlatFx::remove), ticks);
    }

    /** Removes leftovers after a reload. */
    public static void purge() {
        for (World w : Bukkit.getWorlds()) {
            for (ItemDisplay d : w.getEntitiesByClass(ItemDisplay.class)) {
                if (d.getScoreboardTags().contains(TAG)) d.remove();
            }
        }
    }
}
