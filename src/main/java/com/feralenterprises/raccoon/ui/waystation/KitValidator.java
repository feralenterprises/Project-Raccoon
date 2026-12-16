package com.feralenterprises.raccoon.ui.waystation;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Fail-closed validation of a kit manifest and its files. Nothing is published as ready unless every rule holds.
 * Errors are stable codes ("E_CODE asset/piece: detail") so tests can assert the exact refusal.
 *
 * <p>Schema v1 (unchanged): the twelve Gate B assets with fixed names and piece ids; schema v2 = v1 plus optional
 * {@code compositions} (validated by {@link CompositionValidator}). Unknown extra fields are ignored.</p>
 */
public final class KitValidator {
	private KitValidator() {}

	/** The superseded FR-LAB-001 trial cap for runtime kit PNG bytes; kept for the record only. */
	public static final long TRIAL_CAP_BYTES = 163_840;
	/** The owner-approved runtime kit PNG budget: 384 KiB (TPT-WINDOWS-FINAL-001, approved 2026-12-16). */
	public static final long HARD_BUDGET_BYTES = 393_216;
	/** A proposed budget may exceed the trial cap only while it is labelled as pending the owner's decision. */
	public static final String PROPOSED_STATUS = "PROPOSED - OWNER DECISION PENDING";
	static final Pattern PATH = Pattern.compile("assets/[a-z0-9][a-z0-9._-]{0,80}\\.png");
	static final Pattern COLOUR = Pattern.compile("#[0-9a-fA-F]{6}");
	static final Set<String> REPEATS = new HashSet<>(Arrays.asList("none", "x", "y", "xy", "edges", "edges+face"));

	/** Gate C contract: asset -> required piece ids ("frame*" = frame0..frameN-1, at least one, contiguous). */
	public static final Map<String, List<String>> V1_ASSETS = new LinkedHashMap<>();
	static {
		for (String s : new String[]{"stone-s1-ashlar", "stone-s3-flagstone"}) V1_ASSETS.put(s, Arrays.asList("tile"));
		V1_ASSETS.put("timber-oak", Arrays.asList("endLeft", "middle", "endRight", "shadow"));
		V1_ASSETS.put("frame-stone", Arrays.asList("nineSlice"));
		V1_ASSETS.put("controls", Arrays.asList("secondary.normal", "secondary.hover", "secondary.pressed", "secondary.disabled",
			"primary.normal", "primary.hover", "primary.pressed", "primary.disabled", "selected.normal", "selected.hover",
			"selected.pressed", "focus.ring"));
		V1_ASSETS.put("meter", Arrays.asList("groove", "fill", "unknown", "lip"));
		V1_ASSETS.put("flame", Arrays.asList("frame*"));
	}

	/** Text colours come from the kit (FR-ART-003 trial colours); there are no stock fallback colours. */
	public static final List<String> COLOUR_TOKENS = Arrays.asList("text.primary", "text.secondary", "text.disabled", "text.onPrimary",
		"text.shadow", "text.header", "focus.outline", "meter.label", "meter.value", "meter.unknownText");
	/** numeric token -> {min, max, integer?1:0}. */
	public static final Map<String, double[]> NUMBER_TOKENS = new LinkedHashMap<>();
	static {
		NUMBER_TOKENS.put("cardInset", new double[]{0, 24, 1});
		NUMBER_TOKENS.put("animationHz", new double[]{0.5, 10, 0});
		NUMBER_TOKENS.put("railBackingShade", new double[]{0, 1, 0});
	}

	// ------------------------------------------------------------------ stage 1: manifest structure (before any file I/O)
	public static List<String> structure(JsonObject m) {
		List<String> e = new ArrayList<>();
		int version = intOr(m, "version", -1);
		if (version != 1 && version != 2) e.add("E_VERSION manifest: version " + jsonStr(m.get("version")) + " unsupported (1 or 2)");
		String variant = str(m, "runtimeVariant");
		if (variant == null) e.add("E_VARIANT manifest: runtimeVariant missing");
		if (!m.has("assets") || !m.get("assets").isJsonArray()) { e.add("E_ASSETS manifest: assets array missing"); return e; }
		Set<String> names = new HashSet<>();
		for (JsonElement el : m.getAsJsonArray("assets")) {
			if (!el.isJsonObject()) { e.add("E_ASSET manifest: non-object asset"); continue; }
			JsonObject a = el.getAsJsonObject();
			String n = str(a, "name");
			if (n == null) { e.add("E_ASSET_NAME manifest: asset without name"); continue; }
			if (!names.add(n)) e.add("E_DUP_ASSET " + n + ": duplicate asset name");
			JsonObject files = a.has("files") && a.get("files").isJsonObject() ? a.getAsJsonObject("files") : null;
			JsonObject f = files != null && variant != null && files.has(variant) && files.get(variant).isJsonObject() ? files.getAsJsonObject(variant) : null;
			if (f == null) e.add("E_VARIANT " + n + ": no files[\"" + variant + "\"]");
			else {
				String path = str(f, "file");
				if (path == null || !PATH.matcher(path).matches()) e.add("E_PATH " + n + ": unsupported path " + jsonStr(f.get("file")) + " (allowed: assets/<lowercase-name>.png)");
				if (str(f, "sha256") == null || !str(f, "sha256").matches("[0-9a-f]{64}")) e.add("E_SHA_FIELD " + n + ": sha256 missing or malformed");
				if (!isLong(f, "bytes") || f.get("bytes").getAsLong() <= 0) e.add("E_BYTES_FIELD " + n + ": bytes missing or not positive");
				int[] size = ints(f, "size", 2);
				if (size == null || size[0] <= 0 || size[1] <= 0) e.add("E_SIZE_FIELD " + n + ": size must be [w,h] > 0");
				else if (!isLong(f, "decodedBytes") || f.get("decodedBytes").getAsLong() != 4L * size[0] * size[1])
					e.add("E_DECODED_BYTES " + n + ": decodedBytes must equal w*h*4 = " + 4L * size[0] * size[1]);
			}
			if (!a.has("pieces") || !a.get("pieces").isJsonArray() || a.getAsJsonArray("pieces").size() == 0) { e.add("E_PIECES " + n + ": pieces missing"); continue; }
			Set<String> ids = new HashSet<>();
			for (JsonElement pe : a.getAsJsonArray("pieces")) {
				if (!pe.isJsonObject()) { e.add("E_PIECE " + n + ": non-object piece"); continue; }
				JsonObject p = pe.getAsJsonObject();
				String id = str(p, "id");
				if (id == null) { e.add("E_PIECE_ID " + n + ": piece without id"); continue; }
				if (!ids.add(id)) e.add("E_DUP_PIECE " + n + "/" + id + ": duplicate piece id");
				pieceFields(n, id, p, e);
			}
		}
		for (Map.Entry<String, List<String>> req : V1_ASSETS.entrySet()) {
			JsonObject a = find(m, req.getKey());
			if (a == null) { e.add("E_MISSING_ASSET " + req.getKey() + ": required by schema v1"); continue; }
			Set<String> have = pieceIds(a);
			for (String id : req.getValue()) {
				if (id.equals("frame*")) {
					int n = 0;
					while (have.contains("frame" + n)) n++;
					long frames = have.stream().filter(s -> s.startsWith("frame")).count();
					if (n == 0) e.add("E_MISSING_PIECE " + req.getKey() + "/frame0: at least one frame required");
					else if (frames != n) e.add("E_FRAME_SEQUENCE " + req.getKey() + ": frames must be frame0..frame" + (frames - 1) + " without gaps");
				} else if (!have.contains(id)) e.add("E_MISSING_PIECE " + req.getKey() + "/" + id + ": required by schema v1");
			}
		}
		tokens(m, e);
		JsonObject totals = m.has("totals") && m.get("totals").isJsonObject() ? m.getAsJsonObject("totals") : null;
		if (totals != null && totals.has("budgetBytes") && (!isLong(totals, "budgetBytes") || totals.get("budgetBytes").getAsLong() <= 0))
			e.add("E_BUDGET_FIELD manifest: totals.budgetBytes must be a positive integer");
		if (version == 2 && m.has("compositions")) e.addAll(CompositionValidator.structure(m));
		return e;
	}

	static void pieceFields(String n, String id, JsonObject p, List<String> e) {
		String at = n + "/" + id;
		int[] r = ints(p, "rect", 4);
		if (r == null) e.add("E_RECT " + at + ": rect must be 4 integers");
		else if (r[2] <= 0 || r[3] <= 0 || r[0] < 0 || r[1] < 0) e.add("E_RECT " + at + ": rect " + Arrays.toString(r) + " must have x,y >= 0 and w,h > 0");
		if (p.has("repeat") && (!p.get("repeat").isJsonPrimitive() || !REPEATS.contains(p.get("repeat").getAsString())))
			e.add("E_REPEAT " + at + ": repeat " + jsonStr(p.get("repeat")) + " not in " + REPEATS);
		if (p.has("insets")) {
			int[] in = ints(p, "insets", 4);
			if (in == null) e.add("E_INSETS " + at + ": insets must be exactly [top,left,bottom,right] integers");
			else if (Arrays.stream(in).anyMatch(v -> v < 0)) e.add("E_INSETS " + at + ": negative inset " + Arrays.toString(in));
			else if (r != null && (in[1] + in[3] >= r[2] || in[0] + in[2] >= r[3]))
				e.add("E_INSETS " + at + ": insets " + Arrays.toString(in) + " leave no centre in " + r[2] + "x" + r[3]);
			else if (r != null && p.has("edgePeriod")) {
				int per = intOr(p, "edgePeriod", Integer.MIN_VALUE);
				String rep = p.has("repeat") ? p.get("repeat").getAsString() : "none";
				int innerW = r[2] - in[1] - in[3], innerH = r[3] - in[0] - in[2];
				boolean rx = rep.equals("x") || rep.equals("xy") || rep.startsWith("edges"), ry = rep.equals("y") || rep.equals("xy") || rep.startsWith("edges");
				if (per < 1) e.add("E_PERIOD " + at + ": edgePeriod " + jsonStr(p.get("edgePeriod")) + " must be an integer >= 1");
				else if ((rx && per > innerW) || (ry && per > innerH)) e.add("E_PERIOD " + at + ": edgePeriod " + per + " exceeds the repeatable centre " + innerW + "x" + innerH);
			}
			if (in != null && p.has("band")) {
				int band = intOr(p, "band", -1);
				int min = Arrays.stream(in).min().getAsInt();
				if (band < 0 || band > min) e.add("E_BAND " + at + ": band " + jsonStr(p.get("band")) + " must be 0.." + min);
			}
		} else if (p.has("edgePeriod") && intOr(p, "edgePeriod", 0) < 1) e.add("E_PERIOD " + at + ": edgePeriod must be >= 1");
		if (p.has("well")) {
			int[] w = ints(p, "well", 4);
			if (w == null || r == null || w[0] < 0 || w[1] < 0 || w[2] <= 0 || w[3] <= 0 || w[0] + w[2] > r[2] || w[1] + w[3] > r[3])
				e.add("E_WELL " + at + ": well " + jsonStr(p.get("well")) + " must lie inside the piece");
		}
		if (p.has("spill")) {
			int[] s = ints(p, "spill", 4);
			if (s == null || r == null || s[0] < 0 || s[1] < 0 || s[2] <= 0 || s[3] <= 0 || s[0] + s[2] > r[2] || s[1] + s[3] > r[3])
				e.add("E_SPILL " + at + ": spill " + jsonStr(p.get("spill")) + " must lie inside the scene");
		}
		if (p.has("flame")) {
			double[] f = doubles(p, "flame", 2);
			if (f == null || !Double.isFinite(f[0]) || !Double.isFinite(f[1])) e.add("E_ANCHOR " + at + ": flame anchor must be two finite numbers");
			else if (r != null && (f[0] < 0 || f[1] < 0 || f[0] >= r[2] || f[1] >= r[3])) e.add("E_ANCHOR " + at + ": flame anchor " + Arrays.toString(f) + " outside the scene");
		}
		if (p.has("offset") && ints(p, "offset", 2) == null) e.add("E_OFFSET " + at + ": offset must be two integers");
	}

	static void tokens(JsonObject m, List<String> e) {
		JsonObject t = m.has("tokens") && m.get("tokens").isJsonObject() ? m.getAsJsonObject("tokens") : null;
		if (t == null) { e.add("E_TOKENS manifest: tokens object missing"); return; }
		for (String k : COLOUR_TOKENS) {
			if (!t.has(k)) e.add("E_TOKEN_MISSING " + k + ": required colour token");
			else if (!t.get(k).isJsonPrimitive() || !COLOUR.matcher(t.get(k).getAsString()).matches()) e.add("E_TOKEN_COLOUR " + k + ": " + jsonStr(t.get(k)) + " is not #rrggbb");
		}
		for (Map.Entry<String, double[]> n : NUMBER_TOKENS.entrySet()) {
			String k = n.getKey();
			double[] rng = n.getValue();
			if (!t.has(k)) { e.add("E_TOKEN_MISSING " + k + ": required numeric token"); continue; }
			JsonElement v = t.get(k);
			if (!v.isJsonPrimitive() || !v.getAsJsonPrimitive().isNumber()) { e.add("E_TOKEN_NUMBER " + k + ": not a number"); continue; }
			double d = v.getAsDouble();
			if (!Double.isFinite(d) || d < rng[0] || d > rng[1] || (rng[2] == 1 && d != Math.rint(d)))
				e.add("E_TOKEN_RANGE " + k + ": " + v + " outside " + (rng[2] == 1 ? "integers " : "") + rng[0] + ".." + rng[1]);
		}
	}

	// ------------------------------------------------------------------ stage 2: files and decoded geometry
	/** Checks each piece against the decoded image size and the cross-asset rules that need it. */
	public static List<String> geometry(JsonObject m, Map<String, int[]> imageSizes) {
		List<String> e = new ArrayList<>();
		for (JsonElement el : m.getAsJsonArray("assets")) {
			JsonObject a = el.getAsJsonObject();
			String n = a.get("name").getAsString();
			int[] sz = imageSizes.get(n);
			if (sz == null) continue;
			for (JsonElement pe : a.getAsJsonArray("pieces")) {
				JsonObject p = pe.getAsJsonObject();
				int[] r = ints(p, "rect", 4);
				if (r != null && (r[0] + r[2] > sz[0] || r[1] + r[3] > sz[1]))
					e.add("E_CUT_BOUNDS " + n + "/" + p.get("id").getAsString() + ": rect " + Arrays.toString(r) + " exceeds image " + sz[0] + "x" + sz[1]);
			}
		}
		// lantern: lit and unlit must agree (only one placement contract); every flame frame must land inside the scene
		JsonObject un = piece(m, "lantern-unlit", "scene"), lit = piece(m, "lantern-lit", "scene");
		if (un != null && lit != null) {
			int[] ru = ints(un, "rect", 4), rl = ints(lit, "rect", 4);
			if (ru != null && rl != null && (ru[2] != rl[2] || ru[3] != rl[3])) e.add("E_SCENE_SIZE lantern: lit " + rl[2] + "x" + rl[3] + " != unlit " + ru[2] + "x" + ru[3]);
			if (!jsonEq(un.get("spill"), lit.get("spill"))) e.add("E_SPILL_MISMATCH lantern: lit spill " + jsonStr(lit.get("spill")) + " != unlit " + jsonStr(un.get("spill")));
			if (!jsonEq(un.get("flame"), lit.get("flame"))) e.add("E_ANCHOR_MISMATCH lantern: lit flame anchor differs from unlit");
			if (!un.has("spill")) e.add("E_SPILL lantern-unlit/scene: spill required");
			if (!un.has("flame")) e.add("E_ANCHOR lantern-unlit/scene: flame anchor required");
			double[] f = doubles(un, "flame", 2);
			JsonObject fa = find(m, "flame");
			if (f != null && ru != null && fa != null) {
				for (JsonElement pe : fa.getAsJsonArray("pieces")) {
					JsonObject p = pe.getAsJsonObject();
					int[] r = ints(p, "rect", 4), o = ints(p, "offset", 2);
					if (r == null) continue;
					if (o == null) { e.add("E_OFFSET flame/" + p.get("id").getAsString() + ": offset required"); continue; }
					int x = (int) Math.floor(f[0]) + o[0], y = (int) Math.floor(f[1]) + o[1];
					if (x < 0 || y < 0 || x + r[2] > ru[2] || y + r[3] > ru[3])
						e.add("E_FRAME_BOUNDS flame/" + p.get("id").getAsString() + ": frame at (" + x + "," + y + ") size " + r[2] + "x" + r[3] + " leaves the scene");
				}
			}
		}
		return e;
	}

	/**
	 * Actual-bytes budget. The runtime PNGs must fit the owner-approved 393,216 B budget (or a smaller declared
	 * {@code totals.budgetBytes}), unless {@code totals.proposedBudget}
	 * carries {@code bytes} and the exact status {@link #PROPOSED_STATUS}: then the kit may load up to that proposed
	 * figure, and the overrun is reported as a warning (never silently). Without the labelled proposal the cap refuses.
	 */
	public static List<String> budget(JsonObject m, long actualTotal, List<String> warnings) {
		List<String> e = new ArrayList<>();
		JsonObject totals = m.has("totals") && m.get("totals").isJsonObject() ? m.getAsJsonObject("totals") : null;
		long declared = HARD_BUDGET_BYTES;
		if (totals != null && isLong(totals, "budgetBytes")) declared = Math.min(declared, totals.get("budgetBytes").getAsLong());
		JsonObject proposed = totals != null && totals.has("proposedBudget") && totals.get("proposedBudget").isJsonObject() ? totals.getAsJsonObject("proposedBudget") : null;
		if (actualTotal > declared) {
			if (proposed != null && isLong(proposed, "bytes") && PROPOSED_STATUS.equals(str(proposed, "status")) && actualTotal <= proposed.get("bytes").getAsLong())
				warnings.add("W_BUDGET_PROPOSED manifest: runtime PNGs " + actualTotal + " B exceed the " + declared + " B budget by "
					+ (actualTotal - declared) + " B; loading under the proposed " + proposed.get("bytes").getAsLong() + " B budget (" + PROPOSED_STATUS + ")");
			else e.add("E_BUDGET manifest: runtime PNGs " + actualTotal + " B exceed budget " + declared + " B");
		}
		if (totals != null && totals.has("runtimeKitBytes") && isLong(totals, "runtimeKitBytes") && totals.get("runtimeKitBytes").getAsLong() != actualTotal)
			e.add("E_TOTALS manifest: totals.runtimeKitBytes " + totals.get("runtimeKitBytes") + " != actual " + actualTotal);
		return e;
	}

	public static List<String> budget(JsonObject m, long actualTotal) { return budget(m, actualTotal, new ArrayList<>()); }

	// ------------------------------------------------------------------ helpers
	static JsonObject find(JsonObject m, String name) {
		if (!m.has("assets") || !m.get("assets").isJsonArray()) return null;
		for (JsonElement el : m.getAsJsonArray("assets"))
			if (el.isJsonObject() && name.equals(str(el.getAsJsonObject(), "name"))) return el.getAsJsonObject();
		return null;
	}

	static JsonObject piece(JsonObject m, String asset, String id) {
		JsonObject a = find(m, asset);
		if (a == null || !a.has("pieces")) return null;
		for (JsonElement pe : a.getAsJsonArray("pieces")) if (pe.isJsonObject() && id.equals(str(pe.getAsJsonObject(), "id"))) return pe.getAsJsonObject();
		return null;
	}

	static Set<String> pieceIds(JsonObject a) {
		Set<String> s = new HashSet<>();
		if (a.has("pieces") && a.get("pieces").isJsonArray())
			for (JsonElement pe : a.getAsJsonArray("pieces")) if (pe.isJsonObject() && str(pe.getAsJsonObject(), "id") != null) s.add(pe.getAsJsonObject().get("id").getAsString());
		return s;
	}

	static String str(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isString() ? o.get(k).getAsString() : null;
	}

	static boolean isLong(JsonObject o, String k) {
		if (!o.has(k) || !o.get(k).isJsonPrimitive() || !o.get(k).getAsJsonPrimitive().isNumber()) return false;
		double d = o.get(k).getAsDouble();
		return d == Math.rint(d) && Math.abs(d) < 9e15;
	}

	static boolean isNumber(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isNumber() && Double.isFinite(o.get(k).getAsDouble());
	}

	static int intOr(JsonObject o, String k, int dflt) {
		return isLong(o, k) ? o.get(k).getAsInt() : dflt;
	}

	static int[] ints(JsonObject o, String k, int n) {
		if (!o.has(k) || !o.get(k).isJsonArray()) return null;
		JsonArray a = o.getAsJsonArray(k);
		if (a.size() != n) return null;
		int[] r = new int[n];
		for (int i = 0; i < n; i++) {
			JsonElement el = a.get(i);
			if (!el.isJsonPrimitive() || !el.getAsJsonPrimitive().isNumber()) return null;
			double d = el.getAsDouble();
			if (d != Math.rint(d) || Math.abs(d) > 1e6) return null;
			r[i] = (int) d;
		}
		return r;
	}

	static double[] doubles(JsonObject o, String k, int n) {
		if (!o.has(k) || !o.get(k).isJsonArray()) return null;
		JsonArray a = o.getAsJsonArray(k);
		if (a.size() != n) return null;
		double[] r = new double[n];
		for (int i = 0; i < n; i++) {
			JsonElement el = a.get(i);
			if (!el.isJsonPrimitive() || !el.getAsJsonPrimitive().isNumber()) return null;
			r[i] = el.getAsDouble();
		}
		return r;
	}

	static boolean jsonEq(JsonElement a, JsonElement b) { return a == null ? b == null : a.equals(b); }

	static String jsonStr(JsonElement e) { return e == null ? "null" : e instanceof JsonPrimitive ? e.getAsString() : e.toString(); }
}
