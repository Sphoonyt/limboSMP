package me.limbo.smp.darkness.ocean;

import me.limbo.smp.darkness.Passive;
import me.limbo.smp.util.EffectUtil;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

public final class ConduitPassive implements Passive {
    @Override public String id() { return "conduit_power"; }
    @Override public String name() { return "Conduit Power"; }
    @Override public String description() { return "Permanent conduit power."; }

    @Override public void onActivate(Player p) { EffectUtil.pulse(p, PotionEffectType.CONDUIT_POWER, 0, true); }
    @Override public void onTick(Player p) { EffectUtil.pulse(p, PotionEffectType.CONDUIT_POWER, 0); }
    @Override public void onDeactivate(Player p) { EffectUtil.removePulse(p, PotionEffectType.CONDUIT_POWER, 0); }
}
