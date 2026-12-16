package com.feralenterprises.raccoon.ui.waystation;

import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.function.Function;

/**
 * The Waystation look (FR-LAB-001 Gate C): the commissioned FR-ART-001..006 kit, loaded and validated off the EDT
 * from {@code /trash-panda-tracker/waystation/}. Every painter below reads its geometry from the kit manifest, so any
 * material or decorative asset can be replaced without changing this code. When the kit is absent or refused, nothing
 * here is used and the shell keeps the existing R02 painting. Holds no account data.
 */
public final class Waystation {
	public static final String ROOT = "/trash-panda-tracker/waystation/";

	public final MaterialKit kit;
	private final Function<Boolean, Font> titleFace, bodyFace;

	private Waystation(MaterialKit kit, Function<Boolean, Font> titleFace, Function<Boolean, Font> bodyFace) {
		this.kit = kit;
		this.titleFace = titleFace;
		this.bodyFace = bodyFace;
	}

	/**
	 * Off the EDT. Loads the packaged kit; returns the look even when the kit was refused so the refusal can be reported
	 * ({@link #ready()} is then false and {@link #of} never hands it to a painter).
	 *
	 * @param titleFace RuneScape bold face by bold flag (the plugin passes RuneLite's FontManager faces)
	 * @param bodyFace RuneScape regular/small face by bold flag
	 */
	public static Waystation load(MaterialKit.Source source, Function<Boolean, Font> titleFace, Function<Boolean, Font> bodyFace) {
		MaterialKit kit = new MaterialKit(source, "packaged");
		kit.loadNow();
		Px.SCALED.clear();   // generation change: no pre-scaled pixel of a previous kit can be served
		return new Waystation(kit, titleFace, bodyFace);
	}

	public static Waystation loadPackaged(Function<Boolean, Font> titleFace, Function<Boolean, Font> bodyFace) {
		return load(MaterialKit.classpath(Waystation.class, ROOT), titleFace, bodyFace);
	}

	public boolean ready() { return kit.isReady(); }
	public List<String> errors() { return kit.errors(); }
	public List<String> warnings() { return kit.warnings(); }

	/** The attached, validated Waystation look, or null (then callers keep the existing R02 painting). */
	public static Waystation of(UiContext ctx) {
		R02Look look = R02Look.of(ctx);
		Waystation w = look == null ? null : look.waystation;
		return w != null && w.ready() ? w : null;
	}

	public Color color(String token) { return kit.color(token, Color.MAGENTA); }

	// ------------------------------------------------------------------ type: RuneScape faces with measured fallback

	/**
	 * The RuneScape face at the requested size, or {@code fallback} when that face cannot display {@code text} (the
	 * bitmap-derived RuneScape fonts lack some glyphs, for example "æ" and typographic quotes). Measured per string.
	 */
	public Font face(boolean title, boolean bold, float size, String text, Font fallback) {
		Font base = title ? titleFace.apply(bold) : bodyFace.apply(bold);
		if (base == null) return fallback;
		Font f = base.deriveFont(size);
		if (text != null && f.canDisplayUpTo(text) >= 0) return fallback == null ? f : fallback.deriveFont(fallback.getStyle(), size);
		return f;
	}

	/** RuneScape face size for the context's text scale: 16 px native (Compact keeps 16), Large 20, Extra large 23. */
	public static float faceSize(UiContext ui) {
		float f = ui == null ? 1f : ui.textScale().factor();
		return f <= 1f ? 16f : Math.round(16f * f);
	}

	/** Title face (RuneScape bold) for the context, with measured fallback to {@code fallback}. */
	public Font title(UiContext ui, String text, Font fallback) { return face(true, true, faceSize(ui), text, fallback); }

	/** Body face (RuneScape regular, bold under the bold-text preference) with measured fallback. */
	public Font body(UiContext ui, boolean bold, String text, Font fallback) {
		return face(false, bold || (ui != null && ui.boldText()), faceSize(ui), text, fallback);
	}

	// ------------------------------------------------------------------ painters (geometry from the manifest only)

	MaterialKit.Asset asset(String name) { return kit.asset(name); }
	public JsonObject composition(String id) { return kit.composition(id); }

	/** MAT-08: the quiet slate (MAT-01) behind live content, phase-locked to the page origin. */
	public void pageBacking(Graphics2D g, int x, int y, int w, int h) {
		Px.material(g, asset("stone-s3-flagstone").piece("tile").whole, new Rectangle(x, y, w, h), 0, 0);
	}

	/** The long woodland masonry field, reserved for exposed page backgrounds, never behind body copy. */
	public void woodlandBacking(Graphics2D g, int x, int y, int w, int h) {
		if (!kit.has("stone-woodland-wall")) { pageBacking(g, x, y, w, h); return; }
		Px.material(g, asset("stone-woodland-wall").piece("tile").whole, new Rectangle(x, y, w, h), 0, 0);
	}

	/** F1 stone card: quiet slate face inside, the stone nine-slice frame around it. */
	public void card(Graphics2D g, int x, int y, int w, int h) {
		Piece frame = asset("frame-stone").piece("nineSlice");
		int band = frame.json.has("band") ? frame.json.get("band").getAsInt() : frame.left;
		Px.material(g, asset("stone-s3-flagstone").piece("tile").whole, new Rectangle(x + band - 2, y + band - 2, w - 2 * band + 4, h - 2 * band + 4), x, y);
		g.setColor(new Color(0, 0, 0, 46));
		g.fillRect(x + band - 2, y + band - 2, Math.max(0, w - 2 * band + 4), Math.max(0, h - 2 * band + 4));
		Px.nineSlice(g, frame, x, y, w, h, false);
	}

	/** Content insets of the F1 card (frame insets plus the kit card inset). */
	public Insets cardInsets() {
		Piece frame = asset("frame-stone").piece("nineSlice");
		int pad = (int) kit.number("cardInset", 7);
		return new Insets(frame.top + pad - 4, frame.left + pad - 4, frame.bottom + pad - 4, frame.right + pad - 4);
	}

	/** Height of the F2 lintel (face, without its underside shadow). */
	public int lintelHeight() {
		JsonObject c = composition("frame.f2");
		return asset(c.getAsJsonObject("lintel").get("asset").getAsString()).piece("middle").rect.height;
	}

	/** Content insets inside the F2 open frame: below the lintel, inside the jambs, above the sill. */
	public Insets openFrameInsets() {
		JsonObject c = composition("frame.f2");
		int[] cl = KitValidator.ints(c, "clearance", 4);
		MaterialKit.Asset a = asset(c.get("asset").getAsString());
		JsonObject e = c.getAsJsonObject("edges");
		int left = a.piece(e.getAsJsonObject("left").get("piece").getAsString()).rect.width;
		int right = a.piece(e.getAsJsonObject("right").get("piece").getAsString()).rect.width;
		int bottom = a.piece(e.getAsJsonObject("bottom").get("piece").getAsString()).rect.height;
		return new Insets(lintelHeight() + 4 + cl[0], left + cl[1], bottom + cl[2], right + cl[3]);
	}

	/**
	 * F2 open seated frame: stone shoulders seated under the oak lintel, block-built jambs, stone sill and feet, quiet
	 * slate inside. Decorations are placed by the manifest and skipped where they would collide with {@code avoid}
	 * (the live title box, in the same coordinates); the 211 px study gives them no text clearance.
	 */
	public void openFrame(Graphics2D g, int x, int y, int w, int h, Rectangle avoid) {
		JsonObject c = composition("frame.f2");
		MaterialKit.Asset a = asset(c.get("asset").getAsString());
		JsonObject corners = c.getAsJsonObject("corners"), e = c.getAsJsonObject("edges");
		Piece tl = a.piece(corners.get("tl").getAsString()), tr = a.piece(corners.get("tr").getAsString());
		Piece bl = a.piece(corners.get("bl").getAsString()), br = a.piece(corners.get("br").getAsString());
		Piece jl = a.piece(e.getAsJsonObject("left").get("piece").getAsString());
		Piece jr = a.piece(e.getAsJsonObject("right").get("piece").getAsString());
		Piece sill = a.piece(e.getAsJsonObject("bottom").get("piece").getAsString());
		JsonObject lin = c.getAsJsonObject("lintel");
		MaterialKit.Asset oak = asset(lin.get("asset").getAsString());
		int lh = oak.piece("middle").rect.height;
		int seatY = KitValidator.intOr(c, "seatY", lh - KitValidator.intOr(lin, "seat", 0));
		int jy = seatY + tl.rect.height, fy = y + h - bl.rect.height;
		// slate inside first; the frame overlaps its edge
		Px.material(g, asset(c.get("material").getAsString()).piece("tile").whole,
			new Rectangle(x + jl.rect.width - 1, y + lh, w - jl.rect.width - jr.rect.width + 2, h - lh - sill.rect.height + 1), x, y);
		g.setColor(new Color(0, 0, 0, 46));
		g.fillRect(x + jl.rect.width - 1, y + lh, Math.max(0, w - jl.rect.width - jr.rect.width + 2), Math.max(0, h - lh - sill.rect.height + 1));
		Px.tile(g, jl.whole, x, y + jy, jl.rect.width, fy - (y + jy));
		Px.tile(g, jr.whole, x + w - jr.rect.width, y + jy, jr.rect.width, fy - (y + jy));
		Px.image(g, tl.whole, x, y + seatY);
		Px.image(g, tr.whole, x + w - tr.rect.width, y + seatY);
		Px.tile(g, sill.whole, x + bl.rect.width, fy, w - bl.rect.width - br.rect.width, sill.rect.height);
		Px.image(g, bl.whole, x, fy);
		Px.image(g, br.whole, x + w - br.rect.width, fy);
		// the seated lintel: underside shade, then the three-part beam
		Piece shadow = oak.piece("shadow");
		Px.tile(g, shadow.whole, x + oak.piece("endLeft").rect.width, y + lh, w - oak.piece("endLeft").rect.width - oak.piece("endRight").rect.width, shadow.rect.height);
		Px.threePart(g, oak.piece("endLeft").whole, oak.piece("middle").whole, oak.piece("endRight").whole, x, y, w);
		if (c.has("decor")) for (JsonElement de : c.getAsJsonArray("decor")) {
			JsonObject d = de.getAsJsonObject();
			Piece p = a.piece(d.get("piece").getAsString());
			String al = d.get("align").getAsString();
			int px = "center".equals(al) ? x + (w - p.rect.width) / 2 : "left".equals(al) ? x + d.get("x").getAsInt() : x + w - d.get("x").getAsInt() - p.rect.width;
			Rectangle r = new Rectangle(px, y + d.get("y").getAsInt(), p.rect.width, p.rect.height);
			if (avoid != null && r.intersects(avoid)) continue;
			Px.image(g, p.whole, r.x, r.y);
		}
	}

	/** Home beam (aged oak): fixed ends, repeated grain, underside shade below. Returns the face height. */
	public int beam(Graphics2D g, int x, int y, int w) {
		JsonObject c = composition("beam.home");
		MaterialKit.Asset a = asset(c.get("asset").getAsString());
		Piece l = a.piece("endLeft"), m = a.piece("middle"), r = a.piece("endRight"), s = a.piece("shadow");
		Px.tile(g, s.whole, x, y + m.rect.height, w, s.rect.height);
		Px.threePart(g, l.whole, m.whole, r.whole, x, y, w);
		return m.rect.height;
	}

	public int beamHeight() { return composition("beam.home").get("height").getAsInt(); }
	public int beamShadow() { return asset(composition("beam.home").get("asset").getAsString()).piece("shadow").rect.height; }

	// ------------------------------------------------------------------ rail

	public int railWidth() { return composition("rail.shell").get("width").getAsInt(); }

	/** Quarried-stone backing (FR-ART-006: FR-ART-001 quarried stone at reduced brightness), anchored to the rail. */
	public void railBacking(Graphics2D g, int x, int y, int w, int h) {
		JsonObject c = composition("rail.shell");
		Px.material(g, asset(c.get("backingMaterial").getAsString()).piece("tile").whole, new Rectangle(x, y, w, h), x, 0);
		double shade = c.has("backingShade") ? c.get("backingShade").getAsDouble() : kit.number("railBackingShade", 0.45);
		Composite old = g.getComposite();
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, shade))));
		g.setColor(Color.BLACK);
		g.fillRect(x, y, w, h);
		g.setComposite(old);
	}

	public enum SocketState { NORMAL, HOVER, SELECTED, DISABLED }

	/** Socket (FR-ART-005) for a state, at the button origin. */
	public void socket(Graphics2D g, SocketState state, int x, int y) {
		JsonObject c = composition("rail.shell");
		String key = state == SocketState.SELECTED ? "selected" : state == SocketState.HOVER && c.has("hover") ? "hover"
			: state == SocketState.DISABLED && c.has("disabled") ? "disabled" : "socket";
		Px.image(g, asset(c.get("asset").getAsString()).piece(c.get(key).getAsString()).whole, x, y);
	}

	/** The FR-ART-006 glyph for a route id, or null when the kit has none for it. */
	public BufferedImage railGlyph(String routeId) {
		JsonObject c = composition("rail.shell");
		JsonObject icons = c.getAsJsonObject("icons");
		if (routeId == null || !icons.has(routeId)) return null;
		return asset(c.get("asset").getAsString()).piece(icons.get(routeId).getAsString()).whole;
	}

	public int[] railIconOffset() { return KitValidator.ints(composition("rail.shell"), "iconOffset", 2); }

	// ------------------------------------------------------------------ controls (FR-ART-003)

	/** Paints a control body: {@code family} primary | secondary | selected, {@code state} normal | hover | pressed | disabled. */
	public void control(Graphics2D g, String family, String state, int x, int y, int w, int h, boolean focused) {
		MaterialKit.Asset a = asset("controls");
		String id = family + "." + state;
		if (!a.pieces.containsKey(id)) id = family + ".normal";
		Px.nineSlice(g, a.piece(id), x, y, w, h, true);
		if (focused) Px.nineSlice(g, a.piece("focus.ring"), x, y, w, h, false);
	}

	// ------------------------------------------------------------------ meter (FR-ART-003)

	public int meterHeight() { return asset("meter").piece("groove").rect.height; }

	/**
	 * Groove with the fill to {@code fraction} of the well, or the unknown pattern across the well when
	 * {@code fraction} is null (progress unknown: never drawn as zero or full).
	 */
	public void meter(Graphics2D g, int x, int y, int w, Double fraction) {
		MaterialKit.Asset a = asset("meter");
		Piece groove = a.piece("groove");
		Px.nineSlice(g, groove, x, y, w, groove.rect.height, true);
		int[] well = groove.intArray("well");
		int wx = x + well[0], wy = y + well[1], ww = w - (groove.rect.width - well[2]), wh = well[3];
		if (ww <= 0) return;
		if (fraction == null) {
			Px.tile(g, a.piece("unknown").whole, wx, wy, ww, wh);
			return;
		}
		int fill = Progress.of(fraction).fill(ww);
		if (fill <= 0) return;
		Px.tile(g, a.piece("fill").whole, wx, wy, fill, wh);
		Piece lip = a.piece("lip");
		if (fill < ww) Px.image(g, lip.whole, wx + fill - lip.rect.width, wy);
	}

	// ------------------------------------------------------------------ diagnostics for the qualification evidence

	public long runtimeBytes() { return kit.runtimeBytes(); }
	public long decodedBytes() { return kit.decodedBytes(); }
	public long preparedPlaneBytes() { return kit.preparedPlaneBytes(); }

	static int[] ints(JsonObject o, String k) {
		JsonArray a = o.getAsJsonArray(k);
		int[] out = new int[a.size()];
		for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsInt();
		return out;
	}
}
