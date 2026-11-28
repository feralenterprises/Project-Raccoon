package com.feralenterprises.raccoon.ui.r02.skin;

import com.feralenterprises.raccoon.ui.r02.paint.Border;
import com.feralenterprises.raccoon.ui.r02.paint.BoxShadow;
import com.feralenterprises.raccoon.ui.r02.paint.BoxStyle;
import com.feralenterprises.raccoon.ui.r02.paint.Css;
import com.feralenterprises.raccoon.ui.r02.paint.LayerStack;
import com.feralenterprises.raccoon.ui.r02.paint.TextFx;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One skin: a data-only package (manifest {@code skin.json} plus optional PNG blocks) that restyles the shared
 * components without code. Everything a skin does not name falls back to its parent and finally to Classic Burrow,
 * the approved R02 look. See {@code docs/SKINS.md} for the versioned manifest ({@value #SCHEMA}).
 *
 * <p>Three kinds of LEGO block, each individually replaceable:
 * <ul>
 * <li><b>ink</b> recolours the approved colours (everywhere: shell, components, lanes, data-driven backdrops);
 * <li><b>blocks</b> override individual component styles by id ({@code card}, {@code rail-active}, ...), property by
 * property: unspecified properties keep the parent's value;
 * <li><b>art</b> replaces or filters individual art blocks by name or name pattern ({@code PR-032_rough_timber},
 * {@code arena-*}); navigation icons, OSRS sprites and items, and boss portraits are locked.
 * </ul>
 * Backdrops may additionally be replaced or overlaid per route.
 */
public final class SkinPack {
	public static final String SCHEMA = "raccoon-skin/1";
	public static final String CLASSIC = "classic-burrow";
	static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]{1,39}");
	static final Pattern ART_KEY = Pattern.compile("[A-Za-z0-9_*.-]{1,80}");
	/**
	 * Art no skin may replace or filter: authentic OSRS sprites, item and skill images (including pets drawn as items),
	 * and the boss/bounty portraits that identify game entities, so a skin can never show a misleading substitute. The
	 * approved navigation icons ({@code rail-*}) are not filtered either; a skin supplies its own navigation artwork
	 * through the {@code nav-<destination>} slots instead (destination ids, order and behaviour never change).
	 */
	static final Pattern LOCKED_ART = Pattern.compile("(rail-|sprite-|item-|skill-|portrait-|bounty-|scene-|dagannoth-).*");
	/** The 12 navigation icon slots ({@code nav-home} ...), one per fixed destination id. */
	public static final java.util.List<String> NAV_SLOTS = java.util.Collections.unmodifiableList(java.util.Arrays.asList(
		"home", "pathfinder", "outfit", "activity", "files", "bank", "quests", "chronicle", "bounties", "friends", "capture", "xpstash"));
	private static final Set<String> TOP = Set.of("schema", "id", "name", "version", "author", "description", "licence", "parent",
		"ink", "environmentInk", "blocks", "art", "backdrops", "notes");
	static final Set<String> BLOCK_KEYS = Set.of("background-image", "background-size", "background-position", "background-repeat",
		"background-color", "border", "box-shadow", "border-radius", "color", "text-shadow", "decorations", "note");
	private static final Set<String> ART_SPEC = Set.of("file", "from", "filter", "note");
	private static final Set<String> BACKDROP_KEYS = Set.of("mode", "background-image", "background-size", "background-position",
		"background-repeat", "background-color", "note");

	/** One block override: the CSS properties it sets (validated at load). */
	public static final class Block {
		final String id;
		final Map<String, String> props;
		final Float radius;
		final boolean dropDecorations;

		Block(String id, Map<String, String> props, Float radius, boolean dropDecorations) {
			this.id = id; this.props = props; this.radius = radius; this.dropDecorations = dropDecorations;
		}

		/** The override built over {@code base} (the parent's resolved style). */
		BoxStyle over(BoxStyle base) {
			BoxStyle.Builder b = BoxStyle.of(base.id()).from(base, !dropDecorations).skinned();
			if (props.containsKey("background-image") || props.containsKey("background-color"))
				b.background(props.get("background-image"), props.get("background-size"), props.get("background-position"),
					props.get("background-repeat"), props.get("background-color"));
			if (props.containsKey("border")) b.border(props.get("border"));
			if (props.containsKey("box-shadow")) b.shadow(props.get("box-shadow"));
			if (radius != null) b.radius(radius);
			if (props.containsKey("color") || props.containsKey("text-shadow"))
				b.text(props.getOrDefault("color", null), props.getOrDefault("text-shadow", "none"), base);
			return b.build();
		}
	}

	/** One art block: a replacement file in the pack, or another art name, optionally filtered. */
	public static final class Art {
		final String key;
		final BufferedImage file;
		final String from;
		final ImageFilter filter;
		final Pattern glob;

		Art(String key, BufferedImage file, String from, ImageFilter filter) {
			this.key = key; this.file = file; this.from = from; this.filter = filter;
			this.glob = key.contains("*") ? Pattern.compile(Pattern.quote(key).replace("*", "\\E.*\\Q")) : null;
		}

		boolean matches(String name) { return glob == null ? key.equals(name) : glob.matcher(name).matches(); }
	}

	/** A route backdrop: replace the recorded route background, or paint over it. */
	public static final class Backdrop {
		final boolean overlay;
		final LayerStack stack;
		Backdrop(boolean overlay, LayerStack stack) { this.overlay = overlay; this.stack = stack; }
	}

	public final String id, name, version, author, description, licence, parent;
	final ColorTransform ink, environmentInk;
	final Map<String, Block> blocks;
	final List<Art> art;
	final Map<String, Backdrop> backdrops;
	/** Where it came from: "built-in" or the community file. */
	public final String origin;

	private SkinPack(String id, String name, String version, String author, String description, String licence, String parent,
		ColorTransform ink, ColorTransform environmentInk, Map<String, Block> blocks, List<Art> art, Map<String, Backdrop> backdrops, String origin) {
		this.id = id; this.name = name; this.version = version; this.author = author; this.description = description; this.licence = licence;
		this.parent = parent; this.ink = ink; this.environmentInk = environmentInk; this.blocks = Collections.unmodifiableMap(blocks);
		this.art = Collections.unmodifiableList(art); this.backdrops = Collections.unmodifiableMap(backdrops); this.origin = origin;
	}

	/** The approved R02 look itself: no changes. */
	public static final SkinPack CLASSIC_BURROW = new SkinPack(CLASSIC, "Classic Burrow", "1.0.0", "Project Raccoon",
		"The approved R02 look: stone, timber, parchment and brass.", "Project Raccoon", null, ColorTransform.IDENTITY,
		ColorTransform.IDENTITY, Collections.emptyMap(), Collections.emptyList(), Collections.emptyMap(), "built-in");

	public Set<String> blockIds() { return blocks.keySet(); }
	public int artBlocks() { return art.size(); }
	public boolean classic() { return CLASSIC.equals(id); }

	@Override public String toString() { return name + " (" + id + " " + version + ", " + origin + ")"; }

	/**
	 * Parses and validates a manifest. {@code files} resolves pack-relative PNG paths to already size-checked images
	 * (null when absent). Throws {@link IllegalArgumentException} naming the first problem; nothing is partially loaded.
	 */
	static SkinPack parse(String json, java.util.function.Function<String, BufferedImage> files, String origin) {
		Map<String, Object> o = SkinJson.obj(SkinJson.parse(json, "skin.json"), "skin.json");
		SkinJson.only(o, TOP, "skin.json");
		if (!SCHEMA.equals(o.get("schema"))) throw new IllegalArgumentException("skin.json: schema must be \"" + SCHEMA + "\" (was " + o.get("schema") + ")");
		String id = SkinJson.str(o.get("id"), "id");
		if (!ID.matcher(id).matches()) throw new IllegalArgumentException("id: '" + id + "' must be 2-40 of a-z, 0-9 and '-'");
		String name = text(o, "name", 40, true), version = text(o, "version", 20, true);
		String parent = o.get("parent") == null ? CLASSIC : SkinJson.str(o.get("parent"), "parent");
		if (parent.equals(id)) throw new IllegalArgumentException("parent: a skin cannot be its own parent");
		ColorTransform ink = ColorTransform.parse(o.get("ink"), "ink");
		ColorTransform env = ColorTransform.parse(o.get("environmentInk"), "environmentInk");

		Map<String, Block> blocks = new LinkedHashMap<>();
		if (o.get("blocks") != null) for (Map.Entry<String, Object> e : SkinJson.obj(o.get("blocks"), "blocks").entrySet())
			blocks.put(e.getKey(), block(e.getKey(), SkinJson.obj(e.getValue(), "blocks." + e.getKey())));

		List<Art> art = new java.util.ArrayList<>();
		if (o.get("art") != null) for (Map.Entry<String, Object> e : SkinJson.obj(o.get("art"), "art").entrySet()) {
			String k = e.getKey(), where = "art." + k;
			if (!ART_KEY.matcher(k).matches()) throw new IllegalArgumentException(where + ": bad art name or pattern");
			if (k.startsWith("nav-")) {
				if (!NAV_SLOTS.contains(k.substring(4))) throw new IllegalArgumentException(where + ": unknown navigation slot (slots: nav-" + String.join(", nav-", NAV_SLOTS) + ")");
				Map<String, Object> ns = SkinJson.obj(e.getValue(), where);
				SkinJson.only(ns, Set.of("file", "note"), where);
				BufferedImage ni = files.apply(SkinJson.str(ns.get("file"), where + ".file"));
				if (ni == null) throw new IllegalArgumentException(where + ".file: not a PNG in this skin");
				if (ni.getWidth() > 64 || ni.getHeight() > 64) throw new IllegalArgumentException(where + ".file: navigation icons are at most 64x64 (drawn at 30x30)");
				art.add(new Art(k, ni, null, ImageFilter.NONE));
				continue;
			}
			if (LOCKED_ART.matcher(k.replace("*", "x")).matches() || k.equals("*"))
				throw new IllegalArgumentException(where + ": navigation icons, OSRS sprites/items and portraits cannot be replaced by a skin");
			Map<String, Object> s = SkinJson.obj(e.getValue(), where);
			SkinJson.only(s, ART_SPEC, where);
			BufferedImage img = null;
			if (s.get("file") != null) {
				String f = SkinJson.str(s.get("file"), where + ".file");
				img = files.apply(f);
				if (img == null) throw new IllegalArgumentException(where + ".file: '" + f + "' is not a PNG in this skin");
			}
			String from = s.get("from") == null ? null : SkinJson.str(s.get("from"), where + ".from");
			if (img != null && from != null) throw new IllegalArgumentException(where + ": give 'file' or 'from', not both");
			if (from != null && LOCKED_ART.matcher(from).matches()) throw new IllegalArgumentException(where + ".from: locked art cannot be reused");
			art.add(new Art(k, img, from, ImageFilter.parse(s.get("filter"), where + ".filter")));
		}

		Map<String, Backdrop> bds = new LinkedHashMap<>();
		if (o.get("backdrops") != null) for (Map.Entry<String, Object> e : SkinJson.obj(o.get("backdrops"), "backdrops").entrySet()) {
			String where = "backdrops." + e.getKey();
			Map<String, Object> s = SkinJson.obj(e.getValue(), where);
			SkinJson.only(s, BACKDROP_KEYS, where);
			String mode = s.get("mode") == null ? "replace" : SkinJson.str(s.get("mode"), where + ".mode");
			if (!mode.equals("replace") && !mode.equals("overlay")) throw new IllegalArgumentException(where + ".mode: 'replace' or 'overlay'");
			LayerStack ls = css(where, () -> LayerStack.parse(opt(s, "background-image", where), opt(s, "background-size", where),
				opt(s, "background-position", where), opt(s, "background-repeat", where), opt(s, "background-color", where)));
			bds.put(e.getKey(), new Backdrop(mode.equals("overlay"), ls));
		}
		return new SkinPack(id, name, version, text(o, "author", 60, false), text(o, "description", 280, false), text(o, "licence", 120, false),
			parent, ink, env, blocks, art, bds, origin);
	}

	private static Block block(String id, Map<String, Object> s) {
		String where = "blocks." + id;
		if (!SkinRuntime.knownBlock(id)) throw new IllegalArgumentException(where + ": unknown block id (known: " + SkinRuntime.knownBlocks() + ")");
		SkinJson.only(s, BLOCK_KEYS, where);
		Map<String, String> p = new LinkedHashMap<>();
		Float radius = null;
		boolean drop = false;
		for (Map.Entry<String, Object> e : s.entrySet()) {
			String k = e.getKey();
			if (k.equals("note")) continue;
			if (k.equals("border-radius")) { radius = SkinJson.num(e.getValue(), 0, 999, where + ".border-radius"); continue; }
			String v = SkinJson.str(e.getValue(), where + "." + k);
			if (k.equals("decorations")) {
				if (!v.equals("inherit") && !v.equals("none")) throw new IllegalArgumentException(where + ".decorations: 'inherit' or 'none'");
				drop = v.equals("none");
				continue;
			}
			p.put(k, v);
		}
		// validate every CSS value now (painters never parse at paint time)
		css(where, () -> p.containsKey("background-image") || p.containsKey("background-color")
			? LayerStack.parse(p.get("background-image"), p.get("background-size"), p.get("background-position"), p.get("background-repeat"), p.get("background-color")) : null);
		if (p.containsKey("border")) css(where + ".border", () -> Border.parse(p.get("border")));
		if (p.containsKey("box-shadow")) css(where + ".box-shadow", () -> BoxShadow.parse(p.get("box-shadow")));
		if (p.containsKey("color")) css(where + ".color", () -> Css.color(p.get("color")));
		if (p.containsKey("text-shadow")) css(where + ".text-shadow", () -> TextFx.parse(p.get("text-shadow")));
		return new Block(id, p, radius, drop);
	}

	private static <T> T css(String where, java.util.function.Supplier<T> s) {
		try { return s.get(); } catch (IllegalArgumentException e) { throw e.getMessage() != null && e.getMessage().startsWith(where) ? e : new IllegalArgumentException(where + ": " + e.getMessage()); }
		catch (RuntimeException e) { throw new IllegalArgumentException(where + ": unsupported CSS value (" + e + ")"); }
	}

	private static String opt(Map<String, Object> s, String k, String where) { return s.get(k) == null ? null : SkinJson.str(s.get(k), where + "." + k); }

	private static String text(Map<String, Object> o, String k, int max, boolean required) {
		if (o.get(k) == null) { if (required) throw new IllegalArgumentException(k + ": required"); return ""; }
		String v = SkinJson.str(o.get(k), k).trim();
		if (v.isEmpty() && required) throw new IllegalArgumentException(k + ": required");
		if (v.length() > max) throw new IllegalArgumentException(k + ": longer than " + max + " characters");
		for (char c : v.toCharArray()) if (Character.isISOControl(c)) throw new IllegalArgumentException(k + ": control characters are not allowed");
		return v;
	}
}
