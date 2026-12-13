package gg.feral.burrow.core;

import java.util.*;
import java.util.regex.*;

/**
 * Build 20: pure, read-only parser for one drawn RuneLite Collection Log entry page. The RuneLite
 * adapter copies widget text/item data on the client thread and hands it here; nothing is inferred.
 * A page that cannot be parsed yields no KC (unknown), never zero.
 */
public final class CollectionLogParser {
    private CollectionLogParser() {}
    /** One item slot of the drawn page. RuneLite draws obtained items opaque (opacity 0). */
    public static final class Slot {
	private final int itemId;
	private final int opacity;
	private final int quantity;
	public Slot(int itemId, int opacity, int quantity) {
		this.itemId = itemId;
		this.opacity = opacity;
		this.quantity = quantity;
	}
	public int itemId() { return itemId; }
	public int opacity() { return opacity; }
	public int quantity() { return quantity; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Slot)) return false;
		Slot o = (Slot) other;
		return itemId == o.itemId && opacity == o.opacity && quantity == o.quantity;
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, opacity, quantity); }
	@Override public String toString() { return "Slot[" + "itemId=" + itemId + ", " + "opacity=" + opacity + ", " + "quantity=" + quantity + "]"; }
}
    public static final class Observation {
	private final String page;
	private final Map<String,Long> killCounts;
	private final Set<Integer> obtained;
	private final Set<Integer> listed;
	public String page() { return page; }
	public Map<String,Long> killCounts() { return killCounts; }
	public Set<Integer> obtained() { return obtained; }
	public Set<Integer> listed() { return listed; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Observation)) return false;
		Observation o = (Observation) other;
		return java.util.Objects.equals(page, o.page) && java.util.Objects.equals(killCounts, o.killCounts) && java.util.Objects.equals(obtained, o.obtained) && java.util.Objects.equals(listed, o.listed);
	}
	@Override public int hashCode() { return java.util.Objects.hash(page, killCounts, obtained, listed); }
	@Override public String toString() { return "Observation[" + "page=" + page + ", " + "killCounts=" + killCounts + ", " + "obtained=" + obtained + ", " + "listed=" + listed + "]"; }

        public Observation(String page, Map<String,Long> killCounts, Set<Integer> obtained, Set<Integer> listed) { killCounts=Map.copyOf(killCounts); obtained=Set.copyOf(obtained); listed=Set.copyOf(listed);
		this.page = page;
		this.killCounts = killCounts;
		this.obtained = obtained;
		this.listed = listed;
	}
    }
    public static final String ALL_PETS = "All Pets";
    public static final String SKILLING_PETS = "Skilling Pets";
    static boolean isPetPage(String page) {
        return ALL_PETS.equalsIgnoreCase(page) || SKILLING_PETS.equalsIgnoreCase(page);
    }
    private static final Pattern TOTAL = Pattern.compile("^Obtained:\\s*([0-9]+)\\s*/\\s*([0-9]+)$",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern KC = Pattern.compile(
        "^(.*?)\\s*(?:kill count|kills|completions|completion count|clears|chests opened|opened|chest count)\\s*:\\s*([0-9][0-9,]*)$", Pattern.CASE_INSENSITIVE);

    static String clean(String s) {
        if(s==null) return "";
        return s.replaceAll("<[^>]*>","").replace(' ',' ').trim();
    }
    /**
     * @param headerTexts the texts of the entry header's children, in order; the first is the page title
     * @param slots       every item slot on the page
     */
    public static Optional<Observation> parse(List<String> headerTexts, List<Slot> slots) {
        if(headerTexts==null || headerTexts.isEmpty()) return Optional.empty();
        String page=clean(headerTexts.get(0));
        if(page.isEmpty() || page.length()>60) return Optional.empty();
        if (isPetPage(page)) return petPage(ALL_PETS.equalsIgnoreCase(page) ? ALL_PETS : SKILLING_PETS, headerTexts, slots);
        Map<String,Long> kc=new LinkedHashMap<>();
        for(int i=1;i<headerTexts.size();i++) {
            Matcher m=KC.matcher(clean(headerTexts.get(i)));
            if(!m.matches()) continue;
            long v;
            try { v=Long.parseLong(m.group(2).replace(",","")); } catch(NumberFormatException e) { continue; }
            if(v<0 || v>100_000_000L) continue;
            String who=m.group(1).trim();
            kc.put(encounterName(who.isEmpty()?page:who,page),v);
        }
        Set<Integer> obtained=new LinkedHashSet<>(), listed=new LinkedHashSet<>();
        if(slots!=null) for(Slot s:slots) {
            if(s==null || s.itemId()<=0) continue;
            listed.add(s.itemId());
            if(s.opacity()==0) obtained.add(s.itemId());
        }
        return Optional.of(new Observation(page,kc,obtained,listed));
    }
    private static Optional<Observation> petPage(String page, List<String> headers, List<Slot> slots) {
        if (slots == null || slots.isEmpty()) return Optional.empty();
        for (int i = 1; i < headers.size(); i++) {
            var count = TOTAL.matcher(clean(headers.get(i)));
            if (!count.matches()) continue;
            // A title may update before the item grid is built. Reconcile the drawn rows
            // with the game's own header before publishing any new ownership evidence.
            if (!count.group(2).equals(Integer.toString(slots.size()))) return Optional.empty();
            Set<Integer> listed = new LinkedHashSet<>();
            Set<Integer> obtained = new LinkedHashSet<>();
            for (Slot slot : slots) {
                if (slot == null || slot.itemId() <= 0 || slot.opacity() < 0 || slot.opacity() > 255
                    || !listed.add(slot.itemId())) return Optional.empty();
                if (slot.opacity() == 0) obtained.add(slot.itemId());
            }
            if (!count.group(1).equals(Integer.toString(obtained.size()))) return Optional.empty();
            return Optional.of(new Observation(page, Map.of(), obtained, listed));
        }
        return Optional.empty();
    }

    /** Maps a KC label to a tracker encounter where one exists; otherwise keeps the label as written. */
    public static String encounterName(String label,String page) {
        if(RareDropTable.encounter(label).isPresent()) return label;
        // CP-3: in-game headers may say "Tormented Demon kills" while the tracker encounter is "Tormented Demons".
        // Try singular/plural forms of the label and page before giving up (never invents a different boss).
        for(String form:pluralForms(label)) if(RareDropTable.encounter(form).isPresent()) return form;
        var entry=BossRegistry.find(label).or(()->BossRegistry.find(page));
        for(String form:pluralForms(label)) { if(entry.isPresent())break; entry=BossRegistry.find(form); }
        for(String form:pluralForms(page)) { if(entry.isPresent())break; entry=BossRegistry.find(form); }
        if(entry.isPresent()) {
            var es=RareDropTable.encounters(entry.get().id());
            if(es.size()==1) return es.get(0).encounter();
            for(var e:es) if(e.encounter().equalsIgnoreCase(label)) return e.encounter();
            if(es.isEmpty()) return entry.get().id();
        }
        return label;
    }
    static List<String> pluralForms(String name) {
        if(name==null || name.isBlank()) return List.of();
        String n=name.trim();
        String other=n.toLowerCase(Locale.ROOT).endsWith("s")?n.substring(0,n.length()-1):n+"s";
        // Case-insensitive registry/table lookups expect the canonical capitalisation of the first letter.
        return List.of(other, Character.toUpperCase(other.charAt(0))+other.substring(1));
    }
}
