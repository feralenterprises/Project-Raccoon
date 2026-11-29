package gg.feral.burrow.core.activity;

import java.util.Objects;

/** One number plus its evidence. {@code value} is meaningful only when {@link #present()} is true. */
public final class Fact {
	private final Evidence evidence;
	private final long value;
	private final String note;
	public Evidence evidence() { return evidence; }
	public long value() { return value; }
	public String note() { return note; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Fact)) return false;
		Fact o = (Fact) other;
		return java.util.Objects.equals(evidence, o.evidence) && value == o.value && java.util.Objects.equals(note, o.note);
	}
	@Override public int hashCode() { return java.util.Objects.hash(evidence, value, note); }
	@Override public String toString() { return "Fact[" + "evidence=" + evidence + ", " + "value=" + value + ", " + "note=" + note + "]"; }

    public Fact(Evidence evidence, long value, String note) {
        Objects.requireNonNull(evidence, "evidence");
        note = note == null ? "" : note;
        if (evidence == Evidence.UNAVAILABLE || evidence == Evidence.NOT_APPLICABLE) value = 0;
		this.evidence = evidence;
		this.value = value;
		this.note = note;
	}
    public boolean present() { return evidence != Evidence.UNAVAILABLE && evidence != Evidence.NOT_APPLICABLE; }
    public static Fact observed(long value) { return new Fact(Evidence.OBSERVED, value, ""); }
    public static Fact partial(long value, String note) { return new Fact(Evidence.PARTIAL, value, note); }
    public static Fact estimated(long value, String note) { return new Fact(Evidence.ESTIMATED, value, note); }
    public static Fact unavailable(String note) { return new Fact(Evidence.UNAVAILABLE, 0, note); }
    public static Fact notApplicable(String note) { return new Fact(Evidence.NOT_APPLICABLE, 0, note); }
}
