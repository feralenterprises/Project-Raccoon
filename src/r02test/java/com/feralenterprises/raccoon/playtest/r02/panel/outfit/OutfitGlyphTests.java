package com.feralenterprises.raccoon.playtest.r02.panel.outfit;

import java.awt.Font;

/** NATIVE-AUDIT-002 F-13, Outfitter lane only: the wiki-source mark never depends on a glyph the font cannot draw. */
public final class OutfitGlyphTests {
	private static int passed, failed;
	private static void check(String name, boolean ok) { if (ok) passed++; else { failed++; System.out.println("FAIL " + name); } }

	public static void main(String[] args) throws Exception {
		Font cannot = new Font(Font.DIALOG, Font.PLAIN, 12) {
			@Override public boolean canDisplay(char c) { return c != '\u2197' && super.canDisplay(c); }
		};
		Font can = new Font(Font.DIALOG, Font.PLAIN, 12) {
			@Override public boolean canDisplay(char c) { return true; }
		};
		check("a font without the arrow gets the chevron (owner native)", " \u203a".equals(CombatUi.sourceMark(cannot)));
		check("a font with the arrow keeps it", " \u2197".equals(CombatUi.sourceMark(can)));
		check("no font: the chevron", " \u203a".equals(CombatUi.sourceMark(null)));
		String src = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
			"src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/outfit/CombatUi.java")), java.nio.charset.StandardCharsets.UTF_8);
		check("source: the arrow is only drawn through sourceMark", !src.contains("label + \" \u2197\""));
		System.out.println("OutfitGlyphTests: " + passed + " passed, " + failed + " failed");
		if (failed > 0) System.exit(1);
	}
}
