package me.limbo.smp.item;

import me.limbo.smp.LimboPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.Keyed;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Cursed items. Any item can be cursed: craft the item with an echo shard, a diamond and a book (shapeless) and you get a
 * cursed version of it, named after you ("Ghostmer_'s cursed Iron Ingot"). It can't be turned back, and it loses all of
 * its normal use: it can't be placed, eaten, worn, or used as a tool/weapon.
 * Holding one (main hand or offhand) lets you use your FIRST channel at double cooldown, like a stand-in for the null
 * totem. A Spirit Lantern + a cursed item crafts the owner's soul (SpiritManager), using their CURRENT darkness.
 */
public final class CursedItems implements Listener {
    private final LimboPlugin plugin;
    private final NamespacedKey ownerKey;
    private final NamespacedKey ownerNameKey;
    private final NamespacedKey craftKey;

    public CursedItems(LimboPlugin plugin) {
        this.plugin = plugin;
        this.ownerKey = new NamespacedKey(plugin, "cursed_owner");
        this.ownerNameKey = new NamespacedKey(plugin, "cursed_owner_name");
        this.craftKey = new NamespacedKey(plugin, "cursed_craft");
    }

    // ------------------------------------------------------------ lifecycle (kept for the plugin's enable/disable)

    public void load() {}
    public void save() {}

    public void start() {
        List<Material> all = new ArrayList<>();
        for (Material m : Material.values()) if (m.isItem() && !m.isAir() && !m.isLegacy()) all.add(m);
        ShapelessRecipe r = new ShapelessRecipe(craftKey, new ItemStack(Material.ECHO_SHARD));
        r.addIngredient(Material.ECHO_SHARD);
        r.addIngredient(Material.DIAMOND);
        r.addIngredient(Material.BOOK);
        r.addIngredient(new RecipeChoice.MaterialChoice(all)); // the item to curse (the result is built in onPrepare)
        Bukkit.removeRecipe(craftKey);
        Bukkit.addRecipe(r);
    }

    public void shutdown() { Bukkit.removeRecipe(craftKey); }

    public boolean enabled() { return plugin.getConfig().getBoolean("cursed-items.enabled", true); }

    // ------------------------------------------------------------ queries

    public boolean isCursed(ItemStack s) {
        return s != null && !s.getType().isAir() && s.hasItemMeta()
                && s.getItemMeta().getPersistentDataContainer().has(ownerKey, PersistentDataType.STRING);
    }

    /** Active = a cursed item (kept under this name for the input code). */
    public boolean isActive(ItemStack s) { return enabled() && isCursed(s); }

    public boolean isHoldingActive(Player p) {
        return isActive(p.getInventory().getItemInMainHand()) || isActive(p.getInventory().getItemInOffHand());
    }

    public UUID owner(ItemStack s) {
        if (!isCursed(s)) return null;
        try { return UUID.fromString(s.getItemMeta().getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING)); }
        catch (IllegalArgumentException e) { return null; }
    }

    public String ownerName(ItemStack s) {
        if (!isCursed(s)) return null;
        return s.getItemMeta().getPersistentDataContainer().get(ownerNameKey, PersistentDataType.STRING);
    }

    /** Spirit Lantern recipes may use a cursed item (SpiritManager reads the owner from it). */
    public boolean isCursedCraftKey(Recipe r) { return r instanceof Keyed k && k.getKey().equals(craftKey); }

    // ------------------------------------------------------------ making one

    public ItemStack curse(ItemStack base, Player owner) {
        ItemStack it = new ItemStack(base.getType(), 1);
        ItemMeta m = it.getItemMeta();
        var pdc = m.getPersistentDataContainer();
        pdc.set(ownerKey, PersistentDataType.STRING, owner.getUniqueId().toString());
        pdc.set(ownerNameKey, PersistentDataType.STRING, owner.getName());
        m.itemName(Component.text(owner.getName() + "'s cursed ", TextColor.color(0x9b59ff))
                .append(Component.translatable(base.getType().translationKey(), NamedTextColor.WHITE))
                .decoration(TextDecoration.ITALIC, false));
        m.lore(List.of(Component.text("Hold it to use your first ability,", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.text("at double cooldown. It can't be uncursed.", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        m.setEnchantmentGlintOverride(true);
        it.setItemMeta(m);
        return it;
    }

    @EventHandler
    public void onPrepare(PrepareItemCraftEvent e) {
        if (e.getInventory().getMatrix() == null) return;
        Recipe r = e.getRecipe();
        boolean ours = isCursedCraftKey(r);
        // a cursed item can't be used as an ingredient in anything (except the soul recipe, handled by SpiritManager)
        if (!ours) {
            boolean soul = r instanceof Keyed k && k.getKey().getKey().equals("spirit_soul_cursed");
            if (!soul) for (ItemStack s : e.getInventory().getMatrix()) if (isCursed(s)) { e.getInventory().setResult(null); return; }
            return;
        }
        boolean shard = false, diamond = false, book = false;
        ItemStack target = null;
        for (ItemStack s : e.getInventory().getMatrix()) {
            if (s == null || s.getType().isAir()) continue;
            if (!shard && s.getType() == Material.ECHO_SHARD) { shard = true; continue; }
            if (!diamond && s.getType() == Material.DIAMOND) { diamond = true; continue; }
            if (!book && s.getType() == Material.BOOK) { book = true; continue; }
            target = s;
        }
        boolean ok = shard && diamond && book && target != null && !isCursed(target)
                && !plugin.items().isPluginItem(target) && e.getView().getPlayer() instanceof Player;
        if (!ok) { e.getInventory().setResult(null); return; }
        e.getInventory().setResult(curse(target, (Player) e.getView().getPlayer()));
    }

    // ------------------------------------------------------------ a cursed item has no normal function

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        ItemStack s = e.getItem();
        if (!isCursed(s)) return;
        // the event still reaches the ability input code; only the item's own behaviour is switched off
        e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) { if (isCursed(e.getItemInHand())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onEat(PlayerItemConsumeEvent e) { if (isCursed(e.getItem())) e.setCancelled(true); }

    /** Swinging it does fist damage, whatever the item was. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (e.getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (e.getDamager() instanceof Player p && isCursed(p.getInventory().getItemInMainHand())) e.setDamage(Math.min(e.getDamage(), 1.0));
    }

    /** Can't be worn. */
    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (e.getView().getTopInventory().getType() != InventoryType.CRAFTING && e.getView().getTopInventory().getType() != InventoryType.CREATIVE) return;
        if (e.getSlotType() == org.bukkit.event.inventory.InventoryType.SlotType.ARMOR && isCursed(e.getCursor())) e.setCancelled(true);
        if (e.isShiftClick() && isCursed(e.getCurrentItem())) {
            Material t = e.getCurrentItem().getType();
            String n = t.name();
            if (n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS") || t == Material.ELYTRA) e.setCancelled(true);
        }
    }
}
