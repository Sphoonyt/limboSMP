package me.limbo.smp.command;

import me.limbo.smp.LimboPlugin;
import me.limbo.smp.darkness.Channel;
import me.limbo.smp.darkness.Darkness;
import me.limbo.smp.util.Msg;
import me.limbo.smp.util.ParticleUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** The newer /limbo subcommands: player info and fun ones, plus moderation and testing tools. */
final class ExtraCommands {
    static final List<String> PLAYER = List.of("info", "techniques", "cooldowns", "flex", "spin", "oracle");
    static final List<String> ADMIN = List.of("peek", "stats", "swap", "shuffle", "trial", "heal", "nocooldown");

    private static final List<String> ORACLE = List.of(
            "The Limbo says yes.", "The Limbo says no.", "Ask again when you have more spirit.",
            "Your hollow is unsure.", "Certainly, and you will regret it.", "Not while they are watching.",
            "Trust the one behind you. Or don't.", "The rift already knows.");

    private final LimboPlugin plugin;
    private final Map<String, Long> recent = new HashMap<>();
    /** players on a temporary technique -> what they go back to */
    private final Map<UUID, String> trials = new HashMap<>();

    ExtraCommands(LimboPlugin plugin) { this.plugin = plugin; }

    private boolean ready(Player p, String what, int seconds) {
        long now = System.currentTimeMillis();
        String key = p.getUniqueId() + what;
        if (recent.getOrDefault(key, 0L) > now) { Msg.send(p, "<gray>Give it a moment."); return false; }
        recent.put(key, now + seconds * 1000L);
        return true;
    }

    private static TextColor colour(Darkness d) { return TextColor.color(d.color().asRGB()); }

    private Player find(CommandSender s, String name) {
        Player t = Bukkit.getPlayerExact(name);
        if (t == null) Msg.send(s, "<red>Player not online: " + Msg.esc(name));
        return t;
    }

    private void give(Player t, String techniqueId) {
        plugin.data().setDarkness(t.getUniqueId(), techniqueId);
        plugin.data().saveIfDirty();
        plugin.items().syncTotems(t);
        Msg.send(t, "<gray>Your technique is now <white>" + plugin.registry().get(techniqueId).displayName());
    }

    /** @return false if the subcommand isn't one of these */
    boolean run(CommandSender s, String sub, String[] a) {
        Player self = s instanceof Player p ? p : null;
        switch (sub) {
            case "techniques" -> {
                for (Darkness d : plugin.registry().all()) {
                    s.sendMessage(Component.text(d.displayName(), colour(d))
                            .append(Component.text(" - " + d.description(), TextColor.color(0xAAAAAA))));
                }
                Msg.send(s, "<gray>/limbo info <technique> for details.");
            }
            case "cooldowns" -> {
                if (self == null) return true;
                Darkness d = plugin.data().getDarkness(self);
                if (d == null) return true;
                for (Channel c : d.channels()) {
                    long left = plugin.dispatcher().cooldowns().remaining(self.getUniqueId(), d.id() + ":" + c.id());
                    Msg.send(s, "<white>" + c.name() + " <gray>" + (c.isActive(self.getUniqueId()) ? "active"
                            : left > 0 ? (left + 999) / 1000 + "s" : "<green>ready"));
                }
            }
            case "flex" -> {
                if (self == null || !ready(self, "flex", 30)) return true;
                Darkness d = plugin.data().getDarkness(self);
                if (d == null) return true;
                ParticleUtil.burst(self.getLocation().add(0, 1, 0), d.color(), 80);
                self.getWorld().playSound(self.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
                for (Player o : self.getWorld().getPlayers()) {
                    if (o.getLocation().distanceSquared(self.getLocation()) > 40 * 40) continue;
                    o.sendMessage(Component.text(self.getName() + " shows off their ", TextColor.color(0xAAAAAA))
                            .append(Component.text(d.displayName() + " Technique", colour(d))));
                }
            }
            case "spin" -> { // for fun only: nothing changes
                if (self == null || !ready(self, "spin", 15)) return true;
                List<Darkness> all = plugin.registry().all();
                new BukkitRunnable() {
                    int n = 0;
                    @Override public void run() {
                        Darkness d = all.get(ThreadLocalRandom.current().nextInt(all.size()));
                        boolean last = ++n >= 14;
                        self.showTitle(Title.title(Component.text(d.displayName().toUpperCase(), colour(d)),
                                Component.text(last ? "just for fun" : ""),
                                Title.Times.times(Duration.ZERO, Duration.ofMillis(last ? 1500 : 300), Duration.ZERO)));
                        self.playSound(self.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 0.8f + n * 0.08f);
                        if (last || !self.isOnline()) cancel();
                    }
                }.runTaskTimer(plugin, 0L, 3L);
            }
            case "oracle" -> {
                if (self == null || !ready(self, "oracle", 5)) return true;
                Msg.send(self, "<#9b59ff><italic>" + ORACLE.get(ThreadLocalRandom.current().nextInt(ORACLE.size())));
                self.playSound(self.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.6f);
            }
            case "peek" -> {
                if (a.length < 2) { Msg.send(s, "<gray>/limbo peek <player>"); return true; }
                Player t = find(s, a[1]); if (t == null) return true;
                UUID id = t.getUniqueId();
                Darkness d = plugin.data().getDarkness(t);
                Msg.send(s, "<white>" + Msg.esc(t.getName()) + "<gray>: " + (d == null ? "no technique" : d.displayName())
                        + ", spirit " + plugin.spirit().spirit(id)
                        + ", fatigue " + plugin.fatigue().remainingMillis(id) / 1000 + "s"
                        + ", locked " + plugin.data().lockRemaining(id) / 60000 + "m"
                        + ", rerolls " + plugin.data().getRerolls(id));
                if (d != null) for (Channel c : d.channels()) {
                    Msg.send(s, "<gray>  " + c.name() + ": " + plugin.dispatcher().cooldowns().remaining(id, d.id() + ":" + c.id()) / 1000 + "s");
                }
            }
            case "stats" -> {
                Map<String, List<String>> by = new LinkedHashMap<>();
                plugin.registry().all().forEach(d -> by.put(d.id(), new ArrayList<>()));
                for (Player t : Bukkit.getOnlinePlayers()) {
                    Darkness d = plugin.data().getDarkness(t);
                    if (d != null) by.get(d.id()).add(t.getName());
                }
                by.forEach((id, names) -> Msg.send(s, "<white>" + plugin.registry().get(id).displayName() + " <gray>("
                        + names.size() + ") " + Msg.esc(String.join(", ", names))));
            }
            case "swap" -> {
                if (a.length < 3) { Msg.send(s, "<gray>/limbo swap <player> <player>"); return true; }
                Player x = find(s, a[1]), y = find(s, a[2]);
                if (x == null || y == null) return true;
                Darkness dx = plugin.data().getDarkness(x), dy = plugin.data().getDarkness(y);
                if (dx == null || dy == null) { Msg.send(s, "<red>Both need a technique."); return true; }
                give(x, dy.id());
                give(y, dx.id());
                Msg.send(s, "<gray>Swapped.");
            }
            case "shuffle" -> { // an even spread across everyone online
                List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
                players.removeIf(t -> t.getGameMode() == GameMode.SPECTATOR);
                Collections.shuffle(players);
                List<String> ids = plugin.registry().ids();
                Collections.shuffle(ids);
                for (int i = 0; i < players.size(); i++) give(players.get(i), ids.get(i % ids.size()));
                Msg.send(s, "<gray>Dealt techniques evenly to " + players.size() + " players.");
            }
            case "trial" -> {
                if (a.length < 3) { Msg.send(s, "<gray>/limbo trial <player> <technique> [seconds]"); return true; }
                Player t = find(s, a[1]); if (t == null) return true;
                Darkness d = plugin.registry().get(a[2]);
                if (d == null) { Msg.send(s, "<red>Unknown technique."); return true; }
                int secs = 60;
                if (a.length > 3) try { secs = Math.max(5, Math.min(3600, Integer.parseInt(a[3]))); }
                catch (NumberFormatException e) { Msg.send(s, "<red>Bad number."); return true; }
                UUID id = t.getUniqueId();
                if (trials.containsKey(id)) { Msg.send(s, "<red>They are already on a trial."); return true; }
                if (plugin.data().getDarknessId(id) == null) { Msg.send(s, "<red>They have no technique yet."); return true; }
                trials.put(id, plugin.data().getDarknessId(id));
                give(t, d.id());
                Bukkit.getScheduler().runTaskLater(plugin, () -> endTrial(id), secs * 20L);
                Msg.send(s, "<gray>" + d.displayName() + " trial for " + secs + "s.");
            }
            case "heal" -> {
                Player t = a.length > 1 ? find(s, a[1]) : self;
                if (t == null) return true;
                var max = t.getAttribute(Attribute.MAX_HEALTH);
                if (max != null) t.setHealth(max.getValue());
                t.setFoodLevel(20);
                t.setSaturation(20f);
                t.setFireTicks(0);
                reset(t);
                Msg.send(s, "<gray>Healed and refreshed " + Msg.esc(t.getName()));
            }
            case "nocooldown" -> {
                Player t = a.length > 1 ? find(s, a[1]) : self;
                if (t == null) return true;
                boolean on = plugin.dispatcher().toggleFree(t.getUniqueId());
                if (on) reset(t);
                Msg.send(s, "<gray>No cooldowns for " + Msg.esc(t.getName()) + ": " + (on ? "<green>on" : "<red>off"));
            }
            default -> { return false; }
        }
        return true;
    }

    void reset(Player t) {
        plugin.dispatcher().cooldowns().clear(t.getUniqueId());
        plugin.registry().all().forEach(d -> d.channels().forEach(c -> c.onCooldownReset(t.getUniqueId())));
        plugin.fatigue().clear(t.getUniqueId());
    }

    private void endTrial(UUID id) {
        String back = trials.remove(id);
        if (back == null) return;
        plugin.data().setDarkness(id, back);
        plugin.data().saveIfDirty();
        Player t = Bukkit.getPlayer(id);
        if (t == null) return;
        plugin.items().syncTotems(t);
        Msg.send(t, "<gray>Your trial is over.");
    }

    void endAllTrials() {
        for (UUID id : new ArrayList<>(trials.keySet())) endTrial(id);
    }
}
