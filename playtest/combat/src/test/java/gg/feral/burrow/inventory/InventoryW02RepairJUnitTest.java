package gg.feral.burrow.inventory;

import static gg.feral.burrow.inventory.SupplyCatalog.*;
import static org.junit.jupiter.api.Assertions.*;

import gg.feral.burrow.inventory.EncounterSupplyProfile.Coverage;
import gg.feral.burrow.inventory.InventoryPlanner.Evidence;
import gg.feral.burrow.inventory.InventoryPlanner.Status;
import gg.feral.burrow.inventory.SupplyCatalog.Family;
import gg.feral.burrow.inventory.SupplyCatalog.Role;
import gg.feral.burrow.inventory.SupplyNeed.Provenance;
import gg.feral.burrow.inventory.SupplyNeed.Quantity;
import java.util.*;
import org.junit.jupiter.api.Test;

/** TPT-PARITY-W02 inventory repairs: shared stacks, dose-aware potion choice, unknown quantities, worn route items. */
final class InventoryW02RepairJUnitTest {
    private static SupplyNeed need(String key,Role role,List<Family> f,Quantity q,List<String> alts) {
        return new SupplyNeed(key,role,key,f,q,Provenance.TPT_SUGGESTION,"",true,alts,"");
    }
    private static EncounterSupplyProfile profile(SupplyNeed... n) {
        return new EncounterSupplyProfile("b","m","t","Magic",Coverage.SUGGESTIONS_ONLY,List.of(n),List.of(),List.of());
    }
    private static InventoryPlanner.Plan plan(EncounterSupplyProfile p,Map<Integer,Integer> bank,Set<Integer> worn) {
        return InventoryPlanner.plan(p,new InventoryPlanner.Stock(bank,worn,Evidence.LIVE,1L));
    }
    private static Map<Integer,Integer> cellTotals(InventoryPlanner.Plan p) {
        Map<Integer,Integer> m=new HashMap<>();
        for(var c:p.cells()) if(c!=null && !c.placeholder()) m.merge(c.itemId(),c.quantity(),Integer::sum);
        return m;
    }

    @Test void twoNeedsSharingAStackShowTheWholeAllocationInOneCell() {
        var p=plan(profile(need("a",Role.RUNES,List.of(DEATH_RUNE),Quantity.exact(10),List.of()),
            need("b",Role.RUNES,List.of(DEATH_RUNE),Quantity.exact(20),List.of())),Map.of(560,100),Set.of());
        assertEquals(30,p.packed(560),"30 allocated");
        assertEquals(1,p.usedSlots(),"one stack, one slot");
        assertEquals(Map.of(560,30),cellTotals(p),"the cell shows all 30 (previously 10)");
        assertTrue(p.warnings().stream().anyMatch(w->w.startsWith("Shared stack: one Death rune slot holds a 10 + b 20")),p.warnings().toString());
    }

    @Test void sharedStacksHoldAcrossRandomProfiles() {
        Random r=new Random(615L);
        List<Family> runes=List.of(DEATH_RUNE,BLOOD_RUNE,SOUL_RUNE,FIRE_RUNE);
        for(int run=0;run<300;run++) {
            List<SupplyNeed> needs=new ArrayList<>();
            int n=2+r.nextInt(4);
            for(int i=0;i<n;i++) needs.add(need("n"+i,Role.RUNES,List.of(runes.get(r.nextInt(runes.size()))),
                r.nextBoolean()?Quantity.unknown():Quantity.exact(1+r.nextInt(50)),List.of()));
            needs.add(need("food",Role.FOOD,List.of(SHARK),Quantity.exact(1+r.nextInt(30)),List.of()));
            Map<Integer,Integer> bank=new HashMap<>();
            for(Family f:runes) if(r.nextBoolean()) bank.put(f.primary().id(),1+r.nextInt(200));
            bank.put(385,r.nextInt(40)+1);
            var p=InventoryPlanner.plan(profile(needs.toArray(SupplyNeed[]::new)),new InventoryPlanner.Stock(bank,Set.of(),Evidence.LIVE,1L),r.nextInt(29));
            Map<Integer,Integer> packed=new HashMap<>();
            for(var l:p.lines()) for(var k:l.packs()) packed.merge(k.itemId(),k.quantity(),Integer::sum);
            assertEquals(packed,cellTotals(p),"run "+run);
            packed.forEach((id,q)->assertTrue(q<=bank.getOrDefault(id,0)));
            assertTrue(p.usedSlots()<=28);
        }
    }

    @Test void fourDoseSuperRestoresBeatOneDosePrayerPotions() {
        var p=plan(profile(need("prayer",Role.PRAYER,List.of(PRAYER_POTION,SUPER_RESTORE),Quantity.exact(4),List.of())),
            Map.of(143,4,3024,4),Set.of());
        var line=p.line("prayer").orElseThrow();
        assertEquals(4,p.packed(3024),"previously four Prayer potion(1) were packed");
        assertEquals(0,p.packed(143));
        assertEquals(16,line.packedDoses());
        assertEquals(Status.SUBSTITUTE,line.status());
        assertTrue(line.detail().contains("most doses per slot first"),line.detail());
        assertTrue(line.detail().contains("1 more than a prayer potion"),"the different effect is still stated: "+line.detail());
    }

    @Test void equalDosesKeepThePlannedSupply() {
        var p=plan(profile(need("prayer",Role.PRAYER,List.of(PRAYER_POTION,SUPER_RESTORE),Quantity.exact(4),List.of())),
            Map.of(2434,2,3024,4,139,1),Set.of());
        assertEquals(2,p.packed(2434),"planned 4-dose potions first");
        assertEquals(2,p.packed(3024),"then 4-dose super restores before a 3-dose prayer potion");
        assertEquals(0,p.packed(139));
    }

    @Test void antipoisonChoiceWeighsProtectionTimeNotJustDoses() {
        var p=plan(profile(need("anti",Role.ANTIPOISON,List.of(ANTIDOTE_PP,ANTIPOISON),Quantity.exact(2),List.of())),
            Map.of(2446,2,5958,2),Set.of());
        // Antidote++(1): 12 minutes per slot; Antipoison(4): 4 x 90 s = 6 minutes per slot.
        assertEquals(2,p.packed(5958));
        assertEquals(0,p.packed(2446));
        assertTrue(p.line("anti").orElseThrow().detail().contains("poison-immunity minutes per dose"));
    }

    @Test void unknownQuantitiesSayWhatIsShownAndThatBankODoesNotWithdraw() {
        var p=plan(profile(need("runes",Role.RUNES,List.of(BLOOD_RUNE),Quantity.unknown(),List.of())),Map.of(565,777),Set.of());
        var line=p.line("runes").orElseThrow();
        assertEquals(Status.QUANTITY_UNKNOWN,line.status());
        assertEquals(Map.of(565,777),cellTotals(p));
        assertTrue(line.detail().contains("the cell shows your whole observed stack and Bank O does not withdraw it"),line.detail());
    }

    @Test void aWornThrownaxeStillCoversTheWaterbirthDoors() {
        var p=plan(profile(need("rune_thrownaxe",Role.ACCESS,List.of(RUNE_THROWNAXE),Quantity.exact(1),
            List.of("a helper","85 Agility shortcut"))),Map.of(),Set.of(805));
        var line=p.line("rune_thrownaxe").orElseThrow();
        assertEquals(Status.SATISFIED_BY_WORN,line.status());
        assertTrue(p.cells().stream().allMatch(Objects::isNull),"no placeholder when the worn axe covers it");
        assertTrue(p.warnings().stream().noneMatch(w->w.contains("thrownaxe")));
    }
}
