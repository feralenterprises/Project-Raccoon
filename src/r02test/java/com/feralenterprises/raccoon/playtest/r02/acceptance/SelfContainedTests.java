package com.feralenterprises.raccoon.playtest.r02.acceptance;

import com.feralenterprises.raccoon.playtest.r02.assembly.FrozenDataset;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.host.ClientPhase;
import com.feralenterprises.raccoon.playtest.r02.host.HostLifecycle;
import com.feralenterprises.raccoon.playtest.r02.host.LaneDiscovery;
import com.feralenterprises.raccoon.playtest.r02.host.PlaytestSession;
import com.feralenterprises.raccoon.playtest.r02.host.RunRecord;
import com.feralenterprises.raccoon.playtest.r02.shared.FrozenPage;
import com.feralenterprises.raccoon.playtest.r02.shared.R02RailIcons;
import com.feralenterprises.raccoon.playtest.r02.shared.ReferenceData;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.asset.NativeSprite;
import com.feralenterprises.raccoon.ui.r02.R02Look;
import com.feralenterprises.raccoon.ui.r02.R02Skin;
import com.feralenterprises.raccoon.ui.r02.art.BuiltInArt;
import com.feralenterprises.raccoon.ui.r02.type.R02Type;
import com.feralenterprises.raccoon.ui.shell.RaccoonShell;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.SwingUtilities;

/**
 * A normal install runs with no private ZIP: reference catalogs ship with the plugin (licensed separately and
 * attributed), every destination loads, and before a live reading nothing simulated is shown. Development-only demo
 * data (Demo A/B, bank, sessions, KC, progress) never ships. Runs with no inputs at all.
 */
public final class SelfContainedTests {
	private static int pass, fail;

	private static void that(String name, boolean ok) {
		if (ok) pass++; else { fail++; System.out.println("FAIL " + name); }
	}

	public static void main(String[] args) throws Exception {
		bundle();
		dataset();
		session();
		System.out.println("SelfContainedTests: " + pass + " passed, " + fail + " failed");
		System.exit(fail == 0 ? 0 : 1);
	}

	private static String text(Map<String, byte[]> f, String rel) { return new String(f.get(rel), StandardCharsets.UTF_8); }

	private static void bundle() throws Exception {
		that("reference: shipped with the plugin", ReferenceData.present());
		Map<String, byte[]> f = ReferenceData.files();
		Map<String, String> lic = ReferenceData.licences();
		that("reference: every catalog a lane reads is present", f.keySet().containsAll(List.of("A/activity-catalog.json", "A/home-and-tools.json",
			"B/outfitter.json", "B/boss-chronicle.json", "C/xp-recipes.json", "C/xp-modifiers.json", "D/quest-and-pathfinder.json", "D/diary-tasks.tsv",
			"D/bounties.json", "E/friends.json", "E/pet-catalogue.tsv", "shared/item-names.json", FrozenPage.EXTRACT)));
		that("reference: no saved sessions ship", text(f, "shared/saved-records.json").equals("{}"));
		that("reference: no KC ships", text(f, "shared/official-kc.json").equals("{}"));
		that("reference: no progress ships", text(f, "shared/progression-observations.json").equals("{}"));
		that("reference: no bank and no observations ship", text(f, "shared/bank-and-capture.json").startsWith("{\"observations\":{},\"bankCatalog\":[]"));
		that("reference: no demo pointers ship", text(f, "A/home-and-tools.json").contains("\"demoWinsRecord\":{\"A\":null,\"B\":null}"));
		that("reference: bounties carry no demo gear verdicts", !text(f, "D/bounties.json").contains("Ready to hunt") && !text(f, "D/bounties.json").contains("Your observed gear"));
		that("reference: presentation extract has no demo sample sessions", !text(f, FrozenPage.EXTRACT).contains("activityFixtures"));
		boolean licensed = true, wikiSeparate = true;
		for (Map.Entry<String, String> e : lic.entrySet()) {
			licensed &= !e.getValue().isEmpty();
			if (e.getValue().startsWith("CC BY-NC-SA")) wikiSeparate &= res("/osrs-wiki/" + e.getKey());
		}
		that("licence: every reference file names its licence", licensed);
		that("licence: OSRS Wiki-derived files live in the separately licensed osrs-wiki folder", wikiSeparate);
		that("licence: osrs-wiki LICENSE (CC BY-NC-SA 3.0, contributors) and SOURCES (URLs, revision ids) ship",
			read("/osrs-wiki/LICENSE.txt").contains("CC BY-NC-SA 3.0") && read("/osrs-wiki/LICENSE.txt").contains("OSRS Wiki contributors")
			&& read("/osrs-wiki/SOURCES.txt").contains("revision ids (oldid): 1") && read("/osrs-wiki/SOURCES.txt").contains("https://oldschool.runescape.wiki/"));
		that("licence: Banked Experience BSD 2-Clause notice ships", read("/banked-experience/LICENSE.txt").contains("BSD 2-Clause") && read("/banked-experience/LICENSE.txt").contains("TheStonedTurtle"));
		that("licence: NOTICE ships", ReferenceData.notice().contains("OSRS Wiki contributors"));
	}

	private static boolean res(String rel) { return ReferenceData.class.getResource(ReferenceData.ROOT + rel) != null; }

	private static String read(String rel) throws Exception {
		try (java.io.InputStream in = ReferenceData.class.getResourceAsStream(ReferenceData.ROOT + rel)) {
			return in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static void dataset() throws Exception {
		FrozenDataset d = FrozenDataset.reference();
		that("dataset: reference only", d.referenceOnly());
		that("dataset: the 60 encounters and item names", d.registry().encounters().size() == 60 && "Shark".equals(d.registry().itemName(385)));
		that("dataset: 215 quests and 48 diary tiers", d.questNames().size() == 215 && d.diaryTiers().size() == 48);
		that("dataset: no demo data (bank, KC, archive, quests, diaries, pets)", d.bankCatalog().isEmpty() && d.bankSampleB().isEmpty()
			&& d.officialKc("A").isEmpty() && d.archive("A").isEmpty() && d.questDemo().isEmpty() && d.diaryDemo().isEmpty() && d.referencePetOwnership().isEmpty());
	}

	private static void session() throws Exception {
		PlaytestSession.Package pkg = PlaytestSession.Package.builtIn();
		FixtureDispatcher fx = PlaytestSession.newDispatcher(pkg);
		List<RouteRegistration> lanes = LaneDiscovery.load(HostLifecycle.class.getClassLoader(), null, null, fx);
		Set<RouteId> routes = EnumSet.noneOf(RouteId.class);
		for (RouteRegistration r : lanes) routes.add(r.route());
		that("lanes: every destination loads with no private ZIP (" + routes.size() + ")", routes.size() == RouteId.values().length);
		R02Skin skin = BuiltInArt.skin(new R02Type(), Runnable::run, n -> null, (BuiltInArt.Supplement) null);
		R02Look look = new R02Look(skin, R02RailIcons.byDestination());
		SwingUtilities.invokeAndWait(() -> {
			PlaytestSession s = new PlaytestSession(pkg, fx, new DefaultFontSource(), new None(), lanes, RunRecord.memory(), look);
			s.start(ClientPhase.OPEN);
			FixtureSnapshot snap = fx.current();
			that("session: before a live reading the scope is signed out (no account shown)", !snap.scope().signedIn());
			that("session: Demo A/B cannot be selected in a normal install", !s.selectAccount("A") && !s.selectAccount("B") && !fx.current().scope().signedIn());
			RaccoonShell shell = s.shell();
			shell.setSize(shell.shellWidth(), 900);
			s.composition().navigator().navigate(RouteId.SETTINGS.id());
			layout(shell);
			Component about = find(shell, "settings-about");
			that("about: Settings shows the attribution (About & credits)", about != null);
		});
	}

	private static Component find(Component c, String name) {
		if (name.equals(c.getName())) return c;
		if (c instanceof Container) for (Component k : ((Container) c).getComponents()) { Component f = find(k, name); if (f != null) return f; }
		return null;
	}

	private static void layout(Component c) {
		c.doLayout();
		if (c instanceof Container) for (Component k : ((Container) c).getComponents()) layout(k);
		if (c instanceof Container) c.validate();
	}

	private static final class None implements AssetProvider {
		@Override public BufferedImage art(ArtKey key) { return null; }
		@Override public BufferedImage nativeSprite(NativeSprite s, Runnable r) { return null; }
		@Override public BufferedImage item(int id, int q, Runnable r) { return null; }
		@Override public String provenance() { return "none"; }
	}
}
