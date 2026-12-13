package gg.feral.burrow.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * BQA-902 F05/F11/F13 (SESS-04): durable, account-isolated history of completed logins.
 * The History view shows the last {@value #CAPACITY}. Chronicle also retains current-week records and a pinned source.
 *
 * <ul>
 *   <li>Only explicitly terminal login summaries enter history. Interrupted account transitions and graceful
 *       client closure carry their own terminal codes. Live summaries and abrupt exits remain uncommitted.</li>
 *   <li>Exactly once: a summary's {@code loginId} (the opaque per-login UUID) is unique per account; duplicate
 *       terminal callbacks are no-ops.</li>
 *   <li>Atomic: written to a temp file, fsync'd, then moved over the old file (ATOMIC_MOVE where supported).
 *       The previous good file is kept as {@code .bak}.</li>
 *   <li>Integrity: the file carries a SHA-256 of its body. A corrupt or tampered file is quarantined (renamed
 *       {@code .corrupt-<n>}), the {@code .bak} is tried, and on total failure the history reports
 *       {@link LoadState#RECOVERED_EMPTY} rather than pretending there were zero sessions.</li>
 *   <li>Isolation: the file name is a salted SHA-256 pseudonym of the account key; raw hashes, names and bank
 *       contents are never written.</li>
 * </ul>
 * Not thread-safe by itself; the plugin calls it from one thread.
 */
public final class CompletedSessionHistory {
    public static final int CAPACITY = 10;
    public static final int SCHEMA = 3;
    // Schema 3 readers checksum a reserialization of known fields. They preserve arbitrary uncertainty strings,
    // so namespaced course entries in that existing field also survive a reader downgrade and subsequent write.
    private static final String RAEUN_METADATA = "raccoon.raeun.v1:";
    private static final String RAEUN_TRAVERSALS = "raccoon.raeun.traversals.v1:";
    private static final long WEEK_RETENTION_MILLIS = java.time.Duration.ofDays(8).toMillis();
    public static final String CONFIRMED_LOGOUT = "CONFIRMED_LOGOUT";
    public static final String CLIENT_CLOSED = "CLIENT_CLOSED";
    public static final String INTERRUPTED = "INTERRUPTED";

    public enum FeedState { OBSERVED, UNAVAILABLE }
    public enum LoadState { EMPTY_NEW, LOADED, RECOVERED_FROM_BACKUP, RECOVERED_EMPTY }

    public static final class Drop {
	private final int itemId;
	private final String itemName;
	private final String boss;
	private final long quantity;
	public int itemId() { return itemId; }
	public String itemName() { return itemName; }
	public String boss() { return boss; }
	public long quantity() { return quantity; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Drop)) return false;
		Drop o = (Drop) other;
		return itemId == o.itemId && java.util.Objects.equals(itemName, o.itemName) && java.util.Objects.equals(boss, o.boss) && quantity == o.quantity;
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, itemName, boss, quantity); }
	@Override public String toString() { return "Drop[" + "itemId=" + itemId + ", " + "itemName=" + itemName + ", " + "boss=" + boss + ", " + "quantity=" + quantity + "]"; }

        public Drop(int itemId, String itemName, String boss, long quantity) { if (itemId <= 0 || quantity <= 0 || itemName == null || itemName.isBlank()) throw new IllegalArgumentException("drop");
		this.itemId = itemId;
		this.itemName = itemName;
		this.boss = boss;
		this.quantity = quantity;
	}
    }

    /** Counts witnessed game ticks, not wall-clock fight duration. Missing legacy coverage is UNKNOWN. */
    /** Course evidence for one completed activity session within a login. */
    public static final class RaeunSession {
        public final String id;
        public final long firstSeenMillis, activeSeconds, bestLapMillis, sunkenTreasure;
        public final int laps, unfinishedLaps, chestOpens;
        public final Map<String, Long> xp, traversalStats;

        public RaeunSession(String id, long firstSeenMillis, long activeSeconds, long bestLapMillis,
                int laps, int unfinishedLaps, int chestOpens, Map<String, Long> xp, long sunkenTreasure) {
            this(id, firstSeenMillis, activeSeconds, bestLapMillis, laps, unfinishedLaps, chestOpens, xp, sunkenTreasure, Map.of());
        }

        public RaeunSession(String id, long firstSeenMillis, long activeSeconds, long bestLapMillis,
                int laps, int unfinishedLaps, int chestOpens, Map<String, Long> xp, long sunkenTreasure,
                Map<String, Long> traversalStats) {
            if (id == null || !id.matches("prison_of_raeun-[0-9]+-[0-9a-f]{8}") || firstSeenMillis < 0
                    || activeSeconds < 0 || bestLapMillis < -1 || laps < 0 || unfinishedLaps < 0 || chestOpens < 0 || sunkenTreasure < 0)
                throw new IllegalArgumentException("Ræun session");
            this.id = id;
            this.firstSeenMillis = firstSeenMillis;
            this.activeSeconds = activeSeconds;
            this.bestLapMillis = bestLapMillis;
            this.laps = laps;
            this.unfinishedLaps = unfinishedLaps;
            this.chestOpens = chestOpens;
            this.xp = Summary.positive(xp);
            this.sunkenTreasure = sunkenTreasure;
            // History verifies the checksum by reserializing. Canonicalize the new map before writing.
            this.traversalStats = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(traversalStats));
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof RaeunSession)) return false;
            RaeunSession r = (RaeunSession) other;
            return id.equals(r.id) && firstSeenMillis == r.firstSeenMillis && activeSeconds == r.activeSeconds
                && bestLapMillis == r.bestLapMillis && laps == r.laps && unfinishedLaps == r.unfinishedLaps
                && chestOpens == r.chestOpens && xp.equals(r.xp) && sunkenTreasure == r.sunkenTreasure && traversalStats.equals(r.traversalStats);
        }

        @Override public int hashCode() {
            return java.util.Objects.hash(id, firstSeenMillis, activeSeconds, bestLapMillis, laps, unfinishedLaps, chestOpens, xp, sunkenTreasure, traversalStats);
        }
    }

    public static final class Activity {
	private final boolean observed;
	private final long gameTicks;
	private final Map<String,Long> bossTicks;
	private final Map<String,Long> recordedActivities;
	private final List<RaeunSession> raeunSessions;
	private final Map<String,Long> deaths;
	private final List<String> milestones;
	private final List<ChronicleWins.Win> wins;
	public boolean observed() { return observed; }
	public long gameTicks() { return gameTicks; }
	public Map<String,Long> bossTicks() { return bossTicks; }
	public Map<String,Long> recordedActivities() { return recordedActivities; }
	public List<RaeunSession> raeunSessions() { return raeunSessions; }
	public Map<String,Long> deaths() { return deaths; }
	public List<String> milestones() { return milestones; }
	public List<ChronicleWins.Win> wins() { return wins; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Activity)) return false;
		Activity o = (Activity) other;
		return observed == o.observed && gameTicks == o.gameTicks && java.util.Objects.equals(bossTicks, o.bossTicks) && java.util.Objects.equals(deaths, o.deaths) && java.util.Objects.equals(milestones, o.milestones) && java.util.Objects.equals(wins, o.wins) && recordedActivities.equals(o.recordedActivities) && raeunSessions.equals(o.raeunSessions);
	}
	@Override public int hashCode() { return java.util.Objects.hash(observed, gameTicks, bossTicks, deaths, milestones, wins, recordedActivities, raeunSessions); }
	@Override public String toString() { return "Activity[" + "observed=" + observed + ", " + "gameTicks=" + gameTicks + ", " + "bossTicks=" + bossTicks + ", " + "deaths=" + deaths + ", " + "milestones=" + milestones + ", " + "wins=" + wins + "]"; }

        public Activity(boolean observed, long gameTicks, Map<String,Long> bossTicks, Map<String,Long> deaths, List<String> milestones, List<ChronicleWins.Win> wins) {
            this(observed, gameTicks, bossTicks, deaths, milestones, wins, Map.of());
        }

        public Activity(boolean observed, long gameTicks, Map<String,Long> bossTicks, Map<String,Long> deaths,
                List<String> milestones, List<ChronicleWins.Win> wins, Map<String,Long> recordedActivities) {
            this(observed, gameTicks, bossTicks, deaths, milestones, wins, recordedActivities, List.of());
        }

        public Activity(boolean observed, long gameTicks, Map<String,Long> bossTicks, Map<String,Long> deaths,
                List<String> milestones, List<ChronicleWins.Win> wins, Map<String,Long> recordedActivities,
                List<RaeunSession> raeunSessions) {
            if(gameTicks<0)throw new IllegalArgumentException("ticks");
            this.raeunSessions = List.copyOf(raeunSessions);
            if (this.raeunSessions.size() > 200 || !observed && !this.raeunSessions.isEmpty()
                    || this.raeunSessions.stream().map(r -> r.id).distinct().count() != this.raeunSessions.size())
                throw new IllegalArgumentException("Ræun session coverage");
            this.recordedActivities = Summary.positive(recordedActivities);
            if (!observed && !this.recordedActivities.isEmpty()) throw new IllegalArgumentException("activities without coverage");
            bossTicks=Summary.positive(bossTicks);deaths=Summary.positive(deaths);
            milestones=List.copyOf(milestones);
            wins=List.copyOf(wins);
            if(!observed && (gameTicks!=0 || !bossTicks.isEmpty() || !deaths.isEmpty() || !milestones.isEmpty() || !wins.isEmpty()))
                throw new IllegalArgumentException("activity without coverage");
		this.observed = observed;
		this.gameTicks = gameTicks;
		this.bossTicks = bossTicks;
		this.deaths = deaths;
		this.milestones = milestones;
		this.wins = wins;
	}
        public Activity(boolean observed, long gameTicks, Map<String,Long> bossTicks,
                        Map<String,Long> deaths, List<String> milestones) {
            this(observed, gameTicks, bossTicks, deaths, milestones, List.of());
        }
        public static Activity unknown(){return new Activity(false,0,Map.of(),Map.of(),List.of());}
    }

    /** Immutable completed-login card. Maps are skill/boss name -> positive amount. */
    public static final class Summary {
	private final int schema;
	private final String loginId;
	private final long startMillis;
	private final long endMillis;
	private final String terminal;
	private final FeedState xpFeed;
	private final Map<String,Long> xpBySkill;
	private final FeedState kcFeed;
	private final Map<String,Long> verifiedKcByBoss;
	private final Map<String,Long> estimatedLootEncounters;
	private final List<Drop> drops;
	private final FeedState suppliesFeed;
	private final List<Drop> supplies;
	private final List<String> uncertainty;
	private final Activity activity;
	public int schema() { return schema; }
	public String loginId() { return loginId; }
	public long startMillis() { return startMillis; }
	public long endMillis() { return endMillis; }
	public String terminal() { return terminal; }
	public FeedState xpFeed() { return xpFeed; }
	public Map<String,Long> xpBySkill() { return xpBySkill; }
	public FeedState kcFeed() { return kcFeed; }
	public Map<String,Long> verifiedKcByBoss() { return verifiedKcByBoss; }
	public Map<String,Long> estimatedLootEncounters() { return estimatedLootEncounters; }
	public List<Drop> drops() { return drops; }
	public FeedState suppliesFeed() { return suppliesFeed; }
	public List<Drop> supplies() { return supplies; }
	public List<String> uncertainty() { return uncertainty; }
	public Activity activity() { return activity; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Summary)) return false;
		Summary o = (Summary) other;
		return schema == o.schema && java.util.Objects.equals(loginId, o.loginId) && startMillis == o.startMillis && endMillis == o.endMillis && java.util.Objects.equals(terminal, o.terminal) && java.util.Objects.equals(xpFeed, o.xpFeed) && java.util.Objects.equals(xpBySkill, o.xpBySkill) && java.util.Objects.equals(kcFeed, o.kcFeed) && java.util.Objects.equals(verifiedKcByBoss, o.verifiedKcByBoss) && java.util.Objects.equals(estimatedLootEncounters, o.estimatedLootEncounters) && java.util.Objects.equals(drops, o.drops) && java.util.Objects.equals(suppliesFeed, o.suppliesFeed) && java.util.Objects.equals(supplies, o.supplies) && java.util.Objects.equals(uncertainty, o.uncertainty) && java.util.Objects.equals(activity, o.activity);
	}
	@Override public int hashCode() { return java.util.Objects.hash(schema, loginId, startMillis, endMillis, terminal, xpFeed, xpBySkill, kcFeed, verifiedKcByBoss, estimatedLootEncounters, drops, suppliesFeed, supplies, uncertainty, activity); }
	@Override public String toString() { return "Summary[" + "schema=" + schema + ", " + "loginId=" + loginId + ", " + "startMillis=" + startMillis + ", " + "endMillis=" + endMillis + ", " + "terminal=" + terminal + ", " + "xpFeed=" + xpFeed + ", " + "xpBySkill=" + xpBySkill + ", " + "kcFeed=" + kcFeed + ", " + "verifiedKcByBoss=" + verifiedKcByBoss + ", " + "estimatedLootEncounters=" + estimatedLootEncounters + ", " + "drops=" + drops + ", " + "suppliesFeed=" + suppliesFeed + ", " + "supplies=" + supplies + ", " + "uncertainty=" + uncertainty + ", " + "activity=" + activity + "]"; }

        public Summary(int schema, String loginId, long startMillis, long endMillis, String terminal, FeedState xpFeed, Map<String,Long> xpBySkill, FeedState kcFeed, Map<String,Long> verifiedKcByBoss, Map<String,Long> estimatedLootEncounters, List<Drop> drops, FeedState suppliesFeed, List<Drop> supplies, List<String> uncertainty, Activity activity) {
            if (loginId == null || loginId.isBlank()) throw new IllegalArgumentException("login id");
            if (endMillis < startMillis) throw new IllegalArgumentException("end before start");
            Objects.requireNonNull(terminal); Objects.requireNonNull(xpFeed); Objects.requireNonNull(kcFeed); Objects.requireNonNull(suppliesFeed);
            xpBySkill = positive(xpBySkill); verifiedKcByBoss = positive(verifiedKcByBoss);
            estimatedLootEncounters = positive(estimatedLootEncounters);
            drops = List.copyOf(drops == null ? List.of() : drops);
            supplies = List.copyOf(supplies == null ? List.of() : supplies);
            uncertainty = List.copyOf(uncertainty == null ? List.of() : uncertainty);
            activity=activity==null?Activity.unknown():activity;
            if(schema<1 || schema>SCHEMA)throw new IllegalArgumentException("summary schema");
            if(schema==1 && activity.observed())throw new IllegalArgumentException("legacy activity");
            if (schema < 3 && !activity.wins().isEmpty()) throw new IllegalArgumentException("legacy wins");
            for (var win : activity.wins())
                if (!loginId.equals(win.loginId()) || win.at() < startMillis || win.at() > endMillis || !win.tripId().isEmpty())
                    throw new IllegalArgumentException("win outside its source login");
            if (xpFeed == FeedState.UNAVAILABLE && !xpBySkill.isEmpty()) throw new IllegalArgumentException("xp rows without feed");
            if (suppliesFeed == FeedState.UNAVAILABLE && !supplies.isEmpty()) throw new IllegalArgumentException("supplies without feed");
		this.schema = schema;
		this.loginId = loginId;
		this.startMillis = startMillis;
		this.endMillis = endMillis;
		this.terminal = terminal;
		this.xpFeed = xpFeed;
		this.xpBySkill = xpBySkill;
		this.kcFeed = kcFeed;
		this.verifiedKcByBoss = verifiedKcByBoss;
		this.estimatedLootEncounters = estimatedLootEncounters;
		this.drops = drops;
		this.suppliesFeed = suppliesFeed;
		this.supplies = supplies;
		this.uncertainty = uncertainty;
		this.activity = activity;
	}
        /** Legacy callers and schema-1 files have no death/timing/milestone coverage. */
        public Summary(int schema,String loginId,long startMillis,long endMillis,String terminal,
                       FeedState xpFeed,Map<String,Long> xpBySkill,FeedState kcFeed,Map<String,Long> verifiedKcByBoss,
                       Map<String,Long> estimatedLootEncounters,List<Drop> drops,FeedState suppliesFeed,
                       List<Drop> supplies,List<String> uncertainty) {
            this(schema,loginId,startMillis,endMillis,terminal,xpFeed,xpBySkill,kcFeed,verifiedKcByBoss,
                estimatedLootEncounters,drops,suppliesFeed,supplies,uncertainty,Activity.unknown());
        }
        private static Map<String,Long> positive(Map<String,Long> m) {
            Map<String,Long> out = new LinkedHashMap<>();
            if (m != null) for (var e : m.entrySet()) {
                if (e.getKey() == null || e.getKey().isBlank() || e.getValue() == null || e.getValue() <= 0)
                    throw new IllegalArgumentException("positive named rows only");
                out.put(e.getKey(), e.getValue());
            }
            return Collections.unmodifiableMap(out);
        }
        public long totalXp() { return xpBySkill.values().stream().mapToLong(Long::longValue).sum(); }
        public long totalVerifiedKc() { return verifiedKcByBoss.values().stream().mapToLong(Long::longValue).sum(); }
        public long durationMillis() { return endMillis - startMillis; }
    }

    public interface Storage {
        boolean exists(String name);
        boolean isFile(String name);
        String read(String name) throws IOException;
        void replace(String name, String content, String backup) throws IOException;
        void delete(String name) throws IOException;
        void rename(String from, String to) throws IOException;
    }

    private final Storage storage;
    private final Path dir;
    private final String accountFile;
    private final List<Summary> newestFirst = new ArrayList<>();
    private LoadState loadState = LoadState.EMPTY_NEW;
    private String lastError;
    private String winPin;

    private CompletedSessionHistory(Storage storage, Path dir, String salt, String accountKey) {
        this.storage = storage;
        this.dir = dir;
        this.accountFile = pseudonym(salt, accountKey) + ".json";
    }

    /** Open (and load) one account's history. The raw account key is never stored. */
    public static CompletedSessionHistory open(Path dir, String accountKey) throws IOException {
        Objects.requireNonNull(dir);
        if (accountKey == null || accountKey.isBlank()) throw new IllegalArgumentException("account");
        Files.createDirectories(dir);
        Storage storage = new Storage() {
            @Override public boolean exists(String name) { return Files.exists(dir.resolve(name)); }
            @Override public boolean isFile(String name) { return Files.isRegularFile(dir.resolve(name)); }
            @Override public String read(String name) throws IOException {
                return Files.readString(dir.resolve(name), StandardCharsets.UTF_8);
            }
            @Override public void replace(String name, String text, String backup) throws IOException {
                replaceArchive(dir.resolve(name), text, backup == null ? null : dir.resolve(backup));
            }
            @Override public void delete(String name) throws IOException { Files.deleteIfExists(dir.resolve(name)); }
            @Override public void rename(String from, String to) throws IOException { Files.move(dir.resolve(from), dir.resolve(to)); }
        };
        return open(storage, dir, installSalt(dir), accountKey);
    }

    public static CompletedSessionHistory open(Storage storage, String installSalt, String accountKey) throws IOException {
        Objects.requireNonNull(storage);
        if (accountKey == null || accountKey.isBlank()) throw new IllegalArgumentException("account");
        if (installSalt == null || !installSalt.matches("[0-9a-f]{32}")) throw new IllegalArgumentException("salt");
        return open(storage, null, installSalt, accountKey);
    }

    private static CompletedSessionHistory open(Storage storage, Path dir, String salt, String accountKey) {
        var h = new CompletedSessionHistory(storage, dir, salt, accountKey);
        h.load();
        try {
            if (storage.exists(h.pinFile())) {
                String pin = storage.read(h.pinFile());
                if (pin.length() <= 512 && pin.indexOf('/') > 0) h.winPin = pin;
            }
        } catch (IOException unavailable) { /* A damaged preference leaves automatic selection in use. */ }
        return h;
    }

    public List<Summary> newestFirst() { return List.copyOf(newestFirst.subList(0, Math.min(CAPACITY, newestFirst.size()))); }
    List<Summary> winsSessions() { return List.copyOf(newestFirst); }
    String winPin() { return winPin; }

    void setWinPin(String pin) throws IOException {
        String file = pinFile();
        if (pin == null) {
            storage.delete(file);
        } else {
            int separator = pin.indexOf('/');
            if (separator <= 0 || pin.length() > 512 ||
                newestFirst.stream().noneMatch(s -> s.loginId().equals(pin.substring(0, separator))))
                throw new IllegalArgumentException("pin source unavailable");
            storage.replace(file, pin, null);
        }
        winPin = pin;
    }

    private String pinFile() { return accountFile + ".win-pin"; }
    public LoadState loadState() { return loadState; }
    public String lastError() { return lastError; }
    Path file() { return dir.resolve(accountFile); }

    /** Commit one completed login. Returns false (and writes nothing) for duplicates or non-terminal summaries. */
    public boolean commit(Summary s) throws IOException {
        Objects.requireNonNull(s);
        if (!CONFIRMED_LOGOUT.equals(s.terminal()) && !CLIENT_CLOSED.equals(s.terminal())
            && !INTERRUPTED.equals(s.terminal())) return false;
        for (Summary x : newestFirst) if (x.loginId().equals(s.loginId())) return false;
        List<Summary> next = new ArrayList<>(newestFirst);
        next.add(0, s);
        next.sort(Comparator.comparingLong(Summary::endMillis).reversed().thenComparing(Summary::loginId));
        long oldest = next.get(0).endMillis() - WEEK_RETENTION_MILLIS;
        for (int i = next.size() - 1; i >= CAPACITY; i--) {
            Summary candidate = next.get(i);
            boolean pinned = winPin != null && winPin.startsWith(candidate.loginId() + "/");
            if (!pinned && candidate.endMillis() < oldest) next.remove(i);
        }
        write(next); // durable before the in-memory view changes
        newestFirst.clear(); newestFirst.addAll(next);
        return true;
    }

    // ---------------- persistence ----------------
    private void load() {
        String f = accountFile, bak = accountFile + ".bak";
        if (!storage.exists(f) && !storage.exists(bak)) { loadState = LoadState.EMPTY_NEW; return; }
        Archive primary = readOrQuarantine(f);
        if (primary != null) {
            newestFirst.addAll(primary.sessions);
            loadState = LoadState.LOADED;
            // A previous open may have normalized the primary while leaving a valid inline backup.
            migrateBackup(bak);
            migrate(f, primary);
            return;
        }
        Archive backup = readOrQuarantine(bak);
        if (backup == null) {
            loadState = LoadState.RECOVERED_EMPTY;
        } else {
            newestFirst.addAll(backup.sessions);
            loadState = LoadState.RECOVERED_FROM_BACKUP;
            migrate(bak, backup);
        }
    }

    private Archive readOrQuarantine(String path) {
        try { return read(path); }
        catch (IOException | RuntimeException e) {
            if (lastError == null) lastError = e.getClass().getSimpleName();
            quarantine(path);
            return null;
        }
    }

    private void migrateBackup(String path) {
        if (!storage.isFile(path)) return;
        Archive backup;
        try { backup = read(path); }
        catch (IOException | RuntimeException damaged) { return; } // Regular recovery handles a damaged backup.
        migrate(path, backup);
    }

    /** Normalize only after the original checksum has passed. Failed normalization leaves the source in place. */
    private void migrate(String path, Archive archive) {
        if (!archive.inlineTraversals) return;
        try { storage.replace(path, archiveText(archive.sessions), null); }
        catch (IOException | SecurityException e) { lastError = "archive migration: " + e.getClass().getSimpleName(); }
    }
    private void quarantine(String name) {
        if (!storage.exists(name)) return;
        for (int i = 1; i < 1000; i++) {
            String q = name + ".corrupt-" + i;
            if (storage.exists(q)) continue;
            try { storage.rename(name, q); } catch (IOException ignored) { }
            return;
        }
    }
    private static final class Archive {
        final List<Summary> sessions;
        final boolean inlineTraversals;

        Archive(List<Summary> sessions, boolean inlineTraversals) {
            this.sessions = sessions;
            this.inlineTraversals = inlineTraversals;
        }
    }

    private Archive read(String name) throws IOException {
        String text = storage.read(name);
        Object root = MiniJson.parse(text);
        if (!(root instanceof Map<?,?>)) throw new IOException("root");
        Map<?,?> m = (Map<?,?>) root;
        if (!(m.get("schema") instanceof Number) || (((Number) m.get("schema")).intValue() < 1 || ((Number) m.get("schema")).intValue() > SCHEMA)) throw new IOException("schema");
        Number n = (Number) m.get("schema");
        Object body = m.get("sessions");
        String digest = String.valueOf(m.get("sha256"));
        if (!(body instanceof List<?>)) throw new IOException("sessions");
        List<?> list = (List<?>) body;
        List<Summary> out = new ArrayList<>();
        for (Object o : list) out.add(fromJson((Map<?,?>) o));
        // The unpromoted writer placed traversal stats inline. Validate that complete, original representation
        // before migrating it. Both representations checksum every typed traversal stat.
        boolean inlineTraversals = !sha256(sessionsJson(out)).equals(digest);
        if (inlineTraversals && !sha256(sessionsJson(out, true)).equals(digest)) throw new IOException("integrity");
        if (n.intValue() < 3 && out.size() > CAPACITY) throw new IOException("capacity");
        Set<String> ids = new HashSet<>();
        for (Summary s : out) if (!ids.add(s.loginId())) throw new IOException("duplicate login");
        return new Archive(out, inlineTraversals);
    }

    private void write(List<Summary> sessions) throws IOException {
        storage.replace(accountFile, archiveText(sessions), accountFile + ".bak");
    }

    private static String archiveText(List<Summary> sessions) {
        String body = sessionsJson(sessions);
        return "{\"schema\":" + SCHEMA + ",\"sha256\":\"" + sha256(body) + "\",\"sessions\":" + body + "}\n";
    }

    private static void replaceArchive(Path file, String text, Path backup) throws IOException {
        Path tmp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
        try {
            try (var ch = java.nio.channels.FileChannel.open(tmp, StandardOpenOption.WRITE)) {
                var bytes = java.nio.ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
                while (bytes.hasRemaining()) ch.write(bytes);
                ch.force(true);
            }
            if (backup != null && Files.exists(file)) Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
            move(tmp, file);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void move(Path tmp, Path destination) throws IOException {
        try { Files.move(tmp, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (AtomicMoveNotSupportedException e) { Files.move(tmp, destination, StandardCopyOption.REPLACE_EXISTING); }
    }

    // ---------------- canonical JSON ----------------
    static String sessionsJson(List<Summary> list) {
        return sessionsJson(list, false);
    }

    private static String sessionsJson(List<Summary> list, boolean inlineTraversals) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) b.append(',');
            toJson(b, list.get(i), inlineTraversals);
        }
        return b.append(']').toString();
    }

    private static void toJson(StringBuilder b, Summary s, boolean inlineTraversals) {
        b.append('{');
        kv(b, "schema", s.schema()).append(',');
        kv(b, "loginId", s.loginId()).append(',');
        kv(b, "start", s.startMillis()).append(',');
        kv(b, "end", s.endMillis()).append(',');
        kv(b, "terminal", s.terminal()).append(',');
        kv(b, "xpFeed", s.xpFeed().name()).append(',');
        map(b, "xp", s.xpBySkill()).append(',');
        kv(b, "kcFeed", s.kcFeed().name()).append(',');
        map(b, "kc", s.verifiedKcByBoss()).append(',');
        map(b, "lootEstimates", s.estimatedLootEncounters()).append(',');
        drops(b, "drops", s.drops()).append(',');
        kv(b, "suppliesFeed", s.suppliesFeed().name()).append(',');
        drops(b, "supplies", s.supplies()).append(',');
        str(b, "uncertainty"); b.append(":[");
        boolean firstNote = true;
        for (String note : s.uncertainty()) {
            if (!firstNote) b.append(',');
            firstNote = false;
            str(b, note);
        }
        // The rollback reader keeps ordinary uncertainty strings in order before writing the course rows.
        if (!inlineTraversals) for (RaeunSession course : s.activity().raeunSessions()) {
            if (course.traversalStats.isEmpty()) continue;
            if (!firstNote) b.append(',');
            firstNote = false;
            StringBuilder metadata = new StringBuilder("{");
            kv(metadata, "id", course.id).append(',');
            map(metadata, "stats", course.traversalStats).append('}');
            str(b, RAEUN_TRAVERSALS + metadata);
        }
        for (RaeunSession course : s.activity().raeunSessions()) {
            if (!firstNote) b.append(',');
            firstNote = false;
            str(b, RAEUN_METADATA + raeunJson(course, inlineTraversals));
        }
        b.append(']');
        if(s.schema()>=2) {
            b.append(',');str(b,"activity");b.append(":{");
            kv(b,"observed",s.activity().observed()?1:0).append(',');
            kv(b,"gameTicks",s.activity().gameTicks()).append(',');
            map(b,"bossTicks",s.activity().bossTicks()).append(',');
            map(b,"deaths",s.activity().deaths()).append(',');
            str(b,"milestones");b.append(":[");
            for(int i=0;i<s.activity().milestones().size();i++){if(i>0)b.append(',');str(b,s.activity().milestones().get(i));}
            b.append(']');
            if (s.schema() >= 3) {
                b.append(','); str(b, "wins"); b.append(':');
                writeWinRows(b, s.activity().wins());
            }
            if (!s.activity().recordedActivities().isEmpty()) {
                b.append(',');
                map(b, "recordedActivities", s.activity().recordedActivities());
            }
            b.append('}');
        }
        b.append('}');
    }
    private static String raeunJson(RaeunSession r, boolean inlineTraversals) {
        StringBuilder b = new StringBuilder("{");
        kv(b, "id", r.id).append(',');
        kv(b, "firstSeen", r.firstSeenMillis).append(',');
        kv(b, "activeSeconds", r.activeSeconds).append(',');
        kv(b, "bestLapMillis", r.bestLapMillis).append(',');
        kv(b, "laps", r.laps).append(',');
        kv(b, "unfinishedLaps", r.unfinishedLaps).append(',');
        kv(b, "chestOpens", r.chestOpens).append(',');
        map(b, "xp", r.xp);
        if (inlineTraversals && !r.traversalStats.isEmpty()) { b.append(','); map(b, "traversalStats", r.traversalStats); }
        if (r.sunkenTreasure > 0) {
            b.append(',');
            kv(b, "sunkenTreasure", r.sunkenTreasure);
        }
        return b.append('}').toString();
    }

    static void writeWinRows(StringBuilder b, List<ChronicleWins.Win> wins) {
        b.append('[');
        int i = 0;
        for (var win : wins) {
            if (i++ > 0) b.append(',');
            b.append('{');
            kv(b, "key", win.key()).append(',');
            kv(b, "kind", win.kind().name()).append(',');
            kv(b, "at", win.at()).append(',');
            kv(b, "title", win.title()).append(',');
            kv(b, "activity", win.activity()).append(',');
            kv(b, "why", win.why()).append(',');
            kv(b, "item", win.itemId()).append('}');
        }
        b.append(']');
    }

    private static StringBuilder kv(StringBuilder b, String k, Object v) {
        str(b, k); b.append(':');
        if (v instanceof Number) b.append(v); else str(b, String.valueOf(v));
        return b;
    }
    private static StringBuilder map(StringBuilder b, String k, Map<String,Long> m) {
        str(b, k); b.append(":{");
        int i = 0;
        for (var e : m.entrySet()) { if (i++ > 0) b.append(','); str(b, e.getKey()); b.append(':').append(e.getValue()); }
        return b.append('}');
    }
    private static StringBuilder drops(StringBuilder b, String k, List<Drop> d) {
        str(b, k); b.append(":[");
        for (int i = 0; i < d.size(); i++) {
            if (i > 0) b.append(',');
            Drop x = d.get(i);
            b.append('{'); kv(b, "id", x.itemId()).append(','); kv(b, "name", x.itemName()).append(',');
            kv(b, "boss", x.boss() == null ? "" : x.boss()).append(','); kv(b, "qty", x.quantity()); b.append('}');
        }
        return b.append(']');
    }
    private static void str(StringBuilder b, String s) {
        b.append('"');
        for (char c : s.toCharArray()) {
            switch (c) {
case '"': b.append("\\\""); break;
case '\\': b.append("\\\\"); break;
case '\n': b.append("\\n"); break;
case '\r': b.append("\\r"); break;
case '\t': b.append("\\t"); break;
default: { if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c); } break;
}
        }
        b.append('"');
    }
    private static Summary fromJson(Map<?,?> m) {
        List<String> uncertainty = new ArrayList<>();
        List<RaeunSession> raeunSessions = new ArrayList<>();
        Map<String, Map<String, Long>> traversals = new HashMap<>();
        for (String note : strings(m.get("uncertainty"))) {
            if (note.startsWith(RAEUN_METADATA)) {
                raeunSessions.add(readRaeunSession(note.substring(RAEUN_METADATA.length())));
            } else if (note.startsWith(RAEUN_TRAVERSALS)) {
                Map<?, ?> metadata = (Map<?, ?>) MiniJson.parse(note.substring(RAEUN_TRAVERSALS.length()));
                Map<String, Long> stats = longs(metadata.get("stats"));
                if (stats.isEmpty() || traversals.putIfAbsent((String) metadata.get("id"), stats) != null)
                    throw new IllegalArgumentException("duplicate or empty traversal metadata");
            } else uncertainty.add(note);
        }
        for (int i = 0; i < raeunSessions.size(); i++) {
            RaeunSession course = raeunSessions.get(i);
            Map<String, Long> stats = traversals.remove(course.id);
            if (stats == null) continue;
            if (!course.traversalStats.isEmpty()) throw new IllegalArgumentException("conflicting traversal metadata");
            raeunSessions.set(i, new RaeunSession(course.id, course.firstSeenMillis, course.activeSeconds,
                course.bestLapMillis, course.laps, course.unfinishedLaps, course.chestOpens, course.xp, course.sunkenTreasure, stats));
        }
        if (!traversals.isEmpty()) throw new IllegalArgumentException("traversal metadata without course");
        return new Summary(num(m, "schema").intValue(), (String) m.get("loginId"), num(m, "start").longValue(), num(m, "end").longValue(),
            (String) m.get("terminal"), FeedState.valueOf((String) m.get("xpFeed")), longs(m.get("xp")),
            FeedState.valueOf((String) m.get("kcFeed")), longs(m.get("kc")), longs(m.get("lootEstimates")),
            dropsOf(m.get("drops")), FeedState.valueOf((String) m.get("suppliesFeed")), dropsOf(m.get("supplies")),
            uncertainty, activityOf(m.get("activity"), (String) m.get("loginId"), raeunSessions));
    }

    private static Activity activityOf(Object value, String login, List<RaeunSession> raeunSessions) {
        if (!(value instanceof Map<?, ?>)) {
            if (!raeunSessions.isEmpty()) throw new IllegalArgumentException("Ræun sessions without activity coverage");
            return Activity.unknown();
        }
        Map<?, ?> m = (Map<?, ?>) value;
        return new Activity(num(m, "observed").intValue() == 1, num(m, "gameTicks").longValue(),
            longs(m.get("bossTicks")), longs(m.get("deaths")), strings(m.get("milestones")), readWinRows(m.get("wins"), login),
            m.containsKey("recordedActivities") ? longs(m.get("recordedActivities")) : Map.of(), raeunSessions);
    }

    private static RaeunSession readRaeunSession(String encoded) {
        Map<?, ?> r = (Map<?, ?>) MiniJson.parse(encoded);
        return new RaeunSession((String) r.get("id"), num(r, "firstSeen").longValue(),
            num(r, "activeSeconds").longValue(), num(r, "bestLapMillis").longValue(), num(r, "laps").intValue(),
            num(r, "unfinishedLaps").intValue(), num(r, "chestOpens").intValue(), longs(r.get("xp")),
            r.containsKey("sunkenTreasure") ? num(r, "sunkenTreasure").longValue() : 0,
            r.containsKey("traversalStats") ? longs(r.get("traversalStats")) : Map.of());
    }

    static List<ChronicleWins.Win> readWinRows(Object value, String login) {
        List<ChronicleWins.Win> wins = new ArrayList<>();
        if (value instanceof List<?>) for (Object row : ((List<?>) value)) {
            Map<?,?> w = (Map<?,?>) row;
            wins.add(new ChronicleWins.Win((String) w.get("key"), ChronicleWins.Kind.valueOf((String) w.get("kind")),
                num(w, "at").longValue(), (String) w.get("title"), (String) w.get("activity"),
                (String) w.get("why"), num(w, "item").intValue(), login, ""));
        }
        return wins;
    }
    private static Number num(Map<?,?> m, String k) { Object v = m.get(k); if (!(v instanceof Number)) throw new IllegalArgumentException(k); return (Number) v; }
    private static Map<String,Long> longs(Object o) {
        Map<String,Long> out = new LinkedHashMap<>();
        for (var e : ((Map<?,?>) o).entrySet()) out.put((String) e.getKey(), ((Number) e.getValue()).longValue());
        return out;
    }
    private static List<Drop> dropsOf(Object o) {
        List<Drop> out = new ArrayList<>();
        for (Object x : (List<?>) o) {
            Map<?,?> d = (Map<?,?>) x; String boss = (String) d.get("boss");
            out.add(new Drop(num(d, "id").intValue(), (String) d.get("name"), boss == null || boss.isEmpty() ? null : boss, num(d, "qty").longValue()));
        }
        return out;
    }
    private static List<String> strings(Object o) { List<String> out = new ArrayList<>(); for (Object x : (List<?>) o) out.add((String) x); return out; }

    // ---------------- privacy ----------------
    /** Shared per-install salt for every per-account TrashPanda file in {@code dir}. */
    static String installSaltFor(Path dir) throws IOException { return installSalt(dir); }
    private static String installSalt(Path dir) throws IOException {
        Path p = dir.resolve("install-salt.txt");
        if (Files.exists(p)) {
            String s = Files.readString(p, StandardCharsets.UTF_8).trim();
            if (s.matches("[0-9a-f]{32}")) return s;
        }
        String s = UUID.randomUUID().toString().replace("-", "");
        Files.writeString(p, s, StandardCharsets.UTF_8);
        return s;
    }
    static String pseudonym(String salt, String accountKey) { return "acct-" + sha256(salt + ":" + accountKey).substring(0, 32); }
    static String sha256(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format("%02x", x));
            return b.toString();
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
