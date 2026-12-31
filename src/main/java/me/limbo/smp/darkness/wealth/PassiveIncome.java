package me.limbo.smp.darkness.wealth;

import me.limbo.smp.darkness.FluxPassive;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

import java.util.*;

/** Every worn armor piece mends 2 durability every 3 seconds. */
public final class PassiveIncome implements FluxPassive {
    private final Map<UUID, Long> next = new HashMap<>();

    @Override public String id() { return "passive_income"; }
    @Override public String name() { return "Passive Income"; }
    @Override public String description() { return "Your armor slowly mends itself."; }

    @Override
    public void onTick(Player p) {
        long now = System.currentTimeMillis();
        Long due = next.get(p.getUniqueId());
        if (due == null) { next.put(p.getUniqueId(), now + 3000L); return; }
        if (now < due) return;
        next.put(p.getUniqueId(), now + 3000L);
        ItemStack[] armor = p.getInventory().getArmorContents();
        boolean changed = false;
        for (ItemStack it : armor) {
            if (it == null || !it.hasItemMeta() || !(it.getItemMeta() instanceof Damageable m) || m.getDamage() <= 0) continue;
            m.setDamage(Math.max(0, m.getDamage() - 2));
            it.setItemMeta(m);
            changed = true;
        }
        if (changed) p.getInventory().setArmorContents(armor);
    }

    @Override public void onDeactivate(Player p) { next.remove(p.getUniqueId()); }
}
