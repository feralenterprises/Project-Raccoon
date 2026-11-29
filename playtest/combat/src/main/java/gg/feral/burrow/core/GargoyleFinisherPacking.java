package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.List;
import java.util.Map;

/**
 * AFK-P06: verified Grotesque Guardians Dusk finishing mechanic.
 * A Granite hammer is a legitimate combat weapon / finisher, not a mandatory unique drop
 * for a first kill. Rock hammer (4162) and rock thrownhammer (21754) also satisfy it.
 * This adds trip items only; it never chooses combat gear or clears the Slayer-task gate.
 */
final class GargoyleFinisherPacking {
    static final int ROCK_HAMMER = 4162, ROCK_THROWNHAMMER = 21754, GRANITE_HAMMER = 21742;
    private static final int[] ALTERNATIVES = {ROCK_HAMMER, ROCK_THROWNHAMMER, GRANITE_HAMMER};
    private GargoyleFinisherPacking() {}

    static void review(String boss, List<GearCell> gear, List<SupplyCell> inv,
                       Map<Integer,Integer> remaining, List<String> blockers,
                       List<String> checks, List<String> notes) {
        if (!"Grotesque Guardians".equals(boss)) return;
        // A *physically worn* Granite hammer satisfies Dusk's finisher mechanic.
        for (GearCell cell : gear)
            if (cell != null && cell.shown() != null && cell.shown().id() == GRANITE_HAMMER
                && cell.status().physicallyOwned()) return;
        // Carrying a finishing tool already satisfies the requirement. A Wiki placeholder does not.
        for (SupplyCell cell : inv)
            if (TripAccess.physical(cell) && finishingTool(cell.shown().id())) {
                if (cell.shown().id() == ROCK_THROWNHAMMER)
                    checks.add("Dusk finisher: rock thrownhammers are consumed; verify enough for the intended kills");
                return;
            }

        int owned = 0;
        for (int id : ALTERNATIVES)
            if (remaining.getOrDefault(id, 0) > 0) { owned = id; break; }
        if (owned == 0) {
            blockers.add("Dusk finisher: no rock hammer or equivalent observed (rock hammer, rock thrownhammer, or granite hammer). "
                + "A rock hammer can be obtained from a Slayer Master for 500 coins; Granite hammer is NOT required");
            // A previously planned but unobserved rock hammer already occupies the Wiki grid.
            if (placeholder(inv) < 0) {
                for (int i = 0; i < inv.size(); i++) if (inv.get(i).status() == SupplyStatus.EMPTY) {
                    Item missing = item(ROCK_HAMMER);
                    inv.set(i, new SupplyCell(missing, missing, SupplyStatus.NOT_OBSERVED,
                        "Required Dusk finisher, not currently observed; obtain a rock hammer"));
                    break;
                }
            }
            return;
        }

        int at = placeholder(inv);
        if (at < 0) at = TripAccess.place(inv);
        if (at < 0) {
            blockers.add("Dusk finisher: owned " + item(owned).name()
                + " has no inventory slot; free one before the trip");
            return;
        }
        SupplyCell previous = inv.get(at);
        if (TripAccess.physical(previous))
            remaining.merge(previous.shown().id(), Math.max(1, previous.shown().amount()), Integer::sum);
        remaining.put(owned, remaining.get(owned)-1);
        Item tool = item(owned);
        inv.set(at, new SupplyCell(tool, tool, SupplyStatus.STOCKED,
            "Required Dusk finisher; physically observed in bank or carried inventory"));
        notes.add("Dusk finisher: carry owned " + tool.name()
            + "; a Granite hammer is a valid optional combat weapon, NOT an access requirement");
        if (previous != null && TripAccess.physical(previous))
            notes.add("Dusk finisher: replaced one planned " + previous.shown().name()
                + " inventory slot; restore trip food or potion budget if needed");
        if (owned == ROCK_THROWNHAMMER)
            checks.add("Dusk finisher: rock thrownhammers are consumed; verify enough for the intended kills");
    }

    static boolean finishingTool(int itemId) {
        return itemId == ROCK_HAMMER || itemId == ROCK_THROWNHAMMER || itemId == GRANITE_HAMMER;
    }

    private static int placeholder(List<SupplyCell> inv) {
        for (int i = 0; i < inv.size(); i++) {
            var c = inv.get(i);
            if (c != null && !TripAccess.physical(c) && c.planned() != null
                && finishingTool(c.planned().id())) return i;
        }
        return -1;
    }

    private static Item item(int id) {
        return new Item(id, gg.feral.burrow.Java11Compat.on(id, __sel44 -> { switch (__sel44) {
case ROCK_HAMMER: return "Rock hammer";
case ROCK_THROWNHAMMER: return "Rock thrownhammer";
case GRANITE_HAMMER: return "Granite hammer";
default: throw new IllegalArgumentException("Unsupported finisher " + id);
} }), 1);
    }
}
