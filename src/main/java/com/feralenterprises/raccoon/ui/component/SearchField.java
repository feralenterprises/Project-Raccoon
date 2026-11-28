package com.feralenterprises.raccoon.ui.component;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.paint.ThemedToolTip;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.Palette;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Dimension;
import java.awt.FontMetrics;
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
			@Override public void insertUpdate(DocumentEvent e) { onChange.accept(getText()); }
			@Override public void removeUpdate(DocumentEvent e) { onChange.accept(getText()); }
			@Override public void changedUpdate(DocumentEvent e) { onChange.accept(getText()); }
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

	@Override
	public int heightForWidth(int width) {
		if (com.feralenterprises.raccoon.ui.r02.R02Look.of(ctx) != null) return Math.max(28, ctx.metrics(FontRole.BODY).getHeight() + 12);
		return ctx.metrics(FontRole.BODY).getHeight() + 8;
	}

	@Override
	public Dimension getPreferredSize() { return new Dimension(getWidth() > 0 ? getWidth() : 225, heightForWidth(0)); }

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
			if (getText().isEmpty()) {
				g2.setFont(ctx.font(FontRole.BODY).deriveFont(java.awt.Font.ITALIC));
				FontMetrics fm = g2.getFontMetrics();
				g2.setColor(com.feralenterprises.raccoon.ui.r02.skin.Ink.of(0xb5a383));
				g2.drawString(placeholder, 7, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
			}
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
		if (getText().isEmpty()) {
			g2.setFont(ctx.font(FontRole.BODY));
			FontMetrics fm = g2.getFontMetrics();
			g2.setColor(p.muted);
			g2.drawString(placeholder, 6, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
		}
		g2.dispose();
		super.paintComponent(g);
	}
}
