package com.feralenterprises.raccoon.ui.r02.component;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.env.AmbientClock;
import com.feralenterprises.raccoon.ui.r02.paint.LayerStack;
import com.feralenterprises.raccoon.ui.r02.paint.R02Styles;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.HierarchyEvent;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;

/**
 * The brass-rimmed 8 px meter with the moving glint (3.8 s, 1 s delay, 40 % band). Presentation only: the fraction
 * comes from the caller (account intelligence); {@code null} draws an empty track (unknown, never zero).
 */
public final class R02Meter extends JComponent implements HeightForWidth, AmbientClock.Animated {
	static final LayerStack GLINT = LayerStack.parse("linear-gradient(90deg, rgba(0, 0, 0, 0), rgba(255, 255, 230, 0.55), rgba(0, 0, 0, 0))");
	private final R02Skin skin;
	private Double fraction;

	public R02Meter(R02Skin skin) {
		this.skin = skin;
		setOpaque(false);
		addHierarchyListener(e -> { if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) skin.clock.update(); });
		skin.clock.register(this);
	}

	/** 0..1, or null for unknown; {@code valueText} becomes the accessible value (for example "12 of 10 kills"). */
	public void setValue(Double fraction, String valueText) {
		this.fraction = fraction == null ? null : Math.max(0, Math.min(1, fraction));
		getAccessibleContext().setAccessibleDescription(valueText);
		repaint();
	}

	public Double fraction() { return fraction; }

	public void dispose() { skin.clock.unregister(this); }

	@Override public JComponent component() { return this; }
	@Override public Rectangle animatedBounds() { return new Rectangle(0, 0, getWidth(), getHeight()); }
	@Override public int heightForWidth(int width) { return 8; }
	@Override public Dimension getPreferredSize() { return new Dimension(getWidth() > 0 ? getWidth() : 157, 8); }

	@Override
	public AccessibleContext getAccessibleContext() {
		if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
			@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.PROGRESS_BAR; }
		};
		return accessibleContext;
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		int w = getWidth(), h = getHeight();
		R02Styles.METER_TRACK.paintCached(g, w, h, true, skin.images(), false);
		if (fraction != null && fraction > 0) {
			int fw = (int) Math.round((w - 2) * fraction);
			Graphics2D f = (Graphics2D) g.create();
			f.translate(1, 1);
			R02Styles.METER_FILL.paintCached(f, fw, h - 2, true, skin.images(), false);
			// glint: a 40 % band sweeping across the fill; 3.8 s cycle starting after 1 s
			double t = skin.clock.seconds() - 1.0;
			if (t > 0) {
				double p = (t % 3.8) / 3.8, band = fw * 0.4, x = -band + p * (fw + band);
				Shape clip = new RoundRectangle2D.Double(0, 0, fw, h - 2, h - 2, h - 2);
				f.clip(clip);
				GLINT.paint(f, new Rectangle2D.Double(x, 0, band, h - 2), skin.images());
			}
			f.dispose();
		}
		g.dispose();
	}
}
