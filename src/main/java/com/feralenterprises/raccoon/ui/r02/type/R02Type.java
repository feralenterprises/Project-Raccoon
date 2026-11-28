package com.feralenterprises.raccoon.ui.r02.type;

import com.feralenterprises.raccoon.ui.r02.paint.TextFx;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Approved typography: Georgia (display) and Arial (body) where installed, then metric-compatible fallbacks, then
 * Java's logical fonts. Nothing proprietary is bundled; an approved OFL fallback (static instances, never variable
 * fonts) can be registered at startup with {@link #register}. One instance per plugin: text size and weight are
 * user settings.
 */
public final class R02Type {
	public static final List<String> DISPLAY_CHAIN = Collections.unmodifiableList(Arrays.asList("Georgia", "Gelasio R02", "Gelasio", Font.SERIF));
	public static final List<String> BODY_CHAIN = Collections.unmodifiableList(Arrays.asList("Arial", "Liberation Sans", "Arimo", Font.SANS_SERIF));

	private final List<String> displayChain, bodyChain;
	private final Set<String> installed = ConcurrentHashMap.newKeySet();
	private final Map<String, Font> fonts = new ConcurrentHashMap<>();
	private final BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
	private volatile TextSize size = TextSize.DEFAULT;
	private volatile boolean bold;

	public R02Type() { this(DISPLAY_CHAIN, BODY_CHAIN); }

	/** Explicit family chains (tests reproducing a reference environment, or an approved substitute policy). */
	public R02Type(List<String> displayChain, List<String> bodyChain) {
		this.displayChain = Collections.unmodifiableList(displayChain);
		this.bodyChain = Collections.unmodifiableList(bodyChain);
		installed.addAll(new HashSet<>(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames())));
	}

	/** Registers a bundled font (for example the approved static Gelasio instances); returns its family name. */
	public String register(InputStream ttf) throws IOException {
		try {
			Font f = Font.createFont(Font.TRUETYPE_FONT, ttf);
			GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(f);
			installed.add(f.getFamily());
			fonts.clear();
			return f.getFamily();
		} catch (FontFormatException e) {
			throw new IOException(e);
		}
	}

	public TextSize size() { return size; }
	public void setSize(TextSize s) { size = s; }
	/** Settings "Text weight: Bold": scalable roles become bold. */
	public boolean boldText() { return bold; }
	public void setBoldText(boolean b) { bold = b; }

	public String family(TypeRole.Family f) {
		for (String name : f == TypeRole.Family.DISPLAY ? displayChain : bodyChain)
			if (installed.contains(name) || name.equals(Font.SERIF) || name.equals(Font.SANS_SERIF)) return name;
		return f == TypeRole.Family.DISPLAY ? Font.SERIF : Font.SANS_SERIF;
	}

	/** The px size of a role under the current text size. */
	public int px(TypeRole r) { return px(r, size); }

	public int px(TypeRole r, TextSize s) { return r.scales ? s.scaled(r.size) : r.size; }

	/** The font of a role, with letter-spacing applied as tracking. */
	public Font font(TypeRole r) { return font(r, size); }

	/** The font of a role at an explicit text size. */
	public Font font(TypeRole r, TextSize s) {
		int px = px(r, s);
		boolean b = r.bold || (bold && r.scales);
		String fam = family(r.family);
		return fonts.computeIfAbsent(fam + "|" + r + "|" + px + "|" + b, k -> {
			Font f = new Font(fam, b ? Font.BOLD : Font.PLAIN, 1).deriveFont((float) px);
			return TextFx.tracked(f, r.letterSpacing);
		});
	}

	public FontMetrics metrics(TypeRole r) { return scratch.getGraphics().getFontMetrics(font(r)); }

	/** Line height in px: the role's ratio, or the font's natural height. */
	public int lineHeight(TypeRole r) {
		return r.lineHeight > 0 ? Math.round(px(r) * r.lineHeight) : metrics(r).getHeight();
	}
}
