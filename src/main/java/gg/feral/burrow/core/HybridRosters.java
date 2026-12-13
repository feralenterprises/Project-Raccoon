package gg.feral.burrow.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.*;
import gg.feral.burrow.core.TieredOutfitterCatalog.*;

/** Phase-specific curated kits. Counts are TPT preparation budgets, never Wiki image counts. */
public final class HybridRosters {
    private HybridRosters() {}
    public static final String REVIEW_DATE="2026-11-07";
    public static final class Stage {
	private final String label;
	private final CombatStyle style;
	private final String when;
	private final List<Item> gear;
	public String label() { return label; }
	public CombatStyle style() { return style; }
	public String when() { return when; }
	public List<Item> gear() { return gear; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Stage)) return false;
		Stage o = (Stage) other;
		return java.util.Objects.equals(label, o.label) && java.util.Objects.equals(style, o.style) && java.util.Objects.equals(when, o.when) && java.util.Objects.equals(gear, o.gear);
	}
	@Override public int hashCode() { return java.util.Objects.hash(label, style, when, gear); }
	@Override public String toString() { return "Stage[" + "label=" + label + ", " + "style=" + style + ", " + "when=" + when + ", " + "gear=" + gear + "]"; }

        public Stage(String label, CombatStyle style, String when, List<Item> gear) {
            gear=Collections.unmodifiableList(new ArrayList<>(gear));
            if(gear.size()!=11)throw new IllegalArgumentException("phase equipment");
		this.label = label;
		this.style = style;
		this.when = when;
		this.gear = gear;
	}
    }
    public static final class Roster {
	private final String boss;
	private final String method;
	private final String eligibility;
	private final String source;
	private final List<String> aliases;
	private final List<Stage> stages;
	private final List<Item> supplies;
	private final List<String> notes;
	private final Map<String,Integer> levels;
	private final List<String> quests;
	public String boss() { return boss; }
	public String method() { return method; }
	public String eligibility() { return eligibility; }
	public String source() { return source; }
	public List<String> aliases() { return aliases; }
	public List<Stage> stages() { return stages; }
	public List<Item> supplies() { return supplies; }
	public List<String> notes() { return notes; }
	public Map<String,Integer> levels() { return levels; }
	public List<String> quests() { return quests; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Roster)) return false;
		Roster o = (Roster) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(method, o.method) && java.util.Objects.equals(eligibility, o.eligibility) && java.util.Objects.equals(source, o.source) && java.util.Objects.equals(aliases, o.aliases) && java.util.Objects.equals(stages, o.stages) && java.util.Objects.equals(supplies, o.supplies) && java.util.Objects.equals(notes, o.notes) && java.util.Objects.equals(levels, o.levels) && java.util.Objects.equals(quests, o.quests);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, method, eligibility, source, aliases, stages, supplies, notes, levels, quests); }
	@Override public String toString() { return "Roster[" + "boss=" + boss + ", " + "method=" + method + ", " + "eligibility=" + eligibility + ", " + "source=" + source + ", " + "aliases=" + aliases + ", " + "stages=" + stages + ", " + "supplies=" + supplies + ", " + "notes=" + notes + ", " + "levels=" + levels + ", " + "quests=" + quests + "]"; }

        public Roster(String boss, String method, String eligibility, String source, List<String> aliases, List<Stage> stages, List<Item> supplies, List<String> notes, Map<String,Integer> levels, List<String> quests) {
            aliases=List.copyOf(aliases);stages=List.copyOf(stages);supplies=List.copyOf(supplies);
            notes=List.copyOf(notes);levels=Map.copyOf(levels);quests=List.copyOf(quests);
            if(stages.size()<2)throw new IllegalArgumentException("hybrid requires phases");
		this.boss = boss;
		this.method = method;
		this.eligibility = eligibility;
		this.source = source;
		this.aliases = aliases;
		this.stages = stages;
		this.supplies = supplies;
		this.notes = notes;
		this.levels = levels;
		this.quests = quests;
	}
        public Profile profile(String selectedMethod) {
            List<String> text=new ArrayList<>();
            text.add("Source-reviewed strategy, TPT curated kit ("+REVIEW_DATE+"). Not an exact Wiki layout or an optimal tier. Supply counts are adjustable preparation budgets, not measured trip duration.");
            for(Stage s:stages)text.add(s.style()+" — "+s.when());
            text.addAll(notes);
            var research=ResearchCombatMethods.find(boss,selectedMethod);
            String style=research==null?stages.get(0).style().label():research.style();
            return new Profile(boss,selectedMethod,style,source,
                stages.get(0).gear(),pack(stages,supplies),text);
        }
    }
    private static final List<Roster> ALL=read();
    public static List<Roster> all(){return ALL;}
    public static Roster find(String boss,String method) {
        for(Roster r:ALL)if(r.boss().equals(boss) && (r.method().equals(method)||r.aliases().contains(method)))return r;
        return null;
    }
    public static List<String> methods(String boss){return ALL.stream().filter(r->r.boss().equals(boss)).map(Roster::method).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));}
    public static Selection find(String boss,String method,Tier tier) {
        Roster r=find(boss,method);
        // One explicitly curated tier, no invented Entry/Optimal copies.
        return r==null || tier!=Tier.RECOMMENDED?null:new Selection(r.profile(method),Authority.TPT_CURATED_WIKI_STRATEGY,
            r.source()+" · strategy reviewed "+REVIEW_DATE+" · curated counts");
    }
    /** Physical switch union relative to starting gear. Shared items are carried exactly once. */
    /** BIB-003.2: the most verified equipment actions in any one style change between {@code stages} (donor counting:
     *  {@link HybridTransitions}); -1 when a change cannot be verified; 0 for a single stage. */
    public static int worstActions(List<Stage> stages) {
        if(stages==null)return -1;
        int worst=0;
        for(int from=0;from<stages.size();from++)for(int to=0;to<stages.size();to++)if(from!=to) {
            var t=HybridTransitions.between(stages.get(from).gear(),stages.get(to).gear(),stages);
            if(!t.verified())return -1;
            worst=Math.max(worst,t.actions());
        }
        return worst;
    }
    public static List<Item> switches(List<Stage> stages) {
        if(stages.isEmpty())return List.of();
        Set<Integer> equipped=new HashSet<>();
        for(Item i:stages.get(0).gear())if(i!=null)equipped.add(i.id());
        Map<Integer,Item> out=new LinkedHashMap<>();
        for(Stage s:stages)for(Item i:s.gear())if(i!=null && !equipped.contains(i.id()))
            out.merge(i.id(),i,(a,b)->a.amount()>=b.amount()?a:b);
        return List.copyOf(out.values());
    }
    /** Never fills empty cells, truncates a switch or silently discards a supply to make room. */
    public static List<Item> pack(List<Stage> stages,List<Item> supplies) {
        List<Item> bag=new ArrayList<>(switches(stages));
        // Explicit supplies may include a necessary spare recoil. Equipment switches themselves
        // are deduplicated above; supply quantities (including distinct potion bottles) are retained.
        bag.addAll(supplies);
        // One spare cell allows a one-handed weapon + offhand to switch to a two-handed weapon.
        if(bag.size()>27)throw new IllegalArgumentException("hybrid pack exceeds 27 occupied slots");
        while(bag.size()<28)bag.add(null);
        return Collections.unmodifiableList(bag);
    }
    public static String switchHint(Roster r,int id) {
        List<String> when=new ArrayList<>();
        for(int n=1;n<r.stages().size();n++) {
            Stage s=r.stages().get(n);
            if(s.gear().stream().anyMatch(i->i!=null && i.id()==id))when.add(s.label()+": "+s.when());
        }
        return when.isEmpty()?null:"SWITCH · "+String.join("; ",when);
    }
    public static Map<Integer,Integer> slots() {
        Map<Integer,Integer> out=new HashMap<>();
        for(Roster r:ALL)for(Stage s:r.stages())for(int n=0;n<11;n++)if(s.gear().get(n)!=null) {
            int id=s.gear().get(n).id();Integer old=out.putIfAbsent(id,ItemFacts.CATALOG_TO_SLOT[n]);
            if(old!=null && old!=ItemFacts.CATALOG_TO_SLOT[n])throw new IllegalStateException("conflicting item slot "+id);
        }
        return Map.copyOf(out);
    }
    @SuppressWarnings("unchecked") private static List<Roster> read() {
        try(InputStream in=HybridRosters.class.getResourceAsStream("hybrid-rosters.json")) {
            if(in==null)throw new FileNotFoundException("hybrid-rosters.json");
            List<Roster> out=new ArrayList<>();
            for(Object raw:(List<?>)MiniJson.parse(new String(in.readAllBytes(),StandardCharsets.UTF_8))) {
                Map<String,Object> r=(Map<String,Object>)raw;List<Stage> stages=new ArrayList<>();
                for(Object sr:(List<?>)r.get("stages")) {
                    Map<String,Object>s=(Map<String,Object>)sr;
                    stages.add(new Stage((String)s.get("label"),CombatStyle.valueOf((String)s.get("style")),
                        (String)s.get("when"),items((List<?>)s.get("gear"))));
                }
                Map<String,Integer> levels=new LinkedHashMap<>();
                ((Map<String,Object>)r.get("levels")).forEach((k,v)->levels.put(k,((Number)v).intValue()));
                out.add(new Roster((String)r.get("boss"),(String)r.get("method"),(String)r.get("eligibility"),
                    (String)r.get("source"),(List<String>)r.get("aliases"),stages,items((List<?>)r.get("supplies")),
                    (List<String>)r.get("notes"),levels,(List<String>)r.get("quests")));
            }
            return List.copyOf(out);
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    private static List<Item> items(List<?> raw) {
        List<Item> out=new ArrayList<>();
        for(Object o:raw) {
            if(o==null){out.add(null);continue;}
            List<?> i=(List<?>)o;out.add(new Item(((Number)i.get(0)).intValue(),(String)i.get(1),((Number)i.get(2)).intValue()));
        }
        return out;
    }
}
