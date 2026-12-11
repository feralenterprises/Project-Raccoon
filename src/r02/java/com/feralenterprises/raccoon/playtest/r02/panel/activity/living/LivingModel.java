package com.feralenterprises.raccoon.playtest.r02.panel.activity.living;

import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveProgress;
import com.feralenterprises.raccoon.playtest.r02.panel.activity.ActivityModelView;
import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import com.feralenterprises.raccoon.playtest.r02.shared.DropOdds;
import com.feralenterprises.raccoon.ui.r02.living.Landscape;
import com.feralenterprises.raccoon.ui.r02.living.MeshPortrait;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.IntFunction;

/**
 * What the Living Gielinor Current Activity shows for one snapshot, in the order a player asks: what am I doing, how is
 * this session going, what am I working toward, and what context helps. Pure: built from the existing Current
 * Activity model, the session recorder's login evidence, the objective board and the drop-odds model. A value that
 * was not observed is null and shown as unavailable; nothing is estimated unless the source already labels it so.
 */
final class LivingModel {
	enum Mode { ENCOUNTER, ACTIVITY, IDLE, SIGNED_OUT, PREVIEW }

	/** A big number with its caption; {@code value} null means unavailable. {@code quality} is fine print. */
	static final class Stat {
		final String value, label, quality;
		Stat(String value, String label, String quality) { this.value = value; this.label = label; this.quality = quality; }
	}

	/** A ledger line. {@code itemId} > 0 draws the game's item sprite beside it. */
	static final class Row {
		final String label, value;
		final int itemId;
		final boolean indent;
		Row(String label, String value, int itemId, boolean indent) { this.label = label; this.value = value; this.itemId = itemId; this.indent = indent; }
		Row(String label, String value) { this(label, value, 0, false); }
	}

	/** A titled block of rows (Ræun course sections, the live engine's rows). */
	static final class Section {
		final String id, heading, note;
		final List<Row> rows;
		Section(String id, String heading, List<Row> rows, String note) { this.id = id; this.heading = heading; this.rows = List.copyOf(rows); this.note = note; }
	}

	/** An item with a quantity, shown as the game's sprite with a stack number. */
	static final class Token {
		final int itemId;
		final String name;
		final long quantity;
		/** Collection tokens: TRUE obtained, FALSE missing, null unknown. Others: null. */
		final Boolean obtained;
		Token(int itemId, String name, long quantity, Boolean obtained) { this.itemId = itemId; this.name = name; this.quantity = quantity; this.obtained = obtained; }
	}

	/** Contextual information backed by an existing model; never advice. */
	static final class Insight {
		final String headline, body, source;
		final List<Token> collection;
		final String collectionLabel;
		Insight(String headline, String body, String source, List<Token> collection, String collectionLabel) {
			this.headline = headline; this.body = body; this.source = source; this.collection = List.copyOf(collection); this.collectionLabel = collectionLabel;
		}
	}

	/** Scene choice and its optional game-cache actor. */
	static final class Stagecraft {
		final Landscape.Biome biome;
		final Actor actor;
		Stagecraft(Landscape.Biome biome, Actor actor) { this.biome = biome; this.actor = actor; }
	}

	/** An allowlisted game mesh to pose in the scene. */
	static final class Actor {
		final String label;
		final int model, animation, frame;
		final MeshPortrait.Pose pose;
		/** The idle sequence's frame lengths in client cycles (20 ms), from the cache's sequence definition; empty = still. */
		final int[] frameCycles;
		Actor(String label, int model, int animation, int frame, MeshPortrait.Pose pose, int... frameCycles) {
			this.label = label; this.model = model; this.animation = animation; this.frame = frame; this.pose = pose;
			this.frameCycles = frameCycles;
		}
		int frames() { return Math.max(1, frameCycles.length); }
		/** The idle frame shown {@code seconds} into the loop. */
		int frameAt(double seconds) {
			if (frameCycles.length < 2) return frame;
			int total = 0; for (int c : frameCycles) total += c;
			int t = (int) Math.floor(seconds * 50) % total;
			for (int i = 0; i < frameCycles.length; i++) { t -= frameCycles[i]; if (t < 0) return i; }
			return 0;
		}
		String key() { return model + "/" + animation + "/" + frame + "/" + pose.key(); }
	}

	/**
	 * Zulrah (NPC 2042, serpentine form): mesh 14408 posed at frame 0 of idle sequence 5070, the identifiers the Phase I
	 * and II studies verified against the cache and the pinned client. Only the main connected body is framed.
	 */
	static final Actor ZULRAH = new Actor("Zulrah, serpentine form", 14408, 5070, 0, new MeshPortrait.Pose(232, 17, 150, true, 0.7),
		5, 4, 4, 4, 5, 5, 5, 4, 4); // sequence 5070

	static Stagecraft stagecraft(Mode mode, String encounterKey) {
		if (mode == Mode.SIGNED_OUT) return new Stagecraft(Landscape.Biome.NIGHT, null);
		if (mode == Mode.ENCOUNTER && "zulrah".equals(encounterKey)) return new Stagecraft(Landscape.Biome.ZUL_ANDRA, ZULRAH);
		return new Stagecraft(Landscape.Biome.DUSK, null);
	}

	final Mode mode;
	final Stagecraft stage;
	/** Hero copy: small-caps kind line, the name, and the live status sentence. */
	final String kicker, title, status;
	final StatusTone tone;
	/** When the status is "N ago", the instant it counts from (the page re-renders only that line). */
	final Instant statusSince;
	final String statusPrefix;
	/** A native item sprite to show as the activity's emblem (0: none). */
	final int emblemItem;
	final String sourceTag;
	final String sessionHeading;
	final List<Stat> stats;
	final List<Row> session;
	final List<Section> sections;
	final List<Token> loot, supplies;
	final String lootHeading, suppliesHeading;
	final List<ObjectiveProgress> goals;
	final boolean canCreateGoal;
	final String goalActivity, goalNote;
	final Insight insight;
	final List<String> notes, details;
	final String encounterKey;

	enum StatusTone { LIVE, WAITING, OFF }

	private LivingModel(Builder b) {
		mode = b.mode;
		encounterKey = b.encounterKey;
		stage = stagecraft(b.mode, b.encounterKey);
		kicker = b.kicker; title = b.title; status = b.status; tone = b.tone; statusSince = b.statusSince; statusPrefix = b.statusPrefix;
		emblemItem = b.emblemItem; sourceTag = b.sourceTag; sessionHeading = b.sessionHeading;
		stats = List.copyOf(b.stats); session = List.copyOf(b.session); sections = List.copyOf(b.sections);
		loot = List.copyOf(b.loot); supplies = List.copyOf(b.supplies); lootHeading = b.lootHeading; suppliesHeading = b.suppliesHeading;
		goals = List.copyOf(b.goals); canCreateGoal = b.canCreateGoal; goalActivity = b.goalActivity; goalNote = b.goalNote;
		insight = b.insight; notes = List.copyOf(b.notes); details = List.copyOf(b.details);
	}

	/** Everything the model reads. Built by the page on the EDT; immutable inputs only. */
	static final class Inputs {
		FixtureSnapshot snapshot;
		Registry registry;
		ActivityModelView activity;
		ActivityFeed.View view;
		Instant now;
		List<ObjectiveProgress> goals = List.of();
		/** Objectives for an encounter key (the board's own relevance rule). */
		java.util.function.Function<String, List<ObjectiveProgress>> goalsFor = k -> List.of();
		java.util.function.Predicate<String> canCreateGoalFor = k -> false;
		java.util.function.Function<String, Optional<DropOdds.Result>> dropOdds = k -> Optional.empty();
		IntFunction<Evidence<Boolean>> collection = id -> Evidence.unknown();
		String dataDetails = "";
		String artProvenance = "";
	}

	/** A demo scope whose private review inputs are not installed: labelled, empty, never live. */
	static LivingModel previewUnavailable(String details) {
		Builder b = new Builder();
		b.mode = Mode.PREVIEW;
		b.sourceTag = "Simulated";
		b.sessionHeading = "Preview";
		b.kicker = "Current activity · demo";
		b.title = "Preview unavailable";
		b.status = "Simulated review inputs are not installed";
		b.tone = StatusTone.OFF;
		b.notes.add("Demo accounts show simulated review data only. Nothing here is read from a game account.");
		b.details.add(details);
		return b.build();
	}

	static LivingModel of(Inputs in) {
		Builder b = new Builder();
		FixtureSnapshot s = in.snapshot;
		boolean live = s.scope().live();
		b.sourceTag = live ? "Live" : "Simulated";
		if (!s.scope().signedIn()) return b.signedOut(in).build();
		Optional<EncounterEvidence> enc = live ? EncounterEvidence.latest(s, in.registry) : Optional.empty();
		ActivityFeed.View v = in.view != null && in.view.account.equals(s.scope().account()) ? in.view : null;
		if (live && v != null && v.active) return b.activity(in).build();
		if (enc.isPresent() && enc.get().recent(in.now)) return b.encounter(in, enc.get()).build();
		if (live && v != null) return b.activity(in).build();
		if (!live) return b.preview(in).build();
		return b.idle(in, enc.orElse(null)).build();
	}

	// ------------------------------------------------------------------ builder

	private static final class Builder {
		Mode mode;
		String encounterKey, kicker = "", title = "", status = "", statusPrefix, sourceTag = "Live", sessionHeading = "This session";
		StatusTone tone = StatusTone.OFF;
		Instant statusSince;
		int emblemItem;
		final List<Stat> stats = new ArrayList<>();
		final List<Row> session = new ArrayList<>();
		final List<Section> sections = new ArrayList<>();
		List<Token> loot = List.of(), supplies = List.of();
		String lootHeading = "Loot this login", suppliesHeading = "Supplies used this login";
		List<ObjectiveProgress> goals = List.of();
		boolean canCreateGoal;
		String goalActivity, goalNote;
		Insight insight;
		final List<String> notes = new ArrayList<>(), details = new ArrayList<>();

		LivingModel build() { return new LivingModel(this); }

		Builder signedOut(Inputs in) {
			mode = Mode.SIGNED_OUT;
			sourceTag = null;
			sessionHeading = "Signed out";
			kicker = "Current activity";
			title = "Logged out";
			status = "Sign in to see this account's activity";
			tone = StatusTone.OFF;
			notes.add("No account data is shown while signed out. Session values return with the next login of the same account.");
			details.add(in.dataDetails);
			return this;
		}

		Builder encounter(Inputs in, EncounterEvidence e) {
			mode = Mode.ENCOUNTER;
			encounterKey = e.key;
			kicker = "Boss" + ("zulrah".equals(e.key) ? " · Zul-Andra" : "");
			title = e.name;
			tone = StatusTone.LIVE;
			statusSince = e.last;
			statusPrefix = e.lastWasKill ? "Last kill recorded" : "Kill count read";
			status = statusPrefix + " " + ago(e.since(in.now)) + " ago";
			sessionHeading = "This login";
			stats.add(new Stat(e.sessionKills == null ? null : number(e.sessionKills), "Kills",
				e.sessionKills != null && e.sessionKills == 0 ? "This login · from next kill" : "This login"));
			stats.add(new Stat(kc(e.lifetimeKc), "KC", kcQuality(e.lifetimeKc, in.now)));
			stats.add(new Stat(e.loginElapsed == null ? null : hours(e.loginElapsed), "Logged in", null));
			if (e.lootCompletions != null) session.add(new Row("Loot drops recorded", number(e.lootCompletions)));
			loot = tokens(e.loot, 6);
			lootHeading = e.name + " loot this login";
			supplies = tokens(e.supplies, 6);
			goals = in.goalsFor.apply(e.key);
			canCreateGoal = in.canCreateGoalFor.test(e.key);
			goalActivity = e.key;
			goalNote = goals.isEmpty() ? canCreateGoal ? "No goal tracked for " + e.name + "." : null : "Progress counts verified kills only.";
			Optional<DropOdds.Result> odds = in.dropOdds.apply(e.key);
			odds.ifPresent(r -> {
				List<Token> collection = new ArrayList<>();
				int known = 0, have = 0;
				for (int i = 0; i < r.includedItemIds.size() && i < r.includedDrops.size(); i++) {
					int id = r.includedItemIds.get(i);
					Evidence<Boolean> st = in.collection.apply(id);
					Boolean got = st.hasValue() ? st.value() : null;
					if (got != null) { known++; if (got) have++; }
					collection.add(new Token(id, r.includedDrops.get(i), 1, got));
				}
				String label = known == collection.size() && !collection.isEmpty() ? "Collection log " + have + " / " + collection.size()
					: known == 0 ? "Collection log not synced" : "Collection log " + have + " of " + known + " known";
				int space = r.byKc.indexOf(' ');
				String chance = space > 0 ? r.byKc.substring(0, space) : r.byKc;
				insight = new Insight("At least one rare by now", chance,
					"Chance of at least one of " + e.name + "'s " + r.includedDrops.size() + " rare drops " + (space > 0 ? r.byKc.substring(space + 1) : "")
						+ ". TPT drop model from Wiki rates; your official KC.", collection, label);
			});
			if (e.sessionKills != null && e.sessionKills == 0)
				notes.add("The first kill-count message of a login sets the baseline. Kills count from the next one.");
			details.add("Encounter shown from TPT's own evidence: verified kill-count messages, RuneLite Loot Tracker and the login supply ledger. "
				+ "It is shown as recent for " + EncounterEvidence.RECENT.toMinutes() + " minutes after the last verified evidence; location, combat and intent are not read.");
			details.add("Supplies are counted for the whole login and are not attributed to one boss.");
			details.add(in.dataDetails);
			if (!in.artProvenance.isEmpty()) details.add(in.artProvenance);
			return this;
		}

		Builder activity(Inputs in) {
			ActivityModelView a = in.activity;
			ActivityFeed.View v = in.view;
			mode = Mode.ACTIVITY;
			encounterKey = null;
			kicker = v.active ? "Activity" : "Activity · paused";
			title = a.title();
			status = a.status();
			tone = a.active() ? StatusTone.LIVE : StatusTone.WAITING;
			emblemItem = v.iconItemId > 0 ? v.iconItemId : 0;
			sessionHeading = a.heading();
			for (ActivityModelView.LineView l : a.lines()) session.add(new Row(l.label().trim(), l.value() == null ? null : l.value(), 0, l.label().startsWith("  ")));
			for (ActivityModelView.SectionView sec : a.sections())
				sections.add(new Section(sec.id(), sec.heading(), rows(sec.lines()), sec.note()));
			List<Token> observed = new ArrayList<>();
			for (ActivityFeed.Row r : v.observedLoot) observed.add(new Token(r.itemId, r.label, parse(r.value), null));
			loot = observed;
			lootHeading = "Observed loot";
			goals = in.goals;
			canCreateGoal = in.canCreateGoalFor.test(a.activityId());
			goalActivity = a.activityId();
			goalNote = goals.isEmpty() ? null : ActivityModelView.objectivesNote(goals);
			notes.addAll(a.notes());
			details.add(in.dataDetails);
			details.addAll(a.details());
			return this;
		}

		Builder idle(Inputs in, EncounterEvidence earlier) {
			mode = Mode.IDLE;
			kicker = "Current activity";
			title = "Waiting for activity";
			status = "No supported activity right now";
			tone = StatusTone.WAITING;
			sessionHeading = "This login";
			if (earlier != null) {
				stats.add(new Stat(earlier.sessionKills == null ? null : number(earlier.sessionKills), earlier.name + " kills", "This login"));
				stats.add(new Stat(kc(earlier.lifetimeKc), "KC", kcQuality(earlier.lifetimeKc, in.now)));
				stats.add(new Stat(earlier.loginElapsed == null ? null : hours(earlier.loginElapsed), "Logged in", null));
				session.add(new Row("Last " + earlier.name + " evidence", ago(earlier.since(in.now)) + " ago"));
				supplies = tokens(earlier.supplies, 6);
			}
			goals = in.goals;
			notes.add("Supported activities and verified boss kills appear here as they happen. Nothing is inferred while you are idle.");
			details.add(in.dataDetails);
			return this;
		}

		Builder preview(Inputs in) {
			ActivityModelView a = in.activity;
			mode = Mode.PREVIEW;
			kicker = a.kind();
			title = a.title();
			status = a.status();
			tone = a.active() ? StatusTone.LIVE : a.unavailable() ? StatusTone.OFF : StatusTone.WAITING;
			sessionHeading = a.heading();
			for (ActivityModelView.MetricView m : a.metrics()) stats.add(new Stat(m.value() == null ? null : number(m.value()), m.label(), m.quality()));
			for (ActivityModelView.LineView l : a.lines()) session.add(new Row(l.label(), l.value()));
			notes.addAll(a.notes());
			if (a.coverage() != null) notes.add(a.coverage());
			details.add(in.dataDetails);
			return this;
		}
	}

	// ------------------------------------------------------------------ formatting

	static List<Row> rows(List<ActivityModelView.LineView> lines) {
		List<Row> out = new ArrayList<>();
		for (ActivityModelView.LineView l : lines) out.add(new Row(l.label(), l.value()));
		return out;
	}

	static List<Token> tokens(List<EncounterEvidence.Item> items, int max) {
		List<Token> out = new ArrayList<>();
		for (EncounterEvidence.Item i : items) { if (out.size() == max) break; out.add(new Token(i.id, i.name, i.quantity, null)); }
		return Collections.unmodifiableList(out);
	}

	static String kc(Evidence<Integer> e) { return e.hasValue() ? number(e.value()) : null; }

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.UK).withZone(ZoneId.systemDefault());

	static String kcQuality(Evidence<Integer> e, Instant now) {
		if (e.status() == EvidenceStatus.STALE) return "Lifetime · saved " + DAY.format(e.observedAt());
		if (!e.hasValue()) return "Not read yet";
		return "Lifetime";
	}

	/** "1h 02m" or "41m": a stat-sized duration. */
	static String hours(Duration d) {
		long m = Math.max(0, d.getSeconds()) / 60;
		return m >= 60 ? m / 60 + "h " + String.format(Locale.ROOT, "%02d", m % 60) + "m" : m + "m";
	}

	static String number(long n) { return String.format(Locale.US, "%,d", n); }

	static long parse(String s) {
		try { return Long.parseLong(s.replaceAll("[^0-9]", "")); } catch (NumberFormatException ex) { return 0; }
	}

	/** "42s", "3m 05s", "1h 02m". */
	static String ago(Duration d) {
		long s = Math.max(0, d.getSeconds());
		if (s < 60) return s + "s";
		if (s < 3600) return s / 60 + "m " + String.format(Locale.ROOT, "%02d", s % 60) + "s";
		return s / 3600 + "h " + String.format(Locale.ROOT, "%02d", s % 3600 / 60) + "m";
	}

	/** "1:02:03" or "31:00". */
	static String clock(Duration d) {
		long s = Math.max(0, d.getSeconds());
		long h = s / 3600, m = s % 3600 / 60, sec = s % 60;
		return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) : String.format(Locale.ROOT, "%d:%02d", m, sec);
	}
}
