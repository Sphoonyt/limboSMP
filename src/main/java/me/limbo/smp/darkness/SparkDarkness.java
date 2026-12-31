package me.limbo.smp.darkness;

import me.limbo.smp.darkness.spark.*;
import org.bukkit.Color;

/** Spark - lightning and fire. Yellow / gold. */
public final class SparkDarkness extends Darkness {
    public static final String ID = "spark";
    public static final Color COLOR = Color.fromRGB(255, 200, 35);

    public SparkDarkness() {
        super(ID, "Spark", "Lightning, fire, sudden violence.", COLOR);
        addPassive(new FireResistancePassive());
        ShockingStrike strike = new ShockingStrike();
        addFluxPassive(strike);
        addFluxPassive(new ElectricRim());
        addChannel(new VoltDrill(strike)); // R
        addChannel(new Sunstorm(strike));  // L
    }
}
