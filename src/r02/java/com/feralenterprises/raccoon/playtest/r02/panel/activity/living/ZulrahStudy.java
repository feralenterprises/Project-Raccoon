package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.lifecycle.Disposable;
import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import java.util.concurrent.ExecutionException;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;

/** Read-only research fixture. Statistics and objective are deliberately synthetic. */
public final class ZulrahStudy extends JPanel implements HeightForWidth, Disposable {
	public static final String ENABLE = "raccoon.livingGielinor";
	private static final Color INK = new Color(0x111b1b);
	private static final Color GOLD = new Color(0xe8cc97);
	private static final Color PAPER = new Color(0xeeebd6);
	private static final Color MUTED = new Color(0xbdc8b7);
	private static final Color MOSS = new Color(0xa8c7a0);

	/** Cache adapters publish either a detached raster job or a read-only sprite. */
	@FunctionalInterface
	public interface Assets {
		void request(BooleanSupplier alive, Consumer<Supplier<BufferedImage>> actor, BiConsumer<Integer, BufferedImage> sprite);
	}

	private final Stage stage;
	private final JLabel source = label("Loading OSRS cache artwork…", 10, MUTED, false);
	private final JLabel kills;
	private final Assets assets;
	private final BooleanSupplier reducedMotion;
	private volatile boolean disposed;
	private boolean requested;
	private SwingWorker<Layers, Void> backdropJob;
	private SwingWorker<BufferedImage, Void> portraitJob;

	public ZulrahStudy(Assets assets, BooleanSupplier reducedMotion) {
		this(assets, reducedMotion, ignored -> { }, ignored -> { });
	}

	ZulrahStudy(Assets assets, BooleanSupplier reducedMotion, LongConsumer paint, LongConsumer timer) {
		super(new StackLayout(7));
		this.assets = assets;
		this.reducedMotion = reducedMotion;
		setName("zulrah-rendering-study");
		setBorder(BorderFactory.createEmptyBorder(5, 6, 10, 6));
		setBackground(INK);
		stage = new Stage(paint, timer);
		add(stage);

		Plate session = new Plate("TRIP RECORD");
		JPanel record = new JPanel(new GridLayout(1, 3, 6, 0));
		record.setOpaque(false);
		kills = label("12", 20, PAPER, true);
		record.add(metric(kills, "Kills"));
		record.add(metric(label("1:46", 20, PAPER, true), "Best kill"));
		record.add(metric(label("28:14", 20, PAPER, true), "Elapsed"));
		session.add(record);
		add(session);

		Plate goal = new Plate("PERSONAL OBJECTIVE");
		goal.add(label("Reach 50 Zulrah kills", 14, PAPER, true));
		JComponent meter = new JComponent() {
			@Override protected void paintComponent(Graphics g) {
				int width = getWidth(), height = getHeight();
				g.setColor(new Color(0x0d1515));
				g.fillRect(0, 0, width, height);
				g.setColor(new Color(0x506957));
				g.drawRect(0, 0, width - 1, height - 1);
				g.setColor(new Color(0x88a66f));
				g.fillRect(1, 1, Math.max(0, (width - 2) * 36 / 50), height - 2);
			}
		};
		meter.setPreferredSize(new Dimension(1, 7));
		goal.add(meter);
		goal.add(label("36 of 50 kills", 12, MOSS, false));
		add(goal);

		StackPanel attribution = new StackPanel(2);
		attribution.setOpaque(false);
		attribution.setBorder(BorderFactory.createEmptyBorder(0, 3, 0, 3));
		attribution.add(source);
		attribution.add(label("RuneScape assets © Jagex", 10, MUTED, false));
		add(attribution);

		addHierarchyListener(e -> {
			if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing() && !requested && !disposed)
				load();
		});
	}

	private void load() {
		requested = true;
		backdropJob = new SwingWorker<Layers, Void>() {
			@Override protected Layers doInBackground() { return new Layers(); }
			@Override protected void done() {
				if (disposed || isCancelled()) return;
				try { stage.layers = get(); stage.repaint(); }
				catch (InterruptedException e) { Thread.currentThread().interrupt(); }
				catch (ExecutionException e) { source.setText("Scenery unavailable"); }
			}
		};
		backdropJob.execute();
		assets.request(() -> !disposed, job -> SwingUtilities.invokeLater(() -> {
			if (disposed) return;
			portraitJob = new SwingWorker<BufferedImage, Void>() {
				@Override protected BufferedImage doInBackground() { return job == null ? null : job.get(); }
				@Override protected void done() {
					if (disposed || isCancelled()) return;
					try { stage.actor = get(); }
					catch (InterruptedException e) { Thread.currentThread().interrupt(); }
					catch (ExecutionException e) { stage.actor = null; }
					source.setText(stage.actor == null ? "Zulrah mesh unavailable" : "OSRS cache model · procedural swamp");
					stage.repaint();
				}
			};
			portraitJob.execute();
		}), (id, image) -> SwingUtilities.invokeLater(() -> {
			if (disposed || image == null) return;
			if (id == CachePortrait.HITPOINTS) kills.setIcon(new ImageIcon(image));
			if (id == CachePortrait.WATER) { stage.water = image; stage.lastPaintedTime = -1; stage.repaint(); }
		}));
	}

	@Override public int heightForWidth(int width) { return ((StackLayout) getLayout()).heightForWidth(this, width); }

	@Override public void dispose() {
		disposed = true;
		stage.timer.stop();
		if (backdropJob != null) backdropJob.cancel(true);
		if (portraitJob != null) portraitJob.cancel(true);
	}

	private static JLabel label(String value, int size, Color color, boolean emphasis) {
		JLabel label = new JLabel(value);
		label.setForeground(color);
		label.setFont(new Font(emphasis ? Font.SERIF : Font.SANS_SERIF, emphasis ? Font.BOLD : Font.PLAIN, size));
		return label;
	}

	private static JPanel metric(JLabel value, String caption) {
		JPanel metric = new JPanel(new BorderLayout());
		metric.setOpaque(false);
		metric.add(value, BorderLayout.CENTER);
		metric.add(label(caption, 11, MUTED, false), BorderLayout.SOUTH);
		return metric;
	}

	private static void corners(Graphics g, int width, int height) {
		g.setColor(new Color(0x887752));
		g.drawRect(0, 0, width - 1, height - 1);
		g.setColor(GOLD);
		for (int x : new int[] {1, width - 2}) {
			for (int y : new int[] {1, height - 2}) {
				g.drawLine(x, y, x + (x == 1 ? 9 : -9), y);
				g.drawLine(x, y, x, y + (y == 1 ? 7 : -7));
			}
		}
	}

	private static final class Plate extends StackPanel {
		Plate(String title) {
			super(5);
			setOpaque(false);
			setBorder(BorderFactory.createEmptyBorder(8, 10, 9, 10));
			add(label(title, 10, GOLD, false));
		}

		@Override protected void paintComponent(Graphics graphics) {
			Graphics2D g = (Graphics2D) graphics.create();
			g.setPaint(new GradientPaint(0, 0, new Color(0x2e382e), 0, getHeight(), new Color(0x1e2925)));
			g.fillRect(0, 0, getWidth(), getHeight());
			corners(g, getWidth(), getHeight());
			g.dispose();
		}
	}

	private static final class Layers {
		final BufferedImage back = SwampScene.background();
		final BufferedImage front = SwampScene.foreground();
		final BufferedImage fog = SwampScene.fog();
		final BufferedImage lantern = SwampScene.lantern();
	}

	private final class Stage extends JPanel implements HeightForWidth {
		private final Timer timer;
		private final LongConsumer paintObserver;
		private final BufferedImage frame = new BufferedImage(SwampScene.WIDTH, SwampScene.HEIGHT, BufferedImage.TYPE_INT_RGB);
		private BufferedImage actor, water;
		private Layers layers;
		private long visibleSince, elapsed;
		private double lastPaintedTime = -1;

		Stage(LongConsumer paintObserver, LongConsumer tickObserver) {
			super(new BorderLayout());
			this.paintObserver = paintObserver;
			setName("zulrah-stage");
			setBorder(BorderFactory.createEmptyBorder(9, 11, 10, 11));
			setBackground(INK);
			getAccessibleContext().setAccessibleDescription("Zulrah emerges from a moonlit swamp");
			StackPanel title = new StackPanel(0);
			title.setOpaque(false);
			title.add(label("CURRENT ACTIVITY  /  DEMO DATA", 10, GOLD, false));
			title.add(label("Zulrah", 28, PAPER, true));
			add(title, BorderLayout.NORTH);
			add(label("ZUL-ANDRA  /  SERPENTINE FORM", 10, PAPER, false), BorderLayout.SOUTH);
			timer = new Timer(67, e -> {
				if (!isShowing() || disposed) { stopMotion(); return; }
				if (reducedMotion.getAsBoolean()) {
					stopMotion();
					repaint();
					return;
				}
				tickObserver.accept(System.nanoTime());
				repaint();
			});
			timer.setCoalesce(true);
			addHierarchyListener(e -> {
				if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) syncMotion();
			});
		}

		void syncMotion() {
			if (!isShowing() || reducedMotion.getAsBoolean() || disposed) {
				stopMotion();
			} else if (!timer.isRunning()) {
				visibleSince = System.nanoTime();
				timer.start();
			}
		}

		private void stopMotion() {
			if (visibleSince != 0) elapsed += System.nanoTime() - visibleSince;
			visibleSince = 0;
			timer.stop();
		}

		@Override public int heightForWidth(int width) { return Math.max(210, Math.min(280, width * 11 / 10)); }
		@Override public Dimension getPreferredSize() { return new Dimension(215, heightForWidth(215)); }

		@Override protected void paintComponent(Graphics graphics) {
			long start = System.nanoTime();
			super.paintComponent(graphics);
			if (layers != null) {
				boolean still = reducedMotion.getAsBoolean();
				double time = still ? 0 : (elapsed + (visibleSince == 0 ? 0 : start - visibleSince)) / 1e9;
				if (time != lastPaintedTime || actor != lastActor) {
					compose(time);
					lastPaintedTime = time;
					lastActor = actor;
				}
				Graphics2D g = (Graphics2D) graphics.create();
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
				g.drawImage(frame, 2, 2, getWidth() - 4, getHeight() - 4, null);
				g.dispose();
			}
			corners(graphics, getWidth(), getHeight());
			paintObserver.accept(System.nanoTime() - start);
		}

		private BufferedImage lastActor;

		private void compose(double time) {
			Graphics2D g = frame.createGraphics();
			g.drawImage(layers.back, 0, 0, null);
			if (water != null) {
				g.setComposite(AlphaComposite.SrcOver.derive(.14f));
				g.drawImage(water, 0, 137, SwampScene.WIDTH, 106, null);
				g.setComposite(AlphaComposite.SrcOver);
			}
			if (actor != null) {
				int bob = (int) Math.round(Math.sin(time * 1.75) * 2);
				double scale = Math.min(155.0 / actor.getWidth(), 145.0 / actor.getHeight());
				int w = (int) Math.round(actor.getWidth() * scale), h = (int) Math.round(actor.getHeight() * scale);
				int x = (SwampScene.WIDTH - w) / 2, waterline = 198 + bob;
				g.setComposite(AlphaComposite.SrcOver.derive(.15f));
				g.drawImage(actor, x, waterline + 26, x + w, waterline, 0, 0, actor.getWidth(), actor.getHeight(), null);
				g.setComposite(AlphaComposite.SrcOver);
				g.drawImage(actor, x, waterline - h, w, h, null);
			}
			g.drawImage(layers.front, 0, 0, null);
			SwampScene.effects(g, layers.fog, layers.lantern, time);
			g.setPaint(new GradientPaint(0, 0, new Color(8, 14, 16, 230), 0, 74, new Color(8, 14, 16, 0)));
			g.fillRect(0, 0, 224, 74);
			g.dispose();
		}
	}
}
