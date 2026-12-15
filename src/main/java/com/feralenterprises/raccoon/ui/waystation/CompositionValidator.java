package com.feralenterprises.raccoon.ui.waystation;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Schema v2 extension validation (B.2B). Compositions are registered plane stacks (scene, footer) and assemblies (rail,
 * beam, openFrame, details). Every reference, origin, parent chain, clip, receiver, frame, period and safe-crop rule is
 * checked before the kit can be published.
 */
public final class CompositionValidator {
	private CompositionValidator() {}

	static final Set<String> KINDS = new HashSet<>(Arrays.asList("scene", "footer", "rail", "beam", "openFrame", "details"));
	/** Contract ids (code refers to these; art may change everything inside them). */
	public static final java.util.Map<String, String> CONTRACT = new java.util.LinkedHashMap<>();
	static {
		CONTRACT.put("scene.waystation", "scene"); CONTRACT.put("footer.waystation", "footer"); CONTRACT.put("rail.shell", "rail");
		CONTRACT.put("beam.home", "beam"); CONTRACT.put("frame.f2", "openFrame"); CONTRACT.put("details", "details");
	}
	static final Set<String> ROLES = new HashSet<>(Arrays.asList("static", "mask", "glow", "halo", "light", "flame", "occluder"));

	public static List<String> structure(JsonObject m) {
		List<String> e = new ArrayList<>();
		if (!m.get("compositions").isJsonArray()) { e.add("E_COMP manifest: compositions must be an array"); return e; }
		Set<String> ids = new HashSet<>();
		for (JsonElement el : m.getAsJsonArray("compositions")) {
			if (!el.isJsonObject()) { e.add("E_COMP manifest: non-object composition"); continue; }
			JsonObject c = el.getAsJsonObject();
			String id = KitValidator.str(c, "id"), kind = KitValidator.str(c, "kind");
			if (id == null) { e.add("E_COMP_ID manifest: composition without id"); continue; }
			if (!ids.add(id)) e.add("E_DUP_COMP " + id + ": duplicate composition id");
			if (kind == null || !KINDS.contains(kind)) { e.add("E_COMP_KIND " + id + ": kind " + kind + " not in " + KINDS); continue; }
			if (!kind.equals(CONTRACT.get(id))) { e.add("E_COMP_ID " + id + ": not a contract id for kind " + kind + " (" + CONTRACT + ")"); continue; }
			switch (kind) {
				case "scene": case "footer": planes(m, id, c, e); break;
				case "rail": rail(m, id, c, e); break;
				case "beam": beam(m, id, c, e); break;
				case "openFrame": openFrame(m, id, c, e); break;
				case "details": details(m, id, c, e); break;
				default:
			}
		}
		return e;
	}

	static boolean pieceExists(JsonObject m, String asset, String piece) { return KitValidator.piece(m, asset, piece) != null; }

	static void need(JsonObject m, String at, String asset, String piece, List<String> e) {
		if (asset == null || KitValidator.find(m, asset) == null) e.add("E_COMP_ASSET " + at + ": asset " + asset + " missing");
		else if (piece == null || !pieceExists(m, asset, piece)) e.add("E_COMP_PIECE " + at + ": piece " + asset + "/" + piece + " missing");
	}

	static int[] rectOf(JsonObject m, String asset, String piece) {
		JsonObject p = KitValidator.piece(m, asset, piece);
		return p == null ? null : KitValidator.ints(p, "rect", 4);
	}

	// ------------------------------------------------------------------ scene / footer planes
	static void planes(JsonObject m, String id, JsonObject c, List<String> e) {
		int[] ws = KitValidator.ints(c, "workspace", 2);
		if (ws == null || ws[0] <= 0 || ws[1] <= 0) { e.add("E_WORKSPACE " + id + ": workspace must be [w,h] > 0"); return; }
		if (c.has("rateHz") && (!KitValidator.isNumber(c, "rateHz") || c.get("rateHz").getAsDouble() < 0.5 || c.get("rateHz").getAsDouble() > 10))
			e.add("E_RATE " + id + ": rateHz must be 0.5..10");
		if (c.has("glowBreathEveryTicks") && KitValidator.intOr(c, "glowBreathEveryTicks", 0) < 1) e.add("E_BREATH " + id + ": glowBreathEveryTicks must be >= 1");
		if (c.has("glowBreathAmplitude") && (!KitValidator.isNumber(c, "glowBreathAmplitude") || c.get("glowBreathAmplitude").getAsDouble() < 0 || c.get("glowBreathAmplitude").getAsDouble() > 1))
			e.add("E_BREATH " + id + ": glowBreathAmplitude must be 0..1");
		int excl = KitValidator.intOr(c, "exclusionRight", 0);
		if (excl < 0 || excl > 24) e.add("E_EXCLUSION " + id + ": exclusionRight must be 0..24");
		if (!c.has("planes") || !c.get("planes").isJsonArray() || c.getAsJsonArray("planes").size() == 0) { e.add("E_PLANES " + id + ": planes missing"); return; }
		Map<String, JsonObject> byId = new HashMap<>();
		for (JsonElement pe : c.getAsJsonArray("planes")) {
			if (!pe.isJsonObject()) { e.add("E_PLANE " + id + ": non-object plane"); continue; }
			JsonObject p = pe.getAsJsonObject();
			String pid = KitValidator.str(p, "id");
			if (pid == null) { e.add("E_PLANE_ID " + id + ": plane without id"); continue; }
			if (byId.put(pid, p) != null) e.add("E_DUP_PLANE " + id + "/" + pid + ": duplicate plane id");
		}
		for (JsonObject p : byId.values()) {
			String at = id + "/" + p.get("id").getAsString();
			String asset = KitValidator.str(p, "asset");
			if (p.has("frames")) {
				if (!p.get("frames").isJsonArray() || p.getAsJsonArray("frames").size() == 0) e.add("E_FRAMES " + at + ": frames must be a non-empty array");
				else for (JsonElement f : p.getAsJsonArray("frames")) {
					need(m, at, asset, f.isJsonPrimitive() ? f.getAsString() : null, e);
					JsonObject fp = f.isJsonPrimitive() ? KitValidator.piece(m, asset, f.getAsString()) : null;
					if (fp != null && KitValidator.ints(fp, "offset", 2) == null) e.add("E_OFFSET " + at + ": frame " + f.getAsString() + " needs its own [dx,dy] offset");
				}
			} else need(m, at, asset, KitValidator.str(p, "piece"), e);
			if (KitValidator.ints(p, "origin", 2) == null) e.add("E_ORIGIN " + at + ": origin must be two integers");
			if (!KitValidator.isLong(p, "z")) e.add("E_Z " + at + ": z must be an integer");
			String role = p.has("role") ? KitValidator.str(p, "role") : "static";
			if (role == null || !ROLES.contains(role)) e.add("E_ROLE " + at + ": role " + KitValidator.jsonStr(p.get("role")) + " not in " + ROLES);
			if ("flame".equals(role) && !p.has("frames")) e.add("E_FRAMES " + at + ": a flame plane needs frames");
			if (p.has("parent")) {
				String parent = KitValidator.str(p, "parent");
				if (parent == null || !byId.containsKey(parent)) e.add("E_PARENT " + at + ": parent " + KitValidator.jsonStr(p.get("parent")) + " missing");
			}
			if (p.has("clip")) {
				JsonObject cl = p.get("clip").isJsonObject() ? p.getAsJsonObject("clip") : null;
				String cp = cl == null ? null : KitValidator.str(cl, "plane");
				JsonObject mp = cp == null ? null : byId.get(cp);
				if (mp == null) e.add("E_CLIP " + at + ": clip plane " + (cp == null ? "missing" : cp + " missing"));
				else if (!"mask".equals(KitValidator.str(mp, "role"))) e.add("E_CLIP " + at + ": clip plane " + cp + " must have role mask");
			}
			if (p.has("receivers")) {
				if (!"light".equals(role)) e.add("E_RECEIVERS " + at + ": only a light plane may declare receivers");
				if (!p.get("receivers").isJsonArray() || p.getAsJsonArray("receivers").size() == 0) e.add("E_RECEIVERS " + at + ": receivers must be a non-empty array");
				else for (JsonElement r : p.getAsJsonArray("receivers")) {
					String rid = r.isJsonPrimitive() ? r.getAsString() : null;
					JsonObject rp = rid == null ? null : byId.get(rid);
					if (rp == null) e.add("E_RECEIVERS " + at + ": receiver " + rid + " missing");
					else if (!(rp.has("receiver") && rp.get("receiver").getAsBoolean())) e.add("E_RECEIVERS " + at + ": plane " + rid + " is not declared receiver:true");
				}
			} else if ("light".equals(role)) e.add("E_RECEIVERS " + at + ": a light plane needs receivers (no panel-wide washes)");
		}
		// parent chains must terminate
		for (JsonObject p : byId.values()) {
			Set<String> seen = new HashSet<>();
			JsonObject cur = p;
			while (cur != null && cur.has("parent")) {
				String par = KitValidator.str(cur, "parent");
				if (par == null || !seen.add(par)) { e.add("E_PARENT_CYCLE " + id + "/" + p.get("id").getAsString() + ": parent chain loops"); break; }
				cur = byId.get(par);
			}
		}
		if (!e.isEmpty()) return;
		// geometry: absolute bounds, workspace intersection, essential forms inside the minimum safe crop
		int[] safe = KitValidator.ints(c, "safe", 4);
		int minW = KitValidator.intOr(c, "minContentWidth", ws[0]);
		if (minW <= 0 || minW > ws[0]) e.add("E_MIN_WIDTH " + id + ": minContentWidth must be 1.." + ws[0]);
		int x0 = Math.floorDiv(ws[0] - minW, 2);
		int visRight = x0 + minW - excl;
		for (JsonObject p : byId.values()) {
			int[] b = absBounds(m, byId, p);
			String at = id + "/" + p.get("id").getAsString();
			if (b == null) continue;
			if (b[0] + b[2] <= 0 || b[1] + b[3] <= 0 || b[0] >= ws[0] || b[1] >= ws[1]) e.add("E_PLANE_BOUNDS " + at + ": plane " + Arrays.toString(b) + " lies outside the workspace");
			if (p.has("essential") && p.get("essential").getAsBoolean()) {
				if (b[0] < x0 || b[0] + b[2] > visRight) e.add("E_SAFE_CROP " + at + ": essential form x " + b[0] + ".." + (b[0] + b[2]) + " leaves the " + minW + " px crop " + x0 + ".." + visRight + " (after " + excl + " px exclusion)");
				if (safe != null && (b[0] < safe[0] || b[1] < safe[1] || b[0] + b[2] > safe[0] + safe[2] || b[1] + b[3] > safe[1] + safe[3]))
					e.add("E_SAFE_RECT " + at + ": essential form outside the declared safe rect " + Arrays.toString(safe));
			}
		}
	}

	/** Absolute workspace bounds of a plane (union over frames for animated planes); null if unresolved. */
	static int[] absBounds(JsonObject m, Map<String, JsonObject> byId, JsonObject p) {
		int[] o = absOrigin(byId, p, 0);
		if (o == null) return null;
		String asset = KitValidator.str(p, "asset");
		if (p.has("frames")) {
			int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE;
			for (JsonElement f : p.getAsJsonArray("frames")) {
				JsonObject fp = KitValidator.piece(m, asset, f.getAsString());
				int[] r = KitValidator.ints(fp, "rect", 4), off = KitValidator.ints(fp, "offset", 2);
				if (r == null || off == null) return null;
				x0 = Math.min(x0, o[0] + off[0]); y0 = Math.min(y0, o[1] + off[1]);
				x1 = Math.max(x1, o[0] + off[0] + r[2]); y1 = Math.max(y1, o[1] + off[1] + r[3]);
			}
			return new int[]{x0, y0, x1 - x0, y1 - y0};
		}
		int[] r = rectOf(m, asset, KitValidator.str(p, "piece"));
		return r == null ? null : new int[]{o[0], o[1], r[2], r[3]};
	}

	static int[] absOrigin(Map<String, JsonObject> byId, JsonObject p, int depth) {
		int[] o = KitValidator.ints(p, "origin", 2);
		if (o == null || depth > 64) return null;
		if (!p.has("parent")) return o;
		int[] po = absOrigin(byId, byId.get(p.get("parent").getAsString()), depth + 1);
		return po == null ? null : new int[]{po[0] + o[0], po[1] + o[1]};
	}

	// ------------------------------------------------------------------ assemblies
	/** Rail pieces the art may not supply yet; an absent one must be declared in {@code missing} with its slot id. */
	static final String[] RAIL_OPTIONAL = {"top", "shaft", "foot", "separator", "perimeter", "shade"};

	static void rail(JsonObject m, String id, JsonObject c, List<String> e) {
		String a = KitValidator.str(c, "asset");
		int width = KitValidator.intOr(c, "width", -1);
		if (width < 1 || width > 38) e.add("E_RAIL_WIDTH " + id + ": width must be 1..38 (TPT rail)");
		JsonObject missing = c.has("missing") && c.get("missing").isJsonObject() ? c.getAsJsonObject("missing") : new JsonObject();
		for (String k : RAIL_OPTIONAL) {
			if (c.has(k)) need(m, id + "." + k, a, KitValidator.str(c, k), e);
			else if (!missing.has(k)) e.add("E_RAIL_UNDECLARED " + id + "." + k + ": absent but not declared in missing");
		}
		for (String k : new String[]{"socket", "selected"}) need(m, id + "." + k, a, KitValidator.str(c, k), e);
		for (String k : new String[]{"hover", "disabled"}) if (c.has(k)) need(m, id + "." + k, a, KitValidator.str(c, k), e);
		if (!c.has("icons") || !c.get("icons").isJsonObject()) e.add("E_RAIL_ICONS " + id + ": icons must map route ids to pieces");
		else for (Map.Entry<String, JsonElement> i : c.getAsJsonObject("icons").entrySet()) need(m, id + ".icons." + i.getKey(), a, i.getValue().getAsString(), e);
		int[] so = KitValidator.ints(c, "socketOrigin", 2);
		int pitch = KitValidator.intOr(c, "socketPitch", -1);
		if (so == null || pitch < 1) e.add("E_RAIL_SOCKETS " + id + ": socketOrigin [x,y] and socketPitch >= 1 required");
		if (KitValidator.find(m, KitValidator.str(c, "backingMaterial")) == null) e.add("E_COMP_ASSET " + id + ": backingMaterial missing");
		if (e.isEmpty() && width > 0) {
			int[] s = rectOf(m, a, KitValidator.str(c, "socket"));
			if (so[0] + s[2] > width) e.add("E_RAIL_WIDTH " + id + ".socket: socket leaves the rail");
			if (pitch < s[3]) e.add("E_RAIL_SOCKETS " + id + ": pitch " + pitch + " smaller than the socket height " + s[3]);
			int[] off = KitValidator.ints(c, "iconOffset", 2);
			if (off == null) e.add("E_RAIL_SOCKETS " + id + ": iconOffset [x,y] required");
			else for (Map.Entry<String, JsonElement> i : c.getAsJsonObject("icons").entrySet()) {
				int[] r = rectOf(m, a, i.getValue().getAsString());
				if (off[0] < 0 || off[1] < 0 || off[0] + r[2] > s[2] || off[1] + r[3] > s[3]) e.add("E_RAIL_ICON_FIT " + id + ".icons." + i.getKey() + ": glyph leaves its socket");
			}
		}
	}

	static void beam(JsonObject m, String id, JsonObject c, List<String> e) {
		String a = KitValidator.str(c, "asset");
		for (String k : new String[]{"endLeft", "middle", "endRight", "shadow"}) need(m, id + "." + k, a, k, e);
		if (!e.isEmpty()) return;
		int h = KitValidator.intOr(c, "height", -1);
		int[] mid = rectOf(m, a, "middle"), l = rectOf(m, a, "endLeft"), r = rectOf(m, a, "endRight");
		if (h != mid[3] || l[3] != h || r[3] != h) e.add("E_BEAM_HEIGHT " + id + ": ends, middle and height must agree (" + h + ")");
		if (KitValidator.intOr(c, "titleClear", -1) < 0) e.add("E_BEAM " + id + ": titleClear >= 0 required");
		if (c.has("pins")) for (JsonElement pe : c.getAsJsonArray("pins")) {
			JsonObject p = pe.getAsJsonObject();
			need(m, id + ".pin", a, KitValidator.str(p, "piece"), e);
			String at = KitValidator.str(p, "at");
			if (!"left".equals(at) && !"right".equals(at)) e.add("E_PIN " + id + ": pin at must be left or right");
			int[] off = KitValidator.ints(p, "offset", 2);
			int[] pr = rectOf(m, a, KitValidator.str(p, "piece"));
			if (off == null) e.add("E_PIN " + id + ": pin offset required");
			else if (pr != null) {
				int cap = "left".equals(at) ? l[2] : r[2];
				int x = "left".equals(at) ? off[0] : cap + off[0];
				if (x < 0 || x + pr[2] > cap || off[1] < 0 || off[1] + pr[3] > h) e.add("E_PIN " + id + ": pin must stay inside its fixed " + at + " end");
			}
		}
	}

	static void openFrame(JsonObject m, String id, JsonObject c, List<String> e) {
		String a = KitValidator.str(c, "asset");
		JsonObject corners = c.has("corners") ? c.getAsJsonObject("corners") : null, edges = c.has("edges") ? c.getAsJsonObject("edges") : null;
		if (corners == null || edges == null) { e.add("E_OPENFRAME " + id + ": corners and edges required"); return; }
		for (String k : new String[]{"tl", "tr", "bl", "br"}) need(m, id + ".corner." + k, a, KitValidator.str(corners, k), e);
		for (String k : new String[]{"left", "right", "bottom"}) {
			JsonObject ed = edges.has(k) ? edges.getAsJsonObject(k) : null;
			if (ed == null) { e.add("E_OPENFRAME " + id + ": edge " + k + " required"); continue; }
			need(m, id + ".edge." + k, a, KitValidator.str(ed, "piece"), e);
			int per = KitValidator.intOr(ed, "period", -1);
			int[] r = rectOf(m, a, KitValidator.str(ed, "piece"));
			if (per < 1 || (r != null && per > ("bottom".equals(k) ? r[2] : r[3]))) e.add("E_PERIOD " + id + ".edge." + k + ": period must be 1..piece length");
		}
		if (edges.has("top")) e.add("E_OPENFRAME " + id + ": F2 is open at the top (the lintel is a separate seated assembly)");
		JsonObject lin = c.has("lintel") ? c.getAsJsonObject("lintel") : null;
		if (lin == null) e.add("E_LINTEL " + id + ": lintel required");
		else {
			String la = KitValidator.str(lin, "asset");
			for (String k : new String[]{"endLeft", "middle", "endRight"}) need(m, id + ".lintel", la, k, e);
			int seat = KitValidator.intOr(lin, "seat", -1);
			int[] mid = rectOf(m, la, "middle");
			if (seat < 0 || (mid != null && seat >= mid[3])) e.add("E_LINTEL " + id + ": seat must be 0..lintel height-1");
		}
		if (c.has("cast")) {
			JsonObject cast = c.getAsJsonObject("cast");
			need(m, id + ".cast", a, KitValidator.str(cast, "piece"), e);
			int[] out = KitValidator.ints(cast, "outset", 4);
			if (out == null || Arrays.stream(out).anyMatch(v -> v < 0 || v > 16)) e.add("E_CAST " + id + ": outset must be four integers 0..16");
		}
		if (c.has("decor")) for (JsonElement de : c.getAsJsonArray("decor")) {
			JsonObject d = de.getAsJsonObject();
			need(m, id + ".decor", a, KitValidator.str(d, "piece"), e);
			String al = KitValidator.str(d, "align");
			if (!"left".equals(al) && !"right".equals(al) && !"center".equals(al)) e.add("E_DECOR " + id + ": align must be left, right or center");
		}
		int[] cl = KitValidator.ints(c, "clearance", 4);
		if (cl == null || Arrays.stream(cl).anyMatch(v -> v < 0)) e.add("E_CLEARANCE " + id + ": clearance must be [t,l,b,r] >= 0");
		if (KitValidator.find(m, KitValidator.str(c, "material")) == null) e.add("E_COMP_ASSET " + id + ": material missing");
	}

	static void details(JsonObject m, String id, JsonObject c, List<String> e) {
		String a = KitValidator.str(c, "asset");
		JsonObject missing = c.has("missing") && c.get("missing").isJsonObject() ? c.getAsJsonObject("missing") : new JsonObject();
		for (String k : new String[]{"ruleH", "ruleV", "chevron", "steam"})
			if (!c.has(k) && !missing.has(k)) e.add("E_DETAIL_UNDECLARED " + id + "." + k + ": absent but not declared in missing");
		for (String k : new String[]{"ruleH", "ruleV", "chevron", "steam"}) {
			if (!c.has(k)) continue;
			JsonObject d = c.getAsJsonObject(k);
			need(m, id + "." + k, a, KitValidator.str(d, "piece"), e);
		}
		if (c.has("chevron")) {
			JsonObject ch = c.getAsJsonObject("chevron");
			int[] r = rectOf(m, a, KitValidator.str(ch, "piece"));
			int reserve = KitValidator.intOr(ch, "reserve", -1);
			if (r != null && (reserve < r[2] + KitValidator.intOr(ch, "inset", 0))) e.add("E_CHEVRON " + id + ": reserve must cover chevron width + inset");
		}
		if (c.has("steam") && KitValidator.ints(c.getAsJsonObject("steam"), "offset", 2) == null) e.add("E_STEAM " + id + ": offset required");
	}

	public static List<String> geometry(JsonObject m, Map<String, int[]> sizes) { return new ArrayList<>(); }
}
