package com.feralenterprises.raccoon.ui.r02.test;

import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.component.TextBlock;
import com.feralenterprises.raccoon.ui.component.Tone;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.r02.R02Json;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.component.R02Button;
import com.feralenterprises.raccoon.ui.r02.component.R02Card;
import com.feralenterprises.raccoon.ui.r02.component.R02Meter;
import com.feralenterprises.raccoon.ui.r02.component.R02Page;
import com.feralenterprises.raccoon.ui.r02.component.R02Select;
import com.feralenterprises.raccoon.ui.r02.component.R02TextField;
import com.feralenterprises.raccoon.ui.r02.component.SectionHead;
import com.feralenterprises.raccoon.ui.r02.env.Environment;
import com.feralenterprises.raccoon.ui.r02.env.HeaderHero;
import com.feralenterprises.raccoon.ui.r02.paint.R02Styles;
import com.feralenterprises.raccoon.ui.r02.type.R02FontSource;
import com.feralenterprises.raccoon.ui.r02.type.TypeRole;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * Rendered evidence for visual acceptance: the approved master beside the native Java render, with live text, for
 * components, headers, backdrops and a composed Home panel. Args: {@code <handoff> <route-backgrounds.json> <ref> <out>}.
 */
public final class R02Gallery {
	public static void main(String[] a) throws Exception {
		Path handoff = Paths.get(a[0]), routes = Paths.get(a[1]), ref = Paths.get(a[2]), out = Paths.get(a[3]);
		Files.createDirectories(out);
		R02Skin skin = R02Conformance.skin(handoff, routes);
		skin.clock.setReducedMotion(false);
		SwingUtilities.invokeAndWait(() -> {
			try {
				components(skin, ref, out);
				headers(skin, handoff, ref, out);
				panel(skin, handoff, out);
			} catch (IOException e) { throw new RuntimeException(e); }
		});
		System.out.println("gallery written to " + out);
	}

	static final Font LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 22);

	static BufferedImage labelled(String[] heads, List<BufferedImage[]> rows, String[] names, int gap) {
		int cols = heads.length, cw = 0, h = 40;
		for (BufferedImage[] r : rows) { for (BufferedImage i : r) cw = Math.max(cw, i.getWidth()); h += Arrays.stream(r).mapToInt(BufferedImage::getHeight).max().getAsInt() + gap; }
		int lw = names == null ? 0 : 260;
		BufferedImage s = new BufferedImage(lw + cols * (cw + gap), h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = s.createGraphics();
		g.setColor(new Color(24, 22, 19)); g.fillRect(0, 0, s.getWidth(), s.getHeight());
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setFont(LABEL); g.setColor(new Color(242, 213, 142));
		for (int c = 0; c < cols; c++) g.drawString(heads[c], lw + c * (cw + gap) + 4, 28);
		int y = 40;
		for (int r = 0; r < rows.size(); r++) {
			BufferedImage[] row = rows.get(r);
			if (names != null) { g.setFont(LABEL.deriveFont(18f)); g.drawString(names[r], 6, y + 24); }
			for (int c = 0; c < row.length; c++) g.drawImage(row[c], lw + c * (cw + gap), y, null);
			y += Arrays.stream(row).mapToInt(BufferedImage::getHeight).max().getAsInt() + gap;
		}
		g.dispose();
		return s;
	}

	/** Master element with its text vs the R02 component rendered over the master's own underlay. */
	static void components(R02Skin skin, Path ref, Path out) throws IOException {
		Map<String, Object> boxes = R02Json.obj(R02Json.parse(TestSkin.read(ref.resolve("boxes.json"))));
		String[] ids = {"head-parchment", "head-timber", "button-primary", "tab", "tab-selected", "filter", "field", "select", "meter"};
		List<BufferedImage[]> rows = new java.util.ArrayList<>();
		for (String id : ids) {
			Map<String, Object> b = R02Json.obj(boxes.get(id));
			String text = String.valueOf(R02Json.obj(b.get("text")).get("text")).split("\n")[0];
			int w = (int) Math.round(((Number) b.get("w")).doubleValue()), h = (int) Math.round(((Number) b.get("h")).doubleValue());
			double ox = ((Number) b.get("ox")).doubleValue(), oy = ((Number) b.get("oy")).doubleValue();
			JComponent c;
			switch (id) {
				case "head-parchment": c = new SectionHead(skin, SectionHead.Variant.PARCHMENT, text); break;
				case "head-timber": c = new SectionHead(skin, SectionHead.Variant.TIMBER, text).icon("skill-farming").disclosure(false); break;
				case "button-primary": c = new R02Button(skin, R02Button.Variant.PRIMARY, text); break;
				case "tab": c = new R02Button(skin, R02Button.Variant.TAB, text); break;
				case "tab-selected": { R02Button t = new R02Button(skin, R02Button.Variant.TAB, text); t.setSelected(true); c = t; break; }
				case "filter": c = new R02Button(skin, R02Button.Variant.FILTER, text); break;
				case "field": c = new R02TextField(skin, "Search name or ID…"); break;
				case "select": c = new R02Select<>(skin, new String[] {text}, "Sort"); break;
				default: { R02Meter m = new R02Meter(skin); m.setValue(1.0, "12 of 10 kills"); c = m; }
			}
			c.setSize(w, h);
			c.doLayout();
			BufferedImage master = ImageIO.read(ref.resolve("components/" + id + "__text.png").toFile());
			BufferedImage mine = ImageIO.read(ref.resolve("components/" + id + "__under.png").toFile());
			Graphics2D g = mine.createGraphics();
			g.scale(2, 2);
			g.translate(ox, oy);
			if (id.startsWith("button") || id.startsWith("tab") || id.equals("filter")) ((R02Button) c).variant(); // painted with outer shadow by the page in production
			if (id.equals("button-primary") || id.equals("tab-selected")) (id.equals("tab-selected") ? R02Styles.TAB_SELECTED : R02Styles.BUTTON_PRIMARY).paintOuterShadow(g, 0, 0, w, h);
			c.paint(g);
			if (id.startsWith("head-")) R02Styles.CARD.paintDecorations(g, new Rectangle2D.Double(-1, -1, w + 2, 400), skin.images());
			g.dispose();
			rows.add(new BufferedImage[] {master, mine});
		}
		ImageIO.write(labelled(new String[] {"Approved master (Chrome)", "Native Java2D (R02 foundation)"}, rows, ids, 12), "png", out.resolve("gallery-components.png").toFile());
	}

	/** Approved variant screenshots (live, mid-animation) vs HeaderHero with the same live text. */
	static void headers(R02Skin skin, Path handoff, Path ref, Path out) throws IOException {
		Map<String, Object> meta = R02Json.obj(R02Json.parse(TestSkin.read(ref.resolve("heroes/meta.json"))));
		String[] enc = {"scurrius", "vorkath", "zulrah", "cerberus", "alchemical-hydra", "the-nightmare", "callisto", "vet-ion", "tormented-demons", "yama"};
		String[] act = {"fishing", "wintertodt", "herbiboar", "attack", "farming", "sailing-courier", "idle", "banking"};
		List<BufferedImage[]> rows = new java.util.ArrayList<>();
		java.util.List<String> names = new java.util.ArrayList<>();
		HeaderHero hero = new HeaderHero(skin);
		hero.setSize(225, HeaderHero.HEIGHT);
		for (String k : enc) {
			Environment e = skin.environments.encounter(k).orElse(null);
			Path p = handoff.resolve("screenshots/variants/outfitter-encounters/boss-" + k + ".png");
			if (e == null || !Files.exists(p)) continue;
			Map<String, Object> m = R02Json.obj(meta.get("encounter-" + k));
			hero.showEncounter(e, String.valueOf(m.get("title")), String.valueOf(m.get("sub")));
			hero.setPortraitPlaceholder(k.equals("vet-ion") ? "Portrait pending" : null);
			rows.add(new BufferedImage[] {scale2(ImageIO.read(p.toFile()).getSubimage(38, 29, 225, 100)), render2(hero)});
			names.add("encounter " + k);
		}
		for (String k : act) {
			Environment e = skin.environments.activity(k).orElse(null);
			Path p = handoff.resolve("screenshots/variants/activity-states/activity-" + k + ".png");
			if (e == null || !Files.exists(p)) continue;
			Map<String, Object> m = R02Json.obj(meta.get("activity-" + k));
			Object kind = m.get("kind");
			hero.showActivity(e, String.valueOf(m.get("title")), String.valueOf(m.get("sub")), kind == null ? null : String.valueOf(kind), !Boolean.TRUE.equals(m.get("noPortrait")));
			hero.setPortraitPlaceholder(null);
			rows.add(new BufferedImage[] {scale2(ImageIO.read(p.toFile()).getSubimage(38, 29, 225, 100)), render2(hero)});
			names.add("activity " + k);
		}
		hero.dispose();
		ImageIO.write(labelled(new String[] {"Approved master (variant screenshot, live)", "Native Java2D HeaderHero (same text)"}, rows, names.toArray(new String[0]), 10),
			"png", out.resolve("gallery-headers.png").toFile());
	}

	static BufferedImage scale2(BufferedImage i) {
		BufferedImage o = new BufferedImage(i.getWidth() * 2, i.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = o.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		g.drawImage(i, 0, 0, o.getWidth(), o.getHeight(), null);
		g.dispose();
		return o;
	}

	static BufferedImage render2(JComponent c) {
		BufferedImage o = new BufferedImage(c.getWidth() * 2, c.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = o.createGraphics();
		g.scale(2, 2);
		c.paint(g);
		g.dispose();
		return o;
	}

	/** A composed Home panel from the foundation pieces (static copy as in the approved default state). */
	static void panel(R02Skin skin, Path handoff, Path out) throws IOException {
		AssetProvider none = new AssetProvider() {
			@Override public BufferedImage art(ArtKey k) { return null; }
			@Override public BufferedImage nativeSprite(NativeSprite s, Runnable r) { return null; }
			@Override public BufferedImage item(int id, int q, Runnable r) { return null; }
			@Override public String provenance() { return "gallery"; }
		};
		UiContext ui = new UiContext(new R02FontSource(skin.type), none);
		R02Page page = new R02Page();
		SectionHead next = new SectionHead(skin, SectionHead.Variant.PARCHMENT, "Next Opportunity");
		R02Card feature = new R02Card(skin, next);
		R02Meter meter = new R02Meter(skin);
		meter.setValue(1.0, "12 of 10 kills");
		feature.addBody(text(ui, skin, "Scurrius KC goal", TypeRole.ROW_TITLE, new Color(0xeadcc4)), text(ui, skin, "12 / 10 kills · demo goal", TypeRole.META, new Color(0xd0bf9c)), meter,
			text(ui, skin, "Goal complete", TypeRole.META, new Color(0xa4b575)), new R02Button(skin, R02Button.Variant.PRIMARY, "View boss record ›"),
			new R02Button(skin, R02Button.Variant.TEXT, "Why this opportunity? ›"), new R02Button(skin, R02Button.Variant.TEXT, "Dismiss suggestion"));
		page.add(feature);
		R02Card other = new R02Card(skin, new SectionHead(skin, SectionHead.Variant.TIMBER, "Other Opportunities").icon("PR-066_map_desk"));
		other.addBody(text(ui, skin, "Cooking 70", TypeRole.ROW_TITLE, new Color(0xeadcc4)), text(ui, skin, "Raw tuna availability unknown", TypeRole.META, new Color(0xd0bf9c)),
			text(ui, skin, "Construction 50", TypeRole.ROW_TITLE, new Color(0xeadcc4)), text(ui, skin, "XP remaining unavailable", TypeRole.META, new Color(0xd0bf9c)));
		page.add(other);
		page.add(new R02Card(skin, new SectionHead(skin, SectionHead.Variant.TIMBER, "Recurring Activities").icon("skill-farming").disclosure(false)));
		page.add(new R02Card(skin, new SectionHead(skin, SectionHead.Variant.TIMBER, "Recent Activity").icon("sprite-197_0-skill-attack").disclosure(false)));
		page.setSize(225, ((StackLayout) page.getLayout()).heightForWidth(page, 225));
		R02FoundationTests.layoutTree(page);
		BufferedImage mine = new BufferedImage(526, 1800, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = mine.createGraphics();
		g.scale(2, 2);
		g.translate(38, 0);
		skin.backdrops.route("home").get().paintCached(g, 225, 900, 29, 847, skin.images());
		R02Styles.HEADER.paint(g, new Rectangle2D.Double(0, 0, 225, 29), skin.images());
		Font tf = skin.type.font(TypeRole.PANEL_TITLE);
		FontMetrics fm = g.getFontMetrics(tf);
		R02Styles.HEADER.textFx.draw(g, "Home", tf, R02Styles.HEADER.text, 8, 6 + (16 + fm.getAscent() - fm.getDescent()) / 2f);
		for (int i = 0; i < 2; i++) {
			R02Button b = i == 0 ? R02Button.headerBack(skin) : R02Button.headerSettings(skin);
			b.setSize(26, 26);
			Graphics2D bg = (Graphics2D) g.create(167 + i * 28, 1, 26, 26);
			b.paint(bg);
			bg.dispose();
		}
		Graphics2D pg = (Graphics2D) g.create(0, 29, 225, 847);
		page.paint(pg);
		pg.dispose();
		R02Styles.FOOTNOTE.paint(g, new Rectangle2D.Double(0, 876, 225, 24), skin.images());
		Font ff = skin.type.font(TypeRole.FOOTNOTE);
		g.setFont(ff);
		g.setColor(R02Styles.FOOTNOTE.text);
		g.drawString("Demo A · Offline", 20, 892);
		g.dispose();
		BufferedImage master = ImageIO.read(handoff.resolve("screenshots/home/default.png").toFile());
		ImageIO.write(labelled(new String[] {"Approved master: Home (rail included)", "Native Java2D: foundation pieces only (rows, vines, burrow and rail are lane/shell work)"},
			java.util.Collections.singletonList(new BufferedImage[] {master, mine}), null, 16), "png", out.resolve("gallery-home-panel.png").toFile());
		meter.dispose();
	}

	static JComponent text(UiContext ui, R02Skin skin, String s, TypeRole role, Color c) {
		TextBlock t = new TextBlock(ui, s, role == TypeRole.ROW_TITLE ? FontRole.VALUE : FontRole.SMALL, Tone.TEXT) {
			@Override protected void paintComponent(java.awt.Graphics g0) {
				Graphics2D g = (Graphics2D) g0.create();
				Font f = skin.type.font(role);
				g.setFont(f);
				g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
				g.setColor(c);
				g.drawString(s, 0, g.getFontMetrics().getAscent());
				g.dispose();
			}
		};
		return t;
	}
}
