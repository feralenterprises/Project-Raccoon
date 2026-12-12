package com.feralenterprises.raccoon.ui.r02.component;

import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.paint.R02Styles;
import com.feralenterprises.raccoon.ui.r02.type.TypeRole;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.plaf.basic.BasicComboBoxUI;

/**
 * The approved select (gradient well, brass border, chevron). A standard {@link JComboBox}: keyboard, popup and
 * accessibility unchanged; the UI delegate only paints. For the framework's RDropdown, the same painting can be
 * installed with {@link #install(JComboBox, R02Skin)}.
 */
public class R02Select<T> extends JComboBox<T> {
	public R02Select(R02Skin skin, T[] items, String accessibleName) {
		super(items);
		install(this, skin);
		com.feralenterprises.raccoon.ui.component.RDropdown.installWheel(this);
		getAccessibleContext().setAccessibleName(accessibleName);
	}

	public static void install(JComboBox<?> box, R02Skin skin) {
		box.setUI(new UI(skin));
		box.setOpaque(false);
		box.setFont(skin.type.font(TypeRole.FIELD).deriveFont(11f));
		box.setForeground(R02Styles.SELECT.text);
		box.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
		javax.swing.ListCellRenderer<Object> base = new javax.swing.DefaultListCellRenderer();
		@SuppressWarnings("unchecked")
		JComboBox<Object> any = (JComboBox<Object>) box;
		any.setRenderer((list, value, index, selected, focus) -> {
			JComponent r = (JComponent) base.getListCellRendererComponent(list, value, index, selected, focus);
			if (index < 0) { r.setOpaque(false); r.setForeground(R02Styles.SELECT.text); }
			return r;
		});
	}

	static final class UI extends BasicComboBoxUI {
		private final R02Skin skin;

		UI(R02Skin skin) { this.skin = skin; }

		@Override
		protected JButton createArrowButton() {
			JButton b = new JButton() {
				@Override protected void paintComponent(Graphics g0) {
					Graphics2D g = com.feralenterprises.raccoon.ui.r02.type.GameTextGraphics.wrap((Graphics2D) g0.create());
					g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
					g.setColor(new Color(242, 213, 142));
					g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					int cx = getWidth() / 2, cy = getHeight() / 2;
					Path2D p = new Path2D.Double();
					p.moveTo(cx - 4, cy - 2); p.lineTo(cx, cy + 2); p.lineTo(cx + 4, cy - 2);
					g.draw(p);
					g.dispose();
				}
			};
			b.setOpaque(false);
			b.setContentAreaFilled(false);
			b.setBorderPainted(false);
			b.setFocusable(false);
			b.getAccessibleContext().setAccessibleName("Open");
			return b;
		}

		@Override
		public void paint(Graphics g0, JComponent c) {
			Graphics2D g = com.feralenterprises.raccoon.ui.r02.type.GameTextGraphics.wrap((Graphics2D) g0.create());
			R02Styles.SELECT.paintCached(g, c.getWidth(), c.getHeight(), true, skin.images(), false);
			if (comboBox.isFocusOwner()) {
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g.setColor(R02Styles.FOCUS);
				g.setStroke(new BasicStroke(2f));
				g.draw(new RoundRectangle2D.Double(1, 1, c.getWidth() - 2, c.getHeight() - 2, 12, 12));
			}
			g.dispose();
			Rectangle r = rectangleForCurrentValue();
			paintCurrentValue(g0, r, false);
		}

		@Override public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean hasFocus) { }
	}
}
