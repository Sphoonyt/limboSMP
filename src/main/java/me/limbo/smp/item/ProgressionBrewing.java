package me.limbo.smp.item;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.progress.Unlocks;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

/** Until the first progression ends (Nether still sealed): redstone / gunpowder on strength and speed potions. */
public final class ProgressionBrewing implements Listener {
    private final LimboPlugin plugin;
    private final NamespacedKey extend, splash;

    public ProgressionBrewing(LimboPlugin plugin) {
        this.plugin = plugin;
        this.extend = register("potion_extend", Material.REDSTONE, Material.POTION, Material.SPLASH_POTION);
        this.splash = register("potion_splash", Material.GUNPOWDER, Material.POTION);
    }

    private NamespacedKey register(String name, Material reagent, Material... bottles) {
        NamespacedKey key = new NamespacedKey(plugin, name);
        ShapelessRecipe r = new ShapelessRecipe(key, new ItemStack(Material.POTION));
        r.addIngredient(new RecipeChoice.MaterialChoice(bottles));
        r.addIngredient(reagent);
        Bukkit.removeRecipe(key);
        Bukkit.addRecipe(r);
        return key;
    }

    private boolean ours(Recipe r) {
        return r instanceof Keyed k && (k.getKey().equals(extend) || k.getKey().equals(splash));
    }

    @EventHandler
    public void onPrepare(PrepareItemCraftEvent e) {
        Recipe r = e.getRecipe();
        if (!ours(r)) return;
        ItemStack result = null;
        if (!plugin.unlocks().isUnlocked(Unlocks.Feature.NETHER)) {
            for (ItemStack it : e.getInventory().getMatrix()) {
                if (it != null && it.getItemMeta() instanceof PotionMeta) {
                    result = brew(it, ((Keyed) r).getKey().equals(splash));
                }
            }
        }
        e.getInventory().setResult(result);
    }

    /** The automatic crafter gets no say. */
    @EventHandler(ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent e) {
        if (ours(e.getRecipe())) e.setCancelled(true);
    }

    private ItemStack brew(ItemStack in, boolean toSplash) {
        PotionMeta meta = (PotionMeta) in.getItemMeta();
        PotionType type = meta.getBasePotionType();
        if (type == null || meta.hasCustomEffects()) return null;
        boolean strength = type == PotionType.STRENGTH || type == PotionType.LONG_STRENGTH || type == PotionType.STRONG_STRENGTH;
        boolean speed = type == PotionType.SWIFTNESS || type == PotionType.LONG_SWIFTNESS || type == PotionType.STRONG_SWIFTNESS;
        if (!strength && !speed) return null;
        ItemStack out = new ItemStack(toSplash ? Material.SPLASH_POTION : in.getType());
        PotionMeta om = (PotionMeta) out.getItemMeta();
        if (!toSplash) { // redstone only lengthens a plain one, as in a brewing stand
            if (type == PotionType.STRENGTH) type = PotionType.LONG_STRENGTH;
            else if (type == PotionType.SWIFTNESS) type = PotionType.LONG_SWIFTNESS;
            else return null;
        }
        om.setBasePotionType(type);
        out.setItemMeta(om);
        return out;
    }
}
