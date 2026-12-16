package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.*;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.inventory.*;
import gg.feral.burrow.inventory.SupplyCatalog.Family;
import gg.feral.burrow.inventory.SupplyCatalog.Role;
import java.util.*;

/** Final, physical 28-cell preparation pass. Never changes Wiki references or selects combat equipment. */
final class LoadoutInventory {
    private LoadoutInventory() {}
    static boolean packed(SupplyCell c) {
        return c.shown()!=null && gg.feral.burrow.Java11Compat.on(c.status(), __sel48 -> { switch (__sel48) {
case STOCKED: case LOWER_DOSE: case SHORT: case QUANTITY_UNSPECIFIED: case SWITCH_OWNED: case SWITCH_REQUIREMENT_UNMET: return true;
default: return false;
} });
    }
    private static void take(Map<Integer,Integer> stock,int id,int count) {
        stock.computeIfPresent(id,(k,v)->v>count?v-count:null);
    }
    static Plan complete(Plan plan,BankEvidence evidence) { return complete(plan,evidence,AccountContext.UNKNOWN); }
    static Plan complete(Plan plan,BankEvidence evidence,AccountContext context) { return complete(plan,evidence,context,null); }
    static Plan complete(Plan plan,BankEvidence evidence,AccountContext context,ItemFacts facts) {
        if(evidence==null || !evidence.planningInput() || plan.verdict()==Verdict.UNKNOWN
            || plan.verdict()==Verdict.NOT_AVAILABLE_WILDERNESS)return plan;
        List<SupplyCell> cells=new ArrayList<>(plan.inventory());
        List<String> blockers=new ArrayList<>(plan.blockers()),checks=new ArrayList<>(plan.checks()),shortages=new ArrayList<>(plan.shortages());
        List<String> options=new ArrayList<>(plan.options());
        if(!evidence.bankStillOpen() && (evidence.historicalArchive() || evidence.carriedLive()))
            checks.add("Bank snapshot and live carried items may overlap; ownership totals use the larger count per item, not an assumed second copy. Reopen the bank for exact allocation.");
        // Zulrah chooses one management strategy below; a guide's preferred potion is not mandatory.
        if(plan.boss().equals("Zulrah"))for(int i=0;i<cells.size();i++) {
            var c=cells.get(i);Item ref=c.planned()!=null?c.planned():c.shown();
            if(ref!=null && SupplyCatalog.family(ref.id()).map(f->f.role()==Role.ANTIPOISON).orElse(false))
                cells.set(i,new SupplyCell(null,null,SupplyStatus.EMPTY,"Venom strategy selected below"));
        }
        if(plan.boss().equals("Zulrah"))for(Family f:SupplyCatalog.families())if(f.role()==Role.ANTIPOISON)
            for(var it:f.items())retireShortage(it.name(),shortages,blockers);
        // Item legality follows the observed WORLD, not whether the boss can also be fought in F2P.
        // Keep the conservative boss-specific fallback when world access was never observed.
        AccountContext observedContext=context==null?AccountContext.UNKNOWN:context;
        boolean freeToPlay=!observedContext.membersEquipmentAllowedFor(plan.boss());
        Map<Integer,Integer> remaining=new HashMap<>(evidence.combined());
        Set<Integer> worn=new HashSet<>();
        for(var g:plan.gear())if(g.shown()!=null && g.status().physicallyOwned()) {
            worn.add(g.shown().id());take(remaining,g.shown().id(),Math.max(1,g.shown().amount()));
        }
        for(var c:cells)if(packed(c))take(remaining,c.shown().id(),Math.max(1,c.shown().amount()));
        // A missing spell, switch, route or essential supply keeps its own visible reference position.
        // Improve actual consumables in place using stock freed by the existing cell, then reserve it again.
        for(int i=0;i<28;i++) {
            SupplyCell old=cells.get(i);Item item=packed(old)?old.shown():old.planned();
            Family family=item==null?null:SupplyCatalog.family(item.id()).orElse(null);
            if(family==null || !(family.role()==Role.FOOD || family.role()==Role.PRAYER
                    || family.role()==Role.ANTIPOISON || family.role()==Role.ANTIFIRE))continue;
            if(SupplyCatalog.item(item.id()).map(SupplyCatalog.Item::stackable).orElse(false))continue;
            // These encounters use deliberate food combinations. Keep an exact witnessed reference food;
            // missing or already substituted cells still use the normal stock-aware fallback.
            if (family.role() == Role.FOOD && packed(old) && old.planned() != null
                && old.planned().id() == old.shown().id()
                && ("Zulrah".equals(plan.boss()) || "Abyssal Sire".equals(plan.boss()))) continue;
            if(packed(old) && old.shown().amount()>1)continue; // split below without losing physical units
            if(!packed(old) && item.amount()>1)continue; // never turn a missing multi-item requirement into one stocked item
            if(packed(old) && !(freeToPlay && SupplyCatalog.membersConsumable(old.shown().id())))
                remaining.merge(old.shown().id(),1,Integer::sum);
            // Select poison protection for the reviewed hazard rather than a guide's preferred potion brand.
            int target=family.role()==Role.ANTIPOISON
                ?(EncounterProtectionRules.venom(plan.boss())?SupplyCatalog.ANTI_VENOM:SupplyCatalog.ANTIPOISON).primary().id()
                :item.id();
            var best=SupplySubstitutes.bestOwned(target,remaining,freeToPlay);
            if(best.isPresent()) {
                var pick=best.get().item();take(remaining,pick.id(),1);
                if(packed(old) && pick.id()==old.shown().id())continue;
                SupplyStatus status=old.status()==SupplyStatus.SHORT?SupplyStatus.SHORT:SupplyStatus.STOCKED;
                if(old.planned()!=null && SupplyCatalog.item(old.planned().id()).map(p->p.doses()>pick.doses()).orElse(false))status=SupplyStatus.LOWER_DOSE;
                Item reference=old.planned()==null?item:old.planned();
                Family wanted=SupplyCatalog.family(reference.id()).orElse(family);
                String what=pick.id()==reference.id()?"Planned item observed":"Different supply for "+wanted.name()+": "+best.get().family().effect();
                int provenance=old.note().indexOf(" · ");
                cells.set(i,new SupplyCell(old.planned()==null?item:old.planned(),new Item(pick.id(),pick.name(),1),
                    status,what+" · best observed usable supply"+(provenance<0?"":old.note().substring(provenance))));
                if(!packed(old))retireShortage(item.name(),shortages,blockers);
            } else if(packed(old) && freeToPlay && SupplyCatalog.membersConsumable(old.shown().id())) {
                cells.set(i,new SupplyCell(old.planned(),null,SupplyStatus.EMPTY,"Members supply omitted: members-world access not observed for this plan"));
            } else if(packed(old))take(remaining,old.shown().id(),1);
        }
        // One potion or food per cell, regardless of how many units an older manifest put in a single entry.
        for(int i=0;i<28;i++) {
            var c=cells.get(i);
            if(!packed(c) || c.shown().amount()<=1 || SupplyCatalog.item(c.shown().id()).map(SupplyCatalog.Item::stackable).orElse(true))continue;
            Item one=new Item(c.shown().id(),c.shown().name(),1);int extra=c.shown().amount()-1;
            cells.set(i,new SupplyCell(c.planned(),one,c.status(),c.note()));
            while(extra>0) {
                int at=empty(cells);
                if(at<0){blockers.add("Inventory capacity: "+extra+" additional "+one.name()+" need separate slots");break;}
                cells.set(at,new SupplyCell(one,one,c.status(),"One non-stackable supply per inventory slot"));extra--;
            }
        }
        // All phases must keep worn immunity before it can cover a multi-style trip.
        if(!plan.hybridStages().isEmpty())for(var stage:plan.hybridStages()) {
            Set<Integer> ids=new HashSet<>();for(Item it:stage.gear())if(it!=null)ids.add(it.id());worn.retainAll(ids);
        }
        Set<Family> packs=EngineInventory.bossPacks(plan.boss());
        boolean venom=EncounterProtectionRules.venom(plan.boss());
        boolean poison=venom||EncounterProtectionRules.poison(plan.boss())||packs.stream().anyMatch(f->f.role()==Role.ANTIPOISON);
        // Sire's miasma is not stopped by a potion. A reference antidote stays a recommendation in EncounterTripSupplies.
        if("Abyssal Sire".equals(plan.boss())) poison=false;
        boolean immune=worn.stream().anyMatch(SupplyCatalog.POISON_IMMUNE_WORN::containsKey);
        if(poison && !immune && plan.boss().equals("Zulrah"))
            ZulrahVenomManagement.prepare(plan,context,evidence,cells,remaining,blockers,checks,shortages);
        else if(poison && !immune) {
            Family target=venom?SupplyCatalog.ANTI_VENOM:SupplyCatalog.ANTIPOISON;
            if (!venom && !hasProtection(cells,target)) releaseMissingProtection(cells,Role.ANTIPOISON);
            boolean potion=hasProtection(cells,target) || SupplySubstitutes.bestOwned(target.primary().id(),remaining,freeToPlay).isPresent();
            if(venom && !potion && !freeToPlay) {
                releaseMissingProtection(cells,Role.ANTIPOISON);
                if(!ZulrahVenomManagement.packSacs(cells,remaining,blockers,checks,shortages))
                    ensureProtection(cells,remaining,target,"Venom protection",blockers,shortages,false);
                else for(Family family:SupplyCatalog.families())if(family.role()==Role.ANTIPOISON)
                    for(var item:family.items())retireShortage(item.name(),shortages,blockers);
            } else ensureProtection(cells,remaining,target,venom?"Venom protection":"Poison protection",blockers,shortages,freeToPlay);
        }
        else if(poison)checks.add("Poison/venom protection covered only while the selected serpentine helm is worn; verify its charges");
        if (poison && !venom) {
            for (int i=0; i<cells.size(); i++) {
                SupplyCell cell=cells.get(i);
                if (!packed(cell) || cell.shown().id()!=SupplyCatalog.ARAXYTE_VENOM_SAC.primary().id()) continue;
                String note="Poison protection · "+SupplyCatalog.ARAXYTE_VENOM_SAC.effect();
                cells.set(i,new SupplyCell(cell.planned(),cell.shown(),cell.status(),note,SupplyWarning.CAUTION));
                checks.add(note);
            }
        }
        // Match the protection strength of the selected reference rather than treating all dragonfire setups alike.
        var selected=TieredOutfitterCatalog.find(plan.boss(),plan.method(),plan.shownTier());
        if(selected!=null)for(Item it:selected.profile().inventory())if(it!=null) {
            Family f=SupplyCatalog.family(it.id()).orElse(null);
            if(f!=null && f.role()==Role.ANTIFIRE) {
                // An ordinary antifire is complete protection only behind a dragonfire shield. Accept it when every
                // worn set keeps such a shield and no stronger potion is owned; otherwise require the reference grade.
                String shield=dragonfireShieldInEverySet(plan);
                boolean stronger=SupplySubstitutes.bestOwned(f.primary().id(),remaining).isPresent()
                    || cells.stream().anyMatch(c->packed(c) && SupplySubstitutes.bestOwned(f.primary().id(),Map.of(c.shown().id(),1)).isPresent());
                boolean ordinary=SupplySubstitutes.bestOwned(SupplyCatalog.ANTIFIRE.primary().id(),remaining).isPresent()
                    || cells.stream().anyMatch(c->packed(c) && SupplyCatalog.family(c.shown().id()).map(x->x.role()==Role.ANTIFIRE).orElse(false));
                if(!stronger && ordinary && shield!=null) {
                    releaseMissingProtection(cells,Role.ANTIFIRE);
                    for(Family family:SupplyCatalog.families())if(family.role()==Role.ANTIFIRE)
                        for(var item:family.items())retireShortage(item.name(),shortages,blockers);
                    ensureProtection(cells,remaining,SupplyCatalog.ANTIFIRE,"Dragonfire protection",blockers,shortages,freeToPlay);
                    checks.add("Dragonfire: keep "+shield+" equipped with ordinary antifire. Verify your method's prayer and potion duration.");
                } else ensureProtection(cells,remaining,f,"Dragonfire protection",blockers,shortages,freeToPlay);
                break;
            }
        }
        // Required supplies take slots before food. Switch room stays empty for the equip simulation.
        int reserve=plan.hybridStages().isEmpty()?0:1;
        for(var sw:plan.switches())reserve=Math.max(reserve,sw.freeSlotsNeeded());
        EncounterTripSupplies.reserve(plan,cells,remaining,blockers,checks,shortages,options,reserve,
            context==null?AccountContext.UNKNOWN:context);
        MoleTripSupplies.reserve(plan,cells,remaining,blockers,checks);
        while(empties(cells)<reserve) {
            int at=lastFood(cells);
            if(at<0){blockers.add("Switch space: leave "+reserve+" free inventory slot(s) before leaving");break;}
            var food=cells.get(at).shown();remaining.merge(food.id(),Math.max(1,food.amount()),Integer::sum);
            cells.set(at,new SupplyCell(null,null,SupplyStatus.EMPTY,"Reserved for the equipment switch"));
        }
        MovementSupplies.reserve(plan, evidence, observedContext, cells, remaining, blockers, checks, shortages, reserve);
        boolean moons=MoonSupplies.applies(plan.boss());
        if (moons) MoonSupplies.prepare(plan,observedContext,cells,remaining,reserve,checks,options);
        boolean scorpia = "Scorpia".equals(plan.boss());
        if (scorpia) {
            for (var piece : ScorpiaSupplies.switches(plan.gear(),evidence,observedContext,remaining,empties(cells)-reserve)) {
                cells.set(empty(cells),piece);
                take(remaining,piece.shown().id(),1);
                checks.add(piece.shown().name()+" · "+piece.note());
            }
        }
        int filled=0;
        List<String> leftOut=new ArrayList<>();
        while(!moons) {
            int at=empties(cells)>reserve?empty(cells):unfilledOptional(cells,blockers);
            if(at<0)break;
            // A Wilderness bank can contain only blighted food. Spend surplus after all reservations.
            var food = scorpia && !freeToPlay ? ScorpiaSupplies.food(remaining) : Optional.<SupplyCatalog.Item>empty();
            if (food.isEmpty()) food=SupplySubstitutes.bestFood(remaining,freeToPlay);
            if (food.isEmpty()) break;
            var replaced=cells.get(at);
            if(replaced.status()==SupplyStatus.NOT_OBSERVED && replaced.planned()!=null)leftOut.add(replaced.planned().name());
            var f=food.get();Item one=new Item(f.id(),f.name(),1);take(remaining,f.id(),1);
            cells.set(at,new SupplyCell(one,one,SupplyStatus.STOCKED,"TPT food fill: best remaining owned food; fixed healing preferred"));filled++;
        }
        if(!leftOut.isEmpty())options.add("Not owned, slot used for food: "+String.join(", ",dedupe(leftOut)));
        markMissingEssentials(cells,blockers);
        // Shared survival rule for every boss: pair the primary food with owned karambwans when one max hit warrants it.
        if (!moons) ComboFoodReserve.apply(plan.boss(),cells,remaining,options);
        int used=physical(cells),free=28-used,switchRoom=empties(cells);
        blockers.removeIf(s->s.contains("free inventory slot"));
        if(switchRoom<reserve)blockers.add("Switch space: leave "+reserve+" free inventory slot(s); plan leaves "+switchRoom);
        if(evidence.historicalArchive())for(int i=0;i<cells.size();i++) {
            var c=cells.get(i);if(packed(c) && !c.note().contains("historical"))cells.set(i,new SupplyCell(c.planned(),c.shown(),c.status(),c.note()+" · historical bank memory, not currently withdrawable",c.warning()));
        }
        Map<Integer,Integer> allocated=new HashMap<>();
        for(var g:plan.gear())if(g.shown()!=null && g.status().physicallyOwned())allocated.merge(g.shown().id(),Math.max(1,g.shown().amount()),ItemQuantities::merge);
        for(var c:cells)if(packed(c))allocated.merge(c.shown().id(),Math.max(1,c.shown().amount()),ItemQuantities::merge);
        allocated.forEach((id,count)->{if(count>evidence.combined().getOrDefault(id,0))blockers.add("Inventory allocation: item "+id+" exceeds observed stock ("+count+" planned)");});
        List<SwitchCheck> switches=new ArrayList<>();
        for(var sw:plan.switches())switches.add(new SwitchCheck(sw.label(),sw.verified(),switchRoom>=sw.freeSlotsNeeded(),sw.freeSlotsNeeded()));
        if(facts!=null) {
            List<Item> carried=new ArrayList<>();
            for(var c:cells)if(packed(c) && !BestBankPlanner.routeOnlyItem(plan.boss(),c.shown().id()))carried.add(c.shown()); // OUTFITTER-SWEEP-01
            for(var sw:BestBankPlanner.simulateSwitches(plan.gear(),carried,switchRoom,facts))
                if(sw.verified()&&!sw.fits())
                    blockers.add(sw.label()+" needs "+sw.freeSlotsNeeded()+" free inventory slot(s); plan leaves "+switchRoom);
        }
        for(var sw:switches)if(sw.verified()&&!sw.fits())
            blockers.add(sw.label()+" needs "+sw.freeSlotsNeeded()+" free inventory slot(s); plan leaves "+switchRoom);
        if(filled>0)options.add("Food fill: "+filled+" remaining slot(s) from observed stock; reserved "+reserve+" switch-space slot(s); no trip duration promised");
        options.removeIf(s->s.startsWith(EngineInventory.SUMMARY));options.addAll(EngineInventory.summarize(cells));
        if(!plan.hybridStages().isEmpty()) {
            // The withdrawal grid and preview share this order: real switches first, supplies next, food last.
            Map<Integer,Integer> switchOrder=new LinkedHashMap<>();
            Set<Integer> starting=new HashSet<>();for(Item it:plan.hybridStages().get(0).gear())if(it!=null)starting.add(it.id());
            for(var stage:plan.hybridStages().subList(1,plan.hybridStages().size()))for(int slot:new int[]{4,6,3,0,5,7,1,2,8,9,10}) {
                Item it=stage.gear().get(slot);if(it!=null && !starting.contains(it.id()))switchOrder.putIfAbsent(it.id(),switchOrder.size());
            }
            cells.sort(Comparator.comparingInt(c->layoutOrder(c,switchOrder)));
            for(int i=0;i<cells.size();i++)if(cells.get(i).status()==SupplyStatus.EMPTY)
                cells.set(i,new SupplyCell(null,null,SupplyStatus.EMPTY,"Reserved free space"));
            options.add("Hybrid switches: "+switchOrder.size()+" unique carried items grouped first; protection and runes before food");
        }
        countMissingFood(cells, shortages);
        Verdict verdict=!blockers.isEmpty()?Verdict.NOT_READY:!checks.isEmpty()?Verdict.VERIFY:!shortages.isEmpty()?Verdict.READY_SHORT_SUPPLIES:Verdict.READY;
        return new Plan(plan.boss(),plan.method(),plan.selectedTier(),plan.shownTier(),verdict,plan.gear(),cells,
            dedupe(blockers),dedupe(checks),dedupe(shortages),used,free,switches,plan.trust(),plan.tierResult(),
            plan.candidateSummaries(),plan.upgrades(),options,plan.hybridStages());
    }
    /** Name of the dragonfire shield worn in every set (all hybrid phases), or null when any set lacks one. */
    private static String dragonfireShieldInEverySet(Plan plan) {
        List<Item> shields=new ArrayList<>();
        if(plan.hybridStages().isEmpty()) {
            var c=plan.gear().get(6);
            shields.add(c.shown()!=null && c.status().physicallyOwned()?c.shown():null);
        } else for(var stage:plan.hybridStages())shields.add(stage.gear().get(6));
        String name=null;
        for(Item s:shields) {
            if(s==null || s.name()==null)return null;
            String n=s.name().toLowerCase(Locale.ROOT);
            if(!(n.contains("anti-dragon shield")||n.contains("dragonfire shield")||n.contains("dragonfire ward")||n.contains("wyvern shield")))return null;
            name=s.name();
        }
        return name;
    }
    private static void releaseMissingProtection(List<SupplyCell> cells,Role role) {
        for(int i=0;i<cells.size();i++) {
            SupplyCell cell=cells.get(i);
            if(!packed(cell) && cell.planned()!=null
                && SupplyCatalog.family(cell.planned().id()).map(f->f.role()==role).orElse(false))
                cells.set(i,new SupplyCell(null,null,SupplyStatus.EMPTY,""));
        }
    }

    private static boolean hasProtection(List<SupplyCell> cells,Family required) {
        return cells.stream().anyMatch(c->packed(c)
            && SupplySubstitutes.bestOwned(required.primary().id(),Map.of(c.shown().id(),1)).isPresent());
    }

    private static void ensureProtection(List<SupplyCell> cells,Map<Integer,Integer> remaining,Family required,String label,
                                         List<String> blockers,List<String> shortages,boolean freeToPlay) {
        // Only protection that is at least the required family is accepted. A poison cure is not venom immunity.
        if(hasProtection(cells,required))return;
        var best=SupplySubstitutes.bestOwned(required.primary().id(),remaining,freeToPlay);
        int at=empty(cells);
        if(at<0 && best.isPresent())for(int i=27;i>=0;i--) {
            var c=cells.get(i);Family f=c.shown()==null?null:SupplyCatalog.consumable(c.shown().id()).orElse(null);
            if(packed(c) && f!=null && f.role()==Role.FOOD && !f.potion()) {at=i;remaining.merge(c.shown().id(),Math.max(1,c.shown().amount()),Integer::sum);break;}
        }
        if (at < 0) {
            if (best.isEmpty()) {
                blockers.add(label + ": no usable owned " + required.name() + " or stronger protection observed");
                shortages.add(label + " not observed");
            } else blockers.add(label + ": no inventory slot; remove optional supplies before leaving");
            return;
        }
        if(best.isPresent()) {
            var item=best.get().item();take(remaining,item.id(),1);Item planned=new Item(required.primary().id(),required.primary().name(),1);
            cells.set(at,new SupplyCell(planned,new Item(item.id(),item.name(),1),SupplyStatus.STOCKED,label+": owned same-or-stronger protection"));
        } else {
            var item=required.primary();Item placeholder=new Item(item.id(),item.name(),1);
            cells.set(at,new SupplyCell(placeholder,null,SupplyStatus.NOT_OBSERVED,label+" required by the boss's sourced loadouts"));
            blockers.add(label+": no usable owned "+required.name()+" or stronger protection observed");shortages.add(label+" not observed");
        }
    }
    /** The shortage remains visible in plan details when food uses a missing optional supply's cell. */
    static int unfilledOptional(List<SupplyCell> cells) { return unfilledOptional(cells,List.of()); }

    /**
     * A planned item that is not owned and not essential gives its slot to owned food (agreed Outfitter display: no
     * unexplained blank squares). Missing food and boosts go first, then other optional extras such as teleports.
     * An item a readiness blocker names, or one already carrying a warning, keeps its reference position.
     */
    static int unfilledOptional(List<SupplyCell> cells,List<String> blockers) {
        int other=-1;
        for(int i=0;i<cells.size();i++) {
            SupplyCell cell=cells.get(i);
            if(cell.status()!=SupplyStatus.NOT_OBSERVED || cell.planned()==null)continue;
            Family family=SupplyCatalog.family(cell.planned().id()).orElse(null);
            if(family!=null && (family.role()==Role.FOOD || family.role()==Role.BOOST))return i;
            if(other<0 && cell.warning()==SupplyWarning.NONE && !essential(cell,blockers))other=i;
        }
        return other;
    }

    private static boolean essential(SupplyCell cell,List<String> blockers) {
        String name=cell.planned().name();
        if(name==null || name.isBlank())return false;
        String lower=name.toLowerCase(Locale.ROOT);
        for(String b:blockers)if(b.toLowerCase(Locale.ROOT).contains(lower))return true;
        return false;
    }

    /** A missing item that a readiness blocker depends on shows an explicit significant warning in its slot. */
    private static void markMissingEssentials(List<SupplyCell> cells,List<String> blockers) {
        for(int i=0;i<cells.size();i++) {
            SupplyCell c=cells.get(i);
            if(c.status()!=SupplyStatus.NOT_OBSERVED || c.planned()==null || c.warning()!=SupplyWarning.NONE || !essential(c,blockers))continue;
            String lower=c.planned().name().toLowerCase(Locale.ROOT);
            String reason=blockers.stream().filter(b->b.toLowerCase(Locale.ROOT).contains(lower)).findFirst().orElse("");
            cells.set(i,new SupplyCell(c.planned(),c.shown(),c.status(),"Essential: "+reason,SupplyWarning.SIGNIFICANT));
        }
    }

    // Recount after substitutions, before identical shortage messages are collapsed.
    static void countMissingFood(List<SupplyCell> cells, List<String> shortages) {
        Map<String,Integer> missing = new LinkedHashMap<>();
        for (SupplyCell cell : cells) {
            Item food = cell.planned();
            if (food == null || cell.status() != SupplyStatus.NOT_OBSERVED || food.amount() != 1) continue;
            if (SupplyCatalog.family(food.id()).filter(f -> f.role() == Role.FOOD && !f.potion()).isPresent()
                    && SupplyCatalog.item(food.id()).filter(i -> !i.stackable()).isPresent())
                missing.merge(food.name(), 1, Integer::sum);
        }
        missing.forEach((name, count) -> {
            shortages.removeIf(line -> line.equals(name + " not observed"));
            shortages.add(name + ": bring " + count + " more");
        });
    }

    private static int empty(List<SupplyCell> cells){for(int i=0;i<cells.size();i++)if(cells.get(i).status()==SupplyStatus.EMPTY)return i;return -1;}
    private static int empties(List<SupplyCell> cells){int n=0;for(var c:cells)if(c.status()==SupplyStatus.EMPTY)n++;return n;}
    private static int layoutOrder(SupplyCell c,Map<Integer,Integer> switches){
        Item item=c.shown()!=null?c.shown():c.planned();
        if(c.status()==SupplyStatus.EMPTY)return 1000;
        if(item!=null && switches.containsKey(item.id()))return switches.get(item.id());
        if(c.status()==SupplyStatus.SWITCH_NOT_OBSERVED)return 90;
        Family f=item==null?null:SupplyCatalog.family(item.id()).orElse(null);
        if(f==null)return 500;
        return gg.feral.burrow.Java11Compat.on(f.role(), __sel49 -> { switch (__sel49) {
case ANTIPOISON: case ANTIFIRE: case TELEPORT: return 100;
case RUNES: return 200;
case PRAYER: case BOOST: return 300;
case FOOD: return 700;
default: return 500;
} });
    }
    private static int lastFood(List<SupplyCell> cells){
        for(int i=cells.size()-1;i>=0;i--){var c=cells.get(i);Family f=c.shown()==null?null:SupplyCatalog.consumable(c.shown().id()).orElse(null);
            if(packed(c) && f!=null && f.role()==Role.FOOD && !f.potion())return i;}
        return -1;
    }
    private static int physical(List<SupplyCell> cells){return (int)cells.stream().filter(LoadoutInventory::packed).count();}
    private static List<String> dedupe(List<String> in){return new ArrayList<>(new LinkedHashSet<>(in));}
    static void retireShortage(String name,List<String> shortages,List<String> blockers) {
        shortages.removeIf(s->s.startsWith(name+" not observed")||s.startsWith(name+":"));
        blockers.removeIf(s->s.equals("Essential supply: "+name+" not observed"));
    }
}
