package me.limbo.smp.darkness.wealth;

import me.limbo.smp.darkness.Passive;
import me.limbo.smp.util.EffectUtil;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

public final class FavorPassive implements Passive {
    @Override public String id() { return "favor"; }
    @Override public String name() { return "Favor"; }
    @Override public String description() { return "Permanent Hero of the Village V."; }

    @Override public void onActivate(Player p) { EffectUtil.pulse(p, PotionEffectType.HERO_OF_THE_VILLAGE, 4, true); }
    @Override public void onTick(Player p) { EffectUtil.pulse(p, PotionEffectType.HERO_OF_THE_VILLAGE, 4); }
    @Override public void onDeactivate(Player p) { EffectUtil.removePulse(p, PotionEffectType.HERO_OF_THE_VILLAGE, 4); }
}
