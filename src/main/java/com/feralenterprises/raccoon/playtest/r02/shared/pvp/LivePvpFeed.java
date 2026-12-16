package com.feralenterprises.raccoon.playtest.r02.shared.pvp;

import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.shared.PvpFeed;
import gg.feral.burrow.core.WildernessDeathRisk;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import javax.swing.SwingUtilities;

/**
 * PVP-001, PLAY: the {@link PvpFeed} over {@link FightRecorder}. Client-thread inputs, account-store persistence
 * ({@code <account>.pvp}, newest {@link PvpFightCodec#MAX_FIGHTS}) and EDT publication of an immutable
 * {@link PvpSnapshot}. All state is guarded by this object's lock; the EDT reads only the published snapshot.
 */
public final class LivePvpFeed implements PvpFeed {
	static final int RISK_REFRESH_TICKS = 3;

	private final BiConsumer<String, String> record;
	private final LongSupplier clock;
	private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
	private AccountStore store;
	private String account;
	private FightRecorder recorder;
	private long tick;
	private final List<FightRecord> fights = new ArrayList<>();
	private boolean loaded, saving, dirty, closed, readFailed;
	private int binding;
	private RiskPreview.Result risk;
	private WildernessDeathRisk deathRisk;
	private long riskTick = Long.MIN_VALUE / 4;
	private PvpFeed.Tick lastTick;
	private PvpMode lastArea;
	private volatile PvpSnapshot view = PvpSnapshot.SIGNED_OUT;
	private PvpSnapshot published = PvpSnapshot.SIGNED_OUT;

	public LivePvpFeed(BiConsumer<String, String> record) { this(record, System::currentTimeMillis); }

	public LivePvpFeed(BiConsumer<String, String> record, LongSupplier clock) {
		this.record = Objects.requireNonNull(record);
		this.clock = Objects.requireNonNull(clock);
	}

	@Override public synchronized void attachStore(AccountStore s) { store = s; }

	public interface FightFiles {
		List<FightRecord> read(String account) throws IOException;
		void write(String account, List<FightRecord> fights) throws IOException;
	}

	private FightFiles files;

	public synchronized void attachStore(AccountStore store, FightFiles files) {
		this.store = Objects.requireNonNull(store);
		this.files = Objects.requireNonNull(files);
	}

	private boolean submit(AccountStore s, java.util.function.Consumer<FightFiles> work) {
		FightFiles storage = files;
		if (storage != null) return s.submitStorageWork(() -> work.accept(storage));
		return s.submitIntelligenceWork(dir -> work.accept(new FightFiles() {
			@Override public List<FightRecord> read(String account) throws IOException { return PvpFightCodec.read(dir, account); }
			@Override public void write(String account, List<FightRecord> list) throws IOException {
				PvpFightCodec.write(dir, account, list);
			}
		}));
	}

	// ---------------------------------------------------------------- client thread

	@Override public synchronized void login(String accountKey) {
		if (closed || accountKey == null || accountKey.equals(account)) return;
		if (recorder != null) recorder.endSession(clock.getAsLong());
		account = accountKey;
		recorder = new FightRecorder(this::finished);
		fights.clear();
		loaded = saving = dirty = readFailed = false;
		risk = null;
		deathRisk = null;
		lastTick = null;
		lastArea = null;
		riskTick = Long.MIN_VALUE / 4;
		int token = ++binding;
		load(token, accountKey);
		publish();
	}

	private void load(int token, String key) {
		AccountStore s = store;
		if (s == null || !key.startsWith("live-")) { loaded = true; return; }
		boolean accepted = submit(s, storage -> {
			List<FightRecord> read;
			try { read = storage.read(key); }
			catch (IOException | RuntimeException failure) { read = null; }
			loaded(token, key, read);
		});
		if (!accepted) { readFailed = true; loaded = true; record.accept("pvp", "load refused by the account store"); }
	}

	private synchronized void loaded(int token, String key, List<FightRecord> read) {
		if (token != binding || !key.equals(account) || closed) return;
		loaded = true;
		if (read == null) { readFailed = true; record.accept("pvp", "saved fights could not be read"); publish(); return; }
		Map<String, FightRecord> merged = new LinkedHashMap<>();
		for (FightRecord f : fights) merged.put(f.id, f);
		for (FightRecord f : read) merged.putIfAbsent(f.id, f);
		List<FightRecord> all = new ArrayList<>(merged.values());
		all.sort(Comparator.comparingLong((FightRecord f) -> f.endedAtMs).reversed());
		fights.clear();
		fights.addAll(all.subList(0, Math.min(PvpFightCodec.MAX_FIGHTS, all.size())));
		if (dirty) save();
		publish();
	}

	@Override public synchronized void tick(PvpFeed.Tick t) {
		if (closed || recorder == null || t == null) return;
		tick++;
		lastTick = t;
		PvpMode area = PvpMode.classify(t.lmsWorld || t.lmsInGame > 0, t.arenaWorld, t.insideWilderness > 0, t.pvpWorld, t.pvpArea > 0);
		if (area != lastArea) riskTick = Long.MIN_VALUE / 4;
		lastArea = area;
		PvpSupplies.Counts supplies = t.inventory == null ? null : PvpSupplies.count(t.inventory);
		boolean wasActive = recorder.fightActive();
		recorder.onSample(new FightRecorder.Sample(tick, clock.getAsLong(), area,
			area == PvpMode.WILDERNESS && t.worldY != null ? PvpMode.wildernessLevel(t.worldY) : null, t.hp, t.protection,
			supplies == null ? null : supplies.food, supplies == null ? null : supplies.brewDoses,
			supplies == null ? null : supplies.otherDoses, t.weapon, t.playerContact, t.frozen, t.teleblock > 0));
		if (wasActive != recorder.fightActive()) publish();
	}

	/** Accept only the model scoped to the currently bound account. */
	public synchronized void deathRisk(String key, WildernessDeathRisk model) {
		if (!Objects.equals(key, account) || deathRisk == model) return;
		deathRisk = model;
		riskTick = Long.MIN_VALUE / 4;
	}

	@Override public synchronized boolean riskDue() { return !closed && recorder != null && tick - riskTick >= RISK_REFRESH_TICKS; }

	@Override public synchronized void prices(Map<Integer, Long> prices, Map<Integer, String> names) {
		if (closed || recorder == null) return;
		riskTick = tick;
		PvpFeed.Tick t = lastTick;
		Map<Integer, Long> carried = null;
		if (t != null && t.inventory != null && t.worn != null) {
			carried = new HashMap<>(t.inventory);
			for (Map.Entry<Integer, Long> e : t.worn.entrySet()) carried.merge(e.getKey(), e.getValue(), Long::sum);
		}
		RiskPreview.Result next = RiskPreview.assess(carried, prices, names, t == null ? null : t.skulled, t == null ? null : t.protectItem, lastArea,
			lastArea == PvpMode.WILDERNESS && t != null && t.worldY != null ? PvpMode.wildernessLevel(t.worldY) : null,
			deathRisk);
		if (!next.equals(risk)) { risk = next; publish(); }
	}

	@Override public synchronized void hitTaken(int amount) { if (recorder != null && !closed) { recorder.onHitTaken(tick + 1, clock.getAsLong(), amount); publishIfActive(); } }
	@Override public synchronized void hitDealt(int amount) { if (recorder != null && !closed) { recorder.onHitDealt(tick + 1, clock.getAsLong(), Math.max(0, amount)); publishIfActive(); } }
	@Override public synchronized void splash() { if (recorder != null && !closed) { recorder.onSplash(tick + 1, clock.getAsLong()); publishIfActive(); } }
	@Override public synchronized void localDeath() { if (recorder != null && !closed) recorder.onLocalDeath(tick + 1, clock.getAsLong()); }
	@Override public synchronized void targetDeath() { if (recorder != null && !closed) recorder.onTargetDeath(tick + 1, clock.getAsLong()); }

	@Override public synchronized void endSession() {
		if (recorder != null) recorder.endSession(clock.getAsLong());
		lastTick = null;
		publish();
	}

	@Override public synchronized void logout() {
		endSession();
		account = null;
		recorder = null;
		fights.clear();
		risk = null;
		deathRisk = null;
		binding++;
		publish();
	}

	@Override public synchronized void close() {
		if (closed) return;
		if (recorder != null) recorder.endSession(clock.getAsLong());
		closed = true;
		listeners.clear();
		view = PvpSnapshot.SIGNED_OUT;
	}

	private void finished(FightRecord fight) {
		fights.removeIf(f -> f.id.equals(fight.id));
		fights.add(0, fight);
		while (fights.size() > PvpFightCodec.MAX_FIGHTS) fights.remove(fights.size() - 1);
		dirty = true;
		if (loaded) save();
		publish();
	}

	/** At most one write in flight; a later change is written after it (the latest list wins). */
	private void save() {
		AccountStore s = store;
		if (s == null || saving || !dirty || account == null || !account.startsWith("live-") || readFailed) return;
		List<FightRecord> toWrite = List.copyOf(fights);
		String key = account;
		int token = binding;
		dirty = false;
		boolean accepted = submit(s, storage -> {
			String outcome;
			try { storage.write(key, toWrite); outcome = "saved"; }
			catch (IOException | RuntimeException failure) { outcome = "write failed " + failure.getClass().getSimpleName(); }
			written(token, outcome);
		});
		if (accepted) saving = true;
		else { dirty = true; record.accept("pvp", "save deferred: store busy"); }
	}

	private synchronized void written(int token, String outcome) {
		record.accept("pvp", outcome);
		if (token != binding || closed) return;
		saving = false;
		if (outcome.startsWith("write failed")) dirty = true;
		else if (dirty) save();
		publish();
	}

	// ---------------------------------------------------------------- EDT

	@Override public PvpSnapshot view() { return view; }

	@Override public Runnable onChange(Runnable listener) {
		Objects.requireNonNull(listener);
		listeners.add(listener);
		return () -> listeners.remove(listener);
	}

	@Override public synchronized void retag(String accountKey, String fightId, FightOutcome outcome) {
		if (closed || accountKey == null || !accountKey.equals(account) || fightId == null || outcome == null) return;
		for (int i = 0; i < fights.size(); i++) {
			FightRecord f = fights.get(i);
			if (!f.id.equals(fightId)) continue;
			if (f.outcome == outcome && !f.outcomeAuto) return;
			fights.set(i, f.withOutcome(outcome));
			dirty = true;
			if (loaded) save();
			publish();
			return;
		}
	}

	// ---------------------------------------------------------------- publication

	private void publishIfActive() { if (recorder != null && recorder.fightActive()) publish(); }

	private void publish() {
		if (closed) return;
		String note = readFailed ? "Saved fights could not be read; new fights stay for this session only."
			: dirty || saving ? "Saving this fight…" : "";
		PvpSnapshot next = account == null || recorder == null ? PvpSnapshot.SIGNED_OUT
			: new PvpSnapshot(true, account, recorder.currentArea(), recorder.currentWildernessLevel(), recorder.fightActive(), risk, fights, note);
		if (sameView(next, published)) return;
		published = next;
		SwingUtilities.invokeLater(() -> {
			if (closed) return;
			view = next;
			for (Runnable l : listeners) {
				try { l.run(); } catch (RuntimeException failure) { record.accept("pvp", "listener failed " + failure.getClass().getSimpleName()); }
			}
		});
	}

	private static boolean sameView(PvpSnapshot a, PvpSnapshot b) {
		return a.signedIn == b.signedIn && Objects.equals(a.account, b.account) && a.currentArea == b.currentArea
			&& Objects.equals(a.wildernessLevel, b.wildernessLevel)
			&& a.fightActive == b.fightActive && a.risk.equals(b.risk) && a.fights.equals(b.fights) && a.storageNote.equals(b.storageNote);
	}
}
