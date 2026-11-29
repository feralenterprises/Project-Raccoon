package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;

import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.calc.AttackStyle;
import gg.feral.burrow.gearlab.data.CombatClass;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import org.junit.jupiter.api.Test;

/**
 * TPT-PARITY-W02: Best Gear Setup's five attack types (Ranged, Slash, Crush, Magic, Stab) are separately selectable
 * and calculated, in all three modes, starting with General Graardor.
 */
final class AttackTypeParityJUnitTest {
    static final String BOSS="General Graardor", MELEE="Wiki · Melee (solo)";
    /** One clear weapon per melee type plus ranged and magic options and common armour. */
    static Map<Integer,Integer> bank() {
        return new HashMap<>(Map.ofEntries(
            Map.entry(22324,1), // Ghrazi rapier (stab)
            Map.entry(4151,1),  // Abyssal whip (slash)
            Map.entry(13263,1), // Abyssal bludgeon (crush)
            Map.entry(9185,1),Map.entry(9243,500), // Rune crossbow + diamond bolts (e)
            Map.entry(1405,1),  // Mystic air staff
            Map.entry(10828,1),Map.entry(10551,1),Map.entry(6570,1),Map.entry(12954,1),
            Map.entry(2347,1),Map.entry(8013,2),Map.entry(3024,6),Map.entry(6685,8),Map.entry(13441,6)));
    }
    static Plan plan(String method,AttackType type,OwnedGearStats.Focus mode,Map<Integer,Integer> stock) {
        return BestBankPlanner.plan(BOSS,method,Tier.RECOMMENDED,BestBankPlannerJUnitTest.bank(stock),BestBankPlannerJUnitTest.MAX,
            ItemFacts.catalogDerived(),Map.of(),Map.of(),mode,SlayerTask.UNKNOWN,type);
    }
    static Optional<String> result(Plan p) { return p.options().stream().filter(s->s.startsWith("Result: ")).findFirst(); }

    @Test void theFiveReferenceTypesAreDistinctSelections() {
        assertEquals(List.of(AttackType.RANGED,AttackType.SLASH,AttackType.CRUSH,AttackType.MAGIC,AttackType.STAB),AttackType.REFERENCE_ORDER);
        assertEquals(AttackType.STAB,AttackType.ANY_MELEE.nextMelee());
        assertEquals(AttackType.ANY_MELEE,AttackType.CRUSH.nextMelee());
        assertEquals(AttackType.RANGED,AttackType.effective(AttackType.SLASH,CombatStyle.RANGED),"a melee subtype never narrows Ranged");
        assertEquals(AttackType.SLASH,AttackType.effective(AttackType.SLASH,CombatStyle.MELEE));
        assertEquals(EnumSet.of(AttackStyle.Type.SLASH),TptOptimizerBridge.stylesFor(CombatClass.MELEE,EnumSet.of(AttackStyle.Type.SLASH)));
        assertTrue(TptOptimizerBridge.stylesFor(CombatClass.RANGED,EnumSet.of(AttackStyle.Type.SLASH)).isEmpty());
        assertEquals(EnumSet.of(AttackStyle.Type.STAB,AttackStyle.Type.SLASH,AttackStyle.Type.CRUSH),
            TptOptimizerBridge.stylesFor(CombatClass.MELEE,null),"no selection keeps the combined melee search");
    }

    @Test void eachMeleeTypeSearchesOnlyItsOwnAttackType() {
        var stock=bank();
        Map<AttackType,Integer> weapon=Map.of(AttackType.STAB,22324,AttackType.SLASH,4151,AttackType.CRUSH,13263);
        for(var type:List.of(AttackType.STAB,AttackType.SLASH,AttackType.CRUSH))
            for(var mode:List.of(OwnedGearStats.Focus.DPS,OwnedGearStats.Focus.DEFENCE,OwnedGearStats.Focus.PRAYER)) {
                Plan p=plan(MELEE,type,mode,stock);
                String id=type+" / "+mode;
                assertNotNull(p.gear().get(4).shown(),id+" "+p.blockers());
                assertEquals(weapon.get(type).intValue(),p.gear().get(4).shown().id(),id+" picks the "+type.label+" weapon");
                assertTrue(p.options().stream().anyMatch(s->s.equals("Attack type: "+type.label+" only (Best Gear Setup style); other melee types not searched")),id);
                String r=result(p).orElseThrow(()->new AssertionError(id+" has no result line "+p.options()));
                assertTrue(r.endsWith(" · "+type.name().toLowerCase(Locale.ROOT)),id+" result attack type: "+r);
            }
    }

    @Test void resultLineCarriesTheReferenceFieldsWithConsistentArithmetic() {
        Plan p=plan(MELEE,AttackType.SLASH,OwnedGearStats.Focus.DPS,bank());
        String r=result(p).orElseThrow();
        Matcher m=Pattern.compile("Result: ([0-9.]+) DPS.* · max hit (\\d+) · accuracy ([0-9.]+)% · avg hit ([0-9.]+) · speed ([0-9.]+)s · TTK ~([0-9.]+)s · est\\. KPH ([0-9.]+) \\(damage only\\)").matcher(r);
        assertTrue(m.find(),r);
        double dps=Double.parseDouble(m.group(1)), ttk=Double.parseDouble(m.group(6)), kph=Double.parseDouble(m.group(7));
        double acc=Double.parseDouble(m.group(3));
        assertTrue(dps>0 && acc>0 && acc<=100,r);
        int hp=TptOptimizerBridge.monsterHitpoints("General Graardor");
        assertEquals(hp,TptOptimizerBridge.monsterHitpoints("general graardor"),"case-insensitive lookup");
        assertTrue(hp>0);
        assertEquals(hp/dps,ttk,0.11,"TTK = Hitpoints / DPS, as Best Gear Setup shows");
        assertEquals(3600.0/(hp/dps),kph,0.11,"KPH = 3600 / TTK");
        // The reference panel's own figures obey the same arithmetic (owner screenshots, Graardor 255 HP).
        assertEquals(59.0,255/4.324,0.05); assertEquals(61.0,3600/(255/4.324),0.05);
        assertEquals(62.8,255/4.062,0.05); assertEquals(57.3,3600/(255/4.062),0.05);
        assertEquals(0.625,gg.feral.burrow.gearlab.calc.Thrall.GREATER.getDps(),1e-9,"reference 'Incl. thrall +0.625'");
    }

    @Test void anyMeleeKeepsTheCombinedSearchAndTheBestOfTheThree() {
        var stock=bank();
        double best=0;
        for(var type:List.of(AttackType.STAB,AttackType.SLASH,AttackType.CRUSH))
            best=Math.max(best,dps(plan(MELEE,type,OwnedGearStats.Focus.DPS,stock)));
        Plan any=plan(MELEE,AttackType.ANY_MELEE,OwnedGearStats.Focus.DPS,stock);
        assertTrue(any.options().stream().noneMatch(s->s.startsWith("Attack type: ")));
        assertEquals(best,dps(any),0.0011,"combined search equals the best single type");
        Plan old=BestBankPlanner.plan(BOSS,MELEE,Tier.RECOMMENDED,BestBankPlannerJUnitTest.bank(stock),BestBankPlannerJUnitTest.MAX,
            ItemFacts.catalogDerived(),Map.of(),Map.of(),OwnedGearStats.Focus.DPS,SlayerTask.UNKNOWN);
        assertEquals(any.gear(),old.gear(),"the pre-W02 overload is unchanged");
    }
    private static double dps(Plan p) {
        Matcher m=Pattern.compile("Result: ([0-9.]+) DPS").matcher(result(p).orElseThrow());
        assertTrue(m.find()); return Double.parseDouble(m.group(1));
    }

    @Test void rangedAndMagicIgnoreAMeleeSubtypeAndKeepTheirInventory() {
        var stock=bank();
        for(String method:List.of(GraardorEngineMethods.RANGED,GraardorEngineMethods.MAGIC)) {
            Plan slash=plan(method,AttackType.SLASH,OwnedGearStats.Focus.DPS,stock);
            Plan own=plan(method,method.startsWith("Ranged")?AttackType.RANGED:AttackType.MAGIC,OwnedGearStats.Focus.DPS,stock);
            assertEquals(own.gear(),slash.gear(),method);
            assertEquals(own.inventory(),slash.inventory(),method+" inventory unaffected");
            assertTrue(slash.options().stream().noneMatch(s->s.startsWith("Attack type: ")),method);
            assertTrue(result(own).isPresent(),method);
        }
    }

    @Test void aTypeWithNoOwnedWeaponSaysSoInsteadOfBorrowingAnother() {
        var stock=bank(); stock.remove(22324);
        Plan p=plan(MELEE,AttackType.STAB,OwnedGearStats.Focus.DPS,stock);
        var w=p.gear().get(4);
        assertFalse(w.shown()!=null && w.status().physicallyOwned() && w.shown().id()==4151,"the whip (slash) is never borrowed for Stab");
        assertTrue(p.blockers().stream().anyMatch(b->b.contains("no usable Stab setup")),p.blockers().toString());
        assertNotEquals(BestBankPlanner.Verdict.READY,p.verdict());
    }

    @Test void changingTheAttackTypeDropsThePreparedPlan() throws Exception {
        var key=new BestBankPreloader.Key(BOSS,MELEE,Tier.RECOMMENDED);
        try(var pre=new BestBankPreloader(List.of(key))) {
            pre.observe(BestBankPlannerJUnitTest.bank(bank()),BestBankPlannerJUnitTest.MAX,ItemFacts.catalogDerived());
            pre.setAttackType(AttackType.SLASH);
            var f=new CompletableFuture<BestBankPreloader.Prepared>(); pre.request(key,f::complete);
            Plan slash=f.get(60,TimeUnit.SECONDS).plan();
            assertEquals(4151,slash.gear().get(4).shown().id());
            long gen=pre.generation();
            pre.setAttackType(AttackType.CRUSH);
            assertTrue(pre.generation()>gen); assertTrue(pre.cached(key).isEmpty());
            var g=new CompletableFuture<BestBankPreloader.Prepared>(); pre.request(key,g::complete);
            assertEquals(13263,g.get(60,TimeUnit.SECONDS).plan().gear().get(4).shown().id());
            assertEquals(AttackType.CRUSH,pre.attackType());
        }
    }
}
