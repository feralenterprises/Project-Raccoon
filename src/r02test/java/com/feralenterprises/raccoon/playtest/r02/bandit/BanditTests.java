package com.feralenterprises.raccoon.playtest.r02.bandit;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.fixture.SkillObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

public final class BanditTests {
	private static int checks;
	private static final String SOURCE = "Scenario evidence";

	public static void main(String[] args) throws Exception {
		var data = BanditConsole.load(Path.of(args[0]));
		var a = TestFixtures.demoA(1, 1);
		var b = TestFixtures.demoB(1, 1);
		var banditA = session(data, a);
		var banditB = session(data, b);
		check(banditA.answer(a, "Can I do Dragon Slayer II?").contains("already complete"), "complete versus blocked quest");
		check(banditB.answer(b, "Can I do Dragon Slayer II?").contains("don't have enough evidence"), "unread prerequisite chain");
		check(banditA.answer(a, "How much Firemaking XP is banked?").contains("40,000"), "XP Stash exercises approved recipe and bank quantity");
		check(banditA.answer(a, "Can I reach level 70?").contains("Exact current XP is needed"), "follow-up remembers skill and withholds level prediction");
		check(banditB.answer(b, "How much Firemaking XP is banked?").contains("need a current"), "unobserved skill refuses estimate");
		check(banditA.answer(a, "How many Logs do I have?").contains("1000"), "same-account stock");
		check(banditB.answer(b, "How many Logs do I have?").contains("was 0"), "complete bank verifies zero");
		check(banditA.answer(a, "What's my Vorkath KC?").contains("48"), "official KC");
		check(banditB.answer(b, "What's my Vorkath KC?").contains("is 0"), "official zero");
		check(banditA.answer(a, "What am I doing right now?").contains("replaying"), "archive replay labelled");
		check(banditB.answer(b, "What is my activity?").contains("no verified active session"), "no live activity fabricated");
		check(banditA.answer(a, "Show sessions").contains("1 saved"), "archive presence");
		check(banditB.answer(b, "Show sessions").contains("empty observed archive"), "verified empty archive");
		check(banditB.answer(b, "Do I own the Beef pet?").contains("obtained"), "pet collection witness");
		check(banditA.answer(a, "Do I own the Beef pet?").contains("unknown"), "unread pet ownership");

		var progression = builder(2)
			.quest("Song of the Elves", verified(QuestState.NOT_STARTED))
			.quest("Druidic Ritual", verified(QuestState.NOT_STARTED))
			.skill("herblore", new SkillObservation(verified(68), Evidence.unknown())).build();
		banditA.answer(progression, "My goal is Song of the Elves");
		check(banditA.answer(progression, "What should I do next?").contains("next quest to review is Druidic Ritual"), "dependency frontier from supplied quest graph");
		banditA.answer(progression, "Prefer banked supplies");
		check(banditA.answer(progression, "What's next?").contains("banked training for Herblore (68/70)"), "preference changes which confirmed gap is prioritized");
		check(!banditB.restore(banditA.memory()), "cross-account goal restore denied");
		var relog = FixtureSnapshot.builder(AccountScope.of("A", 2)).generation(2).revision(1).build();
		check(session(data, relog).restore(banditA.memory()), "same account can restore its goal and preference");
		check(banditA.answer(relog, "What's next?").contains("current signed-in"), "epoch fence");
		check(banditA.answer(a, "What is my goal?").contains("current signed-in"), "out-of-order revision fence");
		check(banditA.answer(b, "Prefer quests").contains("current signed-in") && banditA.memory().bankFirst(), "wrong account cannot mutate preferences");
		var forgedGeneration = FixtureSnapshot.builder(a.scope()).generation(2).revision(2).build();
		check(banditA.answer(forgedGeneration, "What is my goal?").contains("current signed-in"), "generation fence");
		check(banditA.answer(TestFixtures.signedOut(1, 1), "What should I do?").contains("current signed-in"), "logout fence");
		check(session(data, a).answer(a, "My goal is Bowfa").contains("Bow of Faerdhinen") &&
			session(data, a).answer(a, "What's my Bowfa progress?").contains("8 of 13"), "reuse Pathfinder milestone reasoning");
		check(session(data, b).answer(b, "What's my Bowfa progress?").contains("can't verify"), "withhold unsupported route milestone");

		gear(data);
		training(data);
		check(session(data, a).answer(a, "How many firemaking and fletching levels can I train?").contains("one skill"),
			"ambiguous training question clarifies");
		check(session(data, a).answer(a, "Give me a shark's market price").contains("Ask about"), "unknown intent fails closed");
		check(session(data, a).answer(a, "x".repeat(513)).contains("512"), "bounded text handling");
		check(session(data, a).answer(a, "Can I train Firemaking to level 110?").contains("between level 1 and 99"), "unsupported level cap");
		long[] timings = new long[1000];
		var benchmark = session(data, a);
		for (int i = 0; i < timings.length; i++) {
			long start = System.nanoTime();
			benchmark.answer(a, i % 2 == 0 ? "Can I train Firemaking with my bank?" : "Can I do Song of the Elves?");
			timings[i] = System.nanoTime() - start;
		}
		Arrays.sort(timings);
		System.out.printf("BanditTests: %d checks passed. Warm mixed questions p95 %.3f ms, max %.3f ms.%n",
			checks, timings[949] / 1e6, timings[999] / 1e6);
	}

	private static void gear(BanditKnowledge data) {
		var encounter = data.outfits.encounter("vorkath");
		var kit = encounter.kits.get(encounter.defaultStyle);
		Map<Integer, Long> stocked = new LinkedHashMap<>();
		for (var slots : java.util.List.of(kit.gear, kit.inventory)) for (var slot : slots)
			if (slot.state == CombatCatalog.Slot.State.SUPPLIED) stocked.merge(slot.id, (long) slot.quantity, Long::sum);
		var ready = builder(1).container(stock(Container.BANK, ContainerState.CURRENT, stocked)).build();
		var empty = builder(1).container(stock(Container.BANK, ContainerState.CURRENT, Map.of()))
			.container(stock(Container.INVENTORY, ContainerState.CURRENT, Map.of()))
			.container(stock(Container.EQUIPMENT, ContainerState.CURRENT, Map.of())).build();
		var saved = builder(1).container(stock(Container.BANK, ContainerState.HISTORICAL, stocked)).build();
		check(!stocked.isEmpty() && session(data, ready).answer(ready, "Am I ready for Vorkath?").contains(stocked.size() + " of " + stocked.size()),
			"all documented kit item quantities witnessed");
		check(session(data, empty).answer(empty, "Check my Vorkath gear").contains("Verified shortfalls"), "current empty containers prove shortfalls");
		check(session(data, saved).answer(saved, "Check my Vorkath gear").contains("better bank"), "historical items cannot prove gear readiness");
		var bandit = session(data, ready);
		check(bandit.answer(ready, "Best in Bank for Vorkath").contains("don't have an account-verified"), "no fabricated optimizer result");
		var accepted = new GearAssessment(ready.scope(), 1, 1, "vorkath", verified(GearAssessment.Readiness.READY), java.util.List.of());
		var blocked = new GearAssessment(empty.scope(), 1, 1, "vorkath", verified(GearAssessment.Readiness.BLOCKED), java.util.List.of("Supplies below plan"));
		var wrongAccount = new GearAssessment(AccountScope.of("B", 1), 1, 1, "vorkath", verified(GearAssessment.Readiness.READY), java.util.List.of());
		var oldPlan = new GearAssessment(ready.scope(), 1, 0, "vorkath", verified(GearAssessment.Readiness.READY), java.util.List.of());
		var stalePlan = new GearAssessment(ready.scope(), 1, 1, "vorkath",
			Evidence.stale(GearAssessment.Readiness.READY, TestFixtures.T0, SOURCE), java.util.List.of());
		check(bandit.answer(ready, "Best in Bank for Vorkath", accepted).contains("verified ready"), "consume verified plan readiness");
		check(session(data, empty).answer(empty, "Best in Bank for Vorkath", blocked).contains("Supplies below plan"), "explain supplied blocker");
		check(bandit.answer(ready, "Best in Bank for Vorkath", wrongAccount).contains("don't have an account-verified"), "foreign plan rejected");
		check(bandit.answer(ready, "Best in Bank for Vorkath", oldPlan).contains("don't have an account-verified"), "old plan revision rejected");
		check(bandit.answer(ready, "Best in Bank for Vorkath", stalePlan).contains("don't have an account-verified"), "stale readiness rejected");
	}

	private static void training(BanditKnowledge data) {
		var skill = new SkillObservation(verified(1), verified(0L));
		var full = builder(1).skill("firemaking", skill)
			.container(stock(Container.BANK, ContainerState.CURRENT, Map.of(1511, 100L))).build();
		var empty = builder(1).skill("firemaking", skill)
			.container(stock(Container.BANK, ContainerState.CURRENT, Map.of())).build();
		var stale = builder(1).skill("firemaking", skill)
			.container(stock(Container.BANK, ContainerState.HISTORICAL, Map.of(1511, 100L))).build();
		var partial = builder(1).skill("firemaking", skill)
			.container(stock(Container.BANK, ContainerState.INCOMPLETE, Map.of(1511, 100L))).build();
		String question = "Can I train Firemaking to level 2?";
		check(session(data, full).answer(full, question).contains("reaches level 2"), "banked method reaches threshold");
		check(session(data, empty).answer(empty, question).contains("still need about 83 XP"), "verified empty bank shows target deficit");
		check(session(data, stale).answer(stale, question).contains("complete current bank"), "stale bank cannot project current training");
		check(session(data, partial).answer(partial, question).contains("complete current bank"), "incomplete bank cannot project current training");
		check(session(data, partial).answer(partial, "How many Logs do I have?").contains("Total stock remains unknown"), "observed partial stock is a lower bound");
	}

	private static Bandit session(BanditKnowledge data, FixtureSnapshot snapshot) {
		return new Bandit(data, snapshot.scope(), snapshot.generation());
	}

	private static FixtureSnapshot.Builder builder(long revision) {
		return FixtureSnapshot.builder(AccountScope.of("A", 1)).generation(1).revision(revision);
	}

	private static <T> Evidence<T> verified(T value) { return Evidence.verified(value, TestFixtures.T0, SOURCE); }

	private static ContainerObservation stock(Container container, ContainerState state, Map<Integer, Long> items) {
		return new ContainerObservation(container, state, TestFixtures.T0, SOURCE, items);
	}

	private static void check(boolean condition, String name) {
		if (!condition) throw new AssertionError(name);
		checks++;
	}
}
