package com.feralenterprises.raccoon.playtest.r02.host;
import java.awt.Rectangle;
import java.util.List;
/** Audit 002 F-08: use free header space only, with one compact control when two do not fit. */
public final class BankHeaderLayout {
	private BankHeaderLayout() { }
	public static final class Placement {
		public final Rectangle outfit, prePot, compact;
		private Placement(Rectangle outfit, Rectangle prePot, Rectangle compact) { this.outfit=outfit; this.prePot=prePot; this.compact=compact; }
		public boolean none() { return outfit == null && compact == null; }
		public boolean isCompact() { return compact != null; }
		static final Placement NONE = new Placement(null,null,null);
	}
	public static Placement place(Rectangle header, Rectangle text, List<Rectangle> obstacles, int[] preferredX, int y, int height, int buttonWidth, int gap) {
		if (header == null || text == null || header.width <= 0 || height <= 0 || buttonWidth <= 0) return Placement.NONE;
		int pair = 2 * buttonWidth + gap;
		if (preferredX != null) for (int x : preferredX) {
			if (free(new Rectangle(x,y,pair,height),header,text,obstacles)) return two(x,y,height,buttonWidth,gap);
		}
		for (int x=header.x+header.width-gap-pair; x>=header.x+gap; x--)
			if (free(new Rectangle(x,y,pair,height),header,text,obstacles)) return two(x,y,height,buttonWidth,gap);
		for (int x=header.x+header.width-gap-buttonWidth; x>=header.x+gap; x--) {
			Rectangle one=new Rectangle(x,y,buttonWidth,height);
			if (free(one,header,text,obstacles)) return new Placement(null,null,one);
		}
		return Placement.NONE;
	}
	private static Placement two(int x,int y,int h,int w,int gap) {
		return new Placement(new Rectangle(x,y,w,h),new Rectangle(x+w+gap,y,w,h),null);
	}
	private static boolean free(Rectangle box,Rectangle header,Rectangle text,List<Rectangle> obstacles) {
		if (!header.contains(box)||box.intersects(text)) return false;
		if (obstacles!=null) for (Rectangle o:obstacles) if(o!=null&&box.intersects(o))return false;
		return true;
	}
}
