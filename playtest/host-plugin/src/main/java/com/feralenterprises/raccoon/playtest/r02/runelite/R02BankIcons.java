package com.feralenterprises.raccoon.playtest.r02.runelite;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import net.runelite.api.Client;
import net.runelite.api.Point;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Burrow's approved bank artwork, drawn over Raccoon's native click targets. */
final class R02BankIcons extends Overlay {
	private static final BufferedImage CHEST = load("bank-approved-normal.png");
	private static final BufferedImage HOVER = load("bank-approved-hover.png");
	private static final BufferedImage PRESSED = load("bank-approved-pressed.png");
	private static final BufferedImage DISABLED = load("bank-approved-disabled.png");
	private static final BufferedImage PRE_POT = load("prepot-raccoon.png");

	private final Client client;
	private final R02BankNative bank;

	R02BankIcons(Client client, R02BankNative bank) {
		this.client = client;
		this.bank = bank;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	@Override public Dimension render(Graphics2D graphics) {
		Rectangle chest = bank.outfitIconBounds();
		Rectangle prePot = bank.prePotIconBounds();
		if (chest == null && prePot == null) return null;
		Graphics2D g = (Graphics2D) graphics.create();
		try {
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			if (chest != null) draw(g, chest, chestImage(chest));
			if (prePot != null) draw(g, prePot, PRE_POT);
		} finally {
			g.dispose();
		}
		return null;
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
			if (image != null) return image;
			throw new IllegalStateException("Missing bank icon " + name);
		} catch (IOException e) {
			throw new IllegalStateException("Could not read bank icon " + name, e);
		}
	}
}
