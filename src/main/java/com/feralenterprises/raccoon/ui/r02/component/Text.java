package com.feralenterprises.raccoon.ui.r02.component;

import com.feralenterprises.raccoon.ui.r02.R02Skin;
import java.awt.FontMetrics;
import java.util.ArrayList;
import java.util.List;

/** Shared text helpers for the R02 components. */
final class Text {
	private Text() { }

	/** Greedy word wrap; words wider than the line break by character so text never clips. */
	static List<String> wrap(String text, FontMetrics fm, int width) {
		List<String> out = new ArrayList<>();
		if (text == null || text.isEmpty()) return out;
		StringBuilder cur = new StringBuilder();
		for (String word : text.split(" ")) {
			String cand = cur.length() == 0 ? word : cur + " " + word;
			if (fm.stringWidth(cand) <= width) { cur.setLength(0); cur.append(cand); continue; }
			if (cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); }
			for (char ch : word.toCharArray()) {
				if (cur.length() > 0 && fm.stringWidth(cur.toString() + ch) > width) { out.add(cur.toString()); cur.setLength(0); }
				cur.append(ch);
			}
		}
		if (cur.length() > 0) out.add(cur.toString());
		return out;
	}

	/** True once every texture of a style has decoded (cache key component: placeholder renders are replaced). */
	static boolean ready(R02Skin skin, List<String> assets) {
		for (String a : assets) if (skin.image(a) == null) return false; // bundled art, or native game sprites once loaded
		return true;
	}
}
