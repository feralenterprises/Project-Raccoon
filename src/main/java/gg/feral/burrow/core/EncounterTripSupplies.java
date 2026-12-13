package gg.feral.burrow.core;

import gg.feral.burrow.core.AccountContext.Check;
import gg.feral.burrow.core.AccountContext.Spellbook;
import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.inventory.SupplyCatalog;
import gg.feral.burrow.inventory.SupplyCatalog.Role;
import gg.feral.burrow.inventory.SupplySubstitutes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reserves Abyssal Sire supplies before food fill.
 *
 * <p>Shadow spells are Ancient Magicks (Desert Treasure I). Wiki stun chances, consulted 2026-11-10:
 * Shadow rush 52 Magic / 25%, burst 64 / 50%, blitz 76 / 75%, barrage 88 / 100%
 * (https://oldschool.runescape.wiki/w/Abyssal_Sire/Strategies). Rune quantities and elemental-staff
 * substitutions come from {@link RexSpellCosts}. Owning those runes is not a cast.
 *
 * <p>Four prayer vials and one poison-status cure are a recommended budget. Miasma damage is not
 * stopped by antipoison. Phase movement is not modelled, so a Sire plan is not full encounter readiness.
 * Stock that is not in the bank is never invented.
 */
final class EncounterTripSupplies {
    /** Recommended trip budget. Fewer vials do not reject the fight. */
    static final int SIRE_PRAYER_VIALS = 4;
    /** Extra disorient attempts to carry when the bank has them. One cast is the attempt. */
    static final int SIRE_STUN_CASTS = 4;
    private static final List<ShadowSpell> SHADOW_SPELLS = List.of(
        new ShadowSpell("shadow barrage", 88, 100),
        new ShadowSpell("shadow blitz", 76, 75),
        new ShadowSpell("shadow burst", 64, 50),
        new ShadowSpell("shadow rush", 52, 25));

    private EncounterTripSupplies() {}

    private static final class ShadowSpell {
	private final String name;
	private final int magicLevel;
	private final int stunPercent;
	public ShadowSpell(String name, int magicLevel, int stunPercent) {
		this.name = name;
		this.magicLevel = magicLevel;
		this.stunPercent = stunPercent;
	}
	public String name() { return name; }
	public int magicLevel() { return magicLevel; }
	public int stunPercent() { return stunPercent; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof ShadowSpell)) return false;
		ShadowSpell o = (ShadowSpell) other;
		return java.util.Objects.equals(name, o.name) && magicLevel == o.magicLevel && stunPercent == o.stunPercent;
	}
	@Override public int hashCode() { return java.util.Objects.hash(name, magicLevel, stunPercent); }
	@Override public String toString() { return "ShadowSpell[" + "name=" + name + ", " + "magicLevel=" + magicLevel + ", " + "stunPercent=" + stunPercent + "]"; }
}

    private static final class SpellAttempt {
	private final ShadowSpell spell;
	private final Map<Integer,Integer> costs;
	private final int casts;
	private final Check level;
	public SpellAttempt(ShadowSpell spell, Map<Integer,Integer> costs, int casts, Check level) {
		this.spell = spell;
		this.costs = costs;
		this.casts = casts;
		this.level = level;
	}
	public ShadowSpell spell() { return spell; }
	public Map<Integer,Integer> costs() { return costs; }
	public int casts() { return casts; }
	public Check level() { return level; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof SpellAttempt)) return false;
		SpellAttempt o = (SpellAttempt) other;
		return java.util.Objects.equals(spell, o.spell) && java.util.Objects.equals(costs, o.costs) && casts == o.casts && java.util.Objects.equals(level, o.level);
	}
	@Override public int hashCode() { return java.util.Objects.hash(spell, costs, casts, level); }
	@Override public String toString() { return "SpellAttempt[" + "spell=" + spell + ", " + "costs=" + costs + ", " + "casts=" + casts + ", " + "level=" + level + "]"; }
}

    static void reserve(Plan plan, List<SupplyCell> cells, Map<Integer,Integer> remaining,
                        List<String> blockers, List<String> checks, List<String> shortages, List<String> options,
                        int switchReserve, AccountContext context) {
        if (!"Abyssal Sire".equals(plan.boss())) return;
        if (context == null) context = AccountContext.UNKNOWN;
        checks.add("Unverified: Abyssal Sire phases are not modelled. Respiratory vents, the disorient timer, and miasma movement are not validated.");
        if (BossBatch01References.SIRE_MELEE.equals(plan.method())) {
            reserveShadowStun(plan, cells, remaining, blockers, checks, shortages, options, switchReserve, context);
            options.add("Abyssal Sire vents: break them before the melee finish. A ranged vent switch belongs to the hybrid method.");
        }
        reservePoisonCure(cells, remaining, options, switchReserve);
        reservePrayer(cells, remaining, options, switchReserve);
        options.add("Supply classes: a known Shadow spell is mandatory for Melee · shadow stun. Prayer vials and one poison-status cure are recommended. Food is optional. Unknown cast requirements stay unverified.");
    }

    private static void reservePrayer(List<SupplyCell> cells, Map<Integer,Integer> remaining,
                                      List<String> options, int switchReserve) {
        int have = 0;
        for (var cell : cells) if (LoadoutInventory.packed(cell) && role(cell) == Role.PRAYER) have++;
        int placed = 0;
        while (have + placed < SIRE_PRAYER_VIALS) {
            var best = SupplySubstitutes.bestOwned(SupplyCatalog.PRAYER_POTION.primary().id(), remaining);
            if (best.isEmpty()) break;
            int at = claim(cells, remaining, switchReserve);
            if (at < 0) {
                options.add("Recommended: prayer restoration did not fit. Mandatory switch space was kept.");
                break;
            }
            var item = best.get().item();
            take(remaining, item.id(), 1);
            SupplyStatus status = item.doses() > 0 && item.doses() < 4 ? SupplyStatus.LOWER_DOSE : SupplyStatus.STOCKED;
            Item owned = new Item(item.id(), item.name(), 1);
            cells.set(at, new SupplyCell(owned, owned, status,
                "Recommended: prayer restoration · " + item.name()
                    + " · up to " + SIRE_PRAYER_VIALS + " vials is a trip budget, not a kill requirement"));
            placed++;
        }
        int total = have + placed;
        if (total == 0)
            options.add("Recommended: up to " + SIRE_PRAYER_VIALS
                + " prayer-restoration vials. None observed. Fewer than four does not block this trip.");
        else if (total < SIRE_PRAYER_VIALS)
            options.add("Recommended: prayer budget " + total + " of " + SIRE_PRAYER_VIALS
                + " vials packed. Fewer than four does not block this trip.");
        else
            options.add("Recommended: prayer budget " + SIRE_PRAYER_VIALS + " of " + SIRE_PRAYER_VIALS + " vials packed.");
    }

    private static void reservePoisonCure(List<SupplyCell> cells, Map<Integer,Integer> remaining,
                                          List<String> options, int switchReserve) {
        boolean packed = false;
        for (var cell : cells) if (LoadoutInventory.packed(cell) && role(cell) == Role.ANTIPOISON) packed = true;
        if (!packed) {
            var best = SupplySubstitutes.bestOwned(SupplyCatalog.ANTIPOISON.primary().id(), remaining);
            if (best.isEmpty())
                options.add("Recommended: one poison-status cure. None observed. Fewer cures do not block this trip.");
            else {
                int at = claim(cells, remaining, switchReserve);
                if (at < 0)
                    options.add("Recommended: poison-status cure did not fit. Mandatory switch space was kept.");
                else {
                    var item = best.get().item();
                    take(remaining, item.id(), 1);
                    SupplyStatus status = item.doses() > 0 && item.doses() < 4 ? SupplyStatus.LOWER_DOSE : SupplyStatus.STOCKED;
                    Item owned = new Item(item.id(), item.name(), 1);
                    cells.set(at, new SupplyCell(owned, owned, status,
                        "Recommended: poison-status cure · " + item.name() + " · does not stop miasma damage"));
                }
            }
        }
        options.add("Recommended: miasma damage is not stopped by antipoison. The pool can inflict poison starting at 8. Avoiding it is not modelled.");
    }

    private static void reserveShadowStun(Plan plan, List<SupplyCell> cells, Map<Integer,Integer> remaining,
                                          List<String> blockers, List<String> checks, List<String> shortages,
                                          List<String> options, int switchReserve, AccountContext context) {
        String weapon = wornName(plan, 4);
        String shield = wornName(plan, 6);
        List<SpellAttempt> attempts = new ArrayList<>();
        for (ShadowSpell spell : SHADOW_SPELLS) {
            Map<Integer,Integer> costs = RexSpellCosts.required(spell.name(), weapon, shield);
            if (costs == null) continue;
            attempts.add(new SpellAttempt(spell, costs, castsOf(costs, cells, remaining), context.level("Magic", spell.magicLevel())));
        }
        Check quest = desertTreasure(context);
        Spellbook book = context.spellbook() == null ? Spellbook.UNKNOWN : context.spellbook();
        if (book != Spellbook.UNKNOWN && book != Spellbook.ANCIENT)
            blockers.add("Shadow stun: spellbook is " + book + ". Shadow spells are Ancient Magicks only. Owned runes do not cast them.");
        if (quest == Check.UNMET)
            blockers.add("Shadow stun: Desert Treasure I is not complete. Ancient Magicks is locked.");
        Integer magic = context.levelOf("Magic");
        if (magic != null && magic < 52) {
            blockers.add("Shadow stun: Magic " + magic + " is below Shadow rush (52). No Shadow spell can be cast.");
            noteUnknownGates(book, quest, context, checks, null);
            return;
        }
        if (attempts.isEmpty()) {
            blockers.add("Shadow stun: rune costs for the Shadow spells are not mapped.");
            return;
        }

        SpellAttempt selected = null;
        for (SpellAttempt attempt : attempts)
            if (attempt.casts() >= 1 && attempt.level() == Check.MET) { selected = attempt; break; }
        if (selected == null) {
            SpellAttempt lowestUnknown = null;
            boolean payable = false;
            boolean unknownPayable = false;
            for (int i = attempts.size() - 1; i >= 0; i--) {
                SpellAttempt attempt = attempts.get(i);
                if (attempt.casts() < 1) continue;
                payable = true;
                if (attempt.level() == Check.UNKNOWN && lowestUnknown == null) lowestUnknown = attempt;
                if (attempt.level() == Check.UNKNOWN) unknownPayable = true;
            }
            if (!payable) {
                reportMissing(attempts.get(attempts.size() - 1), cells, remaining, blockers, shortages, switchReserve);
            } else if (!unknownPayable) {
                SpellAttempt allowed = null;
                for (int i = attempts.size() - 1; i >= 0; i--)
                    if (attempts.get(i).level() == Check.MET) { allowed = attempts.get(i); break; }
                if (allowed == null) allowed = attempts.get(attempts.size() - 1);
                if (magic != null)
                    blockers.add("Shadow stun: Magic " + magic + " can cast " + allowed.spell().name()
                        + " (" + allowed.spell().magicLevel() + "). A higher spell's runes do not replace it.");
                if (allowed.casts() < 1)
                    reportMissing(allowed, cells, remaining, blockers, shortages, switchReserve);
                else
                    blockers.add("Shadow stun: Magic " + magic + " is below " + allowed.spell().name()
                        + " (" + allowed.spell().magicLevel() + "). Owned runes do not meet a cast this level allows.");
            } else selected = lowestUnknown;
        }
        if (selected == null) {
            noteUnknownGates(book, quest, context, checks, null);
            return;
        }
        boolean confirmed = book == Spellbook.ANCIENT && quest == Check.MET && selected.level() == Check.MET
            && blockers.stream().noneMatch(s -> s.startsWith("Shadow stun:"));
        int casts = Math.min(SIRE_STUN_CASTS, selected.casts());
        String label = confirmed ? "Mandatory" : "Unverified";
        for (var cost : selected.costs().entrySet()) {
            int budget = cost.getValue() * casts;
            int already = packedAmount(cells, cost.getKey());
            int add = Math.min(Math.max(0, budget - already), remaining.getOrDefault(cost.getKey(), 0));
            if (add <= 0 && already <= 0) continue;
            int at = stackSlot(cells, cost.getKey());
            if (at < 0) at = claim(cells, remaining, switchReserve);
            if (at < 0) {
                blockers.add("Shadow stun: no inventory slot for " + RexSpellCosts.name(cost.getKey()) + ". Mandatory switch space was kept.");
                continue;
            }
            if (add > 0) take(remaining, cost.getKey(), add);
            int qty = already + Math.max(0, add);
            Item rune = new Item(cost.getKey(), RexSpellCosts.name(cost.getKey()), qty);
            cells.set(at, new SupplyCell(rune, rune, SupplyStatus.STOCKED,
                label + ": " + selected.spell().name() + " · Magic " + selected.spell().magicLevel()
                    + " · " + selected.spell().stunPercent() + "% disorient chance · " + casts
                    + " cast budget. One cast is the attempt. Owned runes do not by themselves confirm the cast."));
        }
        if (casts < SIRE_STUN_CASTS)
            options.add("Recommended: " + selected.spell().name() + " stun chance is " + selected.spell().stunPercent()
                + "%. " + casts + " cast(s) packed. Extra casts are a budget, not a requirement.");
        else
            options.add("Recommended: " + selected.spell().name() + " · " + selected.spell().stunPercent()
                + "% disorient chance · " + SIRE_STUN_CASTS + "-cast budget from owned runes. This does not guarantee the disorient.");
        noteUnknownGates(book, quest, context, checks, selected);
    }

    private static void noteUnknownGates(Spellbook book, Check quest, AccountContext context,
                                        List<String> checks, SpellAttempt selected) {
        if (book == Spellbook.UNKNOWN)
            checks.add("Unverified: spellbook is not observed. Shadow spells are Ancient Magicks only. Owned runes do not confirm the cast.");
        if (quest == Check.UNKNOWN)
            checks.add("Unverified: Desert Treasure I is not observed. The Ancient Magicks unlock is unverified.");
        if (selected != null && selected.level() == Check.UNKNOWN)
            checks.add("Unverified: Magic level is not observed. " + selected.spell().name()
                + " requires Magic " + selected.spell().magicLevel() + ". Owned runes do not confirm the cast.");
        else if (selected == null && context.levelOf("Magic") == null)
            checks.add("Unverified: Magic level is not observed. Shadow rush requires Magic 52.");
    }

    private static void reportMissing(SpellAttempt attempt, List<SupplyCell> cells, Map<Integer,Integer> remaining,
                                     List<String> blockers, List<String> shortages, int switchReserve) {
        List<String> missing = new ArrayList<>();
        for (var cost : attempt.costs().entrySet()) {
            int have = packedAmount(cells, cost.getKey()) + remaining.getOrDefault(cost.getKey(), 0);
            if (have < cost.getValue()) {
                missing.add(RexSpellCosts.name(cost.getKey()));
                nameMissing(cells, remaining, switchReserve, new Item(cost.getKey(), RexSpellCosts.name(cost.getKey()), cost.getValue()),
                    "Mandatory: " + attempt.spell().name() + " · " + RexSpellCosts.name(cost.getKey()) + " not observed");
            }
        }
        blockers.add("Shadow stun: " + (missing.isEmpty() ? "no owned shadow-spell runes" : "missing " + String.join(", ", missing))
            + ". Melee · shadow stun needs one Shadow spell. 75 ranged damage is the hybrid method, not a substitute here.");
        shortages.add("Shadow stun not observed");
    }

    private static Check desertTreasure(AccountContext context) {
        Check named = context.quest("Desert Treasure I");
        if (named != Check.UNKNOWN) return named;
        return context.quest("Desert Treasure");
    }

    private static int castsOf(Map<Integer,Integer> costs, List<SupplyCell> cells, Map<Integer,Integer> remaining) {
        int casts = Integer.MAX_VALUE;
        for (var cost : costs.entrySet()) {
            int have = packedAmount(cells, cost.getKey()) + remaining.getOrDefault(cost.getKey(), 0);
            casts = Math.min(casts, have / cost.getValue());
        }
        return casts == Integer.MAX_VALUE ? 0 : casts;
    }

    private static int packedAmount(List<SupplyCell> cells, int id) {
        int total = 0;
        for (var cell : cells) if (LoadoutInventory.packed(cell) && cell.shown().id() == id)
            total += Math.max(1, cell.shown().amount());
        return total;
    }

    private static int stackSlot(List<SupplyCell> cells, int id) {
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            if (LoadoutInventory.packed(cell) && cell.shown().id() == id) return i;
        }
        return -1;
    }

    private static void nameMissing(List<SupplyCell> cells, Map<Integer,Integer> remaining, int switchReserve, Item planned, String note) {
        for (var cell : cells) if (cell.planned() != null && cell.planned().id() == planned.id()
            && cell.status() == SupplyStatus.NOT_OBSERVED && cell.note() != null && cell.note().startsWith("Mandatory:"))
            return;
        int at = claim(cells, remaining, switchReserve);
        if (at >= 0) cells.set(at, new SupplyCell(planned, null, SupplyStatus.NOT_OBSERVED, note));
    }

    private static int claim(List<SupplyCell> cells, Map<Integer,Integer> remaining, int switchReserve) {
        int empties = 0;
        int emptyAt = -1;
        for (int i = 0; i < cells.size(); i++) if (cells.get(i).status() == SupplyStatus.EMPTY) {
            empties++;
            if (emptyAt < 0) emptyAt = i;
        }
        if (empties > switchReserve && emptyAt >= 0) return emptyAt;
        for (int i = cells.size() - 1; i >= 0; i--) {
            var cell = cells.get(i);
            if (!LoadoutInventory.packed(cell) || role(cell) != Role.FOOD) continue;
            if (SupplyCatalog.family(cell.shown().id()).map(SupplyCatalog.Family::potion).orElse(false)) continue;
            remaining.merge(cell.shown().id(), Math.max(1, cell.shown().amount()), Integer::sum);
            cells.set(i, new SupplyCell(null, null, SupplyStatus.EMPTY, ""));
            return i;
        }
        return -1;
    }

    private static Role role(SupplyCell cell) {
        if (cell.shown() == null) return null;
        return SupplyCatalog.family(cell.shown().id()).map(SupplyCatalog.Family::role).orElse(null);
    }

    private static String wornName(Plan plan, int slot) {
        if (plan.gear() == null || plan.gear().size() <= slot) return null;
        var cell = plan.gear().get(slot);
        if (cell.shown() == null || !cell.status().physicallyOwned()) return null;
        return cell.shown().name();
    }

    private static void take(Map<Integer,Integer> stock, int id, int count) {
        stock.computeIfPresent(id, (key, have) -> have > count ? have - count : null);
    }
}
