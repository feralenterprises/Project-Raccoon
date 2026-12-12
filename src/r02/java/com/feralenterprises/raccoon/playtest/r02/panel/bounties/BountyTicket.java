package com.feralenterprises.raccoon.playtest.r02.panel.bounties;

import com.feralenterprises.raccoon.ui.component.RButton;
import com.feralenterprises.raccoon.ui.layout.TextWrap;
import com.feralenterprises.raccoon.ui.theme.FontRole;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/** Wrap the title and verdict together at sidebar widths. Keep a single keyboard target per row. */
final class BountyTicket extends RButton {
	private final BufferedImage portrait, icon;
	private final String[] lines;
	private final Color ink;
	private final boolean featured;

	BountyTicket(UiContext ui, BufferedImage portrait, BufferedImage icon, boolean featured, Color ink, String title, String status, String action) {
		super(ui,title);
		this.portrait = portrait;
		this.icon = icon;
		this.featured = featured;
		this.ink = ink;
		lines = featured ? new String[]{title,status,action} : new String[]{title,status};
		getAccessibleContext().setAccessibleName(String.join(", ",lines));
	}

	private int side(int w) { return portrait==null ? 0 : Math.min(featured ? 76 : 35, w/3); }

	private int copy(Graphics2D g, int w, int y) {
		int start = side(w)+8;
		for (int i=0;i<lines.length;i++) {
			int x = start;
			if (i==1 && icon!=null) {
				if (g!=null) com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatUi.drawFitted(g,icon,x,y-1,14,14);
				x+=18;
			}
			Font f = context().font(i==0 ? FontRole.BODY : FontRole.SMALL);
			if (i==1) f=f.deriveFont(f.getSize2D()+1);
			if (i!=1) f = f.deriveFont(Font.BOLD, f.getSize2D()+(featured && i==0 ? 2 : 0));
			java.awt.FontMetrics fm = getFontMetrics(f);
			java.util.List<String> wrapped = TextWrap.wrap(lines[i],fm,Math.max(1,w-x-(i==2 ? 24 : 10)));
			if (i==2) {
				if (g!=null) {
					int width=Math.min(w-x-8, fm.stringWidth(lines[i])+16), height=wrapped.size()*fm.getHeight()+8;
					g.setColor(new Color(0x51412e));
					g.fillRoundRect(x,y,width,height,6,6);
					g.setColor(new Color(0x9f8052));
					g.drawRoundRect(x,y,width,height,6,6);
				}
				x+=8;
				y+=4;
			}
			for (String line : wrapped) {
				if (g!=null) {
					g.setFont(f);
					g.setColor(i==0 ? new Color(0xffebc4) : i==2 ? new Color(0xffda8f) : ink);
					g.drawString(line,x,y+fm.getAscent());
				}
				y+=fm.getHeight();
			}
			y+=i==2 ? 5 : featured ? 3 : 1;
		}
		return y;
	}

	@Override public int heightForWidth(int w) { return Math.max(side(w)+6,copy(null,w,0)+(featured ? 12 : 7)); }

	@Override protected void paintComponent(Graphics graphics) {
		Graphics2D g=(Graphics2D)graphics.create();
		try {
			int w=getWidth(), h=getHeight(), side=side(w);
			boolean hot=getModel().isRollover() || hasFocus() || isSelected();
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setPaint(new GradientPaint(0,0,new Color(hot ? 0x50422a : featured ? 0x41392a : 0x2d2822),
				w,h,new Color(0x1d1915)));
			g.fillRect(0,0,w,h);
			g.setColor(new Color(hot ? 0xd7af65 : featured ? 0x947445 : 0x534532));
			if (featured || hot) g.drawRect(0,0,w-1,h-1);
			else g.drawLine(4,h-1,w-4,h-1);
			if (portrait!=null) {
				double scale=Math.min(1,(double)side/Math.max(portrait.getWidth(),portrait.getHeight()));
				int pw=(int)(portrait.getWidth()*scale), ph=(int)(portrait.getHeight()*scale);
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g.drawImage(portrait,4+(side-pw)/2,(h-ph)/2,pw,ph,null);
			}
			copy(g,w,(h-copy(null,w,0))/2);
		} finally { g.dispose(); }
	}
}
