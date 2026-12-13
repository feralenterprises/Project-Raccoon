package com.feralenterprises.raccoon.playtest.host.test;

import com.feralenterprises.raccoon.playtest.r02.shared.BankShelf;
import com.feralenterprises.raccoon.playtest.launcher.PlaytestLauncher;
import com.feralenterprises.raccoon.playtest.r02.assembly.FrozenScenarios.ArchiveState;
import com.feralenterprises.raccoon.playtest.r02.assembly.FrozenScenarios.BankState;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureAction;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import java.time.Instant;
import com.feralenterprises.raccoon.playtest.r02.fixture.ItemDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.host.ClientPhase;
import com.feralenterprises.raccoon.playtest.r02.host.HostAssets;
import com.feralenterprises.raccoon.playtest.r02.host.HostLifecycle;
import com.feralenterprises.raccoon.playtest.r02.host.LaneDiscovery;
import com.feralenterprises.raccoon.playtest.r02.host.NameAudit;
import com.feralenterprises.raccoon.playtest.r02.host.PackagePin;
import com.feralenterprises.raccoon.playtest.r02.host.PlaytestControls;
import com.feralenterprises.raccoon.playtest.r02.host.PlaytestSession;
import com.feralenterprises.raccoon.playtest.r02.host.ProfileGuard;
import com.feralenterprises.raccoon.playtest.r02.host.RunRecord;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import com.feralenterprises.raccoon.ui.asset.ArtKey;
import com.feralenterprises.raccoon.ui.component.RDropdown;
import com.feralenterprises.raccoon.ui.component.StateNotice;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import java.awt.Component;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.jar.JarFile;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * R02 native host, offline. Args: build dir, optional extracted frozen package. Without the package only the
 * package-independent checks run (and the count says so).
 */
public final class HostTests {
	private static final Check T = new Check("HostTests");
	private static Path build;
	private static Path pkgDir;
	private static Path work;

	public static void main(String[] args) throws Exception {
		build = Paths.get(args[0]);
		pkgDir = args.length > 1 ? Paths.get(args[1]) : null;
		work = Files.createTempDirectory("r02-hosttests");
		SettingsConsolidationTests.run(T::that);
		phaseMapping();
		profileGuard();
		laneDiscovery();
		records();
		pins();
		nameAudit();
		assetIds();
		forbiddenApis();
		artifacts();
		bankControls();
		com.feralenterprises.raccoon.playtest.r02.host.TypographyPreferencesTests.run(work, T::that);
		com.feralenterprises.raccoon.playtest.r02.host.TypographyLayoutTests.run(T::that);
		com.feralenterprises.raccoon.playtest.r02.runelite.SidebarWidthTests.run(work, T::that);
		com.feralenterprises.raccoon.playtest.r02.runelite.SwapOverlayTests.run(T::that);
		if (pkgDir != null) {
			PlaytestSession.Package pkg = PlaytestSession.Package.load(pkgDir);
			packageLoad(pkg);
			session(pkg);
			startSuspended(pkg);
			controls(pkg);
			playSeparation(pkg);
			lifecycle();
			plugin();
		} else {
			System.out.println("HostTests: frozen package not given; session, lifecycle and plugin checks SKIPPED");
		}
		System.exit(T.finish());
	}

	// ------------------------------------------------------------------ package independent

	/**
	 * BIB-001.4 (PAR-05) and Solis review of #34: the bank controls show only the signed-in account's current offer, bound
	 * to the login it was first seen in and to the kind of world it was made for; open one temporary view per press; check
	 * the offer again after opening; close whenever it stops being true; and keep a view theirs until its close succeeds.
	 */
	private static void bankControls() {
		final class Fake implements com.feralenterprises.raccoon.playtest.r02.host.BankControls.Native {
			boolean bank = true, tags = true, refuse, failClose;
			Boolean members = true;
			long logouts;
			String account = "live-aaaaaaaaaaaa", active;
			int[] activeIds;
			Runnable duringOpen;
			java.util.Map<Integer, Long> bankItems = new java.util.HashMap<>();
			final List<String> log = new ArrayList<>();
			com.feralenterprises.raccoon.playtest.r02.host.BankControls.Label outfit, prePot;
			java.util.function.Consumer<com.feralenterprises.raccoon.playtest.r02.host.BankControls.Button> press;
			@Override public boolean bankOpen() { return bank; }
			@Override public String account() { return account; }
			@Override public Boolean membersWorld() { return members; }
			@Override public long logouts() { return logouts; }
			@Override public boolean bankTagsAvailable() { return tags; }
			@Override public void showButtons(com.feralenterprises.raccoon.playtest.r02.host.BankControls.Label o,
					com.feralenterprises.raccoon.playtest.r02.host.BankControls.Label p,
					java.util.function.Consumer<com.feralenterprises.raccoon.playtest.r02.host.BankControls.Button> pr) { outfit = o; prePot = p; press = pr; }
			@Override public boolean openView(String name, int[] ids) {
				log.add("open " + name);
				if (refuse) return false;
				active = name; activeIds = ids;
				if (duringOpen != null) { Runnable r = duringOpen; duringOpen = null; r.run(); }
				return true;
			}
			@Override public boolean viewShown(String name) { return name.equals(active); }
			List<BankShelf.Heading> headings;
			@Override public boolean openPrePot(BankShelf shelf) {
				headings = shelf.headings;
				return openView("raccoon-pre-pot", shelf.items());
			}
			@Override public java.util.Map<Integer, Long> bankItems() { return bank ? bankItems : java.util.Map.of(); }
			@Override public void closeView(String name) {
				log.add("close " + name);
				if (failClose) throw new IllegalStateException("simulated release failure");
				if (name.equals(active)) { active = null; activeIds = null; }
			}
		}
		com.feralenterprises.raccoon.playtest.r02.host.BankControls.Button OUTFIT = com.feralenterprises.raccoon.playtest.r02.host.BankControls.Button.OUTFIT,
			PRE_POT = com.feralenterprises.raccoon.playtest.r02.host.BankControls.Button.PRE_POT;
		com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Live board = new com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.Live();
		Fake n = new Fake();
		List<String> records = new ArrayList<>();
		// BIB-003.3: the standalone Pre-pot shelf comes from the central planner for the open bank's own items. This double
		// puts a super combat potion (12695) after one heading row; the real layout is PrePotShelf (combat module).
		List<java.util.Map<Integer, Long>> shelfAsked = new ArrayList<>();
		java.util.function.Function<java.util.Map<Integer, Long>, BankShelf> shelf = bank -> {
			shelfAsked.add(bank);
			if (!bank.containsKey(12695)) return null;
			int[] ids = new int[56];
			java.util.Arrays.fill(ids, -1);
			ids[8] = 12695;
			return new BankShelf(ids, List.of(new BankShelf.Heading("Melee boosts", 0)));
		};
		com.feralenterprises.raccoon.playtest.r02.host.BankControls c = new com.feralenterprises.raccoon.playtest.r02.host.BankControls(board, n, records::add, shelf);
		c.refresh();
		T.that("bank controls: buttons are shown disabled with nothing offered", n.outfit != null && !n.outfit.enabled && !n.prePot.enabled);
		if (n.press == null) return; // no controls at all: nothing further can be checked
		T.that("bank controls: nothing opens without a press", n.log.isEmpty());
		n.press.accept(OUTFIT);
		T.that("bank controls: a press with nothing offered opens nothing", n.log.isEmpty());
		n.press.accept(PRE_POT);
		T.that("bank controls: Pre-pot with no supplies in the bank opens nothing", n.log.isEmpty() && n.prePot.tooltip.contains("No potions"));

		// Standalone Pre-pot: the bank's own supplies, with no Outfitter offer, boss or Pathfinder involved.
		n.bankItems.put(12695, 3L);
		n.bankItems.put(4151, 1L);
		c.refresh();
		T.that("bank controls: Pre-pot is enabled by the bank's own supplies without any offer", n.prePot.enabled && !n.outfit.enabled
			&& n.prePot.tooltip.contains("withdraw the items yourself"));
		n.press.accept(PRE_POT);
		T.that("bank controls: Pre-pot opens the bank's own shelf", "raccoon-pre-pot".equals(n.active) && n.activeIds[8] == 12695
			&& n.headings.size() == 1 && n.headings.get(0).row == 0 && n.headings.get(0).label.equals("Melee boosts"));
		int asked = shelfAsked.size();
		c.refresh();
		c.refresh();
		T.that("bank controls: an unchanged bank is not laid out again each tick", shelfAsked.size() == asked);
		n.press.accept(PRE_POT);
		T.that("bank controls: a second Pre-pot press closes it", n.active == null);

		List<com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell> gear = new ArrayList<>(), inv = new ArrayList<>();
		for (int i = 0; i < 11; i++) gear.add(cell(i == 4 ? 4151 : 0));
		for (int i = 0; i < 28; i++) inv.add(cell(i == 0 ? 385 : 0));
		com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.PrePot routine = new com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.PrePot(
			List.of(new com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.PrePot.Step(1, "Super combat", "Owned", "", 12695)), List.of());
		java.util.function.BiFunction<String, Boolean, com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation> offer = (label, world) ->
			com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.of("live-aaaaaaaaaaaa", 1, world, label, gear, inv, routine);
		board.offer(offer.apply("Vorkath · Melee · Best in Bank (DPS)", true));
		c.refresh();
		T.that("bank controls: the offer enables Outfit", n.outfit.enabled && n.prePot.enabled && n.outfit.tooltip.contains("Vorkath"));
		T.that("bank controls: the player withdraws by hand", n.outfit.tooltip.contains("withdraw the items yourself"));
		n.press.accept(OUTFIT);
		T.that("bank controls: a press opens the outfit view", "raccoon-outfitter".equals(n.active) && n.activeIds.length == 56
			&& n.activeIds[com.feralenterprises.raccoon.playtest.r02.shared.BankPreparation.GEAR_POSITIONS.get(4)] == 4151 && n.activeIds[4] == 385);
		T.that("bank controls: the open button says it closes", n.outfit.open && n.outfit.tooltip.startsWith("Close"));
		n.press.accept(PRE_POT);
		T.that("bank controls: one view at a time", "raccoon-pre-pot".equals(n.active) && n.log.contains("close raccoon-outfitter") && n.activeIds[8] == 12695);
		board.retract(); // the Outfitter's plan changed or closed
		c.refresh();
		T.that("bank controls: Pre-pot is independent of the Outfitter's offer", "raccoon-pre-pot".equals(n.active) && n.prePot.enabled);
		board.offer(offer.apply("Vorkath · Melee · Best in Bank (DPS)", true));
		c.refresh();
		n.press.accept(PRE_POT);
		T.that("bank controls: a second press closes the view", n.active == null);

		n.press.accept(OUTFIT);
		board.retract(); // the plan updated, the mode changed or the Outfitter closed
		c.refresh();
		T.that("bank controls: a withdrawn offer closes the view at once", n.active == null && !n.outfit.enabled);

		board.offer(offer.apply("Vorkath", true));
		c.refresh();
		n.press.accept(OUTFIT);
		n.account = "live-bbbbbbbbbbbb";
		c.refresh();
		T.that("bank controls: another account closes the view and sees no other account's offer", n.active == null && !n.outfit.enabled);
		n.account = "live-aaaaaaaaaaaa";
		c.refresh();
		n.press.accept(OUTFIT);
		n.bank = false;
		c.refresh();
		T.that("bank controls: closing the bank closes the view", n.active == null);
		n.bank = true;
		c.refresh();
		T.that("bank controls: reopening the bank does not reopen a view by itself", n.active == null);

		// Logout and a new login of the same account: the earlier offer is never shown until the Outfitter offers again.
		n.press.accept(OUTFIT);
		n.logouts++;
		c.loggedOut();
		T.that("bank controls: logging out releases the view", n.active == null);
		c.refresh();
		T.that("bank controls: an offer from before a logout is refused after the new login", !n.outfit.enabled);
		T.that("bank controls: Pre-pot reads the bank open now, so it stays available after a new login", n.prePot.enabled);
		n.press.accept(PRE_POT);
		n.logouts++;
		c.refresh();
		T.that("bank controls: a Pre-pot view closes at a new login", n.active == null);
		n.press.accept(OUTFIT);
		T.that("bank controls: and cannot be opened", n.active == null);
		board.offer(offer.apply("Vorkath (new login)", true));
		c.refresh();
		T.that("bank controls: the Outfitter's next offer is usable", n.outfit.enabled);

		// A hop to the other kind of world: a members plan is refused on a free world (and a view open on it closes).
		n.press.accept(OUTFIT);
		n.members = false;
		c.refresh();
		T.that("bank controls: a members plan closes and is refused after a hop to a free world", n.active == null && !n.outfit.enabled);
		n.members = true;
		c.refresh();
		T.that("bank controls: usable again on a members world", n.outfit.enabled);
		board.offer(offer.apply("Saved setup", null));
		n.members = false;
		c.refresh();
		T.that("bank controls: a saved setup has no world requirement", n.outfit.enabled);
		n.members = true;
		board.offer(offer.apply("Vorkath", true));
		c.refresh();

		// The offer changes while the view opens: the view is closed, never left showing the old plan.
		n.duringOpen = () -> board.offer(offer.apply("Vorkath · Updated", true));
		n.press.accept(OUTFIT);
		T.that("bank controls: an offer changed during opening closes the view", n.active == null && c != null && n.log.get(n.log.size() - 1).startsWith("close"));
		c.refresh();
		n.press.accept(OUTFIT);
		T.that("bank controls: the new offer opens normally", "raccoon-outfitter".equals(n.active));

		// A failed release keeps the view ours, is retried on every refresh, and is released once it can be.
		n.failClose = true;
		board.retract();
		c.refresh();
		T.that("bank controls: a failed close keeps ownership", "raccoon-outfitter".equals(n.active) && records.stream().anyMatch(r -> r.contains("kept and retried")));
		int tries = (int) n.log.stream().filter(l -> l.startsWith("close")).count();
		c.refresh();
		T.that("bank controls: the release is retried", n.log.stream().filter(l -> l.startsWith("close")).count() == tries + 1);
		board.offer(offer.apply("Vorkath", true));
		c.refresh();
		long opensBefore = n.log.stream().filter(l -> l.startsWith("open")).count();
		n.press.accept(PRE_POT);
		T.that("bank controls: nothing new opens while a release is pending", n.log.stream().filter(l -> l.startsWith("open")).count() == opensBefore
			&& "raccoon-outfitter".equals(n.active));
		n.failClose = false;
		c.refresh();
		T.that("bank controls: released once it can be", n.active == null && records.stream().anyMatch(r -> r.contains("retrying a failed close")));

		c.refresh();
		n.press.accept(OUTFIT);
		n.active = "player-tag"; // the player opened their own tag or setup
		int closes = (int) n.log.stream().filter(l -> l.startsWith("close")).count();
		c.refresh();
		T.that("bank controls: another view chosen by the player is never closed", "player-tag".equals(n.active)
			&& n.log.stream().filter(l -> l.startsWith("close")).count() == closes + 1);
		n.active = null;
		n.tags = false;
		int opens = (int) n.log.stream().filter(l -> l.startsWith("open")).count();
		n.press.accept(OUTFIT);
		T.that("bank controls: Bank Tags off opens nothing and says why", n.log.stream().filter(l -> l.startsWith("open")).count() == opens
			&& n.outfit.tooltip.contains("Bank Tags"));
		n.tags = true;
		n.refuse = true;
		n.press.accept(OUTFIT);
		T.that("bank controls: a refused view is reported, not assumed", n.active == null && !n.outfit.open && n.outfit.tooltip.contains("try again"));
		com.feralenterprises.raccoon.playtest.r02.runelite.BankNativeLifecycleTests.run(T::that);
	}

	private static com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell cell(int id) {
		return id > 0 ? new com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell(com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell.Kind.OWNED, id, 1, id, "item " + id, "")
			: new com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell(com.feralenterprises.raccoon.playtest.r02.shared.CombatAdvisor.Cell.Kind.EMPTY, 0, 0, 0, "", "");
	}

	private static void phaseMapping() {
		Set<String> open = new HashSet<>(Arrays.asList("STARTING", "LOGIN_SCREEN", "LOGIN_SCREEN_AUTHENTICATOR"));
		for (String s : new String[] {"UNKNOWN", "STARTING", "LOGIN_SCREEN", "LOGIN_SCREEN_AUTHENTICATOR", "LOGGING_IN", "LOADING", "LOGGED_IN", "CONNECTION_LOST", "HOPPING"})
			T.that("phase " + s, ClientPhase.ofGameState(s) == (open.contains(s) ? ClientPhase.OPEN
				: "LOGGED_IN".equals(s) ? ClientPhase.AUTHENTICATED
				: Set.of("CONNECTION_LOST", "LOADING", "HOPPING").contains(s) ? ClientPhase.TRANSITION : ClientPhase.SUSPENDED));
		T.that("phase null fails closed", ClientPhase.ofGameState(null) == ClientPhase.SUSPENDED);
		T.that("phase from a later client fails closed", ClientPhase.ofGameState("LOGGED_IN_V2") == ClientPhase.SUSPENDED);
	}

	private static void profileGuard() throws IOException {
		Path profile = work.resolve("guard-profile");
		Files.createDirectories(profile);
		Path rl = profile.resolve(".runelite");
		T.throwsOn("guard: launcher property unset", () -> ProfileGuard.check(profile.toString(), rl, null), "not started by the R02 playtest launcher");
		T.throwsOn("guard: user.home elsewhere", () -> ProfileGuard.check(work.toString(), rl, profile.toString()), "user.home");
		T.throwsOn("guard: RuneLite folder elsewhere", () -> ProfileGuard.check(profile.toString(), work.resolve(".runelite"), profile.toString()), "RuneLite folder");
		T.throwsOn("guard: no marker", () -> ProfileGuard.check(profile.toString(), rl, profile.toString()), "marker");
		Files.write(profile.resolve(ProfileGuard.MARKER), "something else\n".getBytes(StandardCharsets.UTF_8));
		T.throwsOn("guard: wrong marker", () -> ProfileGuard.check(profile.toString(), rl, profile.toString()), "marker");
		Files.write(profile.resolve(ProfileGuard.MARKER), ProfileGuard.MARKER_CONTENT.getBytes(StandardCharsets.UTF_8));
		T.that("guard: isolated profile accepted", ProfileGuard.check(profile.toString(), rl, profile.toString()).equals(profile.toAbsolutePath().normalize()));
		T.that("guard: marker identical to the launcher's", ProfileGuard.MARKER.equals(PlaytestLauncher.MARKER) && ProfileGuard.MARKER_CONTENT.equals(PlaytestLauncher.MARKER_CONTENT));
	}

	private static final String LANE_BASE = "com.feralenterprises.raccoon.playtest.r02.panel.";

	private static ClassLoader lanes(Map<String, String> sources) throws IOException {
		Path out = Files.createTempDirectory(work, "lanes");
		Compile.into(out, System.getProperty("java.class.path"), sources);
		// Hide real lane classes (an assembled tree has them) so each test sees only its stand-in lanes.
		ClassLoader withoutLanes = new ClassLoader(HostTests.class.getClassLoader()) {
			@Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
				if (name.startsWith(LANE_BASE)) throw new ClassNotFoundException(name);
				return super.loadClass(name, resolve);
			}
		};
		return new URLClassLoader(new URL[] {out.toUri().toURL()}, withoutLanes);
	}

	/** Lane A stand-in: the real entry shape, one Home page that records its scope and every snapshot it receives. */
	private static final String ADVENTURE_ENTRY =
		"package com.feralenterprises.raccoon.playtest.r02.panel.home;\n"
		+ "import com.feralenterprises.raccoon.playtest.r02.shared.*;\n"
		+ "public final class AdventurePanels {\n"
		+ "  public static final java.util.List<String> LOG = new java.util.concurrent.CopyOnWriteArrayList<>();\n"
		+ "  public static java.util.List<RouteRegistration> registrations(java.nio.file.Path inputs, java.nio.file.Path review) throws java.io.IOException {\n"
		+ "    if (!java.nio.file.Files.isRegularFile(review.resolve(\"SHA256SUMS.txt\"))) throw new java.io.IOException(\"no review\");\n"
		+ "    LOG.add(\"loaded on EDT=\" + javax.swing.SwingUtilities.isEventDispatchThread());\n"
		+ "    return java.util.Collections.singletonList(new RouteRegistration(RouteId.HOME, Lane.ADVENTURE.name(), AdventurePanels::page));\n"
		+ "  }\n"
		+ "  static javax.swing.JComponent page(RouteContext c) {\n"
		+ "    String born = String.valueOf(c.snapshot().scope());\n"
		+ "    LOG.add(\"create \" + born);\n"
		+ "    c.onSnapshot(s -> LOG.add(\"page \" + born + \" got \" + s.scope() + \" r\" + s.revision()));\n"
		+ "    return new javax.swing.JPanel();\n"
		+ "  }\n"
		+ "}\n";

	private static String entry(String pkg, String cls, String body) {
		return "package com.feralenterprises.raccoon.playtest.r02.panel." + pkg + ";\nimport com.feralenterprises.raccoon.playtest.r02.shared.*;\n"
			+ "import java.nio.file.Path; import java.util.*;\npublic final class " + cls + " {\n" + body + "\n}\n";
	}

	private static Path laneInputs;
	private static boolean lanesOnClasspath;
	private static String laneInputsSha;

	private static void laneDiscovery() throws Exception {
		laneInputs = work.resolve("stand-in-lane-inputs.zip");
		Files.write(laneInputs, "stand-in lane inputs".getBytes(StandardCharsets.UTF_8));
		laneInputsSha = com.feralenterprises.raccoon.playtest.r02.assembly.FrozenPackageAssets.sha256(Files.readAllBytes(laneInputs));
		Path review = work.resolve("stand-in-review");
		Files.createDirectories(review);
		Files.write(review.resolve("SHA256SUMS.txt"), new byte[] {1});
		ClassLoader plain = HostTests.class.getClassLoader();
		T.that("lanes: entry classes are the lanes' own (A AdventurePanels, B OutfitPanels)",
			Lane.ADVENTURE.entryClass().equals(LANE_BASE + "home.AdventurePanels") && Lane.COMBAT.entryClass().equals(LANE_BASE + "outfit.OutfitPanels")
			&& Lane.ACCOUNT.entryClass().equals(LANE_BASE + "bank.AccountPanels"));
		for (Lane l : Lane.values()) T.that("lanes: " + l + " entry lives in its own write scope",
			l.entryClass().startsWith(LANE_BASE) && l.routes().stream().anyMatch(r -> l.entryClass().startsWith(LANE_BASE + r.id() + ".")));
		lanesOnClasspath = !LaneDiscovery.inspect(plain).entries.isEmpty();
		if (lanesOnClasspath) System.out.println("HostTests: lane entries on the classpath (assembled tree) " + LaneDiscovery.inspect(plain).entries.keySet());
		else T.that("lanes: none on the plain classpath", LaneDiscovery.inspect(plain).absent.size() == Lane.values().length
			&& LaneDiscovery.load(plain, laneInputs, review, null, laneInputsSha).isEmpty());
		Map<String, String> ok = new LinkedHashMap<>();
		ok.put(LANE_BASE + "home.AdventurePanels", ADVENTURE_ENTRY);
		ok.put(LANE_BASE + "outfit.OutfitPanels", entry("outfit", "OutfitPanels",
			"public static List<RouteRegistration> registrations(Path a, Path b) { return Arrays.asList(new RouteRegistration(RouteId.OUTFIT, Lane.COMBAT.name(), c -> new javax.swing.JPanel()), new RouteRegistration(RouteId.CHRONICLE, Lane.COMBAT.name(), c -> new javax.swing.JPanel())); }"));
		ClassLoader two = lanes(ok);
		LaneDiscovery.Inspection in = LaneDiscovery.inspect(two);
		T.that("lanes: present and absent lanes reported", in.entries.keySet().equals(EnumSet.of(Lane.ADVENTURE, Lane.COMBAT)) && in.absent.contains(Lane.ACCOUNT));
		T.that("lanes: no inputs, no lane is called", LaneDiscovery.load(two, null, review, null).isEmpty() && homeLog(two).isEmpty());
		List<RouteRegistration> regs = LaneDiscovery.load(two, laneInputs, review, null, laneInputsSha);
		T.that("lanes: both lanes' routes registered", regs.size() == 3);
		T.that("lanes: entry called off the EDT", homeLog(two).contains("loaded on EDT=false"));
		try { LaneDiscovery.load(two, laneInputs, review, null); T.that("lanes: inputs other than the accepted ZIP refused", false); }
		catch (IOException e) { T.that("lanes: inputs other than the accepted ZIP refused", e.getMessage().contains("not the accepted")); }
		try { LaneDiscovery.load(two, laneInputs, work.resolve("missing-review"), null, laneInputsSha); T.that("lanes: a lane's input failure stops the start", false); }
		catch (IOException e) { T.that("lanes: a lane's input failure stops the start", e.getMessage().contains("ADVENTURE lane could not load")); }
		ClassLoader foreign = lanes(Collections.singletonMap(LANE_BASE + "bank.AccountPanels", entry("bank", "AccountPanels",
			"public static List<RouteRegistration> registrations(Path a, Path b) { return Collections.singletonList(new RouteRegistration(RouteId.OUTFIT, Lane.ACCOUNT.name(), c -> null)); }")));
		T.throwsOn("lanes: registering another lane's route stops the start", () -> load(foreign, review), "does not own");
		ClassLoader owner = lanes(Collections.singletonMap(LANE_BASE + "bank.AccountPanels", entry("bank", "AccountPanels",
			"public static List<RouteRegistration> registrations(Path a, Path b) { return Collections.singletonList(new RouteRegistration(RouteId.BANK, Lane.COMBAT.name(), c -> null)); }")));
		T.throwsOn("lanes: wrong owner name stops the start", () -> load(owner, review), "under owner");
		ClassLoader twice = lanes(Collections.singletonMap(LANE_BASE + "bank.AccountPanels", entry("bank", "AccountPanels",
			"public static List<RouteRegistration> registrations(Path a, Path b) { RouteRegistration r = new RouteRegistration(RouteId.BANK, Lane.ACCOUNT.name(), c -> null); return Arrays.asList(r, r); }")));
		T.throwsOn("lanes: one route registered twice stops the start", () -> load(twice, review), "twice");
		ClassLoader bad = lanes(Collections.singletonMap(LANE_BASE + "bank.AccountPanels", entry("bank", "AccountPanels",
			"public static RouteRegistration registration() { return null; }")));
		T.throwsOn("lanes: old single-route shape refused clearly", () -> LaneDiscovery.inspect(bad), "registrations(Path laneInputsZip, Path frozenReview)");
		ClassLoader boom = lanes(Collections.singletonMap(LANE_BASE + "bank.AccountPanels", entry("bank", "AccountPanels",
			"public static List<RouteRegistration> registrations(Path a, Path b) { throw new IllegalStateException(\"lane bug\"); }")));
		T.throwsOn("lanes: a lane that throws stops the start", () -> load(boom, review), "ACCOUNT lane entry failed");
	}

	private static List<RouteRegistration> load(ClassLoader l, Path review) {
		try { return LaneDiscovery.load(l, laneInputs, review, null, laneInputsSha); } catch (IOException e) { throw new RuntimeException(e); }
	}

	private static void records() throws IOException {
		RunRecord r = RunRecord.memory();
		r.event("scope", "A:1 generation=1");
		r.event("phase", "evil\nline");
		T.that("record: safe event kept", r.has("scope"));
		T.that("record: unsafe text refused, not written", r.has("refused-record") && !String.join("\n", r.lines()).contains("evil"));
		T.throwsOn("record: file names restricted", () -> { try { r.file("../x.txt", "x"); } catch (IOException e) { throw new RuntimeException(e); } }, null);
	}

	private static void pins() throws IOException {
		T.that("pin: launcher and host agree on the package digest", PackagePin.SUMS_SHA256.equals(PlaytestLauncher.PACKAGE_SUMS_SHA256));
		Path fake = work.resolve("fake-package");
		Files.createDirectories(fake);
		try { PackagePin.verify(fake); T.that("pin: folder without sums refused", false); } catch (IOException e) { T.that("pin: folder without sums refused", e.getMessage().contains("SHA256SUMS")); }
		Files.write(fake.resolve("SHA256SUMS.txt"), "00  Project-Raccoon-R02.html\n".getBytes(StandardCharsets.UTF_8));
		Files.write(fake.resolve("Project-Raccoon-R02.html"), "<html></html>".getBytes(StandardCharsets.UTF_8));
		try { PackagePin.verify(fake); T.that("pin: other package refused", false); } catch (IOException e) { T.that("pin: other package refused", e.getMessage().contains("not the accepted R02 package")); }
		try { PlaytestSession.Package.load(fake); T.that("pin: session load refuses other package", false); } catch (IOException e) { T.that("pin: session load refuses other package", true); }
	}

	private static void nameAudit() {
		Registry r = new Registry(Arrays.asList(new ItemDef(4550, "Bullseye lantern", false, "x"), new ItemDef(1, "Toolkit, old", false, "x"),
			new ItemDef(2, "Cannonball", false, "x")), Collections.emptyList());
		Map<Integer, String> nat = new LinkedHashMap<>();
		nat.put(4550, "Bullseye lantern");
		nat.put(1, "Toolkit");
		NameAudit.Result a = NameAudit.run(r, nat::get);
		T.that("name audit: counts", a.checked == 3 && a.mismatches == 1 && a.unresolved == 1);
		T.that("name audit: csv", a.csv.startsWith("item_id,fixture_name,native_name,verdict\n1,\"Toolkit, old\",Toolkit,MISMATCH\n2,Cannonball,,UNRESOLVED\n4550,Bullseye lantern,Bullseye lantern,MATCH\n"));
	}

	private static void assetIds() {
		T.that("assets: frozen ids", "PR-028".equals(HostAssets.assetId(ArtKey.SURFACE_FIELDSTONE)) && "SIG-03".equals(HostAssets.assetId(ArtKey.SCENE_FOOTER)));
		T.that("assets: non-frozen kit files resolve to fallback", HostAssets.assetId(ArtKey.FRAME_STONE_NINE_SLICE) == null && HostAssets.assetId(ArtKey.DIVIDER_PAW) == null);
	}

	/** What the host, the RuneLite glue and the launcher can reach, read from the compiled bytecode. */
	private static void forbiddenApis() throws IOException {
		Path classes = build.resolve("classes/java");
		ClassScan r02 = ClassScan.of(classes.resolve("r02"));
		ClassScan glue = ClassScan.of(classes.resolve("hostPlugin"));
		ClassScan launcher = ClassScan.of(classes.resolve("launcher"));
		ClassScan isolation = ClassScan.of(classes.resolve("isolation"));
		T.that("scan: preferences isolation uses no RuneLite, Raccoon UI or network class", isolation.classes == 2
			&& none(isolation.types, "net/runelite/", "com/feralenterprises/raccoon/ui/", "com/feralenterprises/raccoon/playtest/r02/", "java/net/"));
		T.that("scan: classes found", r02.classes > 40 && glue.classes >= 4 && launcher.classes >= 2);
		T.that("scan: R02 module has no RuneLite reference", none(r02.types, "net/runelite/"));
		for (ClassScan s : Arrays.asList(r02, glue, launcher)) {
			T.that("scan: no network classes", none(s.types, "java/net/Socket", "java/net/URL", "java/net/HttpURLConnection", "java/net/http/",
				"java/net/DatagramSocket", "java/net/InetAddress", "javax/net/", "okhttp3/", "java/rmi/"));
		}
		Set<String> allowed = new HashSet<>(Arrays.asList("net/runelite/api/Client", "net/runelite/api/GameState", "net/runelite/api/ItemComposition",
			"net/runelite/api/Constants", "net/runelite/api/SpritePixels", "net/runelite/api/widgets/ItemQuantityMode",
			"net/runelite/api/events/GameStateChanged", "net/runelite/client/RuneLite", "net/runelite/client/callback/ClientThread",
			"net/runelite/client/eventbus/Subscribe", "net/runelite/client/game/ItemManager", "net/runelite/client/game/SpriteManager",
			"net/runelite/client/plugins/Plugin", "net/runelite/client/plugins/PluginDescriptor", "net/runelite/client/ui/ClientToolbar",
			"net/runelite/client/ui/NavigationButton", "net/runelite/client/ui/NavigationButton$Builder", "net/runelite/client/ui/PluginPanel",
			"net/runelite/client/ui/FontManager", "net/runelite/client/util/AsyncBufferedImage", "net/runelite/client/externalplugins/ExternalPluginManager",
			// PLAY mode live readings (owner repair): read-only account state of the signed-in player.
			"net/runelite/api/Player", "net/runelite/api/Skill", "net/runelite/api/Item", "net/runelite/api/ItemContainer",
			"net/runelite/api/events/StatChanged", "net/runelite/api/events/ItemContainerChanged", "net/runelite/api/gameval/InventoryID",
			// P0 round 2: the tick re-poll of worn items and inventory (an event only; nothing is written or sent).
			"net/runelite/api/events/GameTick",
			// Solis review of #14: the bank capture gate reads bank widget visibility (root, items, PIN); read-only.
			"net/runelite/api/widgets/Widget", "net/runelite/api/widgets/WidgetItem", "net/runelite/client/ui/overlay/WidgetItemOverlay",
			// Owner native at 06c7155: the appearance confirms nothing is worn when the server sends no worn container.
			"net/runelite/api/PlayerComposition",
			// R02 Current Activity (Burrow's engine): game messages and the local player's tile; read-only, nothing sent.
			"net/runelite/api/events/ChatMessage", "net/runelite/api/ChatMessageType", "net/runelite/api/MessageNode",
			"net/runelite/api/coords/WorldPoint",
			// Account intelligence (checkpoint 7): the glue only hands the host the event bus to (un)register the
			// intelligence subscriber; native reads live in the intelligence module, not in this glue.
			"net/runelite/client/eventbus/EventBus",
			// Injected public Hiscores service is handed to native intelligence; glue must not call it directly.
			"net/runelite/client/hiscore/HiscoreClient",
			// Best in Bank (BIB-001): the world's MEMBERS flag decides members-equipment eligibility.
			"net/runelite/api/WorldType",
			// Session recovery reads native loot, item menu observations and the active RS profile.
			"net/runelite/api/events/MenuOptionClicked", "net/runelite/client/game/ItemStack",
			// ACT-02 Prison of Ræun: the clicked menu action type and game-object id, read only; nothing consumed or reprioritised.
			"net/runelite/api/MenuAction",
			"net/runelite/client/events/ClientShutdown",
			"net/runelite/client/plugins/loottracker/LootReceived", "net/runelite/http/api/loottracker/LootRecordType",
			"net/runelite/client/config/RuneScapeProfile", "net/runelite/client/config/RuneScapeProfileType",
			// BIB-001.4 (PAR-05, owner request): the player's own bank preparation controls. Two client-only header
			// click targets, a drawing overlay and one temporary Bank Tags view through its public API; the method subsets are below.
			"net/runelite/api/FontTypeFace", "net/runelite/api/Point",
			"net/runelite/client/ui/overlay/Overlay", "net/runelite/client/ui/overlay/OverlayPosition",
			"net/runelite/client/ui/overlay/OverlayLayer", "net/runelite/client/ui/overlay/OverlayManager", "net/runelite/api/ScriptEvent", "net/runelite/api/events/ScriptPostFired",
			// PREP-T01-R3 publishes at native hydration and follows native tab identity.
			"net/runelite/api/events/ScriptPreFired", "net/runelite/client/events/ProfileChanged", "net/runelite/client/events/ConfigChanged",
			"net/runelite/client/config/Config", "net/runelite/client/config/ConfigGroup", "net/runelite/client/config/ConfigItem",
			"net/runelite/client/plugins/PluginInstantiationException", "net/runelite/client/util/Text",
			"net/runelite/client/util/LinkBrowser",
			"net/runelite/client/plugins/bank/BankSearch", "net/runelite/client/plugins/banktags/BankTagsService",
			"net/runelite/client/plugins/banktags/tabs/TabManager", "net/runelite/client/plugins/banktags/tabs/TagTab",
			"net/runelite/api/widgets/JavaScriptCallback", "net/runelite/api/widgets/WidgetPositionMode", "net/runelite/api/widgets/WidgetSizeMode",
			"net/runelite/api/widgets/WidgetType", "net/runelite/client/plugins/PluginManager",
			"net/runelite/client/config/ConfigManager", "net/runelite/client/config/ConfigProfile", "net/runelite/client/plugins/banktags/BankTag",
			"net/runelite/client/plugins/banktags/BankTagsConfig", "net/runelite/client/plugins/banktags/BankTagsPlugin",
			"net/runelite/client/plugins/banktags/TagManager", "net/runelite/client/plugins/banktags/tabs/Layout",
			"net/runelite/client/plugins/banktags/tabs/LayoutManager",
			// PVP-001 (owner, 2026-12-12): the PvP page reads the local player's own fight signals (hitsplats on or by
			// this character, its death, a splash on its own target, its prayers, skull and Hitpoints) and whether any
			// loaded player is attacking it (yes/no only; no other player is named, kept or shown). Read-only, nothing sent.
			"net/runelite/api/Actor", "net/runelite/api/Hitsplat", "net/runelite/api/Prayer", "net/runelite/api/WorldView",
			"net/runelite/api/IndexedObjectSet", "net/runelite/api/events/HitsplatApplied", "net/runelite/api/events/ActorDeath",
			"net/runelite/api/events/GraphicChanged"));
		List<String> extra = new ArrayList<>();
		for (String t : glue.types) if (t.startsWith("net/runelite/") && !allowed.contains(t)) extra.add(t);
		T.that("scan: RuneLite glue uses only the allowed types " + extra, extra.isEmpty());
		T.that("scan: Hiscores glue only injects the public service", subset(glue.methods, "net/runelite/client/hiscore/HiscoreClient."));
		// PVP-001: other players are only asked who they are interacting with (to answer "is this character attacked");
		// no name, appearance, equipment or prayer of another player is read. Hitsplats and events are read-only.
		T.that("scan: PvP reads only fight signals", subset(glue.methods, "net/runelite/api/Actor.", "getInteracting", "hasSpotAnim")
			&& subset(glue.methods, "net/runelite/api/WorldView.", "players")
			&& subset(glue.methods, "net/runelite/api/IndexedObjectSet.", "iterator")
			&& subset(glue.methods, "net/runelite/api/Hitsplat.", "getAmount", "getHitsplatType", "isMine")
			&& subset(glue.methods, "net/runelite/api/events/HitsplatApplied.", "getActor", "getHitsplat")
			&& subset(glue.methods, "net/runelite/api/events/ActorDeath.", "getActor")
			&& subset(glue.methods, "net/runelite/api/events/GraphicChanged.", "getActor"));
		List<String> clientCalls = new ArrayList<>();
		for (String m : glue.methods) if (m.startsWith("net/runelite/api/Client.")) clientCalls.add(m);
		// Read-only calls only; which of them run in which launch is proven functionally by LiveTests (REVIEW: getGameState only).
		T.that("scan: Client calls are the read-only set " + clientCalls, new HashSet<>(Arrays.asList("net/runelite/api/Client.getGameState",
			"net/runelite/api/Client.getAccountHash", "net/runelite/api/Client.getLocalPlayer", "net/runelite/api/Client.getRealSkillLevel",
			"net/runelite/api/Client.getSkillExperience", "net/runelite/api/Client.getItemContainer",
			"net/runelite/api/Client.getWidget", "net/runelite/api/Client.getVarbitValue",
			// R02 Current Activity: map regions and the varps Burrow's rule adapters read (read-only).
			"net/runelite/api/Client.getMapRegions", "net/runelite/api/Client.getVarpValue",
			"net/runelite/api/Client.isClientThread", "net/runelite/api/Client.createItemSprite",
			"net/runelite/api/Client.getWorldType", "net/runelite/api/Client.getMouseCanvasPosition",
			"net/runelite/api/Client.getMouseCurrentButton", "net/runelite/api/Client.isMenuOpen",
			"net/runelite/api/Client.getDraggedWidget",
			// PVP-001: the local player's boosted Hitpoints and own prayers; the loaded players for the contact yes/no.
			"net/runelite/api/Client.getBoostedSkillLevel", "net/runelite/api/Client.isPrayerActive",
			"net/runelite/api/Client.getTopLevelWorldView")).containsAll(clientCalls) && clientCalls.contains("net/runelite/api/Client.getGameState"));
		// P0 round 2: getItemPrice reads RuneLite's own Grand Exchange guide price for live Bank Memory (read-only, no network of ours).
		T.that("scan: native item sprite pixels only converted to an image", subset(glue.methods, "net/runelite/api/SpritePixels.", "toBufferedImage"));
		T.that("scan: item manager used only for names, images and RuneLite's guide prices", subset(glue.methods, "net/runelite/client/game/ItemManager.", "getItemComposition", "getImage", "getItemPrice", "getItemOutline"));
		T.that("scan: swap overlay only reads current item widget geometry and quantity",
			subset(glue.methods, "net/runelite/api/widgets/WidgetItem.", "getWidget", "getCanvasBounds", "getQuantity"));
		T.that("scan: event bus used only to register and unregister host subscribers", subset(glue.methods, "net/runelite/client/eventbus/EventBus.", "register", "unregister"));
		// Bank controls use two client-only click targets and shorten the title of their own selected view.
		T.that("scan: widgets only used for bank geometry, click targets, temporary title and reading the native rail", subset(glue.methods, "net/runelite/api/widgets/Widget.",
			"getType", "getClickMask", "getParent", "getRelativeX", "getRelativeY", "getWidth", "getHeight", "getScrollX",
			"getOriginalX", "getOriginalY", "getOriginalWidth", "getOriginalHeight", "getActions", "hasListener", "getXPositionMode", "getYPositionMode", "getXTextAlignment", "getWidthMode", "getHeightMode",
			"isHidden", "getBounds", "getScrollY", "getChildren", "getDynamicChildren", "getItemId", "setChildren", "getIndex", "createChild", "getText", "getFont", "setText", "setTextColor", "setName", "getName",
			"setHidden", "setPos", "setSize", "setAction", "clearActions", "setOnOpListener", "setHasListener", "setClickMask", "setNoClickThrough",
			"revalidate"));
		T.that("scan: the overlay manager only adds and removes overlays",
			subset(glue.methods, "net/runelite/client/ui/overlay/OverlayManager.", "add", "remove"));
		T.that("scan: Bank Tags view access is restricted to selection, layout and release", subset(glue.methods, "net/runelite/client/plugins/banktags/BankTagsPlugin.",
			"openTag", "closeBankTag", "getActiveTag", "getActiveLayout", "getInjector"));
		T.that("scan: Bank Tags membership is only registered, unregistered and checked for a name clash", subset(glue.methods,
			"net/runelite/client/plugins/banktags/TagManager.", "registerTag", "unregisterTag", "getItemsForTag", "isHidden"));
		T.that("scan: Bank Tags layouts use the native load/save/remove APIs", subset(glue.methods,
			"net/runelite/client/plugins/banktags/tabs/LayoutManager.", "loadLayout", "removeLayout", "saveLayout"));
		T.that("scan: plugin manager only finds Bank Tags and supports the explicit off action", subset(glue.methods, "net/runelite/client/plugins/PluginManager.", "getPlugins", "isPluginEnabled", "setPluginEnabled", "stopPlugin"));
		T.that("scan: Bank Tags config only reads tab availability and handles remembered selection", subset(glue.methods, "net/runelite/client/plugins/banktags/BankTagsConfig.", "tabs", "tab"));
		T.that("scan: config reads profile/import sources and writes authorized preferences or saved tab keys", subset(glue.methods,
			"net/runelite/client/config/ConfigManager.", "getProfile", "getRSProfileKey", "getRSProfiles",
			"getRSProfileConfigurationKeys", "getConfiguration", "setConfiguration", "unsetConfiguration", "getConfig"));
		T.that("scan: saved rail reads native tab identity and refreshes the active view only",
			subset(glue.methods, "net/runelite/client/plugins/banktags/tabs/TabManager.", "getTabs")
			&& subset(glue.methods, "net/runelite/client/plugins/banktags/tabs/TagTab.", "getTag")
			&& subset(glue.methods, "net/runelite/client/plugins/banktags/BankTagsService.", "getActiveTag", "closeBankTag")
			&& subset(glue.methods, "net/runelite/client/plugins/banktags/tabs/Layout.", "<init>", "getLayout", "getTag", "setItemAtPos")
			&& subset(glue.methods, "net/runelite/client/plugins/bank/BankSearch.", "layoutBank")
			&& subset(glue.methods, "net/runelite/client/events/ConfigChanged.", "getGroup", "getKey")
			&& subset(glue.methods, "net/runelite/client/util/Text.", "standardize", "fromCSV", "toCSV", "removeTags"));
		T.that("scan: configuration profile identity and pre-init script are read-only",
			subset(glue.methods, "net/runelite/client/config/ConfigProfile.", "getId")
				&& subset(glue.methods, "net/runelite/api/events/ScriptPreFired.", "getScriptId"));
		T.that("scan: shutdown only registers the session write receipt", subset(glue.methods,
			"net/runelite/client/events/ClientShutdown.", "waitFor"));
		T.that("scan: item menu observations are read-only", subset(glue.methods,
			"net/runelite/api/events/MenuOptionClicked.", "isConsumed", "getMenuOption", "getItemId", "isItemOp",
			// ACT-02: Ræun course-object evidence reads the game-object id and menu action of an already-delivered click.
			"getId", "getMenuAction"));
		T.that("scan: launcher uses no RuneLite or host class", none(launcher.types, "net/runelite/", "com/feralenterprises/raccoon/playtest/r02/", "com/feralenterprises/raccoon/ui/"));
	}

	private static boolean none(Set<String> types, String... prefixes) {
		for (String t : types) for (String p : prefixes) if (t.startsWith(p)) { System.out.println("  forbidden reference " + t); return false; }
		return true;
	}

	private static boolean subset(Set<String> methods, String owner, String... names) {
		Set<String> ok = new HashSet<>(Arrays.asList(names));
		for (String m : methods) if (m.startsWith(owner) && !ok.contains(m.substring(owner.length()))) { System.out.println("  unexpected call " + m); return false; }
		return true;
	}

	private static void artifacts() throws IOException {
		for (String jar : new String[] {"raccoon-ui-framework.jar", "raccoon-ui-workbench.jar"}) {
			Path p = build.resolve("libs").resolve(jar);
			if (!Files.exists(p)) { T.that(jar + " built", false); continue; }
			try (JarFile j = new JarFile(p.toFile())) {
				T.that(jar + " has no playtest, host or launcher classes", j.stream().noneMatch(e -> e.getName().contains("/playtest/") || e.getName().contains("net/runelite")));
			}
		}
	}

	// ------------------------------------------------------------------ with the frozen package

	private static <V> V edt(Callable<V> c) throws Exception {
		AtomicReference<V> out = new AtomicReference<>();
		AtomicReference<Exception> err = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> { try { out.set(c.call()); } catch (Exception e) { err.set(e); } });
		if (err.get() != null) throw err.get();
		return out.get();
	}

	private static void flush() throws Exception { edt(() -> null); }

	private static void packageLoad(PlaytestSession.Package pkg) throws Exception {
		T.that("package: verified root", Files.isRegularFile(pkg.root.resolve("SHA256SUMS.txt")));
		T.that("package: parent folder also accepted", PackagePin.verify(pkg.root.getParent()).equals(pkg.root) || !Files.isDirectory(pkg.root.getParent().resolve("Project-Raccoon-R02")));
		try {
			edt(() -> PlaytestSession.Package.load(pkgDir));
			T.that("package: load refused on the EDT", false);
		} catch (IllegalStateException e) {
			T.that("package: load refused on the EDT", e.getMessage().contains("off the EDT"));
		}
		Registry r = pkg.data.registry();
		T.that("native naming: 4550 is Bullseye lantern", "Bullseye lantern".equals(r.itemName(4550)));
		T.that("native naming: earlier corrections kept", "Bird house".equals(r.itemName(21512)) && "Iban's staff".equals(r.itemName(1409)) && "Fishing potion(2)".equals(r.itemName(153)));
		T.that("tradeability: Helm of Neitiznot tradeable", r.item(10828).map(ItemDef::tradeable).orElse(false));
		T.that("assets: no frozen file refused", pkg.assets.refused().isEmpty());
		// Lane C: lane item sprites as the last source, exact id, only when verified by the archive's own sums.
		java.awt.image.BufferedImage png = new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.io.ByteArrayOutputStream pngBytes = new java.io.ByteArrayOutputStream();
		javax.imageio.ImageIO.write(png, "png", pngBytes);
		byte[] good = pngBytes.toByteArray();
		Path zip = work.resolve("stand-in-lane-pack.zip");
		try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(Files.newOutputStream(zip))) {
			String sums = com.feralenterprises.raccoon.playtest.r02.assembly.FrozenPackageAssets.sha256(good) + "  shared/osrs-items/12788.png\n"
				+ com.feralenterprises.raccoon.playtest.r02.assembly.FrozenPackageAssets.sha256(good) + "  shared/osrs-items/23971.png\n";
			for (String[] e : new String[][] {{"R02-Lane-Inputs/SHA256SUMS", null}, {"R02-Lane-Inputs/shared/osrs-items/12788.png", "good"}, {"R02-Lane-Inputs/shared/osrs-items/23971.png", "bad"}}) {
				z.putNextEntry(new java.util.zip.ZipEntry(e[0]));
				z.write(e[1] == null ? sums.getBytes(StandardCharsets.UTF_8) : "good".equals(e[1]) ? good : new byte[] {1, 2, 3});
				z.closeEntry();
			}
		}
		String zipSha = com.feralenterprises.raccoon.playtest.r02.assembly.FrozenPackageAssets.sha256(Files.readAllBytes(zip));
		T.that("assets: bank item without a package sprite has none before the lane pack", pkg.assets.item(12788) == null);
		try { com.feralenterprises.raccoon.playtest.r02.assembly.LaneInputsArchive.open(zip); T.that("lane pack: other archive refused", false); }
		catch (IOException e) { T.that("lane pack: other archive refused", e.getMessage().contains("not the accepted")); }
		com.feralenterprises.raccoon.playtest.r02.assembly.LaneInputsArchive pack = com.feralenterprises.raccoon.playtest.r02.assembly.LaneInputsArchive.open(zip, zipSha);
		java.awt.image.BufferedImage packaged = pkg.assets.item(359);
		pkg.assets.withLaneSprites(pack);
		T.that("lane pack: verified sprite fills the gap by exact id", pkg.assets.item(12788) != null && pkg.assets.item(12788).getWidth() == 4);
		T.that("lane pack: a file that fails its sum is never used", pack.bytes("shared/osrs-items/23971.png") == null && pkg.assets.item(23971) == null);
		T.that("lane pack: package sprites still come first", packaged != null && pkg.assets.item(359) != null && pkg.assets.item(359).getWidth() == packaged.getWidth());
		java.awt.image.BufferedImage stone = new HostAssets(pkg.assets, null).art(ArtKey.SURFACE_FIELDSTONE);
		T.that("assets: PR-028 fieldstone bound to its embedded copy by manifest hash", stone != null && stone.getWidth() == 160 && stone.getHeight() == 160);
		T.that("assets: an id with no file and no hashed copy stays unresolved", pkg.assets.art("PR-999") == null);
	}

	@SuppressWarnings("unchecked")
	private static List<String> homeLog(ClassLoader l) throws Exception {
		return (List<String>) l.loadClass(LANE_BASE + "home.AdventurePanels").getField("LOG").get(null);
	}

	private static void session(PlaytestSession.Package pkg) throws Exception {
		ClassLoader laneLoader = lanes(Collections.singletonMap(LANE_BASE + "home.AdventurePanels", ADVENTURE_ENTRY));
		List<RouteRegistration> regs = LaneDiscovery.load(laneLoader, laneInputs, pkg.root, null, laneInputsSha);
		List<String> log = homeLog(laneLoader);
		RunRecord rec = RunRecord.memory();
		PlaytestSession s = edt(() -> new PlaytestSession(pkg, new DefaultFontSource(), null, regs, rec));
		T.that("session: 13 routes awaiting lanes with Home registered", s.composition().unregisteredRoutes().size() == RouteId.values().length - 1);
		edt(() -> { s.start(ClientPhase.OPEN); return null; });
		FixtureSnapshot a1 = s.fixtures().current();
		T.that("session: starts on Demo A", a1 != null && "A".equals(a1.scope().account()) && a1.revision() == 1);
		T.that("session: shell shows account data", s.shell().presence() == null && a1.scope().equals(s.shell().scope()));
		T.that("session: Home page created for A", log.contains("create A:1"));
		int discards = s.shell().pageDiscards();
		edt(() -> s.vary("bank", x -> x.withBank(BankState.HISTORICAL)));
		T.that("session: same-scope variation is a newer revision", s.fixtures().current().revision() == 2 && s.fixtures().current().scope().equals(a1.scope()));
		T.that("session: variation keeps pages and reaches them", s.shell().pageDiscards() == discards && log.contains("page A:1 got A:1 r2"));
		T.throwsOn("session: a variation cannot change the scope", () -> { try { edt(() -> s.vary("x", x -> com.feralenterprises.raccoon.playtest.r02.assembly.FrozenScenarios.Selection.demoB(99))); } catch (Exception e) { throw new RuntimeException(e.getMessage(), e); } }, "keep the scope");
		edt(() -> { s.shell().navigator().navigate(RouteId.BANK.id()); return null; });
		edt(() -> s.selectAccount("B"));
		FixtureSnapshot b = s.fixtures().current();
		T.that("session: B is a new scope", "B".equals(b.scope().account()) && b.scope().epoch() > a1.scope().epoch() && b.revision() == 1);
		T.that("session: switching account discards pages and resets to Home", s.shell().pageDiscards() > discards && RouteId.HOME.id().equals(s.shell().navigator().current()));
		edt(() -> s.vary("archive", x -> x.withArchive(ArchiveState.PARTIAL)));
		T.that("session: A's page never receives B's data", log.stream().noneMatch(l -> l.startsWith("page A:1 got B")));
		T.that("session: B's page receives B's revision", log.stream().anyMatch(l -> l.matches("page B:\\d+ got B:\\d+ r2")));
		T.that("session: B has no page subscription leak", s.composition().openPageSubscriptions() == 1);
		// Account-scope guard.
		int genBefore = s.fixtures().generation();
		FixtureSnapshot queued = b;
		edt(() -> { s.clientPhase(ClientPhase.SUSPENDED); return null; });
		T.that("guard: suspension hides every value", s.shell().presence() == StateNotice.Presence.UNAVAILABLE && s.suspended());
		T.that("guard: suspension closes page subscriptions", s.composition().openPageSubscriptions() == 0);
		T.that("guard: suspension retires the generation", s.fixtures().generation() > genBefore);
		int rejected = s.fixtures().rejected();
		edt(() -> s.fixtures().publish(queued));
		T.that("guard: a queued publication from before is refused", s.fixtures().rejected() == rejected + 1);
		T.that("guard: controls refused while suspended", !edt(() -> s.selectAccount("A")) && !edt(() -> s.vary("bank", x -> x)) && rec.has("refused"));
		edt(() -> { s.clientPhase(ClientPhase.SUSPENDED); return null; });
		int logSize = log.size();
		edt(() -> { s.clientPhase(ClientPhase.OPEN); return null; });
		FixtureSnapshot b2 = s.fixtures().current();
		T.that("guard: resume publishes a fresh scope for the same simulated account", "B".equals(b2.scope().account()) && b2.scope().epoch() > b.scope().epoch() && s.shell().presence() == null);
		T.that("guard: resume keeps the chosen variations", s.selection().archive == ArchiveState.PARTIAL);
		T.that("guard: resume rebuilds pages", log.subList(logSize, log.size()).contains("create " + b2.scope()));
		edt(() -> s.selectAccount("A"));
		T.that("session: A again is never A's first scope", s.fixtures().current().scope().epoch() > b2.scope().epoch() && !s.fixtures().current().scope().equals(a1.scope()));
		edt(() -> s.selectAccount(null));
		T.that("session: signed out", !s.fixtures().current().scope().signedIn());
		edt(() -> { s.fixtures().dispatch(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureAction.of(
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureAction.Kind.SWITCH_SCENARIO, "B")); return null; });
		T.that("session: SWITCH_SCENARIO action switches the simulated account", "B".equals(s.fixtures().current().scope().account()));
		edt(() -> s.vary("bank", x -> x.withBank(BankState.EMPTY)));
		int epochBeforeReset = s.fixtures().current().scope().epoch();
		edt(() -> { s.fixtures().dispatch(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureAction.of(
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureAction.Kind.RESET_OBSERVATIONS)); return null; });
		T.that("session: Settings reset restores the account's default observations as a fresh scope",
			"B".equals(s.fixtures().current().scope().account()) && s.selection().bank == BankState.POPULATED
			&& s.fixtures().current().scope().epoch() > epochBeforeReset && s.fixtures().current().revision() == 1);
		// Teardown.
		FixtureSnapshot beforeDispose = s.fixtures().current();
		int rejectedBefore = s.fixtures().rejected();
		edt(() -> {
			// Queued by a lane or the controls before the final disposal, delivered after it (Feral's disposal fence).
			s.fixtures().publishLater(FixtureSnapshot.builder(beforeDispose.scope()).generation(beforeDispose.generation()).revision(beforeDispose.revision() + 1).build());
			s.dispose();
			return null;
		});
		flush();
		Map<String, Integer> t = s.teardownReport();
		T.that("teardown: everything released " + t, PlaytestSession.clean(t) && t.size() == 5 && Integer.valueOf(0).equals(t.get("dispatcherNotRetired")));
		T.that("fence: a publication queued before the final disposal never applies", s.fixtures().current() == beforeDispose
			&& s.fixtures().rejected() == rejectedBefore + 1 && s.fixtures().retired());
		edt(() -> { s.dispose(); s.clientPhase(ClientPhase.SUSPENDED); return null; });
		T.that("teardown: idempotent; later calls ignored", s.teardownReport() == t && !edt(() -> s.selectAccount("A")));
		T.that("record: session events written", rec.has("session") && rec.has("scope") && rec.has("phase") && rec.has("teardown"));
	}

	private static void startSuspended(PlaytestSession.Package pkg) throws Exception {
		PlaytestSession s = edt(() -> new PlaytestSession(pkg, new DefaultFontSource(), null, Collections.emptyList(), RunRecord.memory()));
		edt(() -> { s.start(ClientPhase.SUSPENDED); return null; });
		T.that("guard: started while signed in shows nothing", s.fixtures().current() == null && s.shell().presence() == StateNotice.Presence.UNAVAILABLE);
		edt(() -> { s.clientPhase(ClientPhase.OPEN); return null; });
		T.that("guard: first OPEN publishes Demo A", s.fixtures().current() != null && "A".equals(s.fixtures().current().scope().account()));
		edt(() -> { s.dispose(); return null; });
		T.that("teardown: clean after suspended start", PlaytestSession.clean(s.teardownReport()));
	}

	@SuppressWarnings("unchecked")
	private static void controls(PlaytestSession.Package pkg) throws Exception {
		PlaytestSession s = edt(() -> new PlaytestSession(pkg, new DefaultFontSource(), null, Collections.emptyList(), RunRecord.memory()));
		PlaytestControls c = edt(() -> { s.start(ClientPhase.OPEN); return new PlaytestControls(s); });
		List<RDropdown<?>> d = new ArrayList<>();
		for (Component k : c.getComponents()) if (k instanceof RDropdown) d.add((RDropdown<?>) k);
		T.that("controls: six dropdowns", d.size() == 6);
		RDropdown<String> account = (RDropdown<String>) d.get(0);
		RDropdown<BankState> bank = (RDropdown<BankState>) d.get(1);
		edt(() -> account.select("B"));
		T.that("controls: account dropdown switches the simulated account", "B".equals(s.selection().account));
		edt(() -> bank.select(BankState.EMPTY));
		T.that("controls: bank dropdown varies the scope", s.selection().bank == BankState.EMPTY && s.fixtures().current().revision() == 2);
		edt(() -> { s.clientPhase(ClientPhase.SUSPENDED); return null; });
		T.that("controls: disabled while suspended", d.stream().noneMatch(Component::isEnabled));
		edt(() -> { s.clientPhase(ClientPhase.OPEN); return null; });
		T.that("controls: enabled again and show the restored selection", d.stream().allMatch(Component::isEnabled) && "B".equals(account.selected()) && bank.selected() == BankState.EMPTY);
		edt(() -> { s.selectAccount(null); return null; });
		T.that("controls: signed out leaves only the account control", d.get(0).isEnabled() && d.subList(1, 6).stream().noneMatch(Component::isEnabled));
		edt(() -> { s.dispose(); return null; });
		T.that("teardown: clean with controls mounted", PlaytestSession.clean(s.teardownReport()));
	}

	/**
	 * Owner report (PLAY): simulated-data controls must not exist in PLAY and must never reach live observations, even
	 * indirectly (a page dispatching SWITCH_SCENARIO, RESET_OBSERVATIONS or REFRESH_CAPTURE, or a direct session call).
	 */
	private static void playSeparation(PlaytestSession.Package pkg) throws Exception {
		Map<RouteId, com.feralenterprises.raccoon.playtest.r02.shared.RouteContext> contexts = new java.util.EnumMap<>(RouteId.class);
		List<RouteRegistration> routes = new ArrayList<>();
		for (RouteId route : RouteId.values()) {
			routes.add(new RouteRegistration(route, com.feralenterprises.raccoon.playtest.r02.shared.Lane.owning(route).name(), context -> {
				contexts.put(route, context);
				return new JPanel();
			}));
		}
		PlaytestSession s = edt(() -> new PlaytestSession(pkg, new DefaultFontSource(), null, routes, RunRecord.memory()));
		edt(() -> { s.setMode(PlaytestSession.Mode.PLAY); s.start(ClientPhase.OPEN); return null; });
		checkNeutral(s, "Signed out");
		crawl(s);
		T.that("PLAY signed out mounts Home, Settings and static reference routes only", contexts.keySet().equals(Set.of(
			RouteId.HOME, RouteId.SETTINGS, RouteId.OUTFIT, RouteId.PATHFINDER, RouteId.CHRONICLE, RouteId.FRIENDS)));
		edt(() -> {
			var settings = contexts.get(RouteId.SETTINGS);
			T.that("PLAY signed out Settings is outside preview", !settings.preview());
			settings.setAppearance(settings.appearance().withSize(com.feralenterprises.raccoon.playtest.r02.fixture.Appearance.Size.LARGE));
			return null;
		});
		T.that("PLAY signed out can change typography", s.fixtures().appearance().size().name().equals("LARGE"));
		T.that("PLAY dispatcher refuses directly offered demo and signed-out fixture snapshots", edt(() -> {
			int generation = s.fixtures().generation();
			return !s.fixtures().publish(com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures.demoA(generation, 2))
				&& !s.fixtures().publish(com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures.signedOut(generation, 2));
		}));
		T.that("PLAY at the login screen: simulated account selection and variations are refused",
			!edt(() -> s.selectAccount("B")) && !edt(() -> s.vary("bank", x -> x)));
		edt(() -> { s.clientPhase(ClientPhase.AUTHENTICATED); return null; });
		checkNeutral(s, "Waiting for account data");
		LiveObservation o = LiveObservation.builder(LiveObservation.accountKey(77L), Instant.parse("2026-11-29T12:00:00Z"))
			.skill("ATTACK", 70, 737_627L).equipment(Collections.singletonMap(4151, 1L)).inventory(Collections.singletonMap(385, 4L)).build();
		edt(() -> s.live(o));
		FixtureSnapshot live = edt(() -> s.fixtures().current());
		T.that("PLAY signed in: the live reading is shown", live != null && live.scope().live());
		for (FixtureAction.Kind k : FixtureAction.Kind.values()) {
			FixtureAction a = k == FixtureAction.Kind.SWITCH_SCENARIO ? FixtureAction.of(k, "B") : FixtureAction.of(k);
			edt(() -> { s.fixtures().dispatch(a); return null; });
		}
		edt(() -> s.selectAccount("A"));
		edt(() -> s.vary("bank", x -> x));
		FixtureSnapshot after = edt(() -> s.fixtures().current());
		T.that("PLAY signed in: no fixture action or simulated control changes the live observation (scope "
			+ after.scope() + ", revision " + after.revision() + ")", after == live && after.scope().live());
		crawl(s);
		T.that("PLAY authenticated visits every route", contexts.keySet().size() == RouteId.values().length);
		var oldBankPage = contexts.get(RouteId.BANK);
		edt(() -> { s.clientPhase(ClientPhase.TRANSITION); return null; });
		checkNeutral(s, "Waiting for the game connection");
		T.that("PLAY transition blocks live readings until the client reconnects", !edt(() -> s.live(o)));
		edt(() -> { s.clientPhase(ClientPhase.AUTHENTICATED); s.live(o); return null; });
		T.that("PLAY after the hop shows the same account again", s.fixtures().current().scope().account().equals(o.accountKey()));
		edt(() -> { s.clientPhase(ClientPhase.OPEN); return null; });
		checkNeutral(s, "Signed out");
		contexts.clear();
		crawl(s);
		T.that("PLAY after logout does not reconstruct personal pages", !contexts.containsKey(RouteId.BANK) && !contexts.containsKey(RouteId.ACTIVITY));
		LiveObservation b = LiveObservation.builder(LiveObservation.accountKey(78L), o.observedAt()).build();
		edt(() -> { s.clientPhase(ClientPhase.AUTHENTICATED); s.live(b); return null; });
		T.that("PLAY second account has unknown skills and bank rather than the previous account's evidence",
			s.fixtures().current().scope().account().equals(b.accountKey()) && !s.fixtures().current().skill("attack").level().hasValue()
			&& s.fixtures().current().container(com.feralenterprises.raccoon.playtest.r02.fixture.Container.BANK).items().isEmpty());
		T.that("PLAY disposed account A context cannot read account B", edt(() -> !oldBankPage.snapshot().scope().signedIn()));
		edt(() -> { s.dispose(); return null; });
	}

	private static void crawl(PlaytestSession s) throws Exception {
		edt(() -> {
			for (RouteId route : RouteId.values()) s.composition().navigator().navigate(route.id());
			return null;
		});
	}

	private static void checkNeutral(PlaytestSession s, String footnote) throws Exception {
		T.that("PLAY " + footnote + " has no account evidence", edt(() -> {
			FixtureSnapshot snapshot = s.fixtures().current();
			return s.selection() == null && s.liveScope() == null && footnote.equals(s.footnote())
				&& !snapshot.scope().signedIn() && !snapshot.officialKc("scurrius").hasValue()
				&& snapshot.archive().isEmpty() && !snapshot.skill("attack").level().hasValue()
				&& snapshot.container(com.feralenterprises.raccoon.playtest.r02.fixture.Container.BANK).state()
					== com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState.UNAVAILABLE;
		}));
	}

	private static Path profile(String name) throws IOException {
		Path p = work.resolve(name);
		Files.createDirectories(p);
		Files.write(p.resolve(ProfileGuard.MARKER), ProfileGuard.MARKER_CONTENT.getBytes(StandardCharsets.UTF_8));
		return p;
	}

	private static Properties props(Path profile, String pkg) {
		Properties p = new Properties();
		p.setProperty("user.home", profile.toString());
		p.setProperty(ProfileGuard.PROFILE_PROPERTY, profile.toString());
		if (pkg != null) p.setProperty(HostLifecycle.PACKAGE, pkg);
		p.setProperty(HostLifecycle.RUN, "run-test");
		p.setProperty(HostLifecycle.MODE, HostLifecycle.MODE_REVIEW);
		p.setProperty(HostLifecycle.COMMIT, "0123456789abcdef0123456789abcdef01234567");
		return p;
	}

	private static boolean await(Callable<Boolean> c, long ms) throws Exception {
		long end = System.currentTimeMillis() + ms;
		while (System.currentTimeMillis() < end) { if (edt(c)) return true; Thread.sleep(25); }
		return false;
	}

	private static void lifecycle() throws Exception {
		Path prof = profile("life-profile");
		Path rl = prof.resolve(".runelite");
		JPanel shell = new JPanel(), ctl = new JPanel();
		HostLifecycle h = new HostLifecycle(props(prof, pkgDir.toString()), new DefaultFontSource(), null, HostTests.class.getClassLoader(), shell, ctl);
		edt(() -> { h.start(rl, () -> ClientPhase.OPEN); return null; });
		T.that("lifecycle: loading placeholder shown at once", shell.getComponentCount() == 1 && h.session() == null);
		T.that("lifecycle: mounts after the background load", await(() -> h.session() != null, 30000));
		T.that("lifecycle: shell and controls mounted", shell.getComponent(0) == h.session().shell() && ctl.getComponent(0) instanceof PlaytestControls);
		Thread client = new Thread(() -> h.gameState("LOGGED_IN"), "client-thread");
		client.start();
		client.join();
		flush();
		T.that("lifecycle: GameState from the client thread suspends", h.session().suspended());
		h.gameState("LOGIN_SCREEN");
		flush();
		T.that("lifecycle: login screen resumes", !h.session().suspended());
		Map<String, Integer> t = edt(h::stop);
		T.that("lifecycle: stop is clean and empties both tabs", PlaytestSession.clean(t) && shell.getComponentCount() == 0 && ctl.getComponentCount() == 0);
		T.that("lifecycle: stop is idempotent", edt(h::stop) == t && !h.running());
		T.that("lifecycle: size listener removed", shell.getComponentListeners().length == 0);
		Path log = rl.resolve("raccoon-r02-playtest/run-test/events.log");
		String events = new String(Files.readAllBytes(log), StandardCharsets.UTF_8);
		T.that("record: run events on disk", events.contains(" start ") && events.contains(" scope ") && events.contains(" phase AUTHENTICATED") && events.contains("teardown clean"));
		T.that("record: no package path or home path written", !events.contains(pkgDir.toString()) && !events.contains(System.getProperty("user.home")) && !events.contains(work.toString()));

		// Stop before the load finishes: the late load is discarded, nothing mounts.
		Path prof2 = profile("early-profile");
		JPanel s2 = new JPanel(), c2 = new JPanel();
		HostLifecycle h2 = new HostLifecycle(props(prof2, pkgDir.toString()), new DefaultFontSource(), null, HostTests.class.getClassLoader(), s2, c2);
		edt(() -> { h2.start(prof2.resolve(".runelite"), () -> ClientPhase.OPEN); h2.stop(); return null; });
		T.that("lifecycle: late load discarded after an early stop", await(() -> h2.record().has("discarded"), 30000) && h2.session() == null && s2.getComponentCount() == 0);

		// A refused package: message shown, path kept out of the record.
		Path prof3 = profile("bad-profile");
		JPanel s3 = new JPanel(), c3 = new JPanel();
		Path badPkg = work.resolve("fake-package");
		HostLifecycle h3 = new HostLifecycle(props(prof3, badPkg.toString()), new DefaultFontSource(), null, HostTests.class.getClassLoader(), s3, c3);
		edt(() -> { h3.start(prof3.resolve(".runelite"), () -> ClientPhase.OPEN); return null; });
		T.that("lifecycle: refused package reported", await(() -> h3.failure() != null, 30000) && h3.session() == null);
		String ev3 = new String(Files.readAllBytes(prof3.resolve(".runelite/raccoon-r02-playtest/run-test/events.log")), StandardCharsets.UTF_8);
		T.that("record: refusal written without the path", ev3.contains("refused package") && !ev3.contains(work.toString()));
		edt(h3::stop);

		// Lanes present with inputs that are not the accepted ZIP: the host does not start (production pin).
		Path prof5 = profile("lanes-profile");
		Properties p5 = props(prof5, pkgDir.toString());
		p5.setProperty(HostLifecycle.LANE_INPUTS, laneInputs.toString());
		HostLifecycle h5 = new HostLifecycle(p5, new DefaultFontSource(), null,
			lanes(Collections.singletonMap(LANE_BASE + "home.AdventurePanels", ADVENTURE_ENTRY)), new JPanel(), new JPanel());
		edt(() -> { h5.start(prof5.resolve(".runelite"), () -> ClientPhase.OPEN); return null; });
		T.that("lifecycle: lane inputs other than the accepted ZIP stop the start", await(() -> h5.failure() != null, 30000)
			&& h5.failure().contains("not the accepted") && h5.session() == null);
		edt(h5::stop);
		T.that("record: lanes found and their state recorded", events.contains(" lanes present=" + LaneDiscovery.inspect(HostTests.class.getClassLoader()).entries.keySet())
			&& events.contains("not-called=no-lane-inputs") && (lanesOnClasspath || events.contains("absent=[ADVENTURE, COMBAT, ACCOUNT, PROGRESSION, COLLECTION]")));

		// Outside an isolated profile nothing starts and nothing is written.
		Path plain = work.resolve("plain-home");
		Files.createDirectories(plain);
		Properties p4 = props(plain, pkgDir.toString());
		p4.remove(ProfileGuard.PROFILE_PROPERTY);
		HostLifecycle h4 = new HostLifecycle(p4, new DefaultFontSource(), null, HostTests.class.getClassLoader(), new JPanel(), new JPanel());
		try {
			edt(() -> { h4.start(plain.resolve(".runelite"), () -> ClientPhase.OPEN); return null; });
			T.that("lifecycle: refuses outside the launcher profile", false);
		} catch (IllegalStateException e) {
			T.that("lifecycle: refuses outside the launcher profile", !h4.running() && !Files.exists(plain.resolve(".runelite")));
		}
	}

	/** The RuneLite glue on signature doubles: buttons, guard, name audit, teardown. Sets user.home (last section). */
	private static void plugin() throws Exception {
		Path prof = profile("plugin-profile");
		System.setProperty("user.home", prof.toString());
		System.setProperty(ProfileGuard.PROFILE_PROPERTY, prof.toString());
		System.setProperty(HostLifecycle.PACKAGE, pkgDir.toString());
		System.setProperty(HostLifecycle.RUN, "run-plugin");
		System.setProperty(HostLifecycle.MODE, HostLifecycle.MODE_REVIEW);
		Class<?> pc = Class.forName("com.feralenterprises.raccoon.playtest.r02.runelite.R02PlaytestPlugin");
		Object plugin = pc.getDeclaredConstructor().newInstance();
		net.runelite.client.ui.ClientToolbar toolbar = new net.runelite.client.ui.ClientToolbar();
		net.runelite.client.callback.ClientThread ct = new net.runelite.client.callback.ClientThread();
		net.runelite.client.game.ItemManager items = new net.runelite.client.game.ItemManager();
		items.names.put(4550, "Bullseye lantern");
		items.names.put(21512, "Bird house");
		AtomicReference<net.runelite.api.GameState> state = new AtomicReference<>(net.runelite.api.GameState.LOGIN_SCREEN);
		net.runelite.api.Client client = new LiveTests.FakeClient(state::get);
		inject(plugin, "clientToolbar", toolbar);
		inject(plugin, "client", client);
		inject(plugin, "clientThread", ct);
		inject(plugin, "itemManager", items);
		inject(plugin, "spriteManager", new net.runelite.client.game.SpriteManager());
		net.runelite.client.eventbus.EventBus events = new net.runelite.client.eventbus.EventBus();
		net.runelite.client.config.ConfigProfile configProfile = new net.runelite.client.config.ConfigProfile();
		inject(plugin, "eventBus", events);
		inject(plugin, "configManager", new net.runelite.client.config.ConfigManager() {
			@Override public net.runelite.client.config.ConfigProfile getProfile() { return configProfile; }
			@Override public String getConfiguration(String group, String key) {
				return "raccoon-r02-appearance".equals(group) && "sidebarTotalWidth".equals(key) ? "300" : null;
			}
		});
		T.that("plugin: descriptor is a developer plugin", pc.getAnnotation(net.runelite.client.plugins.PluginDescriptor.class).developerPlugin());
		java.lang.reflect.Method startUp = pc.getDeclaredMethod("startUp"), shutDown = pc.getDeclaredMethod("shutDown");
		java.lang.reflect.Method host = pc.getDeclaredMethod("host");
		java.lang.reflect.Method onState = pc.getMethod("onGameStateChanged", net.runelite.api.events.GameStateChanged.class);
		startUp.setAccessible(true); shutDown.setAccessible(true); host.setAccessible(true);
		edt(() -> startUp.invoke(plugin));
		T.that("plugin: two sidebar tabs added", toolbar.buttons.size() == 2 && toolbar.buttons.get(0).getTooltip().equals("Raccoon R02 playtest"));
		HostLifecycle h = (HostLifecycle) host.invoke(plugin);
		T.that("plugin: session mounts", await(() -> h.session() != null, 30000));
		flush();
		T.that("plugin: width subscriber registers and restores width at mount",
			events.registered.size() == 1 && h.session().shell().shellWidth() == 300
				&& toolbar.buttons.get(0).getPanel().getPreferredSize().width == 300);

		T.that("plugin: name audit queued on the client thread at the login screen", ct.queue.size() == 1);
		net.runelite.api.events.GameStateChanged ev = new net.runelite.api.events.GameStateChanged();
		ev.setGameState(net.runelite.api.GameState.LOGGED_IN);
		onState.invoke(plugin, ev);
		flush();
		T.that("plugin: login hides simulated data", h.session().suspended() && h.session().shell().presence() == StateNotice.Presence.UNAVAILABLE);
		ev.setGameState(net.runelite.api.GameState.LOGIN_SCREEN);
		onState.invoke(plugin, ev);
		flush();
		T.that("plugin: back at the login screen shows it again", !h.session().suspended());
		ct.queue.remove(0).run();
		flush();
		Path csv = prof.resolve(".runelite/raccoon-r02-playtest/run-plugin/native-name-audit.csv");
		String audit = Files.exists(csv) ? new String(Files.readAllBytes(csv), StandardCharsets.UTF_8) : "";
		T.that("plugin: native name audit written", audit.contains("4550,Bullseye lantern,Bullseye lantern,MATCH") && audit.contains("21512,Bird house,Bird house,MATCH"));
		edt(() -> shutDown.invoke(plugin));
		T.that("plugin: shutDown removes both tabs and tears down cleanly", toolbar.buttons.isEmpty() && host.invoke(plugin) == null && !h.running()
			&& h.record().has("stopped") && String.join("\n", h.record().lines()).contains("teardown clean"));
		edt(() -> shutDown.invoke(plugin));
		T.that("plugin: width subscriber unregisters at shutdown", events.registered.isEmpty());
		T.that("plugin: shutDown twice is harmless", toolbar.buttons.isEmpty());

		System.clearProperty(ProfileGuard.PROFILE_PROPERTY);
		Object p2 = pc.getDeclaredConstructor().newInstance();
		net.runelite.client.ui.ClientToolbar tb2 = new net.runelite.client.ui.ClientToolbar();
		inject(p2, "clientToolbar", tb2);
		inject(p2, "client", client);
		inject(p2, "clientThread", ct);
		inject(p2, "itemManager", items);
		inject(p2, "spriteManager", new net.runelite.client.game.SpriteManager());
		try {
			edt(() -> startUp.invoke(p2));
			T.that("plugin: refuses to start outside the isolated profile", false);
		} catch (java.lang.reflect.InvocationTargetException e) {
			T.that("plugin: refuses to start outside the isolated profile", tb2.buttons.isEmpty() && e.getCause() instanceof IllegalStateException);
		}
	}

	private static void inject(Object target, String field, Object value) throws Exception {
		Field f = target.getClass().getDeclaredField(field);
		f.setAccessible(true);
		f.set(target, value);
	}
}
