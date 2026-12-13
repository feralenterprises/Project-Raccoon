package com.feralenterprises.raccoon.playtest.r02.shared.pvp;

import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecord.DeathRecap;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecord.EndReason;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecord.Kind;
import com.feralenterprises.raccoon.playtest.r02.shared.pvp.FightRecord.TimelineEntry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PVP-001: the last {@link #MAX_FIGHTS} fights of one account, newest first, as tab-separated lines under a
 * {@link #HEADER} line (the Burrow TPT-PVP-PANEL-01 format). Stored in the account store's own folder as
 * {@code <account>.pvp}; written atomically. Unreadable lines are skipped; a fight missing its main line is dropped,
 * never invented.
 */
public final class PvpFightCodec {
	private PvpFightCodec() { }

	public static final String HEADER = "PVP1";
	public static final int MAX_FIGHTS = 10;

	public static String storageName(String account) {
		if (account == null || !account.matches("live-[0-9a-f]{12}")) throw new IllegalArgumentException("live account key required");
		return account + ".pvp";
	}

	public static Path file(Path dir, String account) { return dir.resolve(storageName(account)); }

	/** Newest first; empty when the file does not exist. */
	public static List<FightRecord> read(Path dir, String account) throws IOException {
		Path f = file(dir, account);
		if (!Files.exists(f)) return List.of();
		return decode(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
	}

	public static void write(Path dir, String account, List<FightRecord> fights) throws IOException {
		Path f = file(dir, account);
		Files.createDirectories(f.getParent());
		Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
		Files.write(tmp, encode(fights).getBytes(StandardCharsets.UTF_8));
		Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	public static String encode(List<FightRecord> fights) {
		StringBuilder b = new StringBuilder(HEADER);
		int n = 0;
		for (FightRecord f : fights) {
			if (n++ == MAX_FIGHTS) break;
			line(b, "F", f.id, f.mode.name(), f.startedAtMs, f.endedAtMs, f.durationTicks, opt(f.wildernessLevel), f.damageDealt,
				f.hitsLanded, f.zeroHits, f.splashes, f.damageTaken, f.hitsTaken, opt(f.foodEaten), opt(f.brewDosesUsed),
				opt(f.otherDosesUsed), f.outcome.name(), f.outcomeAuto ? 1 : 0, f.endReason.name());
			for (TimelineEntry e : f.timeline) line(b, "T", f.id, e.tick, e.kind.name(), clean(e.text));
			DeathRecap r = f.deathRecap;
			if (r != null) {
				line(b, "R", f.id, clean(r.summary), opt(r.hpBeforeFinalHit), r.finalDamage,
					r.protection == null ? "-" : clean(r.protection), opt(r.foodLeft), opt(r.brewDosesLeft));
				for (String l : r.lines) line(b, "L", f.id, clean(l));
				for (int[] p : r.trace) line(b, "H", f.id, p[0], p[1]);
				for (TimelineEntry m : r.moments) line(b, "M", f.id, m.tick, m.kind.name(), clean(m.text));
			}
		}
		return b.toString();
	}

	private static final class Partial {
		final String[] main;
		final List<TimelineEntry> timeline = new ArrayList<>();
		final List<String> recapLines = new ArrayList<>();
		final List<int[]> trace = new ArrayList<>();
		final List<TimelineEntry> moments = new ArrayList<>();
		String[] recap;
		Partial(String[] main) { this.main = main; }
	}

	public static List<FightRecord> decode(String raw) {
		String[] lines = raw.split("\n");
		if (lines.length == 0 || !HEADER.equals(lines[0].trim())) return List.of();
		Map<String, Partial> byId = new LinkedHashMap<>();
		for (int i = 1; i < lines.length; i++) {
			String[] f = lines[i].split("\t", -1);
			if (f.length < 2) continue;
			String id = f[1];
			Partial p = byId.get(id);
			try {
				switch (f[0]) {
					case "F": if (f.length == 19 && p == null) byId.put(id, new Partial(f)); break;
					case "T": if (p != null && f.length == 5) p.timeline.add(new TimelineEntry(Long.parseLong(f[2]), Kind.valueOf(f[3]), f[4])); break;
					case "R": if (p != null && f.length == 8 && p.recap == null) p.recap = f; break;
					case "L": if (p != null && f.length == 3) p.recapLines.add(f[2]); break;
					case "H": if (p != null && f.length == 4) p.trace.add(new int[] {Integer.parseInt(f[2]), Integer.parseInt(f[3])}); break;
					case "M": if (p != null && f.length == 5) p.moments.add(new TimelineEntry(Long.parseLong(f[2]), Kind.valueOf(f[3]), f[4])); break;
					default: break;
				}
			} catch (IllegalArgumentException unreadable) { /* skip the line */ }
		}
		List<FightRecord> out = new ArrayList<>();
		for (Partial p : byId.values()) {
			try { out.add(build(p)); } catch (RuntimeException unreadable) { /* drop the fight */ }
			if (out.size() == MAX_FIGHTS) break;
		}
		return List.copyOf(out);
	}

	private static FightRecord build(Partial p) {
		String[] f = p.main;
		DeathRecap recap = null;
		if (p.recap != null) {
			String[] r = p.recap;
			recap = new DeathRecap(r[2], p.recapLines, parseOpt(r[3]), Integer.parseInt(r[4]), "-".equals(r[5]) ? null : r[5],
				parseOpt(r[6]), parseOpt(r[7]), p.trace, p.moments);
		}
		return new FightRecord(f[1], PvpMode.parse(f[2]), Long.parseLong(f[3]), Long.parseLong(f[4]), Long.parseLong(f[5]),
			parseOpt(f[6]), Integer.parseInt(f[7]), Integer.parseInt(f[8]), Integer.parseInt(f[9]), Integer.parseInt(f[10]),
			Integer.parseInt(f[11]), Integer.parseInt(f[12]), parseOpt(f[13]), parseOpt(f[14]), parseOpt(f[15]),
			FightOutcome.parse(f[16]), "1".equals(f[17]), EndReason.parse(f[18]), p.timeline, recap);
	}

	private static void line(StringBuilder b, Object... fields) {
		b.append('\n');
		for (int i = 0; i < fields.length; i++) {
			if (i > 0) b.append('\t');
			b.append(fields[i]);
		}
	}

	private static String opt(Integer v) { return v == null ? "-" : v.toString(); }
	private static Integer parseOpt(String v) { return "-".equals(v) ? null : Integer.valueOf(v); }
	private static String clean(String s) { return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' '); }
}
