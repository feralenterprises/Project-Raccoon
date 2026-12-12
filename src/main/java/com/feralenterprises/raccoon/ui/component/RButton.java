package com.feralenterprises.raccoon.ui.component;

import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.paint.Paints;
import com.feralenterprises.raccoon.ui.paint.ThemedToolTip;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.Palette;
import com.feralenterprises.raccoon.ui.theme.Tokens;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.ButtonModel;
import javax.swing.JButton;
import javax.swing.JToolTip;

/**
 * Framework button: normal, hover, pressed, focused, selected and disabled states; optional artwork icon above the
 * live label. Labels wrap instead of clipping. No action logic lives here.
 */
public class RButton extends JButton implements HeightForWidth, TextFit {
	private static final int ICON_H = 32;
	private final UiContext ctx;
	private ArtKey icon;

	public RButton(UiContext ctx, String text) {
		super(text);
		this.ctx = ctx;
		setContentAreaFilled(false);
		setBorderPainted(false);
		setFocusPainted(false);
		setOpaque(false);
		setRolloverEnabled(true);
	}

	public UiContext context() { return ctx; }

	public RButton withIcon(ArtKey key) { icon = key; revalidate(); return this; }

	private BufferedImage portrait;

	/**
	 * Burrow of Legends: a framed portrait at the left of a full-width row (Bounties' bosses), the label beside it.
	 * Null keeps the plain button.
	 */
	public RButton withPortrait(BufferedImage img) { portrait = img; revalidate(); repaint(); return this; }

	@Override
	public JToolTip createToolTip() { return ThemedToolTip.create(ctx, this); }

	private boolean hasIcon() { return icon != null; }

	/** Approved action button (r02-action): bronze gradient, brass border, Arial 12 bold #f4dec0; pressed = gold. */
	static final com.feralenterprises.raccoon.ui.r02.paint.BoxStyle R02_ACTION = com.feralenterprises.raccoon.ui.r02.paint.BoxStyle.of("r02-action").sprites(com.feralenterprises.raccoon.ui.r02.paint.SpriteKit.BUTTON)
		.background("linear-gradient(rgb(80, 68, 52), rgb(56, 47, 35))").border("1px 1px 1px 1px solid rgb(10, 8, 5)").radius(1)
		.shadow("rgba(255, 240, 200, 0.22) 1px 1px 0px 0px inset, rgba(0, 0, 0, 0.55) -1px -1px 0px 0px inset").build();
	static final com.feralenterprises.raccoon.ui.r02.paint.BoxStyle R02_ACTION_ON = com.feralenterprises.raccoon.ui.r02.paint.BoxStyle.of("r02-action-on").sprites(com.feralenterprises.raccoon.ui.r02.paint.SpriteKit.BUTTON_LIT)
		.color("rgb(50, 41, 30)").border("1px 1px 1px 1px solid rgb(10, 8, 5)").radius(1)
		.shadow("rgba(0, 0, 0, 0.55) 1px 1px 0px 0px inset, rgba(255, 240, 200, 0.12) -1px -1px 0px 0px inset, rgb(255, 152, 31) 0px 0px 0px 1px inset").build();

	private com.feralenterprises.raccoon.ui.r02.R02Look look() { return com.feralenterprises.raccoon.ui.r02.R02Look.of(ctx); }
	private java.awt.Font r02Font() {
		java.awt.Font title = ctx.font(FontRole.TITLE);
		// In-game look: action buttons read in the game's bold face when the host supplies it.
		if (com.feralenterprises.raccoon.ui.r02.type.R02Type.isGameFace(title)) return title;
		return ctx.font(FontRole.BODY).deriveFont(java.awt.Font.BOLD);
	}

	@Override
	public int heightForWidth(int width) {
		if (look() != null) {
			FontMetrics fm = getFontMetrics(r02Font());
			int lines = Math.max(1, TextWrap.wrap(getText(), fm, width - 2 * Tokens.PAD_X).size());
			int h = lines * fm.getHeight() + 2 * 8 + (hasIcon() ? ICON_H + 2 : 0);
			return portrait != null ? Math.max(h, 42) : h;
		}
		FontMetrics fm = ctx.metrics(FontRole.BODY);
		int lines = Math.max(1, TextWrap.wrap(getText(), fm, width - 2 * Tokens.PAD_X).size());
		return lines * fm.getHeight() + 2 * Tokens.PAD_Y + 2 + (hasIcon() ? ICON_H + 2 : 0);
	}

	/** The text wraps, so it is cut only when its longest word does not fit on one line. */
	@Override
	public int requiredTextWidth() {
		FontMetrics fm = look() == null ? ctx.metrics(FontRole.BODY) : getFontMetrics(r02Font());
		int longest = 0;
		for (String word : String.valueOf(getText()).split("\\s+")) longest = Math.max(longest, fm.stringWidth(word));
		return longest + 2 * Tokens.PAD_X + 2;
	}

	@Override
	public Dimension getPreferredSize() {
		if (isPreferredSizeSet()) return super.getPreferredSize();
		if (look() != null) {
			// R02 buttons wrap like the master's (Settings "Combat & Tracking"): the longest word sets the width.
			FontMetrics fm = getFontMetrics(r02Font());
			int longest = 0;
			for (String word : String.valueOf(getText()).split("\\s+")) longest = Math.max(longest, fm.stringWidth(word));
			int w = Math.max(48, longest + 2 * Tokens.PAD_X + 2);
			return new Dimension(w, heightForWidth(w));
		}
		FontMetrics fm = ctx.metrics(FontRole.BODY);
		int w = Math.max(48, fm.stringWidth(getText()) + 2 * Tokens.PAD_X + 2);
		return new Dimension(w, heightForWidth(w));
	}

	@Override
	protected void paintComponent(Graphics g) {
		if (look() != null) { paintR02((Graphics2D) g, look()); return; }
		Graphics2D g2 = Paints.prepare(g);
		Palette p = ctx.palette();
		ButtonModel m = getModel();
		int w = getWidth(), h = getHeight();
		boolean on = m.isSelected();
			if (!isEnabled()) g2.setColor(Paints.alpha(p.panel, ctx.themed() ? 160 : 255));
			else if (m.isPressed()) g2.setColor(p.trough);
			else if (on) g2.setColor(p.accentDim);
			else if (m.isRollover()) g2.setColor(p.panelRaised);
			else g2.setColor(p.panel);
			g2.fillRect(0, 0, w, h);
		g2.setColor(!isEnabled() ? p.panelRaised : (on ? p.accent : p.border));
		g2.drawRect(0, 0, w - 1, h - 1);
		if (ctx.themed() && isEnabled() && !m.isPressed()) {
			g2.setColor(Paints.alpha(java.awt.Color.WHITE, 18));
			g2.drawLine(1, 1, w - 2, 1);
		}
		if (isFocusOwner()) {
			g2.setColor(p.focus);
			g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{2f, 2f}, 0f));
			g2.drawRect(2, 2, w - 5, h - 5);
		}
		int y = Tokens.PAD_Y + 1;
		if (hasIcon()) {
			BufferedImage img = ctx.themed() ? ctx.assets().art(icon) : null;
			if (img != null) {
				int iw = Paints.widthForHeight(img, ICON_H);
				Paints.image(g2, img, (w - iw) / 2, y, iw, ICON_H, isEnabled() ? 1f : 0.4f);
			} else {
				Paints.dashedRect(g2, p.muted, (w - ICON_H) / 2, y, ICON_H, ICON_H);
			}
			y += ICON_H + 2;
		}
		g2.setFont(ctx.font(FontRole.BODY));
		FontMetrics fm = ctx.metrics(FontRole.BODY);
		g2.setColor(isEnabled() ? p.text : p.muted);
		List<String> lines = TextWrap.wrap(getText(), fm, w - 2 * Tokens.PAD_X);
		y += fm.getAscent();
		for (String l : lines) {
			g2.drawString(l, (w - fm.stringWidth(l)) / 2, y);
			y += fm.getHeight();
		}
		g2.dispose();
	}

	/** Portrait in a gold-ringed dark well, label in the game face beside it, gold chevron at the right. */
	private void paintPortraitRow(Graphics2D g2, int w, int h) {
		int s = Math.min(32, h - 8), px = 5, py = (h - s) / 2;
		g2.setColor(new java.awt.Color(16, 12, 8, 220));
		g2.fillRect(px, py, s, s);
		java.awt.Shape clip = g2.getClip();
		g2.clipRect(px + 1, py + 1, s - 2, s - 2);
		double k = Math.min((s - 2) / (double) portrait.getWidth(), (s - 2) / (double) portrait.getHeight());
		int dw = (int) Math.round(portrait.getWidth() * k), dh = (int) Math.round(portrait.getHeight() * k);
		g2.drawImage(portrait, px + 1 + (s - 2 - dw) / 2, py + 1 + (s - 2 - dh) / 2, dw, dh, null);
		g2.setClip(clip);
		g2.setColor(com.feralenterprises.raccoon.ui.r02.paint.R02Styles.GOLD_LEAF);
		g2.drawRect(px, py, s - 1, s - 1);
		String label = getText().replaceAll("\\s*›\\s*$", "");
		java.awt.Font f = r02Font();
		g2.setFont(f);
		FontMetrics fm = g2.getFontMetrics(f);
		int tx = px + s + 8, cw = 14;
		while (label.length() > 1 && fm.stringWidth(label) > w - tx - cw - 4) label = label.substring(0, label.length() - 2) + "…";
		int ty = (h - fm.getHeight()) / 2 + fm.getAscent();
		g2.setColor(com.feralenterprises.raccoon.ui.r02.paint.R02Styles.OSRS_SHADOW);
		g2.drawString(label, tx + 1, ty + 1);
		g2.setColor(new java.awt.Color(241, 228, 200));
		g2.drawString(label, tx, ty);
		g2.setColor(new java.awt.Color(0xe4bd72));
		g2.setFont(f.deriveFont(16f));
		g2.drawString("›", w - cw, (h + g2.getFontMetrics().getAscent()) / 2 - 2);
	}

	private void paintR02(Graphics2D g0, com.feralenterprises.raccoon.ui.r02.R02Look look) {
		Graphics2D g2 = Paints.prepare(g0);
		ButtonModel m = getModel();
		int w = getWidth(), h = getHeight();
		if (!isEnabled()) g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.45f));
		java.awt.geom.Rectangle2D box = new java.awt.geom.Rectangle2D.Double(0, 0, w, h);
		// Hovered or pressed: the game's lit button face once its sprites are loaded.
		boolean lit = m.isSelected() || (isEnabled() && (m.isRollover() || m.isPressed()) && R02_ACTION_ON.frame.ready(look.skin.images()));
		(lit ? R02_ACTION_ON : R02_ACTION).paint(g2, box, look.skin.images());
		if (isEnabled() && (m.isRollover() || m.isPressed())) {
			g2.setColor(m.isPressed() ? new java.awt.Color(0, 0, 0, 50) : new java.awt.Color(242, 213, 142, 26));
			g2.fill(new java.awt.geom.RoundRectangle2D.Double(1, 1, w - 2, h - 2, 6, 6));
		}
		if (portrait != null) { paintPortraitRow(g2, w, h); g2.dispose(); return; }
		int y = 8;
		if (hasIcon()) {
			BufferedImage img = ctx.assets().art(icon);
			if (img != null) { int iw = Paints.widthForHeight(img, ICON_H); Paints.image(g2, img, (w - iw) / 2, y, iw, ICON_H, 1f); }
			y += ICON_H + 2;
		}
		g2.setFont(r02Font());
		FontMetrics fm = getFontMetrics(r02Font());
		List<String> lines = TextWrap.wrap(getText(), fm, w - 2 * Tokens.PAD_X);
		// Full-width single-line actions read as the master's action rows: text left, brass chevron right.
		boolean row = !hasIcon() && w >= 150 && lines.size() == 1 && !getText().trim().endsWith("›")
			&& fm.stringWidth(lines.get(0)) + 18 + g2.getFontMetrics(r02Font().deriveFont(16f)).stringWidth("›") <= w;
		y += (h - y - 8 - lines.size() * fm.getHeight()) / 2 + fm.getAscent();
		if (row) {
			java.awt.Font cf = r02Font().deriveFont(16f);
			FontMetrics cm = g2.getFontMetrics(cf);
			g2.setFont(cf);
			g2.setColor(new java.awt.Color(0xe4bd72));
			g2.drawString("›", w - 7 - cm.stringWidth("›"), (h - cm.getHeight()) / 2 + cm.getAscent());
			g2.setFont(r02Font());
		}
		for (String l : lines) {
			int x = row ? 7 : (w - fm.stringWidth(l)) / 2;
			g2.setColor(new java.awt.Color(0, 0, 0, 140)); g2.drawString(l, x, y + 1);
			g2.setColor(m.isSelected() ? new java.awt.Color(0xffe3a2) : new java.awt.Color(0xf4dec0)); g2.drawString(l, x, y);
			y += fm.getHeight();
		}
		if (isFocusOwner()) {
			g2.setComposite(java.awt.AlphaComposite.SrcOver);
			g2.setColor(com.feralenterprises.raccoon.ui.r02.paint.R02Styles.FOCUS);
			g2.setStroke(new BasicStroke(2f));
			g2.draw(new java.awt.geom.RoundRectangle2D.Double(0, 0, w - 1, h - 1, 8, 8));
		}
		g2.dispose();
	}
}
