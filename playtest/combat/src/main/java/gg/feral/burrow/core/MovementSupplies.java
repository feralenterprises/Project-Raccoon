package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.BestBankPlanner.SupplyWarning;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.inventory.SupplyCatalog;
import gg.feral.burrow.inventory.SupplyCatalog.Family;
import java.util.List;
import java.util.Map;

/** Movement allocation within the same physical inventory pass as protection, switches and food. */
final class MovementSupplies {
    private MovementSupplies() {}

    static void reserve(Plan plan, BankEvidence evidence, AccountContext account, List<SupplyCell> cells,
                        Map<Integer, Integer> stock, List<String> blockers, List<String> checks,
                        List<String> shortages, int switchSpace) {
        if (!account.membersEquipmentAllowedFor(plan.boss())) return;
        boolean mole = "Giant Mole".equals(plan.boss());
        boolean kiting = "Commander Zilyana".equals(plan.boss()) &&
            (plan.method().toLowerCase(java.util.Locale.ROOT).contains("ranged") ||
                cells.stream().anyMatch(c -> isMovement(c.planned()) && family(c.planned()) != SupplyCatalog.GUTHIX_REST));
        if (!mole && !kiting) return;

        Item preferred = reference(mole ? SupplyCatalog.STAMINA : SupplyCatalog.EXTENDED_STAMINA);
        int referenceSlots = 0;
        for (int i = 0; i < cells.size(); i++) {
            SupplyCell cell = cells.get(i);
            if (!isMovement(cell.planned()) || family(cell.planned()) == SupplyCatalog.GUTHIX_REST) continue;
            referenceSlots += LoadoutInventory.packed(cell) ? 1 : Math.max(1, cell.planned().amount());
            if (LoadoutInventory.packed(cell)) stock.merge(cell.shown().id(), cell.shown().amount(), Integer::sum);
            LoadoutInventory.retireShortage(cell.planned().name(), shortages, blockers);
            cells.set(i, new SupplyCell(null, null, SupplyStatus.EMPTY, ""));
        }

        // Planning budgets, in percentage points across the trip. They are not measured energy use or kill forecasts.
        int target = mole ? 40 : 160;
        int minimum = mole ? 0 : 80;
        int limit = mole ? 1 : Math.max(2, Math.min(4, referenceSlots + 1));
        int restoration = 0, coverage = 0, packed = 0, marked = -1;
        boolean teaUsable = account.quest("One Small Favour") == AccountContext.Check.MET;
        while (packed < limit && (restoration < target || kiting && coverage < 8 && packed < 2)) {
            var pick = best(stock, teaUsable, kiting ? 100 : 10);
            int at = placement(cells, switchSpace, kiting);
            if (pick == null || at < 0) break;
            SupplyCell old = cells.get(at);
            if (LoadoutInventory.packed(old)) stock.merge(old.shown().id(), old.shown().amount(), Integer::sum);
            Family family = SupplyCatalog.family(pick.id()).orElseThrow();
            int minutes = SupplyCatalog.drainReductionMinutesPerDose(family);
            restoration += SupplyCatalog.energyPerDose(family) * pick.doses();
            coverage += minutes * pick.doses();
            stock.compute(pick.id(), (id, units) -> units > 1 ? units - 1 : null);
            cells.set(at, new SupplyCell(preferred, new Item(pick.id(), pick.name(), 1), SupplyStatus.STOCKED,
                "Run energy for " + plan.boss() + ". " + family.effect()));
            if (marked < 0 || SupplyCatalog.drainReductionMinutesPerDose(family(cells.get(marked).shown())) > 0 && minutes == 0)
                marked = at;
            packed++;
        }
        if (mole) return;
        if (packed == 0) {
            blockers.add("Run energy: no usable restoration fits for sustained Zilyana kiting. Prepare a movement supply or use a different strategy.");
            return;
        }
        if (coverage >= 8 && restoration >= target) return;

        // Evaluate the compromise across the packed kit. The same potion is ordinary at Mole.
        boolean significant = restoration < minimum && coverage < 8;
        String impact = significant ? "Too little for sustained kiting." : "Expect shorter kiting trips.";
        String packedCoverage = coverage == 0 ? "no depletion reduction" : "up to " + coverage + " min of stamina";
        String space = packed > referenceSlots && referenceSlots > 0 ? " Extra vials take room from other supplies." : "";
        String evidenceNote = evidence.bankStillOpen() ? "" : " Recheck previously observed stock.";
        SupplyCell representative = cells.get(marked);
        String detail = "Run-energy compromise. Preferred: sustained stamina coverage. Selected: "
            + representative.shown().name() + ". Packed: " + restoration + " energy points in "
            + packed + (packed == 1 ? " slot" : " slots") + ", " + packedCoverage + ". "
            + impact + space + evidenceNote;
        cells.set(marked, new SupplyCell(preferred, representative.shown(), representative.status(), detail,
            significant ? SupplyWarning.SIGNIFICANT : SupplyWarning.CAUTION));
        if (significant) blockers.add("Run energy: movement reserve is too low to recommend sustained Zilyana kiting.");
        else checks.add("Run energy: " + impact);
    }

    private static SupplyCatalog.Item best(Map<Integer, Integer> stock, boolean teaUsable, int reductionWeight) {
        SupplyCatalog.Item best = null;
        int score = 0;
        for (Family family : SupplyCatalog.families()) {
            int restoration = SupplyCatalog.energyPerDose(family);
            if (restoration == 0 || family == SupplyCatalog.GUTHIX_REST && !teaUsable) continue;
            int minutes = SupplyCatalog.drainReductionMinutesPerDose(family);
            for (var item : family.items()) {
                int value = (restoration + reductionWeight * minutes) * item.doses();
                if (value > score && stock.getOrDefault(item.id(), 0) > 0) {
                    best = item;
                    score = value;
                }
            }
        }
        return best;
    }

    private static int placement(List<SupplyCell> cells, int switchSpace, boolean mayReplaceFood) {
        int empty = -1, empties = 0, food = -1, foods = 0, optional = -1;
        for (int i = 0; i < cells.size(); i++) {
            SupplyCell cell = cells.get(i);
            if (cell.status() == SupplyStatus.EMPTY) {
                if (empty < 0) empty = i;
                empties++;
            } else if (LoadoutInventory.packed(cell) && family(cell.shown()) != null
                && family(cell.shown()).role() == SupplyCatalog.Role.FOOD && !family(cell.shown()).potion()) {
                food = i;
                foods++;
            } else if (cell.status() == SupplyStatus.NOT_OBSERVED && family(cell.planned()) != null
                && family(cell.planned()).role() == SupplyCatalog.Role.FOOD) optional = i;
        }
        if (empties > switchSpace) return empty;
        if (optional >= 0) return optional;
        return mayReplaceFood && foods > 2 ? food : -1;
    }

    private static boolean isMovement(Item item) { return SupplyCatalog.energyPerDose(family(item)) > 0; }
    private static Family family(Item item) { return item == null ? null : SupplyCatalog.family(item.id()).orElse(null); }

    private static Item reference(Family family) {
        return new Item(family.primary().id(), family.primary().name(), 1);
    }
}
