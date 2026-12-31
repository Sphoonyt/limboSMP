package me.limbo.smp.darkness;

import me.limbo.smp.darkness.wealth.*;
import org.bukkit.Color;

/** Wealth - fortune and risk. Green. */
public final class WealthDarkness extends Darkness {
    public static final String ID = "wealth";
    public static final Color COLOR = Color.fromRGB(90, 225, 110);

    public WealthDarkness() {
        super(ID, "Wealth", "Fortune, favour, high stakes.", COLOR);
        addPassive(new FavorPassive());
        addFluxPassive(new PassiveIncome());
        addFluxPassive(new GoodAsGoldPassive());
        addChannel(new SlotMachine()); // H
        addChannel(new Investment());  // R
    }
}
