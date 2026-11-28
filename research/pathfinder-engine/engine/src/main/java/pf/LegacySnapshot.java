package pf;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Read-side bridge for Feral Labs pathfinder.account/1 snapshots. */
final class LegacySnapshot {
    private static final Set<String> DS1_STAGES = Set.of("ds1:start", "ds1:melzar", "ds1:thalzar",
            "ds1:lozar", "ds1:ship", "ds1:captain", "ds1:elvarg", "ds1:finish");
    private static final String QUEST = "Dragon Slayer I";

    private LegacySnapshot() {}

    static Map<String, Object> convert(Map<String, Object> v1, Catalog catalog) {
        if (!"pathfinder.account/1".equals(v1.get("schema"))) throw new IllegalArgumentException("legacy snapshot schema");
        Map<String, Object> nativeFrame = new LinkedHashMap<>();
        nativeFrame.put("schema", "pathfinder.engine.account/1");
        put(nativeFrame, v1, "authority", "legacy-request");
        put(nativeFrame, v1, "account", "synthetic");
        put(nativeFrame, v1, "epoch", 0);
        put(nativeFrame, v1, "revision", 0);
        Map<String, Object> member = Catalog.optionalObject(v1.get("members"));
        if ("VERIFIED".equals(member.get("status"))) {
            if (!(member.get("value") instanceof Boolean)) throw new IllegalArgumentException("legacy membership");
            nativeFrame.put("membership", verified(Boolean.TRUE.equals(member.get("value")) ? "MEMBERS" : "F2P"));
        } else copyUnavailable(nativeFrame, "membership", member);
        Map<String, Object> type = Catalog.optionalObject(v1.get("accountType"));
        if ("VERIFIED".equals(type.get("status"))) {
            String mode = Catalog.allowed(type, "value", "MAIN", "IRONMAN", "HARDCORE_IRONMAN",
                    "ULTIMATE_IRONMAN", "GROUP_IRONMAN");
            // Storage and special trade restrictions for UIM/GIM are not modeled.
            if ("MAIN".equals(mode) || "IRONMAN".equals(mode) || "HARDCORE_IRONMAN".equals(mode))
                nativeFrame.put("accountType", verified("MAIN".equals(mode) ? "MAIN" : "IRONMAN"));
        } else copyUnavailable(nativeFrame, "accountType", type);
        if (v1.containsKey("world")) nativeFrame.put("world", v1.get("world"));

        Map<String, Object> facts = new TreeMap<>();
        if (v1.containsKey("questPoints")) facts.put("qp", numeric(v1.get("questPoints")));
        if (v1.containsKey("coins")) facts.put("gp", numeric(v1.get("coins")));
        Map<String, Object> quest = Catalog.optionalObject(v1.get("quests"));
        boolean staleQuest = Catalog.flag(quest, "stale");
        boolean completeQuestList = "COMPLETE".equals(quest.get("coverage")) && !staleQuest;
        nativeFrame.put("questCoverage", completeQuestList ? "COMPLETE" : "PARTIAL");
        Map<String, Object> states = Catalog.optionalObject(quest.get("states"));
        states.forEach((name, value) -> {
            String id = catalog.questNames.get(name);
            if (!List.of("NOT_STARTED", "IN_PROGRESS", "COMPLETE").contains(value))
                throw new IllegalArgumentException("legacy quest state " + name);
            if (id != null) facts.put(id, staleQuest ? unavailable("STALE") : verified("COMPLETE".equals(value) ? 1 : 0));
        });
        long minimumQp = 0;
        if (!staleQuest) {
            for (Map.Entry<String, Object> entry : states.entrySet()) {
                String id = catalog.questNames.get(entry.getKey());
                if (id == null || !"COMPLETE".equals(entry.getValue())) continue;
                long points = catalog.producers.getOrDefault(id, List.of()).stream()
                        .mapToLong(a -> a.grants.getOrDefault("qp", 0L)).min().orElse(0);
                minimumQp = Math.addExact(minimumQp, points);
            }
        }
        Map<String, Object> qpEvidence = Catalog.optionalObject(facts.get("qp"));
        if (minimumQp > 0 && ("VERIFIED".equals(qpEvidence.get("status")) || "ABSENT".equals(qpEvidence.get("status")))) {
            long direct = Catalog.unsigned(qpEvidence.getOrDefault("value", 0));
            if (minimumQp > direct) facts.put("qp", unavailable("CONFLICT"));
        } else if (minimumQp > 0 && !Set.of("STALE","CONFLICT","PARTIAL").contains(qpEvidence.getOrDefault("status","UNKNOWN"))) {
            facts.put("qp", Map.of("status","PARTIAL","value",minimumQp));
        }
        Map<String, Object> stageInfo = Catalog.optionalObject(Catalog.optionalObject(v1.get("questStages")).get(QUEST));
        boolean stagesKnown = "VERIFIED".equals(stageInfo.get("status"));
        Object ds1 = states.getOrDefault(QUEST, completeQuestList ? "NOT_STARTED" : "UNKNOWN");
        for (String stage : DS1_STAGES) {
            boolean done = stagesKnown && Catalog.list(stageInfo.get("value")).contains(stage);
            if (!staleQuest && "NOT_STARTED".equals(ds1) && done) facts.put("stage:" + stage, unavailable("CONFLICT"));
            else if (done) facts.put("stage:" + stage, verified(1));
            else if (!staleQuest && ds1.equals("COMPLETE")) facts.put("stage:" + stage, verified(1));
            else if (!staleQuest && stage.equals("ds1:start") && ds1.equals("IN_PROGRESS"))
                facts.put("stage:" + stage, verified(1));
            else if (stagesKnown || (!staleQuest && ds1.equals("NOT_STARTED"))) facts.put("stage:" + stage, verified(0));
        }
        if (stagesKnown) {
            for (Object stage : Catalog.list(stageInfo.get("value")))
                if (!DS1_STAGES.contains(stage) && !"ds1:shield".equals(stage))
                    throw new IllegalArgumentException("unknown quest stage " + stage);
            if (!staleQuest && ds1.equals("IN_PROGRESS")
                    && Catalog.list(stageInfo.get("value")).contains("ds1:finish"))
                facts.put("stage:ds1:finish", unavailable("CONFLICT"));
        }
        Map<String, Object> skills = Catalog.optionalObject(v1.get("skills"));
        boolean staleSkills = Catalog.flag(skills, "stale");
        Catalog.optionalObject(skills.get("xp")).forEach((name, value) ->
                facts.put("xp:" + name.toLowerCase(java.util.Locale.ROOT),
                        staleSkills ? unavailable("STALE") : verified(value)));
        Catalog.optionalObject(v1.get("prices")).forEach((key, value) -> facts.put("price:" + key, numeric(value)));
        Catalog.optionalObject(v1.get("unlocks")).forEach((key, value) -> {
            if (!key.startsWith("unlock:")) throw new IllegalArgumentException("expected unlock id " + key);
            facts.put(key, numeric(value));
        });
        nativeFrame.put("facts", facts);
        Map<String, Object> containers = new TreeMap<>();
        for (String location : List.of("bank", "inventory", "equipment")) {
            Map<String, Object> old = Catalog.optionalObject(v1.get(location));
            Map<String, Object> items = new TreeMap<>();
            Catalog.optionalObject(old.get("items")).forEach((id, amount) -> items.put("item:" + id, amount));
            String coverage = Catalog.flag(old, "stale") ? "STALE" :
                    String.valueOf(old.getOrDefault("coverage", "UNKNOWN"));
            if ("NONE".equals(coverage)) coverage = "UNKNOWN";
            containers.put(location, Map.of("coverage", coverage, "items", items));
        }
        nativeFrame.put("containers", containers);
        if (v1.containsKey("verifiedActions")) nativeFrame.put("verifiedActions", v1.get("verifiedActions"));
        Map<String, Object> oldPrefs = Catalog.optionalObject(v1.get("preferences"));
        List<?> avoid = Catalog.list(oldPrefs.getOrDefault("avoid", List.of()));
        nativeFrame.put("preferences", Map.of(
                "choices", Catalog.optionalObject(oldPrefs.get("choices")),
                "allowWilderness", avoid.contains("ALLOW_WILDERNESS"),
                "avoidPartner", avoid.contains("PARTNER_QUESTS") || avoid.contains("NO_PARTNER") || avoid.contains("AVOID_PARTNER"),
                "avoidMarket", avoid.contains("AVOID_MARKET")));
        return nativeFrame;
    }

    private static Map<String, Object> verified(Object value) { return Map.of("status", "VERIFIED", "value", value); }
    private static Map<String, Object> unavailable(String status) { return Map.of("status", status); }

    private static Map<String, Object> numeric(Object raw) {
        Map<String, Object> original = Catalog.object(raw);
        String status = Catalog.text(original.get("status"));
        switch (status) {
            case "VERIFIED_ZERO":
                if (Catalog.unsigned(original.get("value")) != 0) throw new IllegalArgumentException("expected verified zero");
                return verified(0);
            case "VERIFIED_ABSENT": return unavailable("ABSENT");
            case "NOT_APPLICABLE":
            case "UNAVAILABLE": return unavailable("UNKNOWN");
            default: return original;
        }
    }

    private static void copyUnavailable(Map<String, Object> out, String key, Map<String, Object> old) {
        if (old.containsKey("status")) {
            String state = Catalog.text(old.get("status"));
            if (state.equals("CONFLICT") || state.equals("STALE")) out.put(key, unavailable(state));
        }
    }

    private static void put(Map<String, Object> target, Map<String, Object> source, String key, Object fallback) {
        target.put(key, source.getOrDefault(key, fallback));
    }
}
