package gg.feral.burrow.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;

class BestBankMatchesJUnitTest {
    private VerifiedOutfitterCatalog.Profile candidate() {
        return VerifiedOutfitterCatalog.profiles("Scurrius").get(0);
    }
    @Test void usableDegradedVariantRetainsObservedIdWhileBrokenAndUnknownStayExcluded() {
        var original = candidate();
        var gear = new ArrayList<>(original.gear());
        var helm = new VerifiedOutfitterCatalog.Item(4716, "Dharok's helm", 1);
        gear.set(0, helm);
        var profile = new VerifiedOutfitterCatalog.Profile(original.boss(), original.method(), original.style(),
            original.source(), gear, original.inventory(), original.notes());
        var result = BestBankMatches.gear(profile, Map.of(90101, 1, 90102, 1),
            Map.of(90101, "Dharok's helm 75", 90102, "Dharok's helm 0")).get(0);
        assertEquals(BestBankMatches.Status.REVIEWED_VARIANT, result.status());
        assertEquals(90101, result.observedId());
        assertFalse(BestBankMatches.gear(profile, Map.of(90102, 1), Map.of(90102, "Dharok's helm 0")).get(0).confirmed());
        assertFalse(BestBankMatches.gear(profile, Map.of(90101, 1), Map.of()).get(0).confirmed());
    }

    @Test void observedExactGearNeverChangesWikiProfile() {
        var original=candidate();
        var before=List.copyOf(original.gear());
        int id=original.gear().get(0).id();
        var results=BestBankMatches.gear(original,Map.of(id,1));
        assertEquals(BestBankMatches.Status.EXACT,results.get(0).status());
        assertEquals(BestBankMatches.Status.NOT_OBSERVED,results.get(1).status());
        assertEquals(before,original.gear());
    }
    @Test void verifiedImbuedRingVariantIsAcceptedButPlainRingIsNot() {
        var profile=candidate();
        assertEquals(11773,profile.gear().get(10).id());
        assertEquals(BestBankMatches.Status.REVIEWED_VARIANT,
            BestBankMatches.gear(profile,Map.of(25264,1)).get(10).status());
        assertEquals(25264,BestBankMatches.gear(profile,Map.of(25264,1)).get(10).observedId());
        assertEquals(BestBankMatches.Status.NOT_OBSERVED,
            BestBankMatches.gear(profile,Map.of(6737,1)).get(10).status());
    }
    @Test void absentBankEvidenceNeverBecomesMissingOrOwned() {
        var result=BestBankMatches.gear(candidate(),Map.of());
        assertEquals(11,result.size());
        for(var match:result) assertFalse(match.confirmed());
        assertEquals(BestBankMatches.Status.NOT_OBSERVED,result.get(0).status());
    }
    @Test void insufficientAmmoOnlyCountsAsPartial() {
        var profile=TieredOutfitterCatalog.find("King Black Dragon", "Crossbow, standard route", TieredOutfitterCatalog.Tier.ENTRY).profile();
        var ammo=profile.gear().get(3);
        assertTrue(ammo.amount()>1);
        assertEquals(BestBankMatches.Status.PARTIAL_STACK,
            BestBankMatches.gear(profile,Map.of(ammo.id(),ammo.amount()-1)).get(3).status());
    }
    @Test void switchUsesExactReviewedVariantAndRequiresLiveStockForOptionalGear() {
        var helm = new VerifiedOutfitterCatalog.Item(4716, "Dharok's helm", 1);
        var stock = Map.of(4881, 1, 4884, 1);
        var names = Map.of(4881, "Dharok's helm 75", 4884, "Dharok's helm 0");
        var evidence = new BankEvidence(stock, Map.of(), Map.of(), BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT,
            10, true, false);
        var hit = BestBankPlanner.reviewedSwitchVariant(helm, stock, names, evidence, true, 1).orElseThrow();
        assertEquals(4881, hit.itemId());
        assertTrue(BestBankPlanner.reviewedSwitchVariant(helm, stock, names, evidence.markStale(), true, 1).isEmpty());
        assertTrue(BestBankPlanner.reviewedSwitchVariant(helm, Map.of(4884, 1), names, evidence, false, 1).isEmpty());
        assertTrue(BestBankPlanner.reviewedSwitchVariant(helm, stock, Map.of(), evidence, false, 1).isEmpty());
        var trident = new VerifiedOutfitterCatalog.Item(11907, "Trident of the seas", 1);
        assertTrue(BestBankPlanner.reviewedSwitchVariant(trident, Map.of(11908, 1),
            Map.of(11908, "Uncharged trident"), evidence, false, 1).isEmpty());
    }
}
