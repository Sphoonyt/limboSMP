package me.limbo.smp.darkness;

import me.limbo.smp.darkness.entropy.DisruptionPassive;
import me.limbo.smp.darkness.entropy.Enchain;
import me.limbo.smp.darkness.entropy.BlackFlash;
import me.limbo.smp.darkness.entropy.SpinecutterFlux;
import me.limbo.smp.darkness.entropy.StrengthPassive;
import org.bukkit.Color;

/** Entropy - decay, disorder, disruption. Dark crimson red. */
public final class EntropyDarkness extends Darkness {
    public static final String ID = "entropy";
    public static final Color COLOR = Color.fromRGB(150, 20, 40);

    public EntropyDarkness() {
        super(ID, "Entropy", "Decay, disorder, disruption.", COLOR);
        addPassive(new StrengthPassive());
        addFluxPassive(new DisruptionPassive());
        addFluxPassive(new SpinecutterFlux());
        addChannel(new Enchain());     // R
        addChannel(new BlackFlash());  // H
    }
}
