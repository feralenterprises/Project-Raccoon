package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JButton;
import javax.swing.DefaultListCellRenderer;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

/** Research-only Current Activity. All session values belong to the same synthetic fixture. */
public final class ZulrahStudy extends JPanel implements HeightForWidth, Disposable {
	public static final String ENABLE = "raccoon.livingGielinor";
	private static final int GOAL_KILLS = 50;
	private static final int TOTAL_KILLS = 36;
	private static final Color CREAM = new Color(0xe9d9ad);

	@FunctionalInterface
	public interface Assets {
		void request(BooleanSupplier alive, Consumer<Supplier<BufferedImage>> actor, BiConsumer<Integer, BufferedImage> sprite);

		default void requestScenery(BooleanSupplier alive, Consumer<Supplier<BufferedImage>> scenery) { }
	}

	private final AmbientClock clock;
	private final Assets assets;
	private final Stage stage;
	private final JLabel status = new JLabel("Demo data • loading cache art");
	private final StackPanel content = new StackPanel(0);
	private final JComboBox<StudyTreatment> choices = new JComboBox<>(StudyTreatment.values());
	private final JToggleButton motion = new JToggleButton("Motion on", true);
	private final Map<StudyTreatment, Layers> layers = new EnumMap<>(StudyTreatment.class);
	private StudyTreatment treatment = StudyTreatment.LIVING;
	private volatile boolean disposed;
	private boolean requested;
	private BufferedImage actor, water, pillar, health;
	private SwingWorker<BufferedImage, Void> portraitJob, sceneryJob;
	private SwingWorker<Map<StudyTreatment, Layers>, Void> sceneJob;

	public ZulrahStudy(Assets assets, AmbientClock clock) { this(assets, clock, ignored -> { }, ignored -> { }); }

	ZulrahStudy(Assets assets, AmbientClock clock, LongConsumer paints, LongConsumer ticks) {
		super(new StackLayout(5));
		this.clock = clock;
		this.assets = assets;
		setName("zulrah-rendering-study");
		setBorder(BorderFactory.createEmptyBorder(4, 5, 6, 5));
		content.setOpaque(false);
		stage = new Stage(paints, ticks);
		add(stage);
		add(content);
		JPanel controls = new JPanel(new BorderLayout(4, 0));
		controls.setOpaque(false);
		choices.getAccessibleContext().setAccessibleName("Visual treatment");
		choices.setFont(new Font(Font.SERIF, Font.BOLD, 12));
		choices.setBackground(new Color(0x302b21));
		choices.setForeground(CREAM);
		choices.setBorder(BorderFactory.createLineBorder(new Color(0x8f744f)));
		choices.setUI(new BasicComboBoxUI() {
			@Override public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean focused) {
				g.setColor(new Color(focused ? 0x51432e : 0x302b21));
				g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
			}
			@Override public void paintCurrentValue(Graphics source, Rectangle bounds, boolean focused) {
				Graphics g = source.create();
				g.clipRect(bounds.x, bounds.y, bounds.width, bounds.height);
				g.setFont(choices.getFont());
				g.setColor(CREAM);
				int baseline = bounds.y + (bounds.height - g.getFontMetrics().getHeight()) / 2 + g.getFontMetrics().getAscent();
				g.drawString(shortName((StudyTreatment) choices.getSelectedItem()), bounds.x + 4, baseline);
				g.dispose();
			}
			@Override protected JButton createArrowButton() {
				JButton arrow = new JButton("▾");
				arrow.setBackground(new Color(0x4d402d));
				arrow.setForeground(CREAM);
				arrow.setBorder(BorderFactory.createEmptyBorder(0, 5, 0, 5));
				return arrow;
			}
		});
		choices.setRenderer(new DefaultListCellRenderer() {
			@Override public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list, Object value,
					int index, boolean selected, boolean focused) {
				super.getListCellRendererComponent(list, value, index, selected, focused);
				setBackground(new Color(selected ? 0x51432e : 0x302b21));
				setForeground(CREAM);
				setBorder(BorderFactory.createEmptyBorder(2, 5, 2, 3));
				return this;
			}
		});
		choices.addActionListener(e -> select((StudyTreatment) choices.getSelectedItem()));
		controls.add(choices, BorderLayout.CENTER);
		motion.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
		motion.setBackground(new Color(0x382e21));
		motion.setForeground(CREAM);
		motion.setRolloverEnabled(false);
		motion.setContentAreaFilled(false);
		motion.setOpaque(true);
		motion.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0x927650)),
			BorderFactory.createEmptyBorder(3, 7, 3, 7)));
		motion.setToolTipText("Toggle scenery motion");
		motion.addActionListener(e -> applyMotion());
		controls.add(motion, BorderLayout.EAST);
		add(controls);
		status.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
		status.setForeground(CREAM);
		add(status);
		select(treatment);
		addHierarchyListener(e -> {
			if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing() && !requested && !disposed) load();
		});
	}

	void choose(StudyTreatment selected) { choices.setSelectedItem(selected); }

	private void select(StudyTreatment selected) {
		treatment = selected;
		setBackground(selected.background);
		stage.invalidateFrame();
		rebuildLedger();
		revalidate();
		repaint();
	}

	void setMotion(boolean enabled) { motion.setSelected(enabled); applyMotion(); }
	boolean ready() { return actor != null && layers.size() == StudyTreatment.values().length; }

	private static String shortName(StudyTreatment treatment) {
		if (treatment == StudyTreatment.CHRONICLE) return "Field Chronicle";
		if (treatment == StudyTreatment.AUTHENTIC) return "Old School";
		return treatment.toString();
	}

	private void applyMotion() {
		motion.setText(motion.isSelected() ? "Motion on" : "Motion off");
		stage.syncClock();
		stage.invalidateFrame();
	}

	private void rebuildLedger() {
		content.removeAll();
		if (treatment == StudyTreatment.CHRONICLE) {
			content.add(chronicleLedger());
		} else if (treatment == StudyTreatment.AUTHENTIC) {
			content.add(authenticLedger());
		} else {
			content.add(swampLedger());
		}
		content.revalidate();
		content.repaint();
	}

	private JComponent swampLedger() {
		Slab slab = new Slab(6);
		slab.add(heading("THE HUNT", "Zul-Andra"));
		JPanel record = new JPanel(new GridLayout(1, 3, 3, 0));
		record.setOpaque(false);
		record.add(metric("12", "Kills"));
		record.add(metric("1:46", "Best kill"));
		record.add(metric("28:14", "Elapsed"));
		slab.add(record);
		slab.add(goal());
		return slab;
	}

	private JComponent chronicleLedger() {
		Slab leaf = new Slab(4);
		leaf.add(heading("Field record", "Zul-Andra"));
		leaf.add(row("Kills this trip", "12", true));
		leaf.add(row("Fastest kill", "1:46", false));
		leaf.add(row("Time in encounter", "28:14", false));
		leaf.add(goal());
		return leaf;
	}

	private JComponent authenticLedger() {
		Slab panel = new Slab(4);
		panel.add(heading("This session", "Bossing"));
		panel.add(row("Kills", "12", true));
		panel.add(row("Best kill", "1:46", false));
		panel.add(row("Elapsed", "28:14", false));
		panel.add(goal());
		return panel;
	}

	private JComponent metric(String value, String caption) {
		StackPanel p = new StackPanel(1);
		p.setOpaque(false);
		p.add(label(value, 20, treatment.text, true));
		p.add(label(caption, 11, treatment.muted, false));
		return p;
	}

	private JComponent heading(String left, String right) {
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.add(label(left, 13, treatment.gold, true), BorderLayout.WEST);
		p.add(label(right, 10, treatment.muted, false), BorderLayout.EAST);
		return p;
	}

	private JComponent row(String name, String value, boolean heart) {
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		JLabel left = label(name, 12, treatment.text, false);
		if (heart && health != null) left.setIcon(new javax.swing.ImageIcon(health.getScaledInstance(13, 12, java.awt.Image.SCALE_REPLICATE)));
		p.add(left, BorderLayout.WEST);
		p.add(label(value, 12, treatment.text, true), BorderLayout.EAST);
		return p;
	}

	private JComponent goal() {
		StackPanel p = new StackPanel(3);
		p.setOpaque(false);
		p.add(row("Target  " + GOAL_KILLS + " Zulrah kills", TOTAL_KILLS + " / " + GOAL_KILLS, false));
		JComponent meter = new JComponent() {
			@Override protected void paintComponent(Graphics source) {
				Graphics2D g = (Graphics2D) source.create();
				int w = getWidth(), h = getHeight();
				g.setColor(new Color(0x26291f));
				g.fillRect(0, 0, w, h);
				g.setColor(new Color(0x8c7951));
				g.drawRect(0, 0, w - 1, h - 1);
				g.setPaint(new GradientPaint(0, 1, new Color(0xafbf6e), 0, h, new Color(0x577044)));
				g.fillRect(1, 1, (w - 2) * TOTAL_KILLS / GOAL_KILLS, h - 2);
				g.dispose();
			}
		};
		meter.setPreferredSize(new Dimension(1, 8));
		p.add(meter);
		return p;
	}

	private final class Slab extends StackPanel {
		Slab(int spacing) {
			super(spacing);
			setOpaque(false);
			setBorder(BorderFactory.createEmptyBorder(11, 12, 10, 12));
		}

		@Override protected void paintComponent(Graphics source) {
			Graphics2D g = (Graphics2D) source.create();
			if (treatment == StudyTreatment.CHRONICLE) StudyMaterials.leather(g, getWidth(), getHeight());
			StudyMaterials.surface(g, treatment, 4, 4, getWidth() - 8, getHeight() - 8);
			StudyMaterials.frame(g, treatment, 0, 0, getWidth(), getHeight());
			g.dispose();
		}
	}

	private static JLabel label(String text, int size, Color ink, boolean emphasis) {
		JLabel label = new JLabel(text);
		label.setForeground(ink);
		label.setFont(new Font(emphasis ? Font.SERIF : Font.SANS_SERIF, emphasis ? Font.BOLD : Font.PLAIN, size));
		return label;
	}

	private void load() {
		requested = true;
		bakeScenes();
		assets.request(() -> !disposed, job -> SwingUtilities.invokeLater(() -> {
			if (disposed) return;
			portraitJob = raster(job, image -> {
				actor = image;
				updateStatus();
				stage.invalidateFrame();
			});
		}), (id, image) -> SwingUtilities.invokeLater(() -> {
			if (disposed || image == null) return;
			if (id == CachePortrait.HITPOINTS) { health = image; rebuildLedger(); }
			if (id == CachePortrait.WATER) { water = image; bakeScenes(); }
		}));
		assets.requestScenery(() -> !disposed, job -> SwingUtilities.invokeLater(() -> {
			if (!disposed) sceneryJob = raster(job, image -> { pillar = image; bakeScenes(); updateStatus(); });
		}));
	}

	private void updateStatus() {
		status.setText(actor == null ? "Demo data • model unavailable" : "Demo data • OSRS art © Jagex");
	}

	private SwingWorker<BufferedImage, Void> raster(Supplier<BufferedImage> job, Consumer<BufferedImage> install) {
		SwingWorker<BufferedImage, Void> worker = new SwingWorker<BufferedImage, Void>() {
			@Override protected BufferedImage doInBackground() { return job == null ? null : job.get(); }
			@Override protected void done() {
				if (disposed || isCancelled()) return;
				try { install.accept(get()); }
				catch (InterruptedException e) { Thread.currentThread().interrupt(); }
				catch (ExecutionException e) { install.accept(null); }
			}
		};
		worker.execute();
		return worker;
	}

	private void bakeScenes() {
		if (sceneJob != null) sceneJob.cancel(true);
		BufferedImage waterImage = water, ruin = pillar;
		sceneJob = new SwingWorker<Map<StudyTreatment, Layers>, Void>() {
			@Override protected Map<StudyTreatment, Layers> doInBackground() {
				Map<StudyTreatment, Layers> baked = new EnumMap<>(StudyTreatment.class);
				for (StudyTreatment style : StudyTreatment.values()) {
					if (isCancelled()) break;
					baked.put(style, new Layers(ZulAndraScene.backdrop(style, waterImage, ruin), ZulAndraScene.foreground(style), overlay(style)));
				}
				return baked;
			}
			@Override protected void done() {
				if (disposed || isCancelled()) return;
				try { layers.putAll(get()); stage.invalidateFrame(); }
				catch (InterruptedException e) { Thread.currentThread().interrupt(); }
				catch (ExecutionException e) { status.setText("Demo data • scenery unavailable"); }
			}
		};
		sceneJob.execute();
	}

	@Override public int heightForWidth(int width) { return ((StackLayout) getLayout()).heightForWidth(this, width); }

	@Override public void dispose() {
		disposed = true;
		stage.syncClock();
		if (portraitJob != null) portraitJob.cancel(true);
		if (sceneryJob != null) sceneryJob.cancel(true);
		if (sceneJob != null) sceneJob.cancel(true);
	}

	private static final class Layers {
		final BufferedImage background, foreground, overlay;
		Layers(BufferedImage background, BufferedImage foreground, BufferedImage overlay) {
			this.background = background;
			this.foreground = foreground;
			this.overlay = overlay;
		}
	}

	private final class Stage extends JPanel implements HeightForWidth, AmbientClock.Animated {
		private final LongConsumer paints, ticks;
		private final BufferedImage frame = new BufferedImage(ZulAndraScene.WIDTH, 254, BufferedImage.TYPE_INT_RGB);
		private double time;
		private long lastTick;
		private boolean dirty = true, registered;

		Stage(LongConsumer paints, LongConsumer ticks) {
			this.paints = paints;
			this.ticks = ticks;
			setOpaque(true);
			setName("zulrah-stage");
			getAccessibleContext().setAccessibleName("Zulrah at Zul-Andra. Synthetic trip figures and objective.");
			addHierarchyListener(e -> {
				if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) syncClock();
			});
		}

		void invalidateFrame() { dirty = true; repaint(); }
		void syncClock() {
			boolean shouldRegister = isShowing() && motion.isSelected() && !disposed;
			if (shouldRegister == registered) return;
			registered = shouldRegister;
			lastTick = 0;
			if (registered) clock.register(this); else clock.unregister(this);
		}

		@Override public JComponent component() { return this; }
		@Override public Rectangle animatedBounds() { return new Rectangle(0, 0, getWidth(), getHeight()); }
		@Override public boolean repaintOnTick(long now) {
			if (lastTick != 0 && now - lastTick < 58_000_000L) return false;
			if (lastTick != 0) time += Math.min(.12, (now - lastTick) / 1e9);
			lastTick = now;
			ticks.accept(now);
			dirty = true;
			return true;
		}

		@Override public int heightForWidth(int w) { return treatment.sceneHeight; }
		@Override public Dimension getPreferredSize() { return new Dimension(ZulAndraScene.WIDTH, treatment.sceneHeight); }

		@Override protected void paintComponent(Graphics source) {
			long start = System.nanoTime();
			if (dirty) { compose(); dirty = false; }
			Graphics2D g = (Graphics2D) source.create();
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			g.drawImage(frame, 0, 0, getWidth(), getHeight(), 0, 0, ZulAndraScene.WIDTH, treatment.sceneHeight, null);
			g.dispose();
			paints.accept(System.nanoTime() - start);
		}

		private void compose() {
			int width = ZulAndraScene.WIDTH, height = treatment.sceneHeight;
			Graphics2D g = frame.createGraphics();
			g.setClip(0, 0, width, height);
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, treatment == StudyTreatment.AUTHENTIC
				? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setColor(treatment.background);
			g.fillRect(0, 0, width, height);
			Layers art = layers.get(treatment);
			if (art != null) {
				g.drawImage(art.background, 0, 0, null);
				drawActor(g);
				ZulAndraScene.motion(g, treatment, time);
				g.drawImage(art.foreground, 0, 0, null);
				if (treatment == StudyTreatment.LIVING) {
					float brightness = (float) (.67 + .16 * Math.sin(time * 5));
					g.setComposite(AlphaComposite.SrcOver.derive(brightness));
					g.drawImage(ZulAndraScene.lantern(), 2, height - 87, null);
					g.setComposite(AlphaComposite.SrcOver);
					g.setColor(new Color(0xffd98e));
					g.fillRect(23, height - 67, 3, 5);
				}
				g.drawImage(art.overlay, 0, 0, null);
			}
			g.dispose();
		}

		private void drawActor(Graphics2D g) {
			if (actor == null) return;
			boolean chronicle = treatment == StudyTreatment.CHRONICLE;
			boolean old = treatment == StudyTreatment.AUTHENTIC;
			int waterline = chronicle ? 132 : old ? 138 : 209;
			int bob = chronicle ? 0 : (int) Math.round(2 * Math.sin(time * 1.4));
			int h = chronicle ? 111 : old ? 111 : 160;
			int w = actor.getWidth() * h / actor.getHeight();
			int cx = chronicle ? 154 : old ? 134 : 137;
			int left = cx - w / 2, y = waterline - h + h / 12 + bob;
			Graphics2D clipped = (Graphics2D) g.create();
			clipped.clipRect(7, 5, ZulAndraScene.WIDTH - 14, waterline - 5);
			clipped.drawImage(actor, left, y, w, h, null);
			clipped.dispose();
			g.setColor(new Color(33, 54, 43, 140));
			g.fillOval(cx - 22, waterline - 2, 45, 5);
			g.setComposite(AlphaComposite.SrcOver.derive(.18f));
			g.setColor(new Color(0xc6d4a0));
			g.drawArc(cx - 37, waterline - 5, 74, 15, 180, 175);
			g.setComposite(AlphaComposite.SrcOver);
		}

	}

	private static BufferedImage overlay(StudyTreatment treatment) {
		int w = ZulAndraScene.WIDTH, h = treatment.sceneHeight;
		BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		drawSceneCopy(g, treatment, w, h);
		StudyMaterials.frame(g, treatment, 0, 0, w, h);
		g.dispose();
		return image;
	}

	private static void drawSceneCopy(Graphics2D g, StudyTreatment treatment, int w, int h) {
		boolean chronicle = treatment == StudyTreatment.CHRONICLE;
		if (!chronicle) {
			g.setPaint(new GradientPaint(0, 9, new Color(12, 16, 14, 220), 0, 72, new Color(12, 16, 14, 0)));
			g.fillRect(5, 5, w - 10, 70);
		}
		g.setColor(chronicle ? new Color(0x71522e) : CREAM);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 9));
		g.drawString(chronicle ? "FIELD CHRONICLE" : "ZUL-ANDRA", 13, 23);
		g.setFont(new Font(Font.SERIF, Font.BOLD, chronicle ? 27 : treatment == StudyTreatment.LIVING ? 32 : 23));
		g.setColor(chronicle ? new Color(0x39281a) : CREAM);
		g.drawString("Zulrah", 12, chronicle ? 54 : 52);
		g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
		if (chronicle) {
			g.drawString("Serpentine form", 13, 73);
			g.drawString("Zul-Andra", 13, 90);
			g.setColor(new Color(0x855d38));
			g.drawLine(13, 103, 69, 103);
			return;
		}
		g.setColor(new Color(18, 22, 16, 210));
		g.fillRect(8, h - 28, w - 16, 19);
		g.setColor(CREAM);
		g.drawString(treatment == StudyTreatment.AUTHENTIC ? "Serpentine form" : "SERPENTINE FORM", 15, h - 15);
	}
}
