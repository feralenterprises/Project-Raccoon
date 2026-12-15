package gg.feral.burrow.core;

import com.feralenterprises.raccoon.playtest.r02.combat.BurrowCombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import com.feralenterprises.raccoon.playtest.r02.host.LiveSnapshots;
import com.feralenterprises.raccoon.playtest.r02.shared.CombatEvidence;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess;
import java.time.Instant;
import java.util.*;

/** Current carried pouch identity, resource freshness and Wilderness limits on synthetic records. */
public final class RunePouchQualification {
    private static final Map<Integer,Integer> SURGE=Map.of(554,2500,556,2500,21880,250);
    private static final Map<Integer,Long> PRICES=new HashMap<>();
    private static final Map<Integer,Integer> STOCK=new HashMap<>();
    private static ItemFacts facts;

    private static void readings() {
        int[] runes={554,556,21880,565};
        for (int id:new int[]{12791,24416,27281,27509}) {
            var reading=RunePouchEvidence.read(Map.of(id,1L),i->i+1,i->500,k->runes[k-1]);
            assert reading.itemId()==id && reading.runes().size()==(id==12791 || id==24416 ? 3 : 4);
            assert RunePouchEvidence.locked(id)==(id==24416 || id==27509);
            assert RunePouchEvidence.label(id).endsWith("(l)")==RunePouchEvidence.locked(id);
            var ref=new VerifiedOutfitterCatalog.Item(12791,"Rune pouch",1);
            assert BestBankPlanner.preferredObservedRunePouch(ref,Map.of(id,1)).orElseThrow().id()==id;
        }
        for (var bad:List.of(Map.of(24587,1L),Map.of(24416,1L,12791,1L),Map.of(27509,2L)))
            assert RunePouchEvidence.read(bad,i->i+1,i->500,k->runes[k-1])==RunePouchEvidence.UNKNOWN;
        assert RunePouchEvidence.read(Map.of(24416,1L),i->1,i->500,k->554)==RunePouchEvidence.UNKNOWN;
        assert RunePouchEvidence.read(Map.of(24416,1L),i->1,i->16001,k->554)==RunePouchEvidence.UNKNOWN;
        var at=Instant.EPOCH;
        String account=LiveObservation.accountKey(123);
        var scope=AccountScope.of(account,1);
        var loaded=new RunePouchEvidence(24416,SURGE);
        var live=LiveObservation.builder(account,at).membersWorld(true).inventory(Map.of(24416,1L))
            .equipment(Map.of()).bank(Map.of(1523,1L),at).banking(true).bankCurrent(true).runePouch(loaded).build();
        var full=LiveSnapshots.build(live.toBuilder(at).build(),scope,1,1);
        var empty=LiveSnapshots.build(live.toBuilder(at).runePouch(new RunePouchEvidence(24416,Map.of())).build(),scope,1,2);
        assert BurrowCombatAdvisor.accountContext(full).runePouch().equals(loaded);
        assert !CombatEvidence.key(full).equals(CombatEvidence.key(empty));
        assert !CombatEvidence.authority(CombatEvidence.key(full)).equals(CombatEvidence.authority(CombatEvidence.key(empty)));
        assert !loaded.usable(bank(27509)) && !loaded.usable(bank(0));
        assert new RunePouchEvidence(24416,Map.of()).covered(SURGE).isEmpty();
        var costs=RexSpellCosts.required("fire surge",null,null);
        assert loaded.covered(costs).size()==3;
        assert new RunePouchEvidence(24416,Map.of(554,2500)).covered(costs).isEmpty();
        assert loaded.covered(Map.of(BossSupplyBudget.ICE_SACK,1)).isEmpty();
        var ice=new RunePouchEvidence(27509,Map.of(555,1500,565,500,560,1000));
        assert ice.covered(RexSpellCosts.required("ice barrage",null,null)).size()>=2;
        assert BossSupplyBudget.iceSacks("Scorpia","ice barrage",Map.of(24607,300));
        assert ice.covered(Map.of(BossSupplyBudget.ICE_SACK,1)).isEmpty();
        assert !ice.usable(new BankEvidence(STOCK,Map.of(27509,1),Map.of(),
            BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT,100,false,true,100,true));
        assert !ice.usable(bank(0));
        assert SpellRuneAllocation.allocate(Map.of(554,1),250,SURGE,SURGE).pouch().isEmpty();
    }

    private static BankEvidence bank(int id) {
        return new BankEvidence(STOCK,id==0?Map.of():Map.of(id,1),Map.of(),
            BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT,100,true,false,100,true);
    }

    private static BestBankPlanner.Plan plan(int id,Map<Integer,Integer> runes,int limit) {
        Map<String,Integer> levels=new HashMap<>();
        for (var skill:List.of("Magic","Ranged","Prayer","Hitpoints","Defence","Attack","Strength","Slayer","Agility"))
            levels.put(skill,95);
        var ctx=new AccountContext(levels,Map.of("Desert Treasure I","FINISHED"),
            id==0?RunePouchEvidence.UNKNOWN:new RunePouchEvidence(id,runes)).withWorldAccess(WorldAccess.MEMBERS);
        var risk=WildernessDeathRisk.standardRules().withAccountMode(AccountModePreference.Mode.MAIN)
            .withKit(limit,3).withPrices(PRICES);
        WildernessBestInBankPolicy.enable(risk);
        var p=BestBankPlanner.plan("Scorpia","Wiki · Magic",TieredOutfitterCatalog.Tier.RECOMMENDED,
            bank(id),ctx,facts,Map.of(),Map.of(),OwnedGearStats.Focus.BALANCED);
        assert p.inventory().size()==28 && p.usedSlots()+p.freeSlots()==28;
        return p;
    }

    private static int slots(BestBankPlanner.Plan p,int id) {
        return (int)p.inventory().stream().filter(c->LoadoutInventory.packed(c)&&c.shown().id()==id).count();
    }

    public static void main(String[] args) {
        TptOptimizerBridge.useGson(new com.google.gson.Gson());
        facts=ItemFacts.catalogDerived();
        readings();
        for (int id:new int[]{4091,4093,4708,12002,11791,6889,7462,4097,12601,2412,1523,11941,24598,6685,12625,29784,24589})
            STOCK.put(id,100);
        STOCK.keySet().forEach(id->PRICES.put(id,100L));
        SURGE.keySet().forEach(id->PRICES.put(id,50L));
        try {
            for (int id:new int[]{24416,27509}) {
                var p=plan(id,SURGE,500000);
                assert p.blockers().isEmpty() : p.blockers();
                assert slots(p,id)==1 && slots(p,29784)==1 && slots(p,1523)==1;
                assert p.checks().stream().anyMatch(s->s.contains("(l)") && s.contains("at risk"));
                for(int rune:SURGE.keySet()) assert slots(p,rune)==0;
                assert slots(plan(id,SURGE,100000),id)==0;
                assert slots(plan(id,Map.of(),500000),id)==0;
            }
            for (int id:new int[]{12791,27281}) {
                var p=plan(id,SURGE,500000);
                assert slots(p,id)==0 && p.checks().stream().anyMatch(s->s.contains("Unlocked"));
                assert p.blockers().stream().anyMatch(s->s.contains("casts"));
            }
            var extra=new HashMap<>(SURGE);
            extra.put(565,1000);
            assert slots(plan(27509,extra,500000),27509)==0; // Unknown fourth stack price.
            PRICES.put(565,501L);
            assert slots(plan(27509,extra,500000),27509)==0; // Over limit even when unused.
            STOCK.put(27509,1);
            var banked=plan(0,Map.of(),500000);
            assert slots(banked,27509)==0 && banked.checks().stream().anyMatch(s->s.contains("No verified carried contents"));
            STOCK.remove(27509);
            STOCK.putAll(SURGE);
            var loose=plan(0,Map.of(),500000);
            var packed=plan(24416,SURGE,500000);
            assert loose.blockers().isEmpty() && packed.blockers().isEmpty();
            assert slots(packed,24589)==slots(loose,24589)+2;
            System.out.println("PASS rune pouch variants, live evidence, spell budget, two food slots and PvP limits");
        } finally {
            WildernessBestInBankPolicy.disable();
        }
    }
}
