package com.feralenterprises.raccoon.ui.r02.env;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.paint.Border;
import com.feralenterprises.raccoon.ui.r02.paint.BoxShadow;
import com.feralenterprises.raccoon.ui.r02.paint.Css;
import com.feralenterprises.raccoon.ui.r02.paint.ImageFx;
import com.feralenterprises.raccoon.ui.r02.paint.LayerStack;
import com.feralenterprises.raccoon.ui.r02.paint.PaintCache;
import com.feralenterprises.raccoon.ui.r02.paint.TextFx;
import com.feralenterprises.raccoon.ui.r02.type.TypeRole;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;

/**
 * The data-driven boss / activity header (Outfitter, Current Activity, Chronicle detail): one component renders every
 * approved encounter and activity from its {@link Environment}. Static layers (background stack, vignette, edge,
 * breathing glow, portrait and its glows) are cached per (environment, size, scale); each frame blits them and paints
 * the ambient particles, glow breathing and portrait idle on top. Text is live and accessible.
 */
public final class HeaderHero extends JComponent implements HeightForWidth, AmbientClock.Animated {
	public enum Mode { ENCOUNTER, ACTIVITY, ACTIVITY_NO_PORTRAIT }

	public static final int HEIGHT = 100;
	static final BoxShadow VIGNETTE = BoxShadow.parse("rgba(0, 0, 0, 0.5) -90px 0px 60px -40px inset, rgba(0, 0, 0, 0.55) 0px -18px 24px -10px inset");
	static final BoxShadow DROP = BoxShadow.parse("rgba(0, 0, 0, 0.6) 0px 2px 8px 0px");
	static final TextFx COPY_FX = TextFx.parse("rgb(0, 0, 0) 0px 2px 3px");
	static final TextFx SUB_FX = TextFx.parse("rgba(0, 0, 0, 0.9) 0px 1px 1px");

	private final R02Skin skin;
	private final Consumer<String> artListener;
	private Environment env;
	private Mode mode = Mode.ENCOUNTER;
	private String title = "", subtitle = "", kind;
	private TextFx titleFx = TextFx.NONE;
	private String placeholder;

	public HeaderHero(R02Skin skin) {
		this.skin = skin;
		setOpaque(true);
		artListener = name -> { if (env != null && (name.equals(env.heroImage) || env.heroBackground.assets().contains(name))) repaint(); };
		skin.art.addListener(artListener);
		addHierarchyListener(e -> { if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) skin.clock.update(); });
		skin.clock.register(this);
	}

	/** Outfitter / Chronicle: portrait at 7,6 in 87x88, copy bottom-anchored at 98 px. */
	public void showEncounter(Environment e, String title, String subtitle) { set(e, Mode.ENCOUNTER, title, subtitle, null); }

	/** Current Activity: portrait at 6,6 in 78x88 (or none), kind chip above the title. */
	public void showActivity(Environment e, String title, String subtitle, String kind, boolean portrait) {
		set(e, portrait ? Mode.ACTIVITY : Mode.ACTIVITY_NO_PORTRAIT, title, subtitle, kind);
	}

	private void set(Environment e, Mode m, String t, String s, String k) {
		env = e; mode = m; title = t == null ? "" : t; subtitle = s == null ? "" : s; kind = k;
		titleFx = TextFx.parse("rgba(0, 0, 0, 0.9) 0px 1px 0px, rgba(0, 0, 0, 0.8) 0px 0px 2px, " + rgba(e.glint, 0.45) + " 0px 0px 10px");
		getAccessibleContext().setAccessibleName(title + (subtitle.isEmpty() ? "" : ", " + subtitle));
		repaint();
	}

	/** Text shown in the portrait area when the encounter has no approved portrait (master: Vet'ion "Portrait pending"). */
	public void setPortraitPlaceholder(String text) { placeholder = text; repaint(); }

	public Environment environment() { return env; }
	public Mode mode() { return mode; }

	public void dispose() { skin.clock.unregister(this); skin.art.removeListener(artListener); }

	@Override public JComponent component() { return this; }
	@Override public Rectangle animatedBounds() { return new Rectangle(0, 0, getWidth(), HEIGHT); }
	@Override public int heightForWidth(int width) { return HEIGHT; }
	@Override public Dimension getPreferredSize() { return new Dimension(getWidth() > 0 ? getWidth() : 225, HEIGHT); }

	@Override
	public AccessibleContext getAccessibleContext() {
		if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
			@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
		};
		return accessibleContext;
	}

	int[] portraitBox() {
		if (mode == Mode.ACTIVITY && env != null && env.pixelHeroImage()) return new int[] {20, 28, 48, 48}; // #activity img.item-portrait
		return mode == Mode.ENCOUNTER ? new int[] {7, 6, 87, 88} : mode == Mode.ACTIVITY ? new int[] {6, 6, 78, 88} : null; // bottom: 5px of a 99 px padding box
	}
	int copyX() { return mode == Mode.ENCOUNTER ? 98 : mode == Mode.ACTIVITY ? 91 : 11; }

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = com.feralenterprises.raccoon.ui.r02.type.GameTextGraphics.wrap((Graphics2D) g0.create());
		int w = getWidth();
		if (env == null) { g.setColor(new Color(0x29241d)); g.fillRect(0, 0, w, HEIGHT); g.dispose(); return; }
		boolean still = skin.clock.reducedMotion();
		double t = skin.clock.seconds();
		double rest = env.portraitHidden() ? 0.8 : 1.0;
		double breathe = still ? rest : 0.75 + 0.25 * (0.5 - 0.5 * Math.cos(2 * Math.PI * (t % 5.0) / 5.0));
		if (placeholder != null || breathe < 0.999) paintStatic(g, w); // at full glow the screened layer alone is exact
		// breathing glow (::after): resting opacity 1 (0.8 where the master hides the portrait); animated .75 -> 1 -> .75
		// over 5 s. The Vet'ion placeholder replaces the glow pseudo-element in the master.
		// The glow is mix-blend-mode: screen. Screen at opacity o equals lerp(base, screen(base, glow), o), so the
		// screened base is cached once and cross-faded per frame: exact, and a single blit.
		if (placeholder == null) {
			Composite oc = g.getComposite();
			g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) breathe));
			g.drawImage(screened(g, w), 0, 0, w, HEIGHT, null);
			g.setComposite(oc);
		}
		int[] pb = portraitBox();
		if (pb != null) {
			// rp-idle: translateY 0 -> -2 px and scale 1 -> 1.015 over 4.6 s, about the box centre (none when still)
			double k = still ? 0 : 0.5 - 0.5 * Math.cos(2 * Math.PI * (t % 4.6) / 4.6), s = 1 + 0.015 * k;
			Graphics2D pg = com.feralenterprises.raccoon.ui.r02.type.GameTextGraphics.wrap((Graphics2D) g.create());
			pg.translate(pb[0] + pb[2] / 2.0, pb[1] + pb[3] / 2.0 - 2 * k);
			pg.scale(s, s);
			pg.translate(-(pb[0] + pb[2] / 2.0), -(pb[1] + pb[3] / 2.0));
			BufferedImage portrait = portraitLayer(pg);
			if (portrait != null) pg.drawImage(portrait, pb[0] - PAD, pb[1] - PAD, pb[2] + 2 * PAD, pb[3] + 2 * PAD, null);
			pg.dispose();
		}
		if (placeholder != null) { // master: ::after "Portrait pending", left 8, top 42, width 80, centred, 10 px Arial, --text at .8
			java.awt.Font pf = skin.type.font(TypeRole.KIND_CHIP);
			FontMetrics pm = g.getFontMetrics(pf);
			TextFx.NONE.draw(g, placeholder, pf, Css.withAlpha(env.text, 0.8), 8 + (80 - pm.stringWidth(placeholder)) / 2f, 42 + pm.getAscent());
		}
		paintCopy(g, w);
		if (!still) Ambient.paint(g, env.ambient, new Rectangle2D.Double(0, 0, w, HEIGHT - 1), t, env.glint);
		g.dispose();
	}

	private static final int PAD = 12; // room for the 8 px glint glow around the portrait box

	/** The portrait with its two drop-shadow glows, cached at the portrait box size (not the full header). */
	private BufferedImage portraitLayer(Graphics2D target) {
		int[] pb = portraitBox();
		String name = env.displayedHeroImage();
		if (pb == null || name == null || skin.image(name) == null) return null;
		int s = (int) Math.max(1, Math.ceil(target.getTransform().getScaleX() - 1e-6));
		return PaintCache.HEADERS.get(Arrays.<Object>asList("hero", "portrait", env.key, mode, s), () -> {
			BufferedImage b = new BufferedImage((pb[2] + 2 * PAD) * s, (pb[3] + 2 * PAD) * s, BufferedImage.TYPE_INT_ARGB_PRE);
			Graphics2D bg = b.createGraphics();
			bg.scale(s, s);
			bg.translate(PAD - pb[0], PAD - pb[1]);
			bg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			paintPortrait(bg, 0);
			bg.dispose();
			return b;
		});
	}

	private void paintStatic(Graphics2D g, int w) { g.drawImage(base(g, w), 0, 0, w, HEIGHT, null); }

	/** The base with the glow screen-blended at full opacity (CSS mix-blend-mode: screen). */
	private BufferedImage screened(Graphics2D g, int w) {
		BufferedImage base = base(g, w);
		return PaintCache.HEADERS.get(Arrays.<Object>asList("hero", "screened", env.key, w, base.getWidth(), base), () -> {
			int W = base.getWidth(), H = base.getHeight(), s = W / Math.max(1, w);
			BufferedImage glow = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
			Graphics2D gg = glow.createGraphics();
			gg.scale(s, s);
			gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			paintGlow(gg, w);
			gg.dispose();
			int[] b = base.getRGB(0, 0, W, H, null, 0, W), l = glow.getRGB(0, 0, W, H, null, 0, W);
			for (int i = 0; i < b.length; i++) {
				int a = l[i] >>> 24;
				if (a == 0) continue;
				int o = 0xff000000;
				for (int sh = 0; sh <= 16; sh += 8) {
					int bc = (b[i] >> sh) & 255, lc = (l[i] >> sh) & 255;
					int scr = 255 - (255 - bc) * (255 - lc) / 255;
					o |= (bc + (scr - bc) * a / 255) << sh;
				}
				b[i] = o;
			}
			BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB_PRE);
			out.setRGB(0, 0, W, H, b, 0, W);
			return out;
		});
	}

	private BufferedImage base(Graphics2D g, int w) {
		int s = (int) Math.max(1, Math.ceil(g.getTransform().getScaleX() - 1e-6));
		List<String> art = new ArrayList<>(env.heroBackground.assets());
		boolean ready = art.stream().allMatch(n -> skin.image(n) != null);
		return PaintCache.HEADERS.get(Arrays.<Object>asList("hero", "base", env.key, w, s, ready), () -> {
			BufferedImage b = new BufferedImage(w * s, HEIGHT * s, BufferedImage.TYPE_INT_ARGB_PRE);
			Graphics2D bg = b.createGraphics();
			bg.scale(s, s);
			bg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			Rectangle2D r = new Rectangle2D.Double(0, 0, w, HEIGHT);
			bg.setColor(env.ink);
			bg.fill(r);
			env.heroBackground.paint(bg, r, skin.images());
			VIGNETTE.paintInset(bg, r, 0);
			Border.bottom(1, env.edge).paint(bg, r, 0);
			bg.dispose();
			return b;
		});
	}

	private void paintGlow(Graphics2D g, int w) {
		LayerStack glow = LayerStack.parse("radial-gradient(62% 80% at 26% 55%, " + rgba(env.glint, 0.48) + ", rgba(0, 0, 0, 0) 72%), radial-gradient(120% 60% at 50% 0px, "
			+ rgba(env.light, 0.10) + ", rgba(0, 0, 0, 0) 70%)");
		// Where the master hides the portrait, the glow pseudo-element is the 80 px placeholder box (left 0, top 0).
		double gw = env.portraitHidden() ? 80 : w;
		glow.paint(g, new Rectangle2D.Double(0, 0, gw, HEIGHT - 1), skin.images());
	}

	private void paintPortrait(Graphics2D g, int w) {
		BufferedImage p = skin.image(env.displayedHeroImage());
		int[] pb = portraitBox();
		if (p == null || pb == null) return;
		int[] r = ImageFx.contain(p, pb[0], pb[1], pb[2], pb[3]);
		ImageFx.glow(g, p, r[0], r[1], r[2], r[3], Css.withAlpha(env.glint, 0.55), 8);
		ImageFx.glow(g, p, r[0], r[1], r[2], r[3], new Color(0, 0, 0, 230), 1);
		if (env.pixelHeroImage()) ImageFx.sprite(g, p, r[0], r[1], r[2], r[3]); else ImageFx.art(g, p, r[0], r[1], r[2], r[3]);
	}

	private void paintCopy(Graphics2D g, int w) {
		int x = copyX(), cw = w - x - (mode == Mode.ENCOUNTER ? 8 : mode == Mode.ACTIVITY ? 6 : 10);
		Font tf = skin.type.font(TypeRole.HERO_TITLE), sf = skin.type.font(TypeRole.HERO_SUBTITLE), kf = skin.type.font(TypeRole.KIND_CHIP);
		FontMetrics tm = g.getFontMetrics(tf), sm = g.getFontMetrics(sf), km = g.getFontMetrics(kf);
		int tlh = mode == Mode.ENCOUNTER ? 21 : 20, slh = mode == Mode.ENCOUNTER ? Math.round(skin.type.px(TypeRole.HERO_SUBTITLE) * 1.25f) : Math.round(skin.type.px(TypeRole.HERO_SUBTITLE) * 1.2f);
		List<String> tl = wrap(title, tm, cw), sl = wrap(subtitle, sm, cw);
		int chip = kind != null && mode != Mode.ENCOUNTER ? 13 + 5 : 0;
		int gap = mode == Mode.ENCOUNTER ? 5 : 4;
		int h = chip + tl.size() * tlh + (sl.isEmpty() ? 0 : gap + sl.size() * slh);
		int bottom = HEIGHT - (mode == Mode.ENCOUNTER ? 16 : 12);
		int y = bottom - h;
		if (chip > 0) {
			int cwid = km.stringWidth(kind) + 12;
			g.setColor(Css.withAlpha(env.glint, 0.55));
			g.draw(new RoundRectangle2D.Double(x + 0.5, y + 0.5, cwid - 1, 12, 17, 17));
			SUB_FX.draw(g, kind, kf, Color.WHITE, x + 6, y + 1 + (12 + km.getAscent() - km.getDescent()) / 2f);
			y += chip;
		}
		for (String l : tl) { titleFx.draw(g, l, tf, env.light, x, y + (tlh + tm.getAscent() - tm.getDescent()) / 2f); y += tlh; }
		if (!sl.isEmpty()) y += gap;
		for (String l : sl) { SUB_FX.draw(g, l, sf, env.text, x, y + (slh + sm.getAscent() - sm.getDescent()) / 2f); y += slh; }
	}

	static String rgba(Color c, double a) { return String.format(java.util.Locale.ROOT, "rgba(%d, %d, %d, %.3f)", c.getRed(), c.getGreen(), c.getBlue(), a); }

	static List<String> wrap(String text, FontMetrics fm, int width) {
		List<String> out = new ArrayList<>();
		if (text == null || text.isEmpty()) return out;
		StringBuilder cur = new StringBuilder();
		for (String word : text.split(" ")) {
			String cand = cur.length() == 0 ? word : cur + " " + word;
			if (cur.length() == 0 || fm.stringWidth(cand) <= width) { cur.setLength(0); cur.append(cand); }
			else { out.add(cur.toString()); cur.setLength(0); cur.append(word); }
		}
		out.add(cur.toString());
		return out;
	}
}
