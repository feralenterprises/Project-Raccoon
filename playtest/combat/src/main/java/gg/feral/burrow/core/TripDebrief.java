package gg.feral.burrow.core;

import gg.feral.burrow.core.BossTripLedger.Event;
import gg.feral.burrow.core.BossTripLedger.Kind;
import gg.feral.burrow.core.BossTripLedger.Trip;
import java.util.*;

/**
 * TRIP-DEBRIEF-01: a read-only debrief of ONE recorded boss trip.
 *
 * <p>Derived only from that trip's persisted {@link BossTripLedger} events (plus a count of unassigned
 * supply observations recorded inside the trip's time window). Nothing is recorded, inferred from bank
 * changes or backfilled here. Every fact carries an {@link Evidence} state so the presentation can keep
 * observed facts, estimates, partial capture and unknown values visibly apart.</p>
 *
 * <p>Scope is a single trip. No multi-trip trends, no loadout changes, no predictions.</p>
 *
 * No RuneLite, Swing, network or price-feed dependencies.
 */
public final class TripDebrief {
    private TripDebrief() {}

    /** How much a value can be trusted. Presentation must never render two states the same way. */
    public enum Evidence {
        /** Directly witnessed by TPT for this trip. */
        OBSERVED,
        /** Derived by a documented estimate rule (charge/wear tally). Never presented as observed. */
        ESTIMATED,
        /** Some of the value is known; the rest was not captured or not priced. */
        PARTIAL,
        /** TPT has no reliable evidence either way. Not zero. */
        UNKNOWN,
        /** The existing trip record does not store this evidence at all (e.g. carried stock at start/end). */
        NOT_RECORDED
    }

    public enum Outcome {
        IN_PROGRESS("In progress"),
        ENDED("Ended"),
        FAILED_ATTEMPT("Failed attempt · death before a verified kill"),
        DIED_AFTER_KILLS("Ended by death after verified kills"),
        INTERRUPTED("Recording interrupted"),
        UNCLOSED("Recording never closed");
        public final String label;
        Outcome(String label) { this.label = label; }
    }

    /** A number with its evidence state. {@code value} is empty whenever evidence is UNKNOWN or NOT_RECORDED. */
    public static final class Fact {
	private final Evidence evidence;
	private final OptionalLong value;
	private final String note;
	public Evidence evidence() { return evidence; }
	public OptionalLong value() { return value; }
	public String note() { return note; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Fact)) return false;
		Fact o = (Fact) other;
		return java.util.Objects.equals(evidence, o.evidence) && java.util.Objects.equals(value, o.value) && java.util.Objects.equals(note, o.note);
	}
	@Override public int hashCode() { return java.util.Objects.hash(evidence, value, note); }
	@Override public String toString() { return "Fact[" + "evidence=" + evidence + ", " + "value=" + value + ", " + "note=" + note + "]"; }

        public Fact(Evidence evidence, OptionalLong value, String note) {
            Objects.requireNonNull(evidence);
            Objects.requireNonNull(value);
            note = note == null ? "" : note;
            if ((evidence == Evidence.UNKNOWN || evidence == Evidence.NOT_RECORDED) && value.isPresent())
                throw new IllegalArgumentException("unknown facts carry no value");
		this.evidence = evidence;
		this.value = value;
		this.note = note;
	}
        static Fact of(Evidence e, long v, String note) { return new Fact(e, OptionalLong.of(v), note); }
        static Fact none(Evidence e, String note) { return new Fact(e, OptionalLong.empty(), note); }
    }

    /**
     * One grouped item line. {@code category} is a display grouping (Food, Prayer restoration, Teleport,
     * Runes, Charges / wear, ...). {@code basis} is the recorded source text of the first contributing event.
     */
    public static final class Line {
	private final int itemId;
	private final String name;
	private final String unit;
	private final long quantity;
	private final OptionalLong gp;
	private final Evidence evidence;
	private final String category;
	private final String basis;
	public Line(int itemId, String name, String unit, long quantity, OptionalLong gp, Evidence evidence, String category, String basis) {
		this.itemId = itemId;
		this.name = name;
		this.unit = unit;
		this.quantity = quantity;
		this.gp = gp;
		this.evidence = evidence;
		this.category = category;
		this.basis = basis;
	}
	public int itemId() { return itemId; }
	public String name() { return name; }
	public String unit() { return unit; }
	public long quantity() { return quantity; }
	public OptionalLong gp() { return gp; }
	public Evidence evidence() { return evidence; }
	public String category() { return category; }
	public String basis() { return basis; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Line)) return false;
		Line o = (Line) other;
		return itemId == o.itemId && java.util.Objects.equals(name, o.name) && java.util.Objects.equals(unit, o.unit) && quantity == o.quantity && java.util.Objects.equals(gp, o.gp) && java.util.Objects.equals(evidence, o.evidence) && java.util.Objects.equals(category, o.category) && java.util.Objects.equals(basis, o.basis);
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, name, unit, quantity, gp, evidence, category, basis); }
	@Override public String toString() { return "Line[" + "itemId=" + itemId + ", " + "name=" + name + ", " + "unit=" + unit + ", " + "quantity=" + quantity + ", " + "gp=" + gp + ", " + "evidence=" + evidence + ", " + "category=" + category + ", " + "basis=" + basis + "]"; }
}

    /** Why a takeaway was chosen. Rules are evaluated in this priority order; at most one is shown. */
    public enum Rule {
        RECORDING_INCOMPLETE,
        DEATH_BEFORE_VERIFIED_KILL,
        UNATTRIBUTED_SUPPLY_USE,
        ESTIMATES_ONLY,
        NO_SUPPLY_OBSERVED
    }
    public static final class Takeaway {
	private final Rule rule;
	private final String text;
	public Takeaway(Rule rule, String text) {
		this.rule = rule;
		this.text = text;
	}
	public Rule rule() { return rule; }
	public String text() { return text; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Takeaway)) return false;
		Takeaway o = (Takeaway) other;
		return java.util.Objects.equals(rule, o.rule) && java.util.Objects.equals(text, o.text);
	}
	@Override public int hashCode() { return java.util.Objects.hash(rule, text); }
	@Override public String toString() { return "Takeaway[" + "rule=" + rule + ", " + "text=" + text + "]"; }
}

    public static final class Debrief {
	private final String tripId;
	private final String boss;
	private final Outcome outcome;
	private final String endReason;
	private final long startMillis;
	private final OptionalLong endMillis;
	private final Fact verifiedKills;
	private final Fact observedDeaths;
	private final Fact durationMillis;
	private final List<Line> loot;
	private final Fact lootValue;
	private final Evidence lootCompleteness;
	private final List<Line> observedSupplies;
	private final List<Line> estimatedSupplies;
	private final Fact observedSupplyCost;
	private final Fact estimatedSupplyCost;
	private final Evidence supplyCoverage;
	private final Fact unattributedSupplyUses;
	private final Fact broughtVersusReturned;
	private final Optional<Takeaway> takeaway;
	private final List<String> limitations;
	public String tripId() { return tripId; }
	public String boss() { return boss; }
	public Outcome outcome() { return outcome; }
	public String endReason() { return endReason; }
	public long startMillis() { return startMillis; }
	public OptionalLong endMillis() { return endMillis; }
	public Fact verifiedKills() { return verifiedKills; }
	public Fact observedDeaths() { return observedDeaths; }
	public Fact durationMillis() { return durationMillis; }
	public List<Line> loot() { return loot; }
	public Fact lootValue() { return lootValue; }
	public Evidence lootCompleteness() { return lootCompleteness; }
	public List<Line> observedSupplies() { return observedSupplies; }
	public List<Line> estimatedSupplies() { return estimatedSupplies; }
	public Fact observedSupplyCost() { return observedSupplyCost; }
	public Fact estimatedSupplyCost() { return estimatedSupplyCost; }
	public Evidence supplyCoverage() { return supplyCoverage; }
	public Fact unattributedSupplyUses() { return unattributedSupplyUses; }
	public Fact broughtVersusReturned() { return broughtVersusReturned; }
	public Optional<Takeaway> takeaway() { return takeaway; }
	public List<String> limitations() { return limitations; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Debrief)) return false;
		Debrief o = (Debrief) other;
		return java.util.Objects.equals(tripId, o.tripId) && java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(outcome, o.outcome) && java.util.Objects.equals(endReason, o.endReason) && startMillis == o.startMillis && java.util.Objects.equals(endMillis, o.endMillis) && java.util.Objects.equals(verifiedKills, o.verifiedKills) && java.util.Objects.equals(observedDeaths, o.observedDeaths) && java.util.Objects.equals(durationMillis, o.durationMillis) && java.util.Objects.equals(loot, o.loot) && java.util.Objects.equals(lootValue, o.lootValue) && java.util.Objects.equals(lootCompleteness, o.lootCompleteness) && java.util.Objects.equals(observedSupplies, o.observedSupplies) && java.util.Objects.equals(estimatedSupplies, o.estimatedSupplies) && java.util.Objects.equals(observedSupplyCost, o.observedSupplyCost) && java.util.Objects.equals(estimatedSupplyCost, o.estimatedSupplyCost) && java.util.Objects.equals(supplyCoverage, o.supplyCoverage) && java.util.Objects.equals(unattributedSupplyUses, o.unattributedSupplyUses) && java.util.Objects.equals(broughtVersusReturned, o.broughtVersusReturned) && java.util.Objects.equals(takeaway, o.takeaway) && java.util.Objects.equals(limitations, o.limitations);
	}
	@Override public int hashCode() { return java.util.Objects.hash(tripId, boss, outcome, endReason, startMillis, endMillis, verifiedKills, observedDeaths, durationMillis, loot, lootValue, lootCompleteness, observedSupplies, estimatedSupplies, observedSupplyCost, estimatedSupplyCost, supplyCoverage, unattributedSupplyUses, broughtVersusReturned, takeaway, limitations); }
	@Override public String toString() { return "Debrief[" + "tripId=" + tripId + ", " + "boss=" + boss + ", " + "outcome=" + outcome + ", " + "endReason=" + endReason + ", " + "startMillis=" + startMillis + ", " + "endMillis=" + endMillis + ", " + "verifiedKills=" + verifiedKills + ", " + "observedDeaths=" + observedDeaths + ", " + "durationMillis=" + durationMillis + ", " + "loot=" + loot + ", " + "lootValue=" + lootValue + ", " + "lootCompleteness=" + lootCompleteness + ", " + "observedSupplies=" + observedSupplies + ", " + "estimatedSupplies=" + estimatedSupplies + ", " + "observedSupplyCost=" + observedSupplyCost + ", " + "estimatedSupplyCost=" + estimatedSupplyCost + ", " + "supplyCoverage=" + supplyCoverage + ", " + "unattributedSupplyUses=" + unattributedSupplyUses + ", " + "broughtVersusReturned=" + broughtVersusReturned + ", " + "takeaway=" + takeaway + ", " + "limitations=" + limitations + "]"; }

        public Debrief(String tripId, String boss, Outcome outcome, String endReason, long startMillis, OptionalLong endMillis, Fact verifiedKills, Fact observedDeaths, Fact durationMillis, List<Line> loot, Fact lootValue, Evidence lootCompleteness, List<Line> observedSupplies, List<Line> estimatedSupplies, Fact observedSupplyCost, Fact estimatedSupplyCost, Evidence supplyCoverage, Fact unattributedSupplyUses, Fact broughtVersusReturned, Optional<Takeaway> takeaway, List<String> limitations) {
            loot = List.copyOf(loot);
            observedSupplies = List.copyOf(observedSupplies);
            estimatedSupplies = List.copyOf(estimatedSupplies);
            limitations = List.copyOf(limitations);
            Objects.requireNonNull(takeaway);
		this.tripId = tripId;
		this.boss = boss;
		this.outcome = outcome;
		this.endReason = endReason;
		this.startMillis = startMillis;
		this.endMillis = endMillis;
		this.verifiedKills = verifiedKills;
		this.observedDeaths = observedDeaths;
		this.durationMillis = durationMillis;
		this.loot = loot;
		this.lootValue = lootValue;
		this.lootCompleteness = lootCompleteness;
		this.observedSupplies = observedSupplies;
		this.estimatedSupplies = estimatedSupplies;
		this.observedSupplyCost = observedSupplyCost;
		this.estimatedSupplyCost = estimatedSupplyCost;
		this.supplyCoverage = supplyCoverage;
		this.unattributedSupplyUses = unattributedSupplyUses;
		this.broughtVersusReturned = broughtVersusReturned;
		this.takeaway = takeaway;
		this.limitations = limitations;
	}
    }

    static boolean estimate(Event e) { return e.source().startsWith("Estimate"); }

    /**
     * @param trip the ledger's projection of this trip
     * @param events this trip's accepted events, in append order (START first)
     * @param unattributedSupplyEvents unassigned supply observations of the same login inside the trip window
     * @param live whether the recorder still holds this trip open
     */
    public static Debrief of(Trip trip, List<Event> events, long unattributedSupplyEvents, boolean live) {
        Objects.requireNonNull(trip);
        Objects.requireNonNull(events);
        Event last = events.isEmpty() ? null : events.get(events.size() - 1);
        boolean interrupted = last != null && last.kind() == Kind.INTERRUPT;
        boolean finished = last != null && last.kind() == Kind.FINISH;
        long kills = trip.verifiedKills().orElse(0);
        long deaths = trip.observedDeaths();

        Outcome outcome;
        if (live) outcome = Outcome.IN_PROGRESS;
        else if (interrupted) outcome = Outcome.INTERRUPTED;
        else if (!finished) outcome = Outcome.UNCLOSED;
        else if (deaths > 0 && kills == 0) outcome = Outcome.FAILED_ATTEMPT;
        else if (deaths > 0) outcome = Outcome.DIED_AFTER_KILLS;
        else outcome = Outcome.ENDED;
        boolean incomplete = outcome == Outcome.INTERRUPTED || outcome == Outcome.UNCLOSED;

        Fact killFact = kills > 0
            ? Fact.of(Evidence.OBSERVED, kills, "Game KC message paired with a witnessed defeat; missed pairings are not counted")
            : Fact.none(Evidence.UNKNOWN, "No verified kill recorded; this does not prove zero kills");
        Fact deathFact = Fact.of(Evidence.OBSERVED, deaths, "Witnessed local-player deaths attributed to this trip");

        Fact duration;
        if (outcome == Outcome.IN_PROGRESS) duration = Fact.none(Evidence.UNKNOWN, "Trip still in progress");
        else if (finished && trip.endMillis().isPresent())
            duration = Fact.of(Evidence.OBSERVED, Math.max(0, trip.endMillis().getAsLong() - trip.startMillis()),
                "First recorded boss activity to recorded trip end (" + trip.endReason() + ")");
        else if (interrupted)
            duration = Fact.none(Evidence.UNKNOWN, "Recording was interrupted (" + trip.endReason() + "); end time is not reliable");
        else duration = Fact.none(Evidence.UNKNOWN, "No recorded trip end");

        var lootLines = lines(events, Kind.LOOT, null);
        Fact lootValue = value(lootLines, lootLines.isEmpty() ? "No loot observed" : "");
        var observed = lines(events, Kind.SUPPLY, Boolean.FALSE);
        var estimated = lines(events, Kind.SUPPLY, Boolean.TRUE);
        Fact observedCost = value(observed, observed.isEmpty() ? "No directly observed supply use" : "");
        Fact estimatedCost = value(estimated, estimated.isEmpty() ? "No charge or wear estimate" : "");
        if (estimatedCost.evidence() == Evidence.OBSERVED)
            estimatedCost = new Fact(Evidence.ESTIMATED, estimatedCost.value(), "Estimate rules; not measured");
        else if (estimatedCost.evidence() == Evidence.PARTIAL)
            estimatedCost = new Fact(Evidence.PARTIAL, estimatedCost.value(), "Estimate rules; some estimates have no price");

        Fact unattributed = unattributedSupplyEvents > 0
            ? Fact.of(Evidence.OBSERVED, unattributedSupplyEvents,
                "Supply uses recorded during this trip's window that could not be linked to it")
            : Fact.of(Evidence.OBSERVED, 0, "");
        Evidence coverage;
        if (observed.isEmpty() && estimated.isEmpty()) coverage = Evidence.UNKNOWN;
        else if (incomplete || unattributedSupplyEvents > 0 || outcome == Outcome.IN_PROGRESS) coverage = Evidence.PARTIAL;
        else coverage = Evidence.OBSERVED;

        Fact brought = Fact.none(Evidence.NOT_RECORDED,
            "Trip records do not store carried stock at trip start or end; brought-versus-returned is unavailable");

        var limitations = new ArrayList<String>();
        limitations.add("Observed loot only; completeness is not proven.");
        limitations.add("Supplies TPT does not track are not listed. An absent supply is not proof it was unused.");
        if (!estimated.isEmpty()) limitations.add("Charge and wear lines are estimates, kept apart from observed use.");
        if (lootValue.evidence() == Evidence.PARTIAL || observedCost.evidence() == Evidence.PARTIAL)
            limitations.add("Some items have no cached price; GP totals cover priced items only.");
        if (incomplete) limitations.add("This record did not close normally; later activity may be missing.");

        Optional<Takeaway> takeaway = Optional.empty();
        if (outcome != Outcome.IN_PROGRESS) {
            if (incomplete) takeaway = Optional.of(new Takeaway(Rule.RECORDING_INCOMPLETE,
                outcome == Outcome.INTERRUPTED
                    ? "Recording was interrupted (" + trip.endReason() + "), so kills, loot and supplies may be incomplete."
                    : "This trip was never closed, so kills, loot and supplies may be incomplete."));
            else if (outcome == Outcome.FAILED_ATTEMPT) takeaway = Optional.of(new Takeaway(Rule.DEATH_BEFORE_VERIFIED_KILL,
                "You died before any verified kill was recorded on this trip."));
            else if (unattributedSupplyEvents > 0) takeaway = Optional.of(new Takeaway(Rule.UNATTRIBUTED_SUPPLY_USE,
                "Supply tracking was partial: " + unattributedSupplyEvents + " supply use" + (unattributedSupplyEvents == 1 ? "" : "s")
                    + " during this trip could not be linked to it, so consumption may be higher than shown."));
            else if (observed.isEmpty() && !estimated.isEmpty()) takeaway = Optional.of(new Takeaway(Rule.ESTIMATES_ONLY,
                "Only estimated charge or wear use was recorded; no food, potion or teleport use was observed on this trip."));
            else if (observed.isEmpty() && kills > 0) takeaway = Optional.of(new Takeaway(Rule.NO_SUPPLY_OBSERVED,
                "No supply use was recorded on this trip; consumption is unknown, not zero."));
        }

        return new Debrief(trip.id(), trip.boss(), outcome, trip.endReason(), trip.startMillis(), trip.endMillis(),
            killFact, deathFact, duration, lootLines, lootValue, Evidence.UNKNOWN, observed, estimated,
            observedCost, estimatedCost, coverage, unattributed, brought, takeaway, limitations);
    }

    /** @param estimates null = all events of the kind; TRUE = estimate-basis only; FALSE = observed-basis only */
    private static List<Line> lines(List<Event> events, Kind kind, Boolean estimates) {
        final class Key {
	private final int id;
	private final String unit;
	public Key(int id, String unit) {
		this.id = id;
		this.unit = unit;
	}
	public int id() { return id; }
	public String unit() { return unit; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Key)) return false;
		Key o = (Key) other;
		return id == o.id && java.util.Objects.equals(unit, o.unit);
	}
	@Override public int hashCode() { return java.util.Objects.hash(id, unit); }
	@Override public String toString() { return "Key[" + "id=" + id + ", " + "unit=" + unit + "]"; }
}
        final class Acc { String name, basis; long count, gp; boolean allPriced = true; }
        Map<Key, Acc> grouped = new LinkedHashMap<>();
        for (Event e : events) {
            if (e.kind() != kind) continue;
            if (estimates != null && estimate(e) != estimates) continue;
            String unit = kind == Kind.SUPPLY && e.unit().equals("items") &&
                gg.feral.burrow.inventory.SupplyCatalog.rune(e.itemId()).isPresent() ? "runes" : e.unit();
            var potion = BossTripLedger.doseFamily(e);
            Acc a = grouped.computeIfAbsent(new Key(potion == null ? e.itemId() : potion.primary().id(), unit), ignored -> new Acc());
            if (a.name == null) { a.name = potion == null ? e.itemName() : potion.name(); a.basis = e.source(); }
            a.count = Math.addExact(a.count, e.quantity());
            if (e.unitPriceGp() == null) a.allPriced = false;
            else if (a.allPriced) {
                try { a.gp = Math.addExact(a.gp, Math.multiplyExact(e.quantity(), e.unitPriceGp())); }
                catch (ArithmeticException overflow) { a.allPriced = false; }
            }
        }
        Evidence state = Boolean.TRUE.equals(estimates) ? Evidence.ESTIMATED : Evidence.OBSERVED;
        var out = new ArrayList<Line>();
        grouped.forEach((k, a) -> out.add(new Line(k.id(), a.name, k.unit(), a.count,
            a.allPriced ? OptionalLong.of(a.gp) : OptionalLong.empty(), state,
            category(k.id(), k.unit(), kind), a.basis)));
        return List.copyOf(out);
    }

    private static String category(int id, String unit, Kind kind) {
        if (kind == Kind.LOOT) return "Loot";
        if (unit.equals("charges") || unit.equals("scales") || unit.equals("darts") || unit.equals("points"))
            return "Charges / wear";
        if (unit.equals("runes")) return "Runes";
        return gg.feral.burrow.inventory.SupplyCatalog.consumable(id).map(f -> f.role().label).orElse("Other");
    }

    /** OBSERVED when every line is priced, PARTIAL when some are (sum of priced lines), UNKNOWN when none. */
    private static Fact value(List<Line> lines, String emptyNote) {
        if (lines.isEmpty()) return Fact.none(Evidence.UNKNOWN, emptyNote);
        long sum = 0; int priced = 0;
        try {
            for (Line l : lines) if (l.gp().isPresent()) { sum = Math.addExact(sum, l.gp().getAsLong()); priced++; }
        } catch (ArithmeticException overflow) { return Fact.none(Evidence.UNKNOWN, "Value overflow"); }
        if (priced == 0) return Fact.none(Evidence.UNKNOWN, "No cached prices");
        if (priced < lines.size())
            return Fact.of(Evidence.PARTIAL, sum, priced + " of " + lines.size() + " item types priced");
        return Fact.of(Evidence.OBSERVED, sum, "RuneLite cached GE at observation time");
    }

    /**
     * Minimal plain-text rendering for verification and fallback presentation. Sporks owns the final layout;
     * this keeps every evidence state worded differently so nothing unknown reads as zero.
     */
    public static List<String> summaryLines(Debrief d) {
        var out = new ArrayList<String>();
        out.add("Outcome: " + d.outcome().label);
        out.add("Verified kills: " + count(d.verifiedKills()) + " · deaths observed: " + count(d.observedDeaths()));
        out.add("Duration: " + (d.durationMillis().value().isPresent()
            ? duration(d.durationMillis().value().getAsLong()) : "unknown"));
        out.add("Loot: " + (d.loot().isEmpty() ? "none observed" : d.loot().size() + " observed item types")
            + " · value " + gp(d.lootValue()));
        out.add("Observed supplies: " + (d.observedSupplies().isEmpty() ? "none recorded" : d.observedSupplies().size() + " types")
            + " · cost " + gp(d.observedSupplyCost()));
        if (!d.estimatedSupplies().isEmpty())
            out.add("Estimated charges/wear: " + d.estimatedSupplies().size() + " types · est. " + gp(d.estimatedSupplyCost()));
        if (d.unattributedSupplyUses().value().orElse(0) > 0)
            out.add("Unlinked supply uses in this window: " + d.unattributedSupplyUses().value().getAsLong());
        out.add("Brought vs returned: not recorded");
        d.takeaway().ifPresent(t -> out.add("Takeaway: " + t.text()));
        return List.copyOf(out);
    }

    private static String count(Fact f) {
        return gg.feral.burrow.Java11Compat.on(f.evidence(), __sel12 -> { switch (__sel12) {
case OBSERVED: return String.format(Locale.US, "%,d", f.value().getAsLong());
case PARTIAL: return "at least " + String.format(Locale.US, "%,d", f.value().getAsLong());
case ESTIMATED: return "~" + String.format(Locale.US, "%,d", f.value().getAsLong());
default: return "unknown";
} });
    }
    private static String gp(Fact f) {
        if (f.value().isEmpty()) return "unknown";
        String n = String.format(Locale.US, "%,d gp", f.value().getAsLong());
        return gg.feral.burrow.Java11Compat.on(f.evidence(), __sel13 -> { switch (__sel13) {
case PARTIAL: return n + " (partial)";
case ESTIMATED: return "~" + n + " (estimate)";
default: return n;
} });
    }
    static String duration(long ms) {
        long s = ms / 1000, h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        return h > 0 ? h + "h " + m + "m" : m > 0 ? m + "m " + sec + "s" : sec + "s";
    }
}
