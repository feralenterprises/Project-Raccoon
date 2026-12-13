package com.feralenterprises.raccoon.playtest.r02.objective;

import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.EvidenceStatus;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** A numeric goal's evidence checkpoint. Login totals are cumulative within a producer-owned login UUID. */
public final class PersonalGoal {
	public enum Scope { PERSISTENT, LOGIN_SESSION }

	public enum Metric {
		RAEUN_TREASURE("Sunken treasure", "Ræun reward chest"),
		RAEUN_LAPS("Prison of Ræun laps", "Ræun activity tracker"),
		BOSS_KILLS("Boss kills", "Game chat count increments"),
		XP_GAIN("Experience gained", "Verified login XP"),
		SKILL_LEVEL("Skill level", "Live skill XP");

		public final String label, source;

		Metric(String label, String source) {
			this.label = label;
			this.source = source;
		}
	}

	public final Scope scope;
	public final Metric metric;
	public final String loginId;
	public final Instant loginStarted, verifiedAt;
	/** The source counter already processed. A negative value means the continuation baseline is pending. */
	public final long cursor, initial;
	/** The actual verified result, including any amount above the target. A negative value means evidence is missing. */
	public final long progress;

	PersonalGoal(Scope scope, Metric metric, String loginId, Instant loginStarted, long cursor, long initial,
			long progress, Instant verifiedAt) {
		this.scope = Objects.requireNonNull(scope);
		this.metric = Objects.requireNonNull(metric);
		this.loginId = loginId;
		this.loginStarted = loginStarted;
		this.cursor = cursor;
		this.initial = initial;
		this.progress = progress;
		this.verifiedAt = verifiedAt;
		if ((loginId == null) != (loginStarted == null) || cursor < -1 || initial < -1 || progress < -1
			|| (scope == Scope.LOGIN_SESSION && loginId == null))
			throw new IllegalArgumentException("goal checkpoint");
	}

	static PersonalGoal start(Scope scope, Metric metric, String key, FixtureSnapshot snapshot) {
		ArchiveRecord login = login(snapshot);
		if (scope == Scope.LOGIN_SESSION && login == null) throw new IllegalArgumentException("login session unavailable");
		Reading reading = read(metric, key, snapshot);
		long baseline = reading != null ? reading.value : login != null && metric != Metric.SKILL_LEVEL ? 0 : -1;
		long progress = metric == Metric.SKILL_LEVEL ? baseline : baseline < 0 ? -1 : 0;
		return new PersonalGoal(scope, metric, login == null ? null : login.id(), login == null ? null : login.started(),
			baseline, baseline, progress, reading == null ? null : reading.at);
	}

	PersonalGoal rebase(String key, FixtureSnapshot snapshot) {
		ArchiveRecord login = login(snapshot);
		Reading reading = read(metric, key, snapshot);
		long baseline = reading != null ? reading.value : login != null && metric != Metric.SKILL_LEVEL ? 0 : -1;
		return new PersonalGoal(scope, metric, login == null ? loginId : login.id(), login == null ? loginStarted : login.started(),
			baseline, initial, progress, verifiedAt);
	}

	PersonalGoal observe(String key, FixtureSnapshot snapshot, Instant activeSince) {
		Reading reading = read(metric, key, snapshot);
		if (reading == null) return this;
		ArchiveRecord login = login(snapshot);
		if (metric == Metric.SKILL_LEVEL) {
			if (reading.value <= progress) return this;
			return new PersonalGoal(scope, metric, loginId, loginStarted, cursor, initial, reading.value, reading.at);
		}
		if (login.id().equals(loginId)) {
			if (reading.value <= cursor) return this;
			long increment = cursor < 0 || reading.at.isBefore(activeSince) ? 0 : reading.value - cursor;
			return updated(login, reading, increment);
		}
		if (scope == Scope.LOGIN_SESSION || (loginStarted != null && !login.started().isAfter(loginStarted))) return this;
		long increment = login.started().isAfter(activeSince) ? reading.value : 0;
		return updated(login, reading, increment);
	}

	private PersonalGoal updated(ArchiveRecord login, Reading reading, long increment) {
		long before = Math.max(0, progress);
		long next = increment > Long.MAX_VALUE - before ? Long.MAX_VALUE : before + increment;
		return new PersonalGoal(scope, metric, login.id(), login.started(), reading.value, initial, next, reading.at);
	}

	PersonalGoal reconcileLogin(String key, FixtureSnapshot snapshot, Instant activeSince) {
		if (metric == Metric.SKILL_LEVEL || loginId == null || cursor < 0
			|| snapshot.archiveAvailable().status() != EvidenceStatus.VERIFIED) return this;
		ArchiveRecord active = login(snapshot);
		if (active != null && active.id().equals(loginId)) return this;
		for (ArchiveRecord record : snapshot.archive()) {
			if (!record.id().equals(loginId) || !record.started().equals(loginStarted) || record.goalCounters() == null) continue;
			Reading reading = readLogin(metric, key, record);
			if (reading != null && reading.value > cursor && !reading.at.isBefore(activeSince))
				return updated(record, reading, reading.value - cursor);
			break;
		}
		return this;
	}

	boolean ended(FixtureSnapshot snapshot) {
		ArchiveRecord login = login(snapshot);
		return scope == Scope.LOGIN_SESSION && login != null && !login.id().equals(loginId)
			&& login.started().isAfter(loginStarted);
	}

	static ArchiveRecord login(FixtureSnapshot snapshot) {
		ArchiveRecord login = snapshot.currentLogin().orElse(null);
		return snapshot.scope().live() && login != null && login.goalCounters() != null ? login : null;
	}

	static Reading read(Metric metric, String key, FixtureSnapshot snapshot) {
		if (!snapshot.scope().live()) return null;
		if (metric == Metric.SKILL_LEVEL) {
			Evidence<Long> xp = snapshot.skill(key).exactXp();
			return xp.status() == EvidenceStatus.VERIFIED && xp.value() >= 0 ? new Reading(xp.value(), xp.observedAt()) : null;
		}
		ArchiveRecord login = login(snapshot);
		return login == null ? null : readLogin(metric, key, login);
	}

	private static Reading readLogin(Metric metric, String key, ArchiveRecord login) {
		ArchiveRecord.GoalCounters counters = login.goalCounters();
		Long value;
		String metricKey;
		switch (metric) {
			case RAEUN_TREASURE:
				value = counters.raeunObserved ? counters.sunkenTreasure : null;
				metricKey = "raeun:treasure";
				break;
			case RAEUN_LAPS:
				value = counters.raeunObserved ? counters.raeunLaps : null;
				metricKey = "raeun:laps";
				break;
			case BOSS_KILLS:
				value = login.bossKills().get(key);
				metricKey = "kill:" + key;
				break;
			case XP_GAIN:
				value = skillXp(login.xpBySkill(), key);
				metricKey = "xp:" + key;
				break;
			default:
				throw new IllegalArgumentException("metric " + metric);
		}
		return value == null || value < 0 ? null : new Reading(value, counters.metricTime(metricKey));
	}

	private static Long skillXp(Map<String, Long> readings, String key) {
		for (Map.Entry<String, Long> entry : readings.entrySet())
			if (key.equals(entry.getKey().toLowerCase(Locale.ROOT))) return entry.getValue();
		return null;
	}

	static final class Reading {
		final long value;
		final Instant at;

		Reading(long value, Instant at) {
			this.value = value;
			this.at = at;
		}
	}

	@Override public boolean equals(Object other) {
		if (!(other instanceof PersonalGoal)) return false;
		PersonalGoal goal = (PersonalGoal) other;
		return scope == goal.scope && metric == goal.metric && cursor == goal.cursor && initial == goal.initial
			&& progress == goal.progress && Objects.equals(loginId, goal.loginId)
			&& Objects.equals(loginStarted, goal.loginStarted) && Objects.equals(verifiedAt, goal.verifiedAt);
	}

	@Override public int hashCode() {
		return Objects.hash(scope, metric, loginId, loginStarted, cursor, initial, progress, verifiedAt);
	}
}
