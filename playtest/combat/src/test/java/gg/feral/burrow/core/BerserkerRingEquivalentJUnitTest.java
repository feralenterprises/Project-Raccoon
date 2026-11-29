package gg.feral.burrow.core;

import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Owner sweep 2026-11-22: an owned Emir's Arena Berserker ring (i) 26770 was reported "not a reviewed equivalent". */
final class BerserkerRingEquivalentJUnitTest {
    static final Item PLANNED = new Item(11773, "Berserker ring (i)", 1);

    @Test void emirsArenaImbueIsAUsableReviewedEquivalent() {
        var hits = NamedVariantRules.classify(PLANNED, Map.of(26770, 1), Map.of(26770, "Berserker ring (i)"));
        assertEquals(1, hits.size(), String.valueOf(hits));
        assertEquals(NamedVariantRules.Rule.REVIEWED_EQUIVALENT, hits.get(0).rule());
        assertTrue(hits.get(0).usable());
        assertFalse(hits.get(0).note().contains("not a reviewed equivalent"), hits.get(0).note());
    }
    @Test void lastManStandingCopyStaysUnusable() {
        var hits = NamedVariantRules.classify(PLANNED, Map.of(23595, 1), Map.of(23595, "Berserker ring (i)"));
        assertTrue(hits.stream().noneMatch(NamedVariantRules.Hit::usable), String.valueOf(hits));
    }
    @Test void unrelatedSameNameStaysUnreviewed() {
        var hits = NamedVariantRules.classify(new Item(1704, "Amulet of glory", 1), Map.of(99999, 1), Map.of(99999, "Amulet of glory"));
        assertEquals(NamedVariantRules.Rule.SAME_NAME_UNREVIEWED, hits.get(0).rule());
    }
}
