package gg.feral.burrow.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * WILD-001 (owner decision 2026-11-30): the account's Never Risk items, an absolute, account-wide exclusion from every
 * Wilderness activity, objective, equipment slot, inventory slot and switch, whatever the GP budget or any expected
 * protection (Protect Item, kept-on-death slots). Outside the Wilderness it changes nothing. A new account's list is
 * empty (there is no earlier list to migrate).
 * <p>
 * Identity: an item is covered when its exact ID was chosen, or when it is a variant of a chosen item under RuneLite's
 * item variation mapping (charged/uncharged, ornament and similar forms), so a variant can never bypass the exclusion.
 * This is the conservative reading of an open owner question (exact ID only vs variants).
 */
public final class NeverRisk {
    public static final NeverRisk NONE = new NeverRisk(Set.of());

    private final Set<Integer> chosen;
    private final Set<Integer> bases;

    private NeverRisk(Set<Integer> chosen) {
        this.chosen = Collections.unmodifiableSet(new TreeSet<>(chosen));
        Set<Integer> b = new TreeSet<>();
        for (int id : chosen) b.add(base(id));
        this.bases = Collections.unmodifiableSet(b);
    }

    public static NeverRisk of(Collection<Integer> items) {
        Set<Integer> ids = new TreeSet<>();
        if (items != null) for (Integer id : items) if (id != null && id > 0) ids.add(id);
        return ids.isEmpty() ? NONE : new NeverRisk(ids);
    }

    /** The exact item IDs the player chose. */
    public Set<Integer> chosen() { return chosen; }
    public boolean isEmpty() { return chosen.isEmpty(); }

    /** True when {@code id} is a chosen item or a variant of one. */
    public boolean covers(int id) { return id > 0 && !chosen.isEmpty() && (chosen.contains(id) || bases.contains(base(id))); }

    /** The planning evidence for a Wilderness plan: no covered item in the bank, inventory or worn items. */
    public BankEvidence exclude(BankEvidence evidence) {
        return evidence == null || chosen.isEmpty() ? evidence : evidence.excluding(this::covers);
    }

    /** The covered items among {@code ids}, in the given order (each once). */
    public List<Integer> conflicts(Collection<Integer> ids) {
        List<Integer> out = new ArrayList<>();
        if (ids != null) for (Integer id : ids) if (id != null && covers(id) && !out.contains(id)) out.add(id);
        return out;
    }

    /** RuneLite's variation base for {@code id}, or {@code id} itself when the mapping is unavailable. */
    static int base(int id) {
        try { return net.runelite.client.game.ItemVariationMapping.map(id); }
        catch (Throwable unavailable) { return id; }
    }
}
