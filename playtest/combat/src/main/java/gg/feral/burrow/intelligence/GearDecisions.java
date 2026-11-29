package gg.feral.burrow.intelligence;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** W02: deterministic, PURE reasoning. Neither observations nor recommendations are read from live RuneLite. */
public final class GearDecisions {
    private GearDecisions() {}
    public enum Signal { YES, NO, UNKNOWN }
    public enum Verdict { USABLE, NOT_OWNED, BLOCKED, UNKNOWN, RESEARCH_ONLY, NOT_APPLICABLE }
    public enum EffectMode { PER_PIECE, FULL_SET }

    /** Quantities/states must be supplied by a future fresh, authenticated bank+equipment observer. */
    public static final class Observation {
	private final Integer quantity;
	private final Map<String,Signal> states;
	private final Map<String,Integer> skills;
	public Integer quantity() { return quantity; }
	public Map<String,Signal> states() { return states; }
	public Map<String,Integer> skills() { return skills; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Observation)) return false;
		Observation o = (Observation) other;
		return java.util.Objects.equals(quantity, o.quantity) && java.util.Objects.equals(states, o.states) && java.util.Objects.equals(skills, o.skills);
	}
	@Override public int hashCode() { return java.util.Objects.hash(quantity, states, skills); }
	@Override public String toString() { return "Observation[" + "quantity=" + quantity + ", " + "states=" + states + ", " + "skills=" + skills + "]"; }

        public Observation(Integer quantity, Map<String,Signal> states, Map<String,Integer> skills) {
            if (quantity != null && quantity < 0) throw new IllegalArgumentException("Negative quantity");
            states = Map.copyOf(Objects.requireNonNull(states));
            skills = Map.copyOf(Objects.requireNonNull(skills));
            for (var e: skills.entrySet())
                if (e.getValue() < 1 || e.getValue() > 99) throw new IllegalArgumentException("Invalid observed level");
		this.quantity = quantity;
		this.states = states;
		this.skills = skills;
	}
    }

    /** VERIFIED_SOURCE is necessary but not sufficient; exact owned state and skill evidence also matter. */
    public static Verdict usability(GearKnowledge.Item item, Observation observation) {
        if (item==null || observation==null) return Verdict.UNKNOWN;
        if (!item.approved()) return Verdict.RESEARCH_ONLY;
        if (observation.quantity()==null) return Verdict.UNKNOWN;
        if (observation.quantity()==0) return Verdict.NOT_OWNED;
        if (item.slot()==GearKnowledge.Slot.NONE) return Verdict.BLOCKED;
        if (item.slot()==GearKnowledge.Slot.UNKNOWN) return Verdict.UNKNOWN;
        for (var skill: item.minimumSkills().entrySet()) {
            Integer observed=observation.skills().get(skill.getKey());
            if (observed==null) return Verdict.UNKNOWN;
            if (observed<skill.getValue()) return Verdict.BLOCKED;
        }
        for (String flag: item.requiredStateFlags()) {
            Signal signal=observation.states().getOrDefault(flag,Signal.UNKNOWN);
            if (signal==Signal.NO) return Verdict.BLOCKED;
            if (signal==Signal.UNKNOWN) return Verdict.UNKNOWN;
        }
        return Verdict.USABLE;
    }

    /** An unknown ammo edge remains UNKNOWN, not automatically compatible or incompatible. */
    public static Verdict ammunition(GearKnowledge.Pack pack,int weaponId,int ammoId) {
        Objects.requireNonNull(pack);
        GearKnowledge.Item weapon=pack.find(weaponId),ammo=pack.find(ammoId);
        if (weapon==null || ammo==null) return Verdict.UNKNOWN;
        if (!weapon.approved() || !ammo.approved()) return Verdict.RESEARCH_ONLY;
        if (weapon.slot()!=GearKnowledge.Slot.WEAPON || ammo.slot()!=GearKnowledge.Slot.AMMO) return Verdict.BLOCKED;
        GearKnowledge.Relation bad=pack.relation(weaponId,ammoId,GearKnowledge.RelationKind.AMMO_INCOMPATIBLE);
        GearKnowledge.Relation good=pack.relation(weaponId,ammoId,GearKnowledge.RelationKind.AMMO_COMPATIBLE);
        if (bad!=null && bad.approved() && good!=null && good.approved()) return Verdict.UNKNOWN; // conflict cannot be resolved by preference
        if (bad!=null && bad.approved()) return Verdict.BLOCKED;
        if (good!=null && good.approved()) return Verdict.USABLE;
        return Verdict.UNKNOWN;
    }

    /** Exact, directed substitution only; god-specific protection must not be silently lost. */
    public static Verdict substitute(GearKnowledge.Pack pack,int originalId,int candidateId,
                                     String requiredGod) {
        Objects.requireNonNull(pack);
        GearKnowledge.Item from=pack.find(originalId),to=pack.find(candidateId);
        if (from==null || to==null) return Verdict.UNKNOWN;
        if (!from.approved() || !to.approved()) return Verdict.RESEARCH_ONLY;
        if (from.slot()==GearKnowledge.Slot.UNKNOWN || to.slot()==GearKnowledge.Slot.UNKNOWN) return Verdict.UNKNOWN;
        if (from.slot()!=to.slot()) return Verdict.BLOCKED;
        if (requiredGod!=null && !requiredGod.isBlank()) {
            if (to.godAlignment().isBlank() || to.godAlignment().equals("UNKNOWN")) return Verdict.UNKNOWN;
            if (!requiredGod.equalsIgnoreCase(to.godAlignment())) return Verdict.BLOCKED;
        }
        for (GearKnowledge.Relation rel:pack.relations()) {
            if (rel.fromId()!=originalId || rel.toId()!=candidateId) continue;
            if (rel.kind()!=GearKnowledge.RelationKind.COSMETIC_PEER &&
                rel.kind()!=GearKnowledge.RelationKind.CONTEXTUAL_ALTERNATIVE &&
                rel.kind()!=GearKnowledge.RelationKind.DIRECTED_UPGRADE) continue;
            if (rel.approved()) {
                // A context-dependent edge is not a global equivalence; Wave 3 supplies context gates.
                if (!rel.requiredContext().isBlank()) return Verdict.UNKNOWN;
                return Verdict.USABLE;
            }
        }
        return Verdict.UNKNOWN;
    }

    /** Weapon/offhand conflict ONLY when two-handed status is proven, never guessed. */
    public static Verdict hands(GearKnowledge.Item weapon,GearKnowledge.Item shield) {
        if (weapon==null || shield==null) return Verdict.UNKNOWN;
        if (!weapon.approved() || !shield.approved()) return Verdict.RESEARCH_ONLY;
        if (weapon.slot()!=GearKnowledge.Slot.WEAPON || shield.slot()!=GearKnowledge.Slot.SHIELD) return Verdict.BLOCKED;
        return gg.feral.burrow.Java11Compat.on(weapon.hands(), __sel8 -> { switch (__sel8) {
case TWO: return Verdict.BLOCKED;
case ONE: return Verdict.USABLE;
default: return Verdict.UNKNOWN;
} });
    }

    /** A true set effect checks each exact slot/member. Per-piece effects count individual usable pieces. */
    public static final class SetRule {
	private final String id;
	private final Set<Integer> memberIds;
	private final EffectMode mode;
	private final int requiredPieces;
	private final IntelligenceCatalog.Review review;
	private final IntelligenceCatalog.Source source;
	public String id() { return id; }
	public Set<Integer> memberIds() { return memberIds; }
	public EffectMode mode() { return mode; }
	public int requiredPieces() { return requiredPieces; }
	public IntelligenceCatalog.Review review() { return review; }
	public IntelligenceCatalog.Source source() { return source; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof SetRule)) return false;
		SetRule o = (SetRule) other;
		return java.util.Objects.equals(id, o.id) && java.util.Objects.equals(memberIds, o.memberIds) && java.util.Objects.equals(mode, o.mode) && requiredPieces == o.requiredPieces && java.util.Objects.equals(review, o.review) && java.util.Objects.equals(source, o.source);
	}
	@Override public int hashCode() { return java.util.Objects.hash(id, memberIds, mode, requiredPieces, review, source); }
	@Override public String toString() { return "SetRule[" + "id=" + id + ", " + "memberIds=" + memberIds + ", " + "mode=" + mode + ", " + "requiredPieces=" + requiredPieces + ", " + "review=" + review + ", " + "source=" + source + "]"; }

        public SetRule(String id, Set<Integer> memberIds, EffectMode mode, int requiredPieces, IntelligenceCatalog.Review review, IntelligenceCatalog.Source source) {
            if (id==null || id.isBlank() || memberIds==null || memberIds.isEmpty())
                throw new IllegalArgumentException("Invalid set rule");
            memberIds=Set.copyOf(memberIds);
            Objects.requireNonNull(mode);
            Objects.requireNonNull(review);
            if (requiredPieces<1 || requiredPieces>memberIds.size())
                throw new IllegalArgumentException("Invalid required piece count");
            if (mode==EffectMode.FULL_SET && requiredPieces!=memberIds.size())
                throw new IllegalArgumentException("FULL_SET must enumerate complete required set");
            if (review==IntelligenceCatalog.Review.VERIFIED_SOURCE &&
                (source==null || !GearKnowledge.immutableSource(source))) throw new IllegalArgumentException("Unpinned set rule");
		this.id = id;
		this.memberIds = memberIds;
		this.mode = mode;
		this.requiredPieces = requiredPieces;
		this.review = review;
		this.source = source;
	}
        public boolean approved() {return review==IntelligenceCatalog.Review.VERIFIED_SOURCE && source!=null && GearKnowledge.immutableSource(source);}
    }
    public static final class SetResult {
	private final Verdict verdict;
	private final int usablePieceCount;
	public SetResult(Verdict verdict, int usablePieceCount) {
		this.verdict = verdict;
		this.usablePieceCount = usablePieceCount;
	}
	public Verdict verdict() { return verdict; }
	public int usablePieceCount() { return usablePieceCount; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof SetResult)) return false;
		SetResult o = (SetResult) other;
		return java.util.Objects.equals(verdict, o.verdict) && usablePieceCount == o.usablePieceCount;
	}
	@Override public int hashCode() { return java.util.Objects.hash(verdict, usablePieceCount); }
	@Override public String toString() { return "SetResult[" + "verdict=" + verdict + ", " + "usablePieceCount=" + usablePieceCount + "]"; }
}
    public static SetResult setEffect(SetRule rule,Map<Integer,Signal> equippedUsable) {
        Objects.requireNonNull(rule);
        Objects.requireNonNull(equippedUsable);
        if (!rule.approved()) return new SetResult(Verdict.RESEARCH_ONLY,0);
        int count=0;
        boolean unknown=false, definiteMissing=false;
        for (int id:rule.memberIds()) {
            Signal v=equippedUsable.getOrDefault(id,Signal.UNKNOWN);
            if (v==Signal.YES) count++;
            else if (v==Signal.UNKNOWN) unknown=true;
            else definiteMissing=true;
        }
        if (rule.mode()==EffectMode.PER_PIECE) {
            if (count>=rule.requiredPieces()) return new SetResult(Verdict.USABLE,count);
            return new SetResult(unknown?Verdict.UNKNOWN:Verdict.NOT_APPLICABLE,count);
        }
        if (count==rule.requiredPieces()) return new SetResult(Verdict.USABLE,count);
        if (definiteMissing) return new SetResult(Verdict.NOT_APPLICABLE,count);
        return new SetResult(unknown?Verdict.UNKNOWN:Verdict.NOT_APPLICABLE,count);
    }
}
