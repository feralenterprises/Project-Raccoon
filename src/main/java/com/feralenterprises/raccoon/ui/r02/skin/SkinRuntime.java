package com.feralenterprises.raccoon.ui.r02.skin;

import com.feralenterprises.raccoon.ui.r02.paint.BoxStyle;
import com.feralenterprises.raccoon.ui.r02.paint.LayerStack;
import com.feralenterprises.raccoon.ui.r02.paint.PaintCache;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/**
 * The active skin for this plugin (one Raccoon panel per client, so one per JVM: the colours and styles that consult
 * it are written once as constants). Switching only changes how things are painted: components, layouts, navigation,
 * data and account state are untouched, and the caller repaints (see {@code UiContext#setSkin}).
 *
 * <p>Resolution always falls back: the active skin, then its parent chain, then Classic Burrow (the approved R02
 * values, unchanged).
 */
public final class SkinRuntime {
	/** Component style ids a skin may restyle (docs/SKINS.md); a manifest naming any other id is refused. */
	private static final Set<String> BLOCKS = Collections.unmodifiableSet(new TreeSet<>(java.util.Arrays.asList(
		"brackets", "button-filter", "button-filter-pressed", "button-primary", "button-text", "card", "card-rule", "dot-live", "dot-offline",
		"ff-card", "field", "footnote", "head-parchment", "head-parchment-sheen", "head-timber", "head-timber-sheen", "head-timber-wood",
		"header", "header-button", "header-icon", "header-rule", "meter-fill", "meter-track", "r02-action", "r02-action-on", "rail",
		"rail-active", "rail-hover", "rail-tick", "select", "tab", "tab-selected")));

	private static final class Active {
		final List<SkinPack> chain; // active first, Classic last (Classic contributes nothing)
		final ColorTransform ui, env;
		Active(List<SkinPack> chain) {
			this.chain = chain;
			ColorTransform u = ColorTransform.IDENTITY, e = ColorTransform.IDENTITY;
			for (int i = chain.size() - 1; i >= 0; i--) { u = chain.get(i).ink.after(u); e = chain.get(i).environmentInk.after(e); }
			ui = u; env = e;
		}
	}

	private static volatile Active active = new Active(Collections.singletonList(SkinPack.CLASSIC_BURROW));
	private static volatile int generation;
	private static final Map<BoxStyle, BoxStyle> styles = Collections.synchronizedMap(new IdentityHashMap<>());
	private static final Map<String, Object> art = new ConcurrentHashMap<>();
	private static final Object NONE = new Object();
	private static final List<Runnable> listeners = new CopyOnWriteArrayList<>();

	private SkinRuntime() { }

	public static boolean knownBlock(String id) { return BLOCKS.contains(id); }
	public static Set<String> knownBlocks() { return BLOCKS; }

	/** Incremented on every switch; colour and art caches compare against it. */
	public static int generation() { return generation; }

	public static SkinPack active() { return active.chain.get(0); }

	/**
	 * Makes {@code chain.get(0)} the active skin; {@code chain} is it followed by its ancestors (resolved by the
	 * registry). Clears rendered-layer caches. Call on the EDT, then repaint.
	 */
	public static synchronized void activate(List<SkinPack> chain) {
		List<SkinPack> c = new ArrayList<>(chain);
		if (c.isEmpty() || !c.get(c.size() - 1).classic()) c.add(SkinPack.CLASSIC_BURROW);
		active = new Active(Collections.unmodifiableList(c));
		styles.clear();
		art.clear();
		PaintCache.SHARED.clear();
		PaintCache.BACKDROPS.clear();
		PaintCache.HEADERS.clear();
		generation++;
		for (Runnable r : listeners) r.run();
	}

	/** Back to Classic Burrow (tests). */
	public static void reset() { activate(Collections.singletonList(SkinPack.CLASSIC_BURROW)); }

	/** Runs after each switch (on the switching thread). */
	public static void addListener(Runnable r) { listeners.add(r); }
	public static void removeListener(Runnable r) { listeners.remove(r); }

	static int map(int argb, Ink.Domain domain) {
		Active a = active;
		ColorTransform t = domain == Ink.Domain.ENVIRONMENT ? a.env : a.ui;
		return t.identity() ? argb : t.apply(argb);
	}

	/** The active skin's version of a component style (itself under Classic Burrow). */
	public static BoxStyle style(BoxStyle base) {
		if (base.skinned()) return base;
		Active a = active;
		if (a.chain.size() == 1) return base;
		BoxStyle s = styles.get(base);
		if (s != null) return s;
		s = base;
		for (int i = a.chain.size() - 1; i >= 0; i--) {
			SkinPack.Block b = a.chain.get(i).blocks.get(base.id());
			if (b != null) s = b.over(s);
		}
		styles.put(base, s);
		return s;
	}

	/** The active skin's route backdrop, or null (paint the recorded route background). */
	public static SkinPack.Backdrop backdrop(String route) {
		for (SkinPack p : active.chain) {
			SkinPack.Backdrop b = p.backdrops.get(route);
			if (b == null) b = p.backdrops.get("*");
			if (b != null) return b;
		}
		return null;
	}

	public static boolean backdropOverlay(SkinPack.Backdrop b) { return b.overlay; }
	public static LayerStack backdropStack(SkinPack.Backdrop b) { return b.stack; }

	/** Art lookups through the active skin's art blocks (locked art always passes through unchanged). */
	public static Function<String, BufferedImage> images(Function<String, BufferedImage> base) {
		if (active.chain.size() == 1) return base;
		return name -> image(name, base);
	}

	/**
	 * The active skin's own navigation artwork for a destination id ({@code nav-<id>} slot), or null: the approved icon.
	 * Classic Burrow and Ashen Burrow supply none.
	 */
	public static BufferedImage navIcon(String destination) {
		if (active.chain.size() == 1 || destination == null) return null;
		for (SkinPack p : active.chain) for (SkinPack.Art x : p.art) if (x.glob == null && x.key.equals("nav-" + destination)) return x.file;
		return null;
	}

	/** An image already in hand (lane-drawn textures) under its approved art name. */
	public static BufferedImage texture(String name, BufferedImage img) {
		if (img == null || active.chain.size() == 1) return img;
		return image(name, n -> n.equals(name) ? img : artSource.apply(n));
	}

	private static volatile Function<String, BufferedImage> artSource = n -> null;
	private static final Map<BufferedImage, String> tags = Collections.synchronizedMap(new java.util.WeakHashMap<>());

	/** Records the approved art name of an image a panel draws itself (so skins can treat it like named art). */
	public static BufferedImage tag(BufferedImage img, String name) { if (img != null && name != null) tags.put(img, name); return img; }

	/** A panel-drawn image through the active skin's art blocks (unchanged when untagged or under Classic Burrow). */
	public static BufferedImage texture(BufferedImage img) {
		if (img == null || active.chain.size() == 1) return img;
		String n = tags.get(img);
		return n == null ? img : texture(n, img);
	}

	/** The shared art lookup (bundled art), for art blocks that start from another approved image. */
	public static void setArtSource(Function<String, BufferedImage> source) { artSource = source == null ? n -> null : source; }

	private static BufferedImage image(String name, Function<String, BufferedImage> base) {
		if (name == null || SkinPack.LOCKED_ART.matcher(name).matches()) return base.apply(name);
		Object hit = art.get(name);
		if (hit == NONE) return base.apply(name);
		if (hit != null) return (BufferedImage) hit;
		SkinPack.Art spec = null;
		for (SkinPack p : active.chain) {
			for (SkinPack.Art x : p.art) if (x.glob == null && x.matches(name)) { spec = x; break; }
			if (spec == null) for (SkinPack.Art x : p.art) if (x.glob != null && x.matches(name)) { spec = x; break; }
			if (spec != null) break;
		}
		if (spec == null) { art.put(name, NONE); return base.apply(name); }
		BufferedImage src = spec.file != null ? spec.file : base.apply(spec.from != null ? spec.from : name);
		if (src == null) return null; // still decoding: do not cache
		BufferedImage out = spec.filter.apply(src);
		art.put(name, out);
		return out;
	}
}
