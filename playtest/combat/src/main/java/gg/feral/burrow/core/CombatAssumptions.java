package gg.feral.burrow.core;

import java.util.Set;
import java.util.TreeSet;

/**
 * TPT-BGS-W04: the combat inputs that Best Gear Setup reads or assumes and that change its DPS choice, made explicit so
 * both plugins can be run on the same scenario. Pure value; RuneLite facts are read by the host on the client thread.
 *
 * <ul>
 *   <li>{@code prayerUnlocks}: gated prayers observed unlocked (Piety/Rigour/Augury/...), or null when not observed
 *       (the reference then assumes all are unlocked).</li>
 *   <li>{@code kandarinHardDiary} / {@code kourendEliteDiary}: observed diary completion, null when not observed.</li>
 *   <li>{@code thrall}, {@code markOfDarkness}, {@code killSpecials}: explicit owner settings (reference defaults ON,
 *       native TPT defaults ON, preserving explicit saved OFF settings. The raw DEFAULT below remains
 *       conservative for offline callers; the host supplies the configured values).</li>
 * </ul>
 */
public final class CombatAssumptions {
	private final Set<String> prayerUnlocks;
	private final Boolean kandarinHardDiary;
	private final Boolean kourendEliteDiary;
	private final boolean thrall;
	private final boolean markOfDarkness;
	private final boolean killSpecials;
	private final java.util.Map<String,String> bestGearSetupSettings;
	private final HybridExecution hybridExecution;
	private final java.util.Map<String,GearSwapPreference> gearSwapPreferences;
	/** BIB-003.2: the player's maximum equipment actions per style transition, per boss; absent = no limit. Carried by
	 *  every with* copy (set only on a fresh copy, never mutated afterwards). */
	private java.util.Map<String,Integer> switchLimits = java.util.Map.of();
	public Set<String> prayerUnlocks() { return prayerUnlocks; }
	public Boolean kandarinHardDiary() { return kandarinHardDiary; }
	public Boolean kourendEliteDiary() { return kourendEliteDiary; }
	public boolean thrall() { return thrall; }
	public boolean markOfDarkness() { return markOfDarkness; }
	public boolean killSpecials() { return killSpecials; }
	public java.util.Map<String,String> bestGearSetupSettings() { return bestGearSetupSettings; }
	public HybridExecution hybridExecution() { return hybridExecution; }
	public java.util.Map<String,GearSwapPreference> gearSwapPreferences() { return gearSwapPreferences; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof CombatAssumptions)) return false;
		CombatAssumptions o = (CombatAssumptions) other;
		return java.util.Objects.equals(prayerUnlocks, o.prayerUnlocks) && java.util.Objects.equals(kandarinHardDiary, o.kandarinHardDiary) && java.util.Objects.equals(kourendEliteDiary, o.kourendEliteDiary) && thrall == o.thrall && markOfDarkness == o.markOfDarkness && killSpecials == o.killSpecials && java.util.Objects.equals(bestGearSetupSettings, o.bestGearSetupSettings) && java.util.Objects.equals(hybridExecution, o.hybridExecution) && java.util.Objects.equals(gearSwapPreferences, o.gearSwapPreferences) && switchLimits.equals(o.switchLimits);
	}
	@Override public int hashCode() { return java.util.Objects.hash(prayerUnlocks, kandarinHardDiary, kourendEliteDiary, thrall, markOfDarkness, killSpecials, bestGearSetupSettings, hybridExecution, gearSwapPreferences, switchLimits); }
	@Override public String toString() { return "CombatAssumptions[" + "prayerUnlocks=" + prayerUnlocks + ", " + "kandarinHardDiary=" + kandarinHardDiary + ", " + "kourendEliteDiary=" + kourendEliteDiary + ", " + "thrall=" + thrall + ", " + "markOfDarkness=" + markOfDarkness + ", " + "killSpecials=" + killSpecials + ", " + "bestGearSetupSettings=" + bestGearSetupSettings + ", " + "hybridExecution=" + hybridExecution + ", " + "gearSwapPreferences=" + gearSwapPreferences + "]"; }

    public CombatAssumptions(Set<String> prayers,Boolean kandarin,Boolean kourend,boolean thrall,boolean mark,boolean specials,
                             java.util.Map<String,String> saved,HybridExecution execution){
        this(prayers,kandarin,kourend,thrall,mark,specials,saved,execution,java.util.Map.of());
    }
    public static final CombatAssumptions DEFAULT = new CombatAssumptions(null, null, null, false, false, false, null);
    /**
     * TPT-BGS-W06: {@code bestGearSetupSettings} are the player's saved Best Gear Setup settings (RuneLite config
     * group bestgearsetup, key to value); null = Best Gear Setup not installed / nothing saved. When present the
     * search uses them exactly as Best Gear Setup does, and its thrall/specials settings replace the Outfitter toggles.
     */
    public CombatAssumptions(Set<String> prayerUnlocks,Boolean kandarinHardDiary,Boolean kourendEliteDiary,
                             boolean thrall,boolean markOfDarkness,boolean killSpecials,java.util.Map<String,String> settings){
        this(prayerUnlocks,kandarinHardDiary,kourendEliteDiary,thrall,markOfDarkness,killSpecials,settings,HybridExecution.DEFAULT);
    }
    public CombatAssumptions(Set<String> prayerUnlocks, Boolean kandarinHardDiary, Boolean kourendEliteDiary, boolean thrall, boolean markOfDarkness, boolean killSpecials, java.util.Map<String,String> bestGearSetupSettings, HybridExecution hybridExecution, java.util.Map<String,GearSwapPreference> gearSwapPreferences) {
        gearSwapPreferences=gearSwapPreferences==null?java.util.Map.of():java.util.Map.copyOf(gearSwapPreferences);
        hybridExecution=hybridExecution==null?HybridExecution.DEFAULT:hybridExecution;
        prayerUnlocks = prayerUnlocks == null ? null : Set.copyOf(new TreeSet<>(prayerUnlocks));
        bestGearSetupSettings = bestGearSetupSettings == null ? null : java.util.Map.copyOf(bestGearSetupSettings);
		this.prayerUnlocks = prayerUnlocks;
		this.kandarinHardDiary = kandarinHardDiary;
		this.kourendEliteDiary = kourendEliteDiary;
		this.thrall = thrall;
		this.markOfDarkness = markOfDarkness;
		this.killSpecials = killSpecials;
		this.bestGearSetupSettings = bestGearSetupSettings;
		this.hybridExecution = hybridExecution;
		this.gearSwapPreferences = gearSwapPreferences;
	}
    public CombatAssumptions(Set<String> prayerUnlocks, Boolean kandarinHardDiary, Boolean kourendEliteDiary,
                             boolean thrall, boolean markOfDarkness, boolean killSpecials) {
        this(prayerUnlocks, kandarinHardDiary, kourendEliteDiary, thrall, markOfDarkness, killSpecials, null);
    }
    public CombatAssumptions withHybridExecution(HybridExecution execution){
        return carry(new CombatAssumptions(prayerUnlocks,kandarinHardDiary,kourendEliteDiary,thrall,markOfDarkness,killSpecials,bestGearSetupSettings,execution,gearSwapPreferences));
    }
    public CombatAssumptions withObserved(Set<String> unlocks, Boolean kandarin, Boolean kourend) {
        return carry(new CombatAssumptions(unlocks, kandarin, kourend, thrall, markOfDarkness, killSpecials, bestGearSetupSettings, hybridExecution,gearSwapPreferences));
    }
    public CombatAssumptions withSettings(boolean thrall, boolean markOfDarkness, boolean killSpecials) {
        return carry(new CombatAssumptions(prayerUnlocks, kandarinHardDiary, kourendEliteDiary, thrall, markOfDarkness, killSpecials, bestGearSetupSettings, hybridExecution,gearSwapPreferences));
    }
    public CombatAssumptions withBestGearSetupSettings(java.util.Map<String,String> saved) {
        return carry(new CombatAssumptions(prayerUnlocks, kandarinHardDiary, kourendEliteDiary, thrall, markOfDarkness, killSpecials, saved, hybridExecution,gearSwapPreferences));
    }
    public CombatAssumptions withGearSwapPreferences(java.util.Map<String,GearSwapPreference> preferences){
        return carry(new CombatAssumptions(prayerUnlocks,kandarinHardDiary,kourendEliteDiary,thrall,markOfDarkness,killSpecials,bestGearSetupSettings,hybridExecution,preferences));
    }
    public GearSwapPreference gearSwaps(String boss){return gearSwapPreferences.getOrDefault(boss,GearSwapPreference.BALANCED);}
    /** BIB-003.2: the same assumptions with {@code boss}'s switch limit set ({@code limit <= 0} = no limit). */
    public CombatAssumptions withSwitchLimit(String boss,int limit){
        CombatAssumptions next=carry(new CombatAssumptions(prayerUnlocks,kandarinHardDiary,kourendEliteDiary,thrall,markOfDarkness,killSpecials,bestGearSetupSettings,hybridExecution,gearSwapPreferences));
        java.util.Map<String,Integer> limits=new java.util.TreeMap<>(switchLimits);
        if(boss!=null){if(limit>0)limits.put(boss,limit);else limits.remove(boss);}
        next.switchLimits=java.util.Map.copyOf(limits);
        return next;
    }
    /** BIB-003.2: the player's maximum equipment actions in any one style transition at {@code boss}; 0 = no limit. */
    public int switchLimit(String boss){return boss==null?0:switchLimits.getOrDefault(boss,0);}
    private CombatAssumptions carry(CombatAssumptions next){next.switchLimits=switchLimits;return next;}
}
