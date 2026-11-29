package gg.feral.burrow.core;

import gg.feral.burrow.core.RareDropTable.Drop;
import java.util.*;

/**
 * BF-M3: chance that an account has received at least one enhanced crystal weapon seed from the Gauntlet,
 * given VERIFIED completion counts. Pure calculation: no client reads, persistence, UI or game actions.
 *
 * <p>Rates come only from the BF-M1 {@link RareDropTable} non-Outfitter encounters (regular 1/2,000, Corrupted 1/400
 * per completed run). Counts are kept per mode and never pooled: one Corrupted completion is one Corrupted roll and
 * never also a regular roll. {@code P(at least one) = 1 - prod_e (1 - p_e)^n_e}.
 *
 * <p>Evidence rules:
 * <ul>
 *   <li>A count is accepted only as a {@link VerifiedCompletions}: an observed (non-manual) source. Unknown is never 0.</li>
 *   <li>{@link #fromStore} reads only versioned, mode-specific completion evidence. The general
 *       Rare Drop Tracker continues to fence all Gauntlet KC rows.</li>
 *   <li>One mode known: the result is a LOWER BOUND (more runs can only raise it). Neither known: UNKNOWN.</li>
 * </ul>
 * The probability describes luck so far. It is not progress toward a drop and must never drive a progress bar:
 * each run is independent and earlier runs do not make the next one likelier.
 */
public final class GauntletSeedOdds {
    private GauntletSeedOdds() {}

    public static final String REGULAR = "The Gauntlet";
    public static final String CORRUPTED = "The Corrupted Gauntlet";
    public static final int ENHANCED_SEED = 25859;

    public enum State { UNKNOWN, LOWER_BOUND, COMPUTED }

    /** A completion count from an observed source. Manual entries and unknown values cannot be represented. */
    public static final class VerifiedCompletions {
	private final long completions;
	private final RareDropStore.Source source;
	private final long observedAtMillis;
	public long completions() { return completions; }
	public RareDropStore.Source source() { return source; }
	public long observedAtMillis() { return observedAtMillis; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof VerifiedCompletions)) return false;
		VerifiedCompletions o = (VerifiedCompletions) other;
		return completions == o.completions && java.util.Objects.equals(source, o.source) && observedAtMillis == o.observedAtMillis;
	}
	@Override public int hashCode() { return java.util.Objects.hash(completions, source, observedAtMillis); }
	@Override public String toString() { return "VerifiedCompletions[" + "completions=" + completions + ", " + "source=" + source + ", " + "observedAtMillis=" + observedAtMillis + "]"; }

        public VerifiedCompletions(long completions, RareDropStore.Source source, long observedAtMillis) {
            if (completions < 0) throw new IllegalArgumentException("completions");
            if (source == null || source == RareDropStore.Source.MANUAL)
                throw new IllegalArgumentException("only an observed source is a verified completion count");
		this.completions = completions;
		this.source = source;
		this.observedAtMillis = observedAtMillis;
	}
        /** Empty for an unknown count or a manual entry: those are never treated as verified. */
        public static Optional<VerifiedCompletions> from(RareDropStore.Effective e) {
            if (e == null || !e.known() || e.source() == null || e.source() == RareDropStore.Source.MANUAL) return Optional.empty();
            return Optional.of(new VerifiedCompletions(e.value().getAsLong(), e.source(), e.epochMillis()));
        }
    }

    /** Per-mode share: the chance from that mode's verified completions alone. */
    public static final class Contribution {
	private final String encounter;
	private final String rateText;
	private final Optional<VerifiedCompletions> count;
	private final OptionalDouble chance;
	public Contribution(String encounter, String rateText, Optional<VerifiedCompletions> count, OptionalDouble chance) {
		this.encounter = encounter;
		this.rateText = rateText;
		this.count = count;
		this.chance = chance;
	}
	public String encounter() { return encounter; }
	public String rateText() { return rateText; }
	public Optional<VerifiedCompletions> count() { return count; }
	public OptionalDouble chance() { return chance; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Contribution)) return false;
		Contribution o = (Contribution) other;
		return java.util.Objects.equals(encounter, o.encounter) && java.util.Objects.equals(rateText, o.rateText) && java.util.Objects.equals(count, o.count) && java.util.Objects.equals(chance, o.chance);
	}
	@Override public int hashCode() { return java.util.Objects.hash(encounter, rateText, count, chance); }
	@Override public String toString() { return "Contribution[" + "encounter=" + encounter + ", " + "rateText=" + rateText + ", " + "count=" + count + ", " + "chance=" + chance + "]"; }
}

    public static final class Result {
	private final State state;
	private final OptionalDouble atLeastOne;
	private final Contribution regular;
	private final Contribution corrupted;
	private final List<String> lines;
	public State state() { return state; }
	public OptionalDouble atLeastOne() { return atLeastOne; }
	public Contribution regular() { return regular; }
	public Contribution corrupted() { return corrupted; }
	public List<String> lines() { return lines; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Result)) return false;
		Result o = (Result) other;
		return java.util.Objects.equals(state, o.state) && java.util.Objects.equals(atLeastOne, o.atLeastOne) && java.util.Objects.equals(regular, o.regular) && java.util.Objects.equals(corrupted, o.corrupted) && java.util.Objects.equals(lines, o.lines);
	}
	@Override public int hashCode() { return java.util.Objects.hash(state, atLeastOne, regular, corrupted, lines); }
	@Override public String toString() { return "Result[" + "state=" + state + ", " + "atLeastOne=" + atLeastOne + ", " + "regular=" + regular + ", " + "corrupted=" + corrupted + ", " + "lines=" + lines + "]"; }

        public Result(State state, OptionalDouble atLeastOne, Contribution regular, Contribution corrupted, List<String> lines) { lines = List.copyOf(lines);
		this.state = state;
		this.atLeastOne = atLeastOne;
		this.regular = regular;
		this.corrupted = corrupted;
		this.lines = lines;
	}
        /** Text for the probability line; never phrased as progress, due, owed or guaranteed. */
        public String headline() { return lines.get(0); }
    }

    /** Store path: the dedicated success witness is the sole runtime authority. */
    public static Result fromStore(RareDropStore.State state) {
        if (state == null) return of(Optional.empty(), Optional.empty());
        return of(VerifiedCompletions.from(state.gauntletCompletion(GauntletCompletion.Mode.REGULAR)),
            VerifiedCompletions.from(state.gauntletCompletion(GauntletCompletion.Mode.CORRUPTED)));
    }

    public static Result of(Optional<VerifiedCompletions> regular, Optional<VerifiedCompletions> corrupted) {
        Objects.requireNonNull(regular, "regular");
        Objects.requireNonNull(corrupted, "corrupted");
        Drop reg = seed(REGULAR), cg = seed(CORRUPTED);
        OptionalDouble rNone = regular.map(c -> OptionalDouble.of(RareDropMath.none(List.of(reg), c.completions()))).orElse(OptionalDouble.empty());
        OptionalDouble cNone = corrupted.map(c -> OptionalDouble.of(RareDropMath.none(List.of(cg), c.completions()))).orElse(OptionalDouble.empty());
        Contribution rc = new Contribution(REGULAR, reg.rateText(), regular, chance(rNone));
        Contribution cc = new Contribution(CORRUPTED, cg.rateText(), corrupted, chance(cNone));

        State state;
        OptionalDouble p;
        if (rNone.isEmpty() && cNone.isEmpty()) { state = State.UNKNOWN; p = OptionalDouble.empty(); }
        else {
            double none = (rNone.isPresent() ? rNone.getAsDouble() : 1) * (cNone.isPresent() ? cNone.getAsDouble() : 1);
            p = OptionalDouble.of(clamp(1 - none));
            state = rNone.isPresent() && cNone.isPresent() ? State.COMPUTED : State.LOWER_BOUND;
        }
        return new Result(state, p, rc, cc, lines(state, p, regular, corrupted, reg, cg));
    }

    private static Drop seed(String encounter) {
        var e = RareDropTable.nonOutfitterEncounter(encounter)
            .orElseThrow(() -> new IllegalStateException("BF-M1 encounter missing: " + encounter));
        return e.drops().stream().filter(d -> d.itemId() == ENHANCED_SEED).findFirst()
            .orElseThrow(() -> new IllegalStateException("enhanced seed rate missing: " + encounter));
    }
    private static OptionalDouble chance(OptionalDouble none) {
        return none.isPresent() ? OptionalDouble.of(clamp(1 - none.getAsDouble())) : OptionalDouble.empty();
    }
    private static double clamp(double x) { return x <= 0 ? 0 : Math.min(1, x); }

    private static List<String> lines(State state, OptionalDouble p, Optional<VerifiedCompletions> regular,
                                      Optional<VerifiedCompletions> corrupted, Drop reg, Drop cg) {
        List<String> out = new ArrayList<>();
        switch (state) {
case UNKNOWN: out.add("Enhanced seed chance: unknown. No verified Gauntlet completion count yet."); break;
case LOWER_BOUND: out.add("Chance of at least one enhanced seed so far: at least "
                + RareDropMath.percent(p.getAsDouble()) + " (" + (regular.isEmpty() ? "regular" : "Corrupted")
                + " completions not verified)."); break;
case COMPUTED: out.add("Chance of at least one enhanced seed so far: " + RareDropMath.percent(p.getAsDouble()) + "."); break;
}
        out.add("Verified completions: regular " + count(regular) + ", Corrupted " + count(corrupted) + ".");
        out.add("Rates per completed run: " + reg.rateText() + " regular, " + cg.rateText()
            + " Corrupted. Each run is independent; earlier runs do not make the next one likelier.");
        return out;
    }
    private static String count(Optional<VerifiedCompletions> c) {
        return c.map(v -> String.format(Locale.ROOT, "%,d", v.completions())).orElse("not verified");
    }
}
