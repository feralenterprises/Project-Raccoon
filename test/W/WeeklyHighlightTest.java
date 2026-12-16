package com.feralenterprises.raccoon.playtest.r02.panel.home;

import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.EncounterDef;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.Registry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Verified boss kills stay eligible for the weekly highlight when the same login holds other loot. All records are synthetic. */
public final class WeeklyHighlightTest {
    private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");
    private static final Registry REGISTRY = new Registry(List.of(), List.of(
        new EncounterDef("brutus", "Brutus", "", "", "brutus"),
        new EncounterDef("scurrius", "Scurrius", "", "", "scurrius")));
    private static final int COW_SLIPPERS = 33093;

    public static void main(String[] args) {
        var plain = record("plain", "brutus", "2026-12-15T10:00:00Z", Map.of("brutus", 3L), Map.of("NPC / Brutus", Map.of(558, 36L)));
        // The recorder leaves a mixed login without a single encounter.
        var mixed = record("mixed", null, "2026-12-16T01:00:00Z", Map.of("brutus", 6L),
            Map.of("NPC / Brutus", Map.of(COW_SLIPPERS, 1L), "NPC / Goblin", Map.of(526, 10L)));
        expect(List.of(plain, mixed), "Cow slippers", "mixed", "brutus");

        // The same item from another source is not credited to the boss, but the kills still count.
        var foreign = record("foreign", null, "2026-12-16T01:00:00Z", Map.of("brutus", 6L),
            Map.of("NPC / Brutus", Map.of(558, 9L), "NPC / Goblin", Map.of(COW_SLIPPERS, 1L)));
        expect(List.of(plain, foreign), "6 Brutus kills", "foreign", "brutus");

        // Two bosses in one login: the drop's own boss leads, otherwise the higher verified count.
        var drop = record("two", null, "2026-12-16T01:00:00Z", Map.of("brutus", 1L, "scurrius", 12L),
            Map.of("NPC / Brutus", Map.of(COW_SLIPPERS, 1L), "NPC / Scurrius", Map.of(558, 9L)));
        expect(List.of(drop), "Cow slippers", "two", "brutus");
        var counts = record("two", null, "2026-12-16T01:00:00Z", Map.of("brutus", 2L, "scurrius", 4L), Map.of());
        expect(List.of(counts), "4 Scurrius kills", "two", "scurrius");

        // Loot without a verified kill, and sessions outside the week, are still not wins.
        var unverified = record("loot", null, "2026-12-16T01:00:00Z", Map.of(), Map.of("NPC / Brutus", Map.of(COW_SLIPPERS, 1L)));
        var old = record("old", null, "2026-12-01T01:00:00Z", Map.of("brutus", 6L), Map.of("NPC / Brutus", Map.of(COW_SLIPPERS, 1L)));
        if (HomeHighlights.win(List.of(), List.of(unverified, old), REGISTRY, NOW) != null)
            throw new AssertionError("a highlight needs a verified kill inside the week");
        System.out.println("WeeklyHighlightTest passed");
    }

    private static void expect(List<ArchiveRecord> records, String title, String id, String encounter) {
        List<ArchiveRecord> order = new ArrayList<>(records);
        for (int pass = 0; pass < 2; pass++) {
            var win = HomeHighlights.win(List.of(), order, REGISTRY, NOW);
            if (win == null || !title.equals(win.title) || !id.equals(win.id) || !encounter.equals(win.encounter))
                throw new AssertionError("expected " + title + " but was " + (win == null ? null : win.title + " / " + win.id + " / " + win.encounter));
            Collections.reverse(order);
        }
    }

    private static ArchiveRecord record(String id, String encounter, String end, Map<String, Long> kills, Map<String, Map<Integer, Long>> loot) {
        Instant at = Instant.parse(end);
        int count = (int) kills.values().stream().mapToLong(Long::longValue).sum();
        return new ArchiveRecord(id, null, encounter, "Login session", ArchiveRecord.Kind.COMBAT, at.minusSeconds(3600),
            Evidence.unavailable(), Evidence.unavailable(), count == 0 ? Evidence.unavailable() : Evidence.count(count, at, "fixture"),
            Evidence.unavailable(), "Kills", Evidence.unavailable(), Evidence.unavailable(), Evidence.unavailable(), null,
            Map.of(), Map.of(), loot, Map.of(), kills, Map.of());
    }
}
