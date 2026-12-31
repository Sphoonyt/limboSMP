package me.limbo.smp.darkness.wealth;

import me.limbo.smp.darkness.FluxPassive;

/** The effect lives in GoodAsGold, which every timed technique effect asks. */
public final class GoodAsGoldPassive implements FluxPassive {
    @Override public String id() { return "good_as_gold"; }
    @Override public String name() { return "Good As Gold"; }
    @Override public String description() { return "Timed technique effects against you last 2/3 as long."; }
}
