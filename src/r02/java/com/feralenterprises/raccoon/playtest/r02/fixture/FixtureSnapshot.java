package com.feralenterprises.raccoon.playtest.r02.fixture;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The frame's one immutable account observation set. Every route reads only this (plus the scope-independent
 * {@link Registry}); a new revision is a new snapshot. {@code generation} is the binding generation at publication;
 * {@code revision} increases with every publication in a scope. Anything not supplied reads as UNKNOWN or UNAVAILABLE,
 * never as zero or empty.
 */
public final class FixtureSnapshot {
	public enum AccountType { REGULAR, IRONMAN, ULTIMATE, HARDCORE, GROUP, HARDCORE_GROUP, UNRANKED_GROUP }

	/** Each field has its own evidence; ended or unresolved assignments never inherit old target names. */
	public static final class SlayerAssignment {
		private final Evidence<Boolean> active;
		private final Evidence<Integer> remaining, original, master;
		private final Evidence<String> target, area;

		public SlayerAssignment(Evidence<Boolean> active, Evidence<Integer> remaining, Evidence<Integer> original,
				Evidence<Integer> master, Evidence<String> target, Evidence<String> area) {
			this.active = Objects.requireNonNull(active);
			this.remaining = Objects.requireNonNull(remaining);
			this.original = Objects.requireNonNull(original);
			this.master = Objects.requireNonNull(master);
			this.target = Objects.requireNonNull(target);
			this.area = Objects.requireNonNull(area);
		}
		public static SlayerAssignment unknown() {
			return new SlayerAssignment(Evidence.unknown(), Evidence.unknown(), Evidence.unknown(),
				Evidence.unknown(), Evidence.unknown(), Evidence.unknown());
		}
		public Evidence<Boolean> active() { return active; }
		public Evidence<Integer> remaining() { return remaining; }
		public Evidence<Integer> original() { return original; }
		public Evidence<Integer> master() { return master; }
		public Evidence<String> target() { return target; }
		public Evidence<String> area() { return area; }
	}
	public static final class CombatAchievement {
		private final int id, tier; private final String name, boss; private final Evidence<Boolean> completed;
		public CombatAchievement(int id,String name,String boss,int tier,Evidence<Boolean> completed) {
			this.id=id;this.name=Objects.requireNonNull(name);this.boss=Objects.requireNonNull(boss);this.tier=tier;this.completed=Objects.requireNonNull(completed);
		}
		public int id(){return id;} public int tier(){return tier;} public String name(){return name;}
		public String boss(){return boss;} public Evidence<Boolean> completed(){return completed;}
	}
	private final Map<Integer,CombatAchievement> combatAchievements;
	private final Evidence<AccountType> accountType;
	private final ModeWitness modeWitness;
	private final SlayerAssignment slayer;
	private final AccountScope scope;
	private final int generation;
	private final long revision;
	private final Map<Container, ContainerObservation> containers;
	private final Map<String, Evidence<QuestState>> quests;
	private final Map<String, Evidence<QuestState>> diaries;
	private final Map<String, Evidence<Integer>> officialKc;
	private final Map<String, Evidence<Integer>> manualKc;
	private final Map<String, Evidence<Long>> nativeCounts;
	private final Map<Integer, Evidence<Boolean>> obtainedCollectionItems;
	private final Map<Integer,Evidence<Boolean>> collectionItemStatus;
	private final Map<String,Map<Integer,Evidence<Boolean>>> collectionPages;
	private final Map<String, CollectionPage> cataloguedCollectionPages;
	private final Evidence<String> collectionSync;
	private final Map<Integer, Evidence<Integer>> collectionQuantities;
	private final Map<String, Evidence<String>> collectionUnlockNames;
	private final Map<String, Evidence<Integer>> collectionPageCounts;
	private final Map<String, SkillObservation> skills;
	private final Map<String, Evidence<CaptureState>> captures;
	private final Map<String, Evidence<Ownership>> collection;
	private final List<ArchiveRecord> archive;
	private final ArchiveRecord currentLogin;
	private final List<ImportedLoot> importedLoot;
	private final ActivityObservation activity;
	private final Evidence<Boolean> archiveAvailable;
	private final AccountMaintenance maintenance;
	private final Evidence<Boolean> membersWorld;
	private final Map<String, Evidence<Integer>> goalProgress;
	private final Map<Integer, ObservedItem> observedItems;
	private final Evidence<Integer> questPoints;
	private final Evidence<Coverage> questCoverage;
	private final Evidence<Coverage> diaryCoverage;

	private FixtureSnapshot(Builder b) {
		scope = Objects.requireNonNull(b.scope, "scope");
		generation = b.generation;
		revision = b.revision;
		Map<Container, ContainerObservation> c = new EnumMap<>(Container.class);
		for (Container k : Container.values()) c.put(k, b.containers.getOrDefault(k, ContainerObservation.unavailable(k)));
		containers = Collections.unmodifiableMap(c);
		quests = Collections.unmodifiableMap(new LinkedHashMap<>(b.quests));
		diaries = Collections.unmodifiableMap(new LinkedHashMap<>(b.diaries));
		officialKc = Collections.unmodifiableMap(new LinkedHashMap<>(b.officialKc));
		manualKc = Map.copyOf(b.manualKc);
		combatAchievements = Map.copyOf(b.combatAchievements);
		nativeCounts = Map.copyOf(b.nativeCounts);
		obtainedCollectionItems = Map.copyOf(b.obtainedCollectionItems);
		collectionItemStatus=Map.copyOf(b.collectionItemStatus);
		Map<String,Map<Integer,Evidence<Boolean>>> pages=new LinkedHashMap<>();
		b.collectionPages.forEach((k,v)->pages.put(k,Map.copyOf(v)));
		collectionPages = Map.copyOf(pages);
		cataloguedCollectionPages = Map.copyOf(b.cataloguedCollectionPages);
		collectionSync = b.collectionSync;
		collectionQuantities = Map.copyOf(b.collectionQuantities);
		collectionUnlockNames = Map.copyOf(b.collectionUnlockNames);
		collectionPageCounts = Map.copyOf(b.collectionPageCounts);
		skills = Collections.unmodifiableMap(new LinkedHashMap<>(b.skills));
		captures = Collections.unmodifiableMap(new LinkedHashMap<>(b.captures));
		collection = Collections.unmodifiableMap(new LinkedHashMap<>(b.collection));
		archive = Collections.unmodifiableList(new ArrayList<>(b.archive));
		currentLogin = b.currentLogin;
		importedLoot = List.copyOf(b.importedLoot);
		activity = b.activity;
		archiveAvailable = b.archiveAvailable;
		maintenance = scope.live() ? b.maintenance : AccountMaintenance.UNKNOWN;
		membersWorld = b.membersWorld;
		goalProgress = Collections.unmodifiableMap(new LinkedHashMap<>(b.goalProgress));
		observedItems = Collections.unmodifiableMap(new LinkedHashMap<>(b.observedItems));
		accountType = b.accountType;
		modeWitness = b.modeWitness;
		slayer = b.slayer;
		questPoints = b.questPoints;
		questCoverage = b.questCoverage;
		diaryCoverage = b.diaryCoverage;
		if (!scope.signedIn() && (activity.mode() != ActivityObservation.Mode.SIGNED_OUT && activity.mode() != ActivityObservation.Mode.NONE))
			throw new IllegalArgumentException("a signed-out snapshot has no current activity");
	}

	public static Builder builder(AccountScope scope) { return new Builder(scope); }

	public AccountScope scope() { return scope; }
	public int generation() { return generation; }
	public long revision() { return revision; }
	public ContainerObservation container(Container c) { return containers.get(c); }
	public Evidence<QuestState> quest(String name) { return quests.getOrDefault(name, Evidence.unknown()); }
	/** Authoritative current quest truth for eligibility consumers; historical evidence remains available via quest(). */
	public QuestState verifiedQuest(String name) {
		if (!scope.signedIn()) return null;
		Evidence<QuestState> row = quest(name);
		return row.status() == EvidenceStatus.VERIFIED ? row.value() : null;
	}
	/** Derived immutable view, not an independent source of account truth. */
	public Map<String, QuestState> verifiedQuests() {
		Map<String, QuestState> result = new LinkedHashMap<>();
		if (scope.signedIn()) quests.forEach((name, row) -> {
			QuestState state = verifiedQuest(name);
			if (state != null) result.put(name, state);
		});
		return Map.copyOf(result);
	}
	/** Diary tier progress keyed "Region Tier" ("Ardougne Easy"). */
	public Evidence<QuestState> diary(String regionTier) { return diaries.getOrDefault(regionTier, Evidence.unknown()); }
	/** Official KC by registry kcKey; UNKNOWN when not observed, VERIFIED_ZERO when observed as 0. */
	/** Absolute counts with original native metric namespace, not session deltas. */
	public Map<String, Evidence<Long>> nativeCounts() { return nativeCounts; }
	public Evidence<Boolean> collectionItemStatus(int itemId) {
		Evidence<Boolean> positive=obtainedCollectionItem(itemId);
		return positive.hasValue()&&Boolean.TRUE.equals(positive.value())?positive:collectionItemStatus.getOrDefault(itemId,Evidence.unknown());
	}
	public Map<String, Map<Integer, Evidence<Boolean>>> collectionPages() { return collectionPages; }
	public Map<String, CollectionPage> cataloguedCollectionPages() { return cataloguedCollectionPages; }
	public Evidence<String> collectionSync() { return collectionSync; }
	public Evidence<Integer> collectionQuantity(int id) { return collectionQuantities.getOrDefault(id, Evidence.unknown()); }

	/** A cache page retains its group and struct identity even when item IDs overlap other pages. */
	public static final class CollectionPage {
		private final String category, title;
		private final Map<Integer, Evidence<Boolean>> items;

		public CollectionPage(String category, String title, Map<Integer, Evidence<Boolean>> items) {
			this.category = category;
			this.title = title;
			this.items = Map.copyOf(items);
		}

		public String category() { return category; }
		public String title() { return title; }
		public Map<Integer, Evidence<Boolean>> items() { return items; }
	}
	public Evidence<Boolean> obtainedCollectionItem(int itemId) { return obtainedCollectionItems.getOrDefault(itemId, Evidence.unknown()); }
	public Map<String, Evidence<String>> collectionUnlockNames() { return collectionUnlockNames; }
	public Map<String, Evidence<Integer>> collectionPageCounts() { return collectionPageCounts; }
	public Evidence<Integer> officialKc(String kcKey) { return officialKc.getOrDefault(kcKey, Evidence.unknown()); }
	/** Recorded user input, not game-verified KC. Consumers must keep the distinction. */
	public Map<Integer,CombatAchievement> combatAchievements() { return combatAchievements; }
	public Evidence<Integer> manualKc(String kcKey) { return manualKc.getOrDefault(kcKey, Evidence.unknown()); }
	public SkillObservation skill(String skill) { return skills.getOrDefault(skill, SkillObservation.unobserved()); }
	/**
	 * Capture evidence by source. {@code "bank"} is derived from the BANK container so the two can never disagree (Lane C):
	 * CURRENT is VERIFIED, HISTORICAL is a stale VERIFIED, INCOMPLETE is PARTIAL, UNAVAILABLE is unavailable. A
	 * builder value for "bank" is ignored.
	 */
	/** PLAY: what the game client said about this item ID, or null (demo snapshots carry none). */
	public ObservedItem observedItem(int id) { return observedItems.get(id); }

	public Evidence<CaptureState> capture(String sourceId) {
		if (BANK_SOURCE.equals(sourceId)) return bankCapture(containers.get(Container.BANK));
		return captures.getOrDefault(sourceId, Evidence.unknown());
	}

	public static final String BANK_SOURCE = "bank";

	private static Evidence<CaptureState> bankCapture(ContainerObservation b) {
		switch (b.state()) {
			case CURRENT: return Evidence.verified(CaptureState.VERIFIED, b.observedAt(), b.source());
			case HISTORICAL: return Evidence.stale(CaptureState.VERIFIED, b.observedAt(), b.source());
			case INCOMPLETE: return Evidence.verified(CaptureState.PARTIAL, b.observedAt(), b.source());
			default: return Evidence.unavailable();
		}
	}

	/** Whether the quest observations cover the whole quest list (Lane D, C-06); UNKNOWN when not observed. */
	public Evidence<AccountType> accountType() { return accountType; }
	/** PF-N01-C1: the qualified mode witness of the intelligence binding that produced this snapshot, if any. */
	public Optional<ModeWitness> modeWitness() { return Optional.ofNullable(modeWitness); }

	/**
	 * PF-N01-C1: read-only account-mode witness from the existing account intelligence. It carries the verified
	 * ACCOUNT_TYPE ledger row's mode, original observation instant and source, and the intelligence run, binding and
	 * account scope that observed it. It is never synthesized: no witness exists for an unavailable, stale, restored or
	 * superseded row. A witness from one run or binding never qualifies another.
	 */
	public static final class ModeWitness {
		private final UUID run;
		private final long binding;
		private final AccountScope scope;
		private final AccountType mode;
		private final Instant observedAt;
		private final String source;

		public ModeWitness(UUID run, long binding, AccountScope scope, AccountType mode, Instant observedAt, String source) {
			this.run = Objects.requireNonNull(run);
			this.binding = binding;
			this.scope = Objects.requireNonNull(scope);
			this.mode = Objects.requireNonNull(mode);
			this.observedAt = Objects.requireNonNull(observedAt);
			this.source = Objects.requireNonNull(source);
			if (binding < 1 || !scope.live() || source.isBlank()) throw new IllegalArgumentException("invalid mode witness");
		}

		/** The intelligence instance (one client run) that observed the mode. */
		public UUID run() { return run; }
		/** The intelligence binding (renewed on every bind, hop and account change) that observed the mode; at least 1. */
		public long binding() { return binding; }
		public AccountScope scope() { return scope; }
		public AccountType mode() { return mode; }
		/** The original observation instant of the ledger row, never a publication or capture time. */
		public Instant observedAt() { return observedAt; }
		public String source() { return source; }

		/** True only for the exact run and binding; another run, binding or account never matches. */
		public boolean witnesses(UUID run, long binding, String account) {
			return this.run.equals(run) && this.binding == binding && scope.account().equals(account);
		}

		@Override
		public boolean equals(Object o) {
			if (!(o instanceof ModeWitness)) return false;
			ModeWitness w = (ModeWitness) o;
			return run.equals(w.run) && binding == w.binding && scope.equals(w.scope) && mode == w.mode
				&& observedAt.equals(w.observedAt) && source.equals(w.source);
		}

		@Override
		public int hashCode() { return Objects.hash(run, binding, scope, mode, observedAt, source); }

		@Override
		public String toString() { return "ModeWitness(" + mode + ", binding " + binding + ")"; }
	}
	public SlayerAssignment slayer() { return slayer; }
	public Evidence<Integer> questPoints() { return questPoints; }
	public Evidence<Coverage> questCoverage() { return questCoverage; }
	/** Whether the diary observations cover every region and tier; UNKNOWN when not observed. */
	public Evidence<Coverage> diaryCoverage() { return diaryCoverage; }
	public Evidence<Ownership> ownership(String petKey) { return collection.getOrDefault(petKey, Evidence.unknown()); }
	/** Whether the archive was observed at all; when not, an empty {@link #archive()} means unknown, not "no sessions". */
	public Evidence<Boolean> archiveAvailable() { return archiveAvailable; }
	public AccountMaintenance maintenance() { return maintenance; }
	/** The world this live scope is on: true members, false free-to-play; unknown when not observed (never assumed). */
	public Evidence<Boolean> membersWorld() { return membersWorld; }
	public List<ArchiveRecord> archive() { return archive; }
	public Optional<ArchiveRecord> currentLogin() { return Optional.ofNullable(currentLogin); }
	/** Retained external aggregates. They can overlap Raccoon-observed loot and remain a separate view. */
	public List<ImportedLoot> importedLoot() { return importedLoot; }
	public Optional<ArchiveRecord> record(String id) { return archive.stream().filter(r -> r.id().equals(id)).findFirst(); }
	public ActivityObservation activity() { return activity; }
	/** Observed milestone progress for a goal (for example {@code bowfa}: completed milestones); UNKNOWN when unobserved. */
	public Evidence<Integer> goalProgress(String goal) { return goalProgress.getOrDefault(goal, Evidence.unknown()); }

	/** Builder; one per publication. Not thread-safe; the built snapshot is. */
	public static final class Builder {
		private final AccountScope scope;
		private int generation;
		private long revision;
		private final Map<Container, ContainerObservation> containers = new EnumMap<>(Container.class);
		private final Map<String, Evidence<QuestState>> quests = new LinkedHashMap<>();
		private final Map<String, Evidence<QuestState>> diaries = new LinkedHashMap<>();
		private final Map<String, Evidence<Integer>> officialKc = new LinkedHashMap<>();
		private final Map<String, Evidence<Integer>> manualKc = new LinkedHashMap<>();
		private final Map<Integer,CombatAchievement> combatAchievements = new LinkedHashMap<>();
		private final Map<String, Evidence<Long>> nativeCounts = new LinkedHashMap<>();
		private final Map<Integer, Evidence<Boolean>> obtainedCollectionItems = new LinkedHashMap<>();
		private final Map<Integer,Evidence<Boolean>> collectionItemStatus=new LinkedHashMap<>();
		private final Map<String,Map<Integer,Evidence<Boolean>>> collectionPages=new LinkedHashMap<>();
		private final Map<String, CollectionPage> cataloguedCollectionPages = new LinkedHashMap<>();
		private Evidence<String> collectionSync = Evidence.unknown();
		private final Map<Integer, Evidence<Integer>> collectionQuantities = new LinkedHashMap<>();
		private final Map<String, Evidence<String>> collectionUnlockNames = new LinkedHashMap<>();
		private final Map<String, Evidence<Integer>> collectionPageCounts = new LinkedHashMap<>();
		private final Map<String, SkillObservation> skills = new LinkedHashMap<>();
		private final Map<String, Evidence<CaptureState>> captures = new LinkedHashMap<>();
		private final Map<String, Evidence<Ownership>> collection = new LinkedHashMap<>();
		private final List<ArchiveRecord> archive = new ArrayList<>();
		private ArchiveRecord currentLogin;
		private List<ImportedLoot> importedLoot = List.of();
		private ActivityObservation activity = ActivityObservation.none();
		private Evidence<Boolean> archiveAvailable = Evidence.unknown();
		private AccountMaintenance maintenance = AccountMaintenance.UNKNOWN;
		private Evidence<Boolean> membersWorld = Evidence.unknown();
		public Builder membersWorld(Evidence<Boolean> e) { membersWorld = Objects.requireNonNull(e); return this; }
		private final Map<String, Evidence<Integer>> goalProgress = new LinkedHashMap<>();
		private final Map<Integer, ObservedItem> observedItems = new LinkedHashMap<>();
		private Evidence<AccountType> accountType = Evidence.unknown();
		private ModeWitness modeWitness;
		private SlayerAssignment slayer = SlayerAssignment.unknown();
		private Evidence<Integer> questPoints = Evidence.unknown();
		private Evidence<Coverage> questCoverage = Evidence.unknown();
		private Evidence<Coverage> diaryCoverage = Evidence.unknown();

		private Builder(AccountScope scope) { this.scope = scope; }

		public AccountScope scope() { return scope; }
		public Builder accountType(Evidence<AccountType> e) { accountType = Objects.requireNonNull(e); return this; }
		/** The mode evidence projected so far, read by the account intelligence after its own projection. */
		public Evidence<AccountType> accountTypeEvidence() { return accountType; }
		/** PF-N01-C1: only a witness for this builder's own scope, matching its projected mode and time, is accepted. */
		public Builder modeWitness(ModeWitness witness) {
			if (witness != null && (!witness.scope().equals(scope) || accountType.status() != EvidenceStatus.VERIFIED
					|| accountType.value() != witness.mode() || !witness.observedAt().equals(accountType.observedAt())))
				throw new IllegalArgumentException("mode witness does not match this snapshot");
			modeWitness = witness;
			return this;
		}
		public Builder slayer(SlayerAssignment e) { slayer = Objects.requireNonNull(e); return this; }
		public Builder questPoints(Evidence<Integer> e) { questPoints = Objects.requireNonNull(e); return this; }
		public Builder generation(int g) { generation = g; return this; }
		public Builder revision(long r) { revision = r; return this; }
		public Builder container(ContainerObservation o) { containers.put(o.container(), o); return this; }
		public Builder quest(String name, Evidence<QuestState> e) { quests.put(name, e); return this; }
		public Builder diary(String regionTier, Evidence<QuestState> e) { diaries.put(regionTier, e); return this; }
		public Builder nativeCount(String key, Evidence<Long> e) { nativeCounts.put(key, e); return this; }
		public Builder collectionItemStatus(int id,Evidence<Boolean> e){collectionItemStatus.put(id,e);return this;}
		public Builder cataloguedCollectionPage(String key, CollectionPage page) {
			cataloguedCollectionPages.put(key, page);
			return this;
		}
		public Builder collectionSync(Evidence<String> evidence) { collectionSync = evidence; return this; }
		public Builder collectionQuantity(int id, Evidence<Integer> row) {
			collectionQuantities.merge(id, row, (old, next) -> next.observedAt().isBefore(old.observedAt()) ? old : next);
			return this;
		}
		public Builder collectionPageItem(String page,int id,Evidence<Boolean> e){collectionPages.computeIfAbsent(page,k->new LinkedHashMap<>()).put(id,e);return this;}
		public Builder obtainedCollectionItem(int id, Evidence<Boolean> e) {
			obtainedCollectionItems.merge(id, e, (old, next) -> {
				if (old.observedAt() == null || next.observedAt() == null) return next;
				if (old.status() != EvidenceStatus.STALE && next.status() == EvidenceStatus.STALE) return old;
				return next.observedAt().isBefore(old.observedAt()) ? old : next;
			});
			return this;
		}
		public Builder collectionUnlockName(String key, Evidence<String> e) { collectionUnlockNames.put(key, e); return this; }
		public Builder collectionPageCount(String key, Evidence<Integer> e) { collectionPageCounts.put(key, e); return this; }
		public Builder officialKc(String kcKey, Evidence<Integer> e) { officialKc.put(kcKey, e); return this; }
		public Builder combatAchievement(CombatAchievement task) { combatAchievements.put(task.id(), task); return this; }
		public Builder manualKc(String kcKey, Evidence<Integer> e) { manualKc.put(kcKey, e); return this; }
		public Builder skill(String skill, SkillObservation o) { skills.put(skill, o); return this; }
		public Builder capture(String sourceId, Evidence<CaptureState> e) { captures.put(sourceId, e); return this; }
		public Builder ownership(String petKey, Evidence<Ownership> e) { collection.put(petKey, e); return this; }
		public Builder currentLogin(ArchiveRecord record) { currentLogin = record; return this; }
		public Builder importedLoot(List<ImportedLoot> rows) { importedLoot = List.copyOf(rows); return this; }

		public Builder maintenance(AccountMaintenance observations) {
			maintenance = Objects.requireNonNull(observations);
			return this;
		}
		public Builder archive(Evidence<Boolean> available, List<ArchiveRecord> records) {
			archiveAvailable = Objects.requireNonNull(available);
			if (!available.hasValue() && !records.isEmpty()) throw new IllegalArgumentException("records need an observed archive");
			archive.clear();
			archive.addAll(records);
			return this;
		}
		public Builder activity(ActivityObservation a) { activity = Objects.requireNonNull(a); return this; }
		/** PLAY: the game client's own description of an item ID (name, category, RuneLite price). */
		public Builder observedItem(int id, ObservedItem o) { observedItems.put(id, Objects.requireNonNull(o)); return this; }
		public Builder goalProgress(String goal, Evidence<Integer> e) { goalProgress.put(goal, Objects.requireNonNull(e)); return this; }
		public Builder questCoverage(Evidence<Coverage> e) { questCoverage = Objects.requireNonNull(e); return this; }
		public Builder diaryCoverage(Evidence<Coverage> e) { diaryCoverage = Objects.requireNonNull(e); return this; }
		public FixtureSnapshot build() { return new FixtureSnapshot(this); }
	}
}
