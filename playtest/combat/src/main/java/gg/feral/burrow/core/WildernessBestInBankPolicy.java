package gg.feral.burrow.core;

/**
 * TPT-WILD-NATIVE-S3: the single switch that lifts the Build-20 "no Best in Bank for Wilderness" rule.
 *
 * <p>Owner decision (2026-11-07): lift the gate, but only when the owner explicitly turns it on AND the current
 * account has native Items Kept on Death captures to judge death risk from. Off by default, so every Build-20
 * test and behaviour is unchanged until then. {@link BossRegistry#bestBankAllowed(String)} reads this switch,
 * so every existing gate (planner, preloader, panel, navigation) follows it consistently.
 */
public final class WildernessBestInBankPolicy {
    private WildernessBestInBankPolicy() {}

    private static volatile WildernessDeathRisk risk;

    /** Turn the lift on for the current account's capture-backed risk model. Null turns it off. */
    public static void enable(WildernessDeathRisk accountRisk) { risk = accountRisk; }

    public static void disable() { risk = null; }

    public static boolean active() { return risk != null; }

    /** The current account's model, or null while the Build-20 gate is in force. */
    public static WildernessDeathRisk risk() { return risk; }
}
