package pf;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * PF-E05-R1 (engineering/queue@63bd942): explicit +00:00 is an admitted spelling of UTC in numeric/2
 * provenance.capturedAtUtc (coordinator decision a7e1ed48), echoed as given; the same instant spelled with Z plans
 * identically. Nonzero, negative-zero and malformed offsets, and every existing refusal, stay MALFORMED.
 */
public final class Pfe05r1UtcTests {
    private static int passed, failed;

    private Pfe05r1UtcTests() {}

    private static void check(String id, boolean ok, Object detail) {
        if (ok) { passed++; System.out.println("PASS " + id); }
        else { failed++; System.out.println("FAIL " + id + " :: " + detail); }
    }

    static Map<String, Object> withTime(Object at) {
        Map<String, Object> r = Pfe05NumericV2Tests.req(Pfe05NumericV2Tests.xpGoal(3200), Pfe05NumericV2Tests.xp0(),
                Pfe05NumericV2Tests.inv("COMPLETE", Map.of(Pfe05NumericV2Tests.TINDER, 1L, Pfe05NumericV2Tests.NORMAL, 30L), Map.of()),
                Pfe05NumericV2Tests.bank(Map.of(Pfe05NumericV2Tests.NORMAL, 80L)));
        Pfe05NumericV2Tests.at(r, "account", "containers", "bank", "provenance").put("capturedAtUtc", at);
        return Pfe05NumericV2Tests.run(r);
    }

    static Object get(Map<String, Object> r, String... p) { return Pfe05NumericV2Tests.get(r, p); }

    static boolean admitted(Map<String, Object> r, String at) {
        return "NUMERIC_PLAN_RESPONSE".equals(r.get("type")) && at.equals(get(r, "stock", "historicalSource", "capturedAtUtc"));
    }

    public static void main(String[] args) throws Exception {
        byte[] methods = Files.readAllBytes(Path.of("data", "numeric", "firemaking-owned-stock.json"));
        Pfe05NumericV2Tests.planner = new Numeric(Json.parseObject(new String(methods, java.nio.charset.StandardCharsets.UTF_8)), Main.digest(methods));

        String lab = "2026-11-24T12:30:45+00:00";
        Map<String, Object> a = withTime(lab), z = withTime("2026-11-24T12:30:45Z");
        check("PFE05R1-U01 PF-L09 vector " + lab + " is admitted and echoed as given", admitted(a, lab), a.get("code") + " " + a.get("message"));
        check("PFE05R1-U02 +00:00 and the equivalent Z instant plan identically (only the echoed spelling differs)",
                admitted(z, "2026-11-24T12:30:45Z") && get(a, "projection") != null && get(a, "projection").equals(get(z, "projection"))
                        && a.get("reachability") != null && a.get("reachability").equals(z.get("reachability")), a.get("reachability") + " " + z.get("reachability"));
        String frac = "2026-11-24T12:30:45.123456789+00:00";
        Map<String, Object> f = withTime(frac), fz = withTime("2026-11-24T12:30:45.123456789Z");
        check("PFE05R1-U03 fractional +00:00 (nine digits) is admitted with every digit preserved; equals its Z form",
                admitted(f, frac) && admitted(fz, "2026-11-24T12:30:45.123456789Z") && get(f, "projection").equals(get(fz, "projection")), f.get("message"));
        Map<String, Object> one = withTime("2026-11-24T12:30:45.5+00:00");
        check("PFE05R1-U04 one fraction digit with +00:00 is admitted", admitted(one, "2026-11-24T12:30:45.5+00:00"), one.get("message"));

        Object[][] refused = {
            {"+01:00", "2026-11-24T12:30:45+01:00"}, {"-05:00", "2026-11-24T12:30:45-05:00"}, {"+00:30", "2026-11-24T12:30:45+00:30"},
            {"-00:00 (unknown local offset)", "2026-11-24T12:30:45-00:00"}, {"+0000", "2026-11-24T12:30:45+0000"}, {"+00", "2026-11-24T12:30:45+00"},
            {"+00:00Z", "2026-11-24T12:30:45+00:00Z"}, {"Z+00:00", "2026-11-24T12:30:45Z+00:00"}, {"space before offset", "2026-11-24T12:30:45 +00:00"},
            {"hour 24 +00:00", "2026-11-24T24:00:00+00:00"}, {"second 60 +00:00", "2026-12-31T23:59:60+00:00"}, {"Feb 30 +00:00", "2026-02-30T00:00:00+00:00"},
            {"no seconds +00:00", "2026-11-24T12:30+00:00"}, {"10 fraction digits +00:00", "2026-11-24T12:30:45.1234567891+00:00"},
            {"empty fraction +00:00", "2026-11-24T12:30:45.+00:00"}, {"signed year +00:00", "+2026-11-24T12:30:45+00:00"},
            {"date only", "2026-11-24"}, {"no zone", "2026-11-24T12:30:45"}, {"lowercase z", "2026-11-24T12:30:45z"},
        };
        for (Object[] row : refused) {
            Map<String, Object> r = withTime(row[1]);
            check("PFE05R1-R " + row[0] + " stays MALFORMED (numeric/2 schema)", Pfe05NumericV2Tests.malformed(r), r.get("type") + " " + r.get("code"));
        }

        System.out.println(passed + " PF-E05-R1 UTC checks passed, " + failed + " failed.");
        if (failed > 0) System.exit(1);
    }
}
