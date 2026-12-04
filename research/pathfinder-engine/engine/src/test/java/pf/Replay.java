package pf;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Synthetic replay. Caller chooses outcome; planner never mutates the account. */
final class Replay {
    static final class Receipt {
        final boolean complete;
        final int turns;
        final long gp;
        Receipt(boolean complete, int turns, long gp) { this.complete = complete; this.turns = turns; this.gp = gp; }
    }

    private Replay() {}

    static Receipt run(Catalog catalog, Map<String, Object> initial, String goal, int cap) {
        Map<String, Object> frame = Json.parseObject(Json.write(initial));
        Planner planner = new Planner(catalog);
        Set<String> past = new HashSet<>();
        for (int turn = 0; turn < cap; turn++) {
            Snapshot input = new Snapshot(frame);
            Planner.Result plan = planner.plan(input, goal);
            if (plan.status == Planner.Status.COMPLETE) return new Receipt(true, turn, input.read("gp").lower);
            if (plan.steps.isEmpty()) return new Receipt(false, turn, input.read("gp").lower);
            String key = Json.write(frame.get("facts")) + Json.write(frame.get("containers")) + plan.steps.get(0).action.id;
            if (!past.add(key)) return new Receipt(false, turn, input.read("gp").lower);
            Audit oracle = new Audit(input);
            // Synthetic controlled successful attempt. A real simulator owns success/loot independently.
            oracle.apply(plan.steps.get(0), true);
            // PF-E02: the observer reports the DS1 cells it can see, including zeros the engine derived for this frame.
            EngineTests.CATALOG.derivedIncomplete(input).forEach((id, q) -> EngineTests.fact(frame, id, q.lower));
            Map<String, Long> holdings = new TreeMap<>();
            input.values.forEach((id, quantity) -> { if (id.startsWith("item:")) holdings.put(id, quantity.lower); });
            oracle.changed().forEach((id, value) -> {
                if (id.startsWith("item:")) holdings.put(id, value);
                else EngineTests.fact(frame,id,value);
            });
            holdings.put("item:995",oracle.value("gp"));
            EngineTests.items(frame,"bank","COMPLETE",holdings);
            EngineTests.items(frame,"inventory","COMPLETE",Map.of());
            EngineTests.items(frame,"equipment","COMPLETE",Map.of());
            frame.put("revision", input.revision + 1);
        }
        return new Receipt(false,cap,new Snapshot(frame).read("gp").lower);
    }
}
