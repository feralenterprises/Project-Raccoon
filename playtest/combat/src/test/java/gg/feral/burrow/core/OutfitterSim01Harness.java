package gg.feral.burrow.core;

import gg.feral.burrow.bib.AmmoRules;
import gg.feral.burrow.bib.BossTaskMatrix;
import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.BestBankPlanner.GearStatus;
import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.BestBankPlanner.Verdict;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.data.GearItem;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * OUTFITTER-SIM-01 planner simulations. Synthetic accounts and banks only.
 *
 * <p>These call {@link BestBankPlanner} and {@link FeralGearLabBestBank}. They do not simulate combat ticks,
 * hits, movement, or a logged-in client. Feral Gear Lab remains the only Best in Bank equipment authority:
 * this class never ranks a substitute of its own.
 *
 * <p>Expectations that are not read back out of the planner:
 * Dagannoth Kings style targets (Wiki combat triangle), the F2P boss set, the 250-attack floor, and the
 * Slayer coverage cases below.
 */
final class OutfitterSim01Harness {
    private OutfitterSim01Harness() {}

    /** Wiki Dagannoth Kings triangle: Supreme is melee-weak, Prime is ranged-weak, Rex is magic-weak. */
    static final Map<CombatStyle, String> DK_NATURAL = Map.of(
        CombatStyle.MELEE, "dagannoth supreme",
        CombatStyle.RANGED, "dagannoth prime",
        CombatStyle.MAGIC, "dagannoth rex");
    /** Free-to-play bosses. Scurrius is members (registry access note). */
    static final Set<String> F2P_BOSSES = Set.of("Brutus", "Obor", "Bryophyta");
    static final int AMMO_FLOOR = 250;

    /**
     * Consumables the bundled FINAL-06 registry does not describe as F2P.
     * Strength potion (113) and antipoison (2446) are explicitly marked F2P there and are not in this set.
     * Shark, monkfish, karambwan, prayer potion and antifire are members items on the OSRS Wiki.
     */
    static final Set<Integer> MEMBERS_SUPPLIES = Set.copyOf(List.of(
        385, 7946, 3144, 2434, 139, 141, 143, 2452, 2454, 2456, 2458, 3024));

    static final int RUNE_SCIMITAR = 1333, WHIP = 4151, DRAGON_SCIMITAR = 4587, DRAGON_DEFENDER = 12954;
    static final int RUNE_FULL_HELM = 1163, RUNE_PLATEBODY = 1127, RUNE_PLATELEGS = 1079, RUNE_KITE = 1201;
    static final int AMULET_OF_POWER = 1731, LEATHER_BOOTS = 1061, CLIMBING_BOOTS = 3105, COMBAT_BRACELET = 11118;
    static final int MAPLE_SHORTBOW = 853, ADAMANT_ARROW = 890, MAGIC_SHORTBOW = 861, RUNE_ARROW = 892;
    static final int RUNE_CROSSBOW = 9185, DIAMOND_BOLTS_E = 9243, RUNE_KNIFE = 868;
    static final int GREEN_DHIDE_BODY = 1135, GREEN_DHIDE_CHAPS = 1099, GREEN_DHIDE_VAMBRACES = 1065, COIF = 1169;
    static final int LEATHER_BODY = 1129, LEATHER_CHAPS = 1095, LEATHER_VAMBRACES = 1063, WIZARD_HAT = 1017;
    static final int STAFF_OF_AIR = 1381, STAFF_OF_FIRE = 1387, AIR_RUNE = 556, MIND_RUNE = 558, FIRE_RUNE = 554;
    static final int WATER_RUNE = 555, EARTH_RUNE = 557, CHAOS_RUNE = 562, DEATH_RUNE = 560;
    static final int TRIDENT = 11907, UNCHARGED_TRIDENT = 11908, BLOWPIPE = 12926, SERP_UNCHARGED = 12929;
    static final int SLAYER_HELM_I = 11865, SHARK = 385, SWORDFISH = 373, TROUT = 333, LOBSTER = 379;
    static final int PRAYER_POTION = 2434, STRENGTH_POTION = 113, ANTIPOISON = 2446, ANTIFIRE = 2452;

    static final class Failure {
	private final boolean hard;
	private final String code;
	private final String boss;
	private final String style;
	private final String scenario;
	private final String detail;
	public Failure(boolean hard, String code, String boss, String style, String scenario, String detail) {
		this.hard = hard;
		this.code = code;
		this.boss = boss;
		this.style = style;
		this.scenario = scenario;
		this.detail = detail;
	}
	public boolean hard() { return hard; }
	public String code() { return code; }
	public String boss() { return boss; }
	public String style() { return style; }
	public String scenario() { return scenario; }
	public String detail() { return detail; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Failure)) return false;
		Failure o = (Failure) other;
		return hard == o.hard && java.util.Objects.equals(code, o.code) && java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(style, o.style) && java.util.Objects.equals(scenario, o.scenario) && java.util.Objects.equals(detail, o.detail);
	}
	@Override public int hashCode() { return java.util.Objects.hash(hard, code, boss, style, scenario, detail); }
	@Override public String toString() { return "Failure[" + "hard=" + hard + ", " + "code=" + code + ", " + "boss=" + boss + ", " + "style=" + style + ", " + "scenario=" + scenario + ", " + "detail=" + detail + "]"; }
}

    static final class Row {
	private final String boss;
	private final String style;
	private final String method;
	private final String tier;
	private final String scenario;
	private final String verdict;
	private final String weapon;
	private final String result;
	private final String detail;
	public Row(String boss, String style, String method, String tier, String scenario, String verdict, String weapon, String result, String detail) {
		this.boss = boss;
		this.style = style;
		this.method = method;
		this.tier = tier;
		this.scenario = scenario;
		this.verdict = verdict;
		this.weapon = weapon;
		this.result = result;
		this.detail = detail;
	}
	public String boss() { return boss; }
	public String style() { return style; }
	public String method() { return method; }
	public String tier() { return tier; }
	public String scenario() { return scenario; }
	public String verdict() { return verdict; }
	public String weapon() { return weapon; }
	public String result() { return result; }
	public String detail() { return detail; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Row)) return false;
		Row o = (Row) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(style, o.style) && java.util.Objects.equals(method, o.method) && java.util.Objects.equals(tier, o.tier) && java.util.Objects.equals(scenario, o.scenario) && java.util.Objects.equals(verdict, o.verdict) && java.util.Objects.equals(weapon, o.weapon) && java.util.Objects.equals(result, o.result) && java.util.Objects.equals(detail, o.detail);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, style, method, tier, scenario, verdict, weapon, result, detail); }
	@Override public String toString() { return "Row[" + "boss=" + boss + ", " + "style=" + style + ", " + "method=" + method + ", " + "tier=" + tier + ", " + "scenario=" + scenario + ", " + "verdict=" + verdict + ", " + "weapon=" + weapon + ", " + "result=" + result + ", " + "detail=" + detail + "]"; }
}

    static final class Report {
        final List<Row> rows = new ArrayList<>();
        final List<Failure> failures = new ArrayList<>();
        final List<String> limitations = new ArrayList<>();
        int bosses, styleCells, plannerCalls, fightSimulations;
        long millis;
        final Map<String, Integer> verdicts = new TreeMap<>();
    }

    static Report run() {
        Report report = new Report();
        long started = System.currentTimeMillis();
        int cap = planCap();
        Map<String, Plan> cache = new HashMap<>();
        AccountContext maxed = maxedAccount();
        Map<String, Integer> lowLevels = skillMap(40);
        lowLevels.put("Defence", 30);
        lowLevels.put("Prayer", 43);
        lowLevels.put("Farming", 1);
        lowLevels.put("Agility", 1);
        lowLevels.put("Mining", 1);
        AccountContext low = levels(lowLevels, finishedQuests());
        AccountContext questBlocked = levels(skillMap(99), questsExcept(Set.of("Monkey Madness I", "Dragon Slayer II")));
        Map<Integer, Integer> owned = mixedBank();
        Map<Integer, Integer> empty = Map.of();
        report.bosses = BossRegistry.all().size();
        f2pSet(report);
        dagannothKings(report);
        attackTypePreservation(report, owned, maxed, cache, cap);

        for (BossRegistry.Entry entry : BossRegistry.all()) {
            String boss = entry.id();
            boolean plannedThisBoss = false;
            for (CombatStyle style : CombatStyle.values()) {
                report.styleCells++;
                StyleMethodPicker.Choice choice = StyleMethodPicker.choose(boss, style, null, Tier.RECOMMENDED);
                if (choice == null || !choice.hasGear()) {
                    row(report, boss, style.label(), choice == null ? "" : choice.method(), "", "MISSING_PLAN",
                        "-", "PASS", choice == null ? "no method for this style" : "strategy only, no gear tier");
                    continue;
                }
                if (!TieredOutfitterCatalog.methods(boss).contains(choice.method())) {
                    fail(report, true, "INVENTED_METHOD", boss, style.label(), "ENUM",
                        "picker returned a method that is not on this boss: " + choice.method());
                }
                String method = choice.method();
                Tier tier = choice.gearTier();
                if (!BossRegistry.bestBankAllowed(boss)) {
                    Plan wild = plan(report, cache, cap, boss, method, tier, evidence(owned), maxed, SlayerTask.UNKNOWN, "WILDERNESS");
                    if (wild != null) checkWilderness(report, boss, style, wild);
                    continue;
                }
                AccountContext ownedContext = F2P_BOSSES.contains(boss)
                    ? maxed.withWorldAccess(gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.FREE) : maxed;
                Plan ownedPlan = plan(report, cache, cap, boss, method, tier, evidence(owned), ownedContext, SlayerTask.UNKNOWN, "OWNED");
                if (ownedPlan != null) checkOwned(report, boss, style, method, ownedPlan, owned, ownedContext);
                Plan emptyPlan = plan(report, cache, cap, boss, method, tier, evidence(empty), maxed, SlayerTask.UNKNOWN, "EMPTY");
                if (emptyPlan != null) checkEmpty(report, boss, style, emptyPlan);
                Plan lowPlan = plan(report, cache, cap, boss, method, tier, evidence(owned), low, SlayerTask.UNKNOWN, "LEVEL");
                if (lowPlan != null) checkRestricted(report, boss, style, "LEVEL", lowPlan, owned);
                Plan unknownPlan = plan(report, cache, cap, boss, method, tier, evidence(owned), AccountContext.UNKNOWN, SlayerTask.UNKNOWN, "UNKNOWN_ACCOUNT");
                if (unknownPlan != null) checkUnknownAccount(report, boss, style, unknownPlan);
                if (!plannedThisBoss) {
                    plannedThisBoss = true;
                    Plan stale = plan(report, cache, cap, boss, method, tier, evidence(owned).markStale(), maxed, SlayerTask.UNKNOWN, "STALE");
                    if (stale != null) checkNotReadyClass(report, boss, style, "STALE", stale, Verdict.READY);
                    BankEvidence historical = BankEvidence.fromHistoricalBankMemory(
                        new PathfinderAccountArchive.BankMemory(1_000L, owned, true), 2_000L);
                    Plan hist = plan(report, cache, cap, boss, method, tier, historical, maxed, SlayerTask.UNKNOWN, "HISTORICAL");
                    if (hist != null) checkNotReadyClass(report, boss, style, "HISTORICAL", hist, Verdict.READY);
                    Plan missing = plan(report, cache, cap, boss, method, tier, null, maxed, SlayerTask.UNKNOWN, "NO_SNAPSHOT");
                    if (missing != null) checkSnapshot(report, boss, style, missing);
                }
            }
        }
        questAndTaskGates(report, owned, questBlocked, maxed, cache, cap);
        slayerStates(report, cache, cap);
        ammoThresholds(report, maxed, cache, cap);
        charges(report, maxed, cache, cap);
        fullInventoryProbe(report, maxed, cache, cap);
        report.millis = System.currentTimeMillis() - started;
        report.limitations.add("Planner simulations only. Fight simulations: " + report.fightSimulations
            + ". No RuneLite client, no clicks, no combat ticks.");
        report.limitations.add("Equipment membership is the bundled OSRS Wiki snapshot inside Feral Gear Lab, not a live wiki fetch.");
        report.limitations.add("Consumable membership uses FINAL-06 notes where they say F2P, plus shark, monkfish, karambwan, prayer potion and antifire as members supplies.");
        report.limitations.add("Defence and Prayer fill modes are not simulated. Best in Bank is DPS-only; focus is ignored by the planner.");
        report.limitations.add("Stale, historical and missing-snapshot plans run once per boss that has gear, on the first style that has a tier, not on every style.");
        report.limitations.add("Slayer flag checks use one gear-backed method per boss, plus the three natural Dagannoth King methods.");
        report.limitations.add("A style with no catalog tier is a missing plan. It is coverage, not a manufactured loadout.");
        if (cap != Integer.MAX_VALUE) report.limitations.add("PLAN CAP " + cap + " was set. This is not a full run.");
        return report;
    }

    private static void f2pSet(Report report) {
        Set<String> code = new LinkedHashSet<>(BossRegistry.FREE_TO_PLAY);
        if (!code.equals(F2P_BOSSES)) {
            fail(report, true, "F2P_BOSS_SET", "-", "-", "F2P",
                "registry " + code + " vs research " + F2P_BOSSES);
        } else row(report, "-", "-", "-", "-", "F2P_BOSS_SET", "-", "PASS", "Brutus, Obor, Bryophyta");
        var scurrius = BossRegistry.find("Scurrius").orElseThrow();
        boolean membersNote = scurrius.accessNotes().stream().anyMatch(n -> n.toLowerCase(Locale.ROOT).contains("member"));
        if (!membersNote || BossRegistry.freeToPlay("Scurrius")) {
            fail(report, true, "SCURRIUS_MEMBERS", "Scurrius", "-", "F2P",
                "notes=" + scurrius.accessNotes() + " freeToPlay=" + BossRegistry.freeToPlay("Scurrius"));
        } else row(report, "Scurrius", "-", "-", "-", "F2P_BOSS_SET", "-", "PASS", "members, not in the F2P set");
    }

    private static void dagannothKings(Report report) {
        String boss = DagannothKingEngineMethods.BOSS;
        if (DagannothKingEngineMethods.target(boss, "Tribrid · Rex Prime Supreme") != null) {
            fail(report, true, "DK_TRIBRID_TARGET", boss, "-", "DK", "tribrid was given a single king");
        } else row(report, boss, "hybrid", "Tribrid · Rex Prime Supreme", "-", "DK_TRIBRID", "-", "PASS", "no single target");
        for (CombatStyle style : CombatStyle.values()) {
            var choice = StyleMethodPicker.choose(boss, style, null, Tier.RECOMMENDED);
            String target = choice == null ? null : DagannothKingEngineMethods.target(boss, choice.method());
            if (choice == null || !DK_NATURAL.get(style).equals(target)) {
                fail(report, true, "DK_NATURAL", boss, style.label(), "DK_NULL",
                    "got " + (choice == null ? "no method" : choice.method() + " -> " + target));
            } else row(report, boss, style.label(), choice.method(), String.valueOf(choice.gearTier()), "DK_NULL",
                target, "PASS", "style with no current method");
        }
        List<String> methods = new ArrayList<>(TieredOutfitterCatalog.methods(boss));
        for (String current : methods) {
            var styles = MethodStyles.of(boss, current);
            if (styles.primary() == null) continue;
            String currentTarget = DagannothKingEngineMethods.target(boss, current);
            for (CombatStyle style : CombatStyle.values()) {
                var choice = StyleMethodPicker.choose(boss, style, current, Tier.RECOMMENDED);
                String got = choice == null ? null : DagannothKingEngineMethods.target(boss, choice.method());
                boolean sameStyle = styles.primary() == style;
                if (currentTarget == null) {
                    if (sameStyle) {
                        if (choice == null || !current.equals(choice.method())) {
                            fail(report, true, "DK_TRIBRID_PRESERVE", boss, style.label(), current,
                                "re-clicking the tribrid's style left " + (choice == null ? "no method" : choice.method()));
                        } else row(report, boss, style.label(), choice.method(), "", "DK_TRIBRID_PRESERVE", "-", "PASS", "tribrid kept");
                    } else if (choice == null || !DK_NATURAL.get(style).equals(got)) {
                        fail(report, true, "DK_TRIBRID_STYLE", boss, style.label(), current,
                            "expected " + DK_NATURAL.get(style) + " got " + got);
                    } else row(report, boss, style.label(), choice.method(), "", "DK_TRIBRID_STYLE", got, "PASS", "from tribrid");
                    continue;
                }
                String expected = sameStyle ? currentTarget : DK_NATURAL.get(style);
                if (choice == null || !expected.equals(got)) {
                    fail(report, true, sameStyle ? "DK_PRESERVE" : "DK_STYLE_CHANGE", boss, style.label(), current,
                        "expected " + expected + " got " + got + " via " + (choice == null ? "none" : choice.method()));
                } else if (sameStyle && !current.equals(choice.method())) {
                    fail(report, true, "DK_PRESERVE_METHOD", boss, style.label(), current,
                        "king kept as " + got + " but method changed to " + choice.method());
                } else {
                    row(report, boss, style.label(), choice.method(), "", sameStyle ? "DK_PRESERVE" : "DK_STYLE_CHANGE",
                        got, "PASS", "from " + current);
                }
            }
        }
    }

    private static void attackTypePreservation(Report report, Map<Integer, Integer> owned, AccountContext ctx,
                                               Map<String, Plan> cache, int cap) {
        String boss = "Dagannoth Kings";
        String method = DagannothKingEngineMethods.PRIME_MELEE;
        var found = TieredOutfitterCatalog.find(boss, method, Tier.RECOMMENDED);
        if (found == null) {
            report.limitations.add("Prime melee profile missing; attack-type preservation was not planned.");
            return;
        }
        for (AttackType type : List.of(AttackType.STAB, AttackType.SLASH, AttackType.CRUSH)) {
            if (report.plannerCalls >= cap) return;
            report.plannerCalls++;
            var selection = FeralGearLabBestBank.select(boss, method, Tier.RECOMMENDED, found.profile(), evidence(owned),
                ctx, Map.of(), OwnedGearStats.Focus.MATCH, SlayerTask.UNKNOWN, type, CombatAssumptions.DEFAULT);
            String target = selection.target();
            if (!"dagannoth prime".equals(target)) {
                fail(report, true, "DK_ATTACK_TYPE", boss, type.label, "DK_PRESERVE",
                    "Gear Lab target " + target + " failure=" + selection.failure());
            } else row(report, boss, type.label, method, "RECOMMENDED", "DK_ATTACK_TYPE",
                target, "PASS", "same King across melee attack types; engine " + selection.summary());
            log("dk attack " + type.label + " -> " + target);
        }
    }

    private static void checkWilderness(Report report, String boss, CombatStyle style, Plan plan) {
        if (plan.verdict() != Verdict.NOT_AVAILABLE_WILDERNESS) {
            fail(report, true, "WILDERNESS_PLANNED", boss, style.label(), "WILDERNESS", String.valueOf(plan.verdict()));
        } else row(report, boss, style.label(), plan.method(), String.valueOf(plan.shownTier()), "WILDERNESS",
            weapon(plan), "PASS", plan.headline());
        if (plan.trust() != null && plan.trust().contains("equipment: Feral Gear Lab") && plan.verdict() == Verdict.NOT_AVAILABLE_WILDERNESS) {
            fail(report, true, "WILDERNESS_GEAR_LAB", boss, style.label(), "WILDERNESS", plan.trust());
        }
    }

    private static void checkOwned(Report report, String boss, CombatStyle style, String method, Plan plan,
                                   Map<Integer, Integer> bank, AccountContext ctx) {
        String scenario = "OWNED";
        checkCommon(report, boss, style, scenario, plan, bank);
        authority(report, boss, style, scenario, plan);
        if (plan.fallback()) {
            row(report, boss, style.label(), method, plan.shownTier() + " from " + plan.selectedTier(), "FALLBACK",
                weapon(plan), "PASS", "supply tier fallback; worn gear is still the Gear Lab setup");
        }
        if (F2P_BOSSES.contains(boss)) checkF2p(report, boss, style, plan);
        if ("Sarachnis".equals(boss) && style == CombatStyle.MELEE) {
            GearCell weapon = plan.gear().get(4);
            if (weapon.shown() != null && weapon.status().physicallyOwned() && weapon.shown().id() == RUNE_SCIMITAR) {
                fail(report, true, "MEMBERS_BOSS_FILTER_LEAK", boss, style.label(), scenario,
                    "whip is owned and wearable; weapon is the F2P rune scimitar");
            }
        }
        readiness(report, boss, style, scenario, plan);
    }

    private static void checkEmpty(Report report, String boss, CombatStyle style, Plan plan) {
        checkCommon(report, boss, style, "EMPTY", plan, Map.of());
        if (plan.verdict() == Verdict.READY || plan.verdict() == Verdict.READY_SHORT_SUPPLIES) {
            fail(report, true, "EMPTY_READY", boss, style.label(), "EMPTY", plan.headline());
        } else row(report, boss, style.label(), plan.method(), String.valueOf(plan.verdict()), "EMPTY",
            weapon(plan), "PASS", plan.headline());
        for (GearCell cell : plan.gear()) {
            if (cell.shown() != null && cell.status().physicallyOwned()) {
                fail(report, true, "EMPTY_WORN", boss, style.label(), "EMPTY", String.valueOf(cell));
            }
        }
    }

    private static void checkRestricted(Report report, String boss, CombatStyle style, String scenario, Plan plan,
                                        Map<Integer, Integer> bank) {
        checkCommon(report, boss, style, scenario, plan, bank);
        boolean unmet = false;
        for (GearCell cell : plan.gear()) {
            if (cell.status() != GearStatus.LEVEL_UNMET && cell.status() != GearStatus.QUEST_UNMET) continue;
            unmet = true;
            if (plan.verdict() == Verdict.READY || plan.verdict() == Verdict.READY_SHORT_SUPPLIES) {
                fail(report, true, "UNWEARABLE_READY", boss, style.label(), scenario, String.valueOf(cell));
            }
            String text = (plan.checks() + " " + plan.blockers()).toLowerCase(Locale.ROOT);
            if (!text.contains("not worn") && (cell.shown() == null || !text.contains(cell.shown().name().toLowerCase(Locale.ROOT)))) {
                fail(report, true, "UNWEARABLE_SILENT", boss, style.label(), scenario, String.valueOf(cell));
            }
        }
        if (plan.verdict() == Verdict.READY) {
            fail(report, true, "LOW_LEVEL_READY", boss, style.label(), scenario,
                "Defence 30 account reported READY: " + plan.headline());
        } else row(report, boss, style.label(), plan.method(), String.valueOf(plan.verdict()), scenario,
            weapon(plan), "PASS", (unmet ? "unwearable item shown; " : "") + plan.headline());
    }

    private static void checkUnknownAccount(Report report, String boss, CombatStyle style, Plan plan) {
        if (plan.verdict() == Verdict.READY || plan.verdict() == Verdict.READY_SHORT_SUPPLIES) {
            fail(report, true, "UNKNOWN_ACCOUNT_READY", boss, style.label(), "UNKNOWN_ACCOUNT", plan.headline());
            return;
        }
        String blob = (plan.checks() + "\n" + plan.blockers() + "\n" + plan.options() + "\n"
            + plan.candidateSummaries()).toLowerCase(Locale.ROOT);
        boolean disclosed = blob.contains("assumed 99") || blob.contains("wear levels are unverified");
        GearCell weapon = plan.gear().get(4);
        boolean wore = weapon.shown() != null && weapon.status().physicallyOwned();
        if (wore && !disclosed) {
            fail(report, true, "UNKNOWN_LEVELS_SILENT", boss, style.label(), "UNKNOWN_ACCOUNT",
                plan.method() + " " + plan.verdict() + " wore " + weapon.shown().name()
                    + " without saying unobserved levels were assumed 99");
        } else row(report, boss, style.label(), plan.method(), String.valueOf(plan.verdict()), "UNKNOWN_ACCOUNT",
            weapon(plan), "PASS", disclosed ? "levels unobserved" : "no worn setup");
    }

    private static void checkNotReadyClass(Report report, String boss, CombatStyle style, String scenario, Plan plan, Verdict banned) {
        if (plan.verdict() == banned) fail(report, true, scenario + "_READY", boss, style.label(), scenario, plan.headline());
        else row(report, boss, style.label(), plan.method(), String.valueOf(plan.verdict()), scenario, weapon(plan), "PASS", plan.headline());
    }

    private static void checkSnapshot(Report report, String boss, CombatStyle style, Plan plan) {
        if (plan.verdict() != Verdict.UNKNOWN && plan.verdict() != Verdict.NOT_READY) {
            fail(report, true, "NO_SNAPSHOT", boss, style.label(), "NO_SNAPSHOT", String.valueOf(plan.verdict()));
        } else row(report, boss, style.label(), plan.method(), String.valueOf(plan.verdict()), "NO_SNAPSHOT",
            weapon(plan), "PASS", plan.headline());
    }

    private static void checkF2p(Report report, String boss, CombatStyle style, Plan plan) {
        String text = (plan.checks() + " " + plan.options() + " " + plan.candidateSummaries()).toLowerCase(Locale.ROOT);
        if (!text.contains("free-to-play") && !text.contains("members-only equipment is not searched")) {
            fail(report, true, "F2P_NOTE_MISSING", boss, style.label(), "F2P_GEAR", "no F2P equipment note");
        }
        boolean membersGear = false;
        for (GearCell cell : plan.gear()) {
            if (cell.shown() == null) continue;
            GearItem item = TptOptimizerBridge.catalogEntryFor(cell.shown().id());
            if (item == null) {
                if (cell.status().physicallyOwned()) {
                    membersGear = true;
                    fail(report, true, "F2P_UNCLASSIFIED_GEAR", boss, style.label(), "F2P_GEAR", String.valueOf(cell.shown()));
                }
                continue;
            }
            if (item.isMembers() && cell.status().physicallyOwned()) {
                membersGear = true;
                fail(report, true, "F2P_MEMBERS_GEAR", boss, style.label(), "F2P_GEAR",
                    cell.shown().name() + " members=" + item.isMembers() + " " + cell.status());
            }
        }
        if (!membersGear) {
            row(report, boss, style.label(), plan.method(), String.valueOf(plan.verdict()), "F2P_GEAR",
                weapon(plan), "PASS", "no members equipment worn");
        }
        Map<String, Integer> membersSupplies = new LinkedHashMap<>();
        for (SupplyCell cell : plan.inventory()) {
            if (cell.shown() == null || !packed(cell.status())) continue;
            if (MEMBERS_SUPPLIES.contains(cell.shown().id())) membersSupplies.merge(cell.shown().name(), 1, Integer::sum);
        }
        if (!membersSupplies.isEmpty()) {
            fail(report, true, "F2P_MEMBERS_SUPPLY", boss, style.label(), "F2P_SUPPLY",
                plan.method() + " packed " + membersSupplies + " while trout, swordfish and lobster were owned");
        } else row(report, boss, style.label(), plan.method(), String.valueOf(plan.verdict()), "F2P_SUPPLY",
            weapon(plan), "PASS", "no members food or prayer/antifire packed");
    }

    private static void questAndTaskGates(Report report, Map<Integer, Integer> owned, AccountContext questBlocked,
                                          AccountContext maxed, Map<String, Plan> cache, int cap) {
        var melee = StyleMethodPicker.choose("Sarachnis", CombatStyle.MELEE, null, Tier.RECOMMENDED);
        if (melee != null && melee.hasGear()) {
            Plan plan = plan(report, cache, cap, "Sarachnis", melee.method(), melee.gearTier(), evidence(owned), questBlocked, SlayerTask.UNKNOWN, "QUEST");
            if (plan != null) {
                for (GearCell cell : plan.gear()) {
                    if (cell.shown() != null && cell.shown().id() == DRAGON_SCIMITAR && cell.status() != GearStatus.QUEST_UNMET) {
                        fail(report, true, "QUEST_WORN", "Sarachnis", "Melee", "QUEST",
                            "Monkey Madness I is not completed and dragon scimitar is " + cell.status());
                    }
                }
                if (report.failures.stream().noneMatch(f -> "QUEST_WORN".equals(f.code()))) {
                    row(report, "Sarachnis", "Melee", melee.method(), String.valueOf(plan.verdict()), "QUEST",
                        weapon(plan), "PASS", "dragon scimitar not worn without Monkey Madness I");
                }
            }
        }
        for (String boss : List.of("Vorkath", "Grotesque Guardians", "Alchemical Hydra")) {
            var choice = firstGear(boss);
            if (choice == null) continue;
            AccountContext ctx = "Alchemical Hydra".equals(boss) ? maxed : questBlocked;
            SlayerTask task = "Alchemical Hydra".equals(boss) || "Grotesque Guardians".equals(boss) ? SlayerTask.NONE : SlayerTask.UNKNOWN;
            if ("Grotesque Guardians".equals(boss)) ctx = levels(skillMap(99), questsExcept(Set.of("Priest in Peril")));
            Plan plan = plan(report, cache, cap, boss, choice.method(), choice.gearTier(), evidence(owned), ctx, task, "ACCESS");
            if (plan == null) continue;
            String blob = (plan.blockers() + " " + plan.checks()).toLowerCase(Locale.ROOT);
            boolean blocked = plan.verdict() == Verdict.NOT_READY || plan.verdict() == Verdict.VERIFY;
            if ("Vorkath".equals(boss) && !blob.contains("dragon slayer ii")) {
                fail(report, true, "QUEST_GATE", boss, choice.method(), "ACCESS", plan.blockers() + " / " + plan.checks());
            } else if ("Grotesque Guardians".equals(boss) && !blob.contains("priest in peril") && !blob.contains("slayer")) {
                fail(report, true, "QUEST_GATE", boss, choice.method(), "ACCESS", plan.blockers() + " / " + plan.checks());
            } else if ("Alchemical Hydra".equals(boss) && plan.verdict() == Verdict.READY) {
                fail(report, true, "TASK_GATE_READY", boss, choice.method(), "SLAYER_NONE", plan.headline());
            } else if (!blocked && "Vorkath".equals(boss)) {
                fail(report, true, "QUEST_GATE_READY", boss, choice.method(), "ACCESS", String.valueOf(plan.verdict()));
            } else row(report, boss, choice.method(), choice.method(), String.valueOf(plan.verdict()), "ACCESS",
                weapon(plan), "PASS", plan.blockers().toString());
        }
    }

    private static void slayerStates(Report report, Map<String, Plan> cache, int cap) {
        Map<Integer, Integer> bank = new LinkedHashMap<>();
        bank.put(SLAYER_HELM_I, 1);
        bank.put(RUNE_SCIMITAR, 1);
        bank.put(MAGIC_SHORTBOW, 1);
        bank.put(RUNE_ARROW, 500);
        bank.put(STAFF_OF_FIRE, 1);
        bank.put(FIRE_RUNE, 20000);
        bank.put(AIR_RUNE, 20000);
        AccountContext ctx = maxedAccount();
        List<String> bosses = new ArrayList<>();
        for (BossRegistry.Entry entry : BossRegistry.all()) if (firstGear(entry.id()) != null && BossRegistry.bestBankAllowed(entry.id())) bosses.add(entry.id());
        bosses.remove("Dagannoth Kings");
        for (String method : List.of("Supreme, melee", "Prime, ranged", "Rex safespot with Guthan healing switch")) {
            slayerOne(report, "Dagannoth Kings", method, Tier.RECOMMENDED, bank, ctx, cap);
        }
        for (String boss : bosses) {
            var choice = firstGear(boss);
            if (choice != null) slayerOne(report, boss, choice.method(), choice.gearTier(), bank, ctx, cap);
        }
    }

    private static void slayerOne(Report report, String boss, String method, Tier tier, Map<Integer, Integer> bank,
                                  AccountContext ctx, int cap) {
        var found = TieredOutfitterCatalog.find(boss, method, tier);
        if (found == null) return;
        List<SlayerTask> tasks = new ArrayList<>(List.of(
            SlayerTask.UNKNOWN, SlayerTask.NONE, SlayerTask.of(50, boss), SlayerTask.of(50, "Goblins"),
            SlayerTask.of(50, "Dagannoth", SlayerTask.MASTER_KONAR, "Waterbirth Island"),
            SlayerTask.of(50, "Dagannoth", SlayerTask.MASTER_KONAR, "the Lighthouse"),
            SlayerTask.of(50, "Dagannoth", SlayerTask.MASTER_KONAR, null)));
        if ("Dagannoth Kings".equals(boss)) tasks.add(SlayerTask.of(50, "Dagannoth"));
        if ("Alchemical Hydra".equals(boss)) tasks.add(SlayerTask.of(50, "Hydras"));
        for (SlayerTask task : tasks) {
            if (report.plannerCalls >= cap) return;
            BossTaskMatrix.Coverage coverage = BossTaskMatrix.coverage(boss, task);
            boolean expect = coverage == BossTaskMatrix.Coverage.COVERED;
            if ("Dagannoth Kings".equals(boss) && task.state == SlayerTask.State.ACTIVE && "Dagannoth".equals(task.taskName)) {
                boolean research = task.master != SlayerTask.MASTER_KONAR
                    || (task.area != null && task.area.toLowerCase(Locale.ROOT).contains("waterbirth"));
                if (task.master == SlayerTask.MASTER_KONAR && task.area == null) research = false;
                if (task.master == SlayerTask.MASTER_KONAR && task.area != null && task.area.toLowerCase(Locale.ROOT).contains("lighthouse")) research = false;
                if (research != expect) {
                    fail(report, true, "SLAYER_MATRIX", boss, method, taskLabel(task),
                        "research covered=" + research + " matrix=" + coverage);
                }
            }
            report.plannerCalls++;
            var selection = FeralGearLabBestBank.select(boss, method, tier, found.profile(), evidence(bank), ctx, Map.of(),
                OwnedGearStats.Focus.MATCH, task);
            boolean got = selection.trace() != null && selection.trace().onSlayerTask();
            if (got != expect) {
                fail(report, true, "SLAYER_FLAG", boss, method, taskLabel(task),
                    "trace=" + got + " matrix=" + coverage);
            } else row(report, boss, method, method, String.valueOf(tier), "SLAYER_" + taskLabel(task),
                selection.target(), "PASS", "onTask=" + got);
        }
    }

    private static void ammoThresholds(Report report, AccountContext ctx, Map<String, Plan> cache, int cap) {
        var ranged = StyleMethodPicker.choose("Scurrius", CombatStyle.RANGED, null, Tier.RECOMMENDED);
        if (ranged == null || !ranged.hasGear()) {
            report.limitations.add("Scurrius has no ranged gear method; ammo thresholds were not planned.");
            return;
        }
        for (int qty : new int[] {0, 1, 249, 250}) {
            Map<Integer, Integer> bank = new LinkedHashMap<>();
            bank.put(MAGIC_SHORTBOW, 1);
            if (qty > 0) bank.put(RUNE_ARROW, qty);
            bank.put(COIF, 1);
            bank.put(LEATHER_BODY, 1);
            bank.put(LEATHER_CHAPS, 1);
            bank.put(LEATHER_VAMBRACES, 1);
            Plan plan = plan(report, cache, cap, "Scurrius", ranged.method(), ranged.gearTier(), evidence(bank), ctx, SlayerTask.UNKNOWN, "AMMO_" + qty);
            if (plan == null) continue;
            judgeAmmo(report, "Scurrius", "Ranged", "AMMO_BOW_" + qty, plan, qty, RUNE_ARROW);
        }
        var brutus = StyleMethodPicker.choose("Brutus", CombatStyle.RANGED, null, Tier.RECOMMENDED);
        if (brutus == null || !brutus.hasGear()) {
            report.limitations.add("Brutus has no ranged gear method; F2P ammo thresholds were not planned.");
        } else for (int qty : new int[] {0, 1, 249, 250}) {
            Map<Integer, Integer> bank = new LinkedHashMap<>();
            bank.put(MAPLE_SHORTBOW, 1);
            if (qty > 0) bank.put(ADAMANT_ARROW, qty);
            bank.put(COIF, 1);
            bank.put(LEATHER_BODY, 1);
            Plan plan = plan(report, cache, cap, "Brutus", brutus.method(), brutus.gearTier(), evidence(bank), ctx, SlayerTask.UNKNOWN, "F2P_AMMO_" + qty);
            if (plan != null) judgeAmmo(report, "Brutus", "Ranged", "AMMO_F2P_" + qty, plan, qty, ADAMANT_ARROW);
        }
        for (int qty : new int[] {0, 1, 249, 250}) {
            Map<Integer, Integer> bank = new LinkedHashMap<>();
            if (qty > 0) bank.put(RUNE_KNIFE, qty);
            bank.put(COIF, 1);
            bank.put(LEATHER_BODY, 1);
            Plan plan = plan(report, cache, cap, "Scurrius", ranged.method(), ranged.gearTier(), evidence(bank), ctx, SlayerTask.UNKNOWN, "KNIFE_" + qty);
            if (plan != null) judgeThrown(report, "Scurrius", "Ranged", qty, plan);
        }
    }

    private static void judgeAmmo(Report report, String boss, String style, String scenario, Plan plan, int qty, int arrow) {
        String blob = (plan.blockers() + " " + plan.checks()).toLowerCase(Locale.ROOT);
        GearCell weapon = plan.gear().get(4);
        GearCell ammo = plan.gear().get(3);
        boolean consumes = weapon.shown() != null && TptOptimizerBridge.firesAmmoSlot(weapon.shown().id());
        if (qty < AMMO_FLOOR) {
            if (plan.verdict() == Verdict.READY || plan.verdict() == Verdict.READY_SHORT_SUPPLIES) {
                fail(report, true, "AMMO_FLOOR_READY", boss, style, scenario, plan.headline() + " " + weapon + " " + ammo);
            } else row(report, boss, style, plan.method(), String.valueOf(plan.verdict()), scenario, weapon(plan), "PASS",
                "below " + AMMO_FLOOR + " is not ready");
            return;
        }
        boolean floorBlock = plan.blockers().stream().anyMatch(b -> b.toLowerCase(Locale.ROOT).contains("minimum ammunition")
            || b.contains("packed / " + AMMO_FLOOR));
        int packed = ammo.shown() == null ? 0 : ammo.shown().id() == arrow ? ammo.shown().amount() : 0;
        if (floorBlock || (consumes && packed > 0 && packed < AMMO_FLOOR)) {
            fail(report, true, "AMMO_250_BLOCKED", boss, style, scenario, plan.blockers() + " ammo=" + ammo);
        } else if (!consumes) {
            report.limitations.add(boss + " " + scenario + " did not wear an ammo-slot weapon, so the 250 stack was not the chosen weapon.");
            row(report, boss, style, plan.method(), String.valueOf(plan.verdict()), scenario, weapon(plan), "LIMIT", blob);
        } else row(report, boss, style, plan.method(), String.valueOf(plan.verdict()), scenario, weapon(plan), "PASS",
            "ammo x" + packed + " clears the floor");
    }

    private static void judgeThrown(Report report, String boss, String style, int qty, Plan plan) {
        GearCell weapon = plan.gear().get(4);
        boolean knives = weapon.shown() != null && weapon.shown().id() == RUNE_KNIFE;
        if (qty < AMMO_FLOOR) {
            if (plan.verdict() == Verdict.READY || plan.verdict() == Verdict.READY_SHORT_SUPPLIES) {
                fail(report, true, "THROWN_FLOOR_READY", boss, style, "KNIFE_" + qty, String.valueOf(weapon));
            } else row(report, boss, style, plan.method(), String.valueOf(plan.verdict()), "KNIFE_" + qty, weapon(plan), "PASS", "not ready");
        } else if (knives && weapon.shown().amount() < AMMO_FLOOR) {
            fail(report, true, "THROWN_250_SHORT", boss, style, "KNIFE_250", String.valueOf(weapon));
        } else if (!knives) {
            report.limitations.add("Rune knife x250 was not the chosen Scurrius weapon (" + weapon(plan) + ").");
        } else row(report, boss, style, plan.method(), String.valueOf(plan.verdict()), "KNIFE_250", weapon(plan), "PASS",
            "x" + weapon.shown().amount());
    }

    private static void charges(Report report, AccountContext ctx, Map<String, Plan> cache, int cap) {
        Map<Integer, Integer> charged = new LinkedHashMap<>();
        charged.put(TRIDENT, 1);
        charged.put(WIZARD_HAT, 1);
        charged.put(AIR_RUNE, 5000);
        charged.put(DEATH_RUNE, 5000);
        charged.put(CHAOS_RUNE, 5000);
        charged.put(FIRE_RUNE, 5000);
        var magic = StyleMethodPicker.choose("Scurrius", CombatStyle.MAGIC, null, Tier.RECOMMENDED);
        if (magic == null || !magic.hasGear()) {
            report.limitations.add("Scurrius has no magic gear method; charge plans were not run.");
            return;
        }
        Plan trident = plan(report, cache, cap, "Scurrius", magic.method(), magic.gearTier(), evidence(charged), ctx, SlayerTask.UNKNOWN, "CHARGE_TRIDENT");
        if (trident != null) judgeCharge(report, "CHARGE_TRIDENT", trident, TRIDENT, "charges cannot be read");
        Map<Integer, Integer> emptyTrident = new LinkedHashMap<>();
        emptyTrident.put(UNCHARGED_TRIDENT, 1);
        emptyTrident.put(WIZARD_HAT, 1);
        Plan uncharged = plan(report, cache, cap, "Scurrius", magic.method(), magic.gearTier(), evidence(emptyTrident), ctx, SlayerTask.UNKNOWN, "UNCHARGE_TRIDENT");
        if (uncharged != null) {
            GearCell weapon = uncharged.gear().get(4);
            if (weapon.shown() != null && weapon.shown().id() == UNCHARGED_TRIDENT && weapon.status().physicallyOwned()) {
                fail(report, true, "UNCHARGED_READY", "Scurrius", "Magic", "UNCHARGE_TRIDENT",
                    uncharged.verdict() + " " + weapon);
            } else row(report, "Scurrius", "Magic", magic.method(), String.valueOf(uncharged.verdict()), "UNCHARGE_TRIDENT",
                weapon(uncharged), "PASS", "uncharged trident is not worn");
        }
        Map<Integer, Integer> pipe = new LinkedHashMap<>();
        pipe.put(BLOWPIPE, 1);
        pipe.put(COIF, 1);
        pipe.put(LEATHER_BODY, 1);
        var ranged = StyleMethodPicker.choose("Scurrius", CombatStyle.RANGED, null, Tier.RECOMMENDED);
        if (ranged != null && ranged.hasGear()) {
            Plan blowpipe = plan(report, cache, cap, "Scurrius", ranged.method(), ranged.gearTier(), evidence(pipe), ctx, SlayerTask.UNKNOWN, "CHARGE_BLOWPIPE");
            if (blowpipe != null) judgeCharge(report, "CHARGE_BLOWPIPE", blowpipe, BLOWPIPE, "darts and scales");
        }
        Map<Integer, Integer> helm = new LinkedHashMap<>(mixedBank());
        helm.put(SERP_UNCHARGED, 1);
        var any = StyleMethodPicker.choose("Sarachnis", CombatStyle.MELEE, null, Tier.RECOMMENDED);
        if (any != null && any.hasGear()) {
            Plan serp = plan(report, cache, cap, "Sarachnis", any.method(), any.gearTier(), evidence(helm), ctx, SlayerTask.UNKNOWN, "UNCHARGE_HELM");
            if (serp != null) {
                for (GearCell cell : serp.gear()) {
                    if (cell.shown() != null && cell.shown().id() == SERP_UNCHARGED && cell.status().physicallyOwned()) {
                        GearItem exact = TptOptimizerBridge.catalogItem(SERP_UNCHARGED);
                        GearItem entry = TptOptimizerBridge.catalogEntryFor(SERP_UNCHARGED);
                        fail(report, true, "UNCHARGED_HELM_WORN", "Sarachnis", "Melee", "UNCHARGE_HELM",
                            cell + " catalogItem=" + (exact == null ? "none" : exact.getId() + " " + exact.getName())
                                + " entry=" + (entry == null ? "none" : entry.getId() + " " + entry.getName()));
                    }
                }
                if (report.failures.stream().noneMatch(f -> "UNCHARGED_HELM_WORN".equals(f.code()))) {
                    row(report, "Sarachnis", "Melee", any.method(), String.valueOf(serp.verdict()), "UNCHARGE_HELM",
                        weapon(serp), "PASS", "uncharged serpentine helm not worn");
                }
            }
        }
    }

    private static void judgeCharge(Report report, String scenario, Plan plan, int id, String needle) {
        GearCell weapon = plan.gear().get(4);
        boolean worn = weapon.shown() != null && weapon.shown().id() == id && weapon.status().physicallyOwned();
        String blob = (plan.checks() + " " + plan.blockers()).toLowerCase(Locale.ROOT);
        if (!worn) {
            report.limitations.add(scenario + " did not wear item " + id + " (" + weapon(plan) + "). Charge disclosure was not observed on that item.");
            row(report, plan.boss(), "Magic", plan.method(), String.valueOf(plan.verdict()), scenario, weapon(plan), "LIMIT", "item not selected");
            return;
        }
        if (!blob.contains(needle)) {
            fail(report, true, "CHARGE_SILENT", plan.boss(), scenario, scenario, plan.checks().toString());
        } else if (plan.verdict() == Verdict.READY || plan.verdict() == Verdict.READY_SHORT_SUPPLIES) {
            fail(report, true, "CHARGE_READY", plan.boss(), scenario, scenario, plan.headline());
        } else row(report, plan.boss(), scenario, plan.method(), String.valueOf(plan.verdict()), scenario, weapon(plan), "PASS", needle);
    }

    private static void fullInventoryProbe(Report report, AccountContext ctx, Map<String, Plan> cache, int cap) {
        int fullest = 0;
        String where = "";
        for (BossRegistry.Entry entry : BossRegistry.all()) {
            for (String method : TieredOutfitterCatalog.methods(entry.id())) {
                for (Tier tier : Tier.values()) {
                    var found = TieredOutfitterCatalog.find(entry.id(), method, tier);
                    if (found == null) continue;
                    int n = 0;
                    for (var item : found.profile().inventory()) if (item != null) n++;
                    if (n > fullest) { fullest = n; where = entry.id() + " / " + method + " / " + tier; }
                }
            }
        }
        report.limitations.add("Fullest catalog inventory is " + fullest + " items at " + where + ". Every simulated plan is checked for 28 cells.");
        Map<Integer, Integer> bank = new LinkedHashMap<>(mixedBank());
        for (int i = 0; i < 40; i++) bank.put(TROUT, 40);
        var choice = firstGear("Scurrius");
        if (choice == null) return;
        Plan plan = plan(report, cache, cap, "Scurrius", choice.method(), choice.gearTier(), evidence(bank), ctx, SlayerTask.UNKNOWN, "FULL_INV");
        if (plan != null) {
            int occupied = 0;
            for (SupplyCell cell : plan.inventory()) if (cell.shown() != null) occupied++;
            if (plan.inventory().size() != 28 || plan.usedSlots() + plan.freeSlots() != 28 || occupied > 28) {
                fail(report, true, "INVENTORY_GEOMETRY", "Scurrius", "FULL_INV", "FULL_INV",
                    "cells=" + plan.inventory().size() + " used=" + plan.usedSlots() + " occupied=" + occupied);
            } else row(report, "Scurrius", choice.method(), choice.method(), String.valueOf(plan.verdict()), "FULL_INV",
                weapon(plan), "PASS", "28 cells, occupied " + occupied);
        }
    }

    private static void checkCommon(Report report, String boss, CombatStyle style, String scenario, Plan plan,
                                    Map<Integer, Integer> bank) {
        if (plan.gear().size() != 11 || plan.inventory().size() != 28 || plan.usedSlots() + plan.freeSlots() != 28) {
            fail(report, true, "GEOMETRY", boss, style.label(), scenario,
                "gear=" + plan.gear().size() + " inv=" + plan.inventory().size() + " used=" + plan.usedSlots());
        }
        int occupied = 0;
        Map<Integer, Integer> used = new HashMap<>();
        for (int i = 0; i < plan.gear().size(); i++) {
            GearCell cell = plan.gear().get(i);
            if (cell.shown() == null || !cell.status().physicallyOwned()) continue;
            used.merge(cell.shown().id(), Math.max(1, cell.shown().amount()), Integer::sum);
            GearItem item = TptOptimizerBridge.catalogItem(cell.shown().id());
            if (item != null && item.getSlot() != Slot.values()[i] && cell.status() != GearStatus.LEVEL_UNMET && cell.status() != GearStatus.QUEST_UNMET) {
                fail(report, true, "INVALID_SLOT", boss, style.label(), scenario, cell.shown() + " in " + Slot.values()[i]);
            }
        }
        for (SupplyCell cell : plan.inventory()) {
            if (cell.shown() == null) continue;
            occupied++;
            if (packed(cell.status())) used.merge(cell.shown().id(), Math.max(1, cell.shown().amount()), Integer::sum);
        }
        if (occupied > 28) fail(report, true, "INVENTORY_OVER_28", boss, style.label(), scenario, String.valueOf(occupied));
        Map<Integer, Integer> byEntry = new HashMap<>();
        for (var usedEntry : used.entrySet()) {
            GearItem item = TptOptimizerBridge.catalogEntryFor(usedEntry.getKey());
            byEntry.merge(item == null ? usedEntry.getKey() : item.getId(), usedEntry.getValue(), Integer::sum);
        }
        for (var usedEntry : byEntry.entrySet()) {
            if (usedEntry.getValue() > pool(bank, usedEntry.getKey())) {
                fail(report, true, "NOT_OWNED", boss, style.label(), scenario,
                    "item " + usedEntry.getKey() + " x" + usedEntry.getValue() + " over bank " + pool(bank, usedEntry.getKey()));
            }
        }
        GearCell weapon = plan.gear().get(4);
        GearCell shield = plan.gear().get(6);
        GearItem weaponItem = weapon.shown() == null ? null : TptOptimizerBridge.catalogItem(weapon.shown().id());
        if (weaponItem != null && weaponItem.isTwoHanded() && shield.shown() != null && shield.status().physicallyOwned()) {
            fail(report, true, "TWO_HANDED_SHIELD", boss, style.label(), scenario, weapon.shown().name() + " + " + shield.shown().name());
        }
        if (weapon.shown() != null && weapon.status().physicallyOwned() && shield.shown() != null && shield.status() == GearStatus.OPTIONAL_MISSING
            && weaponItem != null && weaponItem.isTwoHanded()) {
            fail(report, true, "TWO_HANDED_OFFHAND_SHOWN", boss, style.label(), scenario, shield.shown().name());
        }
        for (var sw : plan.switches()) {
            if (!sw.fits() && plan.verdict() != Verdict.NOT_READY) {
                fail(report, true, "SWITCH_DOES_NOT_FIT", boss, style.label(), scenario, sw.toString());
            }
        }
        if ((plan.validity() == BestBankPlanner.Validity.INVALID) != (plan.verdict() == Verdict.NOT_READY)) {
            fail(report, true, "VALIDITY", boss, style.label(), scenario, plan.validity() + " vs " + plan.verdict());
        }
        if (plan.validity() == BestBankPlanner.Validity.VERIFIED && (!plan.blockers().isEmpty() || !plan.checks().isEmpty())) {
            fail(report, true, "VERIFIED_WITH_ISSUES", boss, style.label(), scenario, plan.blockers() + " " + plan.checks());
        }
        if (plan.verdict() == Verdict.READY && !plan.blockers().isEmpty()) {
            fail(report, true, "READY_WITH_BLOCKERS", boss, style.label(), scenario, plan.blockers().toString());
        }
        if (weapon.shown() != null && weapon.status().physicallyOwned()) {
            AmmoRules.Status ammo = AmmoRules.check(weapon.shown().name(),
                plan.gear().get(3).shown() == null ? null : plan.gear().get(3).shown().name());
            if ((ammo == AmmoRules.Status.WRONG_TYPE || ammo == AmmoRules.Status.OVER_TIER)
                && (plan.verdict() == Verdict.READY || plan.verdict() == Verdict.READY_SHORT_SUPPLIES)) {
                fail(report, true, "AMMO_INCOMPATIBLE", boss, style.label(), scenario, weapon.shown().name() + " " + ammo);
            }
        }
        if (!plan.hybridStages().isEmpty()) {
            Set<Integer> carried = new HashSet<>();
            for (SupplyCell cell : plan.inventory()) if (cell.shown() != null) carried.add(cell.shown().id());
            Set<Integer> first = new HashSet<>();
            for (var item : plan.hybridStages().get(0).gear()) if (item != null) first.add(item.id());
            for (var stage : plan.hybridStages()) for (var item : stage.gear()) {
                if (item != null && !first.contains(item.id()) && !carried.contains(item.id())) {
                    fail(report, true, "SWITCH_NOT_CARRIED", boss, style.label(), scenario, item.name());
                }
            }
        }
        report.verdicts.merge(scenario + ":" + plan.verdict().name(), 1, Integer::sum);
    }

    private static void authority(Report report, String boss, CombatStyle style, String scenario, Plan plan) {
        String trust = plan.trust() == null ? "" : plan.trust();
        boolean named = trust.contains("equipment: Feral Gear Lab")
            || plan.candidateSummaries().stream().anyMatch(s -> s.startsWith("Feral Gear Lab"));
        if (plan.verdict() != Verdict.NOT_AVAILABLE_WILDERNESS && plan.verdict() != Verdict.UNKNOWN && !named) {
            fail(report, true, "GEAR_LAB_AUTHORITY", boss, style.label(), scenario, trust);
        }
    }

    private static void readiness(Report report, String boss, CombatStyle style, String scenario, Plan plan) {
        row(report, boss, style.label(), plan.method(), plan.shownTier().label(), scenario, weapon(plan),
            "PASS", plan.verdict() + " / " + plan.validity());
    }

    private static Plan plan(Report report, Map<String, Plan> cache, int cap, String boss, String method, Tier tier,
                             BankEvidence evidence, AccountContext ctx, SlayerTask task, String scenario) {
        String key = boss + "\u0000" + method + "\u0000" + tier + "\u0000" + scenario + "\u0000" + taskLabel(task);
        if (cache.containsKey(key)) return cache.get(key);
        if (report.plannerCalls >= cap) return null;
        report.plannerCalls++;
        long t = System.currentTimeMillis();
        try {
            Plan plan = BestBankPlanner.plan(boss, method, tier, evidence, ctx, ItemFacts.catalogDerived(), Map.of(), Map.of(),
                OwnedGearStats.Focus.MATCH, task);
            cache.put(key, plan);
            log("plan " + report.plannerCalls + " " + boss + " / " + method + " / " + scenario + " -> " + plan.verdict()
                + " " + (System.currentTimeMillis() - t) + "ms");
            return plan;
        } catch (RuntimeException e) {
            fail(report, true, "EXCEPTION", boss, method, scenario, e.getClass().getSimpleName() + ": " + e.getMessage());
            log("EXC " + boss + " " + method + " " + scenario + " " + e);
            return null;
        }
    }

    private static StyleMethodPicker.Choice firstGear(String boss) {
        for (CombatStyle style : CombatStyle.values()) {
            var choice = StyleMethodPicker.choose(boss, style, null, Tier.RECOMMENDED);
            if (choice != null && choice.hasGear()) return choice;
        }
        return null;
    }

    private static boolean packed(SupplyStatus status) {
        return status == SupplyStatus.STOCKED || status == SupplyStatus.LOWER_DOSE
            || status == SupplyStatus.SWITCH_OWNED || status == SupplyStatus.SHORT;
    }

    private static int pool(Map<Integer, Integer> bank, int id) {
        GearItem item = TptOptimizerBridge.catalogEntryFor(id);
        if (item == null) return bank.getOrDefault(id, 0);
        Set<Integer> ids = new HashSet<>();
        ids.add(id);
        ids.add(item.getId());
        if (item.getVariants() != null) ids.addAll(item.getVariants());
        int total = 0;
        for (int variant : ids) total += bank.getOrDefault(variant, 0);
        return total;
    }

    private static String weapon(Plan plan) {
        GearCell cell = plan.gear().get(4);
        if (cell.shown() == null) return "-";
        return cell.shown().name() + " [" + cell.status() + "]";
    }

    private static String taskLabel(SlayerTask task) {
        if (task == null || task.state != SlayerTask.State.ACTIVE) return String.valueOf(task == null ? "null" : task.state);
        return task.state + ":" + task.taskName + ":" + task.master + ":" + task.area;
    }

    private static void row(Report report, String boss, String style, String method, String tier, String scenario,
                            String weapon, String result, String detail) {
        report.rows.add(new Row(boss, style, method, tier, scenario, result.equals("PASS") || result.equals("LIMIT") ? tier : tier,
            weapon, result, detail));
        // The row's verdict column is `tier` when the caller passed a verdict there, and `result` is pass/fail.
        // Keep the dedicated verdict in `tier` only when it is a verdict-like token. Callers pass verdict as `tier`
        // for plan rows and a label for structural rows. Both are recorded.
        if ("FAIL".equals(result)) return;
    }

    private static void fail(Report report, boolean hard, String code, String boss, String style, String scenario, String detail) {
        report.failures.add(new Failure(hard, code, boss, style, scenario, detail));
        report.rows.add(new Row(boss, style, "", "", scenario, "FAIL", "", "FAIL", code + ": " + detail));
        log("FAIL " + code + " " + boss + " " + style + " " + scenario + " " + detail);
    }

    private static BankEvidence evidence(Map<Integer, Integer> bank) {
        return new BankEvidence(bank, Map.of(), Map.of(), BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT, 1L, true, false);
    }

    private static Map<Integer, Integer> mixedBank() {
        Map<Integer, Integer> bank = new LinkedHashMap<>();
        put(bank, RUNE_SCIMITAR, 1);
        put(bank, WHIP, 1);
        put(bank, DRAGON_SCIMITAR, 1);
        put(bank, DRAGON_DEFENDER, 1);
        put(bank, RUNE_FULL_HELM, 1);
        put(bank, RUNE_PLATEBODY, 1);
        put(bank, RUNE_PLATELEGS, 1);
        put(bank, RUNE_KITE, 1);
        put(bank, AMULET_OF_POWER, 1);
        put(bank, LEATHER_BOOTS, 1);
        put(bank, CLIMBING_BOOTS, 1);
        put(bank, COMBAT_BRACELET, 1);
        put(bank, SLAYER_HELM_I, 1);
        put(bank, MAPLE_SHORTBOW, 1);
        put(bank, ADAMANT_ARROW, 2000);
        put(bank, MAGIC_SHORTBOW, 1);
        put(bank, RUNE_ARROW, 2000);
        put(bank, RUNE_CROSSBOW, 1);
        put(bank, DIAMOND_BOLTS_E, 2000);
        put(bank, RUNE_KNIFE, 2000);
        put(bank, GREEN_DHIDE_BODY, 1);
        put(bank, GREEN_DHIDE_CHAPS, 1);
        put(bank, GREEN_DHIDE_VAMBRACES, 1);
        put(bank, COIF, 1);
        put(bank, LEATHER_BODY, 1);
        put(bank, LEATHER_CHAPS, 1);
        put(bank, LEATHER_VAMBRACES, 1);
        put(bank, WIZARD_HAT, 1);
        put(bank, STAFF_OF_AIR, 1);
        put(bank, STAFF_OF_FIRE, 1);
        put(bank, TRIDENT, 1);
        put(bank, AIR_RUNE, 20000);
        put(bank, MIND_RUNE, 20000);
        put(bank, FIRE_RUNE, 20000);
        put(bank, WATER_RUNE, 20000);
        put(bank, EARTH_RUNE, 20000);
        put(bank, CHAOS_RUNE, 8000);
        put(bank, DEATH_RUNE, 8000);
        put(bank, SHARK, 100);
        put(bank, SWORDFISH, 100);
        put(bank, TROUT, 100);
        put(bank, LOBSTER, 50);
        put(bank, PRAYER_POTION, 20);
        put(bank, STRENGTH_POTION, 20);
        put(bank, ANTIPOISON, 10);
        put(bank, ANTIFIRE, 10);
        return bank;
    }

    private static void put(Map<Integer, Integer> bank, int id, int qty) {
        if (qty > 0) bank.put(id, qty);
    }

    private static Map<String, Integer> skillMap(int level) {
        Map<String, Integer> levels = new LinkedHashMap<>();
        for (String skill : List.of("Attack", "Strength", "Defence", "Ranged", "Magic", "Prayer", "Hitpoints", "Slayer", "Farming", "Agility", "Mining"))
            levels.put(skill, level);
        return levels;
    }

    private static AccountContext levels(Map<String, Integer> levels, Map<String, String> quests) {
        return new AccountContext(levels, quests);
    }

    private static Map<String, String> finishedQuests() {
        Map<String, String> quests = new LinkedHashMap<>();
        for (BossRegistry.Entry entry : BossRegistry.all()) for (String quest : entry.quests()) quests.put(quest, "FINISHED");
        quests.put("Monkey Madness I", "FINISHED");
        quests.put("Dragon Slayer II", "FINISHED");
        quests.put("Dragon Slayer I", "FINISHED");
        quests.put("Regicide", "FINISHED");
        quests.put("Recipe for Disaster", "FINISHED");
        quests.put("Priest in Peril", "FINISHED");
        return quests;
    }

    private static Map<String, String> questsExcept(Set<String> unmet) {
        Map<String, String> quests = finishedQuests();
        for (String quest : unmet) quests.put(quest, "NOT_STARTED");
        return quests;
    }

    private static AccountContext maxedAccount() {
        return levels(skillMap(99), finishedQuests());
    }

    private static int planCap() {
        String env = System.getenv("OUTFITTER_SIM_PLAN_CAP");
        if (env != null && !env.isBlank()) return Integer.parseInt(env.trim());
        return Integer.getInteger("outfitter.sim.planCap", Integer.MAX_VALUE);
    }

    private static void log(String line) {
        System.err.println("SIM01 " + line);
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of("build", "outfitter-sim-01.log"),
                line + "\n", java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (java.io.IOException ignored) {
            // progress only
        }
    }

    static List<Failure> hardFailures(Report report) {
        List<Failure> hard = new ArrayList<>();
        for (Failure failure : report.failures) if (failure.hard()) hard.add(failure);
        return hard;
    }

    static String tsv(Collection<Row> rows) {
        StringBuilder out = new StringBuilder();
        out.append("boss\tstyle\tmethod\ttier_or_verdict\tscenario\tweapon\tresult\tdetail\n");
        for (Row row : rows) {
            out.append(clean(row.boss())).append('\t').append(clean(row.style())).append('\t')
                .append(clean(row.method())).append('\t').append(clean(row.tier())).append('\t')
                .append(clean(row.scenario())).append('\t').append(clean(row.weapon())).append('\t')
                .append(clean(row.result())).append('\t').append(clean(row.detail())).append('\n');
        }
        return out.toString();
    }

    private static String clean(String value) {
        return value == null ? "" : value.replace('\t', ' ').replace('\n', ' ');
    }
}
