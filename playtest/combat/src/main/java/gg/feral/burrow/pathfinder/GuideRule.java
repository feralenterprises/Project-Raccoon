package gg.feral.burrow.pathfinder;

import java.util.*;

/**
 * Build 19: one structured, source-linked guide rule. Original compact summary, never copied prose.
 *
 * @param skills        real-level minimums (RuneLite Skill#getName keys)
 * @param quests        quests that must be FINISHED (RuneLite Quest#getName keys)
 * @param unverified    requirements Burrow cannot observe (diaries, QP, kudos, partial quest steps)
 * @param completesQuest when this RuneLite quest is FINISHED the rule is done and never suggested
 * @param skipIfOwned   positive same-account bank observation of any of these means already obtained
 * @param needsOwned    a positive observation of one of these is required (e.g. Emberlight for TD)
 * @param order         guide order (lower = earlier in the source route); 0 when not applicable
 * @param doneAt        milestone is complete once every listed real level is reached
 * @param doneWhenStarted quest-unlock milestone complete once completesQuest is IN_PROGRESS or FINISHED
 */
public final class GuideRule {
	private final String id;
	private final String title;
	private final Category category;
	private final String section;
	private final SuggestionEngine.Focus focus;
	private final SuggestionEngine.Attention attention;
	private final int minimumMinutes;
	private final Map<String,Integer> skills;
	private final List<String> quests;
	private final List<String> unverified;
	private final String completesQuest;
	private final Set<Integer> skipIfOwned;
	private final Set<Integer> needsOwned;
	private final int order;
	private final String why;
	private final String nextStep;
	private final String source;
	private final String outfitterBoss;
	private final ModeScope mode;
	private final int afkSeconds;
	private final int gpLowK;
	private final int gpHighK;
	private final boolean optional;
	private final Map<String,Integer> doneAt;
	private final boolean doneWhenStarted;
	public String id() { return id; }
	public String title() { return title; }
	public Category category() { return category; }
	public String section() { return section; }
	public SuggestionEngine.Focus focus() { return focus; }
	public SuggestionEngine.Attention attention() { return attention; }
	public int minimumMinutes() { return minimumMinutes; }
	public Map<String,Integer> skills() { return skills; }
	public List<String> quests() { return quests; }
	public List<String> unverified() { return unverified; }
	public String completesQuest() { return completesQuest; }
	public Set<Integer> skipIfOwned() { return skipIfOwned; }
	public Set<Integer> needsOwned() { return needsOwned; }
	public int order() { return order; }
	public String why() { return why; }
	public String nextStep() { return nextStep; }
	public String source() { return source; }
	public String outfitterBoss() { return outfitterBoss; }
	public ModeScope mode() { return mode; }
	public int afkSeconds() { return afkSeconds; }
	public int gpLowK() { return gpLowK; }
	public int gpHighK() { return gpHighK; }
	public boolean optional() { return optional; }
	public Map<String,Integer> doneAt() { return doneAt; }
	public boolean doneWhenStarted() { return doneWhenStarted; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof GuideRule)) return false;
		GuideRule o = (GuideRule) other;
		return java.util.Objects.equals(id, o.id) && java.util.Objects.equals(title, o.title) && java.util.Objects.equals(category, o.category) && java.util.Objects.equals(section, o.section) && java.util.Objects.equals(focus, o.focus) && java.util.Objects.equals(attention, o.attention) && minimumMinutes == o.minimumMinutes && java.util.Objects.equals(skills, o.skills) && java.util.Objects.equals(quests, o.quests) && java.util.Objects.equals(unverified, o.unverified) && java.util.Objects.equals(completesQuest, o.completesQuest) && java.util.Objects.equals(skipIfOwned, o.skipIfOwned) && java.util.Objects.equals(needsOwned, o.needsOwned) && order == o.order && java.util.Objects.equals(why, o.why) && java.util.Objects.equals(nextStep, o.nextStep) && java.util.Objects.equals(source, o.source) && java.util.Objects.equals(outfitterBoss, o.outfitterBoss) && java.util.Objects.equals(mode, o.mode) && afkSeconds == o.afkSeconds && gpLowK == o.gpLowK && gpHighK == o.gpHighK && optional == o.optional && java.util.Objects.equals(doneAt, o.doneAt) && doneWhenStarted == o.doneWhenStarted;
	}
	@Override public int hashCode() { return java.util.Objects.hash(id, title, category, section, focus, attention, minimumMinutes, skills, quests, unverified, completesQuest, skipIfOwned, needsOwned, order, why, nextStep, source, outfitterBoss, mode, afkSeconds, gpLowK, gpHighK, optional, doneAt, doneWhenStarted); }
	@Override public String toString() { return "GuideRule[" + "id=" + id + ", " + "title=" + title + ", " + "category=" + category + ", " + "section=" + section + ", " + "focus=" + focus + ", " + "attention=" + attention + ", " + "minimumMinutes=" + minimumMinutes + ", " + "skills=" + skills + ", " + "quests=" + quests + ", " + "unverified=" + unverified + ", " + "completesQuest=" + completesQuest + ", " + "skipIfOwned=" + skipIfOwned + ", " + "needsOwned=" + needsOwned + ", " + "order=" + order + ", " + "why=" + why + ", " + "nextStep=" + nextStep + ", " + "source=" + source + ", " + "outfitterBoss=" + outfitterBoss + ", " + "mode=" + mode + ", " + "afkSeconds=" + afkSeconds + ", " + "gpLowK=" + gpLowK + ", " + "gpHighK=" + gpHighK + ", " + "optional=" + optional + ", " + "doneAt=" + doneAt + ", " + "doneWhenStarted=" + doneWhenStarted + "]"; }

    public enum Category { QUEST, BOSS, AFK, MONEY, GEAR, SKILL, LEGACY }
    public enum ModeScope { BOTH, IRONMAN, MAIN }
    public GuideRule(String id, String title, Category category, String section, SuggestionEngine.Focus focus, SuggestionEngine.Attention attention, int minimumMinutes, Map<String,Integer> skills, List<String> quests, List<String> unverified, String completesQuest, Set<Integer> skipIfOwned, Set<Integer> needsOwned, int order, String why, String nextStep, String source, String outfitterBoss, ModeScope mode, int afkSeconds, int gpLowK, int gpHighK, boolean optional, Map<String,Integer> doneAt, boolean doneWhenStarted) {
        Objects.requireNonNull(id); Objects.requireNonNull(title); Objects.requireNonNull(category);
        Objects.requireNonNull(focus); Objects.requireNonNull(attention); Objects.requireNonNull(source);
        skills=Map.copyOf(skills); quests=List.copyOf(quests); unverified=List.copyOf(unverified);
        skipIfOwned=Set.copyOf(skipIfOwned); needsOwned=Set.copyOf(needsOwned); doneAt=Map.copyOf(doneAt);
        if(minimumMinutes<=0)throw new IllegalArgumentException("minutes "+id);
        if(id.isBlank())throw new IllegalArgumentException("id");
        for(var v:skills.values()) if(v<1 || v>99) throw new IllegalArgumentException("level "+id);
		this.id = id;
		this.title = title;
		this.category = category;
		this.section = section;
		this.focus = focus;
		this.attention = attention;
		this.minimumMinutes = minimumMinutes;
		this.skills = skills;
		this.quests = quests;
		this.unverified = unverified;
		this.completesQuest = completesQuest;
		this.skipIfOwned = skipIfOwned;
		this.needsOwned = needsOwned;
		this.order = order;
		this.why = why;
		this.nextStep = nextStep;
		this.source = source;
		this.outfitterBoss = outfitterBoss;
		this.mode = mode;
		this.afkSeconds = afkSeconds;
		this.gpLowK = gpLowK;
		this.gpHighK = gpHighK;
		this.optional = optional;
		this.doneAt = doneAt;
		this.doneWhenStarted = doneWhenStarted;
	}
    /** Fluent builder keeps GuideData readable. */
    static Builder of(String id,String title,Category category) { return new Builder(id,title,category); }
    static final class Builder {
        private final String id,title; private final Category category;
        private String section="", why="", next="", source=GuideSources.IRONMAN_GUIDE, boss=null, completes=null;
        private SuggestionEngine.Focus focus=SuggestionEngine.Focus.ANY;
        private SuggestionEngine.Attention attention=SuggestionEngine.Attention.ACTIVE;
        private int minutes=20, order=0, afk=0, gpLow=0, gpHigh=0; private boolean optional;
        private final Map<String,Integer> skills=new LinkedHashMap<>();
        private final List<String> quests=new ArrayList<>(), unverified=new ArrayList<>();
        private final Set<Integer> skip=new LinkedHashSet<>(), needs=new LinkedHashSet<>();
        private ModeScope mode=ModeScope.BOTH;
        private final Map<String,Integer> doneAt=new LinkedHashMap<>(); private boolean doneWhenStarted;
        Builder doneAt(String s,int l){doneAt.put(s,l);return this;}
        Builder doneWhenStarted(){doneWhenStarted=true;return this;}
        Builder(String id,String title,Category category){this.id=id;this.title=title;this.category=category;}
        Builder section(String s){section=s;return this;}
        Builder focus(SuggestionEngine.Focus f){focus=f;return this;}
        Builder low(){attention=SuggestionEngine.Attention.LOW;return this;}
        Builder minutes(int m){minutes=m;return this;}
        Builder skill(String s,int l){skills.merge(s,l,Math::max);return this;}
        Builder quest(String q){if(!quests.contains(q))quests.add(q);return this;}
        Builder quests(Collection<String> q){q.forEach(this::quest);return this;}
        Builder unverified(String u){unverified.add(u);return this;}
        Builder completes(String q){completes=q;return this;}
        Builder skipIfOwned(int... ids){for(int i:ids)skip.add(i);return this;}
        Builder needsOwned(int... ids){for(int i:ids)needs.add(i);return this;}
        Builder order(int o){order=o;return this;}
        Builder why(String w){why=w;return this;}
        Builder next(String n){next=n;return this;}
        Builder source(String s){source=s;return this;}
        Builder boss(String b){boss=b;return this;}
        Builder mode(ModeScope m){mode=m;return this;}
        Builder afk(int seconds){afk=seconds;return this;}
        Builder gp(int lowK,int highK){gpLow=lowK;gpHigh=highK;return this;}
        Builder optional(){optional=true;return this;}
        GuideRule build(){return new GuideRule(id,title,category,section,focus,attention,minutes,skills,quests,unverified,
            completes,skip,needs,order,why,next,source,boss,mode,afk,gpLow,gpHigh,optional,doneAt,doneWhenStarted);}
    }
}
