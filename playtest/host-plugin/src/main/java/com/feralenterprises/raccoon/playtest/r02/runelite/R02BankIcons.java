package com.feralenterprises.raccoon.playtest.r02.runelite;

import com.feralenterprises.raccoon.playtest.r02.shared.BankShelf;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import net.runelite.api.Client;
import net.runelite.api.Point;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Bank preparation header icons and centered dividers inside the bank tabs. */
final class R02BankIcons extends Overlay {
	private static final BufferedImage CHEST = load("bank-approved-normal.png");
	private static final BufferedImage HOVER = load("bank-approved-hover.png");
	private static final BufferedImage PRESSED = load("bank-approved-pressed.png");
	private static final BufferedImage DISABLED = load("bank-approved-disabled.png");
	private static final BufferedImage PRE_POT = load("prepot-raccoon.png");
	private static final Color CATEGORY_TEXT = new Color(255, 255, 255, 230);
	private static final Color CATEGORY_RULE = new Color(160, 160, 160, 170);
	private static final int BANK_ROW_HEIGHT = BankTagsPlugin.BANK_ITEM_HEIGHT + BankTagsPlugin.BANK_ITEM_Y_PADDING;

	private final Client client;
	private final R02BankNative bank;

	R02BankIcons(Client client, R02BankNative bank) {
		this.client = client;
		this.bank = bank;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.MANUAL);
		// The bank is an embedded interface. Paint after its own draw, including in resizable mode.
		drawAfterInterface(R02BankNative.BANK_UNIVERSE >>> 16);
	}

	@Override public Dimension render(Graphics2D graphics) {
		Rectangle chest = bank.outfitIconBounds();
		Rectangle prePot = bank.prePotIconBounds();
		List<BankShelf.Heading> headings = bank.bankHeadings();
		if (chest == null && prePot == null && headings.isEmpty()) return null;
		Graphics2D g = (Graphics2D) graphics.create();
		try {
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			if (chest != null) draw(g, chest, chestImage(chest));
			if (prePot != null) draw(g, prePot, PRE_POT);
			if (!headings.isEmpty()) drawHeadings(g, headings);
		} finally {
			g.dispose();
		}
		return null;
	}

	private void drawHeadings(Graphics2D g, List<BankShelf.Heading> headings) {
		Widget items = client.getWidget(R02BankNative.BANK_ITEMS);
		if (items == null || items.isHidden()) return;
		Rectangle viewport = items.getBounds();
		if (viewport == null || viewport.isEmpty()) return;

		g.clip(viewport);
		g.setFont(FontManager.getRunescapeSmallFont());
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
		FontMetrics font = g.getFontMetrics();
		int left = viewport.x + BankTagsPlugin.BANK_ITEM_START_X;
		int right = viewport.x + viewport.width - 8;
		int top = viewport.y - items.getScrollY();
		for (BankShelf.Heading heading : headings) {
			int midY = top + heading.row * BANK_ROW_HEIGHT + BANK_ROW_HEIGHT / 2;
			if (midY + font.getHeight() < viewport.y || midY - font.getHeight() >= viewport.y + viewport.height) continue;
			if (heading.detail != null) midY -= font.getHeight() / 2;
			int width = font.stringWidth(heading.label);
			int labelX = left + (right - left - width) / 2;
			int baseline = midY + (font.getAscent() - font.getDescent()) / 2;
			g.setColor(new Color(0, 0, 0, 170));
			g.drawString(heading.label, labelX + 1, baseline + 1);
			g.setColor(CATEGORY_TEXT);
			g.drawString(heading.label, labelX, baseline);
			int gap = 8;
			int leftEnd = labelX - gap;
			int rightStart = labelX + width + gap;
			if (leftEnd > left && rightStart < right) {
				g.setColor(CATEGORY_RULE);
				g.drawLine(left, midY, leftEnd, midY);
				g.drawLine(rightStart, midY, right, midY);
			}
			if (heading.detail != null) {
				g.setColor(CATEGORY_TEXT);
				int detailX = left + (right - left - font.stringWidth(heading.detail)) / 2;
				g.drawString(heading.detail, detailX, baseline + font.getHeight());
			}
		}
	}

	private BufferedImage chestImage(Rectangle bounds) {
		if (!bank.outfitEnabled()) return DISABLED;
		Point mouse = client.getMouseCanvasPosition();
		if (mouse == null || !bounds.contains(mouse.getX(), mouse.getY())) return CHEST;
		return client.getMouseCurrentButton() == 1 ? PRESSED : HOVER;
	}

	private static void draw(Graphics2D g, Rectangle box, BufferedImage image) {
		double scale = Math.min((double) box.width / image.getWidth(), (double) box.height / image.getHeight());
		int w = (int) Math.round(image.getWidth() * scale), h = (int) Math.round(image.getHeight() * scale);
		g.drawImage(image, box.x + (box.width - w) / 2, box.y + (box.height - h) / 2, w, h, null);
	}

	private static BufferedImage load(String name) {
		try (InputStream stream = R02BankIcons.class.getResourceAsStream("/bank-controls/" + name)) {
			BufferedImage image = stream == null ? null : ImageIO.read(stream);
			if (image != null) return atHeaderSize(image);
			throw new IllegalStateException("Missing bank icon " + name);
		} catch (IOException e) {
			throw new IllegalStateException("Could not read bank icon " + name, e);
		}
	}

	/** Average the original pixels once at bank-widget resolution before RuneLite stretches the game canvas. */
	private static BufferedImage atHeaderSize(BufferedImage original) {
		double scale = (double) R02BankNative.ICON_WIDTH / Math.max(original.getWidth(), original.getHeight());
		int width = (int) Math.round(original.getWidth() * scale);
		int height = (int) Math.round(original.getHeight() * scale);
		ImageIcon icon = new ImageIcon(original.getScaledInstance(width, height, Image.SCALE_AREA_AVERAGING));
		BufferedImage raster = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = raster.createGraphics();
		try {
			graphics.drawImage(icon.getImage(), 0, 0, null);
		} finally {
			graphics.dispose();
		}
		return raster;
	}
}
