package gg.feral.burrow.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Reviewed deterministic replacements. A cheap GE price is never acquisition evidence. */
final class IronmanReplacementRules {
    static final class Route {
	private final String reason;
	private final List<String> quests;
	private final Map<String,Integer> levels;
	private final Map<Integer,Integer> materials;
	public Route(String reason, List<String> quests, Map<String,Integer> levels, Map<Integer,Integer> materials) {
		this.reason = reason;
		this.quests = quests;
		this.levels = levels;
		this.materials = materials;
	}
	public String reason() { return reason; }
	public List<String> quests() { return quests; }
	public Map<String,Integer> levels() { return levels; }
	public Map<Integer,Integer> materials() { return materials; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Route)) return false;
		Route o = (Route) other;
		return java.util.Objects.equals(reason, o.reason) && java.util.Objects.equals(quests, o.quests) && java.util.Objects.equals(levels, o.levels) && java.util.Objects.equals(materials, o.materials);
	}
	@Override public int hashCode() { return java.util.Objects.hash(reason, quests, levels, materials); }
	@Override public String toString() { return "Route[" + "reason=" + reason + ", " + "quests=" + quests + ", " + "levels=" + levels + ", " + "materials=" + materials + "]"; }

        boolean available(AccountContext context,Map<Integer,Integer> stock,long quantity) {
            if(quantity!=1)return false; // only single worn-item replacements reviewed here
            for(String q:quests)if(context.quest(q)!=AccountContext.Check.MET)return false;
            for(var e:levels.entrySet())if(context.level(e.getKey(),e.getValue())!=AccountContext.Check.MET)return false;
            for(var e:materials.entrySet())if(stock.getOrDefault(e.getKey(),0)<e.getValue())return false;
            return true;
        }
    }
    private static final Map<Integer,Route> ROUTES=load();
    static Route route(int id){return ROUTES.get(id);}
    @SuppressWarnings("unchecked") private static Map<Integer,Route> load(){
        try(var in=IronmanReplacementRules.class.getResourceAsStream("ironman-replacements.json")) {
            if(in==null)throw new FileNotFoundException("ironman-replacements.json");
            Map<Integer,Route> out=new HashMap<>();
            for(Object raw:(List<?>)MiniJson.parse(new String(in.readAllBytes(),StandardCharsets.UTF_8))) {
                var r=(Map<String,Object>)raw;Map<String,Integer> levels=new HashMap<>();Map<Integer,Integer> materials=new HashMap<>();
                ((Map<String,Object>)r.get("levels")).forEach((k,v)->levels.put(k,((Number)v).intValue()));
                ((Map<String,Object>)r.get("materials")).forEach((k,v)->materials.put(Integer.parseInt(k),((Number)v).intValue()));
                Route route=new Route((String)r.get("reason"),List.copyOf((List<String>)r.get("quests")),Map.copyOf(levels),Map.copyOf(materials));
                if(out.put(((Number)r.get("id")).intValue(),route)!=null)throw new IllegalStateException("Duplicate replacement route");
            }
            return Map.copyOf(out);
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
}
