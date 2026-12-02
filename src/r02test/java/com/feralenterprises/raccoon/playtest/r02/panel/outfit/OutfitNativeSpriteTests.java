package com.feralenterprises.raccoon.playtest.r02.panel.outfit;
import com.feralenterprises.raccoon.playtest.r02.shared.R02Assets;
import com.feralenterprises.raccoon.ui.asset.*;
import java.awt.image.BufferedImage;
public final class OutfitNativeSpriteTests {
	public static void main(String[] args) {
		BufferedImage nativeImage = new BufferedImage(36,32,BufferedImage.TYPE_INT_ARGB);
		BufferedImage frozenImage = new BufferedImage(36,32,BufferedImage.TYPE_INT_ARGB);
		boolean[] ready = {false};
		AssetProvider live = new AssetProvider() {
			public BufferedImage art(ArtKey key) { return null; }
			public String provenance() { return "test"; }
			public BufferedImage nativeSprite(NativeSprite s,Runnable r) { return null; }
			public BufferedImage item(int id,int q,Runnable r) { return ready[0] ? nativeImage : null; }
		};
		R02Assets frozen = new R02Assets() {
			public BufferedImage art(String id) { return null; }
			public BufferedImage item(int id) { return id==9185 ? frozenImage : null; }
			public BufferedImage skillIcon(String s) { return null; }
			public BufferedImage portrait(String s) { return null; }
		};
		if (OutfitPanel.itemSprite(live,frozen,null,4151,null)!=null) throw new AssertionError("unresolved");
		if (OutfitPanel.itemSprite(live,frozen,null,9185,null)!=frozenImage) throw new AssertionError("fallback");
		ready[0]=true;
		if (OutfitPanel.itemSprite(live,frozen,null,4151,null)!=nativeImage) throw new AssertionError("native sprite");
		if (OutfitPanel.itemSprite(live,frozen,null,9185,null)!=nativeImage) throw new AssertionError("native priority");
		if (OutfitPanel.itemSprite(live,frozen,null,0,null)!=null) throw new AssertionError("empty");
		System.out.println("OutfitNativeSpriteTests: 5 passed");
	}
}
