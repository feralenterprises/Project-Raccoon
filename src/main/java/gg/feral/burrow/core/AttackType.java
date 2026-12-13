package gg.feral.burrow.core;

import java.util.Locale;
import java.util.Optional;

/**
 * TPT-PARITY-W02: the five attack types Best Gear Setup lets the player pick separately, plus the previous
 * "any melee" search (stab, slash and crush together) kept as the Melee default so existing selections behave as
 * before. Navigation state only; the Feral Gear Lab bridge maps it to the optimizer's own attack-type filter.
 */
public enum AttackType {
    ANY_MELEE("Melee (any)",CombatStyle.MELEE),
    STAB("Stab",CombatStyle.MELEE),
    SLASH("Slash",CombatStyle.MELEE),
    CRUSH("Crush",CombatStyle.MELEE),
    RANGED("Ranged",CombatStyle.RANGED),
    MAGIC("Magic",CombatStyle.MAGIC);

    public final String label;
    public final CombatStyle style;
    AttackType(String label,CombatStyle style) { this.label=label; this.style=style; }

    /** The reference plugin's five buttons, in its order (Ranged, Slash, Crush, Magic, Stab). */
    public static final java.util.List<AttackType> REFERENCE_ORDER=java.util.List.of(RANGED,SLASH,CRUSH,MAGIC,STAB);

    public boolean meleeSubtype() { return this==STAB || this==SLASH || this==CRUSH; }

    /** Default attack type for a combat style: Melee keeps the combined search. */
    public static AttackType defaultFor(CombatStyle style) {
        return gg.feral.burrow.Java11Compat.on(style, __sel42 -> { switch (__sel42) {
case MELEE: return ANY_MELEE;
case RANGED: return RANGED;
case MAGIC: return MAGIC;
default: throw new IncompatibleClassChangeError();
} });
    }
    /** The attack type that applies to a plan of this style: a melee subtype only applies to Melee plans. */
    public static AttackType effective(AttackType selected,CombatStyle style) {
        if(style==null) return selected==null?ANY_MELEE:selected;
        if(selected==null || selected.style!=style) return defaultFor(style);
        return selected;
    }
    /** Melee button cycle: Any → Stab → Slash → Crush → Any. Non-melee types return themselves. */
    public AttackType nextMelee() {
        return gg.feral.burrow.Java11Compat.on(this, __sel43 -> { switch (__sel43) {
case ANY_MELEE: return STAB;
case STAB: return SLASH;
case SLASH: return CRUSH;
case CRUSH: return ANY_MELEE;
default: return this;
} });
    }
    public static Optional<AttackType> parse(String s) {
        if(s==null) return Optional.empty();
        String k=s.trim().toUpperCase(Locale.ROOT).replace(' ','_');
        for(AttackType t:values()) if(t.name().equals(k) || t.label.equalsIgnoreCase(s.trim())) return Optional.of(t);
        return Optional.empty();
    }
}
