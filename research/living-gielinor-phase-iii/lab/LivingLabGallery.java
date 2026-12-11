package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.ui.r02.living.MeshPortrait;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** LAB: renders exported genuine meshes at several angles (development contact sheet). Args: ASSETS OUT model[:anim:frame],... */
public final class LivingLabGallery {
	public static void main(String[] args) throws Exception {
		LivingLabAssets a = new LivingLabAssets(Path.of(args[0]));
		String[] items = args[2].split(",");
		double[] az = {0, 45, 135, 200, 232, 300};
		int cell = 150;
		BufferedImage sheet = new BufferedImage(az.length * cell, items.length * (cell + 14), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = sheet.createGraphics();
		g.setColor(new Color(0x334040)); g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
		for (int r = 0; r < items.length; r++) {
			String[] p = items[r].split(":");
			MeshPortrait.Mesh m = a.load(Integer.parseInt(p[0]), p.length > 1 ? Integer.parseInt(p[1]) : -1, p.length > 2 ? Integer.parseInt(p[2]) : 0);
			g.setColor(Color.YELLOW);
			g.drawString(items[r], 4, r * (cell + 14) + 12);
			if (m == null) continue;
			for (int c = 0; c < az.length; c++) {
				BufferedImage im = MeshPortrait.render(m, new MeshPortrait.Pose(az[c], 18, cell - 10, false, 0.7));
				if (im != null) g.drawImage(im, c * cell + (cell - im.getWidth()) / 2, r * (cell + 14) + 14 + (cell - im.getHeight()) / 2, null);
				g.drawString((int) az[c] + "°", c * cell + 4, r * (cell + 14) + cell + 10);
			}
		}
		ImageIO.write(sheet, "png", Path.of(args[1]).toFile());
	}
}
