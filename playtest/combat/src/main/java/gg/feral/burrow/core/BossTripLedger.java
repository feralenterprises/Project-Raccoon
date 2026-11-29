package gg.feral.burrow.core;

import java.util.*;

/**
 * A source-preserving, account-neutral projection of individual boss trips.
 * Consumed potion doses are grouped by family; raw events retain the exact bottle ID and price.
 * This class never infers kills from drops, supply use from bank changes, or
 * historical events from Collection Log unlocks. The authenticated host owns
 * its account partition, durable storage and event provenance.
 *
 * No RuneLite, Swing, network or price feed dependencies.
 */
public final class BossTripLedger {
    public BossTripLedger() {}

    public enum Kind { START, FINISH, INTERRUPT, VERIFIED_KILL, LOOT, SUPPLY, DEATH }
    public static final class Event {
	private final String eventId;
	private final String loginEpoch;
	private final String tripId;
	private final String boss;
	private final Kind kind;
	private final long atMillis;
	private final int itemId;
	private final String itemName;
	private final long quantity;
	private final String unit;
	private final String source;
	private final Long unitPriceGp;
	private final long priceAtMillis;
	public String eventId() { return eventId; }
	public String loginEpoch() { return loginEpoch; }
	public String tripId() { return tripId; }
	public String boss() { return boss; }
	public Kind kind() { return kind; }
	public long atMillis() { return atMillis; }
	public int itemId() { return itemId; }
	public String itemName() { return itemName; }
	public long quantity() { return quantity; }
	public String unit() { return unit; }
	public String source() { return source; }
	public Long unitPriceGp() { return unitPriceGp; }
	public long priceAtMillis() { return priceAtMillis; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Event)) return false;
		Event o = (Event) other;
		return java.util.Objects.equals(eventId, o.eventId) && java.util.Objects.equals(loginEpoch, o.loginEpoch) && java.util.Objects.equals(tripId, o.tripId) && java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(kind, o.kind) && atMillis == o.atMillis && itemId == o.itemId && java.util.Objects.equals(itemName, o.itemName) && quantity == o.quantity && java.util.Objects.equals(unit, o.unit) && java.util.Objects.equals(source, o.source) && java.util.Objects.equals(unitPriceGp, o.unitPriceGp) && priceAtMillis == o.priceAtMillis;
	}
	@Override public int hashCode() { return java.util.Objects.hash(eventId, loginEpoch, tripId, boss, kind, atMillis, itemId, itemName, quantity, unit, source, unitPriceGp, priceAtMillis); }
	@Override public String toString() { return "Event[" + "eventId=" + eventId + ", " + "loginEpoch=" + loginEpoch + ", " + "tripId=" + tripId + ", " + "boss=" + boss + ", " + "kind=" + kind + ", " + "atMillis=" + atMillis + ", " + "itemId=" + itemId + ", " + "itemName=" + itemName + ", " + "quantity=" + quantity + ", " + "unit=" + unit + ", " + "source=" + source + ", " + "unitPriceGp=" + unitPriceGp + ", " + "priceAtMillis=" + priceAtMillis + "]"; }

        public Event(String eventId, String loginEpoch, String tripId, String boss, Kind kind, long atMillis, int itemId, String itemName, long quantity, String unit, String source, Long unitPriceGp, long priceAtMillis) {
            if (blank(eventId) || eventId.length() > 200 || blank(loginEpoch) || loginEpoch.length() > 200 ||
                blank(boss) || boss.length() > 120 || kind == null || atMillis <= 0 ||
                source == null || source.isBlank() || source.length() > 240)
                throw new IllegalArgumentException("event identity, account epoch or source");
            if (tripId == null || tripId.length() > 200) throw new IllegalArgumentException("trip ID");
            if (kind == Kind.LOOT || kind == Kind.SUPPLY) {
                if (itemId <= 0 || blank(itemName) || itemName.length() > 120 ||
                    blank(unit) || unit.length() > 40 || quantity <= 0)
                    throw new IllegalArgumentException("item event");
            } else if (kind == Kind.VERIFIED_KILL) {
                if (quantity <= 0 || !source.startsWith("VERIFIED"))
                    throw new IllegalArgumentException("kill requires verified delta");
            } else if (kind == Kind.DEATH) {
                if (quantity != 1) throw new IllegalArgumentException("one witnessed death");
            } else if (quantity != 0) throw new IllegalArgumentException("non-item lifecycle quantity");
            if (kind != Kind.LOOT && kind != Kind.SUPPLY && (itemId != 0 || unitPriceGp != null))
                throw new IllegalArgumentException("non-item event carries item or price");
            if (unitPriceGp != null && (unitPriceGp < 0 || priceAtMillis <= 0))
                throw new IllegalArgumentException("unverifiable price");
            if (unitPriceGp == null && priceAtMillis != 0)
                throw new IllegalArgumentException("price timestamp without quote");
            if (tripId.isBlank() && (kind != Kind.LOOT && kind != Kind.SUPPLY || !boss.equals("Unassigned")))
                throw new IllegalArgumentException("unassigned observation must not claim a boss");
		this.eventId = eventId;
		this.loginEpoch = loginEpoch;
		this.tripId = tripId;
		this.boss = boss;
		this.kind = kind;
		this.atMillis = atMillis;
		this.itemId = itemId;
		this.itemName = itemName;
		this.quantity = quantity;
		this.unit = unit;
		this.source = source;
		this.unitPriceGp = unitPriceGp;
		this.priceAtMillis = priceAtMillis;
	}
        private static boolean blank(String value) { return value == null || value.isBlank(); }
    }

    public static final class Item {
	private final int itemId;
	private final String name;
	private final String unit;
	private final long quantity;
	private final OptionalLong gpEquivalent;
	public Item(int itemId, String name, String unit, long quantity, OptionalLong gpEquivalent) {
		this.itemId = itemId;
		this.name = name;
		this.unit = unit;
		this.quantity = quantity;
		this.gpEquivalent = gpEquivalent;
	}
	public int itemId() { return itemId; }
	public String name() { return name; }
	public String unit() { return unit; }
	public long quantity() { return quantity; }
	public OptionalLong gpEquivalent() { return gpEquivalent; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Item)) return false;
		Item o = (Item) other;
		return itemId == o.itemId && java.util.Objects.equals(name, o.name) && java.util.Objects.equals(unit, o.unit) && quantity == o.quantity && java.util.Objects.equals(gpEquivalent, o.gpEquivalent);
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, name, unit, quantity, gpEquivalent); }
	@Override public String toString() { return "Item[" + "itemId=" + itemId + ", " + "name=" + name + ", " + "unit=" + unit + ", " + "quantity=" + quantity + ", " + "gpEquivalent=" + gpEquivalent + "]"; }
}
    public static final class Trip {
	private final String id;
	private final String boss;
	private final String loginEpoch;
	private final long startMillis;
	private final OptionalLong endMillis;
	private final OptionalLong verifiedKills;
	private final long observedDeaths;
	private final List<Item> loot;
	private final List<Item> supplies;
	private final String endReason;
	private final boolean interrupted;
	public String id() { return id; }
	public String boss() { return boss; }
	public String loginEpoch() { return loginEpoch; }
	public long startMillis() { return startMillis; }
	public OptionalLong endMillis() { return endMillis; }
	public OptionalLong verifiedKills() { return verifiedKills; }
	public long observedDeaths() { return observedDeaths; }
	public List<Item> loot() { return loot; }
	public List<Item> supplies() { return supplies; }
	public String endReason() { return endReason; }
	public boolean interrupted() { return interrupted; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Trip)) return false;
		Trip o = (Trip) other;
		return java.util.Objects.equals(id, o.id) && java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(loginEpoch, o.loginEpoch) && startMillis == o.startMillis && java.util.Objects.equals(endMillis, o.endMillis) && java.util.Objects.equals(verifiedKills, o.verifiedKills) && observedDeaths == o.observedDeaths && java.util.Objects.equals(loot, o.loot) && java.util.Objects.equals(supplies, o.supplies) && java.util.Objects.equals(endReason, o.endReason) && interrupted == o.interrupted;
	}
	@Override public int hashCode() { return java.util.Objects.hash(id, boss, loginEpoch, startMillis, endMillis, verifiedKills, observedDeaths, loot, supplies, endReason, interrupted); }
	@Override public String toString() { return "Trip[" + "id=" + id + ", " + "boss=" + boss + ", " + "loginEpoch=" + loginEpoch + ", " + "startMillis=" + startMillis + ", " + "endMillis=" + endMillis + ", " + "verifiedKills=" + verifiedKills + ", " + "observedDeaths=" + observedDeaths + ", " + "loot=" + loot + ", " + "supplies=" + supplies + ", " + "endReason=" + endReason + ", " + "interrupted=" + interrupted + "]"; }

        public Trip(String id, String boss, String loginEpoch, long startMillis, OptionalLong endMillis, OptionalLong verifiedKills, long observedDeaths, List<Item> loot, List<Item> supplies, String endReason, boolean interrupted) { loot = List.copyOf(loot); supplies = List.copyOf(supplies);
		this.id = id;
		this.boss = boss;
		this.loginEpoch = loginEpoch;
		this.startMillis = startMillis;
		this.endMillis = endMillis;
		this.verifiedKills = verifiedKills;
		this.observedDeaths = observedDeaths;
		this.loot = loot;
		this.supplies = supplies;
		this.endReason = endReason;
		this.interrupted = interrupted;
	}
        public boolean incomplete() { return interrupted || endMillis.isEmpty(); }
        public boolean witnessedDeathWithoutVerifiedKill() { return observedDeaths > 0 && verifiedKills.isEmpty(); }
    }
    public static final class BossTotals {
	private final String boss;
	private final int recordedTrips;
	private final long observedDeaths;
	private final OptionalLong verifiedKills;
	private final long firstObservedMillis;
	private final List<Item> loot;
	private final List<Item> supplies;
	private final OptionalLong recordedGrossGp;
	private final OptionalLong recordedSupplyCostGp;
	private final OptionalLong recordedNetGp;
	public String boss() { return boss; }
	public int recordedTrips() { return recordedTrips; }
	public long observedDeaths() { return observedDeaths; }
	public OptionalLong verifiedKills() { return verifiedKills; }
	public long firstObservedMillis() { return firstObservedMillis; }
	public List<Item> loot() { return loot; }
	public List<Item> supplies() { return supplies; }
	public OptionalLong recordedGrossGp() { return recordedGrossGp; }
	public OptionalLong recordedSupplyCostGp() { return recordedSupplyCostGp; }
	public OptionalLong recordedNetGp() { return recordedNetGp; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof BossTotals)) return false;
		BossTotals o = (BossTotals) other;
		return java.util.Objects.equals(boss, o.boss) && recordedTrips == o.recordedTrips && observedDeaths == o.observedDeaths && java.util.Objects.equals(verifiedKills, o.verifiedKills) && firstObservedMillis == o.firstObservedMillis && java.util.Objects.equals(loot, o.loot) && java.util.Objects.equals(supplies, o.supplies) && java.util.Objects.equals(recordedGrossGp, o.recordedGrossGp) && java.util.Objects.equals(recordedSupplyCostGp, o.recordedSupplyCostGp) && java.util.Objects.equals(recordedNetGp, o.recordedNetGp);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, recordedTrips, observedDeaths, verifiedKills, firstObservedMillis, loot, supplies, recordedGrossGp, recordedSupplyCostGp, recordedNetGp); }
	@Override public String toString() { return "BossTotals[" + "boss=" + boss + ", " + "recordedTrips=" + recordedTrips + ", " + "observedDeaths=" + observedDeaths + ", " + "verifiedKills=" + verifiedKills + ", " + "firstObservedMillis=" + firstObservedMillis + ", " + "loot=" + loot + ", " + "supplies=" + supplies + ", " + "recordedGrossGp=" + recordedGrossGp + ", " + "recordedSupplyCostGp=" + recordedSupplyCostGp + ", " + "recordedNetGp=" + recordedNetGp + "]"; }

        public BossTotals(String boss, int recordedTrips, long observedDeaths, OptionalLong verifiedKills, long firstObservedMillis, List<Item> loot, List<Item> supplies, OptionalLong recordedGrossGp, OptionalLong recordedSupplyCostGp, OptionalLong recordedNetGp) { loot = List.copyOf(loot); supplies = List.copyOf(supplies);
		this.boss = boss;
		this.recordedTrips = recordedTrips;
		this.observedDeaths = observedDeaths;
		this.verifiedKills = verifiedKills;
		this.firstObservedMillis = firstObservedMillis;
		this.loot = loot;
		this.supplies = supplies;
		this.recordedGrossGp = recordedGrossGp;
		this.recordedSupplyCostGp = recordedSupplyCostGp;
		this.recordedNetGp = recordedNetGp;
	}
    }

    private final LinkedHashMap<String,Event> events = new LinkedHashMap<>();
    private final Map<String,Event> starts = new HashMap<>();
    private final Set<String> finished = new HashSet<>();
    private final Map<String, List<Event>> byTrip = new LinkedHashMap<>();

    /**
     * Validate without mutation so durable append can fsync first, then publish.
     * This avoids cloning the growing lifetime journal on every ammunition use.
     */
    boolean canAccept(Event e) {
        Objects.requireNonNull(e, "event");
        if (events.containsKey(e.eventId())) return false;
        if (!e.tripId().isBlank()) {
            Event start = starts.get(e.tripId());
            if (e.kind() == Kind.START) {
                if (start != null) throw new IllegalArgumentException("trip already started");
            } else {
                if (start == null || finished.contains(e.tripId()))
                    throw new IllegalArgumentException("trip absent or closed");
                if (!e.boss().equals(start.boss()) || !e.loginEpoch().equals(start.loginEpoch()) ||
                    e.atMillis() < start.atMillis()) throw new IllegalArgumentException("trip source mismatch");
            }
        }
        return true;
    }

    /** Accepted events are append-only. A re-delivered event with the same ID changes nothing. */
    public boolean accept(Event e) {
        if (!canAccept(e)) return false;
        events.put(e.eventId(), e);
        if (e.kind() == Kind.START) starts.put(e.tripId(), e);
        if (e.kind() == Kind.FINISH || e.kind() == Kind.INTERRUPT) finished.add(e.tripId());
        if (!e.tripId().isBlank()) byTrip.computeIfAbsent(e.tripId(), ignored -> new ArrayList<>()).add(e);
        return true;
    }

    public List<Event> events() { return List.copyOf(events.values()); }
    public List<Event> unassigned() { return events.values().stream().filter(e -> e.tripId().isBlank()).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)); }

    /** Individual trips are not login summaries: one login can contain any number of trips. */
    public List<Trip> trips() {
        var trips = new ArrayList<Trip>();
        for (var entry : byTrip.entrySet()) {
            List<Event> list = entry.getValue();
            Event start = list.get(0);
            Event last = list.get(list.size() - 1);
            boolean interrupted = last.kind() == Kind.INTERRUPT;
            boolean ended = interrupted || last.kind() == Kind.FINISH;
            long kills = list.stream().filter(e -> e.kind() == Kind.VERIFIED_KILL)
                .mapToLong(Event::quantity).reduce(0L, Math::addExact);
            trips.add(new Trip(entry.getKey(), start.boss(), start.loginEpoch(), start.atMillis(),
                ended ? OptionalLong.of(last.atMillis()) : OptionalLong.empty(),
                kills > 0 ? OptionalLong.of(kills) : OptionalLong.empty(),
                list.stream().filter(e -> e.kind() == Kind.DEATH).count(),
                items(list, Kind.LOOT), items(list, Kind.SUPPLY), ended ? last.source() : "", interrupted));
        }
        trips.sort(Comparator.comparingLong(Trip::startMillis).reversed().thenComparing(Trip::id));
        return List.copyOf(trips);
    }

    /**
     * TRIP-DEBRIEF-01: one read-only debrief per recorded trip, derived from this ledger's own events.
     * Unassigned supply observations from the same login inside a trip's window are counted (never added)
     * so the debrief can say tracking was partial.
     */
    public Map<String, TripDebrief.Debrief> debriefs(List<Trip> trips, Set<String> liveTripIds) {
        Map<String, long[]> unassignedTimes = new HashMap<>();
        Map<String, List<Long>> collect = new HashMap<>();
        for (Event e : events.values())
            if (e.tripId().isBlank() && e.kind() == Kind.SUPPLY)
                collect.computeIfAbsent(e.loginEpoch(), ignored -> new ArrayList<>()).add(e.atMillis());
        collect.forEach((login, times) -> {
            long[] sorted = times.stream().mapToLong(Long::longValue).sorted().toArray();
            unassignedTimes.put(login, sorted);
        });
        var out = new LinkedHashMap<String, TripDebrief.Debrief>();
        for (Trip trip : trips) {
            List<Event> list = byTrip.getOrDefault(trip.id(), List.of());
            long windowEnd = trip.endMillis().orElse(list.isEmpty() ? trip.startMillis()
                : list.get(list.size() - 1).atMillis());
            long[] times = unassignedTimes.get(trip.loginEpoch());
            long unattributed = times == null ? 0 : countBetween(times, trip.startMillis(), windowEnd);
            out.put(trip.id(), TripDebrief.of(trip, List.copyOf(list), unattributed, liveTripIds.contains(trip.id())));
        }
        return Collections.unmodifiableMap(out);
    }

    private static long countBetween(long[] sorted, long from, long to) {
        if (to < from) return 0;
        return upper(sorted, to) - lower(sorted, from);
    }
    private static int lower(long[] a, long v) { int i = Arrays.binarySearch(a, v); if (i < 0) return -i - 1; while (i > 0 && a[i - 1] == v) i--; return i; }
    private static int upper(long[] a, long v) { int i = Arrays.binarySearch(a, v); if (i < 0) return -i - 1; while (i < a.length && a[i] == v) i++; return i; }

    /** "Recorded lifetime" means across all supplied trip events, never all OSRS history. */
    public List<BossTotals> bosses() {
        return bosses(trips());
    }

    List<BossTotals> bosses(List<Trip> trips) {
        Map<String, List<Trip>> tripsByBoss = new TreeMap<>();
        for (Trip trip : trips) tripsByBoss.computeIfAbsent(trip.boss(), ignored -> new ArrayList<>()).add(trip);
        var out = new ArrayList<BossTotals>();
        for (var entry : tripsByBoss.entrySet()) {
            String boss = entry.getKey();
            List<Trip> bossTrips = entry.getValue();
            List<Event> related = bossTrips.stream().flatMap(t -> byTrip.get(t.id()).stream()).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));
            long deaths = bossTrips.stream().mapToLong(Trip::observedDeaths).reduce(0L, Math::addExact);
            boolean hasKillEvidence = bossTrips.stream().anyMatch(t -> t.verifiedKills().isPresent());
            OptionalLong kills = hasKillEvidence ? OptionalLong.of(bossTrips.stream()
                .filter(t -> t.verifiedKills().isPresent()).mapToLong(t -> t.verifiedKills().getAsLong()).reduce(0L, Math::addExact))
                : OptionalLong.empty();
            List<Item> loot = items(related, Kind.LOOT), supplies = items(related, Kind.SUPPLY);
            OptionalLong gross = totalValue(loot), cost = totalValue(supplies);
            OptionalLong net = gross.isPresent() && cost.isPresent()
                ? OptionalLong.of(Math.subtractExact(gross.getAsLong(), cost.getAsLong()))
                : OptionalLong.empty();
            out.add(new BossTotals(boss, bossTrips.size(), deaths, kills,
                bossTrips.stream().mapToLong(Trip::startMillis).min().orElseThrow(),
                loot, supplies, gross, cost, net));
        }
        return List.copyOf(out);
    }

    public static OptionalLong totalValue(List<Item> items) {
        if (items.isEmpty() || items.stream().anyMatch(i -> i.gpEquivalent().isEmpty())) return OptionalLong.empty();
        long sum = 0;
        try {
            for (Item item : items) sum = Math.addExact(sum, item.gpEquivalent().getAsLong());
            return OptionalLong.of(sum);
        } catch (ArithmeticException overflow) { return OptionalLong.empty(); }
    }

    static gg.feral.burrow.inventory.SupplyCatalog.Family doseFamily(Event event) {
        return event.kind() == Kind.SUPPLY && event.unit().equals("doses")
            ? gg.feral.burrow.inventory.SupplyCatalog.consumable(event.itemId())
                .filter(gg.feral.burrow.inventory.SupplyCatalog.Family::potion).orElse(null)
            : null;
    }

    static List<Item> items(List<Event> events, Kind kind) {
        final class Key {
	private final int id;
	private final String unit;
	public Key(int id, String unit) {
		this.id = id;
		this.unit = unit;
	}
	public int id() { return id; }
	public String unit() { return unit; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Key)) return false;
		Key o = (Key) other;
		return id == o.id && java.util.Objects.equals(unit, o.unit);
	}
	@Override public int hashCode() { return java.util.Objects.hash(id, unit); }
	@Override public String toString() { return "Key[" + "id=" + id + ", " + "unit=" + unit + "]"; }
}
        final class Acc { String name; long count; long gp; boolean allPriced = true; }
        Map<Key,Acc> grouped = new LinkedHashMap<>();
        for (Event e : events) {
            if (e.kind() != kind) continue;
            String unit = kind == Kind.SUPPLY && e.unit().equals("items") &&
                gg.feral.burrow.inventory.SupplyCatalog.rune(e.itemId()).isPresent() ? "runes" : e.unit();
            // Quantity already counts sips, not bottles. Normalize only recorded dose use:
            // loot, whole bottles, charges and unknown IDs keep their original identity and units.
            var potion = doseFamily(e);
            Key key = new Key(potion == null ? e.itemId() : potion.primary().id(), unit);
            Acc a = grouped.computeIfAbsent(key, ignored -> new Acc());
            if (a.name == null) a.name = potion == null ? e.itemName() : potion.name();
            a.count = Math.addExact(a.count, e.quantity());
            if (e.unitPriceGp() == null) a.allPriced = false;
            else if (a.allPriced) {
                try { a.gp = Math.addExact(a.gp, Math.multiplyExact(e.quantity(), e.unitPriceGp())); }
                catch (ArithmeticException overflow) { a.allPriced = false; }
            }
        }
        var out = new ArrayList<Item>();
        grouped.forEach((k, a) -> out.add(new Item(k.id(), a.name, k.unit(), a.count,
            a.allPriced ? OptionalLong.of(a.gp) : OptionalLong.empty())));
        return List.copyOf(out);
    }
}
