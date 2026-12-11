package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import java.awt.Color;

/** Three compositions on the same native stage and synthetic session data. */
public enum StudyTreatment {
	LIVING("Living Gielinor", 254, 0x122019, 0xece1bb, 0xc5c9a3, 0xc6a362),
	CHRONICLE("Adventurer’s Chronicle", 158, 0x332219, 0x35281b, 0x5c4025, 0x946c3b),
	AUTHENTIC("Old School Authentic", 167, 0x302920, 0xffe9b5, 0xd2b998, 0xffce40);

	final int sceneHeight;
	final Color background, text, muted, gold;
	private final String title;

	StudyTreatment(String title, int sceneHeight, int background, int text, int muted, int gold) {
		this.title = title;
		this.sceneHeight = sceneHeight;
		this.background = new Color(background);
		this.text = new Color(text);
		this.muted = new Color(muted);
		this.gold = new Color(gold);
	}

	@Override public String toString() { return title; }
}
