package pf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** One immutable observation frame. A missing or stale count is never an exact zero. */
public final class Snapshot {
    public enum Truth { MET, UNMET, UNKNOWN }

    static final class Quantity {
        final long lower;
        final boolean exact;
        Quantity(long lower, boolean exact) { this.lower = lower; this.exact = exact; }
        Truth test(long amount) {
            if (lower >= amount) return Truth.MET;
            return exact ? Truth.UNMET : Truth.UNKNOWN;
        }
    }

    private enum Evidence { VERIFIED, ABSENT, PARTIAL, UNKNOWN, STALE, CONFLICT }

    private static final Quantity UNKNOWN = new Quantity(0, false);
    public final String authority, account, membership, world, type;
    public final long epoch, revision;
    final Map<String, Quantity> values;
    final Set<String> conflicts, verifiedActions;
    final Map<String, String> choices;
    final boolean avoidRisk, avoidPartner, avoidMarket, completeHoldings, completeQuests;

    public Snapshot(Map<String, Object> root) {
        if (!"pathfinder.engine.account/1".equals(root.get("schema"))) throw new IllegalArgumentException("snapshot schema");
        authority = Catalog.key(root.get("authority"));
        account = Catalog.key(root.get("account"));
        epoch = Catalog.unsigned(root.get("epoch"));
        revision = Catalog.unsigned(root.get("revision"));
        membership = access(root.get("membership"), "MEMBERS", "F2P");
        world = access(root.get("world"), "MEMBERS", "F2P");
        type = access(root.get("accountType"), "MAIN", "IRONMAN");
        Map<String, Quantity> counts = new TreeMap<>();
        Set<String> inconsistent = new TreeSet<>();
        for (String field : List.of("membership", "world", "accountType")) {
            if ("CONFLICT".equals(Catalog.optionalObject(root.get(field)).get("status"))) inconsistent.add(field);
        }
        Catalog.optionalObject(root.get("facts")).forEach((k, v) -> {
            Catalog.key(k);
            if (k.startsWith("item:")) throw new IllegalArgumentException("items belong in containers");
            Map<String, Object> evidence = Catalog.object(v);
            Evidence state = evidence(evidence);
            if (state == Evidence.CONFLICT) inconsistent.add(k);
            Quantity q = quantity(evidence);
            if ((k.startsWith("quest:") || k.startsWith("stage:") || k.startsWith("unlock:")) && q.lower > 1)
                throw new IllegalArgumentException("boolean fact outside bounds " + k);
            if (k.startsWith("xp:") && q.lower > 200_000_000L) throw new IllegalArgumentException("XP outside bounds " + k);
            counts.put(k, q);
        });
        Map<String, Object> containers = Catalog.optionalObject(root.get("containers"));
        boolean allComplete = true;
        for (String name : List.of("bank", "inventory", "equipment")) {
            Map<String, Object> container = Catalog.optionalObject(containers.get(name));
            String coverage = Catalog.allowed(Map.of("coverage", container.getOrDefault("coverage", "UNKNOWN")),
                    "coverage", "COMPLETE", "PARTIAL", "UNKNOWN", "STALE", "CONFLICT");
            allComplete &= "COMPLETE".equals(coverage);
            if ("CONFLICT".equals(coverage)) inconsistent.add("container:" + name);
            for (Map.Entry<String, Object> row : Catalog.optionalObject(container.get("items")).entrySet()) {
                String key = Catalog.key(row.getKey());
                if (!key.matches("item:[1-9][0-9]*")) throw new IllegalArgumentException("invalid item key " + key);
                long n = Catalog.unsigned(row.getValue());
                if ("COMPLETE".equals(coverage) || "PARTIAL".equals(coverage)) {
                    long prior = counts.getOrDefault(key, UNKNOWN).lower;
                    counts.put(key, new Quantity(Math.addExact(prior, n), false));
                }
            }
        }
        completeHoldings = allComplete;
        if (allComplete) counts.replaceAll((k, v) -> k.startsWith("item:") ? new Quantity(v.lower, true) : v);
        String questCoverage = Catalog.allowed(Map.of("coverage", root.getOrDefault("questCoverage", "UNKNOWN")),
                "coverage", "COMPLETE", "PARTIAL", "UNKNOWN");
        completeQuests = questCoverage.equals("COMPLETE");
        if ("F2P".equals(membership) && "MEMBERS".equals(world)) inconsistent.add("membership/world");
        Quantity coins = counts.get("gp");
        long evidencedCoins = counts.getOrDefault("item:995", UNKNOWN).lower;
        if (coins != null && ((coins.exact && coins.lower < evidencedCoins)
                || (allComplete && coins.lower > evidencedCoins))) {
            inconsistent.add("gp/container-holdings");
            counts.put("gp", UNKNOWN);
        } else if (coins == null || !coins.exact) {
            long observed = coins == null ? 0 : coins.lower;
            counts.put("gp", new Quantity(Math.max(observed, evidencedCoins), allComplete));
        }
        values = Collections.unmodifiableMap(counts);
        conflicts = Set.copyOf(inconsistent);
        Set<String> confirmed = new TreeSet<>();
        for (Object id : Catalog.list(root.getOrDefault("verifiedActions", List.of()))) confirmed.add(Catalog.key(id));
        verifiedActions = Set.copyOf(confirmed);
        Map<String, Object> settings = Catalog.optionalObject(root.get("preferences"));
        Map<String, String> prefs = new TreeMap<>();
        Catalog.optionalObject(settings.get("choices")).forEach((k, v) -> prefs.put(Catalog.key(k), Catalog.key(v)));
        choices = Collections.unmodifiableMap(prefs);
        avoidRisk = !Catalog.flag(settings, "allowWilderness");
        avoidPartner = Catalog.flag(settings, "avoidPartner");
        avoidMarket = Catalog.flag(settings, "avoidMarket");
    }

    /** Same frame with additional exact facts derived from permanent catalog implications (never from forecasts). */
    private Snapshot(Snapshot base, Map<String, Quantity> derived) {
        authority = base.authority;
        account = base.account;
        epoch = base.epoch;
        revision = base.revision;
        membership = base.membership;
        world = base.world;
        type = base.type;
        Map<String, Quantity> merged = new TreeMap<>(base.values);
        derived.forEach((k, q) -> {
            if (merged.containsKey(k) && merged.get(k).exact) throw new IllegalStateException("derivation over observation " + k);
            merged.put(k, q);
        });
        values = Collections.unmodifiableMap(merged);
        conflicts = base.conflicts;
        verifiedActions = base.verifiedActions;
        choices = base.choices;
        avoidRisk = base.avoidRisk;
        avoidPartner = base.avoidPartner;
        avoidMarket = base.avoidMarket;
        completeHoldings = base.completeHoldings;
        completeQuests = base.completeQuests;
    }

    Snapshot withDerived(Map<String, Quantity> derived) { return derived.isEmpty() ? this : new Snapshot(this, derived); }

    private static Evidence evidence(Map<String, Object> row) {
        return Evidence.valueOf(Catalog.text(row.get("status")));
    }

    private static Quantity quantity(Map<String, Object> row) {
        Evidence state = evidence(row);
        switch (state) {
            case VERIFIED: return new Quantity(Catalog.unsigned(row.get("value")), true);
            case ABSENT:
                if (row.containsKey("value") && Catalog.unsigned(row.get("value")) != 0)
                    throw new IllegalArgumentException("ABSENT has positive value");
                return new Quantity(0, true);
            case PARTIAL: return new Quantity(Catalog.unsigned(row.get("value")), false);
            default: return UNKNOWN;
        }
    }

    private static String access(Object input, String... options) {
        if (input == null) return "UNKNOWN";
        Map<String, Object> row = Catalog.object(input);
        if (evidence(row) != Evidence.VERIFIED) return "UNKNOWN";
        return Catalog.allowed(row, "value", options);
    }

    Quantity read(String key) {
        Quantity q = values.get(key);
        if (q != null) return q;
        boolean knownAbsent = (key.startsWith("item:") && completeHoldings)
                || (key.startsWith("quest:") && completeQuests);
        return knownAbsent ? new Quantity(0, true) : UNKNOWN;
    }

    String permission(Catalog.Action action) {
        if (action.access.equals("MEMBERS")) {
            if (membership.equals("F2P") || world.equals("F2P")) return "members access unavailable";
            if (!membership.equals("MEMBERS")) return "observe membership";
        }
        if (!action.mode.equals("ANY") && !action.mode.equals(type))
            return type.equals("UNKNOWN") ? "observe account type" : "account type ineligible";
        if (action.risk && avoidRisk) return "Wilderness excluded by preference";
        if (action.partner && avoidPartner) return "partner excluded by preference";
        if (!action.priceKey.isEmpty() && avoidMarket) return "market excluded by preference";
        return "";
    }

    boolean needsCurrentWorld(Catalog.Action action) {
        return action.access.equals("MEMBERS") && !world.equals("MEMBERS");
    }

    public Map<String, Object> fence() {
        return Map.of("authority", authority, "account", account, "epoch", epoch, "revision", revision);
    }

    public static final class Session {
        private final String authority, account;
        private long epoch = -1, revision = -1;
        private Snapshot accepted;

        public Session(String authority, String account) {
            this.authority = Catalog.key(authority);
            this.account = Catalog.key(account);
        }

        public synchronized boolean accept(Snapshot next) {
            if (!authority.equals(next.authority) || !account.equals(next.account)) return false;
            if (next.epoch < epoch || (next.epoch == epoch && next.revision <= revision)) return false;
            epoch = next.epoch;
            revision = next.revision;
            accepted = next;
            return true;
        }

        public synchronized Planner.Result recalculate(Planner planner, String goal) {
            if (accepted == null) throw new IllegalStateException("no accepted snapshot");
            return planner.plan(accepted, goal);
        }
    }
}
