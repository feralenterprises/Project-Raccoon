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
		Account signedOut = SnapshotAccount.of(FixtureSnapshot.builder(AccountScope.signedOut(1)).build(), k, T0);
		check("ADAPT-4 signed out: no quests, bank or levels are claimed", signedOut.quests.isEmpty() && signedOut.bank == null && !signedOut.questsComplete);

		// 1b. Live chain: host observation -> LiveSnapshots -> adapter. Quest names exactly as the pinned client lists them.
		java.util.Map<String, String> listed = new java.util.LinkedHashMap<>();
		for (Knowledge.Node n : k.nodes.values()) {
			if (!(n.isQuest() || n.isMiniquest()) || n.name.contains(" - ")) continue; // sub-entries are not client quests
			listed.put(n.name, "NOT_STARTED");
		}
		listed.put("Shield of Arrav", "FINISHED");
		listed.put("Recipe for Disaster", "IN_PROGRESS");
		listed.put("Druidic Ritual", "FINISHED");
		com.feralenterprises.raccoon.playtest.r02.host.LiveObservation obs = com.feralenterprises.raccoon.playtest.r02.host.LiveObservation
			.builder("live-chain", T0).skill("HERBLORE", 30, 13363L).quests(listed, T0).questPoints(37)
			.diariesComplete(new java.util.LinkedHashSet<>(java.util.Arrays.asList("Ardougne Easy"))).build();
		FixtureSnapshot live = com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots.build(obs, AccountScope.of("live-chain", 1), 1, 1);
		Account la = SnapshotAccount.of(live, k, T0);
		check("LIVE-1 client quest states become verified states; a finished parent finishes its split entries",
			"FINISHED".equals(la.questState("DRUIDIC_RITUAL")) && "NOT_STARTED".equals(la.questState("COOKS_ASSISTANT"))
				&& "FINISHED".equals(la.questState("SHIELD_OF_ARRAV_PHOENIX_GANG")) && la.questState("RECIPE_FOR_DISASTER_EVIL_DAVE") == null);
		check("LIVE-2 entries the client does not list stay unknown even though the client's own list is complete",
			la.questsComplete && la.questState("RECIPE_FOR_DISASTER_EVIL_DAVE") == null && la.questState("BALLOON_TRANSPORT_VARROCK") == null);
		check("LIVE-3 quest points come from the client's own total", Integer.valueOf(37).equals(la.questPoints(k)));
		check("LIVE-4 a diary tier the client reports complete is complete; others stay unknown, never 'not done'",
			Boolean.TRUE.equals(la.diaryComplete("ARDOUGNE_EASY")) && la.diaryComplete("ARDOUGNE_MEDIUM") == null);
		check("LIVE-5 the capture panel shows quests read and diaries partly read",
			live.capture("quests").status() == com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus.VERIFIED
				&& live.capture("diaries").value() == com.feralenterprises.raccoon.playtest.r02.fixture.CaptureState.PARTIAL);
		check("LIVE-6 diary varbits for all 48 tiers come from the bundled knowledge", SnapshotAccount.diaryVarbits(k).size() == 48
			&& SnapshotAccount.diaryVarbits(k).get("Ardougne Easy")[0] == 4499);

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
		check("GM-1 default goal is all grandmaster quests with all seven on the map",
			gm.goal().equals("GOAL:GRANDMASTER_QUESTS") && gmMap.model().goal().requires.size() == 7);
		if (out != null) save(gmMap.render(1400, 900), out.resolve("03-all-grandmaster-quests.png"));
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
	static FixtureSnapshot freshSnapshot() {
		FixtureSnapshot.Builder b = FixtureSnapshot.builder(AccountScope.of("live-fresh", 1));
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
		return b.build();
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
