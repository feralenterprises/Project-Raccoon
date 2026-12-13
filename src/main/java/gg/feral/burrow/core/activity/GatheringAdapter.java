package gg.feral.burrow.core.activity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * CA-BUILD-01: one data-driven adapter for "gather an item, get XP" activities (CA-RESEARCH-02, change 6).
 *
 * <p>Counting rule (two witnesses): a rise in a listed item is a verified gain only when the same pairing window
 * also holds the activity's chat line or an accepted XP gain in its skill. {@code gainChat} may be null for an
 * activity with no reliable per-item game message (mining): XP is then the only second witness. A rise with no second witness is not
 * counted. A chat line with no visible item is a hidden gain: not counted, and the total becomes a lower bound.
 * Inventory quantity is never treated as a total; only changes between snapshots are examined, and changes while
 * a bank is open are transfers.
 */
public final class GatheringAdapter implements ActivityAdapter {
    private static final Pattern TAGS = Pattern.compile("<[^>]*>");
    /** A fall this many ticks or fewer after a Drop/Destroy click on the same item is that drop. */
    private static final int DROP_WINDOW_TICKS = 2;

    private final String id, displayName, skill, unitLabel;
    private final int iconItemId, pairingWindowTicks;
    private final Pattern gainChat;
    private final Map<Integer, String> products;
    private final Set<Integer> keepAliveAnimations;
    private Map<Integer, String> rares = Map.of();
    private int petItemId;

    public GatheringAdapter(String id, String displayName, int iconItemId, String skill, String unitLabel,
                            Pattern gainChat, Map<Integer, String> products, Set<Integer> keepAliveAnimations,
                            int pairingWindowTicks) {
        this.id = Objects.requireNonNull(id);
        this.displayName = Objects.requireNonNull(displayName);
        this.iconItemId = iconItemId;
        this.skill = Objects.requireNonNull(skill);
        this.unitLabel = Objects.requireNonNull(unitLabel);
        this.gainChat = gainChat;
        this.products = Map.copyOf(new LinkedHashMap<>(products));
        this.keepAliveAnimations = Set.copyOf(keepAliveAnimations);
        if (this.products.isEmpty() || pairingWindowTicks < 0) throw new IllegalArgumentException("gathering adapter");
        this.pairingWindowTicks = pairingWindowTicks;
    }

    @Override public String id() { return id; }
    @Override public String displayName() { return displayName; }
    @Override public int iconItemId() { return iconItemId; }
    @Override public Set<String> attributableSkills() { return Set.of(skill); }
    @Override public String unitLabel() { return unitLabel; }
    @Override public String itemLabel(int itemId) { return products.get(itemId); }
    @Override public Tracker newTracker() { return new GatherTracker(); }
    @Override public Map<Integer, String> rares() { return rares; }
    @Override public int petItemId() { return petItemId; }

    /** Attach this activity's rare items (ordered) and its skilling pet. Returns this adapter. */
    GatheringAdapter withRares(Map<Integer, String> rareItems, int pet) {
        rares = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(rareItems));
        petItemId = pet;
        return this;
    }

    /** True when {@code text} (colour tags removed) is this activity's "you got one" line. */
    public boolean isGainChat(String text) {
        return gainChat != null && text != null && gainChat.matcher(TAGS.matcher(text).replaceAll("").trim()).matches();
    }

    /** Evidence gathered in adjacent ticks, concluded together once the pairing window has passed. */
    private static final class Cluster {
        final long firstTick;
        long lastTick;
        final Map<Integer, Long> rises = new LinkedHashMap<>();
        int chat, xp;
        Cluster(long tick) { firstTick = tick; lastTick = tick; }
    }

    private final class GatherTracker implements Tracker {
        private Map<Integer, Integer> baseline;
        private Cluster cluster;
        private final Map<Integer, Long> dropClicks = new HashMap<>();

        @Override public Result observe(Observation o, boolean transfer) {
            List<Resolution> out = new ArrayList<>();
            if (cluster != null && o.tick() > cluster.lastTick + pairingWindowTicks) conclude(out);
            Set<SignalKind> signals = Set.of();
            if (o instanceof Observation.Chat) {
                if (isGainChat(((Observation.Chat) o).text())) { touch(o.tick()).chat++; signals = Set.of(SignalKind.CHAT); }
            } else if (o instanceof Observation.XpGain) {
                if (skill.equals(((Observation.XpGain) o).skill())) { touch(o.tick()).xp++; signals = Set.of(SignalKind.XP); }
            } else if (o instanceof Observation.Animation) {
                if (keepAliveAnimations.contains(((Observation.Animation) o).animationId())) signals = Set.of(SignalKind.KEEPALIVE);
            } else if (o instanceof Observation.ItemAction) {
                String option = ((Observation.ItemAction) o).option().toLowerCase(Locale.ROOT);
                if (products.containsKey(((Observation.ItemAction) o).itemId()) && (option.startsWith("drop") || option.startsWith("destroy")))
                    dropClicks.put(((Observation.ItemAction) o).itemId(), o.tick());
            } else if (o instanceof Observation.Inventory) {
                signals = inventory(((Observation.Inventory) o), transfer, out);
            }
            return signals.isEmpty() && out.isEmpty() ? Result.NONE : new Result(signals, out);
        }

        private Set<SignalKind> inventory(Observation.Inventory inventory, boolean transfer, List<Resolution> out) {
            Map<Integer, Integer> now = new HashMap<>();
            for (Integer item : products.keySet()) {
                int quantity = inventory.counts().getOrDefault(item, 0);
                if (quantity > 0) now.put(item, quantity);
            }
            Map<Integer, Integer> before = baseline;
            baseline = now;
            // First sight after login/pause, or a bank transfer: move the baseline, count nothing.
            if (before == null || transfer) return Set.of();
            for (Integer item : products.keySet()) {
                long change = (long) now.getOrDefault(item, 0) - before.getOrDefault(item, 0);
                if (change > 0) {
                    touch(inventory.tick()).rises.merge(item, change, Long::sum);
                } else if (change < 0) {
                    Long click = dropClicks.get(item);
                    boolean wasDropped = click != null && inventory.tick() - click <= DROP_WINDOW_TICKS;
                    out.add(new Resolution(wasDropped ? ResolutionType.DROPPED : ResolutionType.UNEXPLAINED_FALL,
                        item, -change, inventory.tick()));
                }
            }
            // A rise is not a signal by itself (it may be a pickup). It becomes one only if the pairing window
            // concludes it was a verified GAIN; the engine treats that resolution as the ITEM signal.
            return Set.of();
        }

        private Cluster touch(long tick) {
            if (cluster == null) cluster = new Cluster(tick);
            cluster.lastTick = Math.max(cluster.lastTick, tick);
            return cluster;
        }

        private void conclude(List<Resolution> out) {
            Cluster c = cluster;
            cluster = null;
            if (c == null) return;
            long risen = c.rises.values().stream().mapToLong(Long::longValue).sum();
            boolean witnessed = c.chat > 0 || c.xp > 0;
            if (risen > 0) {
                ResolutionType type = witnessed ? ResolutionType.GAIN : ResolutionType.UNVERIFIED_RISE;
                c.rises.forEach((item, quantity) -> out.add(new Resolution(type, item, quantity, c.firstTick)));
            }
            // The chat line announces one gained item each. More lines than visible items means some went
            // somewhere TPT cannot see. XP alone is not proof of a hidden item (lamps, other sources).
            if (c.chat > risen) out.add(new Resolution(ResolutionType.HIDDEN_GAIN, 0, c.chat - risen, c.firstTick));
        }

        @Override public List<Resolution> flush() {
            List<Resolution> out = new ArrayList<>();
            conclude(out);
            return out;
        }

        @Override public void rebaseline() {
            baseline = null;
            dropClicks.clear();
        }
    }
}
