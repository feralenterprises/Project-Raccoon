package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.core.BestBankPlanner.Verdict;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static gg.feral.burrow.core.IntelligenceRepairP0JUnitTest.*;
import static org.junit.jupiter.api.Assertions.*;

final class OutfitterBankRecoveryJUnitTest {
    private static final int SAC=29784, RUBY=9242, DIAMOND=9243, DRAGON_DIAMOND=21946;
    private static final int ANTIFIRE_TWO_DOSE=2456, SUPER_ANTIFIRE_ONE_DOSE=21987;

    static Map<Integer,Integer> bank() {
        var bank=KbdDragonfireJUnitTest.bank("anti-dragon shield");
        bank.remove(12913);
        bank.remove(6685);
        bank.put(RUBY,1428);
        bank.put(DIAMOND,1291);
        bank.put(SAC,134);
        bank.put(ANTIFIRE_TWO_DOSE,1);
        bank.put(3144,279);
        return bank;
    }

    private static Plan plan(Map<Integer,Integer> bank) {
        return BestBankPlanner.plan("Vorkath","Ranged crossbow",Tier.RECOMMENDED,ev(bank),
            KbdDragonfireJUnitTest.ironLevelsWithQuests(),ItemFacts.catalogDerived(),NAMES);
    }

    @Test void ownedCapabilitiesAndOneStackPerSwitchOrSac() {
        var bank=bank();
        Plan plan=plan(bank);
        assertEquals(RUBY,plan.gear().get(3).shown().id(),plan.checks().toString());
        assertEquals(1L,cellCount(plan,DIAMOND));
        assertEquals(1L,cellCount(plan,SAC));
        assertEquals(1L,cellCount(plan,ANTIFIRE_TWO_DOSE));
        assertTrue(plan.checks().stream().anyMatch(s->s.contains("Switch to") && s.contains("HP or lower")),plan.checks().toString());
        assertTrue(plan.checks().stream().anyMatch(s->s.contains("18 seconds") && s.contains("4 damage")),plan.checks().toString());
        assertTrue(plan.blockers().stream().noneMatch(s->s.startsWith("Venom protection")||s.startsWith("Dragonfire protection")),
            plan.blockers().toString());
        assertTrue(cellCount(plan,385)+cellCount(plan,3144)>=18,plan.inventory().toString());
        Map<Integer,Integer> allocated=new HashMap<>();
        for(var cell:plan.gear())if(cell.status().physicallyOwned())allocated.merge(cell.shown().id(),cell.shown().amount(),Integer::sum);
        for(var cell:plan.inventory())if(LoadoutInventory.packed(cell))allocated.merge(cell.shown().id(),cell.shown().amount(),Integer::sum);
        allocated.forEach((id,count)->assertTrue(count<=bank.getOrDefault(id,0),id+" allocated "+count));
        assertTrue(plan.usedSlots()<=28);
    }

    @Test void incompatibleDragonBoltsStayOutAndMissingProtectionBlocks() {
        var bank=bank();
        bank.remove(DIAMOND);
        bank.put(DRAGON_DIAMOND,1000);
        bank.remove(SAC);
        bank.remove(ANTIFIRE_TWO_DOSE);
        var plan=plan(bank);
        assertEquals(0L,cellCount(plan,DRAGON_DIAMOND));
        assertEquals(Verdict.NOT_READY,plan.verdict());
        assertTrue(plan.blockers().stream().anyMatch(s->s.startsWith("Venom protection")),plan.blockers().toString());
        assertTrue(plan.blockers().stream().anyMatch(s->s.startsWith("Dragonfire protection")),plan.blockers().toString());
    }

    @Test void singleDoseSuperAntifireStillSuppliesDragonfireProtection() {
        var bank=bank();
        bank.remove(ANTIFIRE_TWO_DOSE);
        bank.put(SUPER_ANTIFIRE_ONE_DOSE,1);
        var plan=plan(bank);
        assertEquals(1L,cellCount(plan,SUPER_ANTIFIRE_ONE_DOSE));
        assertTrue(plan.blockers().stream().noneMatch(s->s.startsWith("Dragonfire protection")),plan.blockers().toString());
    }

    private static long cellCount(Plan plan,int id) {
        return plan.inventory().stream().filter(c->LoadoutInventory.packed(c) && c.shown().id()==id).count();
    }
}
