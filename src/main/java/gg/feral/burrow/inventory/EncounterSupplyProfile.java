package gg.feral.burrow.inventory;

import java.util.List;
import java.util.Objects;

/**
 * TPT-INVENTORY-W01: the supplies one selectable boss / target / style asks for.
 *
 * @param coverage how much of this profile is researched (shown verbatim in the coverage matrix)
 * @param sources  pages consulted, each "URL (consulted YYYY-MM-DD)"
 */
public final class EncounterSupplyProfile {
	private final String boss;
	private final String method;
	private final String target;
	private final String style;
	private final Coverage coverage;
	private final List<SupplyNeed> needs;
	private final List<String> notes;
	private final List<String> sources;
	public String boss() { return boss; }
	public String method() { return method; }
	public String target() { return target; }
	public String style() { return style; }
	public Coverage coverage() { return coverage; }
	public List<SupplyNeed> needs() { return needs; }
	public List<String> notes() { return notes; }
	public List<String> sources() { return sources; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof EncounterSupplyProfile)) return false;
		EncounterSupplyProfile o = (EncounterSupplyProfile) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(method, o.method) && java.util.Objects.equals(target, o.target) && java.util.Objects.equals(style, o.style) && java.util.Objects.equals(coverage, o.coverage) && java.util.Objects.equals(needs, o.needs) && java.util.Objects.equals(notes, o.notes) && java.util.Objects.equals(sources, o.sources);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, method, target, style, coverage, needs, notes, sources); }
	@Override public String toString() { return "EncounterSupplyProfile[" + "boss=" + boss + ", " + "method=" + method + ", " + "target=" + target + ", " + "style=" + style + ", " + "coverage=" + coverage + ", " + "needs=" + needs + ", " + "notes=" + notes + ", " + "sources=" + sources + "]"; }

    public EncounterSupplyProfile(String boss, String method, String target, String style, Coverage coverage, List<SupplyNeed> needs, List<String> notes, List<String> sources) {
        Objects.requireNonNull(boss); Objects.requireNonNull(method); Objects.requireNonNull(coverage);
        needs=List.copyOf(needs); notes=List.copyOf(notes); sources=List.copyOf(sources);
		this.boss = boss;
		this.method = method;
		this.target = target;
		this.style = style;
		this.coverage = coverage;
		this.needs = needs;
		this.notes = notes;
		this.sources = sources;
	}
    public enum Coverage {
        /** Item list and counts come from a Wiki inventory for this method (existing catalog plan). */
        RESEARCHED("Researched inventory (Wiki plan)"),
        /** Items are sourced for the encounter but several counts are borrowed or TPT suggestions. */
        PARTLY_SOURCED("Partly sourced: items sourced, some counts borrowed or suggested"),
        /** No encounter inventory research: only generic TPT suggestions. */
        SUGGESTIONS_ONLY("TPT suggestions only"),
        /** Nothing modelled. */
        MISSING_RESEARCH("Missing research");
        public final String label;
        Coverage(String label) { this.label=label; }
    }
    public String key() { return boss+" | "+method; }
}
