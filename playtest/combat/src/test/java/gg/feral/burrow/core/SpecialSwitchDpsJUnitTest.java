package gg.feral.burrow.core;

import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.*;
import java.util.regex.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static gg.feral.burrow.core.IntelligenceRepairP0JUnitTest.*;

/**
 * OUTFITTER-SWEEP-02 L7 (Lizardman live 2026-11-17): "7.42 DPS" included Magic shortbow (i) specials during the kill,
 * a weapon the plan never packs. The shown DPS is now the worn setup's own attacks; the spec figure is conditional.
 */
final class SpecialSwitchDpsJUnitTest {
    @Test void unpackedSpecSwitchIsNotInTheShownDps() {
        String boss = Build20EncounterLoadouts.LIZARD, method = Build20EncounterLoadouts.LIZARD_RANGED;
        Map<Integer, Integer> bank = new HashMap<>();
        for (String g : List.of("shayzien helm (5)", "shayzien body (5)", "shayzien greaves (5)", "shayzien gloves (5)", "shayzien boots (5)",
            "ava's accumulator", "amulet of glory", "magic shortbow (i)")) bank.put(id(g), 1);
        bank.put(id("rune knife"), 1000);
        bank.put(id("amethyst arrow"), 1000);
        var profile = TieredOutfitterCatalog.find(boss, method, Tier.ENTRY).profile();
        var sel = FeralGearLabBestBank.select(boss, method, Tier.ENTRY, profile, ev(bank), ironLevels(), NAMES,
            OwnedGearStats.Focus.DPS, SlayerTask.NONE, AttackType.ANY_MELEE,
            CombatAssumptions.DEFAULT.withSettings(false, false, true));
        assertTrue(sel.ok(), String.valueOf(sel.summary()));
        String note = sel.notes().stream().filter(n -> n.startsWith("Special attack (conditional)")).findFirst()
            .orElseThrow(() -> new AssertionError("expected a switch spec in this bank: " + sel.notes()));
        Matcher m = Pattern.compile("about ([0-9.]+) DPS; the shown ([0-9.]+) DPS").matcher(note);
        assertTrue(m.find(), note);
        double withSpec = Double.parseDouble(m.group(1)), shown = Double.parseDouble(m.group(2));
        assertTrue(shown < withSpec, note);
        assertEquals(shown, sel.damagePerSecond(), 0.006, "headline DPS is the worn setup's own: " + note);
        assertTrue(sel.notes().stream().anyMatch(n -> n.startsWith(String.format(Locale.ROOT, "Result: %.3f", sel.damagePerSecond()))), String.valueOf(sel.notes()));
    }
}
