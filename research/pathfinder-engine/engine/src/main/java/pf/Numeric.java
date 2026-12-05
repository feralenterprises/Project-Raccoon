package pf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * PF-E03. Isolated numeric progression planner, planning only (contract/numeric/ADDENDUM-PF-E03.md).
 *
 * <p>Message {@code pathfinder.numeric/1}: a {@code NUMERIC_PLAN_REQUEST} carrying a strict
 * {@code pathfinder.engine.account/2} planning subset and a whole-client-XP or observed-base-level goal for a
 * data-declared skill, answered with a {@code NUMERIC_PLAN_RESPONSE} that keeps (B) observed progress and (A) projected
 * potential apart. No per-action readiness, tile, slot, withdrawal or receipt semantics (deferred part C). Independent of
 * the DS1 catalog, Planner, Ledger and {@code pathfinder.interface/1}; it changes none of them.
 *
 * <p>PF-E05: opt-in {@code pathfinder.numeric/2} with {@code pathfinder.engine.account/3} adds one timed historical bank
 * as a conditional estimate (contract/numeric/ADDENDUM-PF-E05.md). The numeric/1 path and its output bytes are unchanged.
 */
public final class Numeric {
    public static final String SCHEMA = "pathfinder.numeric/1";
    public static final String ACCOUNT = "pathfinder.engine.account/2";
    public static final String METHODS = "pathfinder.numeric-methods/1";
    public static final String ENGINE = "pf-e03";
    /** PF-E05: opt-in timed-historical-bank version (PF-K09 option B); numeric/1 and account/2 are unchanged. */
    public static final String SCHEMA2 = "pathfinder.numeric/2";
    public static final String ACCOUNT3 = "pathfinder.engine.account/3";
    public static final String ENGINE2 = "pf-e05";
    static final Set<String> ORIGINS = Set.of("ACCEPTED_HOST_CAPTURE", "SAME_ACCOUNT_STORE_RESTORE");
    /**
     * ISO-8601 UTC instant: seconds required, up to nine fraction digits, four-digit unsigned year, and an explicit UTC
     * designator, either 'Z' or the equivalent '+00:00' (PF-E05-R1, coordinator decision a7e1ed48). '-00:00' and every
     * nonzero offset are refused.
     */
    private static final java.util.regex.Pattern UTC_INSTANT =
            java.util.regex.Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,9})?(Z|\\+00:00)");
    static final long CAP_TENTHS = XpTable.CAP_XP * 10;
    static final List<String> RELEVANT = List.of("inventory", "bank");
    private static final Set<String> REQUEST_FIELDS = Set.of("schema", "type", "requestId", "xpPrecision", "goal", "account");
    private static final Set<String> ACCOUNT_FIELDS = Set.of("schema", "authority", "account", "epoch", "revision", "skills", "containers");

    // ------------------------------------------------------------------ methods

    static final class Method {
        final String id, item;
        final int level;
        final long xpTenths;

        Method(Map<String, Object> row) {
            id = Values.key(row.get("id"));
            item = Values.key(row.get("consumes"));
            long l = Values.positive(row.get("requiredLevel"));
            if (l > XpTable.MAX_LEVEL) throw new IllegalArgumentException("required level outside 1-99: " + id);
            level = (int) l;
            xpTenths = Values.positive(row.get("xpTenths"));
            if (!item.startsWith("item:")) throw new IllegalArgumentException("method must consume an item: " + id);
        }

        long gateTenths() { return XpTable.threshold(level) * 10; }
    }

    final String skill, toolItem, methodsVersion, methodsSha256;
    final List<Method> methods;

    public Numeric(Map<String, Object> doc, String methodsSha256) {
        if (!METHODS.equals(doc.get("schema"))) throw new IllegalArgumentException("numeric methods schema");
        if (!"xp-tenths".equals(doc.get("rewardUnit"))) throw new IllegalArgumentException("reward unit must be xp-tenths");
        skill = Values.key(doc.get("skill"));
        methodsVersion = Values.text(doc.get("version"));
        toolItem = Values.key(Values.object(doc.get("tool")).get("item"));
        List<Method> rows = new ArrayList<>();
        Set<String> ids = new java.util.TreeSet<>(), items = new java.util.TreeSet<>();
        for (Object raw : Values.list(doc.get("methods"))) {
            Method m = new Method(Values.object(raw));
            if (!ids.add(m.id) || !items.add(m.item) || m.item.equals(toolItem)) throw new IllegalArgumentException("duplicate method " + m.id);
            rows.add(m);
        }
        if (rows.isEmpty()) throw new IllegalArgumentException("no methods");
        rows.sort(Comparator.comparingInt((Method m) -> m.level).thenComparing(m -> m.id));
        // The fewest-actions procedure relies on rewards that never decrease as the level gate rises.
        for (int i = 1; i < rows.size(); i++)
            if (rows.get(i).xpTenths < rows.get(i - 1).xpTenths)
                throw new IllegalArgumentException("method rewards must be non-decreasing with level gate: " + rows.get(i).id);
        methods = List.copyOf(rows);
        this.methodsSha256 = methodsSha256;
    }

    // ------------------------------------------------------------------ evidence

    /** Observed progress bounds for the skill, whole client XP. */
    static final class Evidence {
        Long lower, upper;          // null = unknown
        Long verifiedXp;            // whole client XP, VERIFIED only
        Integer verifiedLevel;      // base level, VERIFIED only
        String basis = "NONE";
        boolean exact;
        final List<String> conflicts = new ArrayList<>(), observe = new ArrayList<>();
        final Map<String, Object> facts = new LinkedHashMap<>();
    }

    /**
     * Strict evidence cell: only {@code status} and {@code value}; status from the allowed set; {@code value} required for
     * statuses that carry an observation and, when present, a nonnegative JSON integer (PF-E03-R1).
     */
    private static Map<String, Object> cell(Map<String, Object> skill, String key, Set<String> statuses, Set<String> valued) {
        Object raw = skill.get(key);
        if (raw == null) return null;
        Map<String, Object> c = Values.object(raw);
        for (String k : c.keySet()) if (!Set.of("status", "value").contains(k)) throw new IllegalArgumentException("unknown " + key + " field " + k);
        String status = Values.text(c.get("status"));
        if (!statuses.contains(status)) throw new IllegalArgumentException(key + " status " + status);
        if (valued.contains(status) && !c.containsKey("value")) throw new IllegalArgumentException(key + " " + status + " needs a value");
        if (c.containsKey("value")) Values.unsigned(c.get("value"));
        return c;
    }

    Evidence evidence(Map<String, Object> account) {
        Evidence e = new Evidence();
        Map<String, Object> skills = Values.object(account.getOrDefault("skills", Map.of()));
        Map<String, Object> s = skills.containsKey(skill) ? Values.object(skills.get(skill)) : Map.of();
        for (String k : s.keySet())
            if (!Set.of("xpObserved", "level", "boostedLevel").contains(k)) throw new IllegalArgumentException("unknown skill field " + k);
        Set<String> levelStatuses = Set.of("VERIFIED", "STALE", "UNKNOWN");
        Map<String, Object> xp = cell(s, "xpObserved", Set.of("VERIFIED", "PARTIAL", "STALE", "UNKNOWN"), Set.of("VERIFIED", "PARTIAL"));
        Map<String, Object> level = cell(s, "level", levelStatuses, Set.of("VERIFIED"));
        cell(s, "boostedLevel", levelStatuses, Set.of("VERIFIED")); // validated for admission only; boosts never unlock or complete
        String xpStatus = xp == null ? "UNKNOWN" : Values.text(xp.get("status"));
        String levelStatus = level == null ? "UNKNOWN" : Values.text(level.get("status"));
        e.facts.put("xpObserved", xp == null ? Map.of("status", "UNKNOWN") : new TreeMap<>(xp));
        e.facts.put("level", level == null ? Map.of("status", "UNKNOWN") : new TreeMap<>(level));
        Long xpValue = null;
        if (xpStatus.equals("VERIFIED") || xpStatus.equals("PARTIAL")) {
            long v = Values.unsigned(xp.get("value"));
            if (v > XpTable.CAP_XP) e.conflicts.add("xpObserved " + v + " exceeds the cap " + XpTable.CAP_XP);
            else xpValue = v;
        } else e.observe.add("xpObserved:" + skill + (xpStatus.equals("STALE") ? " (stale)" : ""));
        Integer levelValue = null;
        if (levelStatus.equals("VERIFIED")) {
            long v = Values.unsigned(level.get("value"));
            if (v < 1 || v > XpTable.MAX_LEVEL) e.conflicts.add("level " + v + " outside 1-99");
            else levelValue = (int) v;
        } else e.observe.add("level:" + skill + (levelStatus.equals("STALE") ? " (stale)" : ""));
        if (!e.conflicts.isEmpty()) return e;
        if (xpValue != null && xpStatus.equals("VERIFIED")) e.verifiedXp = xpValue;
        e.verifiedLevel = levelValue;
        if (xpValue != null && xpStatus.equals("VERIFIED")) {
            e.lower = xpValue;
            e.upper = xpValue;
            e.exact = true;
            e.basis = "XP_OBSERVED";
            if (levelValue != null && XpTable.levelFor(xpValue) != levelValue)
                e.conflicts.add("observed level " + levelValue + " contradicts observed XP " + xpValue + " (level " + XpTable.levelFor(xpValue) + ")");
        } else {
            if (xpValue != null) {
                e.lower = xpValue;
                e.basis = "XP_LOWER_BOUND";
            }
            if (levelValue != null) {
                long low = XpTable.threshold(levelValue);
                if (xpValue != null && XpTable.levelFor(xpValue) > levelValue)
                    e.conflicts.add("observed level " + levelValue + " is below the level of the XP lower bound " + xpValue);
                if (e.lower == null || low > e.lower) { e.lower = low; e.basis = "LEVEL_LOWER_BOUND"; }
                if (levelValue < XpTable.MAX_LEVEL) e.upper = XpTable.threshold(levelValue + 1) - 1;
            }
        }
        return e;
    }

    // ------------------------------------------------------------------ stock

    static final class Stock {
        final Map<String, Long> current = new TreeMap<>(), historical = new TreeMap<>(), noted = new TreeMap<>();
        /** numeric/2 only: noted units seen in the timed bank (never summed with current noted ownership). */
        final Map<String, Long> historicalNoted = new TreeMap<>();
        /** numeric/2 only: the timed bank's original time and origin, as supplied by the qualifying host. */
        Map<String, Object> source;
        final Map<String, String> coverage = new TreeMap<>();
        boolean completeCurrent = true;
        final List<String> observe = new ArrayList<>();
    }

    Stock stock(Map<String, Object> account) {
        Stock st = new Stock();
        long accountRevision = Values.unsigned(account.get("revision"));
        Map<String, Object> containers = Values.object(account.getOrDefault("containers", Map.of()));
        for (String name : RELEVANT) if (!containers.containsKey(name)) {
            st.coverage.put(name, "UNKNOWN");
            st.completeCurrent = false;
            st.observe.add("container:" + name);
        }
        for (Map.Entry<String, Object> c : containers.entrySet()) {
            String name = Values.key(c.getKey());
            if (!RELEVANT.contains(name)) throw new IllegalArgumentException("container " + name + " is not admitted (inventory, bank)");
            Map<String, Object> box = Values.object(c.getValue());
            for (String k : box.keySet())
                if (!Set.of("scope", "coverage", "capturedRevision", "items").contains(k)) throw new IllegalArgumentException("unknown container field " + k);
            String scope = Values.text(box.get("scope")), coverage = Values.text(box.get("coverage"));
            if (!Set.of("CURRENT", "HISTORICAL").contains(scope)) throw new IllegalArgumentException("container scope " + scope);
            if (!Set.of("COMPLETE", "PARTIAL").contains(coverage)) throw new IllegalArgumentException("container coverage " + coverage);
            if (scope.equals("HISTORICAL")) {
                if (!box.containsKey("capturedRevision")) throw new IllegalArgumentException("historical container needs capturedRevision: " + name);
                long captured = Values.unsigned(box.get("capturedRevision"));
                if (captured > accountRevision)
                    throw new IllegalArgumentException("capturedRevision " + captured + " is after the account revision " + accountRevision + ": " + name);
            } else if (box.containsKey("capturedRevision"))
                throw new IllegalArgumentException("current container must not carry capturedRevision: " + name);
            st.coverage.put(name, scope + "_" + coverage);
            if (!(scope.equals("CURRENT") && coverage.equals("COMPLETE"))) {
                st.completeCurrent = false;
                st.observe.add("container:" + name + (scope.equals("HISTORICAL") ? " (current)" : " (complete)"));
            }
            for (Map.Entry<String, Object> it : Values.object(box.getOrDefault("items", Map.of())).entrySet()) {
                String item = Values.key(it.getKey());
                if (!item.startsWith("item:")) throw new IllegalArgumentException("container key must be an item: " + item);
                Map<String, Object> q = Values.object(it.getValue());
                for (String k : q.keySet()) if (!Set.of("unnoted", "noted").contains(k)) throw new IllegalArgumentException("unknown item field " + k);
                long unnoted = q.containsKey("unnoted") ? Values.unsigned(q.get("unnoted")) : 0;
                long notedQ = q.containsKey("noted") ? Values.unsigned(q.get("noted")) : 0;
                (scope.equals("CURRENT") ? st.current : st.historical).merge(item, unnoted, Math::addExact);
                if (notedQ > 0) st.noted.merge(item, notedQ, Math::addExact);
            }
        }
        return st;
    }

    /**
     * PF-E05 numeric/2 containers ({@code pathfinder.engine.account/3}): an optional current inventory and an optional
     * timed historical bank, nothing else. The bank carries {@code provenance = {kind: TIMED_BANK_CAPTURE, capturedAtUtc,
     * origin}} and no capturedRevision. The bank is never current, so current coverage is never complete: historical
     * evidence cannot prove a missing tool, a shortage or current absence.
     */
    Stock stock2(Map<String, Object> account) {
        Stock st = new Stock();
        Map<String, Object> containers = Values.object(account.getOrDefault("containers", Map.of()));
        for (String name : containers.keySet())
            if (!RELEVANT.contains(name)) throw new IllegalArgumentException("container " + name + " is not admitted (inventory, bank)");
        st.completeCurrent = false;
        for (String name : RELEVANT) {
            if (!containers.containsKey(name)) {
                st.coverage.put(name, "UNKNOWN");
                st.observe.add("container:" + name);
                continue;
            }
            Map<String, Object> box = Values.object(containers.get(name));
            boolean bank = name.equals("bank");
            Set<String> fields = bank ? Set.of("scope", "coverage", "provenance", "items") : Set.of("scope", "coverage", "items");
            for (String k : box.keySet()) if (!fields.contains(k)) throw new IllegalArgumentException("unknown " + name + " field " + k);
            String scope = Values.text(box.get("scope")), coverage = Values.text(box.get("coverage"));
            if (!scope.equals(bank ? "HISTORICAL" : "CURRENT"))
                throw new IllegalArgumentException(name + " scope must be " + (bank ? "HISTORICAL (timed capture)" : "CURRENT") + " in " + SCHEMA2);
            if (!Set.of("COMPLETE", "PARTIAL").contains(coverage)) throw new IllegalArgumentException("container coverage " + coverage);
            if (bank) {
                Map<String, Object> p = Values.object(box.get("provenance"));
                for (String k : p.keySet())
                    if (!Set.of("kind", "capturedAtUtc", "origin").contains(k)) throw new IllegalArgumentException("unknown provenance field " + k);
                if (!"TIMED_BANK_CAPTURE".equals(p.get("kind"))) throw new IllegalArgumentException("provenance kind must be TIMED_BANK_CAPTURE");
                String origin = Values.text(p.get("origin"));
                if (!ORIGINS.contains(origin)) throw new IllegalArgumentException("provenance origin " + origin);
                String at = Values.text(p.get("capturedAtUtc"));
                if (!UTC_INSTANT.matcher(at).matches())
                    throw new IllegalArgumentException("capturedAtUtc must be an ISO-8601 UTC instant ending in Z or +00:00");
                try {
                    // Validate the same instant in its Z spelling (Java 11 ISO_INSTANT parses Z only); the original is echoed.
                    String zulu = at.endsWith("+00:00") ? at.substring(0, at.length() - 6) + "Z" : at;
                    java.time.format.DateTimeFormatter.ISO_INSTANT.withResolverStyle(java.time.format.ResolverStyle.STRICT).parse(zulu);
                    // Rejects hour 24 and second 60, which ISO_INSTANT would otherwise roll over or smear.
                    java.time.LocalDateTime.parse(at.substring(0, 19), java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss")
                            .withResolverStyle(java.time.format.ResolverStyle.STRICT));
                } catch (java.time.format.DateTimeParseException e) {
                    throw new IllegalArgumentException("capturedAtUtc is not a valid instant: " + at);
                }
                Map<String, Object> source = new LinkedHashMap<>();
                source.put("container", "bank");
                source.put("kind", "TIMED_BANK_CAPTURE");
                source.put("capturedAtUtc", at);
                source.put("origin", origin);
                source.put("coverage", coverage);
                st.source = source;
                st.observe.add("container:bank (current)");
            } else if (coverage.equals("PARTIAL")) st.observe.add("container:inventory (complete)");
            st.coverage.put(name, scope + "_" + coverage);
            for (Map.Entry<String, Object> it : Values.object(box.getOrDefault("items", Map.of())).entrySet()) {
                String item = Values.key(it.getKey());
                if (!item.startsWith("item:")) throw new IllegalArgumentException("container key must be an item: " + item);
                Map<String, Object> q = Values.object(it.getValue());
                for (String k : q.keySet()) if (!Set.of("unnoted", "noted").contains(k)) throw new IllegalArgumentException("unknown item field " + k);
                long unnoted = q.containsKey("unnoted") ? Values.unsigned(q.get("unnoted")) : 0;
                long notedQ = q.containsKey("noted") ? Values.unsigned(q.get("noted")) : 0;
                if (unnoted > 0) (bank ? st.historical : st.current).put(item, unnoted);
                if (notedQ > 0) (bank ? st.historicalNoted : st.noted).put(item, notedQ);
            }
        }
        return st;
    }

    // ------------------------------------------------------------------ projection (fewest actions)

    static final class Group {
        final Method method;
        long quantity;
        final int levelAtStart;

        Group(Method method, int levelAtStart) { this.method = method; this.levelAtStart = levelAtStart; }
    }

    static final class Projection {
        final List<Group> groups = new ArrayList<>();
        long burns, endTenths;
        boolean reaches;
        final Map<String, Long> left = new TreeMap<>();
    }

    /**
     * Deterministic fewest-burns procedure: at each point burn the highest-reward eligible method with stock left (ties by
     * ID), in runs up to the next unlock or the target. Rewards are non-decreasing with the gate (checked at load), so
     * this maximizes projected XP after every number of burns; Pfe03NumericTests checks it exhaustively on small stocks.
     */
    Projection project(long baseTenths, long targetTenths, Map<String, Long> available) {
        Projection p = new Projection();
        Map<String, Long> left = new TreeMap<>();
        for (Method m : methods) left.put(m.item, available.getOrDefault(m.item, 0L));
        long cur = Math.min(baseTenths, CAP_TENTHS);
        long target = Math.min(targetTenths, CAP_TENTHS);
        while (cur < target) {
            Method best = null;
            for (Method m : methods)
                if (m.gateTenths() <= cur && left.get(m.item) > 0 && (best == null || m.xpTenths > best.xpTenths)) best = m;
            if (best == null) break;
            long limit = target;
            for (Method m : methods)
                if (m.xpTenths > best.xpTenths && left.get(m.item) > 0 && m.gateTenths() > cur) limit = Math.min(limit, m.gateTenths());
            long need = Math.max(1, (limit - cur + best.xpTenths - 1) / best.xpTenths);
            long k = Math.min(left.get(best.item), need);
            Group last = p.groups.isEmpty() ? null : p.groups.get(p.groups.size() - 1);
            if (last != null && last.method == best) last.quantity += k;
            else {
                Group g = new Group(best, XpTable.levelFor(cur / 10));
                g.quantity = k;
                p.groups.add(g);
            }
            left.put(best.item, left.get(best.item) - k);
            p.burns += k;
            cur = Math.min(CAP_TENTHS, cur + Math.multiplyExact(k, best.xpTenths));
        }
        p.endTenths = cur;
        p.reaches = cur >= target;
        p.left.putAll(left);
        return p;
    }

    // ------------------------------------------------------------------ request handling

    public Map<String, Object> handle(Map<String, Object> message) {
        String requestId = null;
        // PF-E05: numeric/2 is opt-in by schema; everything else keeps the numeric/1 path and its exact bytes.
        String version = SCHEMA2.equals(message.get("schema")) ? SCHEMA2 : SCHEMA;
        boolean v2 = version.equals(SCHEMA2);
        try {
            if (message.get("requestId") instanceof String) requestId = Values.key(message.get("requestId"));
            if (!v2 && !SCHEMA.equals(message.get("schema"))) return error(version, requestId, "SCHEMA", "expected schema " + SCHEMA);
            for (String k : message.keySet()) if (!REQUEST_FIELDS.contains(k)) return error(version, requestId, "MALFORMED", "unknown field " + k);
            if (!"NUMERIC_PLAN_REQUEST".equals(message.get("type"))) return error(version, requestId, "UNSUPPORTED_TYPE", "type must be NUMERIC_PLAN_REQUEST");
            String precision = message.containsKey("xpPrecision") ? Values.text(message.get("xpPrecision")) : "UNKNOWN";
            if (!precision.equals("UNKNOWN"))
                return error(version, requestId, "UNSUPPORTED_MODE", "only xpPrecision UNKNOWN is implemented (SYNTHETIC_FLOOR and EXACT_TENTHS deferred)");
            Map<String, Object> goal = Values.object(message.get("goal"));
            for (String k : goal.keySet())
                if (!Set.of("skill", "baseLevel", "xpClientAtLeast").contains(k))
                    return error(version, requestId, "UNSUPPORTED_MODE", "goal field " + k + " is outside the first numeric slice");
            if (!skill.equals(goal.get("skill"))) return error(version, requestId, "UNKNOWN_SKILL", "only " + skill + " is declared");
            if (goal.containsKey("baseLevel") == goal.containsKey("xpClientAtLeast"))
                return error(version, requestId, "MALFORMED", "exactly one of baseLevel or xpClientAtLeast");
            long thresholdXp;
            Map<String, Object> goalOut = new LinkedHashMap<>();
            goalOut.put("skill", skill);
            if (goal.containsKey("baseLevel")) {
                long level = Values.positive(goal.get("baseLevel"));
                if (level > XpTable.MAX_LEVEL) return error(version, requestId, "LIMIT", "base level targets are 1-99");
                thresholdXp = XpTable.threshold((int) level);
                goalOut.put("baseLevel", level);
            } else {
                thresholdXp = Values.unsigned(goal.get("xpClientAtLeast"));
                if (thresholdXp > XpTable.CAP_XP) return error(version, requestId, "LIMIT", "XP targets cannot exceed " + XpTable.CAP_XP);
                goalOut.put("xpClientAtLeast", thresholdXp);
            }
            goalOut.put("thresholdXp", thresholdXp);
            Map<String, Object> account = Values.object(message.get("account"));
            String accountSchema = v2 ? ACCOUNT3 : ACCOUNT;
            if (!accountSchema.equals(account.get("schema"))) return error(version, requestId, "SCHEMA", "account must be " + accountSchema);
            for (String k : account.keySet()) if (!ACCOUNT_FIELDS.contains(k)) return error(version, requestId, "MALFORMED", "unknown account field " + k);
            return respond(requestId, goalOut, thresholdXp, account, v2);
        } catch (IllegalArgumentException | ArithmeticException | ClassCastException e) {
            return error(version, requestId, "MALFORMED", e.getMessage());
        }
    }

    static Map<String, Object> error(String requestId, String code, String message) { return error(SCHEMA, requestId, code, message); }

    static Map<String, Object> error(String schema, String requestId, String code, String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("schema", schema);
        r.put("type", "ERROR");
        r.put("requestId", requestId);
        r.put("code", code);
        r.put("message", message == null ? code : message);
        return r;
    }

    private Map<String, Object> respond(String requestId, Map<String, Object> goal, long thresholdXp, Map<String, Object> account, boolean v2) {
        Map<String, Object> fence = new LinkedHashMap<>();
        fence.put("authority", Values.key(account.get("authority")));
        fence.put("account", Values.key(account.get("account")));
        fence.put("epoch", Values.unsigned(account.get("epoch")));
        fence.put("revision", Values.unsigned(account.get("revision")));
        Evidence ev = evidence(account);
        Stock st = v2 ? stock2(account) : stock(account);

        // (B) observed progress
        String observedStatus;
        if (!ev.conflicts.isEmpty()) observedStatus = "CONFLICT";
        else if (goal.containsKey("baseLevel") ? ev.verifiedLevel != null : ev.verifiedXp != null) {
            // Completion and incompletion are decided only by a verified fact of the goal's own kind (PF-E03-R1).
            boolean met = goal.containsKey("baseLevel") ? ev.verifiedLevel >= ((Number) goal.get("baseLevel")).longValue()
                    : ev.verifiedXp >= thresholdXp;
            observedStatus = met ? "COMPLETE" : "NOT_COMPLETE";
        } else observedStatus = ev.lower == null ? "UNKNOWN" : "INDETERMINATE";
        Map<String, Object> observed = new LinkedHashMap<>();
        observed.put("status", observedStatus);
        observed.put("facts", ev.facts);
        Map<String, Object> bounds = new LinkedHashMap<>();
        if (ev.conflicts.isEmpty()) {
            if (ev.lower != null) bounds.put("lower", ev.lower);
            if (ev.upper != null) bounds.put("upper", ev.upper);
        }
        observed.put("xpBounds", bounds);
        observed.put("basis", ev.conflicts.isEmpty() ? ev.basis : "CONFLICT");
        observed.put("conflicts", ev.conflicts);
        Map<String, Object> remaining = new LinkedHashMap<>();
        if (ev.conflicts.isEmpty() && ev.lower != null) {
            if (ev.upper != null) remaining.put("atLeast", Math.max(0, thresholdXp - ev.upper));
            remaining.put("atMost", Math.max(0, thresholdXp - ev.lower));
        }

        // PF-E05 (numeric/2): when the same base item appears in current inventory and the timed bank and either side
        // holds noted units, lineage is unresolved: keep current stock and drop that item's whole historical group,
        // including its noted count. Otherwise historical noted units are reported separately, never summed with current.
        Map<String, Long> hist = st.historical, histNoted = st.historicalNoted;
        List<Object> excluded = new ArrayList<>();
        if (v2) {
            hist = new TreeMap<>();
            histNoted = new TreeMap<>();
            Set<String> seen = new java.util.TreeSet<>(st.historical.keySet());
            seen.addAll(st.historicalNoted.keySet());
            for (String item : seen) {
                long hu = st.historical.getOrDefault(item, 0L), hn = st.historicalNoted.getOrDefault(item, 0L);
                long cu = st.current.getOrDefault(item, 0L), cn = st.noted.getOrDefault(item, 0L);
                if (cu + cn > 0 && (cn > 0 || hn > 0)) {
                    if (relevantItem(item)) {
                        Map<String, Object> x = new LinkedHashMap<>();
                        x.put("item", item);
                        x.put("reason", "MIXED_FORM_OVERLAP");
                        excluded.add(x);
                    }
                    continue;
                }
                if (hu > 0) hist.put(item, hu);
                if (hn > 0) histNoted.put(item, hn);
            }
        }

        // stock tiers: confirmed = current only; conditional = current plus historical without double counting
        Map<String, Long> confirmed = new TreeMap<>(st.current), conditional = new TreeMap<>(st.current);
        List<String> overlap = new ArrayList<>();
        Map<String, Long> historicalRelied = new TreeMap<>();
        for (Map.Entry<String, Long> h : hist.entrySet()) {
            long cur = st.current.getOrDefault(h.getKey(), 0L);
            if (h.getValue() == 0) continue;
            if (cur > 0) {
                // The same type in a current container and a historical capture may be the same units moved since the
                // capture: count the larger, never the sum.
                overlap.add(h.getKey());
                conditional.put(h.getKey(), Math.max(cur, h.getValue()));
                if (h.getValue() > cur) historicalRelied.put(h.getKey(), h.getValue() - cur);
            } else {
                conditional.put(h.getKey(), h.getValue());
                historicalRelied.put(h.getKey(), h.getValue());
            }
        }

        // reusable tool
        String tool;
        if (st.current.getOrDefault(toolItem, 0L) > 0) tool = "AVAILABLE";
        else if (hist.getOrDefault(toolItem, 0L) > 0) tool = "HISTORICAL_ONLY";
        else if (!st.completeCurrent) tool = "UNKNOWN";
        else tool = st.noted.getOrDefault(toolItem, 0L) > 0 ? "NOTED_ONLY" : "MISSING";

        // (A) projection from the observed lower bound
        Map<String, Object> projection = new LinkedHashMap<>();
        Projection conf = null, cond = null;
        long targetTenths = Math.multiplyExact(thresholdXp, 10);
        if (ev.conflicts.isEmpty() && ev.lower != null) {
            long base = Math.multiplyExact(ev.lower, 10);
            projection.put("baselineXp", ev.lower);
            projection.put("baselineBasis", ev.basis);
            projection.put("objective", "FEWEST_ACTIONS");
            conf = project(base, targetTenths, confirmed);
            cond = project(base, targetTenths, conditional);
            projection.put("confirmed", describe(conf, project(base, CAP_TENTHS, confirmed)));
            Map<String, Object> c = describe(cond, project(base, CAP_TENTHS, conditional));
            c.put("historicalUnitsRelied", historicalRelied);
            c.put("overlapNotSummed", overlap);
            if (v2) c.put("basis", "CONDITIONAL_ESTIMATE");
            projection.put("conditional", c);
        }
        projection.put("note", "Projection only: grouped quantities of owned stock from the observed lower bound; never completion. "
                + "Projected XP uses nominal tenths; client rounding is unknown."
                + (v2 ? " The conditional tier is an estimate from a timed historical bank capture: not a guaranteed lower bound and not current owned stock." : ""));

        // reachability, mutually exclusive, in this precedence
        String reach;
        if (!ev.conflicts.isEmpty()) reach = "CONFLICT";
        else if (observedStatus.equals("COMPLETE")) reach = "OBSERVED_COMPLETE";
        else if (ev.lower == null) reach = "UNKNOWN_PROGRESS";
        else if (tool.equals("MISSING") || tool.equals("NOTED_ONLY")) reach = "PREREQUISITE_MISSING";
        else if (conf.reaches && tool.equals("AVAILABLE")) reach = "CONFIRMED_REACHABLE";
        else if ((conf.reaches || cond.reaches) && (tool.equals("AVAILABLE") || tool.equals("HISTORICAL_ONLY"))) reach = "CONDITIONAL_REACHABLE";
        else if (!st.completeCurrent || tool.equals("UNKNOWN") || tool.equals("HISTORICAL_ONLY")) reach = "UNKNOWN_COVERAGE";
        else reach = "KNOWN_SHORTAGE";

        // alternatives: extra units of one type alone, added to confirmed stock
        List<Object> alternatives = new ArrayList<>();
        if (conf != null && !conf.reaches && !observedStatus.equals("COMPLETE")) {
            long base = Math.multiplyExact(ev.lower, 10);
            for (Method m : methods) {
                long hi = Math.max(1, (targetTenths - base + m.xpTenths - 1) / m.xpTenths);
                Map<String, Object> alt = new LinkedHashMap<>();
                alt.put("method", m.id);
                alt.put("item", m.item);
                if (!reaches(base, targetTenths, confirmed, m.item, hi)) {
                    alt.put("sufficientAlone", false);
                    alt.put("reason", "level " + m.level + " gate not reached with the other stock");
                } else {
                    long lo = 1;
                    while (lo < hi) {
                        long mid = (lo + hi) / 2;
                        if (reaches(base, targetTenths, confirmed, m.item, mid)) hi = mid; else lo = mid + 1;
                    }
                    alt.put("sufficientAlone", true);
                    alt.put("additionalQuantity", lo);
                }
                alternatives.add(alt);
            }
        }

        Map<String, Object> stock = new LinkedHashMap<>();
        stock.put("coverage", st.coverage);
        stock.put("usableCurrent", relevant(st.current));
        stock.put("usableHistorical", relevant(hist));
        stock.put("notedOwned", relevant(st.noted));
        stock.put("notedNote", "Noted units are owned but not usable as fuel without unnoting (out of scope); they are not counted in projections.");
        if (v2) {
            stock.put("historicalNoted", relevant(histNoted));
            stock.put("historicalExcluded", excluded);
            if (st.source != null) stock.put("historicalSource", st.source);
            stock.put("historicalNote", "notedOwned is current inventory only. Timed-bank counts are historical: they may have moved "
                    + "since capture, never prove current stock, tool availability, shortage or completion, and are not summed with current units.");
        }

        Map<String, Object> tools = new LinkedHashMap<>();
        tools.put("item", toolItem);
        tools.put("role", "reusable-tool");
        tools.put("status", tool);

        List<String> observe = new ArrayList<>(ev.observe);
        observe.addAll(st.observe);

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("schema", v2 ? SCHEMA2 : SCHEMA);
        r.put("type", "NUMERIC_PLAN_RESPONSE");
        r.put("requestId", requestId);
        r.put("fence", fence);
        Map<String, Object> knowledge = new LinkedHashMap<>();
        knowledge.put("engine", v2 ? ENGINE2 : ENGINE);
        knowledge.put("methodsVersion", methodsVersion);
        knowledge.put("methodsSha256", methodsSha256);
        r.put("knowledge", knowledge);
        r.put("goal", goal);
        r.put("xpPrecision", "UNKNOWN");
        r.put("observed", observed);
        r.put("remaining", remaining);
        r.put("reachability", reach);
        r.put("projection", projection);
        r.put("prerequisites", List.of(tools));
        r.put("stock", stock);
        r.put("alternatives", alternatives);
        r.put("observe", observe);
        return r;
    }

    private boolean relevantItem(String item) {
        if (item.equals(toolItem)) return true;
        for (Method x : methods) if (x.item.equals(item)) return true;
        return false;
    }

    private Map<String, Long> relevant(Map<String, Long> m) {
        Map<String, Long> out = new TreeMap<>();
        for (Method x : methods) if (m.getOrDefault(x.item, 0L) > 0) out.put(x.item, m.get(x.item));
        if (m.getOrDefault(toolItem, 0L) > 0) out.put(toolItem, m.get(toolItem));
        return out;
    }

    private boolean reaches(long base, long target, Map<String, Long> stock, String item, long extra) {
        Map<String, Long> s = new TreeMap<>(stock);
        s.merge(item, extra, Math::addExact);
        return project(base, target, s).reaches;
    }

    private Map<String, Object> describe(Projection p, Projection potential) {
        Map<String, Object> d = new LinkedHashMap<>();
        List<Object> groups = new ArrayList<>();
        for (Group g : p.groups) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("method", g.method.id);
            row.put("item", g.method.item);
            row.put("quantity", g.quantity);
            row.put("fromLevel", g.levelAtStart);
            row.put("xpTenthsEach", g.method.xpTenths);
            groups.add(row);
        }
        d.put("groups", groups);
        d.put("burns", p.burns);
        d.put("projectedXpTenths", p.endTenths);
        d.put("projectedXp", p.endTenths / 10);
        d.put("projectedLevel", XpTable.levelFor(p.endTenths / 10));
        d.put("reachesTarget", p.reaches);
        Map<String, Long> unusable = new TreeMap<>(), unused = new TreeMap<>();
        // Units left after using all stock (potential) are unusable only if their level gate is above the maximum reachable
        // XP; units left because the cap was reached (or the target met) are merely unused (PF-E03-R1).
        for (Method m : methods) {
            long n = potential.left.getOrDefault(m.item, 0L);
            if (n > 0 && m.gateTenths() > potential.endTenths) unusable.put(m.item, n);
        }
        p.left.forEach((item, n) -> { if (n > 0 && n > unusable.getOrDefault(item, 0L)) unused.put(item, n - unusable.getOrDefault(item, 0L)); });
        d.put("unusableStock", unusable);
        d.put("unusedStock", unused);
        d.put("maximumReachableXpTenths", potential.endTenths);
        d.put("maximumReachableLevel", XpTable.levelFor(potential.endTenths / 10));
        return d;
    }
}
