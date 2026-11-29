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

/** TPT-INVENTORY-W01: focused rules of the pure inventory planner. */
final class InventoryPlannerJUnitTest {
    private static SupplyNeed need(String key,Role role,List<Family> f,Quantity q,boolean required,List<String> alts) {
        return new SupplyNeed(key,role,key,f,q,Provenance.TPT_SUGGESTION,"",required,alts,"");
    }
    private static EncounterSupplyProfile profile(SupplyNeed... needs) {
        return new EncounterSupplyProfile("Test boss","Test method","target","Melee",Coverage.SUGGESTIONS_ONLY,
            List.of(needs),List.of(),List.of());
    }
    private static InventoryPlanner.Stock live(Map<Integer,Integer> m) {
        return new InventoryPlanner.Stock(m,Set.of(),Evidence.LIVE,1L);
    }
    private static void assertSound(InventoryPlanner.Plan p,Map<Integer,Integer> available,int limit) {
        assertTrue(p.usedSlots()<=limit,"slots "+p.usedSlots());
        assertEquals(limit,p.cells().size());
        int occupied=(int)p.cells().stream().filter(c->c!=null && !c.placeholder()).count();
        assertEquals(p.usedSlots(),occupied);
        Map<Integer,Integer> packed=new HashMap<>();
        for(var l:p.lines()) for(var k:l.packs()) packed.merge(k.itemId(),k.quantity(),Integer::sum);
        packed.forEach((id,n)->assertTrue(n<=available.getOrDefault(id,0),"item "+id+" allocated "+n+" of "+available.get(id)));
        Map<Integer,Integer> inCells=new HashMap<>();
        for(var c:p.cells()) if(c!=null && !c.placeholder()) inCells.merge(c.itemId(),c.quantity(),Integer::sum);
        assertEquals(packed,inCells,"cells must show exactly the packed stock");
    }

    @Test void missingFoodIsReportedAndHoldsNoSlot() {
        var p=InventoryPlanner.plan(profile(need("food",Role.FOOD,List.of(SHARK,MONKFISH),Quantity.range(5,8),true,List.of())),live(Map.of()));
        var line=p.line("food").orElseThrow();
        assertEquals(Status.MISSING,line.status());
        assertEquals(0,p.usedSlots());
        assertTrue(p.cells().get(0).placeholder(),"required missing supply gets one visible placeholder");
        assertTrue(p.warnings().stream().anyMatch(w->w.startsWith("food: not observed")),p.warnings().toString());
        assertSound(p,Map.of(),28);
    }

    @Test void insufficientQuantityIsPartialNeverRoundedUp() {
        Map<Integer,Integer> bank=Map.of(385,3);
        var p=InventoryPlanner.plan(profile(need("food",Role.FOOD,List.of(SHARK),Quantity.range(5,8),true,List.of())),live(bank));
        var line=p.line("food").orElseThrow();
        assertEquals(Status.PARTIAL,line.status());
        assertEquals(3,line.packedUnits());
        assertEquals(60,line.packedHeal());
        assertTrue(line.detail().contains("fixed healing 60 of 160 HP planned"),line.detail());
        assertSound(p,bank,28);
    }

    @Test void potionDosesAreCountedAndHighestDosesPackedFirst() {
        Map<Integer,Integer> bank=Map.of(2434,2,143,5,141,1);
        var p=InventoryPlanner.plan(profile(need("prayer",Role.PRAYER,List.of(PRAYER_POTION),Quantity.exact(4),true,List.of())),live(bank));
        var line=p.line("prayer").orElseThrow();
        assertEquals(Status.LOWER_DOSE,line.status());
        assertEquals(List.of(2434,141,143),line.packs().stream().map(InventoryPlanner.Pack::itemId).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)));
        assertEquals(16,line.plannedDoses());
        assertEquals(4+4+2+1,line.packedDoses());
        assertTrue(line.detail().contains("11 doses of 16 planned"),line.detail());
        assertSound(p,bank,28);
    }

    @Test void aDifferentPotionIsExplainedNotTreatedAsEquivalent() {
        Map<Integer,Integer> bank=Map.of(2434,1,3024,5);
        var p=InventoryPlanner.plan(profile(need("prayer",Role.PRAYER,List.of(PRAYER_POTION,SUPER_RESTORE),Quantity.exact(4),true,List.of())),live(bank));
        var line=p.line("prayer").orElseThrow();
        assertEquals(Status.SUBSTITUTE,line.status());
        assertEquals(1,p.packed(2434)); assertEquals(3,p.packed(3024));
        assertTrue(line.detail().contains("1 more than a prayer potion"),line.detail());
        assertTrue(line.detail().contains("differs from Prayer potion"),line.detail());
    }

    @Test void differentFoodsReportTheirHealingDifference() {
        Map<Integer,Integer> bank=Map.of(385,2,379,10);
        var p=InventoryPlanner.plan(profile(need("food",Role.FOOD,List.of(SHARK,LOBSTER),Quantity.exact(6),true,List.of())),live(bank));
        var line=p.line("food").orElseThrow();
        assertEquals(Status.SUBSTITUTE,line.status());
        assertEquals(2*20+4*12,line.packedHeal());
        assertTrue(line.detail().contains("Lobster: Heals 12"),line.detail());
    }

    @Test void stackableRunesUseOneSlotAndAreNeverAllocatedTwice() {
        Map<Integer,Integer> bank=Map.of(560,1000,565,500);
        var p=InventoryPlanner.plan(profile(
            need("death",Role.RUNES,List.of(DEATH_RUNE),Quantity.unknown(),true,List.of()),
            need("blood",Role.RUNES,List.of(BLOOD_RUNE),Quantity.unknown(),true,List.of()),
            need("death again",Role.RUNES,List.of(DEATH_RUNE),Quantity.exact(100),true,List.of())),live(bank));
        assertEquals(2,p.usedSlots());
        assertEquals(Status.QUANTITY_UNKNOWN,p.line("death").orElseThrow().status());
        assertEquals(1000,p.packed(560));
        assertEquals(Status.MISSING,p.line("death again").orElseThrow().status(),"all death runes already allocated");
        assertTrue(p.line("death").orElseThrow().detail().contains("no trip quantity is known"));
        assertSound(p,bank,28);
    }

    @Test void routeItemsKeepHelperAndAgilityAlternatives() {
        var alts=List.of("a helper knocks down the door-support for you","85 Agility shortcut skips the doors");
        var prof=profile(need("rune_thrownaxe",Role.ACCESS,List.of(RUNE_THROWNAXE),Quantity.exact(1),true,alts),
            need("pet_rock",Role.ACCESS,List.of(PET_ROCK),Quantity.exact(1),true,alts),
            need("ecumenical",Role.ACCESS,List.of(ECUMENICAL_KEY),Quantity.exact(1),false,List.of("earn the kill count")));
        var none=InventoryPlanner.plan(prof,live(Map.of()));
        assertEquals(Status.ROUTE_ALTERNATIVE,none.line("pet_rock").orElseThrow().status());
        // W02: required route items stay VISIBLE as unobserved placeholders (no slot used, nothing withdrawn).
        assertEquals(0,none.usedSlots());
        assertEquals(2,none.cells().stream().filter(c->c!=null && c.placeholder()).count());
        assertTrue(none.cells().stream().filter(Objects::nonNull).allMatch(InventoryPlanner.Cell::placeholder));
        assertTrue(none.warnings().stream().noneMatch(w->w.contains("Ecumenical") || w.contains("ecumenical")),"optional extras stay out of the warnings");
        assertTrue(none.warnings().stream().anyMatch(w->w.contains("helper") && w.contains("85 Agility")),none.warnings().toString());
        Map<Integer,Integer> bank=Map.of(805,5,3695,1);
        var owned=InventoryPlanner.plan(prof,live(bank));
        assertEquals(Status.OBSERVED,owned.line("rune_thrownaxe").orElseThrow().status());
        assertEquals(1,owned.packed(805),"only the planned single thrownaxe is taken; the rest stays in the bank");
        assertTrue(owned.line("pet_rock").orElseThrow().detail().contains("alternatives: "),"alternatives stay visible when owned");
        assertSound(owned,bank,28);
    }

    @Test void wornEquipmentCoversProtectionWithoutASlot() {
        var prof=profile(need("antipoison",Role.ANTIPOISON,List.of(ANTIDOTE_PP),Quantity.exact(2),true,List.of()),
            need("hammer",Role.ACCESS,List.of(HAMMER),Quantity.exact(1),true,List.of()));
        var stock=new InventoryPlanner.Stock(Map.of(5952,2,2347,1),Set.of(12931,13576),Evidence.LIVE,1L);
        var p=InventoryPlanner.plan(prof,stock);
        assertEquals(Status.SATISFIED_BY_WORN,p.line("antipoison").orElseThrow().status());
        assertTrue(p.line("antipoison").orElseThrow().detail().contains("charges cannot be read"));
        assertEquals(Status.SATISFIED_BY_WORN,p.line("hammer").orElseThrow().status());
        assertEquals(0,p.usedSlots());
    }

    @Test void historicalAndStaleEvidenceStayLabelled() {
        var prof=profile(need("food",Role.FOOD,List.of(SHARK),Quantity.exact(2),true,List.of()));
        var hist=InventoryPlanner.plan(prof,new InventoryPlanner.Stock(Map.of(385,2),Set.of(),Evidence.HISTORICAL,5L));
        assertTrue(hist.warnings().get(0).contains("historical bank memory"));
        assertTrue(hist.line("food").orElseThrow().detail().contains("not currently withdrawable"));
        assertEquals(5L,hist.observedAtMillis());
        var stale=InventoryPlanner.plan(prof,new InventoryPlanner.Stock(Map.of(385,2),Set.of(),Evidence.LIVE_STALE,5L));
        assertTrue(stale.warnings().stream().anyMatch(w->w.contains("reopen the bank")));
        var live=InventoryPlanner.plan(prof,live(Map.of(385,2)));
        assertTrue(live.warnings().stream().noneMatch(w->w.contains("historical") || w.contains("reopen")));
        assertFalse(live.line("food").orElseThrow().detail().contains("historical"));
    }

    @Test void twentyEightSlotBoundaryIsExact() {
        Map<Integer,Integer> bank=Map.of(385,40,560,100);
        var exact=InventoryPlanner.plan(profile(need("food",Role.FOOD,List.of(SHARK),Quantity.exact(28),true,List.of())),live(bank));
        assertEquals(28,exact.usedSlots()); assertEquals(Status.OBSERVED,exact.line("food").orElseThrow().status());
        var over=InventoryPlanner.plan(profile(need("food",Role.FOOD,List.of(SHARK),Quantity.exact(29),true,List.of())),live(bank));
        assertEquals(28,over.usedSlots());
        assertEquals(Status.PARTIAL,over.line("food").orElseThrow().status());
        assertTrue(over.line("food").orElseThrow().limitedBySpace());
        var full=InventoryPlanner.plan(profile(need("food",Role.FOOD,List.of(SHARK),Quantity.exact(28),true,List.of()),
            need("runes",Role.RUNES,List.of(DEATH_RUNE),Quantity.unknown(),true,List.of())),live(bank));
        // Runes are packed before food (priority), so food loses exactly one slot.
        assertEquals(28,full.usedSlots());
        assertEquals(27,full.line("food").orElseThrow().packedUnits());
        assertEquals(1,full.line("runes").orElseThrow().slots());
        var zero=InventoryPlanner.plan(profile(need("runes",Role.RUNES,List.of(DEATH_RUNE),Quantity.unknown(),true,List.of())),live(bank),0);
        assertEquals(Status.NO_SPACE,zero.line("runes").orElseThrow().status());
        assertThrows(IllegalArgumentException.class,()->InventoryPlanner.plan(profile(),live(bank),29));
        assertSound(full,bank,28);
    }

    @Test void fillTakesOnlyTheSpaceLeft() {
        Map<Integer,Integer> bank=Map.of(385,30,2434,4);
        var p=InventoryPlanner.plan(profile(need("food",Role.FOOD,List.of(SHARK),Quantity.fill(28),true,List.of()),
            need("prayer",Role.PRAYER,List.of(PRAYER_POTION),Quantity.exact(4),true,List.of())),live(bank));
        assertEquals(4,p.line("prayer").orElseThrow().packedUnits());
        assertEquals(24,p.line("food").orElseThrow().packedUnits());
        assertEquals(28,p.usedSlots());
        assertSound(p,bank,28);
    }

    @Test void planningIsDeterministicAndStateless() {
        Map<Integer,Integer> bank=Map.of(385,9,2434,3,3024,6,5952,1,2448,4,805,3,3695,1,8013,2);
        var prof=Wave1SupplyProfiles.find("Dagannoth Kings","Prime · Melee (engine-only)",Map.of(),null).orElseThrow();
        var a=InventoryPlanner.plan(prof,live(bank));
        var other=Wave1SupplyProfiles.find("General Graardor","Magic · engine-only",Map.of(560,4,565,4,566,1),"blood barrage").orElseThrow();
        InventoryPlanner.plan(other,live(Map.of(560,500)));
        var b=InventoryPlanner.plan(prof,live(bank));
        assertEquals(a,b,"an unrelated plan in between must not change the result");
    }

    @Test void randomBanksNeverOverAllocateOrOverflow() {
        Random r=new Random(20261106L);
        List<Integer> ids=new ArrayList<>();
        for(Family f:SupplyCatalog.families()) for(var i:f.items()) ids.add(i.id());
        List<EncounterSupplyProfile> profiles=new ArrayList<>();
        for(String boss:List.of("Dagannoth Kings","General Graardor"))
            for(String m:Wave1SupplyProfiles.methods(boss))
                profiles.add(Wave1SupplyProfiles.find(boss,m,Map.of(560,4,565,2,566,1),"spell").orElseThrow());
        for(int run=0;run<400;run++) {
            Map<Integer,Integer> bank=new HashMap<>();
            int n=r.nextInt(25);
            for(int k=0;k<n;k++) bank.merge(ids.get(r.nextInt(ids.size())),1+r.nextInt(r.nextBoolean()?3:40),Integer::sum);
            var prof=profiles.get(r.nextInt(profiles.size()));
            int limit=r.nextInt(29);
            var p=InventoryPlanner.plan(prof,live(bank),limit);
            assertSound(p,bank,limit);
        }
    }

    @Test void catalogueFamiliesAreConsistent() {
        Set<Integer> seen=new HashSet<>();
        for(Family f:SupplyCatalog.families()) {
            assertTrue(f.source().startsWith(SupplyCatalog.WIKI),f.key());
            for(var i:f.items()) assertTrue(seen.add(i.id()),"duplicate id "+i.id());
            if(f.potion()) {
                assertEquals(4,f.items().size(),f.key());
                for(int d=0;d<4;d++) assertEquals(4-d,f.items().get(d).doses(),f.key());
            }
        }
        assertEquals("Antidote++",SupplyCatalog.family(5958).orElseThrow().name());
        assertEquals(Role.PRAYER,SupplyCatalog.family(139).orElseThrow().role());
        assertTrue(SupplyCatalog.item(805).orElseThrow().stackable());
        assertFalse(SupplyCatalog.item(385).orElseThrow().stackable());
    }

    @Test void waveOneProfilesAreSourcedAndNeverClaimResearch() {
        for(String boss:List.of("Dagannoth Kings","General Graardor")) for(String m:Wave1SupplyProfiles.methods(boss)) {
            var p=Wave1SupplyProfiles.find(boss,m,Map.of(),null).orElseThrow();
            assertNotEquals(Coverage.RESEARCHED,p.coverage(),m);
            Set<Role> roles=EnumSet.noneOf(Role.class);
            for(var n:p.needs()) roles.add(n.role());
            assertTrue(roles.containsAll(Set.of(Role.FOOD,Role.PRAYER,Role.TELEPORT,Role.BOOST,Role.ACCESS)),m+" "+roles);
            assertTrue(p.sources().stream().allMatch(s->s.contains("(consulted 2026-11-06)")),m);
            assertTrue(p.notes().stream().anyMatch(s->s.contains("No trip length")),m);
            if(boss.equals("Dagannoth Kings")) {
                assertTrue(roles.contains(Role.ANTIPOISON),m);
                assertTrue(p.needs().stream().anyMatch(n->n.key().equals("pet_rock") && n.required() && n.alternatives().size()==2),m);
                assertTrue(p.needs().stream().anyMatch(n->n.key().equals("rune_thrownaxe") && n.alternatives().stream().anyMatch(a->a.contains("85 Agility"))),m);
            } else assertTrue(p.needs().stream().anyMatch(n->n.key().equals("hammer")),m);
        }
        var magic=Wave1SupplyProfiles.find("Dagannoth Kings","Prime · Magic (engine-only)",Map.of(560,1,565,4),"blood blitz").orElseThrow();
        assertEquals(2,magic.needs().stream().filter(n->n.role()==Role.RUNES).count());
        assertEquals(List.of(250, 1000), magic.needs().stream().filter(n -> n.role() == Role.RUNES)
            .map(n -> n.quantity().min()).sorted().collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)));
        assertTrue(Wave1SupplyProfiles.find("Kree'arra","Wiki · Melee (soulflame horn)",Map.of(),null).isEmpty(),
            "catalog methods keep their Wiki inventory");
        assertTrue(Wave1SupplyProfiles.find("Callisto","Ranged · engine-only",Map.of(),null).isEmpty());
    }
}
