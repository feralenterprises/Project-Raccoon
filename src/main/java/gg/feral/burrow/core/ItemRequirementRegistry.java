package gg.feral.burrow.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Build 19: read-only view of the bundled, Wiki-revision-stamped FINAL-06 item requirement registry
 * ({@code BUR-OUTFITTER-MASTER-FINAL-06-ITEM-REQUIREMENTS.json}, 220 reviewed items). Provides wear
 * levels and named unlocks for the Best in Bank solver. The resource is NOT modified.
 *
 * <p>Unlock strings that exactly name a RuneLite quest are treated as wear/use gates. Every other
 * unlock text (diaries, kill counts, acquisition routes such as "Dragon Slayer I started to obtain
 * shield") is retained as information only: possessing the item already proves acquisition.
 */
public final class ItemRequirementRegistry {
    public static final String RESOURCE="/gg/feral/burrow/outfitter/BUR-OUTFITTER-MASTER-FINAL-06-ITEM-REQUIREMENTS.json";
    public static final class Entry {
	private final int itemId;
	private final String name;
	private final Map<String,Integer> wearLevels;
	private final List<String> unlocks;
	private final boolean equipment;
	private final String wikiUrl;
	private final long revision;
	public int itemId() { return itemId; }
	public String name() { return name; }
	public Map<String,Integer> wearLevels() { return wearLevels; }
	public List<String> unlocks() { return unlocks; }
	public boolean equipment() { return equipment; }
	public String wikiUrl() { return wikiUrl; }
	public long revision() { return revision; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Entry)) return false;
		Entry o = (Entry) other;
		return itemId == o.itemId && java.util.Objects.equals(name, o.name) && java.util.Objects.equals(wearLevels, o.wearLevels) && java.util.Objects.equals(unlocks, o.unlocks) && equipment == o.equipment && java.util.Objects.equals(wikiUrl, o.wikiUrl) && revision == o.revision;
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, name, wearLevels, unlocks, equipment, wikiUrl, revision); }
	@Override public String toString() { return "Entry[" + "itemId=" + itemId + ", " + "name=" + name + ", " + "wearLevels=" + wearLevels + ", " + "unlocks=" + unlocks + ", " + "equipment=" + equipment + ", " + "wikiUrl=" + wikiUrl + ", " + "revision=" + revision + "]"; }

        public Entry(int itemId, String name, Map<String,Integer> wearLevels, List<String> unlocks, boolean equipment, String wikiUrl, long revision) { wearLevels=Map.copyOf(wearLevels); unlocks=List.copyOf(unlocks);
		this.itemId = itemId;
		this.name = name;
		this.wearLevels = wearLevels;
		this.unlocks = unlocks;
		this.equipment = equipment;
		this.wikiUrl = wikiUrl;
		this.revision = revision;
	}
    }
    private static final Map<Integer,Entry> DATA=load();
    private ItemRequirementRegistry() {}

    public static Optional<Entry> find(int itemId) { return Optional.ofNullable(DATA.get(itemId)); }
    public static int size() { return DATA.size(); }
    public static boolean isEquipment(int itemId) { Entry e=DATA.get(itemId); return e!=null && e.equipment(); }

    @SuppressWarnings("unchecked")
    private static Map<Integer,Entry> load() {
        try(InputStream in=ItemRequirementRegistry.class.getResourceAsStream(RESOURCE)) {
            if(in==null)throw new IllegalStateException("missing "+RESOURCE);
            String text=new String(in.readAllBytes(),StandardCharsets.UTF_8);
            List<Object> rows=(List<Object>)MiniJson.parse(text);
            Map<Integer,Entry> out=new LinkedHashMap<>();
            for(Object o:rows) {
                Map<String,Object> r=(Map<String,Object>)o;
                int id=((Number)r.get("item_id")).intValue();
                Map<String,Integer> levels=new LinkedHashMap<>();
                Object wl=r.get("wear_levels");
                if(wl instanceof Map<?,?>) for(var e:((Map<?,?>) wl).entrySet())
                    levels.put(capitalise(String.valueOf(e.getKey())),((Number)e.getValue()).intValue());
                List<String> unlocks=new ArrayList<>();
                if(r.get("unlocks") instanceof List<?>) for(Object u:(List<?>) r.get("unlocks")) unlocks.add(String.valueOf(u));
                boolean equipment=Boolean.TRUE.equals(r.get("equipment_definition"));
                Object rev=r.get("revision");
                out.put(id,new Entry(id,String.valueOf(r.get("name")),levels,unlocks,equipment,
                    String.valueOf(r.get("wiki_url")),rev instanceof Number?((Number) rev).longValue():-1L));
            }
            return Collections.unmodifiableMap(out);
        } catch(IOException e) { throw new UncheckedIOException(e); }
    }
    /** "defence" -> "Defence": matches RuneLite Skill#getName(). */
    static String capitalise(String skill) {
        if(skill.isEmpty())return skill;
        return Character.toUpperCase(skill.charAt(0))+skill.substring(1).toLowerCase(Locale.ROOT);
    }
}
