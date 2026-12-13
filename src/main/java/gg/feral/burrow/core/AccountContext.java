package gg.feral.burrow.core;

import java.util.*;
import gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess;

/** Build 19: observed same-login real skill levels and quest states for requirement checks.
 *  Missing entries are UNKNOWN, never level 1 or NOT_STARTED.
 *  The live account feed does not observe the active spellbook. {@link Spellbook#UNKNOWN} stays unknown. */
public final class AccountContext {
	private final Map<String,Integer> realLevels;
	private final Map<String,String> questStates;
	private final RunePouchEvidence runePouch;
	private final Spellbook spellbook;
	private final WorldAccess worldAccess;
	private final java.util.Set<String> verifiedGiantAccess;
	public java.util.Set<String> verifiedGiantAccess() { return verifiedGiantAccess; }
	public Map<String,Integer> realLevels() { return realLevels; }
	public Map<String,String> questStates() { return questStates; }
	public RunePouchEvidence runePouch() { return runePouch; }
	public Spellbook spellbook() { return spellbook; }
	public WorldAccess worldAccess() { return worldAccess; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof AccountContext)) return false;
		AccountContext o = (AccountContext) other;
		return java.util.Objects.equals(realLevels, o.realLevels) && java.util.Objects.equals(questStates, o.questStates) && java.util.Objects.equals(runePouch, o.runePouch) && java.util.Objects.equals(spellbook, o.spellbook) && java.util.Objects.equals(worldAccess, o.worldAccess) && verifiedGiantAccess.equals(o.verifiedGiantAccess);
	}
	@Override public int hashCode() { return java.util.Objects.hash(realLevels, questStates, runePouch, spellbook, worldAccess, verifiedGiantAccess); }
	@Override public String toString() { return "AccountContext[" + "realLevels=" + realLevels + ", " + "questStates=" + questStates + ", " + "runePouch=" + runePouch + ", " + "spellbook=" + spellbook + ", " + "worldAccess=" + worldAccess + "]"; }

    /** Legacy callers have no verified world classification; never infer it from the boss. */
    public AccountContext(Map<String,Integer> realLevels,Map<String,String> questStates,
                          RunePouchEvidence runePouch,Spellbook spellbook) {
        this(realLevels,questStates,runePouch,spellbook,WorldAccess.UNKNOWN);
    }
    public AccountContext(Map<String,Integer> realLevels,Map<String,String> questStates) {
        this(realLevels,questStates,RunePouchEvidence.UNKNOWN,Spellbook.UNKNOWN);
    }
    public AccountContext(Map<String,Integer> realLevels,Map<String,String> questStates,RunePouchEvidence runePouch) {
        this(realLevels,questStates,runePouch,Spellbook.UNKNOWN);
    }
    /** Active spellbook only when a caller has actually observed it. The plugin does not invent one. */
    public enum Spellbook { UNKNOWN, STANDARD, ANCIENT, LUNAR, ARCEUUS }
    public enum Check { MET, UNMET, UNKNOWN }
    public static final AccountContext UNKNOWN = new AccountContext(Map.of(), Map.of());
    public AccountContext(Map<String,Integer> realLevels, Map<String,String> questStates, RunePouchEvidence runePouch, Spellbook spellbook, WorldAccess worldAccess) {
        this(realLevels, questStates, runePouch, spellbook, worldAccess, java.util.Set.of());
    }
    public AccountContext(Map<String,Integer> realLevels, Map<String,String> questStates, RunePouchEvidence runePouch,
                          Spellbook spellbook, WorldAccess worldAccess, java.util.Set<String> verifiedGiantAccess) {
        this.verifiedGiantAccess = java.util.Set.copyOf(verifiedGiantAccess);
        runePouch=runePouch==null?RunePouchEvidence.UNKNOWN:runePouch;
        spellbook=spellbook==null?Spellbook.UNKNOWN:spellbook;
        worldAccess=worldAccess==null?WorldAccess.UNKNOWN:worldAccess;
        realLevels=Map.copyOf(realLevels); questStates=Map.copyOf(questStates);
        for(var v:realLevels.values()) if(v==null || v<1 || v>99) throw new IllegalArgumentException("level");
		this.realLevels = realLevels;
		this.questStates = questStates;
		this.runePouch = runePouch;
		this.spellbook = spellbook;
		this.worldAccess = worldAccess;
	}
    public AccountContext withSpellbook(Spellbook book) {
        return new AccountContext(realLevels,questStates,runePouch,book,worldAccess,verifiedGiantAccess);
    }
    public AccountContext withWorldAccess(WorldAccess access) {
        return new AccountContext(realLevels,questStates,runePouch,spellbook,access,verifiedGiantAccess);
    }
    /**
     * Equipment restrictions come from the WORLD, not from a boss's F2P availability.
     * UNKNOWN preserves the old boss-specific fallback for unobserved/offline fixtures.
     * A live members-world witness enables owned members gear for Brutus, Obor and Bryophyta.
     */
    public boolean membersEquipmentAllowedFor(String boss) {
        return gg.feral.burrow.Java11Compat.on(worldAccess, __sel19 -> { switch (__sel19) {
case MEMBERS: return true;
case FREE: return false;
case UNKNOWN: return !BossRegistry.freeToPlay(boss);
default: throw new IncompatibleClassChangeError();
} });
    }
    public Check level(String skill,int minimum) {
        Integer v=realLevels.get(skill);
        return v==null?Check.UNKNOWN:v>=minimum?Check.MET:Check.UNMET;
    }
    public Integer levelOf(String skill) { return realLevels.get(skill); }
    /** Only names RuneLite reported (quest survey keys) are considered quests. */
    public boolean knowsQuest(String name) { return questStates.containsKey(name); }
    public Check quest(String name) {
        String s=questStates.get(name);
        if(s==null || !("FINISHED".equals(s)||"IN_PROGRESS".equals(s)||"NOT_STARTED".equals(s)))return Check.UNKNOWN;
        return "FINISHED".equals(s)?Check.MET:Check.UNMET;
    }
}
