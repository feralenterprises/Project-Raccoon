package gg.feral.burrow.core;

import java.util.Map;

public final class VariantRequirementTest {
    public static void main(String[] args) {
        if (ItemVariantPolicy.ownedLootingBag(11941, Map.of(22586, 1)) != 22586
            || ItemVariantPolicy.ownedLootingBag(22586, Map.of(11941, 1)) != 11941
            || ItemVariantPolicy.ownedLootingBag(11941, Map.of(22586, 0)) != 11941
            || ItemVariantPolicy.ownedLootingBag(11941, Map.of(11941, 1, 22586, 1)) != 11941)
            throw new AssertionError("Looting bag supply must use a positively observed physical ID");
        var bank = new com.feralenterprises.raccoon.playtest.r02.host.BankCapture();
        var raw = new com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Raw(true, true, true, false,
            123, 123, java.util.List.of(
                new com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Slot(13705, 1, true, true),
                new com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Slot(11905, 1, true)), 2);
        bank.offer(raw, java.time.Instant.EPOCH);
        bank.offer(raw, java.time.Instant.EPOCH.plusSeconds(1));
        var captured = bank.accepted();
        if (!captured.items.equals(Map.of(11905, 1L)))
            throw new AssertionError("Placeholder must count as a raw bank slot, never as stock");
        var account = new com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Account(
            Map.of("bank", Map.of("11905", 1L, "11908", 4L), "bankComplete", true,
                "carried", Map.of("11907", 1L), "carriedComplete", true));
        if (account.ownedNow(java.util.List.of(11907, 11905)) != 2
                || account.ownedNow(java.util.List.of(12899)) != 0
                || account.owned(java.util.List.of(11907)) != 2)
            throw new AssertionError("Planner requirements must consume reviewed charged variants once");
        System.out.println("VariantRequirementTest passed");
    }
}
