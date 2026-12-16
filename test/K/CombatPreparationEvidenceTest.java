package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureSnapshot;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence;
import gg.feral.burrow.core.AccountContext.Spellbook;
import java.time.Instant;

public final class CombatPreparationEvidenceTest {
    public static void main(String[] args) {
        var scope = AccountScope.of("live-sim-spellbook", 1);
        var at = Instant.EPOCH;
        var normal = FixtureSnapshot.builder(scope).spellbook(Evidence.verified("NORMAL", at, "fixture")).build();
        var lunar = FixtureSnapshot.builder(scope).spellbook(Evidence.verified("LUNAR", at, "fixture")).build();
        var stale = FixtureSnapshot.builder(scope).spellbook(Evidence.stale("LUNAR", at, "fixture")).build();
        if (BurrowCombatAdvisor.accountContext(normal).spellbook() != Spellbook.STANDARD
            || BurrowCombatAdvisor.accountContext(lunar).spellbook() != Spellbook.LUNAR
            || BurrowCombatAdvisor.accountContext(stale).spellbook() != Spellbook.UNKNOWN
            || CombatEvidence.key(normal).equals(CombatEvidence.key(lunar))
            || CombatEvidence.key(lunar).equals(CombatEvidence.key(stale))
            || java.util.Objects.equals(CombatEvidence.authority(CombatEvidence.key(normal)),
                CombatEvidence.authority(CombatEvidence.key(lunar)))
            || CombatEvidence.swapAuthority(CombatEvidence.key(normal)).equals(CombatEvidence.swapAuthority(CombatEvidence.key(lunar))))
            throw new AssertionError("Preparation must consume only a verified active spellbook and retire stale plans");
        System.out.println("CombatPreparationEvidenceTest passed");
    }
}
