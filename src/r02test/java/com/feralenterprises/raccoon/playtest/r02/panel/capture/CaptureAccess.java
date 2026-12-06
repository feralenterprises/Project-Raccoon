package com.feralenterprises.raccoon.playtest.r02.panel.capture;

import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** P0-01 test access: the Account Capture model over the frozen ten source ids (synthetic names, no lane inputs). */
public final class CaptureAccess {
	private CaptureAccess() { }

	public static final String[] SOURCES = {"skills", "equipment", "inventory", "bank", "mode", "slayer", "collection", "quests", "diaries", "kills"};

	private static CaptureInputs inputs() {
		List<CaptureInputs.Source> src = new ArrayList<>();
		for (String id : SOURCES) src.add(new CaptureInputs.Source(id, id, "Help for " + id + ".", null));
		return CaptureInputs.synthetic(src);
	}

	public static RouteRegistration registration() { return CapturePanels.registration(inputs()); }

	/** source id -> row label (Verified, Saved, Pending, Incomplete, Unavailable). */
	public static Map<String, String> states(FixtureSnapshot s) {
		Map<String, String> m = new LinkedHashMap<>();
		for (CaptureModel.Row r : CaptureModel.of(s, inputs()).rows) m.put(r.source.id, r.state.label);
		return m;
	}

	/** {count, identity, summary, intro, guidance, footer-mode, legend}. */
	public static String[] texts(FixtureSnapshot s) {
		CaptureModel m = CaptureModel.of(s, inputs());
		return new String[] {m.count, m.identity, m.summary, m.intro, String.valueOf(m.guidance()), m.live ? "Live" : "Offline preview", m.legend};
	}
}
