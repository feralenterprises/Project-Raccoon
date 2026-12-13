package com.feralenterprises.raccoon.playtest.r02.objective;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;

/**
 * OBJ-001 host implementation of {@link Objectives}. EDT-confined. It owns no account evidence and no thread: account
 * facts come from the Central Intelligence snapshot ({@code snapshot}), activity evidence from ACT-02 ({@code feed}),
 * and reads and writes run on the existing account store's single worker. Without a store (tests, presentation
 * evidence) the book lives in memory only.
 *
 * <p>Binding is by account, not by login: a new epoch, world or session of the same account keeps the same book; a
 * different account gets its own book, loaded from its own file, and never sees another's. Changes are refused until the
 * account's saved objectives have been read, so a slow disk can never be overwritten by an empty book.
 *
 * <p>No accepted change is lost on signout, account switch or shutdown (PR #96 review): before a binding ends, its latest
 * unsaved book is handed to the store's reserved terminal-write budget on the same single worker, queued behind any
 * write in flight, so the newest book is the last one written. The EDT never waits.
 */
public final class ObjectiveService implements Objectives {
	private final AccountStore store;
	private final Supplier<FixtureSnapshot> snapshot;
	private final ActivityFeed feed;
	private final Supplier<Instant> now;
	private final BiConsumer<String, String> record;
	private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
	private final SecureRandom random = new SecureRandom();

	private String account;
	private ObjectiveBook book;
	private Availability availability = Availability.SIGNED_OUT;
	private String notice;
	private long lastRevision = Long.MIN_VALUE;
	private AccountScope lastScope;
	private int binding;
	private boolean writing, dirty, closed;
	private int failures;
	static final int MAX_FAILURES = 3;

	public ObjectiveService(AccountStore store, Supplier<FixtureSnapshot> snapshot, ActivityFeed feed, Supplier<Instant> now,
			BiConsumer<String, String> record) {
		this.store = store;
		this.snapshot = Objects.requireNonNull(snapshot);
		this.feed = feed == null ? ActivityFeed.NONE : feed;
		this.now = Objects.requireNonNull(now);
		this.record = Objects.requireNonNull(record);
	}

	/** Re-reads the current snapshot: binds a new account, credits new evidence, saves when the book changed. EDT. */
	public void sync() {
		requireEdt();
		FixtureSnapshot s = snapshot.get();
		String next = s == null ? null : s.scope().account();
		if (!Objects.equals(next, account)) bind(next);
		if (book == null || s == null) return;
		if (s.scope().equals(lastScope) && s.revision() == lastRevision) return;
		lastScope = s.scope();
		lastRevision = s.revision();
		apply(book.observe(s, now.get()));
	}

	private void bind(String next) {
		endLogin();
		flushFinal("account change");
		account = next;
		book = null;
		notice = null;
		lastScope = null;
		lastRevision = Long.MIN_VALUE;
		failures = 0;
		dirty = false;
		writing = false; // a write still in flight belongs to the previous binding; its completion is ignored
		int token = ++binding;
		if (next == null || closed) { availability = Availability.SIGNED_OUT; fire(); return; }
		if (store == null || !next.startsWith(AccountScope.LIVE_PREFIX)) {
			book = ObjectiveBook.empty(next);
			availability = Availability.READY;
			fire();
			return;
		}
		availability = Availability.LOADING;
		boolean accepted = store.submitIntelligenceWork(dir -> {
			ObjectiveBookFile.Loaded loaded;
			try { loaded = ObjectiveBookFile.read(dir, next); }
			catch (IOException | RuntimeException failure) { loaded = null; }
			ObjectiveBookFile.Loaded result = loaded;
			SwingUtilities.invokeLater(() -> loaded(token, next, result));
		});
		if (!accepted) {
			availability = Availability.READ_ONLY;
			notice = "Saved objectives could not be read right now.";
			record.accept("objectives", "load refused by the account store");
		}
		fire();
	}

	private void loaded(int token, String key, ObjectiveBookFile.Loaded loaded) {
		if (token != binding || !key.equals(account)) return;
		if (loaded == null) {
			book = ObjectiveBook.empty(key);
			availability = Availability.READ_ONLY;
			notice = "Saved objectives could not be read. Nothing was changed on disk.";
			record.accept("objectives", "load failed");
			fire();
			return;
		}
		book = loaded.book;
		availability = loaded.writable() ? Availability.READY : Availability.READ_ONLY;
		switch (loaded.state) {
			case RECOVERED_FROM_BACKUP: notice = "Saved objectives were recovered from the backup copy."; break;
			case DAMAGED_STARTED_EMPTY: notice = "Saved objectives were damaged and kept aside; starting a new list."; break;
			case NEWER_VERSION: notice = "Objectives were saved by a newer Raccoon build and are not changed here."; break;
			default: notice = null;
		}
		record.accept("objectives", "loaded " + loaded.state.name().toLowerCase(java.util.Locale.ROOT) + " " + book.objectives.size());
		lastScope = null;
		sync();
		fire();
	}

	@Override public Board board() {
		requireEdt();
		sync();
		if (availability == Availability.SIGNED_OUT) return new Board(Availability.SIGNED_OUT, null, List.of(), null);
		if (book == null) return new Board(availability, account, List.of(), notice);
		FixtureSnapshot s = snapshot.get();
		ActivityFeed.View view = feed.view();
		List<ObjectiveProgress> open = new ArrayList<>(), closed = new ArrayList<>();
		for (Objective o : book.objectives)
			(o.state.open() ? open : closed).add(ObjectiveEvaluator.evaluate(o, book.ledger(o.id), s, view));
		open.addAll(closed);
		return new Board(availability, account, open, notice);
	}

	@Override public List<ObjectiveProgress> relevantTo(String activityId) {
		List<ObjectiveProgress> out = new ArrayList<>();
		for (ObjectiveProgress p : board().entries) {
			Objective o = p.objective;
			boolean recent = o.goal != null && o.state == Objective.State.COMPLETED && p.completedAt != null
				&& !p.completedAt.isBefore(now.get().minusSeconds(300));
			if ((o.state.open() || recent) && o.relevantTo(activityId)) out.add(p);
		}
		return out;
	}

	@Override public List<ObjectiveTemplates.Template> templates() {
		List<ObjectiveTemplates.Template> out = new ArrayList<>();
		for (ObjectiveTemplates.Template t : ObjectiveTemplates.all()) if (t.offered) out.add(t);
		return out;
	}

	@Override public boolean create(AccountScope scope, String templateId, Map<String, String> params) {
		requireEdt();
		sync();
		FixtureSnapshot s = snapshot.get();
		if (!changeable(scope, s) || book.full()) return false;
		if (ObjectiveTemplates.PERSONAL.equals(templateId)) {
			if (!scope.live()) return false;
			try {
				Instant at = now.get();
				Objective goal = ObjectiveTemplates.personal(newId(), params, at, s);
				apply(book.add(goal).observe(s, at));
				return true;
			} catch (IllegalArgumentException invalid) {
				return false;
			}
		}
		Map<String, Long> baseline = new LinkedHashMap<>();
		String skill = params.get("skill");
		if (skill != null) {
			Evidence<Long> xp = s.skill(skill.toLowerCase(java.util.Locale.ROOT)).exactXp();
			if (xp.status() == EvidenceStatus.VERIFIED) baseline.put("xp:" + skill.toLowerCase(java.util.Locale.ROOT), xp.value());
		}
		String kc = params.get("key");
		if (kc != null && s.officialKc(kc).status() == EvidenceStatus.VERIFIED) baseline.put("kc:" + kc, (long) s.officialKc(kc).value());
		Objective o;
		try { o = ObjectiveTemplates.create(newId(), templateId, params, now.get(), baseline); }
		catch (IllegalArgumentException invalid) { return false; }
		apply(book.add(o));
		lastScope = null;
		sync();
		return book.find(o.id) != null;
	}

	@Override public boolean setState(AccountScope scope, String objectiveId, Objective.State state) {
		requireEdt();
		sync();
		if (!changeable(scope, snapshot.get())) return false;
		Objective o = book.find(objectiveId);
		ObjectiveBook next = o != null && o.goal != null ? book.changeGoalState(o, state, snapshot.get(), now.get())
			: book.setState(objectiveId, state, now.get());
		if (next == book) return false;
		apply(next);
		return true;
	}

	@Override public Runnable onChange(Runnable listener) {
		listeners.add(listener);
		return () -> listeners.remove(listener);
	}

	/** The book now held (tests, evidence). */
	public ObjectiveBook book() { return book; }
	public Availability availability() { return availability; }

	private boolean changeable(AccountScope scope, FixtureSnapshot s) {
		return book != null && availability == Availability.READY && s != null && scope != null && s.scope().equals(scope)
			&& Objects.equals(account, scope.account());
	}

	private void apply(ObjectiveBook next) {
		if (next == book) return;
		book = next;
		if (!closed && availability == Availability.READY && store != null && account.startsWith(AccountScope.LIVE_PREFIX)) { dirty = true; save(); }
		fire();
	}

	/** At most one write in flight; a change meanwhile is written after it (the latest book wins). */
	private void save() {
		if (writing || !dirty) return;
		ObjectiveBook toWrite = book;
		int token = binding;
		dirty = false;
		boolean accepted = store.submitIntelligenceWork(dir -> {
			String outcome;
			try { outcome = ObjectiveBookFile.write(dir, toWrite) ? "saved" : "unchanged"; }
			catch (IOException | RuntimeException failure) { outcome = "write failed " + failure.getClass().getSimpleName(); }
			String result = outcome;
			SwingUtilities.invokeLater(() -> written(token, result));
		});
		if (accepted) writing = true;
		else { dirty = true; record.accept("objectives", "save deferred: store busy"); }
	}

	private void written(int token, String outcome) {
		record.accept("objectives", outcome);
		if (token != binding || closed) return;
		writing = false;
		if (outcome.startsWith("write failed")) {
			if (++failures >= MAX_FAILURES) {
				availability = Availability.READ_ONLY;
				notice = "Objectives could not be saved. Changes stay for this session only.";
				fire();
				return;
			}
			dirty = true;
		} else failures = 0;
		save();
	}

	/**
	 * Host shutdown, before the account store closes: hands the latest unsaved book to the store (never waits) and stops
	 * accepting changes. EDT. Idempotent.
	 */
	public void close() {
		requireEdt();
		if (closed) return;
		endLogin();
		flushFinal("shutdown");
		closed = true;
		availability = Availability.SIGNED_OUT;
		book = null;
		account = null;
		fire();
	}

	private void endLogin() {
		if (book == null || availability != Availability.READY) return;
		ObjectiveBook ended = book.endLogin(now.get());
		if (ended == book) return;
		book = ended;
		dirty = true;
	}

	@Override public boolean editGoal(AccountScope scope, String id, String title, String target) {
		requireEdt();
		sync();
		FixtureSnapshot s = snapshot.get();
		if (!changeable(scope, s)) return false;
		Objective goal = book.find(id);
		if (goal == null || goal.goal == null || goal.state != Objective.State.ACTIVE) return false;
		try {
			long quantity = ObjectiveTemplates.personalTarget(goal.goal.metric, target);
			Objective revised = goal.withTarget(Objective.text(title.strip(), "title"), goal.requirements.get(0).withTarget(quantity));
			apply(book.replace(revised, book.ledger(id)).observe(s, now.get()));
			return true;
		} catch (IllegalArgumentException invalid) {
			return false;
		}
	}

	/**
	 * Ends the current binding's writes: an accepted change not yet written is submitted once more, through the store's
	 * reserved terminal budget (accepted work completes even if close follows), falling back to the ordinary budget. The
	 * worker is single and ordered, so this write lands after any write already in flight. Bounded retries on the worker.
	 */
	private void flushFinal(String why) {
		if (!dirty || book == null || store == null || account == null || !account.startsWith(AccountScope.LIVE_PREFIX)) {
			dirty = false;
			return;
		}
		dirty = false;
		ObjectiveBook toWrite = book;
		java.util.function.Consumer<java.nio.file.Path> work = dir -> {
			String outcome = "final write failed";
			for (int attempt = 0; attempt < MAX_FAILURES; attempt++) {
				try { outcome = ObjectiveBookFile.write(dir, toWrite) ? "final saved" : "final unchanged"; break; }
				catch (IOException | RuntimeException failure) { outcome = "final write failed " + failure.getClass().getSimpleName(); }
			}
			String result = outcome + " (" + why + ")";
			SwingUtilities.invokeLater(() -> record.accept("objectives", result));
		};
		if (!store.submitFinalIntelligenceWork(work) && !store.submitIntelligenceWork(work))
			record.accept("objectives", "final save refused by the account store (" + why + ")");
	}

	private String newId() {
		byte[] b = new byte[8];
		String id;
		do {
			random.nextBytes(b);
			StringBuilder h = new StringBuilder("obj-");
			for (byte x : b) h.append(String.format("%02x", x));
			id = h.toString();
		} while (book.find(id) != null);
		return id;
	}

	private void fire() { for (Runnable l : listeners) l.run(); }

	private static void requireEdt() {
		if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("objectives EDT only");
	}
}
