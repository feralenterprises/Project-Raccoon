package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.QuestState;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.Source;
import com.feralenterprises.raccoon.playtest.r02.intelligence.AccountObservation.State;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.ScriptEvent;
import net.runelite.api.StructComposition;
import net.runelite.api.GameState;
import net.runelite.api.Quest;
import net.runelite.api.ScriptID;
import net.runelite.api.WorldType;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.DBTableID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;

public final class AccountObservationTests {
	private static int checks;

	public static void main(String[] args) {
		loginModesAndIsolation();
		questAndDiarySurvey();
		questPoints();
		questDiaryProjection();
		modeSlayerProjection();
		slayerAssignment();
		logPagesAndChat();
		petPageHistory();
		combatAchievementEvidence();
		fullCollectionEvidence();
		collectionCalibrationLifecycle();
		logProjection();
		hiscoreCalibrationProjection();
		registryDrivenKillIdentities();
		publicationBridge();
		publicationOverflowRegression();
		historyRoundTrip();
		historyWorker();
		finalHistoryLifecycle();
		persistenceIntegrityRegression();
		persistenceFailureDiagnostics();
		freshnessRegression();
		liveConnectionEndToEnd();
		intelligenceFailingReceipts();
		nativeEventBinding();
		nativeDetachRegression();
		cacheRoundTrip();
		boundedTickWork();
		modeWitnessContract();
		modeWitnessLifecycle();
		System.out.println("AccountObservationTests: " + checks + " checks passed");
	}

	private static void loginModesAndIsolation() {
		Fixture f = new Fixture();
		f.varbits.put(VarbitID.IRONMAN, 4);
		f.onClientThread = false;
		f.tick(3);
		check(f.nativeReads == 0 && f.events.isEmpty(), "EDT callbacks cannot touch gameplay reads");
		f.onClientThread = true;
		f.worlds = EnumSet.of(WorldType.SEASONAL);
		f.tick(4);
		check(f.nativeReads == 0 && f.events.isEmpty(), "seasonal progress is excluded");
		f.worlds = EnumSet.noneOf(WorldType.class);
		f.hash = 21;
		f.tick(4);
		check(f.nativeReads == 0 && f.events.isEmpty(), "changed hash cannot publish under the current scope");
		f.hash = 20;
		f.tick(2);
		check(f.nativeReads == 0, "login data waits for two settled game ticks");
		f.tick(1);
		check(f.value(Source.ACCOUNT_TYPE, "type") == RuneLiteAccountObserver.AccountType.GROUP, "group mode from pinned account-type varbit");
		for (int mode = 0; mode <= 6; mode++) {
			f.varbits.put(VarbitID.IRONMAN, mode);
			f.observer.varChanged(f.scope, -1, VarbitID.IRONMAN);
			f.tick(1);
			check(f.value(Source.ACCOUNT_TYPE, "type") == RuneLiteAccountObserver.AccountType.values()[mode],
				"supported account mode " + mode);
		}
		f.varbits.put(VarbitID.IRONMAN, 7);
		f.observer.varChanged(f.scope, -1, VarbitID.IRONMAN);
		f.tick(1);
		check(f.ledger.state(Source.ACCOUNT_TYPE) == State.STALE, "unrecognized mode retains the former value as stale");
		check(f.row(Source.ACCOUNT_TYPE, "type").status() == EvidenceStatus.STALE, "unrecognized mode never defaults to regular");
		f.phase = GameState.HOPPING;
		f.tick(1);
		check(f.ledger.state(Source.QUESTS) == State.STALE, "hop marks existing quest rows stale");
		check(f.ledger.state(Source.COLLECTION_LOG) == State.UNAVAILABLE, "hop does not manufacture historical evidence");
		f.phase = GameState.LOGGED_IN;
		int reads = f.nativeReads;
		f.tick(2);
		check(f.nativeReads == reads, "hop restarts the readiness gate");
		boolean refused = false;
		try {
			new RuneLiteAccountObserver(f.client, f.scope, 21);
		} catch (IllegalArgumentException expected) {
			refused = true;
		}
		check(refused, "constructor rejects a mismatched authenticated account");
	}

	private static void questAndDiarySurvey() {
		Fixture f = new Fixture();
		f.questResults.put(Quest.DADDYS_HOME.getId(), 2);
		f.questResults.put(Quest.COOKS_ASSISTANT.getId(), 99);
		f.varbits.put(VarbitID.ATJUN_EASY_DONE, 1);
		f.varbits.put(VarbitID.ATJUN_MED_DONE, 2);
		f.varbits.put(VarbitID.DESERT_HARD_COUNT, 2);
		f.varps.put(VarPlayerID.DESERT_ACHIEVEMENT_DIARY, 1 << 24);
		f.varps.put(VarPlayerID.DESERT_ACHIEVEMENT_DIARY2, 2);
		f.failedVarbits = Set.of(VarbitID.VARROCK_EASY_COUNT);
		f.tick(180);
		check(Quest.DADDYS_HOME.getId() == 17229 && f.value(Source.QUESTS, "Daddy's Home") == QuestState.COMPLETE,
			"Daddy's Home uses current pinned ID");
		check(f.ledger.state(Source.QUESTS) == State.INCOMPLETE && f.row(Source.QUESTS, "Cook's Assistant") == null,
			"unknown quest code produces incomplete survey and no invented state");
		check(f.maxQuestScripts <= RuneLiteAccountObserver.QUESTS_PER_TICK, "quest survey respects the per-tick script cap");
		check(f.questScripts == Quest.values().length, "each pinned quest is visited once");
		check(f.ledger.state(Source.DIARIES) == State.INCOMPLETE && f.row(Source.DIARIES, "Varrock Easy:tasks") == null,
			"unread diary counter stays missing without discarding other tiers");
		check(Boolean.FALSE.equals(f.value(Source.DIARIES, "Karamja Easy:complete")), "legacy Karamja started is incomplete");
		check(Boolean.TRUE.equals(f.value(Source.DIARIES, "Karamja Medium:complete")), "legacy Karamja done is complete");
		check(f.row(Source.DIARIES, "Ardougne Easy:tasks").status() == EvidenceStatus.VERIFIED_ZERO, "server-observed zero diary tasks");
		check(f.ledger.rows(Source.DIARIES).size() == 105, "48 paired tiers and 10 mapped tasks, with one unread tier field");
		check(Boolean.TRUE.equals(f.value(Source.DIARIES, "Desert Hard:task:1")) &&
			Boolean.TRUE.equals(f.value(Source.DIARIES, "Desert Hard:task:10")) &&
			Boolean.FALSE.equals(f.value(Source.DIARIES, "Desert Hard:task:2")), "both server task words agree with the diary count");
		f.varps.put(VarPlayerID.DESERT_ACHIEVEMENT_DIARY2, 0);
		f.observer.varChanged(f.scope, VarPlayerID.DESERT_ACHIEVEMENT_DIARY2, -1);
		f.tick(12);
		check(f.row(Source.DIARIES, "Desert Hard:task:10").status() == EvidenceStatus.STALE,
			"inconsistent task bits cannot overwrite an earlier positive");

		f.questResults.put(Quest.COOKS_ASSISTANT.getId(), 0);
		f.observer.varChanged(f.scope, VarPlayerID.QP, -1);
		f.failedVarbits = Set.of();
		f.varbits.put(VarbitID.VARROCK_EASY_COUNT, 8);
		f.observer.widgetLoaded(f.scope, InterfaceID.AREA_TASK);
		f.tick(180);
		check(f.ledger.state(Source.QUESTS) == State.VERIFIED &&
			f.value(Source.QUESTS, "Cook's Assistant") == QuestState.IN_PROGRESS, "quest-point change refreshes the survey");
		check(f.ledger.state(Source.DIARIES) == State.VERIFIED &&
			f.value(Source.DIARIES, "Varrock Easy:tasks").equals(8), "diary screen arms a fresh server survey");
		f.failedVarbits = Set.of(VarbitID.VARROCK_EASY_COUNT);
		f.observer.varChanged(f.scope, -1, VarbitID.VARROCK_EASY_COUNT);
		f.tick(12);
		check(f.row(Source.DIARIES, "Varrock Easy:tasks").status() == EvidenceStatus.STALE &&
			f.value(Source.DIARIES, "Varrock Easy:tasks").equals(8), "partial refresh preserves the prior exact reading as stale");
		f.stackSize = 0;
		f.observer.scriptFinished(f.scope, ScriptID.QUESTLIST_INIT);
		f.tick(180);
		check(f.ledger.state(Source.QUESTS) == State.STALE, "empty script stack leaves only dated quest history");
	}

	private static void questPoints() {
		Fixture f = new Fixture();
		String key = RuneLiteAccountObserver.QUEST_POINTS;
		f.varps.put(VarPlayerID.QP, 173);
		f.tick(3);
		check(f.row(Source.QUESTS, key) == null, "no quest points before a finished survey");
		f.tick(180);
		check(Integer.valueOf(173).equals(f.value(Source.QUESTS, key)), "actual quest points captured, not a completed-quest count");
		check("Game quest-point varp".equals(f.row(Source.QUESTS, key).source()), "quest-point counter has its own provenance");
		f.varps.put(VarPlayerID.QP, 501);
		f.observer.varChanged(f.scope, VarPlayerID.QP, -1);
		f.tick(1);
		check(f.row(Source.QUESTS, key).status() == EvidenceStatus.STALE, "new survey marks old counter stale");
		f.tick(180);
		check(f.row(Source.QUESTS, key).status() == EvidenceStatus.STALE &&
			Integer.valueOf(173).equals(f.value(Source.QUESTS, key)), "invalid counter preserves stale prior evidence");
		f.varps.put(VarPlayerID.QP, 0);
		f.observer.varChanged(f.scope, VarPlayerID.QP, -1);
		f.tick(180);
		check(f.row(Source.QUESTS, key).status() == EvidenceStatus.VERIFIED_ZERO, "witnessed zero is distinct from unavailable");
		Fixture unknown = new Fixture();
		unknown.stackSize = 0;
		unknown.tick(180);
		check(unknown.row(Source.QUESTS, key) == null, "unreadable survey cannot manufacture a zero count");
	}

	private static void questDiaryProjection() {
		Fixture f = new Fixture();
		f.questResults.put(Quest.DADDYS_HOME.getId(), 2);
		f.varps.put(VarPlayerID.QP, 173);
		f.varbits.put(VarbitID.ARDOUGNE_EASY_COUNT, 1);
		f.tick(180);
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.Builder builder =
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		check(QuestDiaryProjection.project(f.ledger, builder), "same scope projection accepted");
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot s = builder.build();
		check(s.quest("Daddy's Home").value() == QuestState.COMPLETE, "verified named quest reaches shared snapshot");
		check(s.questPoints().value() == 173, "exact quest points reach separate typed field");
		check(!s.quest("quest-points").hasValue(), "counter is not a quest");
		check(s.diary("Ardougne Easy").value() == QuestState.IN_PROGRESS, "observed tasks plus incomplete flag establish progress");
		check(!s.diary("unmapped tier").hasValue(), "unknown tier never fabricated");
		check(!QuestDiaryProjection.project(f.ledger,
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(AccountScope.of(f.scope.account(), 2))),
			"same account with wrong epoch rejected");
		check(!QuestDiaryProjection.project(f.ledger,
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(AccountScope.of("live-other", 1))),
			"foreign account rejected");
		f.observer.varChanged(f.scope, VarPlayerID.QP, -1);
		f.observer.widgetLoaded(f.scope, InterfaceID.AREA_TASK);
		f.tick(1);
		check(f.ledger.rows(Source.QUESTS).values().stream().anyMatch(e -> e.status() == EvidenceStatus.STALE),
			"unvisited quest rows stale during resurvey");
		check(f.ledger.rows(Source.DIARIES).values().stream().anyMatch(e -> e.status() == EvidenceStatus.STALE),
			"unvisited diary rows stale during resurvey");
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.Builder partial =
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		QuestDiaryProjection.project(f.ledger, partial);
		check(partial.build().questCoverage().value() == com.feralenterprises.raccoon.playtest.r02.fixture.Coverage.PARTIAL,
			"resurvey cannot claim complete coverage");
		f.apply(f.observer.suspend(f.scope, Instant.EPOCH.plusSeconds(200)));
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.Builder stale =
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		QuestDiaryProjection.project(f.ledger, stale);
		check(stale.build().questPoints().status() == EvidenceStatus.STALE, "suspended count remains stale");
	}

	private static com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot projectedModeSlayer(Fixture f) {
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.Builder b =
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		ModeSlayerProjection.project(f.ledger, b);
		return b.build();
	}

	private static void modeSlayerProjection() {
		Fixture f = new Fixture();
		f.varbits.put(VarbitID.IRONMAN, 4);
		f.varps.put(VarPlayerID.SLAYER_COUNT, 17);
		f.varps.put(VarPlayerID.SLAYER_COUNT_ORIGINAL, 20);
		f.varps.put(VarPlayerID.SLAYER_TARGET, 98);
		f.varps.put(VarPlayerID.SLAYER_AREA, 12);
		f.varbits.put(VarbitID.SLAYER_MASTER, 7);
		f.varbits.put(VarbitID.SLAYER_TARGET_BOSSID, 13);
		check(!projectedModeSlayer(f).accountType().hasValue(), "unobserved mode is not regular");
		f.tick(3);
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot s = projectedModeSlayer(f);
		check(s.accountType().value().name().equals("GROUP"), "account mode reaches typed model");
		check(s.slayer().active().value() && s.slayer().remaining().value() == 17, "active assignment and remaining count");
		check("Zulrah".equals(s.slayer().target().value()), "witnessed target projected");
		check("Isafdar".equals(s.slayer().area().value()) && s.slayer().master().value() == 7
			&& s.slayer().original().value() == 20, "other witnessed assignment fields");
		check(!ModeSlayerProjection.project(f.ledger,
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(AccountScope.of(f.scope.account(), 2))),
			"foreign epoch cannot project mode or slayer");
		f.unreadTask = true;
		f.varps.put(VarPlayerID.SLAYER_TARGET, 3);
		f.observer.varChanged(f.scope, VarPlayerID.SLAYER_TARGET, -1);
		f.tick(1);
		s = projectedModeSlayer(f);
		check(s.slayer().active().value() && !s.slayer().target().hasValue(), "unresolved new target cannot reuse old name");
		check(s.capture("slayer").value().name().equals("PARTIAL"), "incomplete assignment capture remains partial");
		f.varps.put(VarPlayerID.SLAYER_COUNT, 0);
		f.observer.varChanged(f.scope, VarPlayerID.SLAYER_COUNT, -1);
		f.tick(1);
		s = projectedModeSlayer(f);
		check(!s.slayer().active().value() && s.slayer().remaining().status() == EvidenceStatus.VERIFIED_ZERO,
			"ended task is explicit zero");
		check(!s.slayer().target().hasValue() && !s.slayer().original().hasValue(), "ended task retires previous assignment fields");
		f.varbits.put(VarbitID.IRONMAN, 99);
		f.observer.varChanged(f.scope, -1, VarbitID.IRONMAN);
		f.tick(1);
		check(projectedModeSlayer(f).accountType().status() == EvidenceStatus.STALE, "unread mode retains stale history, not regular");
		f.apply(f.observer.suspend(f.scope, Instant.EPOCH.plusSeconds(100)));
		check(projectedModeSlayer(f).slayer().remaining().status() == EvidenceStatus.STALE, "suspended assignment is not live");
	}

	private static void slayerAssignment() {
		Fixture f = new Fixture();
		f.varps.put(VarPlayerID.SLAYER_COUNT, 17);
		f.varps.put(VarPlayerID.SLAYER_COUNT_ORIGINAL, 20);
		f.varps.put(VarPlayerID.SLAYER_TARGET, 98);
		f.varps.put(VarPlayerID.SLAYER_AREA, 12);
		f.varbits.put(VarbitID.SLAYER_MASTER, 7);
		f.varbits.put(VarbitID.SLAYER_TARGET_BOSSID, 13);
		f.varbits.put(VarbitID.SLAYER_MODIFIER_ID, 2);
		f.varbits.put(VarbitID.SLAYER_MODIFIER_NEGATIVE, 1);
		f.varbits.put(VarbitID.SLAYER_MODIFIER_VALUE, 2);
		f.tick(3);
		check(f.ledger.state(Source.SLAYER) == State.VERIFIED && "Zulrah".equals(f.value(Source.SLAYER, "target")),
			"boss subtable resolves the witnessed task");
		check("Isafdar".equals(f.value(Source.SLAYER, "area")) && f.value(Source.SLAYER, "original").equals(18),
			"pins preserve area and server count modifier");
		f.varps.put(VarPlayerID.SLAYER_TARGET, 3);
		f.unreadTask = true;
		f.observer.varChanged(f.scope, VarPlayerID.SLAYER_TARGET, -1);
		f.tick(1);
		check(f.ledger.state(Source.SLAYER) == State.INCOMPLETE && f.row(Source.SLAYER, "target").status() == EvidenceStatus.STALE,
			"unresolved new target cannot inherit an authenticated prior assignment");
		check(f.value(Source.SLAYER, "remaining").equals(17), "other exact slayer fields still publish");
		f.varps.put(VarPlayerID.SLAYER_COUNT, 0);
		f.observer.varChanged(f.scope, VarPlayerID.SLAYER_COUNT, -1);
		f.tick(1);
		check(f.ledger.state(Source.SLAYER) == State.VERIFIED && Boolean.FALSE.equals(f.value(Source.SLAYER, "active")),
			"zero from the ready game verifies no active assignment");
		check(f.row(Source.SLAYER, "remaining").status() == EvidenceStatus.VERIFIED_ZERO, "task ended at observed zero");
		f.varps.put(VarPlayerID.SLAYER_COUNT, -1);
		f.observer.refresh(f.scope, Source.SLAYER);
		f.tick(1);
		check(f.ledger.state(Source.SLAYER) == State.STALE, "negative task count is unreadable");
	}

	private static void fullCollectionEvidence() {
		check(FullCollectionReader.complete(Set.of(1,2),Set.of(1),1,2,true).get("item:2").equals(false),"complete log certifies missing only after exact totals");
		check(FullCollectionReader.complete(Set.of(1,2),Set.of(1),2,2,true).isEmpty(),"partial transmit cannot certify missing");
		check(FullCollectionReader.complete(Set.of(1,2),Set.of(3),1,2,true).isEmpty(),"foreign item rejected");
		check(FullCollectionReader.complete(Set.of(1,2),Set.of(),0,2,false).isEmpty(),"no script witness cannot certify empty");
		check(FullCollectionReader.complete(Set.of(1,2),Set.of(1),1,3,true).isEmpty(),"catalogue mismatch");
	}
	private static void collectionCalibrationLifecycle() {
		Fixture f = new Fixture();
		f.enums.put(2102, enumValues(10, 20));
		f.enums.put(101, enumValues(11, 12));
		f.enums.put(201, enumValues(21, 21));
		f.enums.put(111, enumValues(100, 200, 200));
		f.enums.put(112, enumValues(200, 300));
		f.enums.put(211, enumValues(100, 300));
		f.enums.put(3721, (EnumComposition) Proxy.newProxyInstance(EnumComposition.class.getClassLoader(),
			new Class<?>[] {EnumComposition.class}, (proxy, method, args) -> {
				if ("getKeys".equals(method.getName())) return new int[] {100};
				if ("getIntValue".equals(method.getName()) && args[0].equals(100)) return 120;
				throw new AssertionError(method);
			}));
		f.structs.put(10, struct("Bosses", 101));
		f.structs.put(20, struct("Other", 201));
		f.structs.put(11, struct("Brutus", 111));
		f.structs.put(12, struct("Kraken", 112));
		f.structs.put(21, struct("Other rewards", 211));
		f.widgets.put(InterfaceID.Collection.SEARCH_TOGGLE, widget("Search", false, null, -1, 0));
		f.varps.put(VarPlayerID.COLLECTION_COUNT, 2);
		f.varps.put(VarPlayerID.COLLECTION_COUNT_MAX, 3);
		f.tick(4);
		check(f.logSearches == 0, "calibration is explicit");
		f.sync();
		check(f.logSearches == 1 && f.logRestores == 1 && f.ledger.state(Source.COLLECTION_LOG_SYNC) == State.INCOMPLETE,
			"one user request starts the account read and publishes progress");
		f.transmit(120, 9);
		f.transmit(200, 17);
		f.transmit(200, 17);
		f.tick(2);
		FixtureSnapshot snapshot = collectionSnapshot(f.ledger);
		var brutus = snapshot.cataloguedCollectionPages().get("cache-page:10:11:");
		var kraken = snapshot.cataloguedCollectionPages().get("cache-page:10:12:");
		var other = snapshot.cataloguedCollectionPages().get("cache-page:20:21:");
		check(snapshot.cataloguedCollectionPages().size() == 3 && brutus.title().equals("Brutus") && brutus.category().equals("Bosses")
			&& brutus.items().keySet().equals(Set.of(120, 200)), "one search preserves all named pages and normalizes exact replacement IDs");
		check(kraken.items().get(200).value() && !kraken.items().get(300).value() && other.items().get(120).value()
			&& other.category().equals("Other"), "shared IDs project to every cache membership and exact coverage supports negatives");
		check(snapshot.collectionQuantity(200).value() == 17 && snapshot.collectionSync().value().equals("Verified"),
			"verified account receipt and native script quantity");
		try {
			AccountHistory image = AccountHistory.decode(AccountHistory.capture(f.ledger).encode(), f.scope.account());
			AccountObservationLedger restored = new AccountObservationLedger(AccountScope.of(f.scope.account(), 2), 20);
			AccountObservationLedger foreign = new AccountObservationLedger(AccountScope.of(LiveObservation.accountKey(21), 2), 21);
			check(image.restore(restored, 20) && !image.restore(foreign, 21), "sync history restores only to its owner");
			FixtureSnapshot saved = collectionSnapshot(restored);
			check(saved.cataloguedCollectionPages().get("cache-page:10:11:").items().get(120).status() == EvidenceStatus.STALE
				&& saved.collectionQuantity(200).status() == EvidenceStatus.STALE
				&& !saved.collectionSync().hasValue(), "restart restores scoped evidence as saved, never as a running attempt");
		} catch (java.io.IOException ex) { throw new AssertionError(ex); }

		f.sync();
		f.transmit(120, 9);
		f.tick(13);
		check(!"Verified".equals(collectionSnapshot(f.ledger).collectionSync().value())
			&& collectionSnapshot(f.ledger).collectionPageCounts().get("full:obtained").value() == 2,
			"partial transmit times out without overwriting a verified sample");
		f.varps.put(VarPlayerID.COLLECTION_COUNT, 3);
		f.observer.varChanged(f.scope, VarPlayerID.COLLECTION_COUNT, -1);
		f.tick(1);
		check(collectionSnapshot(f.ledger).collectionItemStatus(300).status() == EvidenceStatus.STALE,
			"changed native totals stale prior missing items without relying on chat notifications");
		f.sync();
		f.widgets.remove(InterfaceID.Collection.SEARCH_TOGGLE);
		f.tick(1);
		check(f.ledger.state(Source.COLLECTION_LOG_SYNC) == State.INCOMPLETE, "closing the log cancels a read");
		f.widgets.put(InterfaceID.Collection.SEARCH_TOGGLE, widget("Search", false, null, -1, 0));
		f.sync();
		f.hash = 21;
		f.transmit(300, 1);
		f.tick(2);
		check(collectionSnapshot(f.ledger).collectionItemStatus(300).status() == EvidenceStatus.STALE,
			"foreign-account callbacks cannot complete an in-flight sync");
	}

	private static FixtureSnapshot collectionSnapshot(AccountObservationLedger ledger) {
		FixtureSnapshot.Builder builder = FixtureSnapshot.builder(ledger.scope());
		LogProjection.project(ledger, builder, Map.of(), Map.of());
		return builder.build();
	}

	private static EnumComposition enumValues(int... values) {
		return (EnumComposition) Proxy.newProxyInstance(EnumComposition.class.getClassLoader(), new Class<?>[] {EnumComposition.class},
			(proxy, method, args) -> {
				if ("getIntVals".equals(method.getName())) return values.clone();
				throw new AssertionError(method);
			});
	}

	private static StructComposition struct(String name, int childEnum) {
		return (StructComposition) Proxy.newProxyInstance(StructComposition.class.getClassLoader(), new Class<?>[] {StructComposition.class},
			(proxy, method, args) -> {
				if ("getStringValue".equals(method.getName())) return name;
				if ("getIntValue".equals(method.getName())) return childEnum;
				throw new AssertionError(method);
			});
	}

	private static void combatAchievementEvidence() {
		check(CombatAchievementReader.completion(0,1,1,true)==Boolean.TRUE,"agreed CA bit");
		check(CombatAchievementReader.completion(1,1,1,true)==Boolean.FALSE,"agreed unset CA bit");
		check(CombatAchievementReader.completion(0,1,0,true)==null,"disagreement unknown");
		check(CombatAchievementReader.completion(0,0,0,false)==null,"all-zero readiness unknown");
		check(CombatAchievementReader.completion(671,Integer.MIN_VALUE,Integer.MIN_VALUE,true)==Boolean.TRUE,"last pinned CA word");
		Fixture f=new Fixture(); Instant now=Instant.EPOCH.plusSeconds(30);
		f.ledger.apply(new AccountObservation(f.scope,20,Source.COMBAT_ACHIEVEMENTS,State.INCOMPLETE,1,now,
			Map.of("task:12:name",Evidence.verified("Example task",now,"Game cache"),
			"task:12:boss",Evidence.verified("Vorkath",now,"Game cache"),
			"task:12:tier",Evidence.count(3,now,"Game cache"),
			"task:12:done",Evidence.verified(true,now,"Game varps")),Set.of()));
		var b=com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		check(CombatAchievementProjection.project(f.ledger,b),"CA shared scope projection");
		var t=b.build().combatAchievements().get(12);
		check(t!=null&&t.boss().equals("Vorkath")&&t.tier()==3&&Boolean.TRUE.equals(t.completed().value()),"CA task identity and status");
		var next=AccountScope.of(f.scope.account(),2);
		check(!CombatAchievementProjection.project(f.ledger,com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(next)),"CA foreign epoch refused");
		AccountHistory saved=AccountHistory.capture(f.ledger);
		AccountObservationLedger restored=new AccountObservationLedger(next,20);
		check(saved.restore(restored,20),"CA history restore");
		b=com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(next);
		CombatAchievementProjection.project(restored,b);
		check(b.build().combatAchievements().get(12).completed().status()==EvidenceStatus.STALE,"CA history remains saved");
	}
	private static void logPagesAndChat() {
		Fixture f = new Fixture();
		f.tick(5);
		f.collection("Zulrah", "Obtained: 1/2", "Kill count: 1,513", new Widget[] {item(123, 0)});
		f.observer.widgetLoaded(f.scope, InterfaceID.COLLECTION);
		f.tick(3);
		check(f.ledger.rows(Source.COLLECTION_LOG).isEmpty(), "partially drawn page cannot mark items obtained");
		f.collection("Zulrah", "Obtained: 1/2", "Kill count: 1,513", new Widget[] {item(123, 0), item(456, 128)});
		f.varbits.put(VarbitID.COLLECTION_POH_HOST_BOOK_OPEN, 1);
		f.observer.scriptFinished(f.scope, ScriptID.COLLECTION_DRAW_LIST);
		f.tick(4);
		check(f.ledger.rows(Source.COLLECTION_LOG).isEmpty(), "foreign POH log is rejected");
		f.varbits.put(VarbitID.COLLECTION_POH_HOST_BOOK_OPEN, 0);
		f.observer.scriptFinished(f.scope, ScriptID.COLLECTION_DRAW_LIST);
		f.tick(1);
		check(f.ledger.rows(Source.COLLECTION_LOG).isEmpty(), "first complete-looking draw needs a confirming read");
		f.tick(2);
		check(f.ledger.state(Source.COLLECTION_LOG) == State.INCOMPLETE &&
			Boolean.TRUE.equals(f.value(Source.COLLECTION_LOG, "item:123")) && f.row(Source.COLLECTION_LOG, "item:456") == null,
			"personal page records positive items without implied negatives or whole-log coverage");
		check(f.value(Source.OFFICIAL_KC, "kill:zulrah").equals(1513L), "exact personal Collection Log KC");
		f.collection("Brutus", "Obtained: 1/1", "Personal best: <col=ff0000>0:01.80</col>", new Widget[] {item(123, 0)});
		f.observer.scriptFinished(f.scope, ScriptID.COLLECTION_DRAW_LIST);
		f.tick(3);
		check(Long.valueOf(1800).equals(collectionSnapshot(f.ledger).nativeCounts().get("page:brutus:pb-ms").value()),
			"native Collection Log best is parsed through the authenticated page reader");

		f.widgets.clear();
		f.killLog("Boss Kill Log", new String[] {"Zulrah", "Vorkath", "Unspecified", ""}, new String[] {"1,514", "0", "Lots!", ""});
		f.observer.widgetLoaded(f.scope, InterfaceID.KILL_LOG);
		f.tick(6);
		check(f.value(Source.OFFICIAL_KC, "boss:zulrah").equals(1514L), "opened Kill Log provides an absolute count");
		check(f.row(Source.OFFICIAL_KC, "boss:vorkath").status() == EvidenceStatus.VERIFIED_ZERO, "printed zero is exact evidence");
		check(f.row(Source.OFFICIAL_KC, "boss:unspecified") == null, "Lots! remains unknown");
		f.killLog("Slayer Kill Log", new String[] {"Zulrah"}, new String[] {"7"});
		f.observer.widgetLoaded(f.scope, InterfaceID.KILL_LOG);
		f.tick(5);
		check(f.value(Source.OFFICIAL_KC, "slayer:zulrah").equals(7L) &&
			f.value(Source.OFFICIAL_KC, "boss:zulrah").equals(1514L), "boss and slayer namespaces cannot overwrite one another");
		f.killLog("Boss Kill Log", new String[] {"Zulrah", "Zulrah"}, new String[] {"2", "3"});
		check(NativeLogReaders.killLog(f.client) == null, "duplicate widget identity rejects the page");

		check(f.chat(ChatMessageType.PUBLICCHAT, "Player", "Your Zulrah kill count is: 5.").isEmpty(), "player chat spoof ignored");
		check(f.chat(ChatMessageType.GAMEMESSAGE, "", "Your Zulrah kill count is: 1,5.").isEmpty(), "malformed numeric count ignored");
		check(f.chat(ChatMessageType.GAMEMESSAGE, "NPC", "Your Zulrah kill count is: 5.").isEmpty(), "labelled message ignored");
		check(f.chat(ChatMessageType.GAMEMESSAGE, "", "Your Barrows kill count is: 5.").isEmpty(), "Barrows kill count cannot become chest count");
		check(f.chat(ChatMessageType.SPAM, "", "<col=fff>Your Barrows chest count is: 5.</col>").size() == 1 &&
			f.value(Source.OFFICIAL_KC, "chest:barrows").equals(5L), "official chest count is separate");
		f.chat(ChatMessageType.GAMEMESSAGE, "", "Your Barrows chest count is: 6.");
		check(f.value(Source.OFFICIAL_KC, "chest:barrows").equals(6L), "repeated official messages replace the absolute count");
		String unlock = "New item added to your collection log: Tanzanite fang";
		check(f.chat(ChatMessageType.GAMEMESSAGE, "", unlock).isEmpty(), "collection notice requires the native setting");
		f.varbits.put(VarbitID.OPTION_COLLECTION_NEW_ITEM, 1);
		check(f.chat(ChatMessageType.GAMEMESSAGE, "", unlock).size() == 2 &&
			"Tanzanite fang".equals(f.value(Source.COLLECTION_LOG, "name:tanzanite fang")), "chat unlock preserves a name without guessing an item ID");
	}

	private static void petPageHistory() {
		Fixture f = new Fixture();
		f.tick(6);
		f.collection("All Pets", "Obtained: 1/2", "", new Widget[] {item(24847, 0), item(20659, 128)});
		f.observer.widgetLoaded(f.scope, InterfaceID.COLLECTION);
		f.tick(3);
		var current = FixtureSnapshot.builder(f.scope);
		LogProjection.project(f.ledger, current, Map.of(), Map.of());
		var slots = current.build().collectionPages().get("all pets");
		check(slots != null && slots.get(24847).value() && !slots.get(20659).value(),
			"personal All Pets draw publishes explicit unlocked variant and locked slot");
		var history = AccountHistory.capture(f.ledger);
		try {
			var encoded = AccountHistory.decode(history.encode(), f.scope.account());
			var reopened = AccountScope.of(f.scope.account(), 2);
			var reader = new AccountPublication(reopened, 20, 2, Map.of(), Map.of());
			check(reader.restore(encoded, reopened, 2), "same account pet history can be restored");
			var saved = FixtureSnapshot.builder(reopened);
			reader.project(saved, 2);
			var restored = saved.build().collectionPages().get("all pets");
			check(restored.get(24847).status() == EvidenceStatus.STALE && restored.get(24847).value()
				&& restored.get(20659).status() == EvidenceStatus.STALE && !restored.get(20659).value()
				&& restored.get(20659).observedAt().equals(slots.get(20659).observedAt()),
				"pet slots retain values and original observation time as historical evidence");
			var other = AccountScope.of(LiveObservation.accountKey(21), 2);
			check(!new AccountPublication(other, 21, 2, Map.of(), Map.of()).restore(encoded, other, 2),
				"different account refuses pet history");
		} catch (java.io.IOException failure) {
			throw new AssertionError(failure);
		}
	}

	private static void registryDrivenKillIdentities() {
		Registry registry = new Registry(List.of(), List.of(
			new EncounterDef("grotesque-guardians", "Grotesque Guardians", "Regular", null, "grotesque-guardians"),
			new EncounterDef("royal-titans", "Royal Titans", "Regular", null, "royal-titans"),
			new EncounterDef("dagannoth-kings", "Dagannoth Kings", "Regular", null,
				List.of("dagannoth-rex", "dagannoth-prime", "dagannoth-supreme")),
			new EncounterDef("barrows", "Barrows", "Regular", null, "barrows"),
			new EncounterDef("chambers-of-xeric", "Chambers of Xeric", "Raid", null, "chambers-of-xeric"),
			new EncounterDef("fictional", "Fictional", "Regular", null, "fictional")));
		Map<String, String> mapped = NativeAccountIntelligence.reviewedKills(registry);
		check("grotesque-guardians".equals(mapped.get("kill:grotesque guardians")), "registry maps boss beyond the original seven");
		check("royal-titans".equals(mapped.get("boss:the royal titans")) &&
			"royal-titans".equals(mapped.get("kill:royal titans")), "native leading article alias");
		check("dagannoth-rex".equals(mapped.get("kill:dagannoth rex")) &&
			"dagannoth-prime".equals(mapped.get("boss:dagannoth prime")) &&
			"dagannoth-supreme".equals(mapped.get("boss:dagannoth supreme")) &&
			!mapped.containsKey("boss:dagannoth kings"), "separate variant keys, never a group count");
		check(!mapped.containsKey("boss:barrows") && !mapped.containsKey("boss:barrows chests") &&
			!mapped.containsKey("boss:chambers of xeric"), "chest and raid units are not literal kills");
		check(!mapped.containsKey("kill:fictional"), "unknown identities remain unprojected");
		Registry ambiguous = new Registry(List.of(), List.of(
			new EncounterDef("vorkath", "Vorkath", "Regular", null, "vorkath"),
			new EncounterDef("other", "Vorkath", "Regular", null, "other")));
		check(!NativeAccountIntelligence.reviewedKills(ambiguous).containsKey("kill:vorkath"), "ambiguous registry matches fail closed");
	}

	private static void hiscoreCalibrationProjection() {
		Fixture f = new Fixture();
		f.tick(5);
		Map<String, String> reviewed = Map.of("boss:vorkath", "vorkath", "kill:vorkath", "vorkath",
			"boss:zulrah", "zulrah", "boss:brutus", "brutus", "boss:kraken", "kraken", "kill:brutus", "brutus");
		Instant at = Instant.EPOCH.plusSeconds(20);
		f.ledger.apply(new AccountObservation(f.scope, 20, Source.HISCORE_KC, State.INCOMPLETE, 1, at,
			Map.of("boss:vorkath", Evidence.quantity(250L, at, "Official Hiscores"),
				"boss:zulrah", Evidence.quantity(13L, at, "Official Hiscores"),
				"boss:brutus", Evidence.quantity(450L, at, "Official Hiscores"),
				"boss:kraken", Evidence.quantity(175L, at, "Official Hiscores")), Set.of()));
		var builder = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		LogProjection.project(f.ledger, builder, reviewed, Map.of());
		var s = builder.build();
		check(s.officialKc("vorkath").hasValue() && s.officialKc("vorkath").value() == 250 &&
			!s.officialKc("scurrius").hasValue(), "ranked calibration fills known counts only");
		check(s.officialKc("brutus").value() == 450 && s.officialKc("kraken").value() == 175,
			"ranked calibration can populate Brutus and Kraken without opening either page");
		f.chat(ChatMessageType.GAMEMESSAGE, "", "Your Brutus kill count is: 451.");
		f.chat(ChatMessageType.GAMEMESSAGE, "", "Your Vorkath kill count is: 251.");
		builder = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		LogProjection.project(f.ledger, builder, reviewed, Map.of());
		s = builder.build();
		check(s.officialKc("vorkath").value() == 251 && s.officialKc("brutus").value() == 451,
			"native absolute count overrides delayed calibration without adding lifetime totals");
	}

	private static void logProjection() {
		Fixture f = new Fixture();
		f.tick(5);
		f.collection("Zulrah", "Obtained: 1/2", "Kill count: 1,513", new Widget[] {item(123, 0), item(456, 128)});
		f.observer.widgetLoaded(f.scope, InterfaceID.COLLECTION);
		f.tick(6);
		f.widgets.clear();
		f.killLog("Boss Kill Log", new String[] {"Zulrah", "Vorkath"}, new String[] {"1,514", "0"});
		f.observer.widgetLoaded(f.scope, InterfaceID.KILL_LOG);
		f.tick(6);
		f.chat(ChatMessageType.GAMEMESSAGE, "", "Your Barrows chest count is: 6.");
		f.varbits.put(VarbitID.OPTION_COLLECTION_NEW_ITEM, 1);
		f.chat(ChatMessageType.GAMEMESSAGE, "", "New item added to your collection log: Tanzanite fang");
		Map<String, String> reviewed = Map.of("boss:zulrah", "zulrah", "kill:zulrah", "zulrah",
			"boss:vorkath", "vorkath", "chest:barrows", "barrows");
		Map<Integer, String> pets = Map.of(123, "test-pet", 456, "unseen-pet");
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.Builder b =
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		check(LogProjection.project(f.ledger, b, reviewed, pets), "same scope log projection");
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot s = b.build();
		check(s.officialKc("zulrah").value() == 1514, "latest absolute mapped count, never summed");
		check(s.officialKc("vorkath").status() == EvidenceStatus.VERIFIED_ZERO, "verified zero preserved");
		check(s.nativeCounts().get("chest:barrows").value() == 6L && !s.officialKc("barrows").hasValue(),
			"chests retained without relabeling as kills");
		check(s.obtainedCollectionItem(123).value() && !s.obtainedCollectionItem(456).hasValue(), "positive item only");
		check(s.ownership("test-pet").value().name().equals("OBTAINED") && !s.ownership("unseen-pet").hasValue(),
			"explicit pet identity only; unseen is unknown");
		check(s.collectionUnlockNames().get("name:tanzanite fang").value().equals("Tanzanite fang"),
			"name evidence stays separate from item IDs");
		check(s.collectionPageCounts().get("page:zulrah:obtained").value() == 1, "page total retained");
		check(s.capture("collection").value().name().equals("PARTIAL") && s.capture("kills").value().name().equals("PARTIAL"),
			"page evidence does not claim whole-log coverage");
		check(!LogProjection.project(f.ledger,
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(AccountScope.of(f.scope.account(), 2)),
			reviewed, pets), "foreign epoch rejected");
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.Builder unknown =
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		LogProjection.project(f.ledger, unknown, Map.of(), Map.of());
		check(!unknown.build().officialKc("zulrah").hasValue(), "unmapped identity not inferred");
		f.apply(f.observer.suspend(f.scope, Instant.EPOCH.plusSeconds(100)));
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.Builder stale =
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		LogProjection.project(f.ledger, stale, reviewed, pets);
		check(stale.build().officialKc("zulrah").status() == EvidenceStatus.STALE, "historical counts remain stale");
		Evidence<Long> olderA = Evidence.quantity(10, Instant.EPOCH, "source A");
		Evidence<Long> olderB = Evidence.quantity(11, Instant.EPOCH, "source B");
		Evidence<Long> newest = Evidence.quantity(12, Instant.EPOCH.plusSeconds(1), "source C");
		check(LogProjection.newestCount(List.of(olderA, olderB, newest)).value() == 12L
			&& LogProjection.newestCount(List.of(newest, olderB, olderA)).value() == 12L,
			"older contradictions cannot override newer evidence in either order");
		check(!LogProjection.newestCount(List.of(olderA, olderB)).hasValue(),
			"same-time conflicting latest counts remain unknown");
	}

	private static void publicationBridge() {
		Fixture f = new Fixture();
		f.varbits.put(VarbitID.IRONMAN, 4);
		f.tick(3);
		AccountPublication bridge = new AccountPublication(f.scope, 20, 7, Map.of(), Map.of());
		check(bridge.offer(f.events), "authenticated batch offered");
		check(!bridge.project(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope), 8),
			"wrong binding generation rejected");
		AccountScope next = AccountScope.of(f.scope.account(), 2);
		check(!bridge.project(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(next), 7),
			"same account relog rejected");
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.Builder b =
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		check(bridge.project(b, 7) && b.build().accountType().value().name().equals("GROUP"),
			"same scope and generation project the queued mode");
		check(bridge.offer(f.events), "duplicate delivery accepted into transport");
		b = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		check(bridge.project(b, 7) && b.build().accountType().value().name().equals("GROUP"),
			"ledger refuses replay without erasing accepted evidence");
		AccountPublication replacement = new AccountPublication(next, 20, 8, Map.of(), Map.of());
		check(!replacement.offer(f.events), "old login batch rejected by new bridge");
		b = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(next);
		check(replacement.project(b, 8) && !b.build().accountType().hasValue(), "new login begins unknown");
		bridge.retire();
		check(!bridge.offer(f.events) && !bridge.project(
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope), 7),
			"retired bridge cannot publish or accept data");
		AccountPublication bounded = new AccountPublication(f.scope, 20, 7, Map.of(), Map.of());
		check(bounded.offer(java.util.Collections.nCopies(AccountPublication.MAX_PENDING, f.events.get(0))),
			"queue accepts its exact bounded capacity");
		check(!bounded.offer(List.of(f.events.get(0))) && bounded.retired(), "overflow retires bridge rather than dropping silently");
		check(!bounded.project(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope), 7),
			"overflow cannot project partial evidence");
		java.util.concurrent.atomic.AtomicBoolean refused = new java.util.concurrent.atomic.AtomicBoolean();
		Thread foreign = new Thread(() -> {
			try { replacement.project(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(next), 8); }
			catch (IllegalStateException expected) { refused.set(true); }
		});
		foreign.start();
		try { foreign.join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
		check(refused.get(), "foreign consumer thread cannot project");
	}

	private static void publicationOverflowRegression() {
		Fixture f = new Fixture();
		f.varbits.put(VarbitID.IRONMAN, 4);
		f.tick(3);
		AccountObservation accepted = f.events.stream().filter(e -> e.source() == Source.ACCOUNT_TYPE).findFirst().orElseThrow();
		AccountScope next = AccountScope.of(f.scope.account(), 2);
		AccountObservation foreign = new AccountObservation(next, 20, Source.ACCOUNT_TYPE, State.VERIFIED, 1,
			Instant.EPOCH, Map.of("type", Evidence.verified(RuneLiteAccountObserver.AccountType.IRONMAN,
			Instant.EPOCH, "foreign test")), Set.of());
		List<String> failures = new ArrayList<>();
		AccountPublication first = new AccountPublication(f.scope, 20, 7, Map.of(), Map.of());
		check(first.offer(List.of(accepted)), "seed valid observation");
		boolean refusedOversize = !first.offer(java.util.Collections.nCopies(AccountPublication.MAX_PENDING + 1, foreign));
		if (!refusedOversize || first.retired()) failures.add("oversized foreign batch retired valid bridge");
		var b = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		if (!first.project(b, 7) || !b.build().accountType().hasValue()) failures.add("foreign oversized batch erased accepted observation");

		AccountPublication full = new AccountPublication(f.scope, 20, 7, Map.of(), Map.of());
		check(full.offer(java.util.Collections.nCopies(AccountPublication.MAX_PENDING, accepted)), "fill bounded queue");
		if (full.offer(List.of(foreign)) || full.retired()) failures.add("foreign batch at capacity retired valid bridge");
		if (full.offer(List.of(accepted)) || !full.retired()) failures.add("authenticated overflow failed to close producer");
		if (full.project(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope), 7))
			failures.add("overflow published partial live truth");
		java.util.Optional<AccountHistory> saved = full.sealForHistory();
		if (saved.isEmpty()) failures.add("overflow discarded accepted terminal history");
		else {
			AccountPublication replacement = new AccountPublication(next, 20, 8, Map.of(), Map.of());
			b = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(next);
			if (!replacement.restore(saved.get(), next, 8) || !replacement.project(b, 8)
					|| b.build().accountType().status() != EvidenceStatus.STALE
					|| !b.build().accountType().value().name().equals("GROUP"))
				failures.add("terminal history did not restore accepted evidence as stale");
		}
		if (full.sealForHistory().isPresent()) failures.add("terminal history captured twice");
		check(failures.isEmpty(), "publication overflow regression: " + String.join("; ", failures));
	}

	private static void historyRoundTrip() {
		Fixture f = new Fixture();
		f.varbits.put(VarbitID.IRONMAN, 4);
		f.varps.put(VarPlayerID.QP, 173);
		f.questResults.put(Quest.DADDYS_HOME.getId(), 2);
		f.tick(180);
		AccountHistory history = AccountHistory.capture(f.ledger);
		java.nio.file.Path dir = null;
		try {
			dir = java.nio.file.Files.createTempDirectory("raccoon-intelligence-test");
			check(AccountHistory.read(dir, f.scope.account()).isEmpty(), "first login has no history");
			check(history.write(dir) && !history.write(dir), "atomic history write skips identical bytes");
			byte[] bytes = java.nio.file.Files.readAllBytes(AccountHistory.file(dir, f.scope.account()));
			check(java.util.Arrays.equals(bytes, history.encode()), "deterministic history bytes");
			AccountHistory loaded = AccountHistory.read(dir, f.scope.account()).orElseThrow();
			AccountScope next = AccountScope.of(f.scope.account(), 2);
			AccountPublication bridge = new AccountPublication(next, 20, 8, Map.of(), Map.of());
			check(!bridge.restore(loaded, f.scope, 7), "late restore from old login refused");
			check(bridge.restore(loaded, next, 8), "same account history restored");
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.Builder b =
				com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(next);
			bridge.project(b, 8);
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot s = b.build();
			check(s.accountType().status() == EvidenceStatus.STALE && s.accountType().value().name().equals("GROUP"),
				"account mode history stays stale");
			check(s.questPoints().status() == EvidenceStatus.STALE && s.questPoints().value() == 173,
				"quest counter restored as dated history");
			check(s.quest("Daddy's Home").status() == EvidenceStatus.STALE && s.quest("Daddy's Home").value() == QuestState.COMPLETE,
				"quest enum survives persistence");
			AccountPublication live = new AccountPublication(f.scope, 20, 7, Map.of(), Map.of());
			check(live.offer(f.events.subList(0, 1)), "live mode queued before late history");
			b = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
			live.project(b, 7);
			check(live.restore(loaded, f.scope, 7), "late same-login restore accepted");
			b = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
			live.project(b, 7);
			check(b.build().accountType().status() == EvidenceStatus.VERIFIED, "late history cannot overwrite live mode");
			String foreignKey = LiveObservation.accountKey(21);
			AccountScope foreign = AccountScope.of(foreignKey, 1);
			AccountPublication other = new AccountPublication(foreign, 21, 1, Map.of(), Map.of());
			check(!other.restore(loaded, foreign, 1), "different account history refused");
			java.nio.file.Files.write(AccountHistory.file(dir, foreignKey), bytes);
			boolean refused = false;
			try { AccountHistory.read(dir, foreignKey); } catch (java.io.IOException expected) { refused = true; }
			check(refused, "copied foreign file header rejected");
			refused = false;
			try { AccountHistory.decode(java.util.Arrays.copyOf(bytes, bytes.length - 1), f.scope.account()); }
			catch (java.io.IOException expected) { refused = true; }
			check(refused, "truncated history rejected");
			byte[] corrupt = java.util.Arrays.copyOf(bytes, bytes.length + 1);
			java.nio.file.Files.write(AccountHistory.file(dir, f.scope.account()), corrupt);
			refused = false;
			try { history.write(dir); } catch (java.io.IOException expected) { refused = true; }
			check(refused && java.util.Arrays.equals(corrupt, java.nio.file.Files.readAllBytes(AccountHistory.file(dir, f.scope.account()))),
				"damaged history not silently overwritten");
		} catch (java.io.IOException e) { throw new AssertionError(e); }
		finally {
			if (dir != null) {
				try (java.util.stream.Stream<java.nio.file.Path> paths = java.nio.file.Files.list(dir)) {
					for (java.nio.file.Path path : (Iterable<java.nio.file.Path>) paths::iterator) java.nio.file.Files.deleteIfExists(path);
				} catch (java.io.IOException e) { throw new AssertionError(e); }
				try { java.nio.file.Files.deleteIfExists(dir); } catch (java.io.IOException e) { throw new AssertionError(e); }
			}
		}
	}

	private static void onEdt(Runnable action) {
		try { javax.swing.SwingUtilities.invokeAndWait(action); }
		catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
		catch (java.lang.reflect.InvocationTargetException e) { throw new AssertionError(e.getCause()); }
	}

	private static void historyWorker() {
		Fixture f = new Fixture();
		f.varbits.put(VarbitID.IRONMAN, 4);
		f.varps.put(VarPlayerID.QP, 173);
		f.tick(180);
		java.nio.file.Path dir;
		try { dir = java.nio.file.Files.createTempDirectory("raccoon-intelligence-worker"); }
		catch (java.io.IOException e) { throw new AssertionError(e); }
		com.feralenterprises.raccoon.playtest.r02.host.AccountStore store =
			new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (event, detail) -> { });
		try {
			AccountHistory.capture(f.ledger).write(dir);
			List<String> receipts = new ArrayList<>();
			AccountScope next = AccountScope.of(f.scope.account(), 2);
			AccountPublication[] bridge = new AccountPublication[1];
			AccountHistoryWorker[] worker = new AccountHistoryWorker[1];
			// A new login sees only a fresh mode observation before history load.
			onEdt(() -> {
				bridge[0] = new AccountPublication(next, 20, 8, Map.of(), Map.of());
				AccountObservation delta = new AccountObservation(next, 20, Source.ACCOUNT_TYPE, State.VERIFIED, 1,
					Instant.EPOCH.plusSeconds(500), Map.of("type", Evidence.verified(RuneLiteAccountObserver.AccountType.IRONMAN,
						Instant.EPOCH.plusSeconds(500), "Game account-type varbit")), Set.of());
				bridge[0].offer(List.of(delta));
				bridge[0].project(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(next), 8);
				worker[0] = new AccountHistoryWorker(store, bridge[0], next, 8, receipts::add);
				check(worker[0].checkpoint(Instant.EPOCH, false) == AccountHistoryWorker.Result.QUEUED,
					"history checkpoint accepted on existing worker");
				check(worker[0].checkpoint(Instant.EPOCH, true) == AccountHistoryWorker.Result.BUSY,
					"one pending write per login");
			});
			store.flush();
			onEdt(() -> {
				check(receipts.contains("history saved"), "worker write receipt delivered on EDT");
				check(worker[0].checkpoint(Instant.EPOCH.plusSeconds(1), false) == AccountHistoryWorker.Result.THROTTLED,
					"routine history writes throttled");
				check(worker[0].request(() -> receipts.add("restored")), "async history load accepted");
				check(!worker[0].request(() -> { }), "duplicate load refused");
			});
			store.flush();
			onEdt(() -> {
				check(receipts.contains("restored"), "history load callback delivered");
				com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.Builder b =
					com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(next);
				bridge[0].project(b, 8);
				com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot s = b.build();
				check(s.questPoints().status() == EvidenceStatus.STALE && s.questPoints().value() == 173,
					"write before load retains prior unseen rows");
				check(s.accountType().status() == EvidenceStatus.VERIFIED && s.accountType().value().name().equals("IRONMAN"),
					"live mode wins after late restore");
				check(worker[0].checkpoint(Instant.EPOCH.plusSeconds(2), true) == AccountHistoryWorker.Result.QUEUED,
					"explicit final checkpoint bypasses throttle");
				worker[0].retire();
				check(worker[0].checkpoint(Instant.EPOCH.plusSeconds(3), true) == AccountHistoryWorker.Result.RETIRED,
					"retired adapter refuses new writes");
			});
			store.flush();
			onEdt(() -> check(receipts.stream().filter("history unchanged"::equals).count() == 0,
				"retired adapter suppresses late receipt"));
			store.close();
			check(!store.submitIntelligenceWork(path -> { }), "closed store cannot accept intelligence work");
		} catch (java.io.IOException e) { throw new AssertionError(e); }
		finally {
			store.close();
			try (java.util.stream.Stream<java.nio.file.Path> paths = java.nio.file.Files.list(dir)) {
				for (java.nio.file.Path path : (Iterable<java.nio.file.Path>) paths::iterator)
					java.nio.file.Files.deleteIfExists(path);
			} catch (java.io.IOException e) { throw new AssertionError(e); }
			try { java.nio.file.Files.deleteIfExists(dir); } catch (java.io.IOException e) { throw new AssertionError(e); }
		}
	}

	private static void finalHistoryLifecycle() {
		Fixture f = new Fixture();
		f.varbits.put(VarbitID.IRONMAN, 4);
		f.tick(3);
		java.nio.file.Path dir;
		try { dir = java.nio.file.Files.createTempDirectory("raccoon-final-history"); }
		catch (java.io.IOException e) { throw new AssertionError(e); }
		List<String> receipts = java.util.Collections.synchronizedList(new ArrayList<>());
		com.feralenterprises.raccoon.playtest.r02.host.AccountStore store =
			new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (event, detail) -> receipts.add(detail));
		java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
		try {
			check(store.submitIntelligenceWork(path -> {
				try { release.await(10, java.util.concurrent.TimeUnit.SECONDS); }
				catch (InterruptedException e) { Thread.currentThread().interrupt(); }
			}), "disk worker held for deterministic final-write race");
			onEdt(() -> {
				AccountPublication bridge = new AccountPublication(f.scope, 20, 7, Map.of(), Map.of());
				bridge.offer(f.events);
				bridge.project(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope), 7);
				AccountHistoryWorker worker = new AccountHistoryWorker(store, bridge, f.scope, 7, receipts::add);
				check(worker.checkpoint(Instant.EPOCH, false) == AccountHistoryWorker.Result.QUEUED,
					"routine checkpoint queued behind held worker");
				AccountObservation latest = new AccountObservation(f.scope, 20, Source.ACCOUNT_TYPE, State.VERIFIED, 10000,
					Instant.EPOCH.plusSeconds(500), Map.of("type", Evidence.verified(RuneLiteAccountObserver.AccountType.IRONMAN,
						Instant.EPOCH.plusSeconds(500), "Game account-type varbit")), Set.of());
				check(bridge.offer(List.of(latest)), "latest unprojected observation accepted");
				check(worker.finish() == AccountHistoryWorker.Result.QUEUED, "final checkpoint queued despite routine in flight");
				check(bridge.retired() && !bridge.offer(List.of(latest)), "terminal capture seals producer queue");
				check(worker.finish() == AccountHistoryWorker.Result.RETIRED, "duplicate terminal request refused");
				check(!worker.request(() -> { }), "retired load refused");
			});
			release.countDown();
			store.flush();
			onEdt(() -> { });
			AccountHistory loaded = AccountHistory.read(dir, f.scope.account()).orElseThrow();
			AccountScope next = AccountScope.of(f.scope.account(), 2);
			AccountPublication replacement = new AccountPublication(next, 20, 8, Map.of(), Map.of());
			check(replacement.restore(loaded, next, 8), "final immutable history restored in new login");
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.Builder b =
				com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(next);
			replacement.project(b, 8);
			check(b.build().accountType().value().name().equals("IRONMAN"),
				"terminal save includes latest unprojected observation, not routine checkpoint");
			check(receipts.contains("final history saved or unchanged"), "terminal result recorded independently of retired UI");
			store.close();
			check(!store.submitFinalIntelligenceWork(path -> { }), "closed store rejects terminal submission");
		} catch (java.io.IOException e) { throw new AssertionError(e); }
		finally {
			release.countDown();
			store.close();
			try (java.util.stream.Stream<java.nio.file.Path> paths = java.nio.file.Files.list(dir)) {
				for (java.nio.file.Path path : (Iterable<java.nio.file.Path>) paths::iterator) java.nio.file.Files.deleteIfExists(path);
			} catch (java.io.IOException e) { throw new AssertionError(e); }
			try { java.nio.file.Files.deleteIfExists(dir); } catch (java.io.IOException e) { throw new AssertionError(e); }
		}
	}

	/**
	 * PAR-02.06–08 persistence integrity (self-audit): (1) equal-time contradictory rows must not silently become facts,
	 * in either merge order or after a later re-assertion of one side; (2) two store instances sharing the account
	 * directory must not lose each other's rows (stale read, then replace); (3) a failing routine write is retried a
	 * bounded number of times, never on every checkpoint; (4) final-write saturation is explicit. Existing API only.
	 */
	private static void persistenceIntegrityRegression() {
		List<String> failures = new ArrayList<>();
		java.nio.file.Path dir;
		try { dir = java.nio.file.Files.createTempDirectory("raccoon-persistence-integrity"); }
		catch (java.io.IOException e) { throw new AssertionError(e); }
		try {
			String account = LiveObservation.accountKey(20);
			String qp = RuneLiteAccountObserver.QUEST_POINTS;
			Object group = RuneLiteAccountObserver.AccountType.GROUP;
			// (1) Same account, same observation instant, different quest points (the mode row agrees).
			AccountHistory h1 = encodedHistory(account, new Object[] {Source.QUESTS, qp, 100L, 173}, new Object[] {Source.ACCOUNT_TYPE, "type", 100L, group});
			AccountHistory h2 = encodedHistory(account, new Object[] {Source.QUESTS, qp, 100L, 150}, new Object[] {Source.ACCOUNT_TYPE, "type", 100L, group});
			for (AccountHistory merged : List.of(h1.mergeNewer(h2), h2.mergeNewer(h1), h1.mergeNewer(h2).mergeNewer(h2), h1.mergeNewer(h2).mergeNewer(h1))) {
				Evidence<?> row = restoredRow(merged, Source.QUESTS, qp);
				if (row != null) failures.add("equal-time contradictory quest points became a fact (" + row.value() + ")");
			}
			Evidence<?> agreed = restoredRow(h1.mergeNewer(h2), Source.ACCOUNT_TYPE, "type");
			if (agreed == null || agreed.value() != group) failures.add("agreeing equal-time row was discarded with the conflict");
			AccountHistory later = encodedHistory(account, new Object[] {Source.QUESTS, qp, 101L, 175});
			Evidence<?> resolved = restoredRow(h1.mergeNewer(h2).mergeNewer(later), Source.QUESTS, qp);
			if (resolved == null || !Integer.valueOf(175).equals(resolved.value())) failures.add("later observation did not supersede the conflict");
			// The conflict survives the disk round trip, so a second writer cannot re-assert one side silently.
			h1.mergeNewer(h2).write(dir);
			AccountHistory reloaded = AccountHistory.read(dir, account).orElseThrow();
			Evidence<?> disk = restoredRow(reloaded.mergeNewer(h2), Source.QUESTS, qp);
			if (disk != null) failures.add("conflict lost on disk: re-asserted side became a fact (" + disk.value() + ")");
			java.nio.file.Files.deleteIfExists(AccountHistory.file(dir, account));

			// (2) Store instance X reads (empty), Y writes its rows, X merges onto its stale read and replaces the file.
			AccountHistory hx = encodedHistory(account, new Object[] {Source.QUESTS, qp, 100L, 173});
			AccountHistory hy = encodedHistory(account, new Object[] {Source.ACCOUNT_TYPE, "type", 200L, RuneLiteAccountObserver.AccountType.IRONMAN});
			java.util.Optional<AccountHistory> staleBase = AccountHistory.read(dir, account);
			hy.write(dir);
			staleBase.map(saved -> saved.mergeNewer(hx)).orElse(hx).write(dir);
			AccountHistory both = AccountHistory.read(dir, account).orElseThrow();
			if (restoredRow(both, Source.ACCOUNT_TYPE, "type") == null) failures.add("second store's rows lost by a stale-read replace");
			if (restoredRow(both, Source.QUESTS, qp) == null) failures.add("first store's rows lost");
			java.nio.file.Files.deleteIfExists(AccountHistory.file(dir, account));
			Fixture x = new Fixture();
			x.tick(3);
			// Two store instances writing concurrently for the same account keep the union.
			com.feralenterprises.raccoon.playtest.r02.host.AccountStore sx =
				new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (event, detail) -> { });
			com.feralenterprises.raccoon.playtest.r02.host.AccountStore sy =
				new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (event, detail) -> { });
			java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
			PersistenceFailures errors = new PersistenceFailures();
			int rejected = 0;
			for (int round = 0; round < 8; round++) {
				for (Object[] job : new Object[][] {{sx, hx}, {sy, hy}}) {
					AccountHistory h = (AccountHistory) job[1];
					// STABILITY-002: a rejected submission is accounted, never a silently skipped write.
					if (!((com.feralenterprises.raccoon.playtest.r02.host.AccountStore) job[0]).submitIntelligenceWork(path -> {
						try {
							if (!go.await(10, java.util.concurrent.TimeUnit.SECONDS)) errors.record(new java.util.concurrent.TimeoutException("start signal not given within 10 s"));
							AccountHistory.read(path, h.account()).map(saved -> saved.mergeNewer(h)).orElse(h).write(path);
						} catch (Exception failure) { errors.record(failure); }
					})) rejected++;
				}
			}
			if (rejected != 0) failures.add("concurrent store writes: " + rejected + " worker submissions rejected");
			go.countDown();
			sx.flush();
			sy.flush();
			sx.close();
			sy.close();
			AccountHistory union = AccountHistory.read(dir, account).orElseThrow();
			if (errors.count() != 0) failures.add("concurrent store writes failed " + errors.summary());
			if (restoredRow(union, Source.ACCOUNT_TYPE, "type") == null || restoredRow(union, Source.QUESTS, qp) == null)
				failures.add("concurrent store instances lost an update");
			java.nio.file.Files.deleteIfExists(AccountHistory.file(dir, x.scope.account()));

			// (3) A damaged sidecar makes routine writes fail: bounded retry, explicit disposition, file preserved.
			byte[] damaged = {1, 2, 3};
			java.nio.file.Files.write(AccountHistory.file(dir, x.scope.account()), damaged);
			com.feralenterprises.raccoon.playtest.r02.host.AccountStore store =
				new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (event, detail) -> { });
			List<String> receipts = new ArrayList<>();
			AccountHistoryWorker[] worker = new AccountHistoryWorker[1];
			AccountPublication[] bridge = new AccountPublication[1];
			onEdt(() -> {
				bridge[0] = new AccountPublication(x.scope, 20, 7, Map.of(), Map.of());
				bridge[0].offer(x.events);
				bridge[0].project(com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(x.scope), 7);
				worker[0] = new AccountHistoryWorker(store, bridge[0], x.scope, 7, receipts::add);
			});
			int queued = 0;
			for (int attempt = 0; attempt < 12; attempt++) {
				Instant at = Instant.EPOCH.plusSeconds(attempt);
				AccountHistoryWorker.Result[] r = new AccountHistoryWorker.Result[1];
				onEdt(() -> r[0] = worker[0].checkpoint(at, false));
				if (r[0] == AccountHistoryWorker.Result.QUEUED) queued++;
				store.flush();
				onEdt(() -> { });
			}
			if (queued > 1) failures.add("failed routine write retried " + queued + " times within one write interval");
			for (int window = 1; window <= 6; window++) {
				Instant at = Instant.EPOCH.plus(AccountHistoryWorker.WRITE_INTERVAL.multipliedBy(window)).plusSeconds(1);
				AccountHistoryWorker.Result[] r = new AccountHistoryWorker.Result[1];
				onEdt(() -> r[0] = worker[0].checkpoint(at, false));
				if (r[0] == AccountHistoryWorker.Result.QUEUED) queued++;
				store.flush();
				onEdt(() -> { });
			}
			if (queued > 3) failures.add("failing routine writes not bounded: " + queued + " attempts");
			if (receipts.stream().noneMatch(s -> s.startsWith("history disabled"))) failures.add("no explicit disposition after repeated write failure " + receipts);
			if (!java.util.Arrays.equals(damaged, java.nio.file.Files.readAllBytes(AccountHistory.file(dir, x.scope.account()))))
				failures.add("damaged sidecar was modified");
			store.close();
			java.nio.file.Files.deleteIfExists(AccountHistory.file(dir, x.scope.account()));

			// (4) Final-write saturation: four reserved slots, the fifth is refused explicitly (no wait, no retry loop).
			List<String> finals = java.util.Collections.synchronizedList(new ArrayList<>());
			com.feralenterprises.raccoon.playtest.r02.host.AccountStore busy =
				new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (event, detail) -> finals.add(detail));
			java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
			try {
				busy.submitIntelligenceWork(path -> {
					try { release.await(10, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
				});
				int accepted = 0;
				for (int i = 0; i < 4; i++) if (busy.submitFinalIntelligenceWork(path -> { })) accepted++;
				if (accepted != 4) failures.add("reserved final slots accepted " + accepted + " of 4");
				AccountHistoryWorker.Result[] r = new AccountHistoryWorker.Result[1];
				onEdt(() -> {
					AccountPublication b = new AccountPublication(x.scope, 20, 7, Map.of(), Map.of());
					b.offer(x.events);
					r[0] = new AccountHistoryWorker(busy, b, x.scope, 7, s -> { }).finish();
				});
				if (r[0] != AccountHistoryWorker.Result.BUSY) failures.add("saturated final write returned " + r[0]);
				if (!finals.contains("final history not saved")) failures.add("saturated final write had no explicit receipt");
			} finally { release.countDown(); busy.close(); }
		} catch (java.io.IOException e) { throw new AssertionError(e); }
		finally {
			try (java.util.stream.Stream<java.nio.file.Path> paths = java.nio.file.Files.list(dir)) {
				for (java.nio.file.Path path : (Iterable<java.nio.file.Path>) paths::iterator) java.nio.file.Files.deleteIfExists(path);
			} catch (java.io.IOException e) { throw new AssertionError(e); }
			try { java.nio.file.Files.deleteIfExists(dir); } catch (java.io.IOException e) { throw new AssertionError(e); }
		}
		check(failures.isEmpty(), "persistence integrity regression: " + String.join("; ", failures));
	}

	/**
	 * Checkpoint 6 freshness (self-audit): a game signal that the quest or diary state changed must invalidate the
	 * published rows on the next tick, before a consumer can act on the old VERIFIED eligibility, not only after the
	 * staged resurvey (12 quests per tick) reaches each row. Rows re-read later are VERIFIED again with the new value.
	 */
	private static void freshnessRegression() {
		List<String> failures = new ArrayList<>();
		Fixture f = new Fixture();
		f.varps.put(VarPlayerID.QP, 173);
		f.tick(400);
		long verified = f.ledger.rows(Source.QUESTS).values().stream().filter(r -> r.status() == EvidenceStatus.VERIFIED).count();
		if (verified < 20) failures.add("initial survey did not verify quest rows (" + verified + ")");
		f.varps.put(VarPlayerID.QP, 175);
		f.questResults.put(Quest.DADDYS_HOME.getId(), 2);
		f.observer.varChanged(f.scope, VarPlayerID.QP, -1);
		f.tick(1);
		long stillVerified = f.ledger.rows(Source.QUESTS).values().stream().filter(r -> r.status() == EvidenceStatus.VERIFIED).count();
		long stale = f.ledger.rows(Source.QUESTS).values().stream().filter(r -> r.status() == EvidenceStatus.STALE).count();
		if (stale == 0) failures.add("quest change left " + stillVerified + " unre-read rows VERIFIED after the next tick");
		f.tick(400);
		long staleAfter = f.ledger.rows(Source.QUESTS).values().stream().filter(r -> r.status() == EvidenceStatus.STALE).count();
		if (staleAfter != 0) failures.add(staleAfter + " quest rows still stale after the resurvey");
		Evidence<?> qp = f.row(Source.QUESTS, RuneLiteAccountObserver.QUEST_POINTS);
		if (qp == null || qp.status() != EvidenceStatus.VERIFIED || !Integer.valueOf(175).equals(qp.value())) failures.add("quest points not re-verified (" + qp + ")");
		check(failures.isEmpty(), "freshness regression: " + String.join("; ", failures));
	}

	/**
	 * Checkpoints 7/8: native client events -> NativeAccountIntelligence (real NativeAccountEvents, observer, bridge,
	 * history worker on a real AccountStore) -> the host's real LiveFrame -> the FixtureDispatcher snapshot every panel
	 * consumes. Covers first login, coalesced refresh, a same-account change reaching the snapshot, account switch
	 * isolation (B never shows A's values), a world hop (same host scope, producer replaced, history restored), and stop
	 * (every scope's final history written before the store closes). The test thread plays the client thread.
	 */
	private static void liveConnectionEndToEnd() {
		List<String> failures = new ArrayList<>();
		Fixture f = new Fixture();
		f.varbits.put(VarbitID.IRONMAN, 1);
		f.varps.put(VarPlayerID.QP, 173);
		f.questResults.put(Quest.DADDYS_HOME.getId(), 2);
		java.nio.file.Path dir;
		try { dir = java.nio.file.Files.createTempDirectory("raccoon-live-connection"); }
		catch (java.io.IOException e) { throw new AssertionError(e); }
		List<String> events = java.util.Collections.synchronizedList(new ArrayList<>());
		com.feralenterprises.raccoon.playtest.r02.host.AccountStore store =
			new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (e, d) -> events.add(e + " " + d));
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher d = new com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher(
			com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures.registry(), new com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock(Instant.EPOCH));
		com.feralenterprises.raccoon.playtest.r02.host.LiveFrame[] frame = new com.feralenterprises.raccoon.playtest.r02.host.LiveFrame[1];
		NativeAccountIntelligence[] ai = new NativeAccountIntelligence[1];
		int[] epoch = {50};
		java.util.concurrent.atomic.AtomicInteger refreshes = new java.util.concurrent.atomic.AtomicInteger();
		onEdt(() -> {
			frame[0] = new com.feralenterprises.raccoon.playtest.r02.host.LiveFrame(d, () -> ++epoch[0], (e, x) -> events.add(e + " " + x), store);
			ai[0] = new NativeAccountIntelligence(f.client, store, (e, x) -> events.add(e + " " + x), () -> { refreshes.incrementAndGet(); frame[0].refresh(); }, d.registry());
			frame[0].setIntelligence(ai[0]);
		});
		String a = LiveObservation.accountKey(20), b = LiveObservation.accountKey(21);
		Runnable clientTick = () -> { f.tick++; ai[0].onGameTick(new net.runelite.api.events.GameTick()); };
		// As in the game (600 ms ticks), the EDT runs between client ticks: binding and refresh happen there.
		java.util.function.IntConsumer ticks = n -> { for (int i = 0; i < n; i++) { clientTick.run(); onEdt(() -> { }); } };
		try {
			clientTick.run();
			onEdt(() -> frame[0].publish(LiveObservation.builder(a, Instant.EPOCH.plusSeconds(1)).build()));
			com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope scopeA = d.current().scope();
			if (!a.equals(scopeA.account())) failures.add("first reading did not open A's live scope");
			ticks.accept(400);
			onEdt(() -> { });
			var s = d.current();
			if (!s.scope().equals(scopeA)) failures.add("intelligence opened another scope");
			if (s.accountType().status() != EvidenceStatus.VERIFIED || !s.accountType().value().name().equals("IRONMAN"))
				failures.add("account mode did not reach the snapshot (" + s.accountType() + ")");
			if (s.questPoints().status() != EvidenceStatus.VERIFIED || s.questPoints().value() != 173)
				failures.add("quest points did not reach the snapshot (" + s.questPoints() + ")");
			if (s.quest("Daddy's Home").status() != EvidenceStatus.VERIFIED || s.quest("Daddy's Home").value() != QuestState.COMPLETE)
				failures.add("quest state did not reach the snapshot (" + s.quest("Daddy's Home") + ")");
			if (refreshes.get() == 0 || refreshes.get() > 400) failures.add("refreshes not coalesced per tick: " + refreshes.get());
			// An authenticated absolute boss count must reach the same central snapshot used by Chronicle.
			ai[0].onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", "Your Scurrius kill count is: 170.", "", f.tick));
			onEdt(() -> { });
			if (!d.current().officialKc("scurrius").hasValue() || d.current().officialKc("scurrius").value() != 170)
				failures.add("live Scurrius count not projected (" + d.current().officialKc("scurrius") + ")");
			ai[0].onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", "Your Scurrius kill count is: 171.", "", f.tick));
			onEdt(() -> { });
			ai[0].onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", "Your Scurrius kill count is: 171.", "", f.tick));
			onEdt(() -> { });
			if (!d.current().officialKc("scurrius").hasValue() || d.current().officialKc("scurrius").value() != 171)
				failures.add("repeated absolute count was lost or added");
			ai[0].onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", "Your Dagannoth Rex kill count is: 9.", "", f.tick));
			onEdt(() -> { });
			if (!d.current().officialKc("dagannoth-rex").hasValue() || d.current().officialKc("dagannoth-rex").value() != 9
					|| d.current().officialKc("dagannoth-prime").hasValue())
				failures.add("Dagannoth variant identity not preserved");

			// A manual fallback is persisted separately and never becomes verified game KC.
			onEdt(() -> {
				if (!ai[0].enterManualKc(scopeA, "vorkath", 250)) failures.add("manual fallback refused");
				if (ai[0].enterManualKc(scopeA, "unregistered", 5) || ai[0].enterManualKc(scopeA, "vorkath", -1))
					failures.add("invalid manual count accepted");
			});
			if (!d.current().manualKc("vorkath").hasValue() || d.current().manualKc("vorkath").value() != 250 ||
				d.current().officialKc("vorkath").hasValue()) failures.add("manual KC was not isolated from official KC");

			// A same-account change (a quest completed: QP varp) reaches the snapshot after the resurvey.
			f.varps.put(VarPlayerID.QP, 175);
			net.runelite.api.events.VarbitChanged qpChanged = new net.runelite.api.events.VarbitChanged();
			qpChanged.setVarpId(VarPlayerID.QP);
			ai[0].onVarbitChanged(qpChanged);
			ticks.accept(400);
			onEdt(() -> { });
			if (d.current().questPoints().value() == null || d.current().questPoints().value() != 175)
				failures.add("quest-point change did not reach the snapshot (" + d.current().questPoints() + ")");

			// A world hop keeps the host scope; the producer is replaced and its history restored, then re-verified.
			f.phase = GameState.HOPPING;
			net.runelite.api.events.GameStateChanged hop = new net.runelite.api.events.GameStateChanged();
			hop.setGameState(GameState.HOPPING);
			ai[0].onGameStateChanged(hop);
			onEdt(() -> { });
			f.phase = GameState.LOGGED_IN;
			ticks.accept(400);
			onEdt(() -> { });
			s = d.current();
			if (!s.scope().equals(scopeA)) failures.add("hop replaced the host scope");
			if (s.questPoints().status() != EvidenceStatus.VERIFIED || s.questPoints().value() != 175)
				failures.add("intelligence did not resume after hop (" + s.questPoints() + ")");

			// Another account on the same client: A ends (final history), B never shows A's values.
			f.hash = 21;
			ticks.accept(2);
			onEdt(() -> frame[0].publish(LiveObservation.builder(b, Instant.EPOCH.plusSeconds(9)).build()));
			s = d.current();
			if (!b.equals(s.scope().account())) failures.add("B did not get its own scope");
			if (s.manualKc("vorkath").hasValue()) failures.add("B inherited A manual count");
			onEdt(() -> { if (ai[0].enterManualKc(scopeA, "vorkath", 999)) failures.add("retired scope accepted manual entry"); });
			if (s.officialKc("scurrius").hasValue() || s.officialKc("dagannoth-rex").hasValue())
				failures.add("B inherited A boss counts");
			if (s.questPoints().status() == EvidenceStatus.VERIFIED || s.questPoints().status() == EvidenceStatus.STALE
					|| s.accountType().status() == EvidenceStatus.VERIFIED)
				failures.add("B's first snapshot showed A's intelligence (" + s.questPoints() + ", " + s.accountType() + ")");

			// Stop: the frame ends B, the intelligence closes, then the store; both accounts' final history is on disk.
			onEdt(() -> { frame[0].end(); ai[0].close(); });
			store.flush();
			store.close();
			long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
			while (System.nanoTime() < deadline && !(java.nio.file.Files.exists(AccountHistory.file(dir, a)) && java.nio.file.Files.exists(AccountHistory.file(dir, b))))
				Thread.sleep(10);
			AccountHistory savedA = AccountHistory.read(dir, a).orElse(null);
			Evidence<?> qpA = savedA == null ? null : restoredRowFor(savedA, Source.QUESTS, RuneLiteAccountObserver.QUEST_POINTS, 20);
			Evidence<?> manualA = savedA == null ? null : restoredRowFor(savedA, Source.MANUAL_KC, "vorkath", 20);
			if (manualA == null || !Integer.valueOf(250).equals(manualA.value())) failures.add("manual KC was not persisted");
			if (qpA == null || !Integer.valueOf(175).equals(qpA.value())) failures.add("A's final history missing its latest quest points (" + qpA + ")");
			if (!java.nio.file.Files.exists(AccountHistory.file(dir, b))) failures.add("B's final history not written before close");
			if (events.stream().noneMatch(e -> e.contains("scope ended; final history queued"))) failures.add("no terminal history receipt " + events);
		} catch (java.io.IOException | InterruptedException e) { throw new AssertionError(e); }
		finally {
			store.close();
			try (java.util.stream.Stream<java.nio.file.Path> paths = java.nio.file.Files.list(dir)) {
				for (java.nio.file.Path path : (Iterable<java.nio.file.Path>) paths::iterator) java.nio.file.Files.deleteIfExists(path);
			} catch (java.io.IOException e) { throw new AssertionError(e); }
			try { java.nio.file.Files.deleteIfExists(dir); } catch (java.io.IOException e) { throw new AssertionError(e); }
		}
		check(failures.isEmpty(), "live connection end-to-end: " + String.join("; ", failures));
	}

	/**
	 * Promotion blocker 1 (Solis review of 111332dc): a receipt sink that throws (disk full, closed log) must not escape
	 * the intelligence's terminal paths. end() and close() still fence the producer and queue final history, and the
	 * history reaches disk before the store closes.
	 */
	private static void intelligenceFailingReceipts() {
		List<String> failures = new ArrayList<>();
		Fixture f = new Fixture();
		f.varbits.put(VarbitID.IRONMAN, 1);
		java.nio.file.Path dir;
		try { dir = java.nio.file.Files.createTempDirectory("raccoon-failing-receipts"); }
		catch (java.io.IOException e) { throw new AssertionError(e); }
		com.feralenterprises.raccoon.playtest.r02.host.AccountStore store =
			new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (e, d) -> { });
		java.util.function.BiConsumer<String, String> throwing = (e, d) -> { throw new java.io.UncheckedIOException(new java.io.IOException("disk full")); };
		NativeAccountIntelligence[] ai = new NativeAccountIntelligence[1];
		AccountScope scope = AccountScope.of(LiveObservation.accountKey(20), 1);
		try {
			onEdt(() -> ai[0] = new NativeAccountIntelligence(f.client, store, throwing, () -> { }, com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures.registry()));
			f.tick++;
			ai[0].onGameTick(new net.runelite.api.events.GameTick());
			onEdt(() -> ai[0].begin(scope, 7));
			for (int i = 0; i < 6; i++) { f.tick++; ai[0].onGameTick(new net.runelite.api.events.GameTick()); onEdt(() -> { }); }
			onEdt(() -> {
				try { ai[0].end(scope); } catch (RuntimeException e) { failures.add("end threw " + e.getClass().getSimpleName()); }
				try { ai[0].close(); } catch (RuntimeException e) { failures.add("close threw " + e.getClass().getSimpleName()); }
			});
			store.flush();
			if (!java.nio.file.Files.exists(AccountHistory.file(dir, scope.account()))) failures.add("final history not written");
		} finally {
			store.close();
			try (java.util.stream.Stream<java.nio.file.Path> paths = java.nio.file.Files.list(dir)) {
				for (java.nio.file.Path path : (Iterable<java.nio.file.Path>) paths::iterator) java.nio.file.Files.deleteIfExists(path);
			} catch (java.io.IOException e) { throw new AssertionError(e); }
			try { java.nio.file.Files.deleteIfExists(dir); } catch (java.io.IOException e) { throw new AssertionError(e); }
		}
		check(failures.isEmpty(), "intelligence failing receipts: " + String.join("; ", failures));
	}

	private static Evidence<?> restoredRowFor(AccountHistory history, Source source, String key, long hash) {
		AccountScope next = AccountScope.of(history.account(), 99);
		AccountObservationLedger ledger = new AccountObservationLedger(next, hash);
		if (!history.restore(ledger, hash)) return null;
		return ledger.rows(source).get(key);
	}

	/** A history with exact rows {source, key, epochSeconds, value}, through the file format's own decoder. */
	private static AccountHistory encodedHistory(String account, Object[]... rows) throws java.io.IOException {
		java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
		try (java.io.DataOutputStream out = new java.io.DataOutputStream(bytes)) {
			out.writeInt(0x52414931);
			out.writeUTF(account);
			out.writeInt(rows.length);
			for (Object[] row : rows) {
				out.writeUTF(((Source) row[0]).name());
				out.writeUTF((String) row[1]);
				out.writeLong((Long) row[2]);
				out.writeInt(0);
				out.writeUTF("test provenance");
				Object v = row[3];
				if (v instanceof Integer) { out.writeByte(2); out.writeInt((Integer) v); }
				else if (v instanceof RuneLiteAccountObserver.AccountType) { out.writeByte(6); out.writeUTF(((RuneLiteAccountObserver.AccountType) v).name()); }
				else throw new AssertionError("test value " + v);
			}
		}
		return AccountHistory.decode(bytes.toByteArray(), account);
	}

	/** The row a new login would restore from this history (null: nothing restored). */
	private static Evidence<?> restoredRow(AccountHistory history, Source source, String key) {
		AccountScope next = AccountScope.of(history.account(), 9);
		AccountObservationLedger ledger = new AccountObservationLedger(next, 20);
		if (!history.restore(ledger, 20)) throw new AssertionError("history restore refused");
		return ledger.rows(source).get(key);
	}

	/**
	 * STABILITY-002: a failed concurrent persistence operation is reported with its cause (exception type and first
	 * message), so an intermittent failure such as run 46431227240's explains itself. One job is made to fail
	 * deterministically: its account directory is a regular file.
	 */
	private static void persistenceFailureDiagnostics() {
		java.nio.file.Path dir;
		try { dir = java.nio.file.Files.createTempDirectory("raccoon-persistence-diagnostics"); }
		catch (java.io.IOException e) { throw new AssertionError(e); }
		try {
			String account = LiveObservation.accountKey(21);
			AccountHistory h = encodedHistory(account, new Object[] {Source.QUESTS, RuneLiteAccountObserver.QUEST_POINTS, 100L, 173});
			java.nio.file.Path notADirectory = java.nio.file.Files.createFile(dir.resolve("not-a-directory"));
			com.feralenterprises.raccoon.playtest.r02.host.AccountStore sx =
				new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (event, detail) -> { });
			PersistenceFailures errors = new PersistenceFailures();
			java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(2);
			for (java.nio.file.Path target : List.of(dir, notADirectory)) {
				check(sx.submitIntelligenceWork(path -> {
					try { AccountHistory.read(target, h.account()).map(saved -> saved.mergeNewer(h)).orElse(h).write(target); }
					catch (Exception failure) { errors.record(failure); }
					finally { done.countDown(); }
				}), "diagnostic write accepted by the store worker");
			}
			check(done.await(10, java.util.concurrent.TimeUnit.SECONDS), "diagnostic writes finished");
			sx.flush();
			sx.close();
			String summary = errors.summary();
			check(errors.count() == 1, "exactly the injected write failed (" + summary + ")");
			check(summary.contains("FileAlreadyExistsException") || summary.contains("FileSystemException") || summary.contains("IOException"),
				"a failed persistence operation names its exception type: " + summary);
			check(summary.contains("not-a-directory"), "a failed persistence operation keeps its first message: " + summary);
		} catch (java.io.IOException | InterruptedException e) { throw new AssertionError(e); }
		finally {
			try (java.util.stream.Stream<java.nio.file.Path> paths = java.nio.file.Files.list(dir)) {
				for (java.nio.file.Path path : (Iterable<java.nio.file.Path>) paths::iterator) java.nio.file.Files.deleteIfExists(path);
			} catch (java.io.IOException e) { throw new AssertionError(e); }
			try { java.nio.file.Files.deleteIfExists(dir); } catch (java.io.IOException e) { throw new AssertionError(e); }
		}
	}

	private static void nativeEventBinding() {
		Fixture f = new Fixture();
		f.varbits.put(VarbitID.IRONMAN, 4);
		AccountPublication bridge = new AccountPublication(f.scope, 20, 7, Map.of(), Map.of());
		List<AccountScope> signals = new ArrayList<>(), retired = new ArrayList<>();
		NativeAccountEvents disabled = new NativeAccountEvents(f.client, false, signals::add, retired::add);
		check(!disabled.attach(f.scope, 20, bridge), "default disabled event binding refuses attachment");
		disabled.tick(Instant.EPOCH);
		check(f.nativeReads == 0 && signals.isEmpty(), "disabled binding does no native reads");
		NativeAccountEvents events = new NativeAccountEvents(f.client, true, signals::add, retired::add);
		f.onClientThread = false;
		check(!events.attach(f.scope, 20, bridge), "off-client-thread attach refused");
		f.onClientThread = true;
		check(!events.attach(AccountScope.of(f.scope.account(), 2), 20, bridge), "wrong epoch bridge refused");
		check(events.attach(f.scope, 20, bridge) && !events.attach(f.scope, 20, bridge), "one active producer binding");
		for (int i = 0; i < 3; i++) { f.tick++; events.tick(Instant.EPOCH.plusSeconds(f.tick)); }
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.Builder b =
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		check(!signals.isEmpty() && bridge.project(b, 7) && b.build().accountType().value().name().equals("GROUP"),
			"native tick publishes into matching bridge");
		f.varbits.put(VarbitID.IRONMAN, 1);
		events.varChanged(-1, VarbitID.IRONMAN);
		f.tick++; events.tick(Instant.EPOCH.plusSeconds(f.tick));
		b = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		bridge.project(b, 7);
		check(b.build().accountType().value().name().equals("IRONMAN"), "varbit event refreshes account mode");
		events.phase(GameState.HOPPING);
		check(retired.equals(List.of(f.scope)), "hop retires exactly the old native producer");
		int before = f.nativeReads;
		f.tick++; events.tick(Instant.EPOCH.plusSeconds(f.tick));
		check(f.nativeReads == before, "detached producer does not read");
		bridge.sealForHistory();
		AccountScope next = AccountScope.of(f.scope.account(), 2);
		AccountPublication nextBridge = new AccountPublication(next, 20, 8, Map.of(), Map.of());
		check(events.attach(next, 20, nextBridge), "fresh login can attach new bridge");
		events.detach(f.scope);
		check(retired.size() == 1, "late old-scope detach cannot remove new login");
		f.hash = 21;
		f.tick++; events.tick(Instant.EPOCH.plusSeconds(f.tick));
		check(retired.equals(List.of(f.scope, next)) && f.nativeReads == before,
			"account hash mismatch detaches without reading new account");
	}

	private static void nativeDetachRegression() {
		Fixture f = new Fixture();
		f.varbits.put(VarbitID.IRONMAN, 4);
		AccountPublication old = new AccountPublication(f.scope, 20, 7, Map.of(), Map.of());
		List<String> failures = new ArrayList<>();
		List<AccountScope> detached = new ArrayList<>();
		NativeAccountEvents events = new NativeAccountEvents(f.client, true, scope -> { }, scope -> {
			detached.add(scope);
			if (scope.equals(f.scope) && !old.retired()) failures.add("detach callback preceded producer fence");
		});
		check(events.attach(f.scope, 20, old), "attach old login");
		for (int i = 0; i < 3; i++) { f.tick++; events.tick(Instant.EPOCH.plusSeconds(f.tick)); }
		AccountObservation late = new AccountObservation(f.scope, 20, Source.ACCOUNT_TYPE, State.VERIFIED, 10000,
			Instant.EPOCH.plusSeconds(100), Map.of("type", Evidence.verified(RuneLiteAccountObserver.AccountType.IRONMAN,
			Instant.EPOCH.plusSeconds(100), "late test")), Set.of());
		events.phase(GameState.HOPPING);
		if (old.offer(List.of(late))) failures.add("late old producer accepted after hop");
		var b = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(f.scope);
		if (old.project(b, 7)) failures.add("old live snapshot published after hop");
		var saved = old.sealForHistory();
		if (saved.isEmpty()) failures.add("accepted history lost on detach");
		AccountScope next = AccountScope.of(f.scope.account(), 2);
		AccountPublication replacement = new AccountPublication(next, 20, 8, Map.of(), Map.of());
		if (saved.isPresent()) {
			b = com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot.builder(next);
			if (!replacement.restore(saved.get(), next, 8) || !replacement.project(b, 8)
					|| b.build().accountType().status() != EvidenceStatus.STALE
					|| !b.build().accountType().value().name().equals("GROUP"))
				failures.add("accepted mode was lost or replaced by late observation");
		}
		check(events.attach(next, 20, replacement), "attach next login");
		events.detach(f.scope);
		if (replacement.retired() || !detached.equals(List.of(f.scope))) failures.add("old detach affected replacement");
		events.detach(next);
		if (!replacement.retired() || !detached.equals(List.of(f.scope, next))) failures.add("explicit detach did not fence replacement");
		check(failures.isEmpty(), "native detach regression: " + String.join("; ", failures));
	}

	private static void cacheRoundTrip() {
		Fixture f = new Fixture();
		f.tick(4);
		AccountScope newEpoch = AccountScope.of(f.scope.account(), 2);
		AccountObservationLedger restored = new AccountObservationLedger(newEpoch, 20);
		check(!restored.restore(99, Source.QUESTS, f.ledger.rows(Source.QUESTS)),
			"same-source history from the wrong account is rejected");
		check(restored.restore(20, Source.QUESTS, f.ledger.rows(Source.QUESTS)) &&
			restored.state(Source.QUESTS) == State.STALE, "same-account history restores stale");
		check(!restored.apply(f.events.get(0)), "queued previous-epoch deltas cannot apply after relog");
		AccountObservation last = f.events.get(f.events.size() - 1);
		check(!f.ledger.apply(last), "duplicate delta cannot roll a source back");
		int reads = f.nativeReads;
		f.observer.tick(newEpoch, Instant.EPOCH);
		check(f.nativeReads == reads, "an observer never rebinds to a new epoch");
		f.observer.widgetLoaded(f.scope, InterfaceID.KILL_LOG);
		f.apply(f.observer.suspend(f.scope, Instant.EPOCH.plusSeconds(f.tick)));
		f.killLog("Boss Kill Log", new String[] {"Zulrah"}, new String[] {"1"});
		f.tick(10);
		check(f.ledger.rows(Source.OFFICIAL_KC).isEmpty(), "a suspended log watch cannot leak a previous screen");
	}

	private static void boundedTickWork() {
		Fixture f = new Fixture();
		f.tick(180);
		String[] labels = new String[500];
		String[] values = new String[500];
		for (int i = 0; i < labels.length; i++) {
			labels[i] = "Entity " + i;
			values[i] = Integer.toString(i);
		}
		f.killLog("Boss Kill Log", labels, values);
		f.observer.widgetLoaded(f.scope, InterfaceID.KILL_LOG);
		f.tick(6);
		check(f.ledger.rows(Source.OFFICIAL_KC).size() == 500, "bounded maximum widget size is handled");
		int work = f.nativeReads;
		f.observer.tick(f.scope, Instant.EPOCH.plusSeconds(f.tick));
		check(f.nativeReads == work, "duplicate game tick does no additional read work");
		long[] durations = new long[80];
		for (int i = 0; i < durations.length; i++) {
			long start = System.nanoTime();
			f.tick(1);
			durations[i] = System.nanoTime() - start;
		}
		java.util.Arrays.sort(durations);
		System.out.printf("500-row synthetic Kill Log tick harness p95 %.3f ms, max %.3f ms. Max quest scripts/tick %d.%n",
			durations[75] / 1e6, durations[79] / 1e6, f.maxQuestScripts);
	}

	private static Widget item(int id, int opacity) {
		return widget("", false, null, id, opacity);
	}

	private static Widget widget(String text, boolean hidden, Widget[] children, int id, int opacity) {
		return (Widget) Proxy.newProxyInstance(Widget.class.getClassLoader(), new Class<?>[] {Widget.class}, (proxy, method, args) -> {
			switch (method.getName()) {
				case "getText": return text;
				case "isHidden": return hidden;
				case "getChildren":
				case "getDynamicChildren": return children;
				case "getItemId": return id;
				case "getItemQuantity": return 1;
				case "getOpacity": return opacity;
				default: throw new AssertionError(method);
			}
		});
	}

	private static Widget[] textRows(String... texts) {
		Widget[] rows = new Widget[texts.length];
		for (int i = 0; i < rows.length; i++) rows[i] = widget(texts[i], false, null, -1, 0);
		return rows;
	}

	/** PF-N01-C1: the witness type and the snapshot builder refuse anything but the exact projected mode. */
	private static void modeWitnessContract() {
		AccountScope scope = AccountScope.of(LiveObservation.accountKey(20), 1);
		AccountScope other = AccountScope.of(LiveObservation.accountKey(21), 2);
		java.util.UUID run = java.util.UUID.randomUUID();
		Instant at = Instant.parse("2026-12-06T10:00:00Z");
		String source = "Game account-type varbit";
		FixtureSnapshot.ModeWitness w = new FixtureSnapshot.ModeWitness(run, 3, scope, FixtureSnapshot.AccountType.IRONMAN, at, source);
		check(w.witnesses(run, 3, scope.account()), "mode witness: exact run, binding and account match");
		check(!w.witnesses(java.util.UUID.randomUUID(), 3, scope.account()) && !w.witnesses(run, 4, scope.account())
			&& !w.witnesses(run, 3, other.account()), "mode witness: another run, binding or account never matches");
		boolean refused = true;
		for (Runnable bad : List.<Runnable>of(
				() -> new FixtureSnapshot.ModeWitness(run, 0, scope, FixtureSnapshot.AccountType.IRONMAN, at, source),
				() -> new FixtureSnapshot.ModeWitness(run, 1, AccountScope.of("demo", 1), FixtureSnapshot.AccountType.IRONMAN, at, source),
				() -> new FixtureSnapshot.ModeWitness(run, 1, scope, FixtureSnapshot.AccountType.IRONMAN, at, " "))) {
			try { bad.run(); refused = false; } catch (IllegalArgumentException expected) { /* refused */ }
		}
		check(refused, "mode witness: binding 0, non-live scope and blank source refused");
		FixtureSnapshot.Builder verified = FixtureSnapshot.builder(scope)
			.accountType(Evidence.verified(FixtureSnapshot.AccountType.IRONMAN, at, source));
		check(verified.modeWitness(w).build().modeWitness().equals(java.util.Optional.of(w)), "mode witness: matching projection accepted");
		check(!FixtureSnapshot.builder(scope).build().modeWitness().isPresent(), "mode witness: absent by default");
		boolean mismatches = true;
		for (FixtureSnapshot.Builder bad : List.of(
				FixtureSnapshot.builder(other).accountType(Evidence.verified(FixtureSnapshot.AccountType.IRONMAN, at, source)),
				FixtureSnapshot.builder(scope).accountType(Evidence.stale(FixtureSnapshot.AccountType.IRONMAN, at, source)),
				FixtureSnapshot.builder(scope).accountType(Evidence.verified(FixtureSnapshot.AccountType.HARDCORE, at, source)),
				FixtureSnapshot.builder(scope).accountType(Evidence.verified(FixtureSnapshot.AccountType.IRONMAN, at.plusSeconds(1), source)),
				FixtureSnapshot.builder(scope))) {
			try { bad.modeWitness(w); mismatches = false; } catch (IllegalArgumentException expected) { /* refused */ }
		}
		check(mismatches, "mode witness: other scope, stale, other mode, newer time or unknown mode refused by the snapshot");
	}

	/**
	 * PF-N01-C1 end to end on the real dispatcher, frame, store and intelligence: the witness carries the original
	 * ledger observation time, retires on account-type change, unreadable mode, hop, account change and close, never
	 * returns across A->B->A, and a restart restores history only as stale (no witness) until a live re-observation.
	 */
	private static void modeWitnessLifecycle() {
		List<String> failures = new ArrayList<>();
		Fixture f = new Fixture();
		f.varbits.put(VarbitID.IRONMAN, 1);
		java.nio.file.Path dir;
		try { dir = java.nio.file.Files.createTempDirectory("raccoon-mode-witness"); }
		catch (java.io.IOException e) { throw new AssertionError(e); }
		com.feralenterprises.raccoon.playtest.r02.host.AccountStore store =
			new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (e, x) -> { });
		com.feralenterprises.raccoon.playtest.r02.host.AccountStore[] reopened = new com.feralenterprises.raccoon.playtest.r02.host.AccountStore[1];
		com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher d = new com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher(
			com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures.registry(), new com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock(Instant.EPOCH));
		com.feralenterprises.raccoon.playtest.r02.host.LiveFrame[] frame = new com.feralenterprises.raccoon.playtest.r02.host.LiveFrame[1];
		NativeAccountIntelligence[] ai = new NativeAccountIntelligence[1];
		int[] epoch = {50};
		onEdt(() -> {
			frame[0] = new com.feralenterprises.raccoon.playtest.r02.host.LiveFrame(d, () -> ++epoch[0], (e, x) -> { }, store);
			ai[0] = new NativeAccountIntelligence(f.client, store, (e, x) -> { }, () -> frame[0].refresh(), d.registry());
			frame[0].setIntelligence(ai[0]);
		});
		String a = LiveObservation.accountKey(20), b = LiveObservation.accountKey(21);
		Runnable clientTick = () -> { f.tick++; ai[0].onGameTick(new net.runelite.api.events.GameTick()); };
		java.util.function.IntConsumer ticks = n -> { for (int i = 0; i < n; i++) { clientTick.run(); onEdt(() -> { }); } };
		java.util.function.IntConsumer typeChanged = value -> {
			f.varbits.put(VarbitID.IRONMAN, value);
			net.runelite.api.events.VarbitChanged changed = new net.runelite.api.events.VarbitChanged();
			changed.setVarbitId(VarbitID.IRONMAN);
			changed.setValue(value);
			ai[0].onVarbitChanged(changed);
		};
		java.util.function.Function<String, FixtureSnapshot.ModeWitness> witness = account -> ai[0].modeWitness(account).orElse(null);
		try {
			clientTick.run();
			onEdt(() -> frame[0].publish(LiveObservation.builder(a, Instant.EPOCH.plusSeconds(1)).build()));
			AccountScope scopeA = d.current().scope();
			ticks.accept(400);
			FixtureSnapshot.ModeWitness w1 = witness.apply(a);
			FixtureSnapshot s = d.current();
			if (w1 == null) failures.add("no witness for a verified mode");
			else {
				if (w1.mode() != FixtureSnapshot.AccountType.IRONMAN || !w1.scope().equals(scopeA) || w1.binding() < 1)
					failures.add("witness mode/scope/binding wrong: " + w1);
				if (!s.accountType().hasValue() || !w1.observedAt().equals(s.accountType().observedAt())
						|| !w1.source().equals(s.accountType().source()) || !"Game account-type varbit".equals(w1.source()))
					failures.add("witness did not keep the ledger row's original time and source");
				if (!s.modeWitness().equals(java.util.Optional.of(w1))) failures.add("snapshot did not carry the same witness");
			}
			if (ai[0].modeWitness(b).isPresent() || ai[0].modeWitness(null).isPresent()) failures.add("another account read A's witness");

			// Later publications (a quest-point resurvey) neither renew the time nor the binding.
			f.varps.put(VarPlayerID.QP, 12);
			net.runelite.api.events.VarbitChanged qp = new net.runelite.api.events.VarbitChanged();
			qp.setVarpId(VarPlayerID.QP);
			ai[0].onVarbitChanged(qp);
			ticks.accept(400);
			if (!java.util.Objects.equals(witness.apply(a), w1)) failures.add("later publications changed the witness");

			// An account-type change retires the witness at once; the old row cannot requalify before the new read.
			Instant changeAt = Instant.now();
			typeChanged.accept(3);
			if (witness.apply(a) != null) failures.add("account-type change left the old witness readable");
			onEdt(() -> frame[0].refresh());
			if (witness.apply(a) != null || d.current().modeWitness().isPresent()) failures.add("old mode row requalified before the new read");
			ticks.accept(400);
			FixtureSnapshot.ModeWitness w2 = witness.apply(a);
			if (w2 == null || w2.mode() != FixtureSnapshot.AccountType.HARDCORE || w2.observedAt().isBefore(changeAt)
					|| w1 == null || w2.binding() != w1.binding() || !w2.run().equals(w1.run()))
				failures.add("new mode not witnessed from its own observation: " + w2);

			// Unreadable mode: stale, no witness; readable again: a new observation.
			typeChanged.accept(99);
			ticks.accept(400);
			if (witness.apply(a) != null || d.current().modeWitness().isPresent()
					|| d.current().accountType().status() == EvidenceStatus.VERIFIED)
				failures.add("unreadable mode kept a witness (" + d.current().accountType() + ")");
			typeChanged.accept(1);
			ticks.accept(400);
			if (witness.apply(a) == null) failures.add("readable mode not witnessed again");

			// Hop: retired on the client thread at once; the new binding is witnessed only from a new observation.
			Instant hopAt = Instant.now();
			f.phase = GameState.HOPPING;
			net.runelite.api.events.GameStateChanged hop = new net.runelite.api.events.GameStateChanged();
			hop.setGameState(GameState.HOPPING);
			ai[0].onGameStateChanged(hop);
			if (witness.apply(a) != null) failures.add("hop left the witness readable");
			onEdt(() -> { });
			f.phase = GameState.LOGGED_IN;
			ticks.accept(400);
			FixtureSnapshot.ModeWitness w3 = witness.apply(a);
			if (w3 == null || w2 == null || w3.binding() <= w2.binding() || w3.observedAt().isBefore(hopAt) || !w3.run().equals(w2.run()))
				failures.add("hop did not produce a new binding with a new observation: " + w3);

			// A -> B -> A: B never reads A's witness; returning to A never revives an earlier A binding.
			f.hash = 21;
			clientTick.run();
			if (witness.apply(a) != null) failures.add("account change left A's witness readable");
			onEdt(() -> frame[0].publish(LiveObservation.builder(b, Instant.EPOCH.plusSeconds(9)).build()));
			ticks.accept(400);
			FixtureSnapshot.ModeWitness wb = witness.apply(b);
			if (wb == null || !b.equals(wb.scope().account()) || w3 == null || wb.binding() <= w3.binding() || witness.apply(a) != null)
				failures.add("B witness not its own: " + wb);
			Instant backAt = Instant.now();
			f.hash = 20;
			clientTick.run();
			if (witness.apply(b) != null) failures.add("account change left B's witness readable");
			onEdt(() -> frame[0].publish(LiveObservation.builder(a, Instant.EPOCH.plusSeconds(19)).build()));
			ticks.accept(400);
			FixtureSnapshot.ModeWitness w4 = witness.apply(a);
			if (w4 == null || wb == null || w4.binding() <= wb.binding() || w4.observedAt().isBefore(backAt) || w4.equals(w3))
				failures.add("A->B->A revived an earlier A witness: " + w4);

			// Close: nothing readable; final history on disk.
			onEdt(() -> { frame[0].end(); ai[0].close(); });
			if (witness.apply(a) != null) failures.add("closed intelligence left a witness readable");
			store.flush();
			store.close();
			long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
			while (System.nanoTime() < deadline && !java.nio.file.Files.exists(AccountHistory.file(dir, a))) Thread.sleep(10);

			// Restart: a new run restores A only as stale history at its original time, with no witness, until a
			// live re-observation qualifies a new witness.
			reopened[0] = new com.feralenterprises.raccoon.playtest.r02.host.AccountStore(dir, (e, x) -> { });
			com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher d2 = new com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher(
				com.feralenterprises.raccoon.playtest.r02.fixture.TestFixtures.registry(), new com.feralenterprises.raccoon.playtest.r02.fixture.FixtureClock(Instant.EPOCH));
			onEdt(() -> {
				frame[0] = new com.feralenterprises.raccoon.playtest.r02.host.LiveFrame(d2, () -> ++epoch[0], (e, x) -> { }, reopened[0]);
				ai[0] = new NativeAccountIntelligence(f.client, reopened[0], (e, x) -> { }, () -> frame[0].refresh(), d2.registry());
				frame[0].setIntelligence(ai[0]);
			});
			clientTick.run();
			onEdt(() -> frame[0].publish(LiveObservation.builder(a, Instant.EPOCH.plusSeconds(29)).build()));
			deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
			while (System.nanoTime() < deadline && d2.current().accountType().status() != EvidenceStatus.STALE) {
				Thread.sleep(10);
				onEdt(() -> frame[0].refresh());
			}
			FixtureSnapshot restored = d2.current();
			if (restored.accountType().status() != EvidenceStatus.STALE || w4 == null
					|| !w4.observedAt().equals(restored.accountType().observedAt()))
				failures.add("restart did not restore the mode as stale at its original time (" + restored.accountType() + ")");
			if (witness.apply(a) != null || restored.modeWitness().isPresent()) failures.add("restored history produced a witness");
			Instant restartAt = Instant.now();
			ticks.accept(400);
			FixtureSnapshot.ModeWitness w5 = witness.apply(a);
			if (w5 == null || w4 == null || w5.run().equals(w4.run()) || w5.observedAt().isBefore(restartAt))
				failures.add("restart did not qualify a new witness from a live observation: " + w5);
			onEdt(() -> { frame[0].end(); ai[0].close(); });
		} catch (InterruptedException e) { throw new AssertionError(e); }
		finally {
			store.close();
			if (reopened[0] != null) { reopened[0].flush(); reopened[0].close(); }
			try (java.util.stream.Stream<java.nio.file.Path> paths = java.nio.file.Files.list(dir)) {
				for (java.nio.file.Path path : (Iterable<java.nio.file.Path>) paths::iterator) java.nio.file.Files.deleteIfExists(path);
			} catch (java.io.IOException e) { throw new AssertionError(e); }
			try { java.nio.file.Files.deleteIfExists(dir); } catch (java.io.IOException e) { throw new AssertionError(e); }
		}
		check(failures.isEmpty(), "mode witness lifecycle: " + String.join("; ", failures));
	}

	private static void check(boolean pass, String label) {
		if (!pass) throw new AssertionError(label);
		checks++;
	}

	private static final class Fixture {
		final AccountScope scope = AccountScope.of(LiveObservation.accountKey(20), 1);
		final AccountObservationLedger ledger = new AccountObservationLedger(scope, 20);
		final List<AccountObservation> events = new ArrayList<>();
		final Map<Integer, Integer> varps = new HashMap<>();
		final Map<Integer, Integer> varbits = new HashMap<>();
		final Map<Integer, Integer> questResults = new HashMap<>();
		final Map<Integer, Widget> widgets = new HashMap<>();
		final Map<Integer, EnumComposition> enums = new HashMap<>();
		final Map<Integer, StructComposition> structs = new HashMap<>();
		int logSearches, logRestores;
		Set<Integer> failedVarbits = Set.of();
		boolean unreadTask;
		long hash = 20;
		boolean onClientThread = true;
		GameState phase = GameState.LOGGED_IN;
		EnumSet<WorldType> worlds = EnumSet.of(WorldType.MEMBERS);
		int nativeReads;
		int questScripts;
		int maxQuestScripts;
		int stackSize = 1;
		int result;
		int tick;

		final Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[] {Client.class}, (proxy, method, args) -> {
			switch (method.getName()) {
				case "isClientThread": return onClientThread;
				case "getGameState": return phase;
				case "getAccountHash": return hash;
				case "getWorldType": return worlds;
				case "getTickCount": return tick;
				case "getEnum": return enums.get(args[0]);
				case "getStructComposition": return structs.get(args[0]);
				case "menuAction":
					if (!args[1].equals(InterfaceID.Collection.SEARCH_TOGGLE) || !args[5].equals("Search"))
						throw new AssertionError("unexpected menu action");
					logSearches++;
					return null;
				case "getServerVarbitValue":
				case "getVarbitValue":
					nativeReads++;
					int varbit = (int) args[0];
					if (failedVarbits.contains(varbit)) throw new IllegalStateException("unreadable varbit");
					return varbits.getOrDefault(varbit, 0);
				case "getServerVarpValue":
				case "getVarpValue":
					nativeReads++;
					return varps.getOrDefault(args[0], 0);
				case "runScript":
					nativeReads++;
					Object[] script = (Object[]) args[0];
					if ((int) script[0] == FullCollectionReader.RESTORE) {
						logRestores++;
						return null;
					}
					questScripts++;
					if ((int) script[0] != ScriptID.QUEST_STATUS_GET) throw new AssertionError("unexpected script");
					result = questResults.getOrDefault(script[1], 1);
					return null;
				case "getIntStack": return new int[] {result};
				case "getIntStackSize": return stackSize;
				case "getDBRowsByValue":
					nativeReads++;
					if (unreadTask) return List.of();
					return List.of(args[0].equals(DBTableID.SlayerTaskSublist.ID) ? 1 : 2);
				case "getDBTableField":
					nativeReads++;
					if (args[0].equals(1)) return new Object[] {2};
					int column = (int) args[1];
					if (column == DBTableID.SlayerTask.COL_NAME_UPPERCASE) return new Object[] {"Zulrah"};
					return new Object[] {"Isafdar"};
				case "getWidget":
					nativeReads++;
					return widgets.get(args[0]);
				default: throw new AssertionError(method);
			}
		});
		final RuneLiteAccountObserver observer = new RuneLiteAccountObserver(client, scope, hash);

		void tick(int amount) {
			for (int i = 0; i < amount; i++) {
				tick++;
				int scriptsBefore = questScripts;
				apply(observer.tick(scope, Instant.EPOCH.plusSeconds(tick)));
				maxQuestScripts = Math.max(maxQuestScripts, questScripts - scriptsBefore);
			}
		}

		void apply(List<AccountObservation> updates) {
			for (AccountObservation observation : updates) {
				events.add(observation);
				if (!ledger.apply(observation)) throw new AssertionError("current delta was dropped");
			}
		}

		List<AccountObservation> chat(ChatMessageType type, String name, String message) {
			List<AccountObservation> changes = observer.chat(scope, new ChatMessage(null, type, name, message, "", tick),
				Instant.EPOCH.plusSeconds(tick));
			apply(changes);
			return changes;
		}

		Evidence<?> row(Source source, String key) { return ledger.rows(source).get(key); }
		Object value(Source source, String key) { return row(source, key).value(); }

		void sync() { apply(observer.requestCollectionSync(scope, Instant.EPOCH.plusSeconds(tick))); }

		void transmit(int id, int amount) {
			ScriptPreFired event = new ScriptPreFired(FullCollectionReader.TRANSMIT);
			event.setScriptEvent((ScriptEvent) Proxy.newProxyInstance(ScriptEvent.class.getClassLoader(),
				new Class<?>[] {ScriptEvent.class}, (proxy, method, args) -> {
					if ("getArguments".equals(method.getName())) return new Object[] {FullCollectionReader.TRANSMIT, id, amount};
					throw new AssertionError(method);
				}));
			observer.collectionScript(scope, event);
		}

		void collection(String title, String total, String kc, Widget[] items) {
			widgets.put(InterfaceID.Collection.HEADER_TEXT, widget("", false, textRows(title, total, kc), -1, 0));
			widgets.put(InterfaceID.Collection.ITEMS_CONTENTS, widget("", false, items, -1, 0));
		}

		void killLog(String title, String[] labels, String[] counts) {
			widgets.put(InterfaceID.KillLog.INTERFACE_TITLE, widget(title, false, null, -1, 0));
			widgets.put(InterfaceID.KillLog.NAME, widget("", true, textRows(labels), -1, 0));
			widgets.put(InterfaceID.KillLog.KILL, widget("", true, textRows(counts), -1, 0));
		}
	}
}
