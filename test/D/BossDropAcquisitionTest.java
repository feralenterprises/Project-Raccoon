package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.ArchiveRecord;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.shared.BossAcquisitions;
import java.time.Instant;
import java.util.Map;

public final class BossDropAcquisitionTest {
    public static void main(String[] args) {
        var record = new ArchiveRecord("synthetic-brutus", "brutus", "brutus", "Brutus", ArchiveRecord.Kind.COMBAT,
            Instant.EPOCH, Evidence.unknown(), Evidence.unknown(), Evidence.count(6, Instant.EPOCH, "fixture"),
            Evidence.unknown(), "kills", Evidence.unknown(), Evidence.unknown(), Evidence.unknown(), "",
            Map.of(), Map.of(), Map.of("NPC / brutus", Map.of(33096, 1L), "NPC / rat", Map.of(33093, 4L)),
            Map.of(), Map.of("brutus", 6L), Map.of());
        var drops = BossAcquisitions.observed(record, "Brutus");
        if (drops.size() != 1 || drops.get(0).id != 33093 || drops.get(0).quantity != 1
            || !"Cow slippers".equals(drops.get(0).name) || !BossAcquisitions.observed(record, "Scurrius").isEmpty())
            throw new AssertionError("Acquisition must retain the exact source and collapse only recognized variants");
        System.out.println("BossDropAcquisitionTest passed");
    }
}
