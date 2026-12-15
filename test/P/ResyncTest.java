package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.ui.asset.*;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.time.*;
import java.util.ArrayList;
import java.util.function.Consumer;
import javax.swing.*;

/** Headless atlas tests. No client, account files, simulated production fallback or window manager required. */
public final class ResyncTest {
	private static void check(boolean ok, String msg) {
		if (!ok) throw new AssertionError(msg);
	}

	private static JButton find(Container c) {
		for (Component child : c.getComponents()) {
			if ("pf-ascent-resync".equals(child.getName())) return (JButton) child;
			if (child instanceof Container) {
				JButton found = find((Container) child);
				if (found != null) return found;
			}
		}
		return null;
	}

	public static void main(String[] args) throws Exception {
		SwingUtilities.invokeAndWait(ResyncTest::run);
	}

	private static void run() {
		GoalSession.forgetForTests();
		UiContext ui = new UiContext((role, scale) -> new Font("Dialog", Font.PLAIN, 12), new AssetProvider() {
			public BufferedImage art(ArtKey k) { return null; }
			public BufferedImage nativeSprite(NativeSprite s, Runnable r) { return null; }
			public BufferedImage item(int i, int q, Runnable r) { return null; }
			public String provenance() { return "test"; }
		});
		Clock clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
		AccountScope a = AccountScope.of("live-aaaaaaaaaaaa", 1);
		FixtureSnapshot initial = FixtureSnapshot.builder(a).build();
		GoalSession session = new GoalSession(initial, clock);
		check(session.ascent() != null, "bundled planner must load");
		ArrayList<Consumer<Boolean>> requests = new ArrayList<>();
		AscentAtlas atlas = new AscentAtlas(ui, session, requests::add);
		JButton button = find(atlas);
		check(button != null && button.isVisible(), "missing resync");
		AscentState state = session.ascentState();
		state.view = new double[]{1.1, 200, 300};
		state.viewGoal = session.goal();
		state.charted = 1;
		double[] camera = state.view;
		AscentModel before = session.ascent();
		button.doClick(0);
		button.doClick(0);
		check(requests.size() == 1 && !button.isEnabled(), "duplicate in-flight request");
		requests.get(0).accept(true);
		session.snapshot(initial);
		check(session.ascent() == before && button.isEnabled(), "unchanged evidence should leave map intact");
		button.doClick(0);
		requests.get(0).accept(true);
		check(!button.isEnabled(), "stale callback released a newer request");
		requests.get(1).accept(false);
		check(button.isEnabled(), "failed request must allow retry");
		session.snapshot(FixtureSnapshot.builder(a).skill("agility",
			new SkillObservation(Evidence.count(70, Instant.EPOCH, "test"), Evidence.unavailable())).build());
		check(session.ascent() != before, "new evidence must automatically replan");
		check(session.ascentState() == state && state.view == camera && state.charted == 1, "disclosure or camera reset");
		button.doClick(0);
		atlas.dispose();
		requests.get(2).accept(true);
		check(!button.isEnabled(), "retired callback changed atlas");
		GoalSession b = new GoalSession(FixtureSnapshot.builder(AccountScope.of("live-bbbbbbbbbbbb", 2)).build(), clock);
		check(b.ascentState() != state && b.ascentState().view == null, "other account inherited view");
		GoalSession back = new GoalSession(FixtureSnapshot.builder(AccountScope.of(a.account(), 3)).build(), clock);
		check(back.ascentState() == state, "same-account view lost on rebind");
		AscentAtlas unavailable = new AscentAtlas(ui, back, cb -> false);
		find(unavailable).doClick(0);
		check(find(unavailable).isEnabled(), "rejected request must allow retry");
		unavailable.dispose();
		AscentAtlas stopped = new AscentAtlas(ui, back, cb -> { throw new IllegalStateException("client stopping"); });
		find(stopped).doClick(0);
		check(find(stopped).isEnabled(), "dispatch error left resync locked");
		stopped.dispose();
		GoalSession out = new GoalSession(FixtureSnapshot.builder(AccountScope.signedOut(4)).build(), clock);
		AscentAtlas parked = new AscentAtlas(ui, out, requests::add);
		check(!find(parked).isVisible(), "resync visible while signed out");
		find(parked).doClick(0);
		check(requests.size() == 3, "signed-out request");
		parked.dispose();
		GoalSession.forgetForTests();
		System.out.println("PASS Pathfinder resync, automatic updates and account isolation");
	}
}
