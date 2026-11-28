package com.feralenterprises.raccoon.ui.shell;

import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.type.TypeRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * The approved 24 px footnote bar (owner repair): account status line bound to the account source, never static
 * text ("Demo A · Offline" for the demo, the live status in the play launch). A 7 px status dot precedes the text:
 * grey for offline/demo, green for a live account. Shown only while the R02 look is attached.
 */
public final class ShellFootnote extends javax.swing.JPanel {
	private final UiContext ctx;
	private String text = "";
	private boolean live;

	ShellFootnote(UiContext ctx) {
		super(null);
		this.ctx = ctx;
		setOpaque(false);
		setName("footnote");
	}

	public void setStatus(String t, boolean isLive) {
		text = t == null ? "" : t;
		live = isLive;
		getAccessibleContext().setAccessibleName(text);
		repaint();
	}

	public String text() { return text; }
	public boolean live() { return live; }

	@Override public Dimension getPreferredSize() { return new Dimension(1, R02Look.of(ctx) == null ? 0 : R02Look.FOOTNOTE_HEIGHT); }

	@Override
	protected void paintComponent(Graphics g) {
		R02Look look = R02Look.of(ctx);
		if (look == null) return;
		Graphics2D g2 = Paints.prepare(g);
		int w = getWidth(), h = getHeight();
		com.feralenterprises.raccoon.ui.r02.paint.R02Styles.FOOTNOTE.paint(g2, new Rectangle2D.Double(0, 0, w, h), look.skin.images(), false);
		Font f = look.skin.type.font(TypeRole.FOOTNOTE);
		g2.setFont(f);
		FontMetrics fm = g2.getFontMetrics();
		String t = text;
		int max = w - 6 - 7 - 6;
		while (fm.stringWidth(t) > max && t.length() > 1) t = t.substring(0, t.length() - 2) + "…";
		int tw = fm.stringWidth(t), x = (w - (7 + 6 + tw)) / 2, cy = h / 2 + 1;
		(live ? R02Look.DOT_LIVE : R02Look.DOT_OFFLINE).paint(g2, new Rectangle2D.Double(x, cy - 4, 7, 7), look.skin.images());
		g2.setColor(com.feralenterprises.raccoon.ui.r02.skin.Ink.of(0xe4cfaa));
		g2.drawString(t, x + 13, cy - fm.getHeight() / 2 + fm.getAscent());
		g2.dispose();
	}
}
