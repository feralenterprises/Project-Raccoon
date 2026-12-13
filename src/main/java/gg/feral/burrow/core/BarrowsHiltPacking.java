package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.inventory.SupplyCatalog;
import java.util.List;
import java.util.Map;

/**
 * AFK-P07: optional Barrows prayer-drain saving item, based only on physically
 * observed stock. A Ghommal's hilt 2+ must be EQUIPPED when prayer drains;
 * possession alone does not prevent drain. This never adds a boss blocker.
 *
 * Source: https://oldschool.runescape.wiki/w/Barrows/Strategies
 */
final class BarrowsHiltPacking {
    static final int HILT_2 = 25928, HILT_3 = 25930, HILT_4 = 25932,
                     HILT_5 = 25934, HILT_6 = 25936,
                     AV_DEFENDER_5 = 27550, AV_DEFENDER_6 = 27552;
    private static final int[] PREFERENCE = {
        AV_DEFENDER_6, HILT_6, AV_DEFENDER_5, HILT_5, HILT_4, HILT_3, HILT_2
    };
    private BarrowsHiltPacking() {}

    static boolean supportsDrainProtection(int id) {
        for (int eligible : PREFERENCE) if (eligible == id) return true;
        return false;
    }

    static void review(String boss, List<GearCell> gear, List<SupplyCell> inventory,
                       Map<Integer,Integer> remaining, List<String> notes) {
        if (!"Barrows".equals(boss)) return;

        for (GearCell cell : gear) {
            if (cell != null && cell.shown() != null
                    && cell.status().physicallyOwned() && supportsDrainProtection(cell.shown().id())) {
                notes.add("Barrows: worn " + cell.shown().name()
                    + " prevents periodic Prayer drain while equipped; verify active Combat Achievement reward");
                return;
            }
        }
        for (SupplyCell cell : inventory) {
            if (TripAccess.physical(cell) && supportsDrainProtection(cell.shown().id())) {
                notes.add("Barrows: carry " + cell.shown().name()
                    + "; equip it before the periodic Prayer drain. Carrying it alone is not sufficient");
                return;
            }
        }

        int chosen = 0;
        for (int id : PREFERENCE) if (remaining.getOrDefault(id, 0) > 0) { chosen = id; break; }
        if (chosen == 0) {
            notes.add("Barrows optional: Ghommal's hilt 2 or higher prevents periodic Prayer drain when equipped;"
                + " none was observed. It is NOT required to enter Barrows");
            return;
        }

        int slot = -1;
        for (int i = 0; i < inventory.size(); i++)
            if (inventory.get(i).status() == SupplyStatus.EMPTY) { slot = i; break; }
        if (slot < 0) {
            for (int i = inventory.size() - 1; i >= 0; i--) {
                var prior = inventory.get(i);
                if (!TripAccess.physical(prior)) continue;
                var family = SupplyCatalog.family(prior.shown().id());
                if (family.isPresent() && family.get().role() == SupplyCatalog.Role.FOOD
                        && !family.get().potion()) { slot = i; break; }
            }
        }
        Item hilt = item(chosen);
        if (slot < 0) {
            notes.add("Barrows optional: you own " + hilt.name()
                + ", but this pack has no spare inventory cell. Carry it only after manually freeing space");
            return;
        }

        SupplyCell old = inventory.get(slot);
        if (TripAccess.physical(old))
            remaining.merge(old.shown().id(), Math.max(1, old.shown().amount()), Integer::sum);
        remaining.put(chosen, remaining.get(chosen) - 1);
        inventory.set(slot,new SupplyCell(hilt,hilt,SupplyStatus.STOCKED,
            "Owned optional Barrows switch; must be equipped during periodic Prayer drain"));
        notes.add("Barrows: add owned " + hilt.name()
            + " as an optional Prayer-drain switch. EQUIP before the drain; an inventory-only hilt does not protect you");
        if (TripAccess.physical(old))
            notes.add("Barrows: " + hilt.name() + " replaced one " + old.shown().name()
                + " slot. Recheck trip food and prayer supplies");
    }

    private static Item item(int id) {
        if (id == AV_DEFENDER_5 || id == AV_DEFENDER_6)
            return new Item(id,"Ghommal's avernic defender " + (id == AV_DEFENDER_5 ? "5" : "6"),1);
        return new Item(id,"Ghommal's hilt " + ((id - HILT_2) / 2 + 2),1);
    }
}
