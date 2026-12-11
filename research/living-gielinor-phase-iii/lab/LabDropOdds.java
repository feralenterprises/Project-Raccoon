package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.shared.DropOdds;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * LAB REPRODUCTION of the host's Zulrah drop model (RareDropTable "TPT-ZULRAH-AGG-001" and RareDropMath.any). The real
 * BurrowDropOdds needs the RuneLite client classpath, which this offline lab cannot load. Same eight entries, the same
 * grouped-roll formula and the same percent format; Zulrah only. The packaged host uses BurrowDropOdds.
 */
public final class LabDropOdds {
	private LabDropOdds() { }

	static final List<String> NAMES = List.of("Tanzanite fang", "Magic fang", "Serpentine visage", "Uncut onyx", "Tanzanite mutagen",
		"Magma mutagen", "Jar of swamp", "Pet snakeling");
	static final List<Integer> IDS = List.of(12922, 12932, 12927, 6571, 13200, 13201, 12936, 12921);

	public static final DropOdds MODEL = (encounter, itemId, kills) -> {
		if (!"zulrah".equals(encounter) || itemId != null || kills < 0) return Optional.empty();
		double unique = 4 / 1024.0 + 2 / 13107.36; // one roll: fang, fang, visage, onyx, two mutagens (mutually exclusive)
		double none = Math.exp(2 * kills * Math.log1p(-unique) + kills * Math.log1p(-1 / 3000.0) + kills * Math.log1p(-1 / 4000.0));
		double any = Math.max(0, 1 - none);
		String pct = any >= 0.9995 ? ">99.9%" : any > 0 && any < 0.0005 ? "<0.1%" : String.format(Locale.ROOT, "%.1f%%", any * 100);
		return Optional.of(new DropOdds.Result(String.format(Locale.ROOT, "%s by %,d eligible KC", pct, kills), NAMES, "", IDS));
	};
}
