package com.feralenterprises.raccoon.playtest.r02.panel.bounties;

import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.ui.layout.HeightForWidth;
import com.feralenterprises.raccoon.ui.r02.env.Motion;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;

/** Decoration only. Use the host's verified assets and leave the encounter information in live controls. */
final class BountyOffice extends JPanel implements HeightForWidth {
	private final BufferedImage stone, timber, banner, lantern, desk, paper, bandit;

	private final UiContext ui;
	private BufferedImage room;
	private final BufferedImage halo;

	BountyOffice(R02Assets art, UiContext ui) {
		this.ui = ui;
		stone = art.art("PR-030");
		timber = art.art("PR-032");
		banner = art.art("PR-026");
		lantern = art.item(4550);
		desk = art.art("PR-066");
		paper = art.art("PR-038");
		bandit = art.art("SIG-02");
		halo = lantern == null ? null : glow();
		if (halo != null) Motion.animate(this, ui, () -> new Rectangle(getWidth()/2-86, 0, 152, getHeight()));
		setName("bb-office");
		setOpaque(false);
	}

	@Override public int heightForWidth(int width) { return 76; }

	private static BufferedImage glow() {
		BufferedImage light = new BufferedImage(152,152,BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D g = light.createGraphics();
		try {
			g.setPaint(new RadialGradientPaint(76,76,76,new float[]{0,.36f,1},
				new Color[]{new Color(0xffb339),new Color(0x8ade801a,true),new Color(0x00c26013,true)}));
			g.fillRect(0,0,152,152);
		} finally { g.dispose(); }
		return light;
	}

	@Override protected void paintComponent(Graphics graphics) {
		paintOffice(graphics, Motion.seconds(ui), Motion.still(ui));
	}

	/** Keep the masonry, timbers and notices out of the animation loop. */
	void paintOffice(Graphics graphics, double seconds, boolean still) {
		int w = getWidth(), h = getHeight(), x = w/2 - 10;
		if (w <= 0 || h <= 0) return;
		if (room == null || room.getWidth() != w || room.getHeight() != h) {
			room = new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
			Graphics2D layer = room.createGraphics();
			try { paintRoom(layer); } finally { layer.dispose(); }
		}
		Graphics2D g = (Graphics2D)graphics.create();
		try {
			g.drawImage(room,0,0,null);
			if (lantern == null) return;
			double time = still ? 0 : seconds;
			double light = .65 + .20 * Motion.wave(time,3,0) + .72 * (Motion.flicker(time,1,0)-1);
			g.setComposite(AlphaComposite.SrcOver.derive((float)light));
			g.drawImage(halo,x-76,30-76,null);
			g.setComposite(AlphaComposite.SrcOver);
			g.setColor(new Color(0x271a0b));
			g.fillRect(x,0,2,20);
			g.drawImage(lantern,x-18,12,null);
			g.setColor(new Color(255,202,67,(int)(175*light)));
			g.fillOval(x-5,25,9,10);
			if (!still) {
				for (int i=0; i<5; i++) {
					double t = Motion.phase(time,6,-1.2*i);
					int px = x + (int)(35*Math.sin(6.283*t+i*2.4));
					int py = 66-(int)(54*t);
					g.setColor(new Color(255,225,141,(int)(190*Math.sin(Math.PI*t))));
					g.fillRect(px,py,2,2);
				}
			}
		} finally { g.dispose(); }
	}

	private void paintRoom(Graphics graphics) {
		Graphics2D g = (Graphics2D) graphics.create();
		try {
			int w = getWidth(), h = getHeight(), x = w / 2 - 10;
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.setColor(new Color(0x271f19));
			var ws = com.feralenterprises.raccoon.ui.waystation.Waystation.of(ui);
			if (ws != null) ws.woodlandBacking(g, 0, 0, w, h);
			else {
				if (stone != null) g.setPaint(new TexturePaint(stone, new Rectangle(0, 0, 123, 57)));
				g.fillRect(0, 0, w, h);
			}
			if (timber != null) {
				g.setPaint(new TexturePaint(timber, new Rectangle(0, 0, 96, 96)));
				for (int post : new int[]{0, w/3-5, w*2/3, w-7}) g.fillRect(post, 0, 7, h);
				g.fillRect(0, 0, w, 6);
			}
			if (banner != null) {
				// The camp's paw standard is part of the approved 225 × 156 scene.
				int bx = w/6 - 17;
				g.drawImage(banner, bx, 5, bx+34, 62, 159, 28, 193, 85, null);
			}
			for (int n=0; n<3 && paper!=null; n++) {
				int px = x+23+n*15, py = n==1 ? 10 : 19;
				Graphics2D note = (Graphics2D)g.create();
				note.rotate(n==1 ? .11 : -.14, px, py);
				note.setColor(new Color(0x16100b));
				note.fillRect(px+1,py+1,13,17);
				note.drawImage(paper,px,py,13,17,null);
				note.fillOval(px+5,py,3,3);
				for (int i=0;i<3;i++) note.fillRect(px+3,py+5+i*3,7-i,1);
				note.dispose();
			}
			if (desk!=null) g.drawImage(desk,3,41,67,56,null);
			if (bandit!=null) g.drawImage(bandit,w-59,17,53,58,null);
			g.setPaint(new GradientPaint(0,55,new Color(0,true),0,h,new Color(0xe619140f,true)));
			g.fillRect(0,55,w,h-55);
			g.setColor(new Color(0x876940));
			g.drawRect(0,0,w-1,h-1);
		} finally { g.dispose(); }
	}
}
