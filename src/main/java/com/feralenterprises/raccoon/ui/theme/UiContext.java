package com.feralenterprises.raccoon.ui.theme;

import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.r02.type.TextSize;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.swing.SwingUtilities;

/**
 * One instance per plugin (or simulator) holding skin, text scale, fonts and assets. Not a global singleton, so the
 * framework never mutates RuneLite's look-and-feel or UIManager defaults.
 */
public final class UiContext {
	private final FontSource fonts;
	private final AssetProvider assets;
	private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
	private final BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
	private volatile Skin skin = Skin.THEMED;
	private volatile TextScale textScale = TextScale.DEFAULT;
	private volatile boolean boldText;
	private volatile com.feralenterprises.raccoon.ui.r02.R02Look look;

	public UiContext(FontSource fonts, AssetProvider assets) {
		this.fonts = Objects.requireNonNull(fonts, "fonts");
		this.assets = Objects.requireNonNull(assets, "assets");
	}

	public Skin skin() { return skin; }
	/** The approved R02 look, when attached (null: prototype painting). Read through {@code R02Look.of(ctx)}. */
	public com.feralenterprises.raccoon.ui.r02.R02Look look() { return look; }
	/** Attach the approved look once, before any shell is built on this context. */
	public void setLook(com.feralenterprises.raccoon.ui.r02.R02Look l) {
		if (look != null && look != l) throw new IllegalStateException("the R02 look is attached once");
		look = l;
	}
	public boolean themed() { return skin == Skin.THEMED; }
	public TextScale textScale() { return textScale; }
	public boolean boldText() { return boldText; }
	public AssetProvider assets() { return assets; }
	public Palette palette() { return themed() ? (look != null ? Palette.R02 : Palette.THEMED) : Palette.STRUCTURAL; }
	public Font font(FontRole role) {
		Font font = fonts.font(role, textScale);
		return boldText && (role == FontRole.BODY || role == FontRole.SMALL) && !font.isBold()
			? font.deriveFont(font.getStyle() | Font.BOLD) : font;
	}

	/** Font metrics usable before a component is displayable (layout runs offscreen in tests). */
	public FontMetrics metrics(FontRole role) {
		return scratch.getGraphics().getFontMetrics(font(role));
	}

	public void setSkin(Skin s) { if (s != skin) { skin = s; fire(); } }
	public void setTextScale(TextScale t) { setTypography(t, boldText); }

	/** Update shared and R02 fonts together before invalidating panel layout. */
	public void setTypography(TextScale scale, boolean bold) {
		if (scale == textScale && bold == boldText) return;
		textScale = scale;
		boldText = bold;
		if (look != null) {
			look.skin.type.setSize(scale == TextScale.LARGE ? TextSize.LARGE : TextSize.DEFAULT);
			look.skin.type.setBoldText(bold);
		}
		fire();
	}

	/** Listener runs on the EDT after a skin or text change; shells revalidate and repaint their whole tree. */
	public void addChangeListener(Runnable r) { listeners.add(r); }
	public void removeChangeListener(Runnable r) { listeners.remove(r); }

	/** Registered change listeners; a disposed shell must leave this unchanged (leak check). */
	public int listenerCount() { return listeners.size(); }

	private void fire() {
		Runnable all = () -> listeners.forEach(Runnable::run);
		if (SwingUtilities.isEventDispatchThread()) all.run(); else SwingUtilities.invokeLater(all);
	}
}
