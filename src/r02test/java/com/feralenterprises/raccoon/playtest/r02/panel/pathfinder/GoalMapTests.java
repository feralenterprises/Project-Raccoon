package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Coverage;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.GoalMapModel.MapNode;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.GoalMapModel.Status;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Account;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Knowledge;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.SnapshotAccount;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Headless checks for the Pathfinder goal map, built on real shared-snapshot evidence, plus review renders.
 * Run with {@code -Djava.awt.headless=true}; pass an output directory to save PNG renders.
 */
public final class GoalMapTests {
	private static final Instant T0 = Instant.parse("2026-12-06T18:00:00Z");
	private static final String SRC = "Goal map test";
	private static final String[] SKILLS = {"attack", "defence", "strength", "hitpoints", "ranged", "prayer", "magic", "cooking",
		"woodcutting", "fletching", "fishing", "firemaking", "crafting", "smithing", "mining", "herblore", "agility", "thieving",
		"slayer", "farming", "runecraft", "hunter", "construction", "sailing"};
	private static int pass, fail;
	private static final Knowledge KNOWLEDGE = load();

	private static Knowledge load() {
		try { return Knowledge.bundled(); } catch (java.io.IOException e) { throw new IllegalStateException(e); }
	}

	public static void main(String[] args) throws Exception {
		Path out = args.length > 0 ? Paths.get(args[0]) : null;
		if (out != null) Files.createDirectories(out);
		UiContext ui = new UiContext(new DefaultFontSource(), new AssetProvider() {
			public BufferedImage art(ArtKey key) { return null; }
			public BufferedImage nativeSprite(NativeSprite sprite, Runnable onLoaded) { return null; }
			public BufferedImage item(int itemId, int quantity, Runnable onLoaded) { return null; }
			public String provenance() { return "Headless goal map"; }
		});
		Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
		Knowledge k = Knowledge.bundled();

		// 1. Adapter: only verified evidence becomes account state.
		Account fresh = SnapshotAccount.of(freshSnapshot(), k, T0);
		check("ADAPT-1 fresh snapshot: 24 skills, complete quest list, current empty bank",
			fresh.levels.size() == 24 && fresh.questsComplete && fresh.bank != null && fresh.bankComplete && fresh.bank.isEmpty());
		Account partial = SnapshotAccount.of(midSnapshot(ContainerState.HISTORICAL), k, T0);
		check("ADAPT-2 a stale quest row stays unknown; historical bank is kept but not complete",
			partial.questState("WATERFALL_QUEST") == null && partial.bank != null && !partial.bankComplete
				&& partial.bankNote.equals("saved 3 h ago"));
		check("ADAPT-3 diary keys map Quest Helper ids to snapshot names", "Kourend & Kebos Elite".equals(SnapshotAccount.diaryKey("KOUREND_ELITE"))
			&& "Lumbridge & Draynor Easy".equals(SnapshotAccount.diaryKey("LUMBRIDGE_EASY")));
		check("ADAPT-2b a restored saved bank carries its capture time and origin for the numeric authority",
			partial.bankCapturedAt != null && "SAME_ACCOUNT_STORE_RESTORE".equals(partial.bankOrigin));
		// Bug hunt: Bank Memory said "captured this session" while Pathfinder said "bank not current".
		FixtureSnapshot.Builder sb = FixtureSnapshot.builder(AccountScope.of("live-0123456789ab", 1));
		Map<Integer, Long> seen = new LinkedHashMap<>();
		seen.put(1523, 1L);
		sb.container(new ContainerObservation(Container.BANK, ContainerState.HISTORICAL, T0.minus(Duration.ofMinutes(5)),
			com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots.BANK_SOURCE, seen));
		Account sessionBank = SnapshotAccount.of(sb.build(), k, T0);
		check("ADAPT-5 a bank captured this session counts as current (items can't leave a bank without reopening it)",
			sessionBank.bank != null && sessionBank.bankComplete && "seen 5 min ago".equals(sessionBank.bankNote)
				&& "ACCEPTED_HOST_CAPTURE".equals(sessionBank.bankOrigin));
		sb.spellbook(com.feralenterprises.raccoon.playtest.r02.fixture.Evidence.verified("ANCIENT", T0, "Game spellbook varbit"));
		check("ADAPT-6 the live spellbook reaches the planner", "ANCIENT".equals(SnapshotAccount.of(sb.build(), k, T0).spellbook));
		// Live accounts plan on the background thread: the caller (the EDT in the client) never waits for the planner.
		GoalSession liveSession = new GoalSession(FixtureSnapshot.builder(AccountScope.signedOut(1)).build(), clock).planInBackground();
		GoalMapModel before = liveSession.model();
		liveSession.snapshot(sb.build());
		boolean notOnCaller = liveSession.model() == before;
		long until = System.nanoTime() + 20_000_000_000L;
		while (liveSession.model() == before && System.nanoTime() < until) {
			javax.swing.SwingUtilities.invokeAndWait(() -> { });
			Thread.sleep(20);
		}
		check("ASYNC-1 a live account is planned off the caller's thread and the map arrives on the EDT",
			notOnCaller && liveSession.model() != null && liveSession.model() != before);
		Account signedOut = SnapshotAccount.of(FixtureSnapshot.builder(AccountScope.signedOut(1)).build(), k, T0);
		check("ADAPT-4 signed out: no quests, bank or levels are claimed", signedOut.quests.isEmpty() && signedOut.bank == null && !signedOut.questsComplete);

		// 1b. Central chain: rows exactly as Native Account Intelligence's QuestDiaryProjection writes them -> adapter.
		// Pathfinder has no collector of its own; quest names are the pinned client's.
		FixtureSnapshot.Builder cb = FixtureSnapshot.builder(AccountScope.of("central-chain", 1));
		int listedCount = 0;
		for (Knowledge.Node n : k.nodes.values()) {
			if (!(n.isQuest() || n.isMiniquest()) || n.name.contains(" - ")) continue; // sub-entries are not client quests
			cb.quest(n.name, Evidence.verified(QuestState.NOT_STARTED, T0, "Game observation"));
			listedCount++;
		}
		cb.quest("Shield of Arrav", Evidence.verified(QuestState.COMPLETE, T0, "Game observation"));
		cb.quest("Recipe for Disaster", Evidence.verified(QuestState.IN_PROGRESS, T0, "Game observation"));
		cb.quest("Druidic Ritual", Evidence.verified(QuestState.COMPLETE, T0, "Game observation"));
		cb.quest("Dragon Slayer I", Evidence.stale(QuestState.COMPLETE, T0.minusSeconds(86400), "Saved observation"));
		cb.questPoints(Evidence.verified(37, T0, "Game observation"));
		cb.questCoverage(Evidence.verified(com.feralenterprises.raccoon.playtest.r02.fixture.Coverage.COMPLETE, T0, "Game observation coverage"));
		cb.diary("Ardougne Easy", Evidence.verified(QuestState.COMPLETE, T0, "Game observation"));
		cb.diary("Ardougne Medium", Evidence.stale(QuestState.COMPLETE, T0.minusSeconds(86400), "Saved observation"));
		Account la = SnapshotAccount.of(cb.build(), k, T0);
		check("CENTRAL-1 projected quest states become verified states; a finished parent finishes its split entries",
			listedCount > 150 && "FINISHED".equals(la.questState("DRUIDIC_RITUAL")) && "NOT_STARTED".equals(la.questState("COOKS_ASSISTANT"))
				&& "FINISHED".equals(la.questState("SHIELD_OF_ARRAV_PHOENIX_GANG")) && la.questState("RECIPE_FOR_DISASTER_EVIL_DAVE") == null);
		check("CENTRAL-2 a stale (saved) quest row stays unknown, never finished or not started", la.questState("DRAGON_SLAYER_I") == null);
		check("CENTRAL-3 entries the client does not list stay unknown even with complete coverage",
			la.questsComplete && la.questState("RECIPE_FOR_DISASTER_EVIL_DAVE") == null && la.questState("BALLOON_TRANSPORT_VARROCK") == null);
		check("CENTRAL-4 quest points come from the projected client total", Integer.valueOf(37).equals(la.questPoints(k)));
		check("CENTRAL-5 a verified complete tier is complete; a stale or missing tier stays unknown, never 'not done'",
			Boolean.TRUE.equals(la.diaryComplete("ARDOUGNE_EASY")) && la.diaryComplete("ARDOUGNE_MEDIUM") == null
				&& la.diaryComplete("ARDOUGNE_HARD") == null);

		// 1c. Living map in the client view: fact sheet items, faded routes kept, rewards in the dock.
		Knowledge withSheet = KNOWLEDGE.withFacts(java.util.Collections.singletonList(
			com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.GoalPlannerTests.sheet()));
		GoalSession shortRunes = new GoalSession(freshSnapshot(), clock, withSheet);
		shortRunes.setGoal("DESERT_TREASURE_II");
		GoalMapModel sm = shortRunes.model();
		check("LIVING-1 the client map draws items to bring under the quest, with their acquisition routes",
			sm.nodes.containsKey("item:[560]:8") && sm.nodes.containsKey("source:[560]:0")
				&& "RELEVANT".equals(sm.nodes.get("source:[560]:0").relevance));
		java.util.List<String> titles = new java.util.ArrayList<>();
		for (GoalMapModel.Section sec : sm.sections(sm.goal())) titles.add(sec.title);
		check("LIVING-2 the destination's dock lists items to bring and rewards", titles.contains("Bring (needed later)") && titles.contains("Rewards & unlocks"));
		FixtureSnapshot.Builder rb = FixtureSnapshot.builder(AccountScope.of("live-runes", 1));
		Map<Integer, Long> runeBank = new LinkedHashMap<>();
		runeBank.put(560, 500L);
		rb.container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, T0, SRC, runeBank));
		rb.container(new ContainerObservation(Container.INVENTORY, ContainerState.CURRENT, T0, SRC, new LinkedHashMap<>()));
		rb.container(new ContainerObservation(Container.EQUIPMENT, ContainerState.CURRENT, T0, SRC, new LinkedHashMap<>()));
		GoalSession owned = new GoalSession(rb.build(), clock, withSheet);
		owned.setGoal("DESERT_TREASURE_II");
		GoalMapModel om = owned.model();
		check("LIVING-3 owned now: the item is completed and its routes fade but are still drawn",
			om.nodes.get("item:[560]:8").status == Status.DONE && om.nodes.containsKey("source:[560]:0")
				&& "UNNECESSARY".equals(om.nodes.get("source:[560]:0").relevance));
		check("LIVING-4 the shared bundled knowledge is untouched by a preview's fact sheets", KNOWLEDGE.facts.isEmpty());
		if (out != null) {
			PathfinderGoalMap lm = new PathfinderGoalMap(ui, owned);
			save(lm.render(1400, 900), out.resolve("07-living-map-dt2-sheet.png"));
		}

		// 2. Fresh account, Song of the Elves.
		GoalSession session = new GoalSession(freshSnapshot(), clock);
		session.setGoal("SONG_OF_THE_ELVES");
		PathfinderGoalMap map = new PathfinderGoalMap(ui, session);
		GoalMapModel m = map.model();
		check("SOTE-1 goal is on the top row and is locked on a fresh account", m.goal() != null && m.goal().status == Status.BLOCKED
			&& m.goal().y <= m.nodes.values().stream().mapToDouble(n -> n.y).min().orElse(0) + 1);
		check("SOTE-2 the opening selection is the first actionable step", map.selected() != null && m.nodes.get(map.selected()).status == Status.READY);
		MapNode group = m.nodes.get("skills:quest:SONG_OF_THE_ELVES");
		check("SOTE-3a the goal's eight 70 requirements collapse into one skills node with Druidic Ritual drawn under it",
			group != null && group.requires.size() == 8 && m.visibleRequires(group).contains("quest:DRUIDIC_RITUAL")
				&& !m.nodes.containsKey("skill:HERBLORE:70") && m.all.containsKey("skill:HERBLORE:70"));
		MapNode herb = m.all.get("skill:HERBLORE:70");
		check("SOTE-3 Herblore 70 is locked behind Druidic Ritual and says so", herb != null && herb.status == Status.BLOCKED
			&& m.nextAction(herb).equals("Locked. First do: Druidic Ritual."));
		map.select(group.id, false);
		check("SOTE-3b the skills dock lists every level with a way to get there", dockText(map).contains("Skill levels")
			&& dockText(map).contains("70 Agility: 737,627 XP"));
		session.toggleGroup(group.id);
		m = map.model();
		check("SOTE-3c expanding the group draws each milestone as its own node", m.nodes.containsKey("skill:AGILITY:70")
			&& m.nodes.containsKey("skill:HERBLORE:70"));
		map.select("skill:AGILITY:70", false);
		String dock = dockText(map);
		check("SOTE-4 the dock lists requirements, account state, ways to train and unlocks",
			dock.contains("Requirements") && dock.contains("Your account") && dock.contains("Ways to get there") && dock.contains("Unlocks")
				&& dock.contains("Song of the Elves"));
		check("SOTE-5 a non-boostable requirement offers no boost", dock.contains("Boost: The source does not mark this requirement as boostable"));
		check("SOTE-6 selected route highlights the chain to the goal", m.selectedRoute("skill:AGILITY:70").contains("skill:AGILITY:70>skills:quest:SONG_OF_THE_ELVES")
			&& m.selectedRoute("skill:AGILITY:70").contains("skills:quest:SONG_OF_THE_ELVES>quest:SONG_OF_THE_ELVES"));
		if (out != null) save(map.render(1280, 860), out.resolve("01-song-of-the-elves-fresh.png"));

		// 2b. Sidebar at the real ~225 px width.
		GoalSession side = new GoalSession(freshSnapshot(), clock);
		side.setGoal("SONG_OF_THE_ELVES");
		String[] opened = {null};
		GoalSidebar bar = new GoalSidebar(ui, side, id -> opened[0] = id);
		BufferedImage sideShot = renderSidebar(bar, 225);
		javax.swing.JComponent next = PathfinderPanel.find(bar, "pf-pg-next");
		check("SIDE-1 sidebar shows the goal, progress and an actionable next step",
			PathfinderPanel.find(bar, "pf-pg-title") != null && next instanceof com.feralenterprises.raccoon.ui.component.RButton
				&& PathfinderPanel.find(bar, "pf-open-goal-map") != null);
		((com.feralenterprises.raccoon.ui.component.RButton) next).doClick();
		check("SIDE-2 the next step opens the full map focused on that step", opened[0] != null && side.model().nodes.containsKey(opened[0]));
		check("SIDE-3 sidebar fits 225 px without horizontal overflow", fitsWidth(bar, 225));
		java.awt.Component nextSub = PathfinderPanel.find(bar, "pf-pg-next-sub");
		GoalMapModel.MapNode curStep = side.model().current();
		check("SIDE-5 an item next step names the quest it is for",
			curStep == null || !"ITEM".equals(curStep.kind) || (nextSub instanceof com.feralenterprises.raccoon.ui.component.TextBlock
				&& ((com.feralenterprises.raccoon.ui.component.TextBlock) nextSub).text().matches("Get .+ for .+\\.")));
		java.util.List<GoalPicker.Choice> picks = GoalPicker.choices(side);
		check("PICK-1 the goal picker lists quests the account can start now first, from verified evidence",
			!picks.isEmpty() && picks.get(0).text.startsWith("Ready now · ")
				&& picks.stream().anyMatch(c -> c.text.equals("Ready now · Cook's Assistant"))
				&& picks.stream().anyMatch(c -> c.text.endsWith("Cook's Assistant — ready")));
		java.awt.Component readyNow = PathfinderPanel.find(bar, "pf-pg-ready-now");
		java.awt.Component readyTraining = PathfinderPanel.find(bar, "pf-pg-ready-training");
		check("SIDE-4 the readiness card says what can be done now and the best-case training left",
			readyNow instanceof com.feralenterprises.raccoon.ui.component.TextBlock
				&& ((com.feralenterprises.raccoon.ui.component.TextBlock) readyNow).text().startsWith("Ready now: ")
				&& readyTraining instanceof com.feralenterprises.raccoon.ui.component.TextBlock
				&& ((com.feralenterprises.raccoon.ui.component.TextBlock) readyTraining).text().endsWith("best case"));
		if (out != null) save(sideShot, out.resolve("06-sidebar-song-of-the-elves.png"));

		// 3. Mid account with historical bank: banked XP, alternatives, unknowns.
		GoalSession mid = new GoalSession(midSnapshot(ContainerState.CURRENT), clock);
		mid.setGoal("SONG_OF_THE_ELVES");
		PathfinderGoalMap midMap = new PathfinderGoalMap(ui, mid);
		GoalMapModel mm = midMap.model();
		check("MID-1 finished quests show as completed (green) prerequisites", mm.nodes.get("quest:ROVING_ELVES") != null
			&& mm.nodes.get("quest:ROVING_ELVES").status == Status.DONE);
		mid.toggleGroup("skills:quest:SONG_OF_THE_ELVES");
		mm = midMap.model();
		midMap.select("skill:HERBLORE:70", false);
		String herbDock = dockText(midMap);
		check("MID-2 Herblore dock offers bank supplies with exact XP from the current bank", herbDock.contains("Use bank supplies: Bank supplies give"));
		if (out != null) save(midMap.render(1280, 860), out.resolve("02-song-of-the-elves-mid-account.png"));

		// 4. Hide completed keeps the future visible.
		mid.setHideDone(true);
		check("HIDE-1 hiding completed steps keeps the goal and drops done nodes", midMap.model().goal() != null
			&& midMap.model().nodes.values().stream().noneMatch(n -> n.status == Status.DONE && !n.id.equals(midMap.model().goalId)));
		mid.setHideDone(false);

		// 5. Grandmaster quests and a diary tier.
		GoalSession gm = new GoalSession(freshSnapshot(), clock);
		PathfinderGoalMap gmMap = new PathfinderGoalMap(ui, gm);
		// The game lists six grandmaster quests (27 quest points); Recipe for Disaster is a Special quest.
		check("GM-1 default goal is all grandmaster quests with all six on the map",
			gm.goal().equals("GOAL:GRANDMASTER_QUESTS") && gmMap.model().goal().requires.size() == 6
				&& !gmMap.model().goal().requires.contains("quest:RECIPE_FOR_DISASTER_FINALE"));
		java.util.List<GoalMapModel.Chapter> chapters = gmMap.model().journey();
		int steps = 0;
		for (GoalMapModel.Chapter c : chapters) steps += c.steps.size();
		check("JOURNEY-1 a fresh account's journey lists every remaining route step once, in chapters ending at the goal",
			steps == gmMap.model().route.size() && !chapters.isEmpty()
				&& chapters.get(chapters.size() - 1).milestone != null && chapters.get(chapters.size() - 1).milestone.goal);
		gmMap.showJourney(true);
		check("JOURNEY-2 the map window switches to the numbered journey and back", gmMap.showingJourney());
		if (out != null) save(gmMap.render(1400, 900), out.resolve("03b-grandmaster-journey.png"));
		gmMap.showJourney(false);
		if (out != null) save(gmMap.render(1400, 900), out.resolve("03-all-grandmaster-quests.png"));
		gmMap.fitAll();
		check("FIT-1 Fit never zooms below a readable size, even for the whole grandmaster map",
			gmMap.zoom() >= PathfinderGoalMap.READABLE);
		gm.setGoal("ARDOUGNE_HARD");
		MapNode yan = gmMap.model().nodes.get("task:ARDOUGNE_HARD:Yanille POH");
		check("DIARY-1 diary task with two ways shows both alternative routes", yan != null && yan.alternatives.size() == 2);
		gmMap.select(yan.id, false);
		check("DIARY-2 dock lists the alternative routes", dockText(gmMap).contains("Alternative routes")
			&& dockText(gmMap).contains("Way 2: no other requirements listed"));
		check("DIARY-3 a task whose requirements are met is available even when tier completion is unknown",
			yan.status == Status.READY && yan.sub.contains("completion unknown"));
		check("DIARY-4 a task's items collapse into one node with owned counts",
			gmMap.model().nodes.values().stream().anyMatch(n -> "ITEMS".equals(n.kind) && n.sub.endsWith(" owned")));
		if (out != null) save(gmMap.render(1280, 860), out.resolve("04-ardougne-hard-diary.png"));
		java.util.List<GoalMapModel.Chapter> diaryChapters = gmMap.model().journey();
		check("JOURNEY-3 a diary journey reads task by task: each diary task closes its own chapter",
			diaryChapters.stream().filter(c -> c.title.startsWith("Task · ")).count() >= 5
				&& diaryChapters.get(diaryChapters.size() - 1).milestone.goal);
		gm.back();
		check("BACK-1 goal Back returns to the previous goal", gm.goal().equals("GOAL:GRANDMASTER_QUESTS"));

		// 6. Unknown evidence never becomes zero or complete.
		GoalSession unknown = new GoalSession(FixtureSnapshot.builder(AccountScope.of("live-x", 1)).build(), clock);
		unknown.setGoal("DESERT_TREASURE_II");
		GoalMapModel um = unknown.model();
		check("UNK-1 with no evidence nothing is completed and the goal is unknown", um.goal().status == Status.UNKNOWN
			&& um.nodes.values().stream().noneMatch(n -> n.status == Status.DONE));
		if (out != null) {
			PathfinderGoalMap um2 = new PathfinderGoalMap(ui, unknown);
			save(um2.render(1280, 860), out.resolve("05-desert-treasure-ii-no-evidence.png"));
		}
		atlas(ui, clock, out);
		System.out.println(pass + " goal map checks passed, " + fail + " failed.");
		if (fail > 0) System.exit(1);
	}

	static BufferedImage renderSidebar(GoalSidebar bar, int width) {
		bar.setSize(width, 4000);
		layoutDeep(bar);
		int h = 0;
		for (java.awt.Component c : bar.getComponents()) h = Math.max(h, c.getY() + c.getHeight());
		bar.setSize(width, h + 8);
		layoutDeep(bar);
		BufferedImage img = new BufferedImage(width, h + 8, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = img.createGraphics();
		g.setColor(new java.awt.Color(0x1e1b16));
		g.fillRect(0, 0, width, h + 8);
		bar.printAll(g);
		g.dispose();
		return img;
	}

	static void layoutDeep(java.awt.Container c) {
		c.doLayout();
		for (java.awt.Component ch : c.getComponents()) if (ch instanceof java.awt.Container) layoutDeep((java.awt.Container) ch);
	}

	static boolean fitsWidth(java.awt.Container c, int width) {
		for (java.awt.Component ch : allComponents(c)) {
			java.awt.Point p = javax.swing.SwingUtilities.convertPoint(ch.getParent(), ch.getX(), ch.getY(), c);
			if (p.x + ch.getWidth() > width + 1) return false;
		}
		return true;
	}

	static String dockText(PathfinderGoalMap map) {
		for (java.awt.Component c : allComponents(map)) if (c instanceof PathfinderGoalMap.Dock) return ((PathfinderGoalMap.Dock) c).text();
		return "";
	}

	static java.util.List<java.awt.Component> allComponents(java.awt.Container c) {
		java.util.List<java.awt.Component> out = new java.util.ArrayList<>();
		for (java.awt.Component ch : c.getComponents()) {
			out.add(ch);
			if (ch instanceof java.awt.Container) out.addAll(allComponents((java.awt.Container) ch));
		}
		return out;
	}

	static void check(String name, boolean ok) {
		if (ok) { pass++; System.out.println("PASS " + name); }
		else { fail++; System.out.println("FAIL " + name); }
	}

	static void save(BufferedImage img, Path p) throws Exception {
		ImageIO.write(img, "png", p.toFile());
	}

	/** A brand-new members account as the client would report it: every skill read, full quest list, empty bank. */
	// ------------------------------------------------------------------ Pathfinder Atlas

	private static void atlas(UiContext ui, Clock clock, Path out) throws Exception {
		// One Small Favour from a fresh account: the readability reference, reduced to its real quest structure.
		GoalSession osf = new GoalSession(freshSnapshot(), clock);
		osf.setGoal("ONE_SMALL_FAVOUR");
		AtlasLayout lo = new AtlasLayout(osf.model());
		AtlasLayout.Stop goal = lo.stops.get(lo.goalId);
		AtlasLayout.Stop shilo = lo.stops.get("quest:SHILO_VILLAGE"), jungle = lo.stops.get("quest:JUNGLE_POTION");
		check("ATLAS-1 One Small Favour: five stops; Rune Mysteries, Shilo Village and Druidic Ritual converge on the goal; "
				+ "Druidic Ritual leads to Jungle Potion, then Shilo Village; the planner's next step is lit",
			lo.stops.size() == 5 && goal.needs.containsAll(java.util.Arrays.asList("quest:RUNE_MYSTERIES", "quest:SHILO_VILLAGE", "quest:DRUIDIC_RITUAL"))
				&& shilo != null && shilo.needs.contains("quest:JUNGLE_POTION") && jungle != null && jungle.needs.contains("quest:DRUIDIC_RITUAL")
				&& lo.primary != null && lo.primary.id().equals("quest:RUNE_MYSTERIES"));

		// Desert Treasure II: the complex demonstration.
		GoalSession dt2 = new GoalSession(freshSnapshot(), clock);
		dt2.setGoal("DESERT_TREASURE_II");
		AtlasLayout ld = new AtlasLayout(dt2.model());
		boolean fromPlan = true, ordered = true, apart = true;
		for (AtlasLayout.Stop s : ld.stops.values()) {
			for (String n : s.needs) {
				if (!reachesByRequires(dt2.model(), s.id(), n)) fromPlan = false;
				if (ld.stops.get(n).column >= s.column) ordered = false;
			}
			for (AtlasLayout.Stop o : ld.stops.values())
				if (o != s && Math.abs(o.x - s.x) < 180 && Math.abs(o.y - s.y) < AtlasLayout.ROW * 0.45) apart = false;
		}
		check("ATLAS-2 every connection is one of the planner's own requirements (nothing invented)", fromPlan);
		check("ATLAS-3 prerequisites sit left of what they unlock and no two stops overlap", ordered && apart);
		java.util.Map<String, Status> before = new java.util.HashMap<>();
		for (AtlasLayout.Stop s : ld.stops.values()) before.put(s.id(), s.node.status);
		ld.fog(true, null);
		int bright = 0;
		for (AtlasLayout.Stop s : ld.stops.values()) if (s.prominence >= 0.85f) bright++;
		float goalLight = ld.stops.get(ld.goalId).prominence, primaryLight = ld.primary.prominence;
		ld.fog(false, null);
		boolean allLit = true, same = true;
		for (AtlasLayout.Stop s : ld.stops.values()) {
			if (!s.done() && s.prominence < 1f) allLit = false;
			if (before.get(s.id()) != s.node.status) same = false;
		}
		check("ATLAS-4 fog lights the next step and a handful around it (not dozens), keeps the destination visible, "
				+ "and changes no status; fog off lights everything",
			primaryLight == 1f && goalLight >= 0.72f && bright > 1 && bright <= 16 && allLit && same);
		GoalSession midDt2 = new GoalSession(midSnapshot(ContainerState.CURRENT), clock);
		midDt2.setGoal("DESERT_TREASURE_II");
		check("ATLAS-5 a stop with only some prerequisites complete is never shown as unlocked", partialNeverReady(new AtlasLayout(midDt2.model())));

		// The window: selection never changes the goal; signed out keeps the last map; another account replaces it.
		GoalSession live = new GoalSession(freshSnapshot(), clock);
		live.setGoal("DESERT_TREASURE_II");
		PathfinderGoalMap atlasMap = new PathfinderGoalMap(ui, live);
		atlasMap.render(1320, 840);
		atlasMap.select("quest:CREATURE_OF_FENKENSTRAIN", true);
		check("ATLAS-6 exploring (selecting another stop) never changes the selected goal",
			"DESERT_TREASURE_II".equals(live.goal()) && "quest:CREATURE_OF_FENKENSTRAIN".equals(atlasMap.selected()));
		double[] view = atlasMap.view();
		GoalMapModel shown = atlasMap.model();
		live.snapshot(freshBuilder("live-fresh").container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, T0, SRC,
			java.util.Collections.singletonMap(2347, 1L))).build());
		check("ATLAS-7 an evidence update for the same account re-plans without moving the view or losing the selection",
			atlasMap.model() != shown && java.util.Arrays.equals(view, atlasMap.view())
				&& "quest:CREATURE_OF_FENKENSTRAIN".equals(atlasMap.selected()));
		GoalMapModel synced = atlasMap.model();
		live.snapshot(FixtureSnapshot.builder(AccountScope.signedOut(2)).build());
		check("ATLAS-8 signed out: the Atlas keeps the last synced map to explore, says so, and the goal can't change offline",
			atlasMap.offline() && atlasMap.model() == synced && live.modelAccount() == null);
		live.snapshot(freshBuilder("live-someone-else").build());
		check("ATLAS-9 another account signs in: its own map replaces the kept one at once (accounts never mix)",
			!atlasMap.offline() && atlasMap.model() != synced && "live-someone-else".equals(live.modelAccount()));
		atlasMap.fitAll();
		check("ATLAS-10 Whole map never goes below the readable zoom", atlasMap.zoom() >= PathfinderGoalMap.READABLE);
		if (out != null) {
			GoalSession o = new GoalSession(freshSnapshot(), clock);
			o.setGoal("ONE_SMALL_FAVOUR");
			save(new PathfinderGoalMap(ui, o).render(1320, 840), out.resolve("10-atlas-one-small-favour.png"));
			PathfinderGoalMap d = new PathfinderGoalMap(ui, dt2);
			save(d.render(1320, 840), out.resolve("11-atlas-desert-treasure-ii.png"));
		}
		check("ATLAS-11 layout of the largest reference journey takes well under the frame budget", timeLayout(dt2.model()) < 50);
	}

	private static long timeLayout(GoalMapModel m) {
		new AtlasLayout(m);
		long t = System.nanoTime();
		for (int i = 0; i < 10; i++) new AtlasLayout(m);
		return (System.nanoTime() - t) / 10_000_000;
	}

	/** Whether {@code need} is reached from {@code stop} through the plan's hard requirements. */
	private static boolean reachesByRequires(GoalMapModel m, String stop, String need) {
		java.util.Deque<String> todo = new java.util.ArrayDeque<>(m.all.get(stop).requires);
		java.util.Set<String> seen = new java.util.HashSet<>();
		while (!todo.isEmpty()) {
			String id = todo.pop();
			if (id.equals(need)) return true;
			MapNode n = m.all.get(id);
			if (n == null || !seen.add(id) || AtlasLayout.isStop(n)) continue;
			todo.addAll(n.requires);
		}
		return false;
	}

	private static boolean partialNeverReady(AtlasLayout l) {
		boolean seen = false;
		for (AtlasLayout.Stop s : l.stops.values()) {
			int done = s.needsDone(l.stops);
			if (done > 0 && done < s.needs.size()) {
				seen = true;
				if (s.node.status == Status.READY || s.node.status == Status.DONE) return false;
			}
		}
		return seen;
	}

	static FixtureSnapshot freshSnapshot() {
		return freshBuilder("live-fresh").build();
	}

	static FixtureSnapshot.Builder freshBuilder(String account) {
		FixtureSnapshot.Builder b = FixtureSnapshot.builder(AccountScope.of(account, 1));
		for (String s : SKILLS) b.skill(s, new SkillObservation(Evidence.verified(s.equals("hitpoints") ? 10 : 1, T0, SRC),
			Evidence.verified(s.equals("hitpoints") ? 1154L : 0L, T0, SRC)));
		// The client lists every quest it knows, all unstarted on a new account (sub-entries are not client quests).
		for (Knowledge.Node n : KNOWLEDGE.nodes.values())
			if ((n.isQuest() || n.isMiniquest()) && !n.name.contains(" - ")) b.quest(n.name, Evidence.verified(QuestState.NOT_STARTED, T0, SRC));
		b.questCoverage(Evidence.verified(Coverage.COMPLETE, T0, SRC));
		b.questPoints(Evidence.verified(0, T0, SRC));
		b.container(new ContainerObservation(Container.BANK, ContainerState.CURRENT, T0, SRC, new LinkedHashMap<>()));
		b.container(new ContainerObservation(Container.INVENTORY, ContainerState.CURRENT, T0, SRC, new LinkedHashMap<>()));
		b.container(new ContainerObservation(Container.EQUIPMENT, ContainerState.CURRENT, T0, SRC, new LinkedHashMap<>()));
		return b;
	}

	/** A mid-game account: some quests finished, mixed levels, herblore supplies in the bank, one stale quest row. */
	static FixtureSnapshot midSnapshot(ContainerState bankState) {
		FixtureSnapshot.Builder b = FixtureSnapshot.builder(AccountScope.of("live-mid", 1));
		Map<String, Integer> lv = new LinkedHashMap<>();
		for (String s : SKILLS) lv.put(s, 45);
		lv.put("hitpoints", 60);
		lv.put("agility", 62);
		lv.put("herblore", 52);
		lv.put("construction", 50);
		lv.put("sailing", 1);
		lv.forEach((s, l) -> b.skill(s, new SkillObservation(Evidence.verified(l, T0, SRC), Evidence.unavailable())));
		for (String q : new String[]{"Druidic Ritual", "Plague City", "Biohazard", "Underground Pass", "Big Chompy Bird Hunting",
			"Sheep Herder", "Roving Elves", "The Restless Ghost", "Priest in Peril", "Nature Spirit", "Rune Mysteries"})
			b.quest(q, Evidence.verified(QuestState.COMPLETE, T0, SRC));
		b.quest("Regicide", Evidence.verified(QuestState.IN_PROGRESS, T0, SRC));
		b.quest("Waterfall Quest", Evidence.stale(QuestState.COMPLETE, T0.minus(Duration.ofDays(30)), SRC));
		Map<Integer, Long> bank = new LinkedHashMap<>();
		bank.put(257, 120L); // ranarr weed
		bank.put(227, 200L); // vial of water
		bank.put(231, 90L);  // snape grass
		bank.put(8778, 300L); // oak plank
		bank.put(995, 2_000_000L);
		b.container(new ContainerObservation(Container.BANK, bankState, T0.minus(Duration.ofHours(3)), SRC, bank));
		b.container(new ContainerObservation(Container.INVENTORY, ContainerState.CURRENT, T0, SRC, new LinkedHashMap<>()));
		return b.build();
	}
}
