package com.feralenterprises.raccoon.playtest.r02.shared;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The frozen R02 review page that lane readers parse for presentation (environment styles, art map, icon slots).
 * With the private review package (development): the full page, SHA-256 pinned. Without it (every normal install):
 * the plugin's own presentation extract ({@code reference/project/frozen/presentation-extract.html}), which carries no
 * demo or account data and only images cleared for redistribution.
 */
public final class FrozenPage {
	public static final String PAGE_SHA256 = "7a299ad1d4af98e8f8a9b86a558a230667ff7845c1034a54c8d39867db996899";
	public static final String EXTRACT = "frozen/presentation-extract.html";

	private FrozenPage() { }

	/** The page text: the pinned full page under {@code frozenReview}, or the built-in extract when it is null. */
	public static String text(Path frozenReview) throws IOException {
		if (frozenReview == null) {
			byte[] b = ReferenceData.files().get(EXTRACT);
			if (b == null) throw new IOException("built-in presentation extract missing");
			return new String(b, StandardCharsets.UTF_8);
		}
		byte[] bytes = Files.readAllBytes(frozenReview.resolve("Project-Raccoon-R02.html"));
		if (!PAGE_SHA256.equals(ReferenceData.sha256(bytes))) throw new IOException("Frozen R02 review SHA-256 mismatch");
		return new String(bytes, StandardCharsets.UTF_8);
	}

	/** True for the built-in extract (no demo sample sessions or other development data). */
	public static boolean extract(Path frozenReview) { return frozenReview == null; }
}
