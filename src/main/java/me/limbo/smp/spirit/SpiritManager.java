package me.limbo.smp.spirit;

import com.destroystokyo.paper.profile.PlayerProfile;
import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.Darkness;
import me.limbo.smp.data.PlayerDataManager;
import me.limbo.smp.util.Msg;
import me.limbo.smp.util.ParticleUtil;
import me.limbo.smp.util.TimeUtil;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scheduler.BukkitTask;

import java.util.UUID;

/**
 * Spirit: lives, 1 to 8, starting at 5. Replaces siphoning.
 *
 *  - Dying on your own (or to anything that isn't a player) costs nothing.
 *  - Killed by a player: you lose 1 spirit (never below 1) and the killer gains it, up to 8. A killer already at 8
 *    can't hold more, so the spirit drops on the ground as a Spirit Lantern instead. At spirit 1 the spirit count
 *    can't drop, but your darkness (passives included) is locked for 48 hours (10x faster once you're back at 2+).
 *  - /withdraw turns one of your spirit into a Spirit Lantern (not at 1). Using a lantern gives one spirit, but only
 *    while you have less than 5.
 *  - Spirit sets your cooldown multiplier and how long darkness fatigue lasts (tables below).
 *  - The killed player drops their HEAD (marked with their darkness). A Spirit Lantern + that head crafts a soul.
 *  - Tab list: name, a black wisp, and the spirit number in your darkness colour.
 */
public final class SpiritManager implements Listener, CommandExecutor {
    public static final Key HUD_FONT = Key.key("limbo", "hud");
    public static final String WISP = "\uE140";

    /** Cooldown multiplier by spirit, index = spirit (1..8). */
    private static final double[] COOLDOWN = {0, 1.5, 1.4, 1.3, 1.2, 1.0, 1.0, 0.9, 0.9};
    /** Darkness fatigue length in seconds by spirit; 0 = immune. */
    private static final int[] FATIGUE_SECONDS = {0, 50, 45, 35, 30, 20, 15, 15, 0};

    private final LimboPlugin plugin;
    private final NamespacedKey craftKey;
    private final NamespacedKey cursedCraftKey;
    private BukkitTask tabTask;

    public SpiritManager(LimboPlugin plugin) {
        this.plugin = plugin;
        this.craftKey = new NamespacedKey(plugin, "spirit_soul");
        this.cursedCraftKey = new NamespacedKey(plugin, "spirit_soul_cursed");
    }

    // ------------------------------------------------------------ lifecycle

    public void start() {
        // Spirit Lantern + a marked player head = a soul (the result is filled in from the head in onPrepare)
        ShapelessRecipe r = new ShapelessRecipe(craftKey, plugin.items().createSoul(new UUID(0, 0), "Player", Bukkit.createProfile("Steve"), null));
        r.addIngredient(new RecipeChoice.ExactChoice(plugin.items().createLantern()));
        r.addIngredient(Material.PLAYER_HEAD);
        Bukkit.removeRecipe(craftKey);
        Bukkit.addRecipe(r);
        // Spirit Lantern + a cursed item = the soul of the item's owner, with their darkness as it is NOW
        java.util.List<Material> all = new java.util.ArrayList<>();
        for (Material m : Material.values()) if (m.isItem() && !m.isAir() && !m.isLegacy()) all.add(m);
        ShapelessRecipe r2 = new ShapelessRecipe(cursedCraftKey, plugin.items().createSoul(new UUID(0, 0), "Player", Bukkit.createProfile("Steve"), null));
        r2.addIngredient(new RecipeChoice.ExactChoice(plugin.items().createLantern()));
        r2.addIngredient(new RecipeChoice.MaterialChoice(all));
        Bukkit.removeRecipe(cursedCraftKey);
        Bukkit.addRecipe(r2);
        tabTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) refreshTab(p);
        }, 40L, 40L);
    }

    public void shutdown() {
        if (tabTask != null) tabTask.cancel();
        tabTask = null;
        Bukkit.removeRecipe(craftKey);
        Bukkit.removeRecipe(cursedCraftKey);
    }

    // ------------------------------------------------------------ rules

    private PlayerDataManager data() { return plugin.data(); }

    public int spirit(UUID id) { return data().getSpirit(id); }

    /** 0.9 at 7-8, 1.0 at 5-6, then 1.2 / 1.3 / 1.4 / 1.5 down to 1. */
    public double cooldownMultiplier(UUID id) {
        double m = COOLDOWN[spirit(id)];
        return plugin.fatigue().isFatigued(id) ? m * 1.5 : m; // darkness fatigue: cooldowns run 50% slower
    }

    /** How long fatigue lasts in ms for this player; -1 = immune (spirit 8). */
    public long fatigueMillis(UUID id) {
        int s = FATIGUE_SECONDS[spirit(id)];
        return s <= 0 ? -1L : s * 1000L;
    }

    public void setSpirit(UUID id, int value) {
        data().setSpirit(id, value);
        data().saveIfDirty();
        Player p = Bukkit.getPlayer(id);
        if (p != null) refreshTab(p);
    }

    // ------------------------------------------------------------ dying

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId())) return; // natural deaths cost nothing

        Darkness d = data().getDarkness(victim);
        ParticleUtil.burst(victim.getLocation().add(0, 1, 0), d != null ? d.color() : ParticleUtil.RIFT_ACCENT, 30);
        // what drops is the victim's head, still marked with their darkness (not a soul any more)
        victim.getWorld().dropItemNaturally(victim.getLocation(), plugin.items().createHead(victim, d));

        UUID vid = victim.getUniqueId(), kid = killer.getUniqueId();
        int vs = spirit(vid);
        if (vs <= PlayerDataManager.SPIRIT_MIN) {
            // nothing left to take, but the darkness goes
            long ms = (long) (plugin.getConfig().getDouble("spirit.lock-hours", 48) * 3_600_000L);
            data().lock(vid, ms);
            data().saveIfDirty();
            Msg.send(victim, "<dark_red>You died to a player at <white>1<dark_red> spirit. <gray>Your darkness, passives included, is locked for <white>"
                    + TimeUtil.format(ms) + "<gray>. Get back to 2 spirit or more and it runs 10x faster.");
            return;
        }
        setSpirit(vid, vs - 1);
        Msg.send(victim, "<gray>You lost <white>1<gray> spirit. You have <white>" + (vs - 1) + "<gray>.");
        if (spirit(kid) < PlayerDataManager.SPIRIT_MAX) {
            setSpirit(kid, spirit(kid) + 1);
            Msg.send(killer, "<gray>You took <white>1<gray> spirit. You have <white>" + spirit(kid) + "<gray>.");
        } else {
            // a killer already at 8 can't hold more: it drops as a lantern
            victim.getWorld().dropItemNaturally(victim.getLocation(), plugin.items().createLantern());
            Msg.send(killer, "<gray>You are at full spirit, so it fell out as a <white>Spirit Lantern<gray>.");
        }
    }

    // ------------------------------------------------------------ Spirit Lanterns

    @EventHandler(priority = EventPriority.HIGH)
    public void onLanternUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        EquipmentSlot hand = e.getHand();
        if (hand == null) return;
        ItemStack item = hand == EquipmentSlot.HAND ? p.getInventory().getItemInMainHand() : p.getInventory().getItemInOffHand();
        if (!plugin.items().isLantern(item)) return;
        e.setCancelled(true);

        int max = plugin.getConfig().getInt("spirit.lantern-max", 5);
        int now = spirit(p.getUniqueId());
        if (now >= max) {
            Msg.send(p, "<gray>Spirit Lanterns can only take you up to <white>" + max + "<gray> spirit.");
            return;
        }
        if (p.getGameMode() != GameMode.CREATIVE) item.setAmount(item.getAmount() - 1);
        setSpirit(p.getUniqueId(), now + 1);
        Darkness d = data().getDarkness(p);
        ParticleUtil.burst(p.getLocation().add(0, 1, 0), d != null ? d.color() : ParticleUtil.RIFT_ACCENT, 40);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, 1f, 0.8f);
        Msg.send(p, "<#6fe3ff>You take in the spirit. <gray>Spirit: <white>" + (now + 1));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (plugin.items().isLantern(e.getItemInHand())) e.setCancelled(true);
    }

    // ------------------------------------------------------------ /withdraw

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
        int now = spirit(p.getUniqueId());
        if (now <= PlayerDataManager.SPIRIT_MIN) {
            Msg.send(p, "<red>You can't withdraw your last spirit.");
            return true;
        }
        setSpirit(p.getUniqueId(), now - 1);
        plugin.items().give(p, plugin.items().createLantern());
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1f, 1.2f);
        Msg.send(p, "<gray>You withdrew <white>1<gray> spirit into a <#6fe3ff>Spirit Lantern<gray>. Spirit: <white>" + (now - 1));
        return true;
    }

    // ------------------------------------------------------------ souls: lantern + head

    @EventHandler
    public void onPrepare(PrepareItemCraftEvent e) {
        Recipe r = e.getRecipe();
        if (r instanceof Keyed ck && ck.getKey().equals(cursedCraftKey)) {
            ItemStack cursedItem = null;
            for (ItemStack s : e.getInventory().getMatrix()) if (plugin.cursed().isCursed(s)) cursedItem = s;
            UUID owner = cursedItem == null ? null : plugin.cursed().owner(cursedItem);
            if (owner == null) { e.getInventory().setResult(null); return; }
            String name = plugin.cursed().ownerName(cursedItem);
            String did = plugin.data().getDarknessId(owner); // their darkness right now, not when the item was dropped
            Darkness nd = did == null ? null : plugin.registry().get(did);
            PlayerProfile prof = Bukkit.createProfile(owner, name);
            e.getInventory().setResult(plugin.items().createSoul(owner, name != null ? name : "Unknown", prof, nd));
            return;
        }
        if (!(r instanceof Keyed k) || !k.getKey().equals(craftKey)) return;
        ItemStack head = null;
        for (ItemStack s : e.getInventory().getMatrix()) if (plugin.items().isMarkedHead(s)) head = s;
        if (head == null || !(head.getItemMeta() instanceof SkullMeta sm) || sm.getPlayerProfile() == null) {
            e.getInventory().setResult(null); // only a head that came from a killed player works
            return;
        }
        PlayerProfile pp = sm.getPlayerProfile();
        String did = plugin.items().headDarknessId(head);
        Darkness d = did == null ? null : plugin.registry().get(did);
        e.getInventory().setResult(plugin.items().createSoul(pp.getId() != null ? pp.getId() : new UUID(0, 0),
                pp.getName() != null ? pp.getName() : "Unknown", pp, d));
    }

    // ------------------------------------------------------------ tab list:  <name> <black wisp> <number>

    @EventHandler
    public void onJoin(PlayerJoinEvent e) { refreshTab(e.getPlayer()); }

    public void refreshTab(Player p) {
        Darkness d = data().getDarkness(p);
        TextColor col = d != null ? TextColor.color(d.color().getRed(), d.color().getGreen(), d.color().getBlue()) : NamedTextColor.GRAY;
        p.playerListName(Component.text(p.getName())
                .append(Component.text(" "))
                .append(Component.text(WISP).font(HUD_FONT).color(NamedTextColor.WHITE))
                .append(Component.text(" "))
                .append(Component.text(String.valueOf(spirit(p.getUniqueId())), col)));
    }
}
