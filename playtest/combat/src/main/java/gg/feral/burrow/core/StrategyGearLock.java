package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Authority;
import gg.feral.burrow.core.TieredOutfitterCatalog.Selection;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Profile;
import gg.feral.burrow.gearlab.calc.SlotLock;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Required equipment for a chosen strategy. Feral Gear Lab still chooses every flexible slot.
 * A lock is applied only when every required item is actually held. An incomplete requirement
 * fails the method; a higher-DPS substitute is not a replacement.
 */
public final class StrategyGearLock {
    private StrategyGearLock() {}

    /** What kind of requirement a rule is expressing. One rule may combine several. */
    public enum Kind { SET, WEAPON, SHIELD, AMMO, UTILITY, COMBINATION }

    /**
     * One required slot. {@code itemId <= 0} means the slot must stay empty
     * (a two-handed weapon cannot keep a shield).
     */
    /**
     * {@code alsoAccepted} are stronger or equivalent item ids, best first.
     * The base {@code itemId} is the minimum that still satisfies the rule.
     */
    public static final class Requirement {
	private final Kind kind;
	private final int slot;
	private final int itemId;
	private final String name;
	private final List<Integer> alsoAccepted;
	public Kind kind() { return kind; }
	public int slot() { return slot; }
	public int itemId() { return itemId; }
	public String name() { return name; }
	public List<Integer> alsoAccepted() { return alsoAccepted; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Requirement)) return false;
		Requirement o = (Requirement) other;
		return java.util.Objects.equals(kind, o.kind) && slot == o.slot && itemId == o.itemId && java.util.Objects.equals(name, o.name) && java.util.Objects.equals(alsoAccepted, o.alsoAccepted);
	}
	@Override public int hashCode() { return java.util.Objects.hash(kind, slot, itemId, name, alsoAccepted); }
	@Override public String toString() { return "Requirement[" + "kind=" + kind + ", " + "slot=" + slot + ", " + "itemId=" + itemId + ", " + "name=" + name + ", " + "alsoAccepted=" + alsoAccepted + "]"; }

        public Requirement(Kind kind, int slot, int itemId, String name) {
            this(kind, slot, itemId, name, List.of());
        }
        public Requirement(Kind kind, int slot, int itemId, String name, List<Integer> alsoAccepted) {
            alsoAccepted = alsoAccepted == null ? List.of() : List.copyOf(alsoAccepted);
            if (slot < 0 || slot > 10) throw new IllegalArgumentException("slot");
            if (name == null || name.isBlank()) throw new IllegalArgumentException("name");
		this.kind = kind;
		this.slot = slot;
		this.itemId = itemId;
		this.name = name;
		this.alsoAccepted = alsoAccepted;
	}
        public boolean mustBeEmpty() { return itemId <= 0; }
        public boolean accepts(int id) { return id == itemId || alsoAccepted.contains(id); }
        /** Best accepted id first, then the minimum id. */
        public List<Integer> preferredIds() {
            List<Integer> ids = new ArrayList<>(alsoAccepted);
            if (itemId > 0) ids.add(itemId);
            return List.copyOf(ids);
        }
        public Item asItem() { return mustBeEmpty() ? null : new Item(itemId, name, 1); }
    }

    public static final class Rule {
	private final String boss;
	private final String method;
	private final List<Requirement> required;
	private final String warning;
	public String boss() { return boss; }
	public String method() { return method; }
	public List<Requirement> required() { return required; }
	public String warning() { return warning; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Rule)) return false;
		Rule o = (Rule) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(method, o.method) && java.util.Objects.equals(required, o.required) && java.util.Objects.equals(warning, o.warning);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, method, required, warning); }
	@Override public String toString() { return "Rule[" + "boss=" + boss + ", " + "method=" + method + ", " + "required=" + required + ", " + "warning=" + warning + "]"; }

        public Rule(String boss, String method, List<Requirement> required, String warning) {
            required = List.copyOf(required);
            if (boss == null || method == null || required.isEmpty()) throw new IllegalArgumentException("rule");
		this.boss = boss;
		this.method = method;
		this.required = required;
		this.warning = warning;
	}
    }

    public static final class Assessment {
	private final Rule rule;
	private final List<Requirement> missing;
	private final Map<Slot, SlotLock> locks;
	public Rule rule() { return rule; }
	public List<Requirement> missing() { return missing; }
	public Map<Slot, SlotLock> locks() { return locks; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Assessment)) return false;
		Assessment o = (Assessment) other;
		return java.util.Objects.equals(rule, o.rule) && java.util.Objects.equals(missing, o.missing) && java.util.Objects.equals(locks, o.locks);
	}
	@Override public int hashCode() { return java.util.Objects.hash(rule, missing, locks); }
	@Override public String toString() { return "Assessment[" + "rule=" + rule + ", " + "missing=" + missing + ", " + "locks=" + locks + "]"; }

        public Assessment(Rule rule, List<Requirement> missing, Map<Slot, SlotLock> locks) {
            missing = List.copyOf(missing);
            locks = Map.copyOf(locks);
		this.rule = rule;
		this.missing = missing;
		this.locks = locks;
	}
        public boolean complete() { return missing.isEmpty(); }
        public String missingText() {
            return missing.stream().map(Requirement::name).reduce((a, b) -> a + ", " + b).orElse("");
        }
    }

    /** Repaired Dharok pieces. Degraded copies still need a RuneLite name to be recognised. */
    public static final int DHAROK_HELM = 4716;
    public static final int DHAROK_AXE = 4718;
    public static final int DHAROK_BODY = 4720;
    public static final int DHAROK_LEGS = 4722;
    /** Ring of suffering (ri), suffering (i), then the minimum ring of recoil. */
    public static final int RING_OF_RECOIL = 2550;
    public static final int RING_OF_SUFFERING_I = 19710;
    public static final int RING_OF_SUFFERING_RI = 20657;
    /** Salve amulet(ei) is the stronger accepted neck; salve amulet(e) is the minimum. */
    public static final int SALVE_E = 10588;
    public static final int SALVE_EI = 12018;

    private static final List<Rule> RULES = List.of(
        dharok(),
        zulrahRecoil("Magic-only Zulrah loadout"),
        zulrahRecoil("Hybrid · magic + ranged"),
        zulrahRecoil("Ranged-only"),
        vetionSalve());

    private static Rule dharok() {
        return new Rule("Giant Mole", "Melee · Dharok risk", List.of(
            new Requirement(Kind.SET, SlotCriticality.HEAD, DHAROK_HELM, "Dharok's helm"),
            new Requirement(Kind.WEAPON, SlotCriticality.WEAPON, DHAROK_AXE, "Dharok's greataxe"),
            new Requirement(Kind.SET, 5, DHAROK_BODY, "Dharok's platebody"),
            new Requirement(Kind.SET, 7, DHAROK_LEGS, "Dharok's platelegs"),
            new Requirement(Kind.COMBINATION, SlotCriticality.SHIELD, 0, "Shield must stay empty because Dharok's greataxe is two-handed")),
            "Dharok's method uses low Hitpoints for its effect. TPT does not change your Hitpoints.");
    }

    public static Optional<Rule> match(String boss, String method) {
        if (boss == null || method == null) return Optional.empty();
        return RULES.stream().filter(rule -> rule.boss().equals(boss) && rule.method().equals(method)).findFirst();
    }

    public static List<Rule> rules() { return RULES; }

    /** Rules that also publish a reference profile. Locks on an existing profile do not. */
    public static int profileCount() {
        int count = 0;
        for (Rule rule : RULES) if (find(rule.boss(), rule.method(), Tier.RECOMMENDED) != null) count++;
        return count;
    }

    /**
     * Reference profile for the Dharok method only. Other locks constrain an existing
     * Wiki or catalog profile; they must not replace that profile with a stub.
     */
    public static Selection find(String boss, String method, Tier tier) {
        if (tier != Tier.RECOMMENDED) return null;
        if (!"Giant Mole".equals(boss) || !"Melee · Dharok risk".equals(method)) return null;
        var rule = match(boss, method).orElse(null);
        if (rule == null) return null;
        List<Item> gear = new ArrayList<>();
        for (int slot = 0; slot < 11; slot++) {
            int index = slot;
            gear.add(rule.required().stream().filter(req -> req.slot() == index).findFirst().map(Requirement::asItem).orElse(null));
        }
        List<Item> inventory = new ArrayList<>();
        inventory.add(new Item(952, "Spade", 1));
        for (int i = 1; i < 28; i++) inventory.add(null);
        var profile = new Profile(boss, method, "Melee",
            "https://oldschool.runescape.wiki/w/Giant_Mole/Strategies",
            gear, inventory, List.of(
                rule.warning(),
                "The four Dharok pieces are required together. Flexible slots are optimized from owned gear.",
                "A spade is the usual cave tool. This profile does not claim the set is owned."));
        return new Selection(profile, Authority.TPT_CURATED_WIKI_STRATEGY,
            "https://oldschool.runescape.wiki/w/Giant_Mole/Strategies");
    }

    public static Assessment assess(Rule rule, Map<Integer, Integer> owned) {
        return assess(rule, owned, Map.of());
    }

    /** {@code names} lets a degraded Barrows piece satisfy the repaired id. Exact ids do not need names. */
    public static Assessment assess(Rule rule, Map<Integer, Integer> owned, Map<Integer, String> names) {
        Map<Integer, Integer> stock = owned == null ? Map.of() : owned;
        Map<Integer, String> reported = names == null ? Map.of() : names;
        List<Requirement> missing = new ArrayList<>();
        Map<Slot, SlotLock> locks = new EnumMap<>(Slot.class);
        for (Requirement req : rule.required()) {
            if (req.mustBeEmpty()) {
                locks.put(Slot.values()[req.slot()], SlotLock.empty());
                continue;
            }
            int ownedId = ownedId(req, stock, reported);
            if (ownedId > 0) locks.put(Slot.values()[req.slot()], SlotLock.item(ownedId));
            else missing.add(req);
        }
        if (!missing.isEmpty()) locks = Map.of();
        return new Assessment(rule, missing, locks);
    }

    private static int ownedId(Requirement req, Map<Integer, Integer> owned, Map<Integer, String> names) {
        for (int id : req.preferredIds()) if (owned.getOrDefault(id, 0) > 0) return id;
        if (names.isEmpty() || req.asItem() == null) return -1;
        return NamedVariantRules.usable(req.asItem(), owned, names).isPresent() ? req.itemId() : -1;
    }

    private static Rule zulrahRecoil(String method) {
        return new Rule("Zulrah", method, List.of(
            new Requirement(Kind.UTILITY, Slot.RING.ordinal(), RING_OF_RECOIL,
                "Ring of recoil or ring of suffering",
                List.of(RING_OF_SUFFERING_RI, RING_OF_SUFFERING_I))),
            "Snakelings require a ring of recoil or a ring of suffering. A different ring is not a substitute.");
    }

    private static Rule vetionSalve() {
        return new Rule("Vet'ion", "Wiki · Melee", List.of(
            new Requirement(Kind.UTILITY, Slot.NECK.ordinal(), SALVE_E,
                "Salve amulet(e) or salve amulet(ei)",
                List.of(SALVE_EI))),
            "Salve amulet(e) or (ei) is the undead damage amulet for this method. It does not stack with a Slayer helmet.");
    }
}
