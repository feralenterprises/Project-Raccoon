package com.feralenterprises.raccoon.ui.r02.component;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.paint.BoxStyle;
import com.feralenterprises.raccoon.ui.r02.paint.R02Styles;
import com.feralenterprises.raccoon.ui.r02.type.TypeRole;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.RoundRectangle2D;
import javax.swing.BorderFactory;
import javax.swing.JTextField;

/** The inset dark field (search, notes): Swing text editing unchanged, R02 well, placeholder and focus ring. */
public class R02TextField extends JTextField implements HeightForWidth {
	private static final Color PLACEHOLDER = new Color(176, 160, 132);
	private final R02Skin skin;
	private final String placeholder;

	public R02TextField(R02Skin skin, String placeholder) {
		this.skin = skin;
		this.placeholder = placeholder;
		setOpaque(false);
		setBorder(BorderFactory.createEmptyBorder(4, 7, 4, 7));
		setFont(skin.type.font(TypeRole.FIELD));
		setForeground(R02Styles.FIELD.text);
		setCaretColor(R02Styles.FIELD.text);
		setSelectionColor(new Color(201, 162, 90, 120));
		getAccessibleContext().setAccessibleName(placeholder);
		addFocusListener(new FocusAdapter() {
			@Override public void focusGained(FocusEvent e) { repaint(); }
			@Override public void focusLost(FocusEvent e) { repaint(); }
		});
	}

	/** Re-reads the role font (call after a text-size change). */
	public void refreshFont() { setFont(skin.type.font(TypeRole.FIELD)); revalidate(); }

	@Override public int heightForWidth(int width) { return Math.max(29, getFontMetrics(getFont()).getHeight() + 10); }
	@Override public Dimension getPreferredSize() { return new Dimension(super.getPreferredSize().width, heightForWidth(0)); }

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = com.feralenterprises.raccoon.ui.r02.type.GameTextGraphics.wrap((Graphics2D) g0.create());
		BoxStyle st = R02Styles.FIELD;
		st.paintCached(g, getWidth(), getHeight(), true, skin.images(), false);
		g.dispose();
		super.paintComponent(g0);
		if (getText().isEmpty() && !isFocusOwner() && placeholder != null) {
			Graphics2D p = com.feralenterprises.raccoon.ui.r02.type.GameTextGraphics.wrap((Graphics2D) g0.create());
			p.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			p.setFont(getFont().deriveFont(java.awt.Font.ITALIC));
			p.setColor(PLACEHOLDER);
			Insets in = getInsets();
			p.drawString(placeholder, in.left, (getHeight() + p.getFontMetrics().getAscent() - p.getFontMetrics().getDescent()) / 2f);
			p.dispose();
		}
		if (isFocusOwner()) {
			Graphics2D f = com.feralenterprises.raccoon.ui.r02.type.GameTextGraphics.wrap((Graphics2D) g0.create());
			f.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			f.setColor(R02Styles.FOCUS);
			f.setStroke(new BasicStroke(2f));
			f.draw(new RoundRectangle2D.Double(1, 1, getWidth() - 2, getHeight() - 2, 12, 12));
			f.dispose();
		}
	}
}
