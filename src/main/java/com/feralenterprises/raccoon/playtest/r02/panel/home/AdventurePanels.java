package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityInputs;
import com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityPanels;
import com.feralenterprises.raccoon.playtest.r02.panel.files.FilesPanels;
import com.feralenterprises.raccoon.playtest.r02.panel.tools.ToolsPanels;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lane A (Adventure) single host entry point: Home, Current Activity, Feral Files and Tools. The shared owner calls this off
 * the EDT with the accepted Lane Inputs ZIP and the extracted frozen review, then installs the registrations into its
 * {@code R02Composition} on the EDT.
 */
public final class AdventurePanels {
	private AdventurePanels() { }

	public static List<RouteRegistration> bundled(java.awt.image.BufferedImage activityHero) throws IOException {
		LaneInputs lane = LaneInputs.bundled();
		HomeInputs home = HomeInputs.load(lane);
		return List.of(HomePanels.registration(home), ActivityPanels.registration(ActivityInputs.bundled(lane, activityHero)),
			FilesPanels.bundled(home), ToolsPanels.bundled(lane, home));
	}

	public static List<RouteRegistration> registrations(Path laneInputsZip, Path frozenReview) throws IOException {
		LaneInputs lane = LaneInputs.open(laneInputsZip);
		List<RouteRegistration> out = new ArrayList<>();
		HomeInputs home = HomeInputs.load(lane);
		out.add(HomePanels.registration(home));
		out.add(ActivityPanels.registration(ActivityInputs.load(lane, frozenReview)));
		out.add(FilesPanels.registration(lane, home));
		out.add(ToolsPanels.registration(lane, home, frozenReview));
		return Collections.unmodifiableList(out);
	}
}
