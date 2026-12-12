package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Coverage;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Knowledge;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Node;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.St;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.AscentModel.Track;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;

/**
 * The Ascent (approved Pathfinder atlas) on real planner output: elevation, tracks, suggestion, previews through the
 * planner, account isolation, sign-out, branch focus and return, personal leads, ledger search and reveal, the
 * sidebar's reserved footer at 225 and 242 px, and no overlapping waypoints. Pass a directory to save review renders;
 * set {@code -Dascent.sprites=DIR} to paint them with review sprites (never committed).
 */
public final class AscentTests {
	private static final Instant T0 = Instant.parse("2026-12-06T18:00:00Z");
	private static final String SRC = "Ascent test";
	private static final String DT2 = "DESERT_TREASURE_II", OSF = "ONE_SMALL_FAVOUR";
	private static int pass, fail;

	/**
	 * Every check drives Swing components, so the whole run happens on the event thread, as Swing requires. Run from
	 * the main thread, the atlas's own deferred work (scroll restores, sprite repaints) could lay out the same
	 * components at the same moment and fail at random.
	 */
	public static void main(String[] args) throws Exception {
		Exception[] failed = new Exception[1];
		javax.swing.SwingUtilities.invokeAndWait(() -> {
			try { run(args); } catch (Exception e) { failed[0] = e; }
		});
		if (failed[0] != null) throw failed[0];
		System.out.println(pass + " Ascent checks passed, " + fail + " failed.");
		System.exit(fail > 0 ? 1 : 0);
	}

	static void run(String[] args) throws Exception {
		Path out = args.length > 0 ? Paths.get(args[0]) : null;
		if (out != null) Files.createDirectories(out);
		UiContext ui = new UiContext(new DefaultFontSource(), assets(System.getProperty("ascent.sprites")));
		Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
		Knowledge k = Knowledge.bundled();
		AscentState.clearLeadsForTests();

		// ---------- model on real planner output
		for (String acct : new String[]{"fresh", "mid", "late"}) {
			GoalSession s = session(acct, clock);
			s.setGoal(DT2);
			AscentModel m = s.ascent();
			// Owner live audit 2026-12-12: the ledger chips count what the sidebar sections that open them count.
			List<AscentModel.Record> ledger = m.ledger(Integer.MAX_VALUE);
			long reachChip = ledger.stream().filter(r -> AscentModel.matches(r, AscentModel.Filter.REACH)).count();
			long unknownChip = ledger.stream().filter(r -> AscentModel.matches(r, AscentModel.Filter.UNKNOWN)).count();
			int reachSection = m.legs.isEmpty() ? 0 : m.legs.get(0).size();
			long checkingSection = m.needsChecking().size()
				+ (m.goalId != null && m.node(m.goalId).st() == AscentModel.St.UNKNOWN && ledger.stream().anyMatch(r -> r.id.equals(m.goalId)) ? 1 : 0);
			check("LEDGER-1 " + acct + ": Within reach chip equals the sidebar's Within reach waypoints", reachChip == reachSection);
			check("LEDGER-2 " + acct + ": Unverified chip equals the sidebar's Needs checking waypoints", unknownChip == checkingSection);
			Set<String> placed = new HashSet<>(m.done);
			int count = m.done.size();
			for (List<String> l : m.legs) { placed.addAll(l); count += l.size(); }
			int wps = 0;
			for (String x : m.closure) if (AscentModel.WAYPOINT.contains(m.node(x).kind) && !x.equals(m.goalId)) wps++;
			check("MODEL-1 " + acct + ": every waypoint in the requirement tree is placed exactly once", count == placed.size() && placed.size() == wps);
			Set<String> skills = new HashSet<>();
			boolean oneTrack = true;
			for (Track t : m.skills) oneTrack &= skills.add(t.skill);
			check("MODEL-2 " + acct + ": one training track per skill", oneTrack && !m.skills.isEmpty() || "late".equals(acct));
			boolean sugOk = m.suggestion == null || (m.track(m.suggestion) != null ? !m.track(m.suggestion).locked() : m.node(m.suggestion).st() == St.READY && m.legOf(m.suggestion) == 0);
			check("MODEL-3 " + acct + ": the suggestion is the planner's own within-reach step", sugOk && (m.suggestion != null || m.summitReached()));
			boolean leg0Ready = true;
			for (String x : m.legs.isEmpty() ? new ArrayList<String>() : m.legs.get(0)) leg0Ready &= m.node(x).st() != St.DONE;
			boolean elevation = true;
			for (int i = 1; i < m.legs.size(); i++) for (String x : m.legs.get(i)) {
				int below = -1;
				for (String r : m.node(x).requires) { Node rn = m.node(r); if (rn != null && AscentModel.WAYPOINT.contains(rn.kind)) below = Math.max(below, m.legOf(r)); }
				elevation &= below < i;
			}
			check("MODEL-4 " + acct + ": a waypoint never sits at or below one of its own open start requirements", leg0Ready && elevation);
			boolean statusesFromPlan = true;
			for (Node n : m.nodes.values()) statusesFromPlan &= !n.preview;
			check("MODEL-5 " + acct + ": without previews nothing is marked as preview and every status is the planner's", statusesFromPlan && !m.anyPreview);
		}
		GoalSession mid = session("mid", clock);
		mid.setGoal(DT2);
		AscentModel mm = mid.ascent();
		int unknownQuests = 0;
		for (String x : mm.closure) if ("QUEST".equals(mm.node(x).kind) && mm.node(x).st() == St.UNKNOWN) unknownQuests++;
		check("EVID-1 an incomplete quest list leaves unobserved quests unknown, never missing or complete", unknownQuests > 0);
		boolean fogOk = true;
		for (AscentModel.Record r : mm.ledger(0)) if ("wp".equals(r.type)) fogOk &= r.cloud == (r.leg > 0);
		check("LEDGER-1 the ledger lists every waypoint, marking what is still in cloud", fogOk && !mm.ledger(0).isEmpty());

		// ---------- previews through the real planner
		GoalSession late = session("late", clock);
		late.setGoal(DT2);
		AscentModel l0 = late.ascent();
		Track agility = l0.tracks.get("AGILITY");
		Node sotn = l0.node("quest:SECRETS_OF_THE_NORTH");
		String beforeSotn = sotn == null ? null : sotn.status;
		int beforeLegs = l0.summitLegs;
		Map<String, String> before = statuses(l0);
		check("PV-0 late account: Secrets of the North waits on Agility", agility != null && !agility.done && sotn != null && sotn.st() == St.BLOCKED);
		late.preview("AGILITY", agility == null ? 70 : agility.target);
		AscentModel l1 = late.ascent();
		Node sotn1 = l1.node("quest:SECRETS_OF_THE_NORTH");
		check("PV-1 a preview re-plans through the planner and marks what changed as preview", l1.anyPreview && sotn1 != null && sotn1.st() == St.READY && sotn1.preview
			&& l1.legOf(sotn1.id) == 0 && l1.summitLegs < beforeLegs);
		check("PV-2 the preview is labelled on the track, never as real progress", l1.tracks.get("AGILITY").preview && l1.tracks.get("AGILITY").previewLevel > 0);
		late.preview("AGILITY", 0);
		AscentModel l2 = late.ascent();
		check("PV-3 clearing the preview restores every status exactly", statuses(l2).equals(before) && !l2.anyPreview && beforeSotn.equals(l2.node("quest:SECRETS_OF_THE_NORTH").status));

		// ---------- account isolation and sign-out
		GoalSession iso = session("mid", clock);
		iso.setGoal(DT2);
		iso.ascentState().selected = iso.ascent().legs.get(0).get(0);
		String isoGoal = iso.ascent().goalId;
		iso.ascentState().setLead(isoGoal, iso.ascent().legs.get(0).get(0));
		iso.preview("HERBLORE", 70);
		iso.snapshot(GoalMapTests.freshSnapshot());
		check("ISO-1 another account starts clean: no selection, focus or previews carried over", iso.ascentState().selected == null && iso.ascentState().previews.isEmpty()
			&& iso.ascentState().focus == null && !iso.ascent().anyPreview);
		check("ISO-2 personal leads are per account: the other account has none", iso.ascentState().lead(isoGoal) == null);
		iso.snapshot(midSnapshot());
		check("ISO-3 the original account's lead returns with it (in memory, keyed by account)", iso.ascentState().lead(isoGoal) != null);
		iso.snapshot(FixtureSnapshot.builder(AccountScope.signedOut(2)).build());
		check("ISO-4 signed out shows no plan: no previous or sample account data", iso.ascent() == null && !iso.signedIn());
		AscentSidebar out0 = new AscentSidebar(ui, iso, (a, b) -> { });
		check("ISO-5 the signed-out sidebar asks to sign in", textOf(out0).contains("Sign in"));

		// ---------- the climb survives a log-out (every scope change rebuilds the Pathfinder page and its session)
		{
			GoalSession.forgetForTests();
			GoalSession kept = new GoalSession(midSnapshot(), clock);
			kept.setGoal(DT2);
			String pick = kept.ascent().legs.get(0).get(0);
			kept.ascentState().selected = pick;
			kept.ascentState().tab = AscentState.Tab.LEDGER;
			kept.ascentState().filter = AscentModel.Filter.SUPPLIES;
			kept.ascentState().view = new double[]{1.3, 500, 800};
			kept.ascentState().viewGoal = kept.ascent().goalId;
			kept.preview("HERBLORE", 70);
			GoalSession loggedOut = new GoalSession(FixtureSnapshot.builder(AccountScope.signedOut(3)).build(), clock);
			check("KEEP-1 signed out after a log-out: a fresh page shows nothing, not the saved climb", loggedOut.ascent() == null && loggedOut.ascentState().selected == null && loggedOut.ascentState().previews.isEmpty());
			GoalSession other = new GoalSession(GoalMapTests.freshSnapshot(), clock);
			check("KEEP-2 another account logging in gets its own clean climb (default destination, nothing selected)",
				GoalSession.DEFAULT_GOAL.equals(other.goal()) && other.ascentState().selected == null && other.ascentState().previews.isEmpty() && other.ascentState().view == null);
			GoalSession back = new GoalSession(midSnapshot(), clock);
			AscentState bs = back.ascentState();
			check("KEEP-3 logging back in restores the destination, selection, journal tab, ledger filter, previews and map view",
				DT2.equals(back.goal()) && pick.equals(bs.selected) && bs.tab == AscentState.Tab.LEDGER && bs.filter == AscentModel.Filter.SUPPLIES
				&& Integer.valueOf(70).equals(bs.previews.get("HERBLORE")) && bs.view != null && bs.view[0] == 1.3 && back.ascent().anyPreview);
			back.back();
			check("KEEP-4 destination history survives too (Back returns to the earlier destination)", GoalSession.DEFAULT_GOAL.equals(back.goal()));
			GoalSession.forgetForTests();
			GoalSession restarted = new GoalSession(midSnapshot(), clock);
			check("KEEP-5 the saved climb lives in this client run's memory only (a restart starts clean)", GoalSession.DEFAULT_GOAL.equals(restarted.goal()) && restarted.ascentState().selected == null);
GoalSession.forgetForTests();
		}

		// ---------- destination picker: a tree, completed goals hidden, search still finds them
		GoalSession pk = session("late", clock);
		Map<String, String> rd = pk.readiness();
		String doneId = null, doneName = null;
		for (Map<String, Object> g : pk.goals()) if ("DONE".equals(rd.get(String.valueOf(g.get("id"))))) { doneId = String.valueOf(g.get("id")); doneName = String.valueOf(g.get("name")); break; }
		javax.swing.tree.DefaultMutableTreeNode tree = GoalPicker.tree(pk, "");
		Set<String> inTree = new HashSet<>();
		Set<String> groups = new HashSet<>();
		java.util.Enumeration<?> en = tree.preorderEnumeration();
		while (en.hasMoreElements()) { GoalPicker.Entry e = (GoalPicker.Entry) ((javax.swing.tree.DefaultMutableTreeNode) en.nextElement()).getUserObject(); if (e.group()) groups.add(e.label); else inTree.add(e.id); }
		boolean anyDone = false;
		for (String id : inTree) anyDone |= "DONE".equals(rd.get(id));
		check("PICK-1 completed goals are not in the destination tree", doneId != null && !anyDone && !inTree.contains(doneId));
		check("PICK-2 the tree is grouped: collections, quests by difficulty, diaries by region", groups.contains("Collections") && groups.contains("Grandmaster quests")
			&& groups.contains("Achievement diaries") && groups.contains("Ardougne"));
		javax.swing.tree.DefaultMutableTreeNode found = GoalPicker.tree(pk, doneName);
		boolean foundDone = false;
		en = found.preorderEnumeration();
		while (en.hasMoreElements()) { GoalPicker.Entry e = (GoalPicker.Entry) ((javax.swing.tree.DefaultMutableTreeNode) en.nextElement()).getUserObject(); foundDone |= doneId.equals(e.id) && "done".equals(e.tag); }
		check("PICK-3 searching still finds a completed goal, marked done", foundDone);
		boolean flatClean = true;
		for (GoalPicker.Choice c : GoalPicker.choices(pk)) flatClean &= !c.text.endsWith("— done");
		check("PICK-4 the flat choice list carries no completed goals either", flatClean);

		// ---------- sidebar: reserved footer at TPT widths
		for (int w : new int[]{225, 242}) {
			GoalSession sb = session("mid", clock);
			sb.setGoal(DT2);
			String[] opened = {null};
			AscentSidebar bar = new AscentSidebar(ui, sb, (id, f) -> opened[0] = id == null ? "@map" : id);
			bar.setSize(w, 640);
			GoalMapTests.layoutDeep(bar);
			java.awt.Rectangle sc = bar.scrollPane().getBounds(), ft = bar.footer().getBounds();
			check("SB-1 " + w + " px: Open full map sits in its own footer below the scrolling list", ft.y >= sc.y + sc.height && ft.height > 20
				&& PathfinderPanel.find(bar.footer(), "pf-ascent-open") != null && PathfinderPanel.find(bar.scrollPane(), "pf-ascent-open") == null);
			check("SB-2 " + w + " px: nothing overflows sideways", GoalMapTests.fitsWidth(bar, w));
			check("SB-3 " + w + " px: the next useful action comes first", PathfinderPanel.find(bar, "pf-ascent-sb-next") != null);
			String target = sb.ascent().legs.get(0).get(0);
			javax.swing.JComponent row = PathfinderPanel.find(bar, "pf-ascent-sb-" + target);
			if (row != null) for (java.awt.event.MouseListener l : row.getMouseListeners()) l.mouseClicked(new java.awt.event.MouseEvent(row, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, 3, 3, 1, false, java.awt.event.MouseEvent.BUTTON1));
			bar.rebuild();
			check("SB-4 " + w + " px: choosing a row selects it for the atlas too", target.equals(sb.ascentState().selected) && PathfinderPanel.find(bar, "pf-ascent-sb-selected") != null);
			if (out != null) save(renderSidebar(bar, w, 640), out.resolve("sidebar-" + (w + 38) + ".png"));
		}

		// ---------- atlas: interactions
		GoalSession as = session("mid", clock);
		as.setGoal(DT2);
		AscentAtlas atlas = new AscentAtlas(ui, as);
		atlas.layoutAt(1440, 900);
		if (out != null) save(render(atlas), out.resolve("01-mid-default.png"));
		AscentModel am = as.ascent();
		String ready = am.legs.get(0).get(0);
		atlas.go(ready, null);
		check("ATLAS-1 choosing a waypoint opens its journal and selects it everywhere", ready.equals(as.ascentState().selected) && as.ascentState().tab == AscentState.Tab.WAYPOINT);
		{
			// The live window animates the ember route and campfire every 80 ms. Paint the canvas at many
			// animation phases (and with the route highlighted) so a drawing error that only appears once the
			// timer has ticked - such as a negative dash phase - can never again freeze the atlas.
			AscentCanvas cv = atlas.canvas();
			BufferedImage frame = new BufferedImage(cv.getWidth(), cv.getHeight(), BufferedImage.TYPE_INT_RGB);
			for (int tick = 0; tick < 240; tick++) {
				cv.phase = tick * 1.4;
				java.awt.Graphics2D g = frame.createGraphics();
				cv.paint(g);
				g.dispose();
			}
			check("ATLAS-2 the animated atlas paints cleanly for 240 timer ticks (" + cv.firstPaintFailure + ")", cv.firstPaintFailure == null);
		}
		if (out != null) save(render(atlas), out.resolve("02-mid-ready-journal.png"));
		String blocked = null;
		for (int i = 1; i < am.legs.size() && blocked == null; i++) for (String x : am.legs.get(i)) if (am.node(x).st() == St.BLOCKED) { blocked = x; break; }
		if (blocked != null) {
			atlas.go(blocked, null);
			if (out != null) save(render(atlas), out.resolve("03-mid-blocked-journal.png"));
		}
		// focus and return
		atlas.goCamp();
		atlas.go(ready, null);
		AscentCanvas cv = atlas.canvas();
		double[] cam = {cv.tx, cv.ty, cv.k};
		Integer charted = as.ascentState().charted;
		String focusOn = blocked != null ? blocked : ready;
		atlas.focus(focusOn);
		check("FOCUS-1 focusing a branch shows its banner and reveals its legs", atlas.focusBar().isVisible() && as.ascentState().focus != null
			&& as.ascentState().charted >= Math.max(0, am.legOf(focusOn)));
		if (out != null) save(render(atlas), out.resolve("04-branch-focus.png"));
		atlas.unfocus();
		check("FOCUS-2 returning restores the camera, selection and disclosure exactly", Math.abs(cv.tx - cam[0]) < 0.5 && Math.abs(cv.ty - cam[1]) < 0.5
			&& Math.abs(cv.k - cam[2]) < 1e-9 && ready.equals(as.ascentState().selected) && java.util.Objects.equals(charted, as.ascentState().charted) && as.ascentState().focus == null);
		// lead
		String sug = am.suggestion;
		AscentState.clearLeadsForTests();
		atlas.lead(ready);
		check("LEAD-1 a personal lead never replaces the planner's suggestion", ready.equals(as.ascentState().lead(am.goalId)) && java.util.Objects.equals(sug, as.ascent().suggestion));
		atlas.tab(AscentState.Tab.EXPEDITION);
		if (out != null) save(render(atlas), out.resolve("05-personal-lead.png"));
		atlas.lead(null);
		check("LEAD-2 the lead can be cleared", as.ascentState().lead(am.goalId) == null);
		// ledger: search a hidden record and reveal it
		String hidden = null;
		for (int i = Math.max(1, as.ascentState().charted(am.legs.size()) + 1); i < am.legs.size() && hidden == null; i++) if (!am.legs.get(i).isEmpty()) hidden = am.legs.get(i).get(0);
		atlas.tab(AscentState.Tab.LEDGER);
		if (hidden != null) {
			String q = am.node(hidden).label.substring(0, Math.min(8, am.node(hidden).label.length()));
			atlas.search().setText(q);
			atlas.layoutAt(1440, 900);
			check("LEDGER-2 searching filters the ledger as you type", q.equals(as.ascentState().query));
			if (out != null) save(render(atlas), out.resolve("06-ledger-search.png"));
			int legBefore = as.ascentState().charted(am.legs.size());
			atlas.go(hidden, "lg");
			check("LEDGER-3 choosing a record in cloud scouts ahead and reveals it on the map", as.ascentState().charted(am.legs.size()) > legBefore
				&& atlas.atlasLayout().at(hidden) != null);
			atlas.back("lg");
			check("LEDGER-4 Back to the ledger keeps the search", as.ascentState().tab == AscentState.Tab.LEDGER && q.equals(atlas.search().getText()));
			atlas.search().setText("");
		}
		// overlaps with everything revealed
		for (String acct : new String[]{"fresh", "mid", "late"}) for (String goal : new String[]{DT2, OSF}) for (int w : new int[]{1440, 1920, 960}) {
			GoalSession os = session(acct, clock);
			os.setGoal(goal);
			AscentAtlas oa = new AscentAtlas(ui, os);
			oa.layoutAt(w, 900);
			os.ascentState().charted = 99;
			os.ascentState().road = true;
			os.ascentState().expanded.add("train");
			for (int i = 0; i < os.ascent().legs.size(); i++) os.ascentState().expanded.add(String.valueOf(i));
			oa.layoutAt(w, 900);
			oa.canvas().k = 0.42;
			oa.canvas().paint(new BufferedImage(w, 900, BufferedImage.TYPE_INT_RGB).createGraphics());
			List<String> bad = overlaps(oa);
			check("OVERLAP " + acct + " " + goal + " " + w + " px: no waypoint, track or seal overlaps another" + (bad.isEmpty() ? "" : " " + bad), bad.isEmpty());
			oa.dispose();
		}
		// review renders: fresh, full climb, late preview, One Small Favour
		if (out != null) {
			GoalSession fr = session("fresh", clock);
			fr.setGoal(DT2);
			AscentAtlas fa = new AscentAtlas(ui, fr);
			fa.layoutAt(1440, 900);
			save(render(fa), out.resolve("07-fresh-default.png"));
			fa.scout(true);
			save(render(fa), out.resolve("08-fresh-whole-climb.png"));
			GoalSession lt = session("late", clock);
			lt.setGoal(DT2);
			AscentAtlas la = new AscentAtlas(ui, lt);
			la.layoutAt(1440, 900);
			save(render(la), out.resolve("09-late-default.png"));
			la.go("skillset:AGILITY", null);
			lt.preview("AGILITY", lt.ascent().tracks.get("AGILITY").target);
			la.layoutAt(1440, 900);
			la.go("quest:SECRETS_OF_THE_NORTH", null);
			save(render(la), out.resolve("10-late-agility-preview.png"));
			for (String acct : new String[]{"fresh", "mid", "late"}) {
				GoalSession o = session(acct, clock);
				o.setGoal(OSF);
				AscentAtlas oa = new AscentAtlas(ui, o);
				oa.layoutAt(1440, 900);
				save(render(oa), out.resolve("11-osf-" + acct + ".png"));
			}
			GoalSession gm = session("mid", clock);
			AscentAtlas ga = new AscentAtlas(ui, gm);
			ga.layoutAt(1440, 900);
			save(render(ga), out.resolve("12-grandmasters-mid.png"));
			atlas.layoutAt(960, 760);
			save(render(atlas), out.resolve("13-mid-960.png"));
		}
		{
			// TAB-1: whatever the window width and however long the selected waypoint's name, all three journal
			// tabs stay on one visible row inside the journal (the Ledger tab used to wrap out of sight).
			GoalSession ts = session("mid", clock);
			ts.setGoal(DT2);
			AscentAtlas ta = new AscentAtlas(ui, ts);
			String longest = null;
			for (java.util.List<String> leg : ts.ascent().legs) for (String x : leg) if (longest == null || ts.ascent().name(x).length() > ts.ascent().name(longest).length()) longest = x;
			ta.layoutAt(1440, 900);
			ta.go(longest, null);
			for (int[] sz : new int[][]{{1920, 1000}, {1440, 900}, {1100, 760}, {900, 640}, {760, 560}}) {
				ta.layoutAt(sz[0], sz[1]);
				boolean ok = true;
				for (String t : new String[]{"expedition", "waypoint", "ledger"}) {
					javax.swing.JComponent tab = PathfinderPanel.find(ta, "pf-ascent-tab-" + t);
					java.awt.Container row = tab.getParent();
					java.awt.Rectangle r = tab.getBounds();
					if (!tab.isShowing() && !tab.isVisible() || r.width < 24 || r.height < 18 || r.x < 0 || r.x + r.width > row.getWidth() || r.y < 0 || r.y + r.height > row.getHeight()) ok = false;
				}
				check("TAB-1 " + sz[0] + "x" + sz[1] + ": Expedition, waypoint and Ledger tabs all visible on one row (" + ts.ascent().name(longest) + ")", ok);
			}
		}
	}

	// ---------------------------------------------------------------- helpers

	static GoalSession session(String acct, Clock clock) {
		FixtureSnapshot s = "fresh".equals(acct) ? GoalMapTests.freshSnapshot() : "mid".equals(acct) ? midSnapshot() : lateSnapshot();
		GoalSession.forgetForTests();   // each check starts from a new client run; KEEP-* covers the memory itself
		return new GoalSession(s, clock);
	}

	/** The shared mid-game fixture (partial quest list: unobserved quests stay unknown). */
	static FixtureSnapshot midSnapshot() { return GoalMapTests.midSnapshot(ContainerState.CURRENT); }

	/** Late game: every quest done except Desert Treasure II and Secrets of the North; strong levels, Agility 66. */
	static FixtureSnapshot lateSnapshot() {
		FixtureSnapshot.Builder b = FixtureSnapshot.builder(AccountScope.of("live-late", 1));
		String[] skills = {"attack", "defence", "strength", "hitpoints", "ranged", "prayer", "magic", "cooking", "woodcutting", "fletching", "fishing",
			"firemaking", "crafting", "smithing", "mining", "herblore", "agility", "thieving", "slayer", "farming", "runecraft", "hunter", "construction", "sailing"};
		for (String s : skills) {
			int lv = "agility".equals(s) ? 66 : "sailing".equals(s) ? 1 : 85;
			b.skill(s, new SkillObservation(Evidence.verified(lv, T0, SRC), Evidence.verified(com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.GoalPlanner.xpForLevel(lv), T0, SRC)));
		}
		Knowledge k;
		try { k = Knowledge.bundled(); } catch (Exception e) { throw new IllegalStateException(e); }
		Set<String> open = new HashSet<>(java.util.Arrays.asList("DESERT_TREASURE_II", "SECRETS_OF_THE_NORTH"));
		int qp = 0;
		for (Knowledge.Node n : k.nodes.values()) {
			if (!(n.isQuest() || n.isMiniquest()) || n.name.contains(" - ") && !n.id.equals("DESERT_TREASURE_II")) continue;
			boolean o = open.contains(n.id);
			b.quest(n.name, Evidence.verified(o ? QuestState.NOT_STARTED : QuestState.COMPLETE, T0, SRC));
			if (!o) qp += n.questPointReward;
		}
		b.questCoverage(Evidence.verified(Coverage.COMPLETE, T0, SRC));
		b.questPoints(Evidence.verified(qp, T0, SRC));
		b.container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, T0, SRC, new LinkedHashMap<>()));
		b.container(new ContainerObservation(Container.INVENTORY, ContainerState.CURRENT, T0, SRC, new LinkedHashMap<>()));
		b.container(new ContainerObservation(Container.EQUIPMENT, ContainerState.CURRENT, T0, SRC, new LinkedHashMap<>()));
		return b.build();
	}

	static Map<String, String> statuses(AscentModel m) {
		Map<String, String> out = new HashMap<>();
		for (Node n : m.nodes.values()) out.put(n.id, n.status);
		return out;
	}

	static String textOf(java.awt.Container c) {
		StringBuilder sb = new StringBuilder();
		for (java.awt.Component ch : GoalMapTests.allComponents(c)) if (ch instanceof javax.swing.JComponent) {
			String n = ((javax.swing.JComponent) ch).getAccessibleContext().getAccessibleName();
			if (n != null) sb.append(n).append('\n');
		}
		return sb.toString();
	}

	/** Pairwise overlap of every drawn waypoint, track, seal and summit (their hit areas). */
	static List<String> overlaps(AscentAtlas a) throws Exception {
		java.lang.reflect.Field f = AscentCanvas.class.getDeclaredField("hits");
		f.setAccessible(true);
		@SuppressWarnings("unchecked")
		List<AscentCanvas.Hit> hits = (List<AscentCanvas.Hit>) f.get(a.canvas());
		List<AscentCanvas.Hit> nodes = new ArrayList<>();
		for (AscentCanvas.Hit h : hits) if (h.kind == AscentCanvas.Hit.Kind.NODE || h.kind == AscentCanvas.Hit.Kind.MORE) nodes.add(h);
		List<String> bad = new ArrayList<>();
		for (int i = 0; i < nodes.size(); i++) for (int j = i + 1; j < nodes.size(); j++) {
			Rectangle2D x = nodes.get(i).world, y = nodes.get(j).world;
			Rectangle2D in = x.createIntersection(y);
			if (in.getWidth() > 3 && in.getHeight() > 3 && !java.util.Objects.equals(nodes.get(i).id, nodes.get(j).id)) bad.add(nodes.get(i).id + " × " + nodes.get(j).id);
		}
		return bad;
	}

	static BufferedImage render(AscentAtlas a) {
		// Headless: run the layout pass a window would run after an interaction, then paint.
		for (int i = 0; i < 3; i++) settle(a);
		BufferedImage img = new BufferedImage(a.getWidth(), a.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		a.printAll(g);
		g.dispose();
		return img;
	}

	static void settle(java.awt.Component c) {
		if (c instanceof javax.swing.JScrollPane) { javax.swing.JViewport v = ((javax.swing.JScrollPane) c).getViewport(); java.awt.Component view = v.getView();
			if (view != null) view.setSize(v.getWidth(), view.getPreferredSize().height); }
		c.doLayout();
		if (c instanceof java.awt.Container) for (java.awt.Component k : ((java.awt.Container) c).getComponents()) settle(k);
	}

	static BufferedImage renderSidebar(AscentSidebar bar, int w, int h) {
		int rail = 38;
		BufferedImage img = new BufferedImage(w + rail, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setColor(new java.awt.Color(0x282828));
		g.fillRect(0, 0, w + rail, h);
		g.setColor(new java.awt.Color(0x1e1e1e));
		g.fillRect(w, 0, rail, h);
		bar.setSize(w - 8, h - 8);
		GoalMapTests.layoutDeep(bar);
		Graphics2D c = (Graphics2D) g.create(4, 4, w - 8, h - 8);
		bar.printAll(c);
		c.dispose();
		g.dispose();
		return img;
	}

	static void check(String name, boolean ok) {
		if (ok) { pass++; System.out.println("PASS " + name); }
		else { fail++; System.out.println("FAIL " + name); }
	}

	static void save(BufferedImage img, Path p) throws Exception { ImageIO.write(img, "png", p.toFile()); }

	/** Headless assets: none by default; review sprites from a private folder when one is named (never committed). */
	static AssetProvider assets(String dir) {
		Map<String, BufferedImage> cache = new HashMap<>();
		return new AssetProvider() {
			@Override public BufferedImage art(ArtKey key) { return null; }
			@Override public BufferedImage nativeSprite(NativeSprite sprite, Runnable onLoaded) { return load(sprite.name() + ".png"); }
			@Override public BufferedImage item(int itemId, int quantity, Runnable onLoaded) { return load("items/" + itemId + ".png"); }
			@Override public String provenance() { return dir == null ? "Headless Ascent" : "REVIEW: prototype sprites (not committed)"; }
			private BufferedImage load(String name) {
				if (dir == null) return null;
				return cache.computeIfAbsent(name, n -> {
					try { File f = new File(dir, n); return f.isFile() ? ImageIO.read(f) : null; } catch (Exception e) { return null; }
				});
			}
		};
	}
}
