package gg.feral.burrow.core;

import java.util.*;

/** Build 20 combat triangle: Melee red, Ranged green, Magic blue (owner-approved accents). */
public enum CombatStyle {
    MELEE("Melee", 0xD85A50), RANGED("Ranged", 0x53B87A), MAGIC("Magic", 0x5B9EE5);
    private final String label; private final int rgb;
    CombatStyle(String label, int rgb) { this.label = label; this.rgb = rgb; }
    public String label() { return label; }
    public int rgb() { return rgb; }
    public static Optional<CombatStyle> parse(String s) {
        if (s == null) return Optional.empty();
        String t = s.trim().toLowerCase(Locale.ROOT);
        if (t.startsWith("melee")) return Optional.of(MELEE);
        if (t.startsWith("ranged") || t.startsWith("range")) return Optional.of(RANGED);
        if (t.startsWith("magic") || t.startsWith("mage")) return Optional.of(MAGIC);
        return Optional.empty();
    }
    /** Primary style plus the ordered set of every style the method requires. */
    public static final class Styles {
	private final CombatStyle primary;
	private final List<CombatStyle> required;
	public CombatStyle primary() { return primary; }
	public List<CombatStyle> required() { return required; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Styles)) return false;
		Styles o = (Styles) other;
		return java.util.Objects.equals(primary, o.primary) && java.util.Objects.equals(required, o.required);
	}
	@Override public int hashCode() { return java.util.Objects.hash(primary, required); }
	@Override public String toString() { return "Styles[" + "primary=" + primary + ", " + "required=" + required + "]"; }

        public Styles(CombatStyle primary, List<CombatStyle> required) {
            required = List.copyOf(required);
            if (primary != null && !required.contains(primary)) throw new IllegalArgumentException("primary not required");
		this.primary = primary;
		this.required = required;
	}
        public boolean uses(CombatStyle s) { return required.contains(s); }
        public boolean hybrid() { return required.size() > 1; }
        public static final Styles NONE = new Styles(null, List.of());
    }
}
