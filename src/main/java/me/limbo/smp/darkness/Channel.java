package me.limbo.smp.darkness;

/**
 * An activated ability bound to one ChannelInput. A darkness has at most 2.
 * Blocked while the player's darkness is locked. Cooldown is handled by InputDispatcher.
 *
 * Rules for implementers:
 *  - Damage/targeting MUST use Targeting / TrueDamage (respects /trust, ceasefire + kill credit).
 *  - Visuals: use ParticleUtil with the darkness colour.
 *  - Return true if the channel was actually used (starts the cooldown), false to cancel (no cooldown).
 *  - Implement org.bukkit.event.Listener on the channel if it needs events (auto-registered).
 */
public abstract class Channel {
    private final String id;
    private final String name;
    private final String description;
    private final ChannelInput input;
    private final long cooldownMillis;

    protected Channel(String id, String name, String description, ChannelInput input, long cooldownMillis) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.input = input;
        this.cooldownMillis = cooldownMillis;
    }

    public abstract boolean execute(ChannelContext ctx);

    /** Plugin disabling: cancel tasks, restore state. */
    public void onShutdown() {}

    /** True if the channel tracks its own cooldown/charges; the dispatcher then skips its normal cooldown. */
    public boolean usesCustomCooldown() { return false; }

    /**
     * For channels with custom cooldown/charges: milliseconds until the channel is fully ready again for the
     * cooldown display (0 = ready). Ignored for normal channels.
     */
    public long hudRemaining(java.util.UUID id) { return 0L; }

    /** Optional extra text for the cooldown display, e.g. "1/2" charges. Null for none. */
    public String hudCharges(java.util.UUID id) { return null; }

    /** Charge channels: milliseconds until each charge is back (0 = ready), shown separately on the action bar. Null = single cooldown. */
    public long[] hudSlots(java.util.UUID id) { return null; }

    /** Takes time off this channel's own charge timers (channels with usesCustomCooldown). Spinecutter calls this. */
    public void reduceCooldown(java.util.UUID id, long millis) {}

    /** Called by /limbo cooldown reset (for channels with custom cooldowns). */
    public void onCooldownReset(java.util.UUID id) {}

    /** Lets a channel that is mid-use take over another input (Raindrops). Return true if it was handled. */
    public boolean intercept(ChannelContext ctx) { return false; }

    /** True while the ability is still running and its cooldown has not started yet (the HUD bar stays empty). */
    public boolean isActive(java.util.UUID id) { return false; }

    public String id() { return id; }
    public String name() { return name; }
    public String description() { return description; }
    public ChannelInput input() { return input; }
    public long cooldownMillis() { return cooldownMillis; }
}
