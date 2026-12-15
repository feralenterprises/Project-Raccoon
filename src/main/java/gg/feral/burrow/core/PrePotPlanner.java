package gg.feral.burrow.core;

import gg.feral.burrow.core.SharedItemOwnership.Resolution;
import gg.feral.burrow.core.SharedItemOwnership.Substitution;
import gg.feral.burrow.core.SharedItemOwnership.Verdict;
import gg.feral.burrow.inventory.SupplyCatalog;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Advisory pre-pot plan for the selected boss and method.
 *
 * <p>Dose lookup goes through {@link SharedItemOwnership}. A drink-before line prefers the lowest
 * owned dose of that same potion. A carry line asks for the 4-dose vial and will name a different
 * dose of the same potion rather than silently swapping it. A different potion is never selected.
 * Nothing here withdraws, equips, or drinks an item.
 */
public final class PrePotPlanner {
    private PrePotPlanner() {}

    public enum Account { UNKNOWN, MAIN, IRONMAN }

    public enum Place { DRINK_BEFORE_LEAVING, CARRY }

    public enum Status { OWNED, MISSING, UNVERIFIED, REDUNDANT }

    /** Combat effect a line is trying to have active before the fight. */
    public enum Effect { MELEE, RANGED, MAGIC, FULL_DRAGONFIRE, ANTIVENOM, PRAYER, STAMINA, NONE }

    /**
     * Boost observation.
     * {@code reliableTimers} is true only when remaining seconds were actually read.
     * {@code boostedSkills} is a skill-level observation with no remaining time, so it does not
     * suppress a drink.
     */
    public static final class ActiveBoosts {
	private final boolean reliableTimers;
	private final Map<Effect, Integer> secondsRemaining;
	private final Set<Effect> boostedSkills;
	public boolean reliableTimers() { return reliableTimers; }
	public Map<Effect, Integer> secondsRemaining() { return secondsRemaining; }
	public Set<Effect> boostedSkills() { return boostedSkills; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof ActiveBoosts)) return false;
		ActiveBoosts o = (ActiveBoosts) other;
		return reliableTimers == o.reliableTimers && java.util.Objects.equals(secondsRemaining, o.secondsRemaining) && java.util.Objects.equals(boostedSkills, o.boostedSkills);
	}
	@Override public int hashCode() { return java.util.Objects.hash(reliableTimers, secondsRemaining, boostedSkills); }
	@Override public String toString() { return "ActiveBoosts[" + "reliableTimers=" + reliableTimers + ", " + "secondsRemaining=" + secondsRemaining + ", " + "boostedSkills=" + boostedSkills + "]"; }

        public ActiveBoosts(boolean reliableTimers, Map<Effect, Integer> secondsRemaining, Set<Effect> boostedSkills) {
            secondsRemaining = secondsRemaining == null ? Map.of() : Map.copyOf(secondsRemaining);
            boostedSkills = boostedSkills == null ? Set.of() : Set.copyOf(boostedSkills);
		this.reliableTimers = reliableTimers;
		this.secondsRemaining = secondsRemaining;
		this.boostedSkills = boostedSkills;
	}
        public static ActiveBoosts unknown() { return new ActiveBoosts(false, Map.of(), Set.of()); }
        public static ActiveBoosts skillOnly(Set<Effect> boosted) {
            return new ActiveBoosts(false, Map.of(), boosted);
        }
        public static ActiveBoosts timed(Map<Effect, Integer> seconds) {
            return new ActiveBoosts(true, seconds, Set.of());
        }
        public boolean suppresses(Effect effect) {
            if (!reliableTimers || effect == null || effect == Effect.NONE) return false;
            Integer seconds = secondsRemaining.get(effect);
            return seconds != null && seconds >= 60;
        }
    }

    public static final class Line {
	private final String label;
	private final Place place;
	private final Status status;
	private final Effect effect;
	private final String familyKey;
	private final int requestedId;
	private final int selectedId;
	private final int selectedDose;
	private final String detail;
	public String label() { return label; }
	public Place place() { return place; }
	public Status status() { return status; }
	public Effect effect() { return effect; }
	public String familyKey() { return familyKey; }
	public int requestedId() { return requestedId; }
	public int selectedId() { return selectedId; }
	public int selectedDose() { return selectedDose; }
	public String detail() { return detail; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Line)) return false;
		Line o = (Line) other;
		return java.util.Objects.equals(label, o.label) && java.util.Objects.equals(place, o.place) && java.util.Objects.equals(status, o.status) && java.util.Objects.equals(effect, o.effect) && java.util.Objects.equals(familyKey, o.familyKey) && requestedId == o.requestedId && selectedId == o.selectedId && selectedDose == o.selectedDose && java.util.Objects.equals(detail, o.detail);
	}
	@Override public int hashCode() { return java.util.Objects.hash(label, place, status, effect, familyKey, requestedId, selectedId, selectedDose, detail); }
	@Override public String toString() { return "Line[" + "label=" + label + ", " + "place=" + place + ", " + "status=" + status + ", " + "effect=" + effect + ", " + "familyKey=" + familyKey + ", " + "requestedId=" + requestedId + ", " + "selectedId=" + selectedId + ", " + "selectedDose=" + selectedDose + ", " + "detail=" + detail + "]"; }

        public Line(String label, Place place, Status status, Effect effect, String familyKey, int requestedId, int selectedId, int selectedDose, String detail) {
            if (label == null || detail == null) throw new IllegalArgumentException("line");
		this.label = label;
		this.place = place;
		this.status = status;
		this.effect = effect;
		this.familyKey = familyKey;
		this.requestedId = requestedId;
		this.selectedId = selectedId;
		this.selectedDose = selectedDose;
		this.detail = detail;
	}
        public boolean owned() { return status == Status.OWNED; }
        public boolean missing() { return status == Status.MISSING; }
    }

    public static final class Plan {
	private final String boss;
	private final String method;
	private final String style;
	private final boolean researched;
	private final String sourceUrl;
	private final List<Line> lines;
	private final List<String> warnings;
	public String boss() { return boss; }
	public String method() { return method; }
	public String style() { return style; }
	public boolean researched() { return researched; }
	public String sourceUrl() { return sourceUrl; }
	public List<Line> lines() { return lines; }
	public List<String> warnings() { return warnings; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Plan)) return false;
		Plan o = (Plan) other;
		return java.util.Objects.equals(boss, o.boss) && java.util.Objects.equals(method, o.method) && java.util.Objects.equals(style, o.style) && researched == o.researched && java.util.Objects.equals(sourceUrl, o.sourceUrl) && java.util.Objects.equals(lines, o.lines) && java.util.Objects.equals(warnings, o.warnings);
	}
	@Override public int hashCode() { return java.util.Objects.hash(boss, method, style, researched, sourceUrl, lines, warnings); }
	@Override public String toString() { return "Plan[" + "boss=" + boss + ", " + "method=" + method + ", " + "style=" + style + ", " + "researched=" + researched + ", " + "sourceUrl=" + sourceUrl + ", " + "lines=" + lines + ", " + "warnings=" + warnings + "]"; }

        public Plan(String boss, String method, String style, boolean researched, String sourceUrl, List<Line> lines, List<String> warnings) {
            lines = List.copyOf(lines);
            warnings = List.copyOf(warnings);
            if (boss == null || method == null) throw new IllegalArgumentException("plan");
		this.boss = boss;
		this.method = method;
		this.style = style;
		this.researched = researched;
		this.sourceUrl = sourceUrl;
		this.lines = lines;
		this.warnings = warnings;
	}
        public long missingCount() { return lines.stream().filter(Line::missing).count(); }
        public long ownedCount() { return lines.stream().filter(Line::owned).count(); }
    }

    private enum Policy { BEST_OWNED_ELSE_EASIEST, STRICT_BEST }

    private static final class Spec {
	private final String group;
	private final int priority;
	private final Policy policy;
	private final Place place;
	private final Effect effect;
	private final String familyKey;
	private final int exactId;
	private final String label;
	private final String because;
	public Spec(String group, int priority, Policy policy, Place place, Effect effect, String familyKey, int exactId, String label, String because) {
		this.group = group;
		this.priority = priority;
		this.policy = policy;
		this.place = place;
		this.effect = effect;
		this.familyKey = familyKey;
		this.exactId = exactId;
		this.label = label;
		this.because = because;
	}
	public String group() { return group; }
	public int priority() { return priority; }
	public Policy policy() { return policy; }
	public Place place() { return place; }
	public Effect effect() { return effect; }
	public String familyKey() { return familyKey; }
	public int exactId() { return exactId; }
	public String label() { return label; }
	public String because() { return because; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Spec)) return false;
		Spec o = (Spec) other;
		return java.util.Objects.equals(group, o.group) && priority == o.priority && java.util.Objects.equals(policy, o.policy) && java.util.Objects.equals(place, o.place) && java.util.Objects.equals(effect, o.effect) && java.util.Objects.equals(familyKey, o.familyKey) && exactId == o.exactId && java.util.Objects.equals(label, o.label) && java.util.Objects.equals(because, o.because);
	}
	@Override public int hashCode() { return java.util.Objects.hash(group, priority, policy, place, effect, familyKey, exactId, label, because); }
	@Override public String toString() { return "Spec[" + "group=" + group + ", " + "priority=" + priority + ", " + "policy=" + policy + ", " + "place=" + place + ", " + "effect=" + effect + ", " + "familyKey=" + familyKey + ", " + "exactId=" + exactId + ", " + "label=" + label + ", " + "because=" + because + "]"; }
}

    public static Plan plan(String boss, String method, BankEvidence evidence, ActiveBoosts boosts, Account account) {
        if (boss == null || boss.isBlank()) throw new IllegalArgumentException("boss");
        if (method == null) method = "";
        if (boosts == null) boosts = ActiveBoosts.unknown();
        if (account == null) account = Account.UNKNOWN;
        String style = styleOf(boss, method);
        if (MoonSupplies.applies(boss))
            return new Plan(boss, method, style, false, source(boss), List.of(),
                List.of("Check Neypotzli campsite access and local food and potion skills."));
        List<Spec> specs = specsFor(boss, method, style);
        boolean researched = !specs.isEmpty();
        List<String> warnings = new ArrayList<>(warningsFor(boss, method, style, researched));
        if (account == Account.IRONMAN)
            warnings.add("Ironman: recommendations use items this account holds. TPT does not suggest the Grand Exchange.");
        if (!researched) {
            return new Plan(boss, method, style, false, source(boss), List.of(), List.copyOf(warnings));
        }
        List<Spec> chosen = choose(specs, evidence);
        List<Line> lines = new ArrayList<>();
        for (Spec spec : chosen) {
            Line line = resolve(spec, evidence, boosts);
            if (boosts.boostedSkills().contains(spec.effect) && line.status() != Status.REDUNDANT)
                warnings.add(spec.label + " is still listed. That skill is above its base level, and the remaining time was not read.");
            weakerOwned(specs, spec, evidence, warnings);
            lines.add(line);
        }
        return new Plan(boss, method, style, true, source(boss), lines, warnings);
    }

    private static String styleOf(String boss, String method) {
        if (method.isBlank()) return "";
        String style = TieredOutfitterCatalog.style(boss, method);
        if (style != null && !style.equals("Unavailable")) return style;
        var parsed = CombatStyle.parse(method);
        return parsed.map(CombatStyle::label).orElse("");
    }

    private static String source(String boss) {
        return BossRegistry.find(boss).map(BossRegistry.Entry::strategyUrl)
            .orElse("https://oldschool.runescape.wiki/w/" + boss.replace(' ', '_') + "/Strategies");
    }

    private static List<Spec> choose(List<Spec> specs, BankEvidence evidence) {
        Map<String, List<Spec>> groups = new LinkedHashMap<>();
        for (Spec spec : specs) groups.computeIfAbsent(spec.group, key -> new ArrayList<>()).add(spec);
        List<Spec> chosen = new ArrayList<>();
        for (List<Spec> group : groups.values()) {
            group.sort((a, b) -> Integer.compare(a.priority, b.priority));
            Spec pick = group.get(0);
            if (pick.policy == Policy.BEST_OWNED_ELSE_EASIEST) {
                Spec owned = null;
                for (Spec spec : group) if (covers(spec, evidence)) { owned = spec; break; }
                pick = owned != null ? owned : group.get(group.size() - 1);
            }
            chosen.add(pick);
        }
        return chosen;
    }

    private static boolean covers(Spec spec, BankEvidence evidence) {
        Resolution resolution = lookup(spec, evidence);
        return resolution.satisfies();
    }

    private static void weakerOwned(List<Spec> specs, Spec chosen, BankEvidence evidence, List<String> warnings) {
        if (chosen.policy != Policy.STRICT_BEST) return;
        for (Spec spec : specs) {
            if (!spec.group.equals(chosen.group) || spec.priority == chosen.priority) continue;
            if (covers(spec, evidence))
                warnings.add("Owned " + spec.label + " does not replace " + chosen.label + ". " + spec.because);
        }
    }

    private static Line resolve(Spec spec, BankEvidence evidence, ActiveBoosts boosts) {
        if (boosts.suppresses(spec.effect)) {
            return new Line(spec.label, spec.place, Status.REDUNDANT, spec.effect, spec.familyKey, idOf(spec),
                0, -1, "Already active for at least 60 seconds. Not listed as something to drink again.");
        }
        Resolution resolution = lookup(spec, evidence);
        int selected = resolution.selected() == null ? 0 : resolution.selected().itemId();
        int dose = selected == 0 ? -1 : SharedItemOwnership.potionDose(selected).orElse(-1);
        Status status = statusOf(resolution);
        String detail = detail(spec, resolution, dose);
        return new Line(spec.label, spec.place, status, spec.effect, spec.familyKey, resolution.requestedId(),
            selected, dose, detail);
    }

    private static Resolution lookup(Spec spec, BankEvidence evidence) {
        int id = idOf(spec);
        if (spec.familyKey != null) {
            if (spec.place == Place.DRINK_BEFORE_LEAVING)
                return SharedItemOwnership.prepot(evidence, id, 1);
            return SharedItemOwnership.resolve(evidence, id, 1, Substitution.SAME_POTION);
        }
        return SharedItemOwnership.resolve(evidence, id, 1, Substitution.EXACT_ITEM);
    }

    private static int idOf(Spec spec) {
        if (spec.exactId > 0) return spec.exactId;
        List<Integer> ids = SharedItemOwnership.doseIds(spec.familyKey);
        if (ids.isEmpty()) throw new IllegalStateException("no dose family " + spec.familyKey);
        return ids.get(0);
    }

    private static Status statusOf(Resolution resolution) {
        if (resolution.satisfies()) return Status.OWNED;
        if (resolution.verdict() == Verdict.UNVERIFIED) return Status.UNVERIFIED;
        return Status.MISSING;
    }

    private static String detail(Spec spec, Resolution resolution, int dose) {
        String place = spec.place == Place.DRINK_BEFORE_LEAVING ? "Drink before leaving the bank." : "Carry in the inventory.";
        if (spec.place == Place.DRINK_BEFORE_LEAVING && dose > 0 && resolution.selected() != null
            && resolution.selected().itemId() != resolution.requestedId())
            return place + " Uses the " + dose + "-dose vial of the same potion. " + resolution.note();
        if (spec.place == Place.CARRY && dose > 0 && dose < 4 && resolution.satisfies())
            return place + " The 4-dose vial was requested. This " + dose + "-dose vial is the same potion, not a silent replacement. " + resolution.note();
        return place + " " + spec.because + " " + resolution.note();
    }

    private static List<String> warningsFor(String boss, String method, String style, boolean researched) {
        List<String> warnings = new ArrayList<>();
        if (!researched)
            warnings.add("No researched pre-pot for this boss. Nothing was invented.");
        if (method.toLowerCase(Locale.ROOT).contains("engine-only"))
            warnings.add("This method is an owned-gear search, not a Wiki strategy. The pre-pot follows the combat style only.");
        if (BossRegistry.wilderness(boss)) {
            warnings.add("Wilderness: another player can attack you. Bring only what you can lose.");
            warnings.add("Blighted potions are different items. A normal dose is not counted as a blighted dose.");
            warnings.add("Best in Bank stays off unless the Wilderness gate is lifted. This list does not withdraw anything.");
        }
        switch (boss) {
case "Zulrah": {
                if ("Melee".equals(style))
                    warnings.add("This pre-pot routine does not validate a melee Zulrah setup. Use the reviewed Magic/Ranged plan or verify the selected method separately.");
                warnings.add("A ring of recoil or ring of suffering has to be worn. It is equipment, not a potion in this list.");
            } break;
case "Vorkath": {
                if ("Magic".equals(style))
                    warnings.add("Standard Magic is a poor Vorkath method: magic defence is 240. This is not a Wiki magic loadout.");
                // Owner live audit 2026-12-12, checked against the OSRS Wiki Vorkath/Strategies page: the earlier text
                // contradicted the plan's own method check (Protect from Missiles with a shield).
                warnings.add("Vorkath dragonfire: full protection needs a super antifire and a dragonfire protection shield. With a shield and a crossbow, pray Protect from Missiles; for melee or without a shield, pray Protect from Magic. An ordinary antifire with a shield, or with Protect from Magic, still allows hits up to 10. The fireball must still be dodged.");
                warnings.add("Crumble Undead still needs its runes for the zombified spawn. Those runes are not a potion.");
            } break;
case "Yama": {
                if ("Ranged".equals(style))
                    warnings.add("Ranged is a poor Yama method: ranged defence is 220 on the normal form. Melee and Magic are the Wiki methods.");
                warnings.add("The task 'No toppings, no drinks, thanks' forbids potions. Skip this pre-pot when you are attempting it.");
                warnings.add("Void flares are finished with a purging staff special. That staff is not a potion and is not withdrawn by this list.");
            } break;
case "Vet'ion": warnings.add("Salve amulet(e) or (ei) is the undead amulet for the melee method. It does not stack with a Slayer helmet."); break;
case "Venenatis": warnings.add("Kill the spiderlings as they spawn. Anti-venom is the venom item; antipoison is not a substitute."); break;
default: { } break;
}
        return warnings;
    }

    private static List<Spec> specsFor(String boss, String method, String style) {
        return gg.feral.burrow.Java11Compat.on(boss, __sel31 -> { switch (__sel31) {
case "Zulrah": return zulrah(style);
case "Vorkath": return vorkath(style);
case "Yama": return yama(method, style);
case "Vet'ion": return vetion(style);
case "Venenatis": return venenatis(style);
default: return List.of();
} });
    }

    private static List<Spec> zulrah(String style) {
        List<Spec> specs = new ArrayList<>();
        if (!"Melee".equals(style)) {
            if (!"Ranged".equals(style)) specs.add(magicBoost(Place.DRINK_BEFORE_LEAVING));
            if (!"Magic".equals(style)) specs.add(rangedBoost(Place.DRINK_BEFORE_LEAVING));
        }
        specs.add(antivenom());
        specs.add(prayerCarry());
        return finish(specs);
    }

    private static List<Spec> vorkath(String style) {
        List<Spec> specs = new ArrayList<>();
        specs.add(dragonfire());
        if ("Melee".equals(style)) specs.add(meleeBoost(Place.DRINK_BEFORE_LEAVING));
        else if ("Ranged".equals(style)) specs.add(rangedBoost(Place.DRINK_BEFORE_LEAVING));
        else if ("Magic".equals(style)) specs.add(magicBoost(Place.DRINK_BEFORE_LEAVING));
        specs.add(antivenom());
        specs.add(prayerCarry());
        return finish(specs);
    }

    private static List<Spec> yama(String method, String style) {
        List<Spec> specs = new ArrayList<>();
        boolean hybrid = method.toLowerCase(Locale.ROOT).contains("hybrid");
        if ("Melee".equals(style) || hybrid) specs.add(meleeBoost(Place.DRINK_BEFORE_LEAVING));
        if ("Magic".equals(style) || hybrid) specs.add(magicBoost(Place.DRINK_BEFORE_LEAVING));
        if ("Ranged".equals(style) && !hybrid) specs.add(rangedBoost(Place.DRINK_BEFORE_LEAVING));
        specs.add(restoreCarry());
        specs.add(staminaCarry());
        return finish(specs);
    }

    private static List<Spec> vetion(String style) {
        List<Spec> specs = new ArrayList<>();
        if ("Ranged".equals(style)) specs.add(rangedBoost(Place.DRINK_BEFORE_LEAVING));
        else if ("Magic".equals(style)) specs.add(magicBoost(Place.DRINK_BEFORE_LEAVING));
        else specs.add(meleeBoost(Place.DRINK_BEFORE_LEAVING));
        specs.add(restoreCarry());
        specs.add(staminaCarry());
        return finish(specs);
    }

    private static List<Spec> venenatis(String style) {
        List<Spec> specs = new ArrayList<>();
        if ("Ranged".equals(style)) specs.add(rangedBoost(Place.DRINK_BEFORE_LEAVING));
        else if ("Magic".equals(style)) specs.add(magicBoost(Place.DRINK_BEFORE_LEAVING));
        else specs.add(meleeBoost(Place.DRINK_BEFORE_LEAVING));
        specs.add(antivenom());
        specs.add(restoreCarry());
        specs.add(staminaCarry());
        return finish(specs);
    }

    private static Spec meleeBoost(Place place) {
        return new Spec("melee-boost", 1, Policy.BEST_OWNED_ELSE_EASIEST, place, Effect.MELEE,
            "supercombat", 0, "Super combat", "Raises Attack, Strength and Defence. Divine super combat is used instead when that vial is owned.");
    }

    private static Spec rangedBoost(Place place) {
        return new Spec("ranged-boost", 1, Policy.BEST_OWNED_ELSE_EASIEST, place, Effect.RANGED,
            "ranging", 0, "Ranging potion", "Raises Ranged. A divine ranging potion is the same slot when it is the one you own.");
    }

    private static Spec magicBoost(Place place) {
        return new Spec("magic-boost", 1, Policy.BEST_OWNED_ELSE_EASIEST, place, Effect.MAGIC,
            "magic", 0, "Magic potion", "Raises Magic by 4. A saturated heart replaces it when owned.");
    }

    static {
        // The static block keeps the heart and divine specs next to the factories that reference their ids.
        if (SupplyCatalog.family("magic").isEmpty() || SupplyCatalog.family("divineranging").isEmpty()
            || SupplyCatalog.family("divinesupercombat").isEmpty() || SupplyCatalog.family("extsuperantifire").isEmpty()
            || SupplyCatalog.family("antivenom+").isEmpty())
            throw new ExceptionInInitializerError("pre-pot families missing from SupplyCatalog");
    }

    private static final List<Spec> EXTRA = List.of(
        new Spec("melee-boost", 0, Policy.BEST_OWNED_ELSE_EASIEST, Place.DRINK_BEFORE_LEAVING, Effect.MELEE,
            "divinesupercombat", 0, "Divine super combat", "Same melee boost with no decay for 5 minutes. It replaces super combat; it does not stack with it."),
        new Spec("ranged-boost", 0, Policy.BEST_OWNED_ELSE_EASIEST, Place.DRINK_BEFORE_LEAVING, Effect.RANGED,
            "divineranging", 0, "Divine ranging", "Same Ranged boost with no decay for 5 minutes. It replaces a ranging potion."),
        new Spec("magic-boost", 0, Policy.BEST_OWNED_ELSE_EASIEST, Place.DRINK_BEFORE_LEAVING, Effect.MAGIC,
            null, 27641, "Saturated heart", "Magic boost with no decay. It replaces a magic potion. It is not a dose vial."),
        new Spec("dragonfire", 1, Policy.STRICT_BEST, Place.DRINK_BEFORE_LEAVING, Effect.FULL_DRAGONFIRE,
            "superantifire", 0, "Super antifire", "3 minutes of super antifire protection. Vorkath still needs a shield or Protect from Magic; this potion alone is not immunity."),
        new Spec("dragonfire", 2, Policy.STRICT_BEST, Place.DRINK_BEFORE_LEAVING, Effect.FULL_DRAGONFIRE,
            "antifire", 0, "Antifire", "Partial dragonfire protection only. It does not replace super antifire at Vorkath.")
    );

    private static List<Spec> withExtras(List<Spec> base) {
        List<Spec> all = new ArrayList<>(base);
        for (Spec extra : EXTRA) {
            boolean relevant = base.stream().anyMatch(spec -> spec.group.equals(extra.group));
            if (relevant) all.add(copyPlace(extra, placeOf(base, extra.group)));
        }
        return all;
    }

    private static Place placeOf(List<Spec> base, String group) {
        return base.stream().filter(spec -> spec.group.equals(group)).map(spec -> spec.place).findFirst().orElse(Place.DRINK_BEFORE_LEAVING);
    }

    private static Spec copyPlace(Spec spec, Place place) {
        return new Spec(spec.group, spec.priority, spec.policy, place, spec.effect, spec.familyKey, spec.exactId, spec.label, spec.because);
    }

    private static Spec dragonfire() {
        return new Spec("dragonfire", 0, Policy.STRICT_BEST, Place.DRINK_BEFORE_LEAVING, Effect.FULL_DRAGONFIRE,
            "extsuperantifire", 0, "Extended super antifire",
            "6 minutes of super antifire protection. At Vorkath, combine with a shield or Protect from Magic; dodge the fireball.");
    }

    private static Spec antivenom() {
        return new Spec("venom", 0, Policy.STRICT_BEST, Place.CARRY, Effect.ANTIVENOM,
            "antivenom+", 0, "Anti-venom+", "Carry for venom. Antipoison is a different potion and is not selected.");
    }

    private static Spec prayerCarry() {
        return new Spec("prayer", 0, Policy.STRICT_BEST, Place.CARRY, Effect.PRAYER,
            "prayer", 0, "Prayer potion", "Carry for prayer. This is not drunk as a pre-pot.");
    }

    private static Spec restoreCarry() {
        return new Spec("prayer", 0, Policy.STRICT_BEST, Place.CARRY, Effect.PRAYER,
            "restore", 0, "Super restore", "Carry for prayer and lowered stats. A prayer potion is not substituted for it.");
    }

    private static Spec staminaCarry() {
        return new Spec("stamina", 0, Policy.STRICT_BEST, Place.CARRY, Effect.STAMINA,
            "stamina", 0, "Stamina potion", "Carry for the walk and the fight. One dose can be sipped before you leave; the rest stays in the inventory.");
    }

    private static List<Spec> finish(List<Spec> base) { return List.copyOf(withExtras(base)); }
}
