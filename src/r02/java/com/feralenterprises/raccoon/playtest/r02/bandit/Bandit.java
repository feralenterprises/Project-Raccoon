package com.feralenterprises.raccoon.playtest.r02.bandit;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountSkills;
import com.feralenterprises.raccoon.playtest.r02.fixture.ActivityObservation;
import com.feralenterprises.raccoon.playtest.r02.fixture.Container;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.BanditPathfinder;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.PathfinderData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One conversational session for a single account epoch and binding generation. Call on a dedicated worker. */
public final class Bandit {
	private static final Pattern TARGET = Pattern.compile("\\b(?:level |to )([0-9]{1,3})\\b");
	private static final Pattern NORMALIZE = Pattern.compile("[^a-z0-9]+");
	private static final String HELP = "Ask about a quest, an Outfitter kit, bank stock, banked training, a boss count, a pet, your activity or saved sessions. You can also say ‘my goal is Song of the Elves’ or ‘prefer banked supplies’.";

	private final BanditKnowledge knowledge;
	private final AccountScope scope;
	private final int generation;
	private final QuestReasoning quests;
	private final Map<String, Integer> items = new LinkedHashMap<>();
	private final Map<String, PathfinderData.Quest> questNames = new LinkedHashMap<>();
	private final Map<String, CombatCatalog.Encounter> encounters = new LinkedHashMap<>();
	private final Map<String, String> petNames = new LinkedHashMap<>();
	private long revision = Long.MIN_VALUE;
	private String goal;
	private boolean bankFirst;
	private PathfinderData.Quest lastQuest;
	private String lastSkill;
	private CombatCatalog.Encounter lastEncounter;

	public Bandit(BanditKnowledge knowledge, AccountScope scope, int generation) {
		this.knowledge = Objects.requireNonNull(knowledge);
		this.scope = Objects.requireNonNull(scope);
		this.generation = generation;
		quests = new QuestReasoning(knowledge.pathfinder);
		knowledge.registry.items().forEach(i -> alias(items, i.name(), i.id()));
		knowledge.pathfinder.quests.forEach(q -> alias(questNames, q.name, q));
		knowledge.outfits.encounters().forEach(e -> {
			alias(encounters, e.name, e);
			alias(encounters, e.key, e);
			e.aliases.forEach(name -> alias(encounters, name, e));
		});
		knowledge.pets.forEach((k, v) -> alias(petNames, v, k));
	}

	public String answer(FixtureSnapshot snapshot, String question) {
		return answer(snapshot, question, null);
	}

	public String answer(FixtureSnapshot snapshot, String question, GearAssessment assessment) {
		if (!scope.signedIn() || !scope.equals(snapshot.scope()) || generation != snapshot.generation() || snapshot.revision() < revision)
			return "I need the current signed-in account snapshot to answer.";
		revision = snapshot.revision();
		if (question == null || question.length() > 512) return "Keep your question to 512 characters or fewer.";
		String text = normalize(question);
		PathfinderData.Quest quest = find(questNames, text);
		CombatCatalog.Encounter encounter = find(encounters, text);
		Set<String> skills = new LinkedHashSet<>();
		for (String skill : AccountSkills.ALL) if (has(text, skill)) skills.add(skill);
		if (text.equals("help") || text.isEmpty()) return HELP;
		if (text.equals("prefer banked supplies") || text.equals("prefer quests")) {
			bankFirst = text.equals("prefer banked supplies");
			return bankFirst ? "I'll show banked training options first when your goal has a verified skill gap."
				: "I'll show verified quest paths first when there's a next prerequisite to review.";
		}
		if (text.equals("forget my goal") || text.equals("clear my goal")) {
			goal = null;
			lastQuest = null;
			return "I've cleared your quest goal.";
		}
		boolean bowfa = has(text, "bowfa", "bow of faerdhinen");
		if (text.startsWith("my goal is ") || text.startsWith("remember my goal ") || text.startsWith("set goal ")) {
			if (quest == null && !bowfa) return "Name a Pathfinder quest or the Bow of Faerdhinen as your goal.";
			goal = bowfa ? "bowfa" : quest.slug;
			return "I'll remember " + (bowfa ? "the Bow of Faerdhinen" : quest.name) + " for this account.";
		}
		if (bowfa) return BanditPathfinder.route(snapshot, knowledge.pathfinder);
		if (has(text, "kill count", "kc", "how many kills")) {
			if (encounter == null) encounter = lastEncounter;
			if (encounter == null) return "Which boss's official count should I check?";
			lastEncounter = encounter;
			return killCount(snapshot, encounter);
		}
		if (has(text, "activity", "doing right now")) return activity(snapshot);
		if (has(text, "session", "sessions", "archive", "feral files")) return archive(snapshot);
		if (has(text, "pet", "obtained", "collection") || (has(text, "have", "own") && find(petNames, text) != null)) {
			String pet = find(petNames, text);
			if (pet == null) return "Which pet should I check in Feral Friends?";
			return fact(snapshot.ownership(pet), knowledge.pets.get(pet) + " ownership");
		}
		if (has(text, "gear", "kit", "ready", "outfitter", "best in bank") && (encounter != null || lastEncounter != null
			|| has(text, "gear", "kit", "outfitter", "best in bank"))) {
			if (encounter == null) encounter = lastEncounter;
			if (encounter == null) return "Which Outfitter encounter should I check?";
			lastEncounter = encounter;
			return gear(snapshot, encounter, text, assessment);
		}
		if (has(text, "bank", "stock", "have", "supplies") && skills.isEmpty()) {
			Integer item = find(items, text);
			if (item != null) return bank(snapshot, item);
		}
		if (has(text, "train", "training", "level", "xp", "banked") && (quest == null || !skills.isEmpty())) {
			if (skills.size() > 1) return "Which one skill should I check first?";
			String skill = skills.isEmpty() ? lastSkill : skills.iterator().next();
			if (skill == null) return "Which skill should I check in XP Stash?";
			lastSkill = skill;
			Matcher target = TARGET.matcher(text);
			Integer level = target.find() ? Integer.valueOf(target.group(1)) : null;
			if (level != null && (level < 1 || level > 99)) return "Choose a training target between level 1 and 99.";
			if (has(text, "bank", "banked", "xp", "train", "training") || level != null)
				return knowledge.xp.explain(snapshot, skill, level);
			return fact(snapshot.skill(skill).level(), "Your " + skill + " level");
		}
		if (quest != null || has(text, "goal", "goals", "next", "progress", "progression", "quest", "why")) {
			if (quest == null && "bowfa".equals(goal)) return BanditPathfinder.route(snapshot, knowledge.pathfinder);
			if (quest == null) quest = goal != null ? knowledge.pathfinder.questBySlug(goal) : lastQuest;
			if (quest == null) return "Which Pathfinder quest do you want to work toward?";
			lastQuest = quest;
			return quests.explain(snapshot, quest, bankFirst, knowledge.xp);
		}
		return HELP;
	}

	/** Goals and preferences can be kept in the host's existing per-account settings. Follow-ups are session-only. */
	public Memory memory() {
		return new Memory(scope.account(), goal, bankFirst);
	}

	/** Restore only from an authenticated same-account settings record on the session worker. */
	public boolean restore(Memory saved) {
		return saved != null && restore(saved.account, saved.goal, saved.bankFirst);
	}

	/** Account identity must come from the trusted settings partition, never from an entered question. */
	public boolean restore(String savedAccount, String savedGoal, boolean preferBanked) {
		if (!scope.signedIn() || !scope.account().equals(savedAccount)) return false;
		if (savedGoal != null && !"bowfa".equals(savedGoal) && knowledge.pathfinder.questBySlug(savedGoal) == null) return false;
		goal = savedGoal;
		bankFirst = preferBanked;
		return true;
	}

	public static final class Memory {
		private final String account;
		private final String goal;
		private final boolean bankFirst;

		private Memory(String account, String goal, boolean bankFirst) {
			this.account = account;
			this.goal = goal;
			this.bankFirst = bankFirst;
		}

		public String goal() { return goal; }
		public boolean bankFirst() { return bankFirst; }
	}

	private String gear(FixtureSnapshot snapshot, CombatCatalog.Encounter encounter, String text, GearAssessment assessment) {
		if (assessment != null && assessment.matches(snapshot, encounter.key) && current(assessment.readiness())) {
			String state = assessment.readiness().value() == GearAssessment.Readiness.READY
				? "verified ready under the selected plan" : "blocked under the selected plan";
			String answer = "Best in Bank reports " + encounter.name + " as " + state + ".";
			if (!assessment.reasons().isEmpty()) answer += " " + first(assessment.reasons()) + ".";
			return answer;
		}
		if (has(text, "best in bank"))
			return "I don't have an account-verified Best in Bank plan for " + encounter.name + " in this prototype. Ask to check its Outfitter kit.";
		var kit = encounter.kits.get(encounter.defaultStyle);
		if (kit == null) return "Outfitter has no supplied default kit for " + encounter.name + ".";
		Map<Integer, Long> required = new LinkedHashMap<>();
		int unspecified = 0;
		for (List<CombatCatalog.Slot> slots : List.of(kit.gear, kit.inventory)) for (CombatCatalog.Slot slot : slots) {
			if (slot.state == CombatCatalog.Slot.State.UNKNOWN) unspecified++;
			if (slot.state == CombatCatalog.Slot.State.SUPPLIED) required.merge(slot.id, (long) slot.quantity, Long::sum);
		}
		if (required.isEmpty()) return "Outfitter has no specified item quantities for this " + encounter.name + " kit.";
		List<String> shortfalls = new ArrayList<>(), unknown = new ArrayList<>();
		int covered = 0;
		for (var req : required.entrySet()) {
			long witnessed = 0;
			boolean complete = true;
			for (Container holder : List.of(Container.BANK, Container.INVENTORY, Container.EQUIPMENT)) {
				var stock = snapshot.container(holder).quantity(req.getKey());
				if (current(stock)) witnessed = Math.min(req.getValue(), witnessed + Math.min(req.getValue(), stock.value()));
				else if (stock.status() != EvidenceStatus.VERIFIED_ABSENT) complete = false;
			}
			if (witnessed >= req.getValue()) covered++;
			else if (complete) shortfalls.add(knowledge.registry.itemName(req.getKey()) + " × " + (req.getValue() - witnessed));
			else unknown.add(knowledge.registry.itemName(req.getKey()));
		}
		String answer = "I can verify stock for " + covered + " of " + required.size() + " listed item types in the " + encounter.name + " Outfitter reference kit.";
		if (!shortfalls.isEmpty()) answer += " Verified shortfalls: " + first(shortfalls) + ".";
		if (!unknown.isEmpty()) answer += " I need better bank, inventory or equipment coverage for " + first(unknown) + ".";
		if (unspecified > 0) answer += " The kit has " + unspecified + " unspecified slots.";
		return answer + " Access, equipment eligibility and encounter readiness still need a verified plan.";
	}

	private String bank(FixtureSnapshot snapshot, int id) {
		var bank = snapshot.container(Container.BANK);
		var quantity = bank.quantity(id);
		String label = knowledge.registry.itemName(id) + " bank stock";
		if (quantity.status() == EvidenceStatus.VERIFIED_ABSENT) return label + " was 0 in your current complete bank capture.";
		if (current(quantity) && bank.state() == com.feralenterprises.raccoon.playtest.r02.fixture.ContainerState.INCOMPLETE)
			return "Your partial bank capture witnessed " + quantity.value() + " × " + knowledge.registry.itemName(id) + ". Total stock remains unknown.";
		if (!quantity.hasValue() && bank.retained() != null) quantity = bank.retained().quantity(id);
		return fact(quantity, label);
	}

	private String killCount(FixtureSnapshot snapshot, CombatCatalog.Encounter encounter) {
		var def = knowledge.registry.encounter(encounter.key).orElse(null);
		if (def == null || def.kcKeys().isEmpty()) return "I have no reviewed official count key for " + encounter.name + ".";
		if (def.kcKeys().size() > 1)
			return def.kcKeys().stream().map(key -> fact(snapshot.officialKc(key), key + " official count"))
				.collect(java.util.stream.Collectors.joining(" "));
		return fact(snapshot.officialKc(def.kcKey()), encounter.name + " official count");
	}

	private String archive(FixtureSnapshot snapshot) {
		var available = snapshot.archiveAvailable();
		if (!available.hasValue() || !available.value()) return "Feral Files has no available archive evidence for this account.";
		var latest = snapshot.archive().stream().max(Comparator.comparing(r -> r.started())).orElse(null);
		String summary = latest == null ? "Feral Files shows an empty observed archive."
			: "Feral Files shows " + snapshot.archive().size() + " saved sessions. Latest record: " + latest.title() + ".";
		return available.status() == EvidenceStatus.STALE ? "From the saved archive dated " + available.observedAt() + ": " + summary : summary;
	}

	private String activity(FixtureSnapshot snapshot) {
		var activity = snapshot.activity();
		if (activity.mode() == ActivityObservation.Mode.NONE || activity.mode() == ActivityObservation.Mode.UNSUPPORTED
			|| activity.mode() == ActivityObservation.Mode.REFERENCE || activity.mode() == ActivityObservation.Mode.SIGNED_OUT)
			return "Current Activity has no verified active session for this account.";
		if (activity.mode() == ActivityObservation.Mode.REPLAY)
			return snapshot.record(activity.replayRecordId()).map(r -> "Current Activity is replaying the saved record " + r.title() + ".")
				.orElse("Current Activity has a replay selection, but the record is unavailable.");
		return "Current Activity reports " + activity.mode().name().toLowerCase(Locale.ROOT) + ".";
	}

	static boolean current(Evidence<?> evidence) {
		return evidence.status() == EvidenceStatus.VERIFIED || evidence.status() == EvidenceStatus.VERIFIED_ZERO;
	}

	static String state(Evidence<?> evidence) { return evidence.status().name().toLowerCase(Locale.ROOT); }

	private static String fact(Evidence<?> evidence, String label) {
		if (current(evidence)) return label + " is " + evidence.value().toString().toLowerCase(Locale.ROOT) + " (" + evidence.source() + ").";
		if (evidence.status() == EvidenceStatus.STALE)
			return label + " was " + evidence.value().toString().toLowerCase(Locale.ROOT) + " in the saved reading dated " + evidence.observedAt() + ". I can't verify its current value.";
		return label + " is " + state(evidence) + " for this account.";
	}

	private static String first(List<String> values) {
		return String.join(", ", values.subList(0, Math.min(3, values.size()))) + (values.size() > 3 ? " and " + (values.size() - 3) + " more" : "");
	}

	static String normalize(String value) {
		return NORMALIZE.matcher(value.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "")).replaceAll(" ").strip();
	}

	private static boolean has(String text, String... phrases) {
		String padded = " " + text + " ";
		for (String phrase : phrases) if (padded.contains(" " + phrase + " ")) return true;
		return false;
	}

	private static <T> void alias(Map<String, T> index, String label, T value) {
		String name = normalize(label);
		if (name.isEmpty()) return;
		if (index.containsKey(name) && !Objects.equals(index.get(name), value)) index.put(name, null);
		else index.put(name, value);
	}

	private static <T> T find(Map<String, T> index, String text) {
		T match = null;
		List<String> phrases = new ArrayList<>();
		for (String name : index.keySet()) if (has(text, name)) phrases.add(name);
		for (String phrase : phrases) {
			if (phrases.stream().anyMatch(other -> other.length() > phrase.length() && has(other, phrase))) continue;
			T value = index.get(phrase);
			if (value == null || (match != null && !match.equals(value))) return null;
			match = value;
		}
		return match;
	}
}
