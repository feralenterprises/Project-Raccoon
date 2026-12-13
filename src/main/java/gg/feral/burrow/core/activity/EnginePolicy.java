package gg.feral.burrow.core.activity;

/**
 * CA-BUILD-01: tunable thresholds. Every default is a starting value from CA-RESEARCH-02 section 4 and has NOT
 * been validated in a live client. One game tick is 0.6 s.
 *
 * @param promoteWindowTicks      a candidate needs its confirming actions inside this window, else it is dropped
 * @param promoteActions          distinct action ticks needed before a candidate becomes ACTIVE
 * @param idleTicks               ticks without any activity signal before ACTIVE becomes SUSPENDED (idle or travel)
 * @param graceTicks              ticks a SUSPENDED session may wait for the same activity before it expires
 * @param pairingWindowTicks      how far apart an XP gain and its activity signal may arrive and still pair
 * @param travelTiles             movement since the last signal that labels an idle gap as TRAVEL
 * @param rateMinSeconds          no rate is shown before this much rate time
 * @param rateMinGains            no rate is shown before this many gains
 * @param earlySeconds            rates carry an "early" notice below this much rate time
 * @param includeBankingInRates   true: rate time = working + bank trips (real hourly yield). false: working only
 * @param historyCap              ended sessions kept in memory for the current login
 */
public final class EnginePolicy {
	private final int promoteWindowTicks;
	private final int promoteActions;
	private final int idleTicks;
	private final int graceTicks;
	private final int pairingWindowTicks;
	private final int travelTiles;
	private final int rateMinSeconds;
	private final int rateMinGains;
	private final int earlySeconds;
	private final boolean includeBankingInRates;
	private final int historyCap;
	public int promoteWindowTicks() { return promoteWindowTicks; }
	public int promoteActions() { return promoteActions; }
	public int idleTicks() { return idleTicks; }
	public int graceTicks() { return graceTicks; }
	public int pairingWindowTicks() { return pairingWindowTicks; }
	public int travelTiles() { return travelTiles; }
	public int rateMinSeconds() { return rateMinSeconds; }
	public int rateMinGains() { return rateMinGains; }
	public int earlySeconds() { return earlySeconds; }
	public boolean includeBankingInRates() { return includeBankingInRates; }
	public int historyCap() { return historyCap; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof EnginePolicy)) return false;
		EnginePolicy o = (EnginePolicy) other;
		return promoteWindowTicks == o.promoteWindowTicks && promoteActions == o.promoteActions && idleTicks == o.idleTicks && graceTicks == o.graceTicks && pairingWindowTicks == o.pairingWindowTicks && travelTiles == o.travelTiles && rateMinSeconds == o.rateMinSeconds && rateMinGains == o.rateMinGains && earlySeconds == o.earlySeconds && includeBankingInRates == o.includeBankingInRates && historyCap == o.historyCap;
	}
	@Override public int hashCode() { return java.util.Objects.hash(promoteWindowTicks, promoteActions, idleTicks, graceTicks, pairingWindowTicks, travelTiles, rateMinSeconds, rateMinGains, earlySeconds, includeBankingInRates, historyCap); }
	@Override public String toString() { return "EnginePolicy[" + "promoteWindowTicks=" + promoteWindowTicks + ", " + "promoteActions=" + promoteActions + ", " + "idleTicks=" + idleTicks + ", " + "graceTicks=" + graceTicks + ", " + "pairingWindowTicks=" + pairingWindowTicks + ", " + "travelTiles=" + travelTiles + ", " + "rateMinSeconds=" + rateMinSeconds + ", " + "rateMinGains=" + rateMinGains + ", " + "earlySeconds=" + earlySeconds + ", " + "includeBankingInRates=" + includeBankingInRates + ", " + "historyCap=" + historyCap + "]"; }

    public EnginePolicy(int promoteWindowTicks, int promoteActions, int idleTicks, int graceTicks, int pairingWindowTicks, int travelTiles, int rateMinSeconds, int rateMinGains, int earlySeconds, boolean includeBankingInRates, int historyCap) {
        if (promoteWindowTicks < 1 || promoteActions < 1 || idleTicks < 1 || graceTicks < idleTicks
                || pairingWindowTicks < 0 || travelTiles < 1 || rateMinSeconds < 1 || rateMinGains < 1
                || earlySeconds < rateMinSeconds || historyCap < 0) throw new IllegalArgumentException("policy");
		this.promoteWindowTicks = promoteWindowTicks;
		this.promoteActions = promoteActions;
		this.idleTicks = idleTicks;
		this.graceTicks = graceTicks;
		this.pairingWindowTicks = pairingWindowTicks;
		this.travelTiles = travelTiles;
		this.rateMinSeconds = rateMinSeconds;
		this.rateMinGains = rateMinGains;
		this.earlySeconds = earlySeconds;
		this.includeBankingInRates = includeBankingInRates;
		this.historyCap = historyCap;
	}
    public static EnginePolicy defaults() {
        return new EnginePolicy(100, 2, 50, 500, 1, 15, 60, 3, 300, true, 20);
    }
    public EnginePolicy withBankingInRates(boolean include) {
        return new EnginePolicy(promoteWindowTicks, promoteActions, idleTicks, graceTicks, pairingWindowTicks,
            travelTiles, rateMinSeconds, rateMinGains, earlySeconds, include, historyCap);
    }
}
