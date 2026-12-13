package gg.feral.burrow.core.activity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Current Activity: one data-configured adapter for activities that count events rather than gather items, or
 * that are tied to a place. Each rule is evidence the game itself reports; none is inferred.
 *
 * <ul>
 *   <li>Place: the player is present when a loaded map region (or the region of the player's tile) is in the set,
 *   optionally above a plane. While present, accepted XP in the activity's skills is its signal (engine rule).</li>
 *   <li>Message counters: a game message adds one to a named count and, if marked, is an activity signal.</li>
 *   <li>Message readings: a number captured from a game message (for example a kill count) shown as observed.</li>
 *   <li>Item counters: a rise of a listed item outside a bank while present (marks of grace, pay-dirt).</li>
 *   <li>Lap tiles: accepted XP in the skill while standing on a listed tile counts one lap (RuneLite's method).</li>
 *   <li>Var counters: a fall in a game counter (the Slayer task count) counts that many events and is a signal.</li>
 *   <li>Var readings: a varbit or varp shown as an observed live value.</li>
 * </ul>
 */
public final class RuleAdapter implements ActivityAdapter {
    private static final Pattern TAGS = Pattern.compile("<[^>]*>");

    static final class MessageRule {
	private final Pattern pattern;
	private final int key;
	private final boolean signal;
	public MessageRule(Pattern pattern, int key, boolean signal) {
		this.pattern = pattern;
		this.key = key;
		this.signal = signal;
	}
	public Pattern pattern() { return pattern; }
	public int key() { return key; }
	public boolean signal() { return signal; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof MessageRule)) return false;
		MessageRule o = (MessageRule) other;
		return java.util.Objects.equals(pattern, o.pattern) && key == o.key && signal == o.signal;
	}
	@Override public int hashCode() { return java.util.Objects.hash(pattern, key, signal); }
	@Override public String toString() { return "MessageRule[" + "pattern=" + pattern + ", " + "key=" + key + ", " + "signal=" + signal + "]"; }
}
    static final class MessageReading {
	private final Pattern pattern;
	private final String label;
	public MessageReading(Pattern pattern, String label) {
		this.pattern = pattern;
		this.label = label;
	}
	public Pattern pattern() { return pattern; }
	public String label() { return label; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof MessageReading)) return false;
		MessageReading o = (MessageReading) other;
		return java.util.Objects.equals(pattern, o.pattern) && java.util.Objects.equals(label, o.label);
	}
	@Override public int hashCode() { return java.util.Objects.hash(pattern, label); }
	@Override public String toString() { return "MessageReading[" + "pattern=" + pattern + ", " + "label=" + label + "]"; }
}
    static final class VarRule {
	private final boolean varp;
	private final int id;
	private final String label;
	public VarRule(boolean varp, int id, String label) {
		this.varp = varp;
		this.id = id;
		this.label = label;
	}
	public boolean varp() { return varp; }
	public int id() { return id; }
	public String label() { return label; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof VarRule)) return false;
		VarRule o = (VarRule) other;
		return varp == o.varp && id == o.id && java.util.Objects.equals(label, o.label);
	}
	@Override public int hashCode() { return java.util.Objects.hash(varp, id, label); }
	@Override public String toString() { return "VarRule[" + "varp=" + varp + ", " + "id=" + id + ", " + "label=" + label + "]"; }
}
    static final class VarCounter {
	private final boolean varp;
	private final int id;
	private final int key;
	private final int maxStep;
	public VarCounter(boolean varp, int id, int key, int maxStep) {
		this.varp = varp;
		this.id = id;
		this.key = key;
		this.maxStep = maxStep;
	}
	public boolean varp() { return varp; }
	public int id() { return id; }
	public int key() { return key; }
	public int maxStep() { return maxStep; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof VarCounter)) return false;
		VarCounter o = (VarCounter) other;
		return varp == o.varp && id == o.id && key == o.key && maxStep == o.maxStep;
	}
	@Override public int hashCode() { return java.util.Objects.hash(varp, id, key, maxStep); }
	@Override public String toString() { return "VarCounter[" + "varp=" + varp + ", " + "id=" + id + ", " + "key=" + key + ", " + "maxStep=" + maxStep + "]"; }
}
    static final class VarPresence {
	private final boolean varp;
	private final int id;
	private final int min;
	private final int max;
	public VarPresence(boolean varp, int id, int min, int max) {
		this.varp = varp;
		this.id = id;
		this.min = min;
		this.max = max;
	}
	public boolean varp() { return varp; }
	public int id() { return id; }
	public int min() { return min; }
	public int max() { return max; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof VarPresence)) return false;
		VarPresence o = (VarPresence) other;
		return varp == o.varp && id == o.id && min == o.min && max == o.max;
	}
	@Override public int hashCode() { return java.util.Objects.hash(varp, id, min, max); }
	@Override public String toString() { return "VarPresence[" + "varp=" + varp + ", " + "id=" + id + ", " + "min=" + min + ", " + "max=" + max + "]"; }
}

    private final String id, displayName, unitLabel;
    private final int iconItemId;
    private final Set<String> skills;
    private final Set<Integer> mapRegions, tileRegions, keepAlive;
    private final int minPlane;
    private final List<MessageRule> messages;
    private final List<MessageReading> messageReadings;
    private final Map<Integer, String> itemCounters;
    private final Set<Long> lapTiles;
    private final Map<Integer, String> rares;
    private final int petItemId;
    private final boolean acceptsLoot;
    private final Set<Integer> logged;
    private final int lapKey;
    private final int gemStallKey;
    private final List<VarCounter> varCounters;
    private final List<VarRule> varReadings;
    private final List<VarPresence> varPresence;
    private final Map<Integer, String> labels;


    private RuleAdapter(Builder b) {
        id = b.id; displayName = b.displayName; unitLabel = b.unitLabel; iconItemId = b.iconItemId;
        skills = Set.copyOf(b.skills); mapRegions = Set.copyOf(b.mapRegions); tileRegions = Set.copyOf(b.tileRegions);
        keepAlive = Set.copyOf(b.keepAlive); minPlane = b.minPlane; messages = List.copyOf(b.messages);
        messageReadings = List.copyOf(b.messageReadings); itemCounters = Map.copyOf(b.itemCounters);
        lapTiles = Set.copyOf(b.lapTiles); lapKey = b.lapKey; varCounters = List.copyOf(b.varCounters);
        gemStallKey = b.gemStallKey;
        varReadings = List.copyOf(b.varReadings); varPresence = List.copyOf(b.varPresence); labels = Map.copyOf(b.labels);
        rares = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(b.rares)); petItemId = b.petItemId;
        acceptsLoot = b.acceptsLoot; logged = Set.copyOf(b.logged);
        if (skills.isEmpty()) throw new IllegalArgumentException("rule adapter " + id + " needs a skill");
    }

    public static Builder builder(String id, String displayName) { return new Builder(id, displayName); }

    @Override public String id() { return id; }
    @Override public String displayName() { return displayName; }
    @Override public int iconItemId() { return iconItemId; }
    @Override public Set<String> attributableSkills() { return skills; }
    @Override public boolean gathers() { return false; }
    @Override public String unitLabel() { return unitLabel; }
    @Override public String itemLabel(int key) { return labels.get(key); }
    @Override public Tracker newTracker() { return new RuleTracker(); }
    @Override public Map<Integer, String> rares() { return rares; }
    @Override public int petItemId() { return petItemId; }
    @Override public boolean acceptsLoot() { return acceptsLoot; }
    @Override public boolean logs(int key) { return logged.contains(key); }

    /** Varbits ({@code false}) and varps ({@code true}) this adapter reads, so the host can poll exactly these. */
    public List<int[]> vars() {
        List<int[]> out = new ArrayList<>();
        for (VarCounter c : varCounters) out.add(new int[] {c.varp() ? 1 : 0, c.id()});
        for (VarRule r : varReadings) out.add(new int[] {r.varp() ? 1 : 0, r.id()});
        for (VarPresence p : varPresence) out.add(new int[] {p.varp() ? 1 : 0, p.id()});
        return out;
    }

    static int region(int x, int y) { return ((x >> 6) << 8) | (y >> 6); }
    static long tile(int x, int y, int plane) { return ((long) plane << 40) | ((long) x << 20) | y; }

    private final class RuleTracker implements Tracker {
        private boolean placeByMap, placeByTile;
        private int plane = -1;
        private long lastTile = Long.MIN_VALUE;
        private Map<Integer, Integer> baseline;
        private final Map<Long, Integer> vars = new HashMap<>();
        private final Map<String, Long> captured = new LinkedHashMap<>();

        @Override public boolean present() {
            boolean place = (!mapRegions.isEmpty() && placeByMap) || (!tileRegions.isEmpty() && placeByTile);
            if (place && plane >= minPlane) return true;
            for (VarPresence p : varPresence) {
                Integer v = vars.get(((p.varp() ? 1L : 0L) << 32) | p.id());
                if (v != null && v >= p.min() && v <= p.max()) return true;
            }
            return false;
        }

        @Override public Map<String, Long> readings() {
            Map<String, Long> out = new LinkedHashMap<>(captured);
            for (VarRule r : varReadings) {
                Integer v = vars.get(((r.varp() ? 1L : 0L) << 32) | r.id());
                if (v != null) out.put(r.label(), (long) v);
            }
            return out;
        }

        @Override public Result observe(Observation o, boolean transfer) {
            List<Resolution> out = new ArrayList<>();
            Set<SignalKind> signals = Set.of();
            if (gemStallKey != 0) {
                if (transfer || o instanceof Observation.Bank && ((Observation.Bank) o).open()) gemStallClick = null;
                else if (o instanceof Observation.GemStallInteraction) gemStallClick = ((Observation.GemStallInteraction) o).stealing() ? ((Observation.GemStallInteraction) o) : null;
                else if (gemStallClick != null && o instanceof Observation.XpGain && ((Observation.XpGain) o).skill().equals("Thieving")) {
                    long elapsed = ((Observation.XpGain) o).tick() - gemStallClick.tick();
                    gemStallClick = null;
                    if (elapsed >= 0 && elapsed <= Activities.THIEVING_CLICK_TICKS && ((Observation.XpGain) o).delta() == Activities.GEM_STALL_XP) {
                        return new Result(Set.of(SignalKind.CHAT),
                            List.of(new Resolution(ResolutionType.COUNT, gemStallKey, 1, ((Observation.XpGain) o).tick())));
                    }
                }
            }
            if (o instanceof Observation.Place) {
                plane = ((Observation.Place) o).plane();
                placeByMap = false;
                for (int r : ((Observation.Place) o).mapRegions()) if (mapRegions.contains(r)) { placeByMap = true; break; }
            } else if (o instanceof Observation.Position) {
                plane = ((Observation.Position) o).plane();
                placeByTile = tileRegions.contains(region(((Observation.Position) o).x(), ((Observation.Position) o).y()));
                lastTile = tile(((Observation.Position) o).x(), ((Observation.Position) o).y(), ((Observation.Position) o).plane());
            } else if (o instanceof Observation.Chat) {
                String text = TAGS.matcher(((Observation.Chat) o).text()).replaceAll("").trim();
                for (MessageRule rule : messages) {
                    if (rule.pattern().matcher(text).matches()) {
                        out.add(new Resolution(ResolutionType.COUNT, rule.key(), 1, o.tick()));
                        if (rule.signal()) signals = Set.of(SignalKind.CHAT);
                        break;
                    }
                }
                for (MessageReading reading : messageReadings) {
                    Matcher m = reading.pattern().matcher(text);
                    if (m.matches()) {
                        try { captured.put(reading.label(), Long.parseLong(m.group(1).replace(",", ""))); }
                        catch (NumberFormatException ignored) { /* not a number: nothing is recorded */ }
                    }
                }
            } else if (o instanceof Observation.XpGain) {
                if (lapKey != 0 && skills.contains(((Observation.XpGain) o).skill()) && lapTiles.contains(lastTile)) {
                    out.add(new Resolution(ResolutionType.COUNT, lapKey, 1, o.tick()));
                    signals = Set.of(SignalKind.CHAT);
                }
            } else if (o instanceof Observation.Animation) {
                if (keepAlive.contains(((Observation.Animation) o).animationId())) signals = Set.of(SignalKind.KEEPALIVE);
            } else if (o instanceof Observation.Var) {
                long key = ((((Observation.Var) o).varp() ? 1L : 0L) << 32) | ((Observation.Var) o).id();
                Integer before = vars.put(key, ((Observation.Var) o).value());
                for (VarCounter c : varCounters) {
                    // A fall larger than maxStep is a reset (task cancelled or replaced), never events.
                    if (c.varp() == ((Observation.Var) o).varp() && c.id() == ((Observation.Var) o).id() && before != null && ((Observation.Var) o).value() < before && ((Observation.Var) o).value() >= 0
                            && before - ((Observation.Var) o).value() <= c.maxStep()) {
                        out.add(new Resolution(ResolutionType.COUNT, c.key(), before - ((Observation.Var) o).value(), o.tick()));
                        signals = Set.of(SignalKind.CHAT);
                    }
                }
            } else if (o instanceof Observation.Inventory && !itemCounters.isEmpty()) {
                Map<Integer, Integer> now = new HashMap<>();
                for (Integer item : itemCounters.keySet()) now.put(item, ((Observation.Inventory) o).counts().getOrDefault(item, 0));
                Map<Integer, Integer> before = baseline;
                baseline = now;
                boolean placeBound = !mapRegions.isEmpty() || !tileRegions.isEmpty() || !varPresence.isEmpty();
                if (before != null && !transfer && (!placeBound || present())) {
                    for (Integer item : itemCounters.keySet()) {
                        int change = now.get(item) - before.getOrDefault(item, 0);
                        if (change > 0) out.add(new Resolution(ResolutionType.COUNT, item, change, o.tick()));
                    }
                }
            }
            return signals.isEmpty() && out.isEmpty() ? Result.NONE : new Result(signals, out);
        }

        @Override public List<Resolution> flush() { return List.of(); }
        private Observation.GemStallInteraction gemStallClick;

        @Override public void rebaseline() {
            baseline = null;
            gemStallClick = null;
        }
    }

    public static final class Builder {
        private final String id, displayName;
        private String unitLabel = "Events";
        private int iconItemId;
        private final Set<String> skills = new LinkedHashSet<>();
        private final Set<Integer> mapRegions = new LinkedHashSet<>(), tileRegions = new LinkedHashSet<>(),
            keepAlive = new LinkedHashSet<>();
        private int minPlane;
        private final List<MessageRule> messages = new ArrayList<>();
        private final List<MessageReading> messageReadings = new ArrayList<>();
        private final Map<Integer, String> itemCounters = new LinkedHashMap<>();
        private final Set<Long> lapTiles = new LinkedHashSet<>();
        private int lapKey;
        private int gemStallKey;
        private final List<VarCounter> varCounters = new ArrayList<>();
        private final List<VarRule> varReadings = new ArrayList<>();
        private final List<VarPresence> varPresence = new ArrayList<>();
        private final Map<Integer, String> labels = new LinkedHashMap<>();
        private int nextKey = -1;
        private final Map<Integer, String> rares = new LinkedHashMap<>();
        private int petItemId;
        private boolean acceptsLoot;
        private final Set<Integer> logged = new LinkedHashSet<>();
        public Builder rare(int itemId, String name) { rares.put(itemId, name); return this; }
        public Builder pet(int itemId, String name) { rares.put(itemId, name); petItemId = itemId; return this; }
        public Builder acceptsLoot() { acceptsLoot = true; return this; }
        /** Each new count of {@code label} goes on the session timeline. */
        public Builder logCounts(String... countLabels) { for (String l : countLabels) logged.add(keyFor(l)); return this; }

        private Builder(String id, String displayName) {
            this.id = Objects.requireNonNull(id);
            this.displayName = Objects.requireNonNull(displayName);
        }
        public Builder icon(int itemId) { iconItemId = itemId; return this; }
        public Builder unit(String label) { unitLabel = label; return this; }
        public Builder skills(String... names) { skills.addAll(List.of(names)); return this; }
        public Builder mapRegions(int... regions) { for (int r : regions) mapRegions.add(r); return this; }
        public Builder tileRegions(int... regions) { for (int r : regions) tileRegions.add(r); return this; }
        public Builder minPlane(int plane) { minPlane = plane; return this; }
        public Builder keepAlive(Set<Integer> animations) { keepAlive.addAll(animations); return this; }
        /** A game message that counts one event under {@code label}; {@code signal} if it proves the activity. */
        public Builder countMessage(String label, boolean signal, String regex) {
            int key = keyFor(label);
            messages.add(new MessageRule(Pattern.compile(regex), key, signal));
            return this;
        }
        /** A number captured by group 1 of {@code regex}, shown as an observed reading. */
        public Builder readMessage(String label, String regex) {
            messageReadings.add(new MessageReading(Pattern.compile(regex), label));
            return this;
        }
        public Builder countItem(int itemId, String label) { itemCounters.put(itemId, label); labels.put(itemId, label); return this; }
        public Builder countGemStall(String label) { gemStallKey = keyFor(label); return this; }
        public Builder lapTile(int x, int y, int plane) { lapTiles.add(tile(x, y, plane)); if (lapKey == 0) lapKey = keyFor("Laps"); return this; }
        public Builder countVarFall(boolean varp, int varId, String label, int maxStep) {
            varCounters.add(new VarCounter(varp, varId, keyFor(label), maxStep));
            return this;
        }
        /** Present while any listed var holds a value in [min, max]. */
        public Builder presentWhileVar(boolean varp, int min, int max, int... varIds) {
            for (int id : varIds) varPresence.add(new VarPresence(varp, id, min, max));
            return this;
        }
        public Builder readVar(boolean varp, int varId, String label) { varReadings.add(new VarRule(varp, varId, label)); return this; }
        private int keyFor(String label) {
            for (Map.Entry<Integer, String> e : labels.entrySet()) if (e.getKey() < 0 && e.getValue().equals(label)) return e.getKey();
            int key = nextKey--;
            labels.put(key, label);
            return key;
        }
        public RuleAdapter build() { return new RuleAdapter(this); }
    }
}
