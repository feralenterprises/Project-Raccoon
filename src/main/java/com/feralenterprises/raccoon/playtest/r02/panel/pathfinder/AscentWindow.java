package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import static com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentKit.*;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/**
 * The one atlas window for this client run. It outlives the Pathfinder page: a log-out, log-in or world hop discards
 * every account page (shell scope rule), but the window stays open with its size and place. While no page owns it,
 * it shows a neutral signed-out view (never the previous account's data); the next Pathfinder page takes it back.
 * It is a real top-level window (not a dialog), so Windows gives it everything a normal app window has: the title-bar
 * maximize button, Snap (drag to an edge, Win+arrows, the snap layouts) and a taskbar entry. The header's Maximize
 * button and a double-click on the header use that same native maximize; a corner grip resizes it too. EDT only.
 */
final class AscentWindow {
	static final Dimension MIN = new Dimension(720, 480);
	private static JFrame dialog;
	private static Runnable onState = () -> { };
	private static Rectangle restore;

	private AscentWindow() { }

	/** The window, created on first use beside {@code owner}. Null when there is no screen. */
	static JFrame get(Window owner) {
		if (dialog != null) return dialog;
		if (java.awt.GraphicsEnvironment.isHeadless()) return null;
		JFrame d = new JFrame("Pathfinder · The Ascent");
		d.setName("pf-ascent-window");
		d.setDefaultCloseOperation(JFrame.HIDE_ON_CLOSE);
		if (owner != null && !owner.getIconImages().isEmpty()) d.setIconImages(owner.getIconImages());
		d.addWindowStateListener(e -> { grip(d).setVisible(!maximized()); onState.run(); });
		d.setResizable(true);
		d.setMinimumSize(MIN);
		Rectangle screen = owner == null ? new Rectangle(0, 0, 1600, 1000) : owner.getGraphicsConfiguration().getBounds();
		d.setSize(Math.min(1400, screen.width - 80), Math.min(900, screen.height - 80));
		d.setLocationRelativeTo(owner);
		installGrip(d);
		dialog = d;
		return d;
	}

	static JFrame dialog() { return dialog; }

	/** Told whenever the window is maximized or restored (by the header button, the title bar, Snap or Win+arrows). */
	static void onStateChange(Runnable r) { onState = r == null ? () -> { } : r; }

	private static Component grip(JFrame d) {
		for (Component c : d.getLayeredPane().getComponents()) if (c instanceof Grip) return c;
		return new Grip(d);
	}

	/** Shows {@code atlas} in the window (replacing the signed-out view or an older page's atlas). */
	static JFrame attach(AscentAtlas atlas) {
		if (dialog == null) return null;
		if (dialog.getContentPane() != atlas) {
			dialog.setContentPane(atlas);
			dialog.getRootPane().revalidate();
			dialog.repaint();
		}
		return dialog;
	}

	/** The page that owned the window is gone: keep the window, show the neutral view. */
	static void park(AscentAtlas atlas) {
		if (dialog == null || dialog.getContentPane() != atlas) return;
		onStateChange(null); // release the outgoing atlas and its account-bound callbacks
		dialog.setContentPane(new Parked());
		dialog.getRootPane().revalidate();
		dialog.repaint();
	}

	static boolean open() { return dialog != null && dialog.isVisible(); }

	/** Open and waiting for a page: the next Pathfinder page should take it over. */
	static boolean waiting() { return open() && dialog.getContentPane() instanceof Parked; }

	/** Plugin shutdown: the window goes with it. */
	static void close() {
		if (dialog == null) return;
		dialog.dispose();
		dialog = null;
		restore = null;
		onState = () -> { };
	}

	// ------------------------------------------------------------------ sizing

	static Rectangle workArea() {
		GraphicsConfiguration gc = dialog.getGraphicsConfiguration();
		Rectangle b = gc.getBounds();
		Insets in = Toolkit.getDefaultToolkit().getScreenInsets(gc);
		return new Rectangle(b.x + in.left, b.y + in.top, b.width - in.left - in.right, b.height - in.top - in.bottom);
	}

	private static boolean nativeMaximize() { return Toolkit.getDefaultToolkit().isFrameStateSupported(Frame.MAXIMIZED_BOTH); }

	static boolean maximized() {
		if (dialog == null) return false;
		if ((dialog.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH) return true;
		return restore != null && dialog.getBounds().equals(workArea());
	}

	/**
	 * Maximizes the way the title bar's own button does (so Windows treats it as maximized: Snap, Win+Down, the
	 * restore button), or restores. Only where the system cannot maximize does it fill the work area by hand.
	 */
	static void toggleMaximized() {
		if (dialog == null) return;
		if (nativeMaximize()) {
			dialog.setExtendedState(maximized() ? dialog.getExtendedState() & ~Frame.MAXIMIZED_BOTH : dialog.getExtendedState() | Frame.MAXIMIZED_BOTH);
			return;
		}
		if (maximized()) { dialog.setBounds(restore); restore = null; }
		else { restore = dialog.getBounds(); dialog.setBounds(workArea()); }
		dialog.validate();
		grip(dialog).setVisible(!maximized());
		onState.run();
	}

	private static void installGrip(JFrame d) {
		Grip grip = new Grip(d);
		JLayeredPane lp = d.getLayeredPane();
		lp.add(grip, JLayeredPane.DRAG_LAYER);
		Runnable place = () -> grip.setBounds(lp.getWidth() - Grip.SIZE, lp.getHeight() - Grip.SIZE, Grip.SIZE, Grip.SIZE);
		lp.addComponentListener(new ComponentAdapter() {
			@Override public void componentResized(ComponentEvent e) { place.run(); }
		});
		place.run();
	}

	/** Bottom-right drag handle: resizes the window under the pointer on every platform and chrome. */
	static final class Grip extends JComponent {
		private static final long serialVersionUID = 1L;
		static final int SIZE = 18;
		private Point start;
		private Dimension startSize;
		Grip(JFrame d) {
			setName("pf-ascent-resize-grip");
			setToolTipText("Drag to resize");
			setCursor(Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR));
			MouseAdapter m = new MouseAdapter() {
				@Override public void mousePressed(MouseEvent e) { if (maximized()) return; start = e.getLocationOnScreen(); startSize = d.getSize(); restore = null; }
				@Override public void mouseDragged(MouseEvent e) {
					if (start == null) return;
					Point p = e.getLocationOnScreen();
					d.setSize(Math.max(MIN.width, startSize.width + p.x - start.x), Math.max(MIN.height, startSize.height + p.y - start.y));
					d.validate();
				}
				@Override public void mouseReleased(MouseEvent e) { start = null; }
			};
			addMouseListener(m);
			addMouseMotionListener(m);
		}
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			smooth(g);
			g.setStroke(new BasicStroke(1.4f));
			for (int i = 0; i < 3; i++) {
				int o = 5 + i * 4;
				g.setColor(new Color(0x2a1d10));
				g.drawLine(SIZE - 3, SIZE - 3 - o + 1, SIZE - 3 - o + 1, SIZE - 3);
				g.setColor(BRONZE);
				g.drawLine(SIZE - 4, SIZE - 4 - o + 1, SIZE - 4 - o + 1, SIZE - 4);
			}
			g.dispose();
		}
	}

	/** Shown only while no Pathfinder page owns the window (signed out): nothing from any account. */
	static final class Parked extends JPanel {
		private static final long serialVersionUID = 1L;
		Parked() {
			super(new BorderLayout());
			setName("pf-ascent-parked");
			setBorder(BorderFactory.createEmptyBorder(40, 40, 40, 40));
			JLabel l = new JLabel("<html><div style='text-align:center'><span style='font-size:20pt'>Signed out</span><br><br>"
				+ "Your expedition is kept for this session. Log in and open Pathfinder;<br>"
				+ "the atlas picks up where you left it. Nothing from any account is shown while signed out.</div></html>",
				SwingConstants.CENTER);
			l.setFont(serif(Font.PLAIN, 14f));
			l.setForeground(MAPINK);
			add(l, BorderLayout.CENTER);
		}
		@Override protected void paintComponent(Graphics g0) {
			Graphics2D g = (Graphics2D) g0.create();
			g.setPaint(new GradientPaint(0, 0, new Color(0x2b1f14), 0, getHeight(), new Color(0x150e08)));
			g.fillRect(0, 0, getWidth(), getHeight());
			g.dispose();
		}
	}
}
