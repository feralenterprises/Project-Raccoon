package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.StackLayout;
import com.feralenterprises.raccoon.ui.layout.StackPanel;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import com.feralenterprises.raccoon.ui.waystation.Waystation;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.List;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/**
 * FR-LAB-001 Gate C: a Home section dressed in the commissioned Waystation art. The feature section (Next Opportunity)
 * is the F2 open seated frame with its title on the oak lintel; every other section is an F1 stone card with its
 * title above a rule. The rows inside are the existing Home rows, unchanged in behaviour, focus and accessibility.
 * Geometry comes from the kit manifest; this class only places the title and the body.
 */
final class WaystationSection extends JPanel implements HeightForWidth {
	final StackPanel body = new StackPanel(0);
	private final UiContext ui;
	private final Waystation ws;
	private final boolean feature;
	private final Heading heading;

	WaystationSection(UiContext ui, Waystation ws, String title, boolean feature) {
		super(new StackLayout(0));
		this.ui = ui;
		this.ws = ws;
		this.feature = feature;
		setOpaque(false);
		heading = new Heading(title);
		body.setOpaque(false);
		add(heading);
		add(body);
		applyInsets();
	}

	private void applyInsets() {
		Insets in = feature ? ws.openFrameInsets() : ws.cardInsets();
		// The feature title sits on the lintel, so the frame inset already covers it.
		setBorder(new EmptyBorder(feature ? 0 : in.top, in.left, in.bottom, in.right));
	}

	@Override public int heightForWidth(int width) { return ((StackLayout) getLayout()).heightForWidth(this, width); }

	@Override public Dimension getPreferredSize() {
		int w = getWidth() > 0 ? getWidth() : 211;
		return new Dimension(w, heightForWidth(w));
	}

	@Override protected void paintComponent(Graphics g) {
		Graphics2D g2 = (Graphics2D) g.create();
		try {
			if (feature) ws.openFrame(g2, 0, 0, getWidth(), getHeight(), heading.titleBox(this));
			else ws.card(g2, 0, 0, getWidth(), getHeight());
		} finally {
			g2.dispose();
		}
	}

	private Font titleFont(String text) {
		Font fallback = ui.font(FontRole.TITLE).deriveFont(Font.BOLD);
		return ws.title(ui, text, fallback);
	}

	/** The section title: on the F2 lintel (feature) or above a rule (card). Accessible as a heading. */
	private final class Heading extends JComponent implements HeightForWidth {
		private final String text;

		Heading(String text) {
			this.text = text;
			setOpaque(false);
			setName("section-title");
		}

		/** The painted title rectangle in the section's coordinates (decor stays clear of it). */
		Rectangle titleBox(JComponent section) {
			if (!feature) return null;
			Font f = titleFont(text);
			FontMetrics fm = getFontMetrics(f);
			int tw = fm.stringWidth(text);
			int lh = ws.lintelHeight();
			return new Rectangle((section.getWidth() - tw) / 2 - 6, 0, tw + 12, lh);
		}

		@Override public int heightForWidth(int width) {
			Font f = titleFont(text);
			FontMetrics fm = getFontMetrics(f);
			if (feature) {
				// The heading occupies the lintel band; the frame insets start below it.
				return ws.openFrameInsets().top;
			}
			List<String> lines = TextWrap.wrap(text, fm, Math.max(1, width));
			return lines.size() * fm.getHeight() + 5;
		}

		@Override public Dimension getPreferredSize() { return new Dimension(100, heightForWidth(getWidth() > 0 ? getWidth() : 197)); }

		@Override protected void paintComponent(Graphics g) {
			Graphics2D g2 = (Graphics2D) g.create();
			try {
				g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
				Font f = titleFont(text);
				g2.setFont(f);
				FontMetrics fm = g2.getFontMetrics();
				if (feature) {
					// Centre on the lintel face in section coordinates (this heading starts at the section's left inset).
					int sectionW = WaystationSection.this.getWidth();
					int x = (sectionW - fm.stringWidth(text)) / 2 - getX();
					int lh = ws.lintelHeight();
					int y = (lh - fm.getHeight()) / 2 + fm.getAscent() - getY();
					g2.setColor(ws.color("text.shadow"));
					g2.drawString(text, x + 1, y + 1);
					g2.setColor(ws.color("text.header"));
					g2.drawString(text, x, y);
					return;
				}
				int y = fm.getAscent();
				for (String l : TextWrap.wrap(text, fm, Math.max(1, getWidth()))) {
					g2.setColor(ws.color("text.shadow"));
					g2.drawString(l, 1, y + 1);
					g2.setColor(ws.color("text.header"));
					g2.drawString(l, 0, y);
					y += fm.getHeight();
				}
				// FR-17 (horizontal rule) is not commissioned: no rule is drawn (missing slot, no substitute).
			} finally {
				g2.dispose();
			}
		}

		@Override public AccessibleContext getAccessibleContext() {
			if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {
				@Override public AccessibleRole getAccessibleRole() { return AccessibleRole.HEADER; }
				@Override public String getAccessibleName() { return text; }
			};
			return accessibleContext;
		}
	}
}
