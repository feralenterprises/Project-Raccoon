package gg.feral.burrow.core;

import java.util.Map;

public final class VariantRequirementTest {
    public static void main(String[] args) {
        if (ItemVariantPolicy.ownedLootingBag(11941, Map.of(22586, 1)) != 22586
            || ItemVariantPolicy.ownedLootingBag(22586, Map.of(11941, 1)) != 11941
            || ItemVariantPolicy.ownedLootingBag(11941, Map.of(22586, 0)) != 11941
            || ItemVariantPolicy.ownedLootingBag(11941, Map.of(11941, 1, 22586, 1)) != 11941)
            throw new AssertionError("Looting bag supply must use a positively observed physical ID");
        System.out.println("VariantRequirementTest passed");
    }
}
