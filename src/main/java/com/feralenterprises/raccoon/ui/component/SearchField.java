package com.feralenterprises.raccoon.ui.component;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.paint.ThemedToolTip;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.Palette;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.util.List;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JTextField;
import javax.swing.JToolTip;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Themed text field with a live placeholder; notifies on every edit. */
public class SearchField extends JTextField implements HeightForWidth, com.feralenterprises.raccoon.ui.lifecycle.ContextAware {
	private final UiContext ctx;
	private final String placeholder;

	public SearchField(UiContext ctx, String placeholder, Consumer<String> onChange) {
		this.ctx = ctx;
		this.placeholder = placeholder;
		setOpaque(false);
		setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
		getAccessibleContext().setAccessibleName(placeholder);
		restyle();
		getDocument().addDocumentListener(new DocumentListener() {
			private void edited() { revalidate(); onChange.accept(getText()); }
			@Override public void insertUpdate(DocumentEvent e) { edited(); }
			@Override public void removeUpdate(DocumentEvent e) { edited(); }
			@Override public void changedUpdate(DocumentEvent e) { edited(); }
		});
	}

	@Override
	public void contextChanged() { restyle(); }

	private void restyle() {
		Palette p = ctx.palette();
		setFont(ctx.font(FontRole.BODY));
		setForeground(p.text);
		setCaretColor(p.text);
		setSelectionColor(p.accentDim);
		setSelectedTextColor(p.text);
	}

	@Override
	public JToolTip createToolTip() { return ThemedToolTip.create(ctx, this); }

	private Font placeholderFont() {
		Font font = ctx.font(FontRole.BODY);
		return com.feralenterprises.raccoon.ui.r02.R02Look.of(ctx) == null
			? font : font.deriveFont(font.getStyle() | Font.ITALIC);
	}

	@Override
	public int heightForWidth(int width) {
		boolean r02 = com.feralenterprises.raccoon.ui.r02.R02Look.of(ctx) != null;
		FontMetrics fm = getFontMetrics(placeholderFont());
		int lines = getText().isEmpty() && width > 0 ? Math.max(1, TextWrap.wrap(placeholder, fm, width - 14).size()) : 1;
		int textHeight = Math.max(fm.getHeight(), ctx.metrics(FontRole.BODY).getHeight());
		return Math.max(r02 ? 28 : 0, lines * textHeight + (r02 ? 12 : 8));
	}

	@Override
	public Dimension getPreferredSize() {
		int width = getWidth() > 0 ? getWidth() : 225;
		return new Dimension(width, heightForWidth(width));
	}

	private void paintPlaceholder(Graphics2D graphics, java.awt.Color color) {
		if (!getText().isEmpty()) return;
		Font font = placeholderFont();
		FontMetrics fm = getFontMetrics(font);
		List<String> lines = TextWrap.wrap(placeholder, fm, getWidth() - 14);
		graphics.setFont(font);
		graphics.setColor(color);
		int y = (getHeight() - lines.size() * fm.getHeight()) / 2 + fm.getAscent();
		for (String line : lines) {
			graphics.drawString(line, 7, y);
			y += fm.getHeight();
		}
	}

	@Override
	protected void paintComponent(Graphics g) {
		com.feralenterprises.raccoon.ui.r02.R02Look look = com.feralenterprises.raccoon.ui.r02.R02Look.of(ctx);
		if (look != null) {
			Graphics2D g2 = Paints.prepare(g);
			com.feralenterprises.raccoon.ui.r02.paint.R02Styles.FIELD.paint(g2, new java.awt.geom.Rectangle2D.Double(0, 0, getWidth(), getHeight()), look.skin.images());
			if (isFocusOwner()) {
				g2.setColor(com.feralenterprises.raccoon.ui.r02.paint.R02Styles.FOCUS);
				g2.setStroke(new java.awt.BasicStroke(2f));
				g2.draw(new java.awt.geom.RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, 10, 10));
			}
			paintPlaceholder(g2, new java.awt.Color(0xb5a383));
			g2.dispose();
			super.paintComponent(g);
			return;
		}
		Graphics2D g2 = Paints.prepare(g);
		Palette p = ctx.palette();
		g2.setColor(ctx.themed() ? p.trough : p.panel);
		g2.fillRect(0, 0, getWidth(), getHeight());
		g2.setColor(isFocusOwner() ? p.focus : p.border);
		g2.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
		paintPlaceholder(g2, p.muted);
		g2.dispose();
		super.paintComponent(g);
	}
}
