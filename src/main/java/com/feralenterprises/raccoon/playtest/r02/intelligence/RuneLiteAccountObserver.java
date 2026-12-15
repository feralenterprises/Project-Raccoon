package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.Source;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.State;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Quest;
import net.runelite.api.ScriptID;
import net.runelite.api.WorldType;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;

/** Client-thread-only adapter for one authenticated PLAY login epoch. No persistence or UI work. */
public final class RuneLiteAccountObserver {
	public enum AccountType { REGULAR, IRONMAN, ULTIMATE, HARDCORE, GROUP, HARDCORE_GROUP, UNRANKED_GROUP }

	static final int QUESTS_PER_TICK = 12;
	/** Reserved non-quest key: the exact game counter, not a sum of completed quests. */
	public static final String QUEST_POINTS = "quest-points";
	private static final int DIARIES_PER_TICK = 8;
	private static final long QUEST_BUDGET_NANOS = 2_000_000;
	private static final int PAGE_ATTEMPTS = 8;
	private static final int SETTLE_TICKS = 2;
	private static final Quest[] QUESTS = Quest.values();
	private static final AccountType[] ACCOUNT_TYPES = AccountType.values();

	static final Set<WorldType> NONSTANDARD_WORLDS = EnumSet.of(WorldType.SEASONAL, WorldType.DEADMAN,
		WorldType.BETA_WORLD, WorldType.NOSAVE_MODE, WorldType.TOURNAMENT_WORLD, WorldType.QUEST_SPEEDRUNNING,
		WorldType.FRESH_START_WORLD, WorldType.PVP_ARENA, WorldType.LAST_MAN_STANDING);
	private static final Set<Integer> SLAYER_VARPS = Set.of(VarPlayerID.SLAYER_COUNT, VarPlayerID.SLAYER_COUNT_ORIGINAL,
		VarPlayerID.SLAYER_TARGET, VarPlayerID.SLAYER_AREA);
	private static final Set<Integer> SLAYER_VARBITS = Set.of(VarbitID.SLAYER_MASTER, VarbitID.SLAYER_TARGET_BOSSID,
		VarbitID.SLAYER_MODIFIER_ID, VarbitID.SLAYER_MODIFIER_NEGATIVE, VarbitID.SLAYER_MODIFIER_VALUE);
	private static final Set<Integer> WATCHED_WIDGETS = Set.of(InterfaceID.QUESTLIST, InterfaceID.AREA_TASK,
		InterfaceID.JOURNALSCROLL, InterfaceID.COLLECTION, InterfaceID.KILL_LOG);
	private static final Set<String> SLAYER_KEYS = Set.of("active", "remaining", "target", "master", "area", "original");

	private final Client client;
	private final AccountScope scope;
	private final long accountHash;
	private final CombatAchievementReader combatAchievements = new CombatAchievementReader();
	private final Scan quests = new Scan();
	private final Scan diaries = new Scan();
	private final PageProbe collection = new PageProbe();
	private final FullCollectionReader fullCollection = new FullCollectionReader();
	private int lastCollectionObtained = -1, lastCollectionListed = -1;
	private boolean collectionTotalsDirty;
	private final PageProbe kills = new PageProbe();
	private int settled;
	/** ACT-BOSS-01: the encounter of the last kill line, so its duration line can be attributed. Client thread. */
	private String lastKcName;
	private int lastKcTick;
	private int lastTick = Integer.MIN_VALUE;
	private boolean typeDirty = true;
	private boolean spellbookDirty = true;
	/** Varbit SPELLBOOK values in order (Quest Helper's Spellbook enum: 0 normal … 3 Arceuus). */
	private static final String[] SPELLBOOKS = {"NORMAL", "ANCIENT", "LUNAR", "ARCEUUS"};
	private boolean slayerDirty = true;
	private boolean published;
	private long sequence;

	/** The host supplies its active scope and the authenticated live hash from the ready client. */
	public RuneLiteAccountObserver(Client client, AccountScope scope, long accountHash) {
		this.client = Objects.requireNonNull(client);
		if (accountHash == -1 || !scope.live() || !scope.account().equals(LiveObservation.accountKey(accountHash))) {
			throw new IllegalArgumentException("A matching authenticated live account is required");
		}
		this.scope = scope;
		this.accountHash = accountHash;
	}

	/** Feed once per GameTick. The returned deltas can be forwarded to the account-cache consumer. */
	public List<AccountObservation> tick(AccountScope active, Instant now) {
		if (!onScope(active)) return List.of();
		if (!ready()) return suspend(active, now);
		int tick = client.getTickCount();
		if (tick == lastTick) return List.of();
		lastTick = tick;
		if (settled < SETTLE_TICKS) {
			settled++;
			return List.of();
		}
		List<AccountObservation> changes = new ArrayList<>(5);
		if (typeDirty) {
			typeDirty = false;
			changes.add(readType(now));
		}
		if (spellbookDirty) {
			spellbookDirty = false;
			changes.add(readSpellbook(now));
		}
		if (slayerDirty) {
			slayerDirty = false;
			changes.add(readSlayer(now));
		}
		if (quests.cursor < QUESTS.length) changes.add(readQuests(now));
		if (diaries.cursor < DiaryTiers.ALL.size()) changes.add(readDiaries(now));
		if (collection.due(tick)) {
			capturePage(collection, true, tick, now, changes);
		} else if (kills.due(tick)) {
			capturePage(kills, false, tick, now, changes);
		}
		if (settled >= SETTLE_TICKS && tick >= 0) {
			CombatAchievementReader.Reading ca = combatAchievements.tick(client, tick);
			if (ca != null) changes.add(delta(Source.COMBAT_ACHIEVEMENTS, ca.complete ? State.VERIFIED : State.INCOMPLETE,
				now, "Game cache task ID and client/server CA varps", ca.rows, ca.unread));
		}
		if (collectionTotalsDirty) {
			collectionTotalsDirty = false;
			if (lastCollectionObtained >= 0 && collectionTotalsChanged()) {
				lastCollectionObtained = -1;
				changes.add(delta(Source.COLLECTION_LOG_FULL, State.STALE, now, "Game Collection Log totals changed", Map.of(), Set.of()));
			}
		}
		if (fullCollection.active()) {
			Map<String, Object> wholeLog = fullCollection.tick(client, tick);
			if (!wholeLog.isEmpty()) {
				lastCollectionObtained = (Integer) wholeLog.get("full:obtained");
				lastCollectionListed = (Integer) wholeLog.get("full:listed");
				changes.add(delta(Source.COLLECTION_LOG_FULL, State.VERIFIED, now,
					"Personal Collection Log search and matching game totals", wholeLog, Set.of()));
				changes.add(collectionReceipt(State.VERIFIED, now, "Verified"));
			} else if (!fullCollection.active()) {
				changes.add(collectionReceipt(State.INCOMPLETE, now,
					"The full item list could not be verified. Keep your personal log open and retry."));
			}
		}
		if (!changes.isEmpty()) published = true;
		return List.copyOf(changes);
	}

	private boolean collectionTotalsChanged() {
		try {
			return FullCollectionReader.agreed(client, VarPlayerID.COLLECTION_COUNT) != lastCollectionObtained
				|| FullCollectionReader.agreed(client, VarPlayerID.COLLECTION_COUNT_MAX) != lastCollectionListed;
		} catch (RuntimeException unavailable) {
			return true;
		}
	}

	/** Wire to non-LOGGED_IN state changes even when RuneLite stops delivering GameTick. */
	public List<AccountObservation> suspend(AccountScope active, Instant now) {
		if (!onScope(active)) return List.of();
		settled = 0;
		lastKcName = null;
		lastTick = Integer.MIN_VALUE;
		typeDirty = true;
		spellbookDirty = true;
		slayerDirty = true;
		quests.reset();
		diaries.reset();
		combatAchievements.reset();
		collection.clear();
		fullCollection.clear();
		lastCollectionObtained = -1;
		collectionTotalsDirty = false;
		kills.clear();
		if (!published) return List.of();
		published = false;
		List<AccountObservation> changes = new ArrayList<>();
		for (Source source : Source.values()) changes.add(delta(source, State.STALE, now, "Game client", Map.of(), Set.of()));
		return List.copyOf(changes);
	}

	public void varChanged(AccountScope active, int varp, int varbit) {
		if (CombatAchievementReader.watches(varp) && eligible(active)) combatAchievements.dirty();
		if ((varp == VarPlayerID.COLLECTION_COUNT || varp == VarPlayerID.COLLECTION_COUNT_MAX) && eligible(active))
			collectionTotalsDirty = true;
		boolean accountTypeChanged = varbit == VarbitID.IRONMAN;
		if (varbit == VarbitID.SPELLBOOK && eligible(active)) spellbookDirty = true;
		boolean questChanged = varp == VarPlayerID.QP;
		boolean diaryChanged = DiaryTiers.changed(varbit) || varp == VarPlayerID.DESERT_ACHIEVEMENT_DIARY
			|| varp == VarPlayerID.DESERT_ACHIEVEMENT_DIARY2;
		boolean taskChanged = SLAYER_VARPS.contains(varp) || SLAYER_VARBITS.contains(varbit);
		if (!(accountTypeChanged || questChanged || diaryChanged || taskChanged) || !eligible(active)) return;
		if (accountTypeChanged) typeDirty = true;
		if (questChanged) quests.reset();
		if (diaryChanged) diaries.reset();
		if (taskChanged) slayerDirty = true;
	}

	public void widgetLoaded(AccountScope active, int group) {
		if ((group == InterfaceID.CA_TASKS || group == InterfaceID.CA_OVERVIEW || group == InterfaceID.CA_BOSSES || group == InterfaceID.CA_BOSS) && eligible(active)) combatAchievements.dirty();
		if (!WATCHED_WIDGETS.contains(group) || !eligible(active)) return;
		switch (group) {
			case InterfaceID.QUESTLIST: quests.reset(); diaries.reset(); break;
			case InterfaceID.AREA_TASK:
			case InterfaceID.JOURNALSCROLL: diaries.reset(); break;
			case InterfaceID.COLLECTION: collection.arm(client.getTickCount()); break;
			case InterfaceID.KILL_LOG: kills.arm(client.getTickCount()); break;
			default: break;
		}
	}

	List<AccountObservation> requestCollectionSync(AccountScope active, Instant now) {
		if (!onScope(active) || fullCollection.active()) return List.of();
		String refusal = eligible(active) && settled >= SETTLE_TICKS
			? fullCollection.begin(client, client.getTickCount()) : "Account data is still loading. Retry in a moment.";
		published = true;
		return List.of(collectionReceipt(State.INCOMPLETE, now, refusal == null ? "Reading your personal log…" : refusal));
	}

	private AccountObservation collectionReceipt(State state, Instant now, String result) {
		return delta(Source.COLLECTION_LOG_SYNC, state, now, "Personal Collection Log", Map.of("attempt", result), Set.of());
	}

	void collectionScript(AccountScope active, net.runelite.api.events.ScriptPreFired e) {
		if (eligible(active)) fullCollection.event(e, client.getTickCount());
	}

	public void scriptFinished(AccountScope active, int script) {
		if (script != ScriptID.COLLECTION_DRAW_LIST && script != ScriptID.QUESTLIST_INIT) return;
		if (!eligible(active)) return;
		if (script == ScriptID.QUESTLIST_INIT) quests.reset();
		else collection.arm(client.getTickCount());
	}

	/** An optional account-only refresh. The host marshals panel requests to the client thread. */
	public void refresh(AccountScope active, Source source) {
		if (!eligible(active)) return;
		switch (source) {
			case ACCOUNT_TYPE: typeDirty = true; break;
			case SPELLBOOK: spellbookDirty = true; break;
			case QUESTS: quests.reset(); break;
			case DIARIES: diaries.reset(); break;
			case SLAYER: slayerDirty = true; break;
			default: break;
		}
	}

	/** Game-originated, unlabelled chat can witness absolute KC or a named Collection Log unlock. */
	public List<AccountObservation> chat(AccountScope active, ChatMessage event, Instant now) {
		if (event == null || (event.getType() != ChatMessageType.GAMEMESSAGE && event.getType() != ChatMessageType.SPAM)
			|| (event.getName() != null && !event.getName().isBlank()) || !eligible(active) || settled < SETTLE_TICKS) {
			return List.of();
		}
		if (event.getMessage() != null && event.getMessage().contains("combat task:")) combatAchievements.dirty();
		Map<String, Object> counts = NativeLogReaders.chatKc(event.getMessage());
		if (!counts.isEmpty()) {
			published = true;
			lastKcName = NativeLogReaders.chatKcName(event.getMessage());
			lastKcTick = client.getTickCount();
			return List.of(delta(Source.OFFICIAL_KC, State.INCOMPLETE, now, "Game chat count", counts, Set.of()));
		}
		// ACT-BOSS-01: the duration line right after a kill line carries that encounter's personal best.
		long best = NativeLogReaders.chatPersonalBest(event.getMessage());
		if (best > 0) {
			String name = lastKcName;
			int gap = client.getTickCount() - lastKcTick;
			lastKcName = null;
			if (name == null || gap < 0 || gap > 3) return List.of();
			published = true;
			return List.of(delta(Source.COLLECTION_LOG, State.INCOMPLETE, now, "Game chat personal best",
				Map.of("page:" + name + ":pb-ms", best), Set.of()));
		}
		if (event.getType() != ChatMessageType.GAMEMESSAGE) return List.of();
		String name = NativeLogReaders.collectionUnlock(event.getMessage());
		if (name == null) return List.of();
		try {
			if (client.getVarbitValue(VarbitID.OPTION_COLLECTION_NEW_ITEM) != 1) return List.of();
		} catch (RuntimeException unreadable) {
			return List.of();
		}
		published = true;
		return List.of(delta(Source.COLLECTION_LOG, State.INCOMPLETE, now, "Game chat Collection Log notice",
			Map.of("name:" + name.toLowerCase(java.util.Locale.ROOT), name), Set.of()),
			delta(Source.COLLECTION_LOG_FULL, State.STALE, now, "New collection unlock", Map.of(), Set.of()));
	}

	private boolean onScope(AccountScope active) {
		return scope.equals(active) && client.isClientThread();
	}

	private boolean eligible(AccountScope active) {
		return onScope(active) && ready();
	}

	private boolean ready() {
		try {
			if (client.getGameState() != GameState.LOGGED_IN || client.getAccountHash() != accountHash) return false;
			Set<WorldType> types = client.getWorldType();
			return types != null && Collections.disjoint(types, NONSTANDARD_WORLDS);
		} catch (RuntimeException unreadable) {
			return false;
		}
	}

	private AccountObservation readType(Instant now) {
		try {
			int raw = client.getVarbitValue(VarbitID.IRONMAN);
			if (raw >= 0 && raw < ACCOUNT_TYPES.length) {
				return delta(Source.ACCOUNT_TYPE, State.VERIFIED, now, "Game account-type varbit", Map.of("type", ACCOUNT_TYPES[raw]), Set.of());
			}
		} catch (RuntimeException unreadable) {
			// Wait for another type change or explicit refresh.
		}
		return delta(Source.ACCOUNT_TYPE, State.UNAVAILABLE, now, "Game account-type varbit", Map.of(), Set.of("type"));
	}

	private AccountObservation readSpellbook(Instant now) {
		try {
			int raw = client.getVarbitValue(VarbitID.SPELLBOOK);
			if (raw >= 0 && raw < SPELLBOOKS.length)
				return delta(Source.SPELLBOOK, State.VERIFIED, now, "Game spellbook varbit", Map.of("book", SPELLBOOKS[raw]), Set.of());
		} catch (RuntimeException unreadable) {
			// Wait for the next spellbook change or an explicit refresh.
		}
		return delta(Source.SPELLBOOK, State.UNAVAILABLE, now, "Game spellbook varbit", Map.of(), Set.of("book"));
	}

	private AccountObservation readQuests(Instant now) {
		Map<String, Object> rows = new LinkedHashMap<>();
		Set<String> unread = new LinkedHashSet<>();
		boolean first = quests.cursor == 0;
		long start = System.nanoTime();
		for (int i = 0; i < QUESTS_PER_TICK && quests.cursor < QUESTS.length; i++) {
			Quest quest = QUESTS[quests.cursor++];
			QuestState state = questState(quest);
			if (state == null) unread.add(quest.getName());
			else rows.put(quest.getName(), state);
			if (System.nanoTime() - start >= QUEST_BUDGET_NANOS) break;
		}
		State state = quests.progress(rows, unread, QUESTS.length);
		// Match Burrow's post-survey live varp read; an unfinished or wholly unread survey must not imply zero points.
		// A new survey invalidates the old counter until a fresh read at its end.
		if (first) {
			unread.add(QUEST_POINTS);
			// Old rows not yet revisited are not current evidence during a fresh survey.
			for (Quest quest : QUESTS) if (!rows.containsKey(quest.getName())) unread.add(quest.getName());
		}
		Map<String, Evidence<?>> result = new LinkedHashMap<>();
		rows.forEach((key, value) -> result.put(key, evidence(value, now, "Quest status script")));
		if (quests.cursor == QUESTS.length && state != State.UNAVAILABLE) {
			Integer points = null;
			try {
				int raw = client.getVarpValue(VarPlayerID.QP);
				if (raw >= 0 && raw <= 500) points = raw;
			} catch (RuntimeException unavailable) { /* keep any previous observation stale */ }
			if (points == null) {
				unread.add(QUEST_POINTS);
				if (state == State.VERIFIED) state = State.INCOMPLETE;
			} else {
				unread.remove(QUEST_POINTS);
				result.put(QUEST_POINTS, Evidence.count(points, now, "Game quest-point varp"));
			}
		}
		return new AccountObservation(scope, accountHash, Source.QUESTS, state, ++sequence, now, result, unread);
	}

	private QuestState questState(Quest quest) {
		try {
			client.runScript(ScriptID.QUEST_STATUS_GET, quest.getId());
			int[] stack = client.getIntStack();
			if (client.getIntStackSize() != 1 || stack == null || stack.length == 0) return null;
			switch (stack[0]) {
				case 0: return QuestState.IN_PROGRESS;
				case 1: return QuestState.NOT_STARTED;
				case 2: return QuestState.COMPLETE;
				default: return null;
			}
		} catch (RuntimeException unreadable) {
			return null;
		}
	}

	private AccountObservation readDiaries(Instant now) {
		Map<String, Object> rows = new LinkedHashMap<>();
		Set<String> unread = new LinkedHashSet<>();
		boolean first = diaries.cursor == 0;
		Integer desertHardCount = null;
		boolean readDesertHard = false;
		for (int i = 0; i < DIARIES_PER_TICK && diaries.cursor < DiaryTiers.ALL.size(); i++) {
			DiaryTiers.Tier tier = DiaryTiers.ALL.get(diaries.cursor++);
			Integer count = serverVarbit(tier.count);
			Integer flag = serverVarbit(tier.complete);
			String tasks = tier.key + ":tasks";
			String complete = tier.key + ":complete";
			Boolean done = flag == null ? null : DiaryTiers.completion(tier.complete, flag);
			if (tier.count == VarbitID.DESERT_HARD_COUNT) {
				desertHardCount = count;
				readDesertHard = true;
			}
			if (count == null || count < 0) unread.add(tasks);
			else rows.put(tasks, count);
			if (done == null) unread.add(complete);
			else rows.put(complete, done);
		}
		State tierState = diaries.progress(rows, unread, DiaryTiers.ALL.size());
		if (readDesertHard) DiaryTiers.desertHardTasks(client, desertHardCount, rows, unread);
		if (first) {
			for (DiaryTiers.Tier tier : DiaryTiers.ALL) {
				for (String field : List.of(":tasks", ":complete")) {
					String key = tier.key + field;
					if (!rows.containsKey(key)) unread.add(key);
				}
			}
			for (int task = 1; task <= 10; task++) {
				String key = "Desert Hard:task:" + task;
				if (!rows.containsKey(key)) unread.add(key);
			}
		}
		return delta(Source.DIARIES, tierState, now, "Server diary variables", rows, unread);
	}

	private Integer serverVarbit(int id) {
		try {
			return client.getServerVarbitValue(id);
		} catch (RuntimeException unreadable) {
			return null;
		}
	}

	private AccountObservation readSlayer(Instant now) {
		Map<String, Object> rows = new LinkedHashMap<>();
		Set<String> unread = new LinkedHashSet<>();
		try {
			SlayerReader.read(client, rows, unread);
		} catch (RuntimeException unreadable) {
			unread.addAll(SLAYER_KEYS);
		}
		State state = rows.isEmpty() ? State.UNAVAILABLE :
			(Boolean.FALSE.equals(rows.get("active")) || unread.isEmpty() ? State.VERIFIED : State.INCOMPLETE);
		return delta(Source.SLAYER, state, now, "Slayer assignment variables and game database", rows, unread);
	}

	private void capturePage(PageProbe probe, boolean isCollection, int tick, Instant now, List<AccountObservation> changes) {
		NativeLogReaders.Reading page;
		try {
			page = isCollection ? NativeLogReaders.collection(client) : NativeLogReaders.killLog(client);
		} catch (RuntimeException unreadable) {
			page = null;
		}
		NativeLogReaders.Reading stable = probe.accept(tick, page);
		if (stable != null) {
			changes.add(delta(isCollection ? Source.COLLECTION_LOG : Source.OFFICIAL_KC, State.INCOMPLETE, now,
				isCollection ? "Personal Collection Log page" : "In-game Kill Log page", stable.rows, stable.unread));
			if (!stable.headerKc.isEmpty()) changes.add(delta(Source.OFFICIAL_KC, State.INCOMPLETE, now,
				"Personal Collection Log count", stable.headerKc, Set.of()));
		}
	}

	private AccountObservation delta(Source source, State state, Instant now, String origin, Map<String, Object> values,
		Set<String> unread) {
		Objects.requireNonNull(now);
		Map<String, Evidence<?>> rows = new LinkedHashMap<>();
		values.forEach((key, value) -> rows.put(key, evidence(value, now, origin)));
		return new AccountObservation(scope, accountHash, source, state, ++sequence, now, rows, unread);
	}

	private static Evidence<?> evidence(Object value, Instant now, String source) {
		if (value instanceof Integer) return Evidence.count((Integer) value, now, source);
		if (value instanceof Long) return Evidence.quantity((Long) value, now, source);
		return Evidence.verified(value, now, source);
	}

	private static final class Scan {
		private int cursor;
		private boolean missed;
		private boolean observed;

		private void reset() { cursor = 0; missed = false; observed = false; }

		private State progress(Map<String, Object> rows, Set<String> unread, int size) {
			missed |= !unread.isEmpty();
			observed |= !rows.isEmpty();
			if (cursor < size) return State.INCOMPLETE;
			if (!observed) return State.UNAVAILABLE;
			return missed ? State.INCOMPLETE : State.VERIFIED;
		}
	}

	/** Require two matching reads following the draw. Poll sparsely while readable, stop after failures. */
	private static final class PageProbe {
		private int retries;
		private int nextTick;
		private NativeLogReaders.Reading previous;
		private NativeLogReaders.Reading emitted;

		private void arm(int tick) {
			clear();
			retries = PAGE_ATTEMPTS;
			nextTick = tick + 1;
		}

		private void clear() {
			retries = 0;
			previous = null;
			emitted = null;
		}

		private boolean due(int tick) { return retries > 0 && tick >= nextTick; }

		private NativeLogReaders.Reading accept(int tick, NativeLogReaders.Reading page) {
			nextTick = tick + 2;
			boolean stable = page != null && page.equals(previous);
			previous = page;
			if (!stable) {
				if (--retries == 0) clear();
				return null;
			}
			retries = PAGE_ATTEMPTS;
			if (page.equals(emitted)) return null;
			emitted = page;
			return page;
		}
	}
}
