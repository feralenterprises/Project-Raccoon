package com.feralenterprises.raccoon.playtest.r02.panel.activity;

import com.feralenterprises.raccoon.ui.shell.Lantern;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityInputs.Environment;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi.Label;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi.Style;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventureUi.TextAction;
import com.feralenterprises.raccoon.playtest.r02.objective.Objective;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveText;
import com.feralenterprises.raccoon.playtest.r02.objective.Objectives;
import com.feralenterprises.raccoon.playtest.r02.shared.PersonalGoalDialog;
import com.feralenterprises.raccoon.playtest.r02.shared.BossAcquisitions;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.ui.shell.RouteRequest;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteContext;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/**
 * R02 Current Activity (frozen {@code #activity}): environment hero, status line, Session progress card, notes, Data
 * details and the environment footer. Every colour and raster comes from the frozen environment preset for the
 * activity; values come only from the shared snapshot ({@link ActivityModel}). The page paints its own per-activity
 * environment because it changes with the observed activity. The Data details disclosure survives same-scope revisions.
 */
final class ActivityPanel extends JPanel implements HeightForWidth, Disposable {
	private final RouteContext context;
	private final UiContext ui;
	private final ActivityInputs in;
	private final Runnable textScaleChanged = this::rebuild;
	private ActivityModel model;
	private Environment env;
	private boolean detailsOpen;

	ActivityPanel(RouteContext context, ActivityInputs inputs) {
		super(new StackLayout(0));
		this.context = context;
		this.ui = context.ui();
		this.in = inputs;
		setName("activity");
		setOpaque(true);
		model = ActivityModel.of(context.snapshot(), context.registry(), in, context.clock().now(), context.activityFeed().view());
		rebuild();
		context.onSnapshot(this::onSnapshot);
		ui.addChangeListener(textScaleChanged);
		// PLAY: Burrow's engine publishes a new view only when its words change (EDT).
		stopFeed = context.activityFeed().onChange(() -> onSnapshot(context.snapshot()));
		// OBJ-001: persistent objectives change (created, paused, credited, completed) independently of the feed.
		// Coalesced and deferred: a change can be announced while this page is reading the board.
		stopObjectives = context.objectives().onChange(() -> {
			if (objectivesQueued || disposed) return;
			objectivesQueued = true;
			javax.swing.SwingUtilities.invokeLater(() -> { objectivesQueued = false; if (!disposed) rebuild(); });
		});
	}

	private final Runnable stopFeed, stopObjectives;
	private boolean objectivesQueued, disposed;

	@Override public void dispose() { disposed = true; ui.removeChangeListener(textScaleChanged); stopFeed.run(); stopObjectives.run(); }

	private void onSnapshot(FixtureSnapshot s) {
		model = ActivityModel.of(s, context.registry(), in, context.clock().now(), context.activityFeed().view());
		rebuild();
	}

	ActivityModel model() { return model; }

	private void rebuild() {
		var ws = com.feralenterprises.raccoon.ui.waystation.Waystation.of(ui);
		env = ws == null ? in.environment(model.environment) : new Environment("waystation", java.util.Map.of(
			"--ink", "#1b1c16", "--face", "#302c23", "--edge", "#82735a", "--light", "#f1d7a5",
			"--shade", "#29271e", "--tint", "#63523a", "--metal", "#c9bfa9", "--text", "#e8dcc0", "--glint", "#82a65f"), in);
		removeAll();
		add(new Hero());
		StackPanel main = new StackPanel(7);
		main.setOpaque(false);
		main.setBorder(new EmptyBorder(7, 7, 10, 7));
		main.add(new StatusRow());
		main.add(card());
		uniqueDrops(main);
		objectives(main);
		if (model.course != null && model.state != ActivityModel.State.UNAVAILABLE) raeun(main, model.course);
		if (model.state == ActivityModel.State.IDLE && !model.metrics.isEmpty()) main.add(note(model.notes.get(0), "activity-idle-note"));
		if (model.coverage != null && model.course == null) main.add(note(model.coverage, "activity-coverage"));
		main.add(details());
        add(main);
        if (model.footer != null) {
			if (ws == null) add(new Footer());
			else main.add(note(model.footer, "activity-footer"));
		}
        revalidate();
        repaint();
    }

    private void observedLoot(StackPanel parent) {
        if (!model.observedLoot.isEmpty()) {
			ThemedCard loot = section("Observed loot", "activity-observed-loot", List.of(), null);
			StackPanel rows = new StackPanel(0);
			rows.setOpaque(false);
			rows.setBorder(new EmptyBorder(0, 8, 7, 8));
			for (var drop : model.observedLoot)
				rows.add(new LineRow(new ActivityModel.Line(drop.label, drop.value), drop.itemId));
			loot.body.add(rows);
			parent.add(loot);
        }
    }

    private void uniqueDrops(StackPanel main) {
        String boss = BossAcquisitions.activeBoss(context);
        if (boss == null) return;
        var drops = BossAcquisitions.progress(context, boss);
        if (drops.isEmpty()) return;

        ThemedCard card = section("Unique Drops", "activity-unique-drops", List.of(), null);
        StackPanel rows = new StackPanel(3);
        rows.setOpaque(false);
        rows.setBorder(new EmptyBorder(0, 8, 7, 8));
        var ordered = new java.util.ArrayList<>(drops);
        ordered.sort(java.util.Comparator.comparingLong((BossAcquisitions.Progress row) -> row.currentSession).reversed());
        for (var row : ordered.subList(0, Math.min(3, ordered.size()))) {
            String session = row.currentSession > 0 ? "+" + row.currentSession + " this session" : "";
            rows.add(new LineRow(new ActivityModel.Line(row.drop.name(), session), row.drop.itemId()));
            String detail = row.recordedLabel() + " · " + row.logLabel() + " · " + row.drop.rateText()
                + row.historical.map(odds -> " · " + odds.byKc).orElse("");
            rows.add(new Label(ui, detail, Style.SMALL, row.currentSession > 0 ? env.light : env.text));
        }
        TextAction chronicle = new TextAction(ui, "All drops in Boss Chronicle ›", env.light);
        chronicle.setName("activity-chronicle-drops");
        chronicle.addActionListener(event -> context.navigate(RouteId.CHRONICLE, RouteRequest.Param.ENCOUNTER_DROPS, boss));
        rows.add(chronicle);
        card.body.add(rows);
        main.add(card);
    }

	// ------------------------------------------------------------------ content

	private JComponent card() {
		ThemedCard card = new ThemedCard(model.heading);
		card.setName("activity-card");
		if (!model.metrics.isEmpty()) {
			card.body.add(new Metrics(model.metrics));
			StackPanel sub = new StackPanel(0);
			sub.setOpaque(false);
			sub.setBorder(new EmptyBorder(5, 8, 7, 8));
			for (ActivityModel.Line l : model.lines) sub.add(new LineRow(l));
			card.body.add(new Rule(sub));
		} else {
			StackPanel n = new StackPanel(6);
			n.setOpaque(false);
			n.setBorder(new EmptyBorder(8, 8, 8, 8));
			for (String t : model.notes) {
				Label p = new Label(ui, t, Style.NOTE, env.text);
				p.setName("activity-note");
				n.add(p);
			}
			for (ActivityModel.Line l : model.lines) n.add(new LineRow(l));
			card.body.add(n);
		}
		return card;
	}

	private JComponent note(String text, String name) {
		Label l = new Label(ui, text, Style.NOTE, env.text);
		l.setName(name);
		JPanel p = new StackPanel(0);
		p.setOpaque(false);
		p.setBorder(new EmptyBorder(8, 8, 8, 8));
		p.add(l);
		return p;
	}

	private JComponent details() {
		StackPanel p = new StackPanel(0);
		p.setOpaque(false);
		p.setBorder(new EmptyBorder(0, 3, 0, 3));
		TextAction summary = new TextAction(ui, "Data details ›", env.light);
		summary.setName("activity-details");
		StackPanel body = new StackPanel(3);
		body.setOpaque(false);
		body.setVisible(detailsOpen);
		Label source = new Label(ui, ActivityModel.dataDetails(context.snapshot().scope()), Style.SMALL, env.text);
		source.setName("activity-details-text");
		body.add(source);
		observedLoot(body);
		body.add(new Label(ui, model.course == null ? ActivityModel.DATA_DETAILS_2
			: "Course metrics follow the activity session. Finished records are available in Feral Files.", Style.SMALL, env.text));
		if (model.course != null) {
			if (model.coverage != null) body.add(note(model.coverage, "activity-coverage"));
			for (String text : List.of(RaeunSections.PACE_NOTE, RaeunSections.SPLIT_NOTE, RaeunSections.CHEST_NOTE))
				body.add(new Label(ui, text, Style.SMALL, env.text));
		}
		List<String> diagnostics = new java.util.ArrayList<>(model.diagnostics);
		if (model.course != null) diagnostics.addAll(RaeunSections.diagnostics(model.course));
		for (String text : diagnostics) {
			Label diagnostic = new Label(ui, text, Style.SMALL, env.text);
			diagnostic.setName("activity-diagnostic");
			body.add(diagnostic);
		}
		summary.addActionListener(e -> {
			detailsOpen = !detailsOpen;
			body.setVisible(detailsOpen);
			revalidate();
			repaint();
		});
		p.add(summary);
		p.add(body);
		return p;
	}

	@Override public int heightForWidth(int width) { return ((StackLayout) getLayout()).heightForWidth(this, width); }

	@Override public Dimension getPreferredSize() {
		int w = getWidth() > 0 ? getWidth() : 225;
		return new Dimension(w, heightForWidth(w));
	}

	/** Frozen {@code #activity} background: ink (88% to 70%) over the surface texture at 180px. */
	@Override protected void paintComponent(Graphics g) {
		Graphics2D g2 = AdventureUi.prepare(g);
		int w = getWidth(), h = getHeight();
		var ws = com.feralenterprises.raccoon.ui.waystation.Waystation.of(ui);
		if (ws != null) {
			ws.woodlandBacking(g2, 0, 0, w, h);
			g2.dispose(); return;
		}
		g2.setColor(env.ink);
		g2.fillRect(0, 0, w, h);
		AdventureUi.tile(g2, env.surface, w, h, 180);
		g2.setPaint(new GradientPaint(0, h, alpha(env.ink, 0.88f), 0, 0, alpha(env.ink, 0.70f)));
		g2.fillRect(0, 0, w, h);
		g2.dispose();
	}

	static Color alpha(Color c, float a) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(255 * a)); }

	static Color mix(Color a, Color b, float wa) {
		return new Color(Math.round(a.getRed() * wa + b.getRed() * (1 - wa)), Math.round(a.getGreen() * wa + b.getGreen() * (1 - wa)),
			Math.round(a.getBlue() * wa + b.getBlue() * (1 - wa)));
	}

	private Font font(Style s) { return s.font(ui); }

	// ------------------------------------------------------------------ hero

	/** Frozen {@code .of-hero}: 100px scene, portrait at the left, kind/title/area copy. */
	private final class Hero extends JComponent implements HeightForWidth {
		private final BufferedImage portrait;

		Hero() {
			setName("activity-hero");
			// Polish layer: the glow breathes, the portrait idles and the environment's weather drifts (rp-breathe,
			// rp-idle, .rp-fx). Registered on the shared clock only while this hero is displayed.
			com.feralenterprises.raccoon.ui.r02.env.Motion.animate(this, ActivityPanel.this.ui, null);
			R02Assets a = context.assets();
			java.awt.image.BufferedImage boss = model.portraitBoss != null ? a.portrait(model.portraitBoss) : null;
			// A boss without portrait art falls back to its own item sprite (ACT-BOSS-01).
			portrait = model.heroImage != null ? model.heroImage : boss != null ? boss : model.portraitArt != null ? in.activityArt.get(model.portraitArt)
				: model.portraitItem != null ? a.item(model.portraitItem) : model.portraitSkill != null ? a.skillIcon(model.portraitSkill) : null;
		}

		private boolean hasPortrait() { return model.state == ActivityModel.State.ACTIVE && portrait != null; }

		private com.feralenterprises.raccoon.ui.waystation.Waystation station() {
			return com.feralenterprises.raccoon.ui.waystation.Waystation.of(ActivityPanel.this.ui);
		}

		private int copyX() { return hasPortrait() ? (station() == null ? 91 : 65) : 11; }

		private Style titleStyle() { return model.title.length() > 18 || model.planned ? Style.HERO_TITLE_LONG : Style.HERO_TITLE; }

		private int copyHeight(int width) {
			int cw = Math.max(1, width - copyX() - (station() == null ? 6 : 10));
			FontMetrics k = getFontMetrics(font(Style.TINY)), t = getFontMetrics(font(titleStyle())), s = getFontMetrics(font(Style.SMALL));
			return k.getHeight() + 5 + TextWrap.wrap(model.title, t, cw).size() * t.getHeight() + 4
				+ (model.subtitle == null ? 0 : TextWrap.wrap(model.subtitle, s, cw).size() * s.getHeight());
		}

		@Override public int heightForWidth(int width) { return Math.max(station() == null ? 100 : 72, copyHeight(width) + 19); }

		@Override public Dimension getPreferredSize() { return new Dimension(225, heightForWidth(225)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), h = getHeight();
			var ws = station();
			if (ws != null) {
				ws.card(g2, 0, 0, w, h);
				if (hasPortrait()) AdventureUi.contain(g2, portrait, 9, (h - 48) / 2, 48, 48);
				int x = copyX(), cw = Math.max(1, w - x - 10), y = (h - copyHeight(w)) / 2;
				y = text(g2, model.kind, font(Style.TINY), ws.color("text.secondary"), x, y, cw) + 5;
				y = text(g2, model.title, font(titleStyle()), ws.color("text.header"), x, y, cw) + 4;
				if (model.subtitle != null) text(g2, model.subtitle, font(Style.SMALL), ws.color("text.primary"), x, y, cw);
				g2.dispose(); return;
			}
			g2.setColor(env.ink);
			g2.fillRect(0, 0, w, h);
			if (env.scene != null) cover(g2, env.scene, w, h);
			g2.setPaint(new GradientPaint(0, h, env.ink, 0, h * 0.62f, alpha(env.ink, 0)));
			g2.fillRect(0, 0, w, h);
			g2.setPaint(new GradientPaint(w * 0.24f, 0, alpha(env.ink, 0), w * 0.85f, 0, alpha(env.ink, 0.8f)));
			g2.fillRect(0, 0, w, h);
			g2.setColor(env.edge);
			g2.fillRect(0, h - 1, w, 1);
			double t = com.feralenterprises.raccoon.ui.r02.env.Motion.seconds(ActivityPanel.this.ui);
			boolean still = com.feralenterprises.raccoon.ui.r02.env.Motion.still(ActivityPanel.this.ui);
			// .of-hero::after glow (radial glint at 26% 55%), breathing .75 -> 1 over 5 s (rp-breathe)
			double breathe = still ? 1 : 0.75 + 0.25 * com.feralenterprises.raccoon.ui.r02.env.Motion.wave(t, 5, 0);
			paintGlow(g2, w, h, breathe);
			if (hasPortrait()) {
				// rp-idle: up 2 px and scale 1.015 about the portrait box, 4.6 s
				double k = still ? 0 : com.feralenterprises.raccoon.ui.r02.env.Motion.wave(t, 4.6, 0), sc = 1 + 0.015 * k;
				int[] box = model.heroImage == null && model.itemPortrait() ? new int[] {20, h - 24 - 48, 48, 48} : new int[] {6, h - 5 - 88, 78, 88};
				Graphics2D pg = (Graphics2D) g2.create();
				pg.translate(box[0] + box[2] / 2.0, box[1] + box[3] / 2.0 - 2 * k);
				pg.scale(sc, sc);
				pg.translate(-(box[0] + box[2] / 2.0), -(box[1] + box[3] / 2.0));
				AdventureUi.contain(pg, portrait, box[0], box[1], box[2], box[3]);
				pg.dispose();
			}
			if (!still) com.feralenterprises.raccoon.ui.r02.env.Ambient.paint(g2, ambient(),
				new java.awt.geom.Rectangle2D.Double(0, 0, w, h - 1), t, env.glint);
			int x = copyX(), cw = Math.max(1, w - x - 6), y = h - 11 - copyHeight(w);
			y = text(g2, model.kind.toUpperCase(Locale.ROOT), font(Style.TINY), env.light, x, y, cw) + 5;
			y = text(g2, model.title, font(titleStyle()), env.light, x, y, cw) + 4;
			if (model.subtitle != null) text(g2, model.subtitle, font(Style.SMALL), env.text, x, y, cw);
			g2.dispose();
		}

		private void paintGlow(Graphics2D g2, int w, int h, double opacity) {
			double cx = w * 0.26, cy = h * 0.55, rx = w * 0.62, ry = h * 0.80;
			if (rx <= 0 || ry <= 0) return;
			java.awt.geom.AffineTransform at = new java.awt.geom.AffineTransform();
			at.translate(cx, cy);
			at.scale(rx, ry);
			Color inner = alpha(env.glint, (float) (0.48 * opacity));
			g2.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Double(0, 0), 1f, new java.awt.geom.Point2D.Double(0, 0),
				new float[] {0f, 0.72f}, new Color[] {inner, alpha(env.glint, 0f)}, java.awt.MultipleGradientPaint.CycleMethod.NO_CYCLE,
				java.awt.MultipleGradientPaint.ColorSpaceType.SRGB, at));
			g2.fillRect(0, 0, w, h);
		}

		private int text(Graphics2D g2, String s, Font f, Color c, int x, int y, int width) {
			g2.setFont(f);
			FontMetrics fm = g2.getFontMetrics();
			for (String l : TextWrap.wrap(s, fm, width)) {
				g2.setColor(new Color(0, 0, 0, 200));
				g2.drawString(l, x, y + fm.getAscent() + 2);
				g2.setColor(c);
				g2.drawString(l, x, y + fm.getAscent());
				y += fm.getHeight();
			}
			return y;
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.HEADER; }
				@Override public String getAccessibleName() {
					return model.kind + ", " + model.title + (model.subtitle == null ? "" : ", " + model.subtitle)
						+ (model.state == ActivityModel.State.ACTIVE && portrait == null && model.portraitBoss != null
							? " (image unavailable: " + R02Assets.fallbackLabel(model.title) + ")" : "");
				}
			};
			return accessibleContext;
		}
	}

	static void cover(Graphics2D g, BufferedImage img, int w, int h) {
		double s = Math.max(w / (double) img.getWidth(), h / (double) img.getHeight());
		int dw = (int) Math.ceil(img.getWidth() * s), dh = (int) Math.ceil(img.getHeight() * s);
		g.drawImage(img, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
	}

	// ------------------------------------------------------------------ status line

	/** Frozen {@code .activity-status}: state dot and label, the source tag at the right ("Simulated"; "Live" in PLAY). */
	private final class StatusRow extends JComponent implements HeightForWidth {
		StatusRow() { setName("activity-status"); }

		private Color dot() {
			if (model.planned) return new Color(0xa7a398);
			switch (model.state) {
				case IDLE: return new Color(0xd4b66d);
				case UNAVAILABLE: return new Color(0x9a9b95);
				default: return new Color(0xa9ca7c);
			}
		}

		private int rightWidth() { return getFontMetrics(font(Style.TINY)).stringWidth(model.sourceTag); }

		@Override public int heightForWidth(int width) {
			FontMetrics fm = getFontMetrics(font(Style.ROW));
			return 1 + 3 + TextWrap.wrap(model.status, fm, Math.max(1, width - 16 - rightWidth() - 9)).size() * fm.getHeight();
		}

		@Override public Dimension getPreferredSize() { return new Dimension(211, heightForWidth(211)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			g2.setFont(font(Style.ROW));
			FontMetrics fm = g2.getFontMetrics();
			int y = 1;
			g2.setColor(alpha(dot(), 0.33f));
			g2.fillOval(1, y + (fm.getHeight() - 11) / 2, 11, 11);
			g2.setColor(dot());
			g2.fillOval(3, y + (fm.getHeight() - 7) / 2, 7, 7);
			g2.setColor(env.light);
			for (String l : TextWrap.wrap(model.status, fm, Math.max(1, getWidth() - 16 - rightWidth() - 9))) {
				g2.drawString(l, 14, y + fm.getAscent());
				y += fm.getHeight();
			}
			g2.setFont(font(Style.TINY));
			FontMetrics s = g2.getFontMetrics();
			g2.setColor(env.text);
			g2.drawString(model.sourceTag, getWidth() - 2 - rightWidth(), 1 + (fm.getHeight() + s.getAscent()) / 2 - 1);
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
				@Override public String getAccessibleName() { return model.status + ", " + model.sourceTag.toLowerCase(Locale.ROOT); }
			};
			return accessibleContext;
		}
	}

	// ------------------------------------------------------------------ card

	/** Frozen {@code .of-card} in the activity environment, with its themed {@code .sectionhead}. */
	private final class ThemedCard extends JPanel implements HeightForWidth {
		final StackPanel body = new StackPanel(0);
		private final String heading;

		ThemedCard(String heading) {
			super(new StackLayout(0));
			this.heading = heading;
			setOpaque(false);
			setBorder(new EmptyBorder(1, 1, 1, 1));
			body.setOpaque(false);
			add(new Head());
			add(body);
		}

		@Override public int heightForWidth(int width) { return ((StackLayout) getLayout()).heightForWidth(this, width); }

		@Override public Dimension getPreferredSize() { return new Dimension(211, heightForWidth(211)); }

		@Override protected void paintComponent(Graphics g) {
			if (Lantern.active(this)) {
				Lantern.panel(g, ActivityPanel.this.ui.look(), getWidth(), getHeight(), getComponent(0).getHeight());
				return;
			}
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), h = getHeight();
			g2.clip(new java.awt.geom.RoundRectangle2D.Float(0, 0, w, h, 6, 6));
			g2.setColor(env.ink);
			g2.fillRect(0, 0, w, h);
			AdventureUi.tile(g2, env.surface, w, h, 180);
			g2.setPaint(new GradientPaint(0, 0, alpha(env.face, 0.75f), w, h, alpha(env.ink, 0.94f)));
			g2.fillRect(0, 0, w, h);
			g2.dispose();
		}

		@Override protected void paintBorder(Graphics g) {
			if (Lantern.active(this)) return;
			Graphics2D g2 = AdventureUi.prepare(g);
			g2.setColor(mix(env.edge, new Color(0x1d1c16), 0.7f));
			g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
			g2.dispose();
		}

		private final class Head extends JComponent implements HeightForWidth {
			Head() { setName("activity-card-heading"); }

			@Override public int heightForWidth(int width) {
				FontMetrics fm = getFontMetrics(font(Style.HEAD));
				return Math.max(26, 8 + TextWrap.wrap(heading, fm, Math.max(1, width - 12)).size() * fm.getHeight()) + 1;
			}

			@Override public Dimension getPreferredSize() { return new Dimension(211, heightForWidth(211)); }

			@Override protected void paintComponent(Graphics g) {
				Graphics2D g2 = AdventureUi.prepare(g);
				int w = getWidth(), h = getHeight() - 1;
				boolean lantern = Lantern.active(this);
				if (!lantern) {
					AdventureUi.tile(g2, env.surface, w, h, 160);
					g2.setPaint(new java.awt.LinearGradientPaint(0, 0, w, h * 0.2f, new float[] {0f, 0.5f, 1f},
						new Color[] {alpha(env.face, 0.8f), alpha(env.tint, 0.5f), alpha(env.ink, 0.7f)}));
					g2.fillRect(0, 0, w, h);
					g2.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, 0x15), 0, h, new Color(0, 0, 0, 0x33)));
					g2.fillRect(0, 0, w, h);
					g2.setColor(alpha(env.metal, 0.5f));
					g2.fillRect(0, 0, w, 1);
					g2.setColor(env.edge);
					g2.fillRect(0, h, w, 1);
				}
				g2.setFont(font(Style.HEAD));
				FontMetrics fm = g2.getFontMetrics();
				List<String> lines = TextWrap.wrap(heading, fm, Math.max(1, w - 12));
				int y = (h - lines.size() * fm.getHeight()) / 2 + fm.getAscent();
				for (String l : lines) {
					g2.setColor(new Color(0x10, 0x0a, 0x04, 0xc0));
					g2.drawString(l, 6, y + 1);
					g2.setColor(lantern ? Lantern.GOLD : env.light);
					g2.drawString(l, 6, y);
					y += fm.getHeight();
				}
				g2.dispose();
			}

			@Override public AccessibleContext getAccessibleContext() {
				if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
					@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.HEADER; }
					@Override public String getAccessibleName() { return heading; }
				};
				return accessibleContext;
			}
		}
	}

	/** Frozen {@code .activity-metrics}: two columns, value over label over optional quality; 8/8/6 padding, 9/6 gaps. */
	private final class Metrics extends JPanel implements HeightForWidth {
		Metrics(List<ActivityModel.Metric> metrics) {
			super(null);
			setOpaque(false);
			setName("activity-metrics");
			for (ActivityModel.Metric m : metrics) add(new MetricCell(m));
		}

		private int colWidth(int width) { return Math.max(1, (width - 16 - 6) / 2); }

		@Override public int heightForWidth(int width) {
			int cw = colWidth(width), h = 8 + 6;
			for (int i = 0; i < getComponentCount(); i += 2) {
				int a = ((MetricCell) getComponent(i)).heightForWidth(cw);
				int b = i + 1 < getComponentCount() ? ((MetricCell) getComponent(i + 1)).heightForWidth(cw) : 0;
				h += Math.max(a, b) + (i + 2 < getComponentCount() ? 9 : 0);
			}
			return h;
		}

		@Override public Dimension getPreferredSize() { return new Dimension(209, heightForWidth(209)); }

		@Override public void doLayout() {
			int cw = colWidth(getWidth()), y = 8;
			for (int i = 0; i < getComponentCount(); i += 2) {
				MetricCell a = (MetricCell) getComponent(i);
				MetricCell b = i + 1 < getComponentCount() ? (MetricCell) getComponent(i + 1) : null;
				int h = Math.max(a.heightForWidth(cw), b == null ? 0 : b.heightForWidth(cw));
				a.setBounds(8, y, cw, h);
				if (b != null) b.setBounds(8 + cw + 6, y, cw, h);
				y += h + 9;
			}
		}
	}

	private final class MetricCell extends JComponent implements HeightForWidth {
		private final ActivityModel.Metric m;

		MetricCell(ActivityModel.Metric m) {
			this.m = m;
			setName("metric-" + m.label.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-"));
		}

		private String value() { return ActivityModel.number(m.value); }

		private Font valueFont() { return font(m.value == null ? Style.METRIC_UNAVAILABLE : Style.METRIC); }

		@Override public int heightForWidth(int width) {
			FontMetrics v = getFontMetrics(valueFont()), l = getFontMetrics(font(Style.SMALL)), q = getFontMetrics(font(Style.TINY));
			return TextWrap.wrap(value(), v, width).size() * v.getHeight() + 3 + TextWrap.wrap(m.label, l, width).size() * l.getHeight()
				+ (m.quality == null ? 0 : TextWrap.wrap(m.quality, q, width).size() * q.getHeight());
		}

		@Override public int minimumContentWidth() { return 0; }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int y = 0, w = getWidth();
			y = draw(g2, value(), valueFont(), env.light, y, w) + 3;
			y = draw(g2, m.label, font(Style.SMALL), env.text, y, w);
			if (m.quality != null) draw(g2, m.quality, font(Style.TINY), env.text, y, w);
			g2.dispose();
		}

		private int draw(Graphics2D g2, String s, Font f, Color c, int y, int w) {
			g2.setFont(f);
			g2.setColor(c);
			FontMetrics fm = g2.getFontMetrics();
			for (String l : TextWrap.wrap(s, fm, w)) { g2.drawString(l, 0, y + fm.getAscent()); y += fm.getHeight(); }
			return y;
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
				@Override public String getAccessibleName() { return m.label + ": " + value() + (m.quality == null ? "" : " (" + m.quality + ")"); }
			};
			return accessibleContext;
		}
	}

	/** Frozen {@code .activity-sub} top rule (edge at 38%). */
	private final class Rule extends JPanel implements HeightForWidth {
		Rule(JComponent inner) {
			super(new StackLayout(0));
			setOpaque(false);
			add(inner);
		}

		@Override public int heightForWidth(int width) { return ((StackLayout) getLayout()).heightForWidth(this, width); }

		@Override public Dimension getPreferredSize() { return new Dimension(209, heightForWidth(209)); }

		@Override protected void paintComponent(Graphics g) {
			g.setColor(alpha(env.edge, 0.38f));
			g.fillRect(0, 0, getWidth(), 1);
		}
	}

	/** Frozen {@code .activity-line}: label left (11px), bold value right (12px); "Unavailable" when null. */
	private final class LineRow extends JComponent implements HeightForWidth {
		private final String label, value;
		private final int itemId;

		LineRow(ActivityModel.Line l) { this(l, 0); }

		LineRow(ActivityModel.Line l, int itemId) {
			this.itemId = itemId;
			label = l.label;
			value = l.value == null ? "Unavailable" : l.value;
			setName("line-" + label.toLowerCase(Locale.ROOT).replace(' ', '-'));
		}

		private int valueWidth() { return getFontMetrics(font(Style.VALUE)).stringWidth(value); }

		private int iconWidth() { return itemId > 0 ? 22 : 0; }

		private boolean stackValue(int width) { return (model.course != null || itemId > 0) && width - valueWidth() - iconWidth() < 55; }

		@Override public int heightForWidth(int width) {
			FontMetrics l = getFontMetrics(font(Style.SMALL)), v = getFontMetrics(font(Style.VALUE));
			if (stackValue(width)) return 9 + TextWrap.wrap(label, l, Math.max(1, width - iconWidth())).size() * l.getHeight()
				+ TextWrap.wrap(value, v, width).size() * v.getHeight();
			return 8 + Math.max(itemId > 0 ? 18 : 0, Math.max(TextWrap.wrap(label, l,
				Math.max(1, width - valueWidth() - 7 - iconWidth())).size() * l.getHeight(), v.getHeight()));
		}

		@Override public int minimumContentWidth() { return model.course == null ? valueWidth() + 30 : 55; }

		@Override public Dimension getPreferredSize() { return new Dimension(193, heightForWidth(193)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			g2.setFont(font(Style.SMALL));
			FontMetrics l = g2.getFontMetrics();
			g2.setColor(env.text);
			boolean stacked = stackValue(getWidth());
			int labelWidth = Math.max(1, getWidth() - iconWidth() - (stacked ? 0 : valueWidth() + 7));
			if (itemId > 0) {
				BufferedImage sprite = context.assets().item(itemId);
				if (sprite != null) g2.drawImage(sprite, 0, 4, 18, 18, null);
			}
			int y = 4;
			for (String line : TextWrap.wrap(label, l, labelWidth)) {
				g2.drawString(line, iconWidth(), y + l.getAscent());
				y += l.getHeight();
			}
			g2.setFont(font(Style.VALUE));
			g2.setColor(env.light);
			FontMetrics v = g2.getFontMetrics();
			y = stacked ? y + 1 : 4;
			List<String> values = stacked ? TextWrap.wrap(value, v, getWidth()) : List.of(value);
			for (String line : values) {
				g2.drawString(line, getWidth() - v.stringWidth(line), y + v.getAscent());
				y += v.getHeight();
			}
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
				@Override public String getAccessibleName() { return label + ": " + value; }
			};
			return accessibleContext;
		}
	}

	/** The hero's ambient: the overrides pack's named effect, else the environment's own (Motion.fxFor). */
	private com.feralenterprises.raccoon.ui.r02.env.Environment.Ambient ambient() {
		if (model.ambient != null)
			try { return com.feralenterprises.raccoon.ui.r02.env.Environment.Ambient.valueOf(model.ambient.toUpperCase(Locale.ROOT)); }
			catch (IllegalArgumentException ignored) { }
		return com.feralenterprises.raccoon.ui.r02.env.Motion.fxFor(env.name);
	}

	// ------------------------------------------------------------------ ACT-02 Prison of Ræun

	/** Right now, Laps, Hands-on vs AFK, Reward chest and Lap history: the engine's typed course evidence only. */
	private void raeun(StackPanel main, com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed.Course c) {
		main.add(section("Right now", "activity-raeun-now", RaeunSections.now(c), null));
		main.add(section("Laps", "activity-raeun-laps", RaeunSections.laps(c), null));
		ThemedCard split = section("Hands-on vs AFK", "activity-raeun-split", RaeunSections.split(c), null);
		// No route-qualified split is available. Do not draw a misleading proportion.
		split.body.add(new SplitBar(0, 0), 0);
		main.add(split);
		main.add(section("Reward chest", "activity-raeun-chest", RaeunSections.chest(c), null));
		List<ActivityModel.Line> history = RaeunSections.history(c);
		if (!history.isEmpty()) main.add(section("Lap history", "activity-raeun-history", history, RaeunSections.historyNote(c)));
	}

	// ------------------------------------------------------------------ OBJ-001 persistent objectives

	/** The completed-objective gold (approved design language); also the meter fill once verified. */
	static final Color OBJECTIVE_GOLD = new Color(0xe8c46a);

	/** The active activity's goals and its contextual creation shortcut. */
	private void objectives(StackPanel main) {
		if (model.state == ActivityModel.State.UNAVAILABLE || model.activityId == null || model.activityId.isEmpty()) return;
		List<ObjectiveProgress> entries = new java.util.ArrayList<>(context.objectives().relevantTo(model.activityId));
		entries.sort(java.util.Comparator.comparing(p -> p.objective.goal == null));
		boolean canCreate = context.snapshot().scope().live() && PersonalGoalDialog.supports(context, model.activityId)
			&& context.objectives().board().availability == Objectives.Availability.READY;
		if (entries.isEmpty() && !canCreate) return;
		ThemedCard card = new ThemedCard("Objectives");
		card.setName("activity-objectives");
		StackPanel sub = new StackPanel(0);
		sub.setOpaque(false);
		sub.setBorder(new EmptyBorder(2, 8, 7, 8));
		int shown = 0;
		for (ObjectiveProgress p : entries) {
			if (shown++ == 3) {
				goalAction(sub, "More objectives in Feral Files ›", "activity-goals-more",
					() -> context.navigate(RouteId.FILES, RouteRequest.Param.OBJECTIVE, p.objective.id));
				break;
			}
			sub.add(new ObjectiveHead(p));
			for (ActivityModel.Line line : ObjectiveSections.lines(p)) sub.add(new LineRow(line));
			goalAction(sub, "View in Feral Files ›", "activity-goal-link-" + p.objective.id,
				() -> context.navigate(RouteId.FILES, RouteRequest.Param.OBJECTIVE, p.objective.id));
		}
		if (canCreate) {
			String activity = model.activityId;
			goalAction(sub, "Create personal goal ›", "activity-goal-new",
				() -> PersonalGoalDialog.create(this, context, activity));
		}
		if (entries.stream().anyMatch(p -> p.objective.goal == null)) {
			Label note = new Label(ui, ObjectiveSections.note(entries), Style.SMALL, env.text);
			note.setName("activity-objectives-note");
			note.setBorder(new EmptyBorder(5, 0, 0, 0));
			sub.add(note);
		}
		card.body.add(sub);
		main.add(card);
	}

	private void goalAction(StackPanel panel, String label, String name, Runnable callback) {
		TextAction action = new TextAction(ui, label, env.light);
		action.setName(name);
		action.addActionListener(event -> callback.run());
		panel.add(action);
	}

	/** Title and progress on one line, then a thin meter: gold once completion is verified. */
	private final class ObjectiveHead extends JComponent implements HeightForWidth {
		private final String title, value;
		private final double fraction;
		private final boolean gold, paused;

		ObjectiveHead(ObjectiveProgress p) {
			title = p.objective.title;
			value = ObjectiveText.summary(p);
			fraction = ObjectiveText.fraction(p);
			gold = ObjectiveText.gold(p);
			paused = p.objective.state == Objective.State.PAUSED;
			setName("activity-objective-" + p.objective.templateId);
		}

		private String shownValue() { return paused ? "Paused · " + value : value; }

		@Override public int heightForWidth(int width) {
			FontMetrics t = getFontMetrics(font(Style.VALUE)), v = getFontMetrics(font(Style.SMALL));
			return 7 + TextWrap.wrap(title, t, width).size() * t.getHeight() + TextWrap.wrap(shownValue(), v, width).size() * v.getHeight() + 9;
		}

		@Override public Dimension getPreferredSize() { return new Dimension(193, heightForWidth(193)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), y = 6;
			g2.setFont(font(Style.VALUE));
			FontMetrics t = g2.getFontMetrics();
			g2.setColor(gold ? OBJECTIVE_GOLD : env.light);
			for (String line : TextWrap.wrap(title, t, w)) { g2.drawString(line, 0, y + t.getAscent()); y += t.getHeight(); }
			g2.setFont(font(Style.SMALL));
			FontMetrics v = g2.getFontMetrics();
			g2.setColor(env.text);
			for (String line : TextWrap.wrap(shownValue(), v, w)) { g2.drawString(line, 0, y + v.getAscent()); y += v.getHeight(); }
			y += 3;
			g2.setColor(alpha(env.ink, 0.9f));
			g2.fillRoundRect(0, y, w, 5, 4, 4);
			if (fraction > 0) {
				Color fill = gold ? OBJECTIVE_GOLD : paused ? mix(env.glint, env.ink, 0.45f) : env.glint;
				g2.setColor(fill);
				g2.fillRoundRect(0, y, Math.max(3, (int) Math.round(w * fraction)), 5, 4, 4);
			}
			g2.setColor(mix(env.edge, new Color(0x1d1c16), 0.7f));
			g2.drawRoundRect(0, y, w - 1, 4, 4, 4);
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.PROGRESS_BAR; }
				@Override public String getAccessibleName() { return title + ": " + shownValue() + (gold ? ", complete" : ""); }
			};
			return accessibleContext;
		}
	}

	private ThemedCard section(String heading, String name, List<ActivityModel.Line> lines, String note) {
		ThemedCard card = new ThemedCard(heading);
		card.setName(name);
		StackPanel sub = new StackPanel(0);
		sub.setOpaque(false);
		sub.setBorder(new EmptyBorder(4, 8, 7, 8));
		for (ActivityModel.Line l : lines) sub.add(new LineRow(l));
		if (note != null) {
			Label n = new Label(ui, note, Style.SMALL, env.text);
			n.setName(name + "-note");
			n.setBorder(new EmptyBorder(5, 0, 0, 0));
			sub.add(n);
		}
		card.body.add(sub);
		return card;
	}

	/** The supplied visual direction's hands-on amber; hands-free uses the environment's glint so the two always contrast. */
	static final Color HANDS_ON = new Color(0xe6b45a);

	/** Hands-on (amber) and estimated hands-free (glint) as one bar of confirmed course time; empty and labelled when unknown. */
	private final class SplitBar extends JComponent implements HeightForWidth {
		private final long on, free;

		SplitBar(long on, long free) {
			this.on = on;
			this.free = free;
			setName("activity-raeun-splitbar");
			setBorder(new EmptyBorder(8, 8, 0, 8));
		}

		@Override public int heightForWidth(int width) { return 8 + 12; }

		@Override public Dimension getPreferredSize() { return new Dimension(211, 20); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int x = 8, y = 8, w = Math.max(1, getWidth() - 16), h = 10;
			g2.setColor(alpha(env.ink, 0.9f));
			g2.fillRoundRect(x, y, w, h, 4, 4);
			long total = on + free;
			if (total > 0) {
				int wOn = (int) Math.round(w * on / (double) total);
				g2.setPaint(new GradientPaint(0, y, HANDS_ON, 0, y + h, mix(HANDS_ON, env.ink, 0.6f)));
				g2.fillRect(x, y, wOn, h);
				g2.setPaint(new GradientPaint(0, y, env.glint, 0, y + h, mix(env.glint, env.ink, 0.6f)));
				g2.fillRect(x + wOn, y, w - wOn, h);
				g2.setColor(new Color(255, 255, 255, 0x30));
				g2.fillRect(x, y, w, h / 2);
			}
			g2.setColor(mix(env.edge, new Color(0x1d1c16), 0.7f));
			g2.drawRoundRect(x, y, w - 1, h - 1, 4, 4);
			g2.dispose();
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.PROGRESS_BAR; }
				@Override public String getAccessibleName() {
					long t = on + free;
					return t <= 0 ? "Hands-on versus hands-free: unavailable"
						: "Hands-on " + RaeunSections.percent(on, t) + " percent, hands-free estimated " + RaeunSections.percent(free, t) + " percent";
				}
			};
			return accessibleContext;
		}
	}

	// ------------------------------------------------------------------ footer

	/** Frozen {@code .of-footer} for Activity: 65px, prop-a left, prop-b right, tinted glow, "Session simulator" tag. */
	private final class Footer extends JComponent implements HeightForWidth {
		Footer() { setName("activity-footer"); }

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.LABEL; }
				@Override public String getAccessibleName() { return model.footer; }
			};
			return accessibleContext;
		}

		@Override public int heightForWidth(int width) { return 65; }

		@Override public Dimension getPreferredSize() { return new Dimension(225, 65); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = AdventureUi.prepare(g);
			int w = getWidth(), h = getHeight();
			g2.setPaint(new RadialGradientPaint(new Point2D.Float(w / 2f, h / 2f), Math.max(1, w * 0.6f), new float[] {0f, 1f},
				new Color[] {alpha(env.tint, 0.45f), alpha(env.tint, 0f)}));
			g2.fillRect(0, 0, w, h);
			bottom(g2, env.propA, 0, 60, h, false);
			bottom(g2, env.propB, w - 70, 70, h, true);
			g2.setFont(font(Style.TINY));
			FontMetrics fm = g2.getFontMetrics();
			int tw = fm.stringWidth(model.footer), x = (w - tw) / 2, y = h - 7 - fm.getHeight();
			g2.setColor(alpha(env.ink, 0.8f));
			g2.fillRoundRect(x - 6, y - 3, tw + 12, fm.getHeight() + 6, 6, 6);
			g2.setColor(env.text);
			g2.drawString(model.footer, x, y + fm.getAscent());
			g2.dispose();
		}

		private void bottom(Graphics2D g2, BufferedImage img, int x, int width, int h, boolean right) {
			if (img == null || img.getWidth() <= 1) return;
			int ih = Math.round(width * img.getHeight() / (float) img.getWidth());
			g2.drawImage(img, x, h - ih, width, ih, null);
		}
	}
}
