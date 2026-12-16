package com.feralenterprises.raccoon.playtest.r02.combat;

import java.util.Set;

public final class ConsumableExclusionTest {
    public static void main(String[] args) {
        Set<String> excluded = BurrowCombatAdvisor.parseExcludedSupplies(
            "Vorkath\tBALANCED\n@exclude\trestore\n@exclude\tshark\n@exclude\tdeath\n");
        if (!excluded.equals(Set.of("restore", "shark"))) throw new AssertionError(excluded);
        for (int id : new int[]{3024, 3026, 3028, 3030, 385})
            if (!BurrowCombatAdvisor.excluded(id, excluded)) throw new AssertionError("Dose or food escaped exclusion: " + id);
        for (int id : new int[]{2434, 560, 4151})
            if (BurrowCombatAdvisor.excluded(id, excluded)) throw new AssertionError("Unrelated stock excluded: " + id);
        System.out.println("ConsumableExclusionTest passed");
    }
}
