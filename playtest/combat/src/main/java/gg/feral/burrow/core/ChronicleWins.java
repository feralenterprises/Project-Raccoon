package gg.feral.burrow.core;

import gg.feral.burrow.core.CompletedSessionHistory.Summary;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Stream;

/** Significance and attribution for an authenticated account's observed history. */
public final class ChronicleWins {
    private ChronicleWins() {}

    public enum Kind {
        UNLOCK(70), GRANDMASTER_CA(64), MASTER_CA(63), ELITE_CA(62), HARD_CA(61),
        EXCEPTIONAL_DROP(51), RARE_DROP(50),
        FIRST_KILL(40), KC_MILESTONE(39), GOAL(35), PERSONAL_BEST(30);
        final int significance;
        Kind(int significance) { this.significance = significance; }
    }

    /** The key identifies the accomplishment. Sources identify the exact journal records that witnessed it. */
    public static final class Win {
	private final String key;
	private final Kind kind;
	private final long at;
	private final String title;
	private final String activity;
	private final String why;
	private final int itemId;
	private final String loginId;
	private final String tripId;
	public String key() { return key; }
	public Kind kind() { return kind; }
	public long at() { return at; }
	public String title() { return title; }
	public String activity() { return activity; }
	public String why() { return why; }
	public int itemId() { return itemId; }
	public String loginId() { return loginId; }
	public String tripId() { return tripId; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Win)) return false;
		Win o = (Win) other;
		return java.util.Objects.equals(key, o.key) && java.util.Objects.equals(kind, o.kind) && at == o.at && java.util.Objects.equals(title, o.title) && java.util.Objects.equals(activity, o.activity) && java.util.Objects.equals(why, o.why) && itemId == o.itemId && java.util.Objects.equals(loginId, o.loginId) && java.util.Objects.equals(tripId, o.tripId);
	}
	@Override public int hashCode() { return java.util.Objects.hash(key, kind, at, title, activity, why, itemId, loginId, tripId); }
	@Override public String toString() { return "Win[" + "key=" + key + ", " + "kind=" + kind + ", " + "at=" + at + ", " + "title=" + title + ", " + "activity=" + activity + ", " + "why=" + why + ", " + "itemId=" + itemId + ", " + "loginId=" + loginId + ", " + "tripId=" + tripId + "]"; }

        public Win(String key, Kind kind, long at, String title, String activity, String why, int itemId, String loginId, String tripId) {
            Objects.requireNonNull(kind);
            for (String field : List.of(key, title, activity, why, loginId, tripId))
                Objects.requireNonNull(field);
            if (key.isBlank() || title.isBlank() || at <= 0 || itemId < 0)
                throw new IllegalArgumentException("Invalid accomplishment");
		this.key = key;
		this.kind = kind;
		this.at = at;
		this.title = title;
		this.activity = activity;
		this.why = why;
		this.itemId = itemId;
		this.loginId = loginId;
		this.tripId = tripId;
	}
    }

    public static final class Session {
	private final Summary record;
	private final String activity;
	private final List<Win> wins;
	private final String why;
	public Summary record() { return record; }
	public String activity() { return activity; }
	public List<Win> wins() { return wins; }
	public String why() { return why; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Session)) return false;
		Session o = (Session) other;
		return java.util.Objects.equals(record, o.record) && java.util.Objects.equals(activity, o.activity) && java.util.Objects.equals(wins, o.wins) && java.util.Objects.equals(why, o.why);
	}
	@Override public int hashCode() { return java.util.Objects.hash(record, activity, wins, why); }
	@Override public String toString() { return "Session[" + "record=" + record + ", " + "activity=" + activity + ", " + "wins=" + wins + ", " + "why=" + why + "]"; }

        public Session(Summary record, String activity, List<Win> wins, String why) { wins = List.copyOf(wins);
		this.record = record;
		this.activity = activity;
		this.wins = wins;
		this.why = why;
	}
    }

    public static final class View {
	private final LocalDate week;
	private final ZoneId zone;
	private final List<Win> weekly;
	private final Session best;
	private final Win home;
	private final boolean pinned;
	private final boolean historyAvailable;
	private final boolean partial;
	private final Map<String, Summary> sources;
	private final Map<String, List<Win>> sessionWins;
	public LocalDate week() { return week; }
	public ZoneId zone() { return zone; }
	public List<Win> weekly() { return weekly; }
	public Session best() { return best; }
	public Win home() { return home; }
	public boolean pinned() { return pinned; }
	public boolean historyAvailable() { return historyAvailable; }
	public boolean partial() { return partial; }
	public Map<String, Summary> sources() { return sources; }
	public Map<String, List<Win>> sessionWins() { return sessionWins; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof View)) return false;
		View o = (View) other;
		return java.util.Objects.equals(week, o.week) && java.util.Objects.equals(zone, o.zone) && java.util.Objects.equals(weekly, o.weekly) && java.util.Objects.equals(best, o.best) && java.util.Objects.equals(home, o.home) && pinned == o.pinned && historyAvailable == o.historyAvailable && partial == o.partial && java.util.Objects.equals(sources, o.sources) && java.util.Objects.equals(sessionWins, o.sessionWins);
	}
	@Override public int hashCode() { return java.util.Objects.hash(week, zone, weekly, best, home, pinned, historyAvailable, partial, sources, sessionWins); }
	@Override public String toString() { return "View[" + "week=" + week + ", " + "zone=" + zone + ", " + "weekly=" + weekly + ", " + "best=" + best + ", " + "home=" + home + ", " + "pinned=" + pinned + ", " + "historyAvailable=" + historyAvailable + ", " + "partial=" + partial + ", " + "sources=" + sources + ", " + "sessionWins=" + sessionWins + "]"; }

        public View(LocalDate week, ZoneId zone, List<Win> weekly, Session best, Win home, boolean pinned, boolean historyAvailable, boolean partial, Map<String, Summary> sources, Map<String, List<Win>> sessionWins) {
            weekly = List.copyOf(weekly);
            sources = Map.copyOf(sources);
            sessionWins = Map.copyOf(sessionWins);
		this.week = week;
		this.zone = zone;
		this.weekly = weekly;
		this.best = best;
		this.home = home;
		this.pinned = pinned;
		this.historyAvailable = historyAvailable;
		this.partial = partial;
		this.sources = sources;
		this.sessionWins = sessionWins;
	}
    }

    private static final Comparator<Win> BY_SIGNIFICANCE = Comparator
        .comparingInt((Win win) -> win.kind().significance).reversed()
        .thenComparing(Comparator.comparingLong(Win::at).reversed())
        .thenComparing(Win::key).thenComparing(Win::loginId).thenComparing(Win::tripId);

    public static Win achievement(CombatTaskGuide.Task task, long at, String login) {
        Kind kind = gg.feral.burrow.Java11Compat.on(task.tier(), __sel11 -> { switch (__sel11) {
case "Grandmaster": return Kind.GRANDMASTER_CA;
case "Master": return Kind.MASTER_CA;
case "Elite": return Kind.ELITE_CA;
case "Hard": return Kind.HARD_CA;
default: return null;
} });
        if (kind == null) return null;
        return new Win("ca/" + task.name(), kind, at, task.name(), task.boss(),
            "Completed a " + task.tier() + " Combat Achievement.", 0, login, "");
    }

    /** Only exact item IDs on the encounter's sourced notable-reward table qualify. */
    public static Win reward(int item, String boss, long at, String login, String trip, boolean iron) {
        if (boss == null) return null;
        var encounter = RareDropTable.encounter(boss).or(() -> RareDropTable.nonOutfitterEncounter(boss)).orElse(null);
        if (encounter == null) return null;
        var drop = encounter.drops().stream().filter(d -> d.itemId() == item).findFirst().orElse(null);
        if (drop == null) return null;
        // Use any-set rarity for duplicate-protected rewards. Barrows' item odds
        // describe a specific named piece, while a regular Barrows unique is more frequent.
        double chance = "Barrows".equals(boss) ? 1.0 / 15.01
            : encounter.setTableChance() > 0 ? encounter.setTableChance() : RareDropRowOdds.perKill(drop);
        boolean important = item == 25859; // Enhanced crystal weapon seed, also relevant to Iron account progression.
        if (!important && chance > 1.0 / 56) return null;
        Kind kind = chance <= 1.0 / 256 || important ? Kind.EXCEPTIONAL_DROP : Kind.RARE_DROP;
        String why = important && iron ? "A weapon component you earned on your Iron account. It can be used to make a Bow of faerdhinen."
            : "A rare reward from " + boss + ".";
        return new Win("item/" + item, kind, at, drop.name(), boss, why, item, login, trip);
    }

    /** Recorded KC events prove both the absolute count and a contemporaneous boss defeat. */
    public static Win tripWin(BossTripLedger.Event event, boolean iron) {
        if (event.eventId().startsWith("temporary/")) return null;
        if (event.kind() == BossTripLedger.Kind.LOOT && !event.tripId().isBlank())
            return reward(event.itemId(), event.boss(), event.atMillis(), event.loginEpoch(), event.tripId(), iron);
        if (event.kind() != BossTripLedger.Kind.VERIFIED_KILL || event.quantity() != 1
            || !event.source().equals("VERIFIED game KC message and contemporaneous boss defeat")) return null;
        String prefix = "kc/" + event.boss() + "/";
        if (!event.eventId().startsWith(prefix)) return null;
        String count = event.eventId().substring(prefix.length());
        long kc;
        try { kc = Long.parseLong(count); }
        catch (NumberFormatException invalid) { return null; }
        if (!majorKc(kc)) return null;
        Kind kind = kc == 1 ? Kind.FIRST_KILL : Kind.KC_MILESTONE;
        return new Win(event.eventId(), kind, event.atMillis(),
            kc == 1 ? "First " + event.boss() + " kill" : String.format(Locale.US, "%,d %s kills", kc, event.boss()),
            event.boss(), kc == 1 ? "The game confirmed kill count 1 alongside a recorded boss defeat."
                : "Reached a major total kill-count milestone confirmed by the game.",
            0, event.loginEpoch(), event.tripId());
    }

    public static boolean majorKc(long count) {
        return count == 1 || count == 50 || count == 100 || count == 250 || count == 500
            || (count > 0 && count % 1000 == 0);
    }

    /** An unlock or real skill level confirmed on the account, with no recorded earning date.
     * A profile observation is historical account truth, never evidence that it was earned this week. */
    public static final class AccountMilestone {
	private final String key;
	private final Kind kind;
	private final String title;
	private final String activity;
	private final String why;
	public AccountMilestone(String key, Kind kind, String title, String activity, String why) {
		this.key = key;
		this.kind = kind;
		this.title = title;
		this.activity = activity;
		this.why = why;
	}
	public String key() { return key; }
	public Kind kind() { return kind; }
	public String title() { return title; }
	public String activity() { return activity; }
	public String why() { return why; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof AccountMilestone)) return false;
		AccountMilestone o = (AccountMilestone) other;
		return java.util.Objects.equals(key, o.key) && java.util.Objects.equals(kind, o.kind) && java.util.Objects.equals(title, o.title) && java.util.Objects.equals(activity, o.activity) && java.util.Objects.equals(why, o.why);
	}
	@Override public int hashCode() { return java.util.Objects.hash(key, kind, title, activity, why); }
	@Override public String toString() { return "AccountMilestone[" + "key=" + key + ", " + "kind=" + kind + ", " + "title=" + title + ", " + "activity=" + activity + ", " + "why=" + why + "]"; }
}

    private static final Comparator<Win> BY_HOME_SIGNIFICANCE = Comparator
        .comparingInt((Win win) -> win.key().startsWith("skill/99/") ? 60 : win.kind().significance).reversed()
        .thenComparing(BY_SIGNIFICANCE);

    /** The week is local Monday through Sunday. Best Session considers logins completed in that week. */
    public static View project(List<Summary> completed, Summary live, List<Win> evidence, String pin,
                               boolean available, boolean partial, long now, ZoneId zone) {
        return project(completed, live, evidence, pin, available, partial, now, zone, List.of());
    }

    public static View project(List<Summary> completed, Summary live, List<Win> evidence, String pin,
                               boolean available, boolean partial, long now, ZoneId zone,
                               List<AccountMilestone> milestones) {
        LocalDate week = WeeklyProgress.weekStart(now, zone);
        long start = week.atStartOfDay(zone).toInstant().toEpochMilli();
        long next = week.plusWeeks(1).atStartOfDay(zone).toInstant().toEpochMilli();
        completed = completed.stream()
            .filter(s -> CompletedSessionHistory.CONFIRMED_LOGOUT.equals(s.terminal()) && s.endMillis() <= now)
            .sorted(Comparator.comparingLong(Summary::endMillis).reversed().thenComparing(Summary::loginId)).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
        Map<String, Summary> sources = new LinkedHashMap<>();
        completed.forEach(s -> sources.put(s.loginId(), s));
        if (live != null) sources.put(live.loginId(), live);

        // The same loot can appear in both recordings. Prefer the witnessed trip when available.
        Map<String, Win> byObservation = new HashMap<>();
        Stream.concat(evidence.stream(), sources.values().stream().flatMap(s -> s.activity().wins().stream()))
            .filter(win -> win.at() <= now)
            // A discovery/import timestamp cannot be used to move an older session's win into
            // the current week. This also protects against mismatched saved weekly evidence.
            .filter(win -> {
                Summary source = sources.get(win.loginId());
                return source == null || (win.at() >= source.startMillis() && win.at() <= source.endMillis());
            })
            .forEach(win -> byObservation.merge(win.loginId() + "/" + win.key() + "/"
                    + WeeklyProgress.weekStart(win.at(), zone), win, ChronicleWins::preferredSource));
        List<Win> recorded = byObservation.values().stream().sorted(BY_SIGNIFICANCE).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
        List<Win> current = recorded.stream().filter(w -> w.at() >= start && w.at() < next).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
        // Select by significance, then show the selected highlights in chronological order.
        List<Win> highlights = distinct(current).stream().limit(3)
            .sorted(Comparator.comparingLong(Win::at).reversed().thenComparing(Win::key)).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
        var bySession = current.stream().collect(java.util.stream.Collectors.groupingBy(Win::loginId));
        Session best = completed.stream().filter(s -> s.endMillis() >= start && s.endMillis() < next && s.endMillis() <= now)
            .map(s -> session(s, distinct(bySession.getOrDefault(s.loginId(), List.of()))))
            .filter(s -> !s.wins().isEmpty() || s.record().totalVerifiedKc() > 0
                || s.record().totalXp() > 0 || !s.record().drops().isEmpty())
            .min(BEST_SESSION).orElse(null);

        // Home is a *this-week* achievement, not an all-time account profile.
        // Syncing a finished quest or level 99 supplies no earning date; do not use now.
        // Historical source records and pinned preferences remain preserved on disk.
        Win pinned = pin == null ? null : current.stream()
            .filter(w -> pin.equals(pinKey(w)) && sources.containsKey(w.loginId())
                && CompletedSessionHistory.CONFIRMED_LOGOUT.equals(sources.get(w.loginId()).terminal())).findFirst().orElse(null);
        Win home = pinned;
        if (home == null) {
            home = current.stream().min(BY_HOME_SIGNIFICANCE)
                .orElseGet(() -> strongestRecordedKillSession(sources.values().stream()
                    .filter(s -> s.endMillis() >= start && s.endMillis() < next && s.endMillis() <= now)
                    .collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList))));
        }
        Map<String, List<Win>> sessionWins = new HashMap<>();
        recorded.stream().filter(w -> sources.containsKey(w.loginId()))
            .collect(java.util.stream.Collectors.groupingBy(Win::loginId))
            .forEach((id, wins) -> sessionWins.put(id, distinct(wins)));
        boolean olderCoverage = completed.stream().anyMatch(s -> s.endMillis() >= start && s.schema() < 3);
        return new View(week, zone, highlights, best, home, pinned != null, available, partial || olderCoverage, sources, sessionWins);
    }

    private static Win strongestRecordedKillSession(Collection<Summary> sessions) {
        Win strongest = null;
        long mostKills = 0;
        for (var record : sessions) {
            if (record.kcFeed() != CompletedSessionHistory.FeedState.OBSERVED) continue;
            for (var boss : new TreeMap<>(record.verifiedKcByBoss()).entrySet()) {
                long kills = boss.getValue();
                if (kills <= mostKills) continue;
                mostKills = kills;
                strongest = new Win("session/boss/" + boss.getKey(), Kind.GOAL, record.endMillis(),
                    String.format(Locale.US, "%,d %s %s in one session", kills, boss.getKey(), kills == 1 ? "kill" : "kills"),
                    boss.getKey(), "Your highest single-session boss count in the available records.",
                    0, record.loginId(), "");
            }
        }
        return strongest;
    }

    public static String pinKey(Win win) { return win.loginId() + "/" + win.key(); }

    private static Win preferredSource(Win a, Win b) {
        if (a.tripId().isEmpty() != b.tripId().isEmpty()) return a.tripId().isEmpty() ? b : a;
        return BY_SIGNIFICANCE.compare(a, b) <= 0 ? a : b;
    }

    private static List<Win> distinct(List<Win> wins) {
        Set<String> seen = new HashSet<>();
        return wins.stream().filter(w -> seen.add(w.kind() == Kind.PERSONAL_BEST
            ? "pb/" + w.activity() : w.key())).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
    }

    private static String sessionReason(Summary record) {
        if (record.totalVerifiedKc() > 0) return "Selected for verified boss kills, with XP and recorded loot as tie-breakers.";
        if (record.totalXp() > 0) return "Selected for the most observed XP among sessions without a verified win or boss kill.";
        return "Selected for its recorded loot among sessions with no verified win, kill or XP gain.";
    }

    private static Session session(Summary record, List<Win> wins) {
        String activity = wins.isEmpty() ? "" : wins.get(0).activity();
        if (activity.isBlank()) activity = dominant(record.verifiedKcByBoss(), dominant(record.xpBySkill(), "Bossing"));
        String why = wins.isEmpty() ? sessionReason(record)
            : "Featured for " + wins.get(0).title() + ".";
        return new Session(record, activity, wins, why);
    }

    private static String dominant(Map<String, Long> values, String fallback) {
        return values.entrySet().stream().min(Map.Entry.<String, Long>comparingByValue().reversed()
            .thenComparing(Map.Entry.comparingByKey())).map(Map.Entry::getKey).orElse(fallback);
    }

    /** Compare the strongest accomplishment first, then other distinct accomplishments at each tier.
     * KC, XP and recorded loot are tie-breakers only. No amount of farming can overtake a higher tier. */
    private static final Comparator<Session> BEST_SESSION = (a, b) -> {
        for (Kind kind : Kind.values()) {
            int result = Long.compare(b.wins().stream().filter(w -> w.kind() == kind).count(),
                a.wins().stream().filter(w -> w.kind() == kind).count());
            if (result != 0) return result;
        }
        return Comparator.comparingLong((Session s) -> s.record().totalVerifiedKc()).reversed()
            .thenComparing(Comparator.comparingLong((Session s) -> s.record().totalXp()).reversed())
            .thenComparing(Comparator.comparingInt((Session s) -> s.record().drops().size()).reversed())
            .thenComparing(Comparator.comparingLong((Session s) -> s.record().endMillis()).reversed())
            .thenComparing(s -> s.record().loginId()).compare(a, b);
    };
}
