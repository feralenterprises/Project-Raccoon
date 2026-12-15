package gg.feral.burrow.core;

/** A single published snapshot of the opted-in account's Wilderness rules. */
public final class WildernessBestInBankPolicy {
    private WildernessBestInBankPolicy() {}

    private static final class Policy {
        final WildernessDeathRisk risk;
        final boolean escapeSwitches;
        final long revision;
        Policy(WildernessDeathRisk risk, boolean escapeSwitches, long revision) {
            this.risk = risk;
            this.escapeSwitches = risk != null && escapeSwitches;
            this.revision = revision;
        }
    }
    private static volatile Policy current = new Policy(null, false, 0);

    public static void enable(WildernessDeathRisk accountRisk) { enable(accountRisk, false); }
    public static synchronized void enable(WildernessDeathRisk accountRisk, boolean escapeSwitches) {
        current = new Policy(accountRisk, escapeSwitches, current.revision + 1);
    }
    public static void disable() { enable(null); }
    public static boolean active() { return current.risk != null; }
    public static WildernessDeathRisk risk() { return current.risk; }
    static WildernessDeathRisk escapeRisk() {
        Policy policy = current;
        return policy.escapeSwitches ? policy.risk : null;
    }
    /** A settings change can retire plans without a change in bank evidence. */
    public static long revision() { return current.revision; }
}
