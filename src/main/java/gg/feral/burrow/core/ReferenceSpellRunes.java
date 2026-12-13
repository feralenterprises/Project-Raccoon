package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Profile;
import gg.feral.burrow.gearlab.data.CombatClass;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Narrow, spell-aware cleanup of reference combat-spell runes. A reference inventory rune is omitted only when every
 * one of these holds; anything else is kept exactly as the reference lists it:
 * <ol>
 * <li>the method is a single-style Magic reference (never a hybrid roster, whose other phases may cast);</li>
 * <li>the profile's recorded metadata documents exactly one spell, no rune-pouch contents, and that spell is a combat
 *     spell with a known per-cast cost;</li>
 * <li>the rune is part of that spell's cost, so the documented spell is its only recorded use;</li>
 * <li>Feral Gear Lab selected a Magic setup that does not consume the rune: a weapon with a built-in spell, or an
 *     autocast spell whose cost with the selected weapon and off-hand excludes it.</li>
 * </ol>
 * Profiles without metadata, with several spells, with support spells, or with pouch contents are ambiguous and are
 * never touched. There is no blanket powered-staff rule.
 */
final class ReferenceSpellRunes {
    private ReferenceSpellRunes() {}
    private static final Pattern NAME = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"");

    /** The single documented combat spell of a profile, or null when the record is absent or ambiguous. */
    static String documentedCombatSpell(String boss, String method, Tier tier) {
        var meta = Final06ProfileMetadata.find(boss, method, tier);
        if (meta == null || meta.spells().size() != 1 || !meta.runePouchContents().isEmpty()) return null;
        Matcher m = NAME.matcher(meta.spells().get(0));
        if (!m.find()) return null;
        String spell = m.group(1);
        return m.find() || RexSpellCosts.baseCost(spell) == null ? null : spell;
    }

    /**
     * Reason to omit {@code planned} from the trip, or null to keep it.
     * @param selectedSpellCost per-cast cost of the selected autocast spell with the selected weapon and off-hand; null when
     *                          the selected weapon casts a built-in spell
     */
    static String omit(String boss, String method, Tier tier, Profile profile, FeralGearLabBestBank.Selection sel,
                       Map<Integer,Integer> selectedSpellCost, Item planned) {
        if (planned == null || planned.name() == null || !planned.name().toLowerCase(Locale.ROOT).endsWith(" rune")) return null;
        if (sel == null || !sel.ok() || sel.combatClass() != CombatClass.MAGIC || sel.at(4) == null) return null;
        if (profile == null || !"Magic".equalsIgnoreCase(String.valueOf(profile.style())) || HybridRosters.find(boss, method) != null) return null;
        String spell = documentedCombatSpell(boss, method, tier);
        if (spell == null || !RexSpellCosts.baseCost(spell).containsKey(planned.id())) return null;
        if (sel.spellName() == null) {
            if (!gg.feral.burrow.gearlab.TptOptimizerBridge.poweredStaff(sel.at(4).catalogueId())) return null; // unknown caster: keep
            return "Reference " + spell + " runes omitted: " + sel.at(4).name() + " uses its own charges";
        }
        if (selectedSpellCost == null || selectedSpellCost.containsKey(planned.id())) return null;
        return "Reference " + spell + " runes omitted: " + sel.spellName() + " with " + sel.at(4).name() + " does not use " + planned.name();
    }

    /** One compact note for the plan when any reference rune was omitted. */
    static String note(List<String> reasons) {
        return reasons.isEmpty() ? null : "Runes: " + Character.toLowerCase(reasons.get(0).charAt(0)) + reasons.get(0).substring(1);
    }
}
