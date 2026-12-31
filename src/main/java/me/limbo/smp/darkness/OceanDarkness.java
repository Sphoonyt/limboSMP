package me.limbo.smp.darkness;

import me.limbo.smp.darkness.ocean.*;
import org.bukkit.Color;

/** Ocean - tides and pressure. Deep blue. */
public final class OceanDarkness extends Darkness {
    public static final String ID = "ocean";
    public static final Color COLOR = Color.fromRGB(35, 85, 215);

    public OceanDarkness() {
        super(ID, "Ocean", "Tides, pressure, the deep.", COLOR);
        addPassive(new ConduitPassive());
        addFluxPassive(new AquaticPassive());
        addFluxPassive(new FlowingHits());
        addChannel(new Raindrops()); // R
        addChannel(new WaveRider()); // L
    }
}
