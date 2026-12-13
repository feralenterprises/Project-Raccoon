package com.feralenterprises.raccoon.playtest.r02.objective;

import com.feralenterprises.raccoon.playtest.r02.objective.Objective.Cost;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective.Piece;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective.Requirement;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * OBJ-001: the objective sidecar of the existing account store, one file per opaque account key beside the account's
 * {@code .properties} record, written only on the store's single worker ({@code AccountStore.submitIntelligenceWork}).
 * Versioned and checksummed; written to a temporary file, synced, then moved over the old one, keeping the previous good
 * file as {@code .bak}. A damaged file is never trusted and never overwritten: it is renamed {@code .corrupt-<n>}, the
 * backup is tried, and the result says so. A file from a newer schema is left untouched and writes are refused.
 */
public final class ObjectiveBookFile {
	private ObjectiveBookFile() { }

	public static final String HEADER = "raccoon-objectives/1";
	private static final String GOALS_HEADER = "raccoon-objectives/2";
	static final int MAX_BYTES = 1024 * 1024;

	public enum LoadState { NEW, LOADED, RECOVERED_FROM_BACKUP, DAMAGED_STARTED_EMPTY, NEWER_VERSION }

	public static final class Loaded {
		public final ObjectiveBook book;
		public final LoadState state;
		Loaded(ObjectiveBook book, LoadState state) { this.book = book; this.state = state; }
		/** Writing would destroy something this build cannot read. */
		public boolean writable() { return state != LoadState.NEWER_VERSION; }
	}

	static Path file(Path dir, String account) {
		if (account == null || !account.matches("live-[0-9a-f]{12}")) throw new IllegalArgumentException("not a live account key");
		return dir.resolve(account + ".objectives");
	}

	public static Loaded read(Path dir, String account) throws IOException {
		Path f = file(dir, account), bak = f.resolveSibling(f.getFileName() + ".bak");
		if (!Files.exists(f) && !Files.exists(bak)) return new Loaded(ObjectiveBook.empty(account), LoadState.NEW);
		if (Files.exists(f)) {
			String text = Files.size(f) > MAX_BYTES ? null : new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
			if (text != null && text.startsWith("raccoon-objectives/") && header(text) == null)
				return new Loaded(ObjectiveBook.empty(account), LoadState.NEWER_VERSION);
			ObjectiveBook book = text == null ? null : parse(text, account);
			if (book != null) return new Loaded(book, LoadState.LOADED);
			quarantine(f);
		}
		if (Files.exists(bak) && Files.size(bak) <= MAX_BYTES) {
			ObjectiveBook book = parse(new String(Files.readAllBytes(bak), StandardCharsets.UTF_8), account);
			if (book != null) return new Loaded(book, LoadState.RECOVERED_FROM_BACKUP);
		}
		return new Loaded(ObjectiveBook.empty(account), LoadState.DAMAGED_STARTED_EMPTY);
	}

	/** Returns false when the file already holds exactly this book (no write). */
	public static boolean write(Path dir, ObjectiveBook book) throws IOException {
		Path f = file(dir, book.account);
		byte[] bytes = serialize(book).getBytes(StandardCharsets.UTF_8);
		if (bytes.length > MAX_BYTES) throw new IOException("objective book too large");
		Files.createDirectories(dir);
		if (Files.exists(f) && Files.size(f) <= MAX_BYTES) {
			byte[] existing = Files.readAllBytes(f);
			String text = new String(existing, StandardCharsets.UTF_8);
			if (text.startsWith("raccoon-objectives/") && header(text) == null) throw new IOException("newer objective book");
			if (Arrays.equals(existing, bytes)) return false;
		}
		Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
		Files.write(tmp, bytes, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
		try (FileChannel ch = FileChannel.open(tmp, StandardOpenOption.WRITE)) { ch.force(true); }
		if (Files.exists(f) && parse(new String(Files.readAllBytes(f), StandardCharsets.UTF_8), book.account) != null)
			Files.copy(f, f.resolveSibling(f.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
		try { Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
		catch (AtomicMoveNotSupportedException e) { Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING); }
		return true;
	}

	static String serialize(ObjectiveBook book) {
		StringBuilder body = new StringBuilder();
		for (Objective o : book.objectives) {
			line(body, "O", o.id, o.templateId, o.title, o.createdAt.toString(), o.state.name(), o.stateAt.toString(),
				String.join(",", o.relevantActivities), pairs(o.baseline));
			if (o.goal != null) {
				PersonalGoal g = o.goal;
				line(body, "G", o.id, g.scope.name(), g.metric.name(), g.loginId == null ? "" : g.loginId,
					instant(g.loginStarted), Long.toString(g.cursor), Long.toString(g.initial), Long.toString(g.progress),
					instant(g.verifiedAt));
			}
			for (int r = 0; r < o.requirements.size(); r++) {
				Requirement q = o.requirements.get(r);
				line(body, "R", o.id, q.kind.name(), q.key, q.label, Long.toString(q.target));
				for (int p = 0; p < q.pieces.size(); p++) {
					Piece pc = q.pieces.get(p);
					line(body, "P", o.id, Integer.toString(r), pc.key, pc.label, Integer.toString(pc.iconItemId), ids(pc.acceptedIds()));
					for (Cost c : pc.costs)
						line(body, "C", o.id, Integer.toString(r), Integer.toString(p), c.key, c.label, Long.toString(c.amount),
							ids(c.unitIds()), ids(c.exchangeIds()), c.source);
				}
			}
			ObjectiveLedger l = book.ledger(o.id);
			for (ObjectiveLedger.Contribution c : l.contributions.values())
				line(body, "L", o.id, c.recordId, c.activityKey, c.started.toString(), Long.toString(c.laps), Long.toString(c.activeSeconds),
					pairs(c.xp), pairs(c.items));
			for (ObjectiveLedger.Pause p : l.pauses) line(body, "Z", o.id, p.from.toString(), p.to == null ? "-" : p.to.toString());
			if (l.completion != null) line(body, "D", o.id, l.completion.at.toString(), l.completion.evidence);
		}
		String b = body.toString();
		String header = book.objectives.stream().anyMatch(o -> o.goal != null) ? GOALS_HEADER : HEADER;
		return header + "\n" + "account\t" + book.account + "\n" + b + "sha256\t" + sha(header + "\n" + book.account + "\n" + b) + "\n";
	}

	private static String header(String text) {
		if (text.startsWith(GOALS_HEADER + "\n")) return GOALS_HEADER;
		if (text.startsWith(HEADER + "\n")) return HEADER;
		return null;
	}

	private static String instant(Instant time) { return time == null ? "" : time.toString(); }
	private static Instant parseInstant(String time) { return time.isEmpty() ? null : Instant.parse(time); }

	/** Null when the text is not a complete, intact book for this account. */
	static ObjectiveBook parse(String text, String account) {
		try {
			String header = header(text);
			if (header == null || !text.endsWith("\n")) return null;
			String[] rows = text.substring(header.length() + 1).split("\n", -1);
			if (rows.length < 3 || !rows[0].equals("account\t" + account)) return null;
			String last = rows[rows.length - 2];
			if (!last.startsWith("sha256\t")) return null;
			StringBuilder body = new StringBuilder();
			for (int i = 1; i < rows.length - 2; i++) body.append(rows[i]).append('\n');
			if (!last.substring(7).equals(sha(header + "\n" + account + "\n" + body))) return null;

			Map<String, String[]> heads = new LinkedHashMap<>();
			Map<String, List<String[]>> reqs = new LinkedHashMap<>(), pieces = new LinkedHashMap<>(), costs = new LinkedHashMap<>();
			Map<String, ObjectiveLedger> ledgers = new LinkedHashMap<>();
			Map<String, Map<String, ObjectiveLedger.Contribution>> contrib = new LinkedHashMap<>();
			Map<String, List<ObjectiveLedger.Pause>> pauses = new LinkedHashMap<>();
			Map<String, ObjectiveLedger.Completion> done = new LinkedHashMap<>();
			Map<String, PersonalGoal> goals = new LinkedHashMap<>();
			for (int i = 1; i < rows.length - 2; i++) {
				String[] f = fields(rows[i]);
				String id = f[1];
				switch (f[0]) {
					case "O": if (f.length != 9 || heads.put(id, f) != null) return null; break;
					case "G": {
						if (!GOALS_HEADER.equals(header)) return null;
						need(f, 10, heads, id);
						PersonalGoal goal = new PersonalGoal(PersonalGoal.Scope.valueOf(f[2]), PersonalGoal.Metric.valueOf(f[3]),
							f[4].isEmpty() ? null : f[4], parseInstant(f[5]), Long.parseLong(f[6]), Long.parseLong(f[7]),
							Long.parseLong(f[8]), parseInstant(f[9]));
						if (goals.put(id, goal) != null) return null;
						break;
					}
					case "R": need(f, 6, heads, id); reqs.computeIfAbsent(id, k -> new ArrayList<>()).add(f); break;
					case "P": need(f, 7, heads, id); pieces.computeIfAbsent(id, k -> new ArrayList<>()).add(f); break;
					case "C": need(f, 10, heads, id); costs.computeIfAbsent(id, k -> new ArrayList<>()).add(f); break;
					case "L": {
						need(f, 9, heads, id);
						ObjectiveLedger.Contribution c = new ObjectiveLedger.Contribution(f[2], f[3], Instant.parse(f[4]),
							Long.parseLong(f[5]), Long.parseLong(f[6]), longPairs(f[7]), itemPairs(f[8]));
						if (contrib.computeIfAbsent(id, k -> new LinkedHashMap<>()).put(c.recordId, c) != null) return null;
						break;
					}
					case "Z": need(f, 4, heads, id); pauses.computeIfAbsent(id, k -> new ArrayList<>())
						.add(new ObjectiveLedger.Pause(Instant.parse(f[2]), "-".equals(f[3]) ? null : Instant.parse(f[3]))); break;
					case "D": need(f, 4, heads, id); if (done.put(id, new ObjectiveLedger.Completion(Instant.parse(f[2]), f[3])) != null) return null; break;
					default: return null;
				}
			}
			List<Objective> objectives = new ArrayList<>();
			for (Map.Entry<String, String[]> e : heads.entrySet()) {
				String id = e.getKey();
				String[] o = e.getValue();
				List<String[]> rq = reqs.getOrDefault(id, List.of());
				List<Requirement> requirements = new ArrayList<>();
				for (int r = 0; r < rq.size(); r++) {
					String[] q = rq.get(r);
					Requirement.Kind kind = Requirement.Kind.valueOf(q[2]);
					if (kind != Requirement.Kind.ITEMS) {
						long target = Long.parseLong(q[5]);
						switch (kind) {
							case SKILL_XP: requirements.add(Requirement.skillXp(q[3], q[4], target)); break;
							case DELTA: requirements.add(Requirement.delta(q[3], q[4], target)); break;
							case COUNT: requirements.add(Requirement.count(q[3], q[4], target)); break;
							default: return null;
						}
						continue;
					}
					List<String[]> ps = new ArrayList<>();
					for (String[] p : pieces.getOrDefault(id, List.of())) if (Integer.parseInt(p[2]) == r) ps.add(p);
					List<Piece> built = new ArrayList<>();
					for (int p = 0; p < ps.size(); p++) {
						List<Cost> cs = new ArrayList<>();
						for (String[] c : costs.getOrDefault(id, List.of()))
							if (Integer.parseInt(c[2]) == r && Integer.parseInt(c[3]) == p)
								cs.add(new Cost(c[4], c[5], Long.parseLong(c[6]), intList(c[7]), intList(c[8]), c[9]));
						String[] pc = ps.get(p);
						built.add(new Piece(pc[3], pc[4], Integer.parseInt(pc[5]), intList(pc[6]), cs));
					}
					requirements.add(Requirement.items(q[3], q[4], built));
				}
				Set<String> relevant = o[7].isEmpty() ? Set.of() : new LinkedHashSet<>(Arrays.asList(o[7].split(",")));
				objectives.add(new Objective(id, o[2], o[3], Instant.parse(o[4]), Objective.State.valueOf(o[5]), Instant.parse(o[6]),
					requirements, relevant, longPairs(o[8]), goals.get(id)));
				ledgers.put(id, new ObjectiveLedger(contrib.getOrDefault(id, Map.of()), pauses.getOrDefault(id, List.of()), done.get(id)));
			}
			return new ObjectiveBook(account, objectives, ledgers);
		} catch (RuntimeException malformed) {
			return null;
		}
	}

	private static void need(String[] f, int n, Map<String, String[]> heads, String id) {
		if (f.length != n || !heads.containsKey(id)) throw new IllegalArgumentException("row");
	}

	private static void line(StringBuilder b, String type, String... values) {
		b.append(type);
		for (String v : values) b.append('\t').append(escape(v));
		b.append('\n');
	}

	private static String[] fields(String row) {
		String[] f = row.split("\t", -1);
		for (int i = 1; i < f.length; i++) f[i] = unescape(f[i]);
		return f;
	}

	/** Percent-escapes only what would break a row: '%', tab, newline and carriage return. No java.net use (host scan). */
	static String escape(String v) {
		StringBuilder s = new StringBuilder(v.length());
		for (int i = 0; i < v.length(); i++) {
			char c = v.charAt(i);
			if (c == '%') s.append("%25");
			else if (c == '\t') s.append("%09");
			else if (c == '\n') s.append("%0A");
			else if (c == '\r') s.append("%0D");
			else s.append(c);
		}
		return s.toString();
	}

	static String unescape(String v) {
		StringBuilder s = new StringBuilder(v.length());
		for (int i = 0; i < v.length(); i++) {
			char c = v.charAt(i);
			if (c != '%') { s.append(c); continue; }
			if (i + 2 >= v.length()) throw new IllegalArgumentException("escape");
			String code = v.substring(i + 1, i + 3);
			switch (code) {
				case "25": s.append('%'); break;
				case "09": s.append('\t'); break;
				case "0A": s.append('\n'); break;
				case "0D": s.append('\r'); break;
				default: throw new IllegalArgumentException("escape");
			}
			i += 2;
		}
		return s.toString();
	}

	private static String pairs(Map<?, Long> m) {
		StringBuilder s = new StringBuilder();
		m.forEach((k, v) -> s.append(s.length() > 0 ? ";" : "").append(k).append('=').append(v));
		return s.toString();
	}

	private static Map<String, Long> longPairs(String s) {
		Map<String, Long> m = new LinkedHashMap<>();
		if (!s.isEmpty()) for (String kv : s.split(";")) {
			int eq = kv.indexOf('=');
			if (eq <= 0 || m.put(kv.substring(0, eq), Long.parseLong(kv.substring(eq + 1))) != null) throw new IllegalArgumentException("pair");
		}
		return m;
	}

	private static Map<Integer, Long> itemPairs(String s) {
		Map<Integer, Long> m = new LinkedHashMap<>();
		longPairs(s).forEach((k, v) -> m.put(Integer.parseInt(k), v));
		return m;
	}

	private static String ids(int[] ids) {
		StringBuilder s = new StringBuilder();
		for (int id : ids) s.append(s.length() > 0 ? "," : "").append(id);
		return s.toString();
	}

	private static int[] intList(String s) {
		if (s.isEmpty()) return new int[0];
		String[] p = s.split(",");
		int[] out = new int[p.length];
		for (int i = 0; i < p.length; i++) out[i] = Integer.parseInt(p[i]);
		return out;
	}

	private static void quarantine(Path f) throws IOException {
		for (int n = 1; n < 100; n++) {
			Path q = f.resolveSibling(f.getFileName() + ".corrupt-" + n);
			if (!Files.exists(q)) { Files.move(f, q); return; }
		}
		throw new IOException("too many quarantined objective files");
	}

	private static String sha(String s) {
		try {
			byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
			StringBuilder h = new StringBuilder();
			for (byte x : d) h.append(String.format("%02x", x));
			return h.toString();
		} catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
	}
}
