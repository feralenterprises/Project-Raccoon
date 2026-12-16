package gg.feral.burrow.core.activity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ACT-BOSS-01: one boss encounter as a Current Activity. The game's own count message is decisive evidence of a
 * kill ({@link ActivityAdapter.SignalKind#KILL}); the fight duration and personal best that follow it are readings.
 * Combat XP only keeps an already-started trip awake; it never starts one (plain monster killing is unsupported).
 */
public final class BossAdapter implements ActivityAdapter {
    static final int KILLS = -1;
    /** Readings stored in milliseconds; {@link CurrentActivityText} shows them as times. */
    public static final String LAST_KILL = "Last kill time", PERSONAL_BEST = "Personal best";
    public static final Set<String> TIME_READINGS = Set.of(LAST_KILL, PERSONAL_BEST);
    public static final String KILL_COUNT = "Kill count";
    private static final Set<String> COMBAT = Set.of("Attack", "Strength", "Defence", "Ranged", "Magic", "Hitpoints");
    private static final Pattern TAGS = Pattern.compile("<[^>]*>");
    /** Matches the game's count line, for example "Your Brutus kill count is: 5." or "Your Barrows chest count is: 12." */
    static final Pattern COUNT = Pattern.compile(
        "^Your (?:completion count for )?(.{1,80}?) (?:kill|chest|completion|harvest|success) count is:? ?([0-9][0-9,]{0,12})\\.?$",
        Pattern.CASE_INSENSITIVE);
    private static final String TIME = "((?:\\d{1,2}:)?\\d{1,3}:\\d{2}(?:\\.\\d{1,2})?)";
    static final Pattern DURATION = Pattern.compile(
        "^(?:Fight |Challenge )?duration: " + TIME + "(?:\\. Personal best: " + TIME + "| \\(new personal best\\))\\.?$",
        Pattern.CASE_INSENSITIVE);
    /** Kill lines and their duration line arrive in the same few ticks; never pair them across a longer gap. */
    static final int PAIR_TICKS = 3;
    /** Combat XP keeps a trip awake for this long after its last kill (the engine's grace period). */
    static final int AWAKE_TICKS = 500;

    private final Bosses.Spec spec;
    private final Map<Integer, String> rares;

    BossAdapter(Bosses.Spec spec) {
        this.spec = spec;
        Map<Integer, String> r = new LinkedHashMap<>();
        if (spec.petItemId > 0) r.put(spec.petItemId, spec.petName);
        this.rares = java.util.Collections.unmodifiableMap(r);
    }

    public Bosses.Spec spec() { return spec; }
    @Override public String id() { return "boss:" + spec.key; }
    @Override public String displayName() { return spec.name; }
    @Override public int iconItemId() { return spec.iconItemId; }
    @Override public Set<String> attributableSkills() { return COMBAT; }
    @Override public Map<Integer, String> rares() { return rares; }
    @Override public int petItemId() { return spec.petItemId; }
    @Override public boolean acceptsLoot() { return true; }
    @Override public boolean logs(int key) { return key == KILLS; }
    @Override public boolean gathers() { return false; }
    @Override public String rateBasis() { return "per hour of trip time"; }
    @Override public String unitLabel() { return spec.unit; }
    @Override public String itemLabel(int key) { return key == KILLS ? spec.unit : null; }
    @Override public Tracker newTracker() { return new BossTracker(); }

    /** True if {@code name} (a count-message or loot-source name) is this encounter. */
    public boolean matches(String name) { return spec.identities.contains(Bosses.identity(name)); }

    /** Milliseconds for "1:23", "1:23.40" or "1:02:03"; -1 when unreadable. */
    static long millis(String text) {
        if (text == null) return -1;
        try {
            String[] parts = text.split(":");
            double seconds = Double.parseDouble(parts[parts.length - 1]);
            long minutes = Long.parseLong(parts[parts.length - 2]);
            long hours = parts.length == 3 ? Long.parseLong(parts[0]) : 0;
            return Math.round(((hours * 60 + minutes) * 60 + seconds) * 1000);
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private final class BossTracker implements Tracker {
        private final Map<String, Long> readings = new LinkedHashMap<>();
        private final Map<String, Long> counts = new LinkedHashMap<>();
        private long lastKill = Long.MIN_VALUE / 2;
        /** A duration line seen just before its kill line, waiting for that kill. */
        private long pendingAt = Long.MIN_VALUE / 2, pendingTime = -1, pendingBest = -1;

        @Override public Result observe(Observation o, boolean transfer) {
            if (o instanceof Observation.Chat) return chat((Observation.Chat) o);
            if (spec.lootOnly && o instanceof Observation.Loot && matches(((Observation.Loot) o).source())) return kill(o.tick(), -1);
            if (o instanceof Observation.XpGain && COMBAT.contains(((Observation.XpGain) o).skill())
                    && o.tick() - lastKill <= AWAKE_TICKS && o.tick() >= lastKill)
                return new Result(Set.of(SignalKind.KEEPALIVE), List.of());
            return Result.NONE;
        }

        private Result chat(Observation.Chat chat) {
            String text = TAGS.matcher(chat.text()).replaceAll("").trim();
            Matcher count = COUNT.matcher(text);
            if (!spec.lootOnly && count.matches() && matches(count.group(1))) {
                long kc;
                try { kc = Long.parseLong(count.group(2).replace(",", "")); } catch (NumberFormatException e) { kc = -1; }
                String identity = "dagannoth-kings".equals(spec.key) ? Bosses.identity(count.group(1)) : spec.key;
                if (kc <= counts.getOrDefault(identity, -1L)) return Result.NONE;
                counts.put(identity, kc);
                Result result = kill(chat.tick(), kc);
                if (chat.tick() - pendingAt <= PAIR_TICKS) time(pendingTime, pendingBest);
                pendingAt = Long.MIN_VALUE / 2;
                return result;
            }
            Matcher duration = DURATION.matcher(text);
            if (duration.matches()) {
                long time = millis(duration.group(1));
                long best = duration.group(2) == null ? time : millis(duration.group(2));
                if (chat.tick() - lastKill <= PAIR_TICKS && chat.tick() >= lastKill) time(time, best);
                else { pendingAt = chat.tick(); pendingTime = time; pendingBest = best; }
            }
            return Result.NONE;
        }

        private Result kill(long tick, long kc) {
            lastKill = tick;
            if (kc >= 0) readings.put(KILL_COUNT, kc);
            return new Result(Set.of(SignalKind.KILL), List.of(new Resolution(ResolutionType.COUNT, KILLS, 1, tick)));
        }

        private void time(long time, long best) {
            if (time > 0) readings.put(LAST_KILL, time);
            if (best > 0) readings.put(PERSONAL_BEST, best);
        }

        @Override public Map<String, Long> readings() { return new LinkedHashMap<>(readings); }
        @Override public List<Resolution> flush() { return List.of(); }
        @Override public void rebaseline() { }
        @Override public void interrupt() { pendingAt = Long.MIN_VALUE / 2; }
    }
}
