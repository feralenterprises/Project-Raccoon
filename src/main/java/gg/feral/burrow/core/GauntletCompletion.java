package gg.feral.burrow.core;

import java.util.Optional;
import java.util.regex.Pattern;

/** Exact, mode-specific game completion lines, independent of the general boss KC parser. */
public final class GauntletCompletion {
	private final Mode mode;
	private final long count;
	public Mode mode() { return mode; }
	public long count() { return count; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof GauntletCompletion)) return false;
		GauntletCompletion o = (GauntletCompletion) other;
		return java.util.Objects.equals(mode, o.mode) && count == o.count;
	}
	@Override public int hashCode() { return java.util.Objects.hash(mode, count); }
	@Override public String toString() { return "GauntletCompletion[" + "mode=" + mode + ", " + "count=" + count + "]"; }

    public enum Mode {
        REGULAR(GauntletSeedOdds.REGULAR), CORRUPTED(GauntletSeedOdds.CORRUPTED);

        private final String encounter;
        Mode(String encounter) { this.encounter = encounter; }
        public String encounter() { return encounter; }
    }

    // RuneLite chat commands and Dink's completion parser. The unqualified
    // "Gauntlet" here is the regular-mode label in this exact game-message format.
    private static final Pattern COMPLETION = Pattern.compile(
        "^Your (Gauntlet|Corrupted Gauntlet) completion count is: ?([0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)\\.?$");

    public GauntletCompletion(Mode mode, long count) {
        if (mode == null || count <= 0 || count > Integer.MAX_VALUE)
            throw new IllegalArgumentException("A success message reports a positive completion count");
		this.mode = mode;
		this.count = count;
	}

    public static Optional<GauntletCompletion> parse(String message) {
        var match = COMPLETION.matcher(CollectionLogParser.clean(message));
        if (!match.matches()) return Optional.empty();
        var mode = match.group(1).equals("Gauntlet") ? Mode.REGULAR : Mode.CORRUPTED;
        try {
            return Optional.of(new GauntletCompletion(mode, Integer.parseInt(match.group(2).replace(",", ""))));
        } catch (IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }
}
