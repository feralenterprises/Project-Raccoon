package gg.feral.burrow.core;

import gg.feral.burrow.core.BestBankPlanner.GearCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyCell;
import gg.feral.burrow.core.BestBankPlanner.SupplyStatus;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import gg.feral.burrow.inventory.EncounterSupplyProfile;
import gg.feral.burrow.inventory.InventoryPlanner;
import gg.feral.burrow.inventory.InventoryPlanner.Evidence;
import gg.feral.burrow.inventory.SupplyCatalog;
import gg.feral.burrow.inventory.SupplyNeed;
import gg.feral.burrow.inventory.Wave1SupplyProfiles;
import java.util.*;

/**
 * TPT-INVENTORY-W01: connects the pure {@link InventoryPlanner} to the Best in Bank plan.
 *
 * <p>Engine-only Wave 1 methods get an inventory built from observed stock (after the worn setup has been allocated)
 * instead of only a route item. Planner cells are written into the plan's EMPTY inventory positions using the
 * existing {@link SupplyStatus} vocabulary, so the Outfitter grid and the Bank O withdrawal layout consume them
 * unchanged: historical or stale evidence still yields no withdrawable Bank O slot, and an unknown trip quantity is
 * still never requested from the bank. Catalog (Wiki) inventories are not changed; they only receive a summary.
 */
final class EngineInventory {
    private EngineInventory() {}
    static final String PREFIX="Inventory: ";
    static final String SUMMARY="Inventory summary: ";

    static boolean applies(String boss,String method) {
        return !MoonSupplies.applies(boss) && (Wave1SupplyProfiles.covers(boss,method) || EngineStyleMethods.isEngineOnly(boss,method));
    }

    /** TPT-INVENTORY-W07: the researched Wave 1 profile when there is one, else the generic bank-built profile. */
    static Optional<EncounterSupplyProfile> profileFor(String boss,String method,Map<Integer,Integer> spellRunes,String spell) {
        var wave1=Wave1SupplyProfiles.find(boss,method,spellRunes,spell);
        if(wave1.isPresent() || !EngineStyleMethods.isEngineOnly(boss,method)) return wave1;
        var sel=TieredOutfitterCatalog.find(boss,method,TieredOutfitterCatalog.Tier.RECOMMENDED);
        String style=sel==null?TieredOutfitterCatalog.style(boss,method):sel.profile().style();
        return Optional.of(gg.feral.burrow.inventory.EngineSupplyProfiles.generic(boss,method,style,bossPacks(boss),
            spellRunes,spell,sel==null?null:sel.provenance(),EncounterProtectionRules.venom(boss)));
    }

    /** Supply families any of the boss's reviewed Wiki plans packs (every method and tier). */
    static Set<SupplyCatalog.Family> bossPacks(String boss) {
        Set<SupplyCatalog.Family> out=new LinkedHashSet<>();
        for(String m:TieredOutfitterCatalog.baseMethods(boss))
            for(var t:TieredOutfitterCatalog.Tier.values()) {
                var sel=TieredOutfitterCatalog.findBase(boss,m,t);
                if(sel==null || sel.profile().inventory()==null) continue;
                for(Item it:sel.profile().inventory()) if(it!=null) SupplyCatalog.family(it.id()).ifPresent(out::add);
            }
        return out;
    }

    static Evidence evidence(BankEvidence ev) {
        if(ev==null) return Evidence.NONE;
        if(ev.historicalArchive()) return ev.stale()?Evidence.HISTORICAL_STALE:Evidence.HISTORICAL;
        return ev.stale()?Evidence.LIVE_STALE:Evidence.LIVE;
    }

    /**
     * Fills the EMPTY positions of {@code inv} for an engine-only Wave 1 method. {@code remaining} is the plan's
     * unallocated stock and is reduced by everything packed, so nothing is allocated twice.
     */
    static InventoryPlanner.Plan fill(String boss,String method,FeralGearLabBestBank.Selection sel,List<GearCell> gear,
                                      List<SupplyCell> inv,Map<Integer,Integer> remaining,BankEvidence evidence,
                                      List<String> checks,List<String> shortages,List<String> options) {
        Map<Integer,Integer> spellRunes=Map.of();
        String spell=sel==null?null:sel.spellName();
        if(spell!=null) {
            var costs=RexSpellCosts.required(spell,sel.at(4)==null?null:sel.at(4).name(),sel.at(6)==null?null:sel.at(6).name());
            if(costs==null) checks.add(PREFIX+"rune costs for "+spell+" are not mapped; verify the spellbook and runes");
            else spellRunes=costs;
            for(int id:spellRunes.keySet()) if(SupplyCatalog.rune(id).isEmpty())
                checks.add(PREFIX+"rune "+id+" for "+spell+" is not in the supply catalogue; verify it");
        }
        EncounterSupplyProfile profile=profileFor(boss,method,spellRunes,spell).orElseThrow();
        Set<Integer> worn=new HashSet<>();
        for(GearCell c:gear) if(c.shown()!=null && c.status().physicallyOwned()) worn.add(c.shown().id());
        List<Integer> open=new ArrayList<>();
        for(int i=0;i<inv.size();i++) if(inv.get(i).status()==SupplyStatus.EMPTY) open.add(i);
        Map<Integer,Integer> positive=new HashMap<>();
        remaining.forEach((k,v)->{ if(k>0 && v>0) positive.put(k,v); });
        var stock=new InventoryPlanner.Stock(positive,worn,evidence(evidence),evidence==null?0L:evidence.observedAtMillis());
        var plan=InventoryPlanner.plan(profile,stock,open.size());
        for(int c=0;c<plan.cells().size();c++) {
            var cell=plan.cells().get(c);
            if(cell==null) continue;
            var line=plan.lines().get(cell.line());
            var primary=line.need().planned().primary();
            Item planned=new Item(primary.id(),primary.name(),cell.placeholder()?Math.max(1,line.desired()):cell.quantity());
            int at=open.get(c);
            if(cell.placeholder()) {
                inv.set(at,new SupplyCell(planned,planned,SupplyStatus.NOT_OBSERVED,shortNote(line,cell.itemId())));
                continue;
            }
            Item shown=new Item(cell.itemId(),cell.name(),cell.quantity());
            inv.set(at,new SupplyCell(planned,shown,status(line,cell.itemId()),shortNote(line,cell.itemId())));
        }
        for(var line:plan.lines()) for(var p:line.packs())
            remaining.computeIfPresent(p.itemId(),(k,v)->v-p.quantity()>0?v-p.quantity():null);
        // Existing route vocabulary kept for continuity with C05 checks.
        if(Wave1SupplyProfiles.DK.equals(boss) && Wave1SupplyProfiles.covers(boss,method))
            checks.add("Dagannoth Kings route: verify Waterbirth doors; solo door route uses a pet rock and rune thrownaxe special (40 Ranged), or verify a helper / 85 Agility shortcut");
        for(String w:plan.warnings()) checks.add(PREFIX+w);
        for(var line:plan.lines()) {
            if(!line.need().required()) continue; // optional extras are described in the line text only
            switch (line.status()) {
case MISSING: case NO_SPACE: shortages.add(line.need().label()+" not observed"+(line.status()==InventoryPlanner.Status.NO_SPACE?" (no inventory space)":"")); break;
case PARTIAL: shortages.add(line.need().label()+": "+line.packedUnits()+" of "+line.need().quantity().text()); break;
default: {} break;
}
        }
        // The status panel prints every option line, so keep this short: totals, the scope note and the sources.
        // Per-item explanations (different supply, lower dose, provenance, historical) are on each cell's hover note.
        if(!plan.summary().isEmpty()) options.add(SUMMARY+String.join(" | ",plan.summary()));
        if(!profile.notes().isEmpty()) options.add(profile.notes().get(0));
        options.add(sourcesLine(profile));
        return plan;
    }

    /** Per-cell status: a full-dose planned item in a lower-dose or mixed line is still simply STOCKED. */
    private static SupplyStatus status(InventoryPlanner.Line line,int itemId) {
        if(line.need().role()==SupplyCatalog.Role.ACCESS && itemId==SupplyCatalog.RUNE_THROWNAXE.primary().id())
            return SupplyStatus.SWITCH_OWNED; // wielded for its special at the doors (C05 behaviour)
        if(line.status()==InventoryPlanner.Status.PARTIAL) return SupplyStatus.SHORT;
        if(line.status()==InventoryPlanner.Status.QUANTITY_UNKNOWN) return SupplyStatus.QUANTITY_UNSPECIFIED;
        var planned=line.need().planned();
        var item=SupplyCatalog.item(itemId);
        if(planned.contains(itemId) && item.isPresent() && item.get().doses()>0 && item.get().doses()<planned.primary().doses())
            return SupplyStatus.LOWER_DOSE;
        return SupplyStatus.STOCKED;
    }

    /** "Inventory sources: OSRS Wiki Dagannoth Kings/Strategies, Spinolyp, ... (consulted 2026-11-06)". */
    static String sourcesLine(EncounterSupplyProfile profile) {
        List<String> pages=new ArrayList<>();
        for(String s:profile.sources()) {
            String url=s.contains(" (")?s.substring(0,s.indexOf(" (")):s;
            String page=url.startsWith(SupplyCatalog.WIKI)?url.substring(SupplyCatalog.WIKI.length()):url;
            pages.add(page.replace('_',' ').replace("%27","'").replace("%2B","+"));
        }
        return "Inventory sources: OSRS Wiki "+String.join(", ",pages)+" (consulted "+SupplyCatalog.CONSULTED+")";
    }

    /** Full per-line explanations for a plan (plan details, logs and tests; not printed in the status panel). */
    static List<String> details(InventoryPlanner.Plan plan) {
        List<String> out=new ArrayList<>();
        for(var line:plan.lines()) out.add(PREFIX+line.detail());
        return out;
    }

    /** Per-cell note: what THIS item is relative to the planned supply, then the line's provenance. */
    private static String shortNote(InventoryPlanner.Line line,int itemId) {
        var plannedFamily=line.need().planned();
        var item=SupplyCatalog.item(itemId);
        String what;
        if(line.status()==InventoryPlanner.Status.ROUTE_ALTERNATIVE)
            what="Not observed · solo route item; alternatives: "+String.join("; ",line.need().alternatives());
        else if(line.status()==InventoryPlanner.Status.MISSING || line.status()==InventoryPlanner.Status.NO_SPACE)
            what=line.status().label;
        else if(line.status()==InventoryPlanner.Status.QUANTITY_UNKNOWN)
            what="Observed stack shown (trip quantity unknown); Bank O does not withdraw it";
        else if(plannedFamily.contains(itemId))
            what=item.isPresent() && item.get().doses()>0 && item.get().doses()<plannedFamily.primary().doses()
                ?"Lower dose ("+item.get().doses()+" of "+plannedFamily.primary().doses()+")":"Planned item observed";
        else {
            var fam=SupplyCatalog.family(itemId);
            what="Different supply for "+plannedFamily.name()+(fam.isPresent()?": "+fam.get().effect():"");
        }
        if(line.status()==InventoryPlanner.Status.PARTIAL) what+=" · line short ("+line.packedUnits()+" of "+line.need().quantity().text()+")";
        return what+" · "+provenance(line);
    }

    private static String provenance(InventoryPlanner.Line line) {
        String prov=gg.feral.burrow.Java11Compat.on(line.need().provenance(), __sel33 -> { switch (__sel33) {
case WIKI_EXACT: return "Wiki count";
case WIKI_RANGE: return "Wiki range";
case WIKI_ITEM_ONLY: return "Wiki item";
case BORROWED: return "count borrowed from a sourced plan";
case TPT_SUGGESTION: return "TPT suggestion";
case UNKNOWN: return "trip quantity unknown";
default: throw new IncompatibleClassChangeError();
} });
        String hist=line.packedUnits()>0 && line.detail().contains("historical bank memory")
            ?" · historical bank memory, not currently withdrawable":"";
        return prov+hist;
    }

    /** Dose and healing totals for any plan's packed inventory (catalog plans included). */
    static List<String> summarize(List<SupplyCell> inv) {
        Map<SupplyCatalog.Role,int[]> totals=new EnumMap<>(SupplyCatalog.Role.class);
        for(SupplyCell c:inv) {
            if(c.shown()==null || c.shown().id()<=0) continue;
            switch (c.status()) {
case STOCKED: case LOWER_DOSE: case SHORT: {} break;
default: { continue; }
}
            var item=SupplyCatalog.item(c.shown().id());
            var fam=SupplyCatalog.family(c.shown().id());
            if(item.isEmpty() || fam.isEmpty()) continue;
            var role=fam.get().role();
            if(role!=SupplyCatalog.Role.FOOD && role!=SupplyCatalog.Role.PRAYER && role!=SupplyCatalog.Role.ANTIPOISON) continue;
            int n=Math.max(1,c.shown().amount());
            int[] t=totals.computeIfAbsent(role,r->new int[3]);
            t[0]+=n; t[1]+=item.get().doses()*n; if(item.get().heal()>0) t[2]+=item.get().heal()*n;
        }
        List<String> parts=new ArrayList<>();
        totals.forEach((role,t)->parts.add(role.label+": "+t[0]+" item"+(t[0]==1?"":"s")
            +(t[1]>0?" · "+t[1]+" doses":"")+(t[2]>0?" · "+t[2]+" HP from fixed-heal food":"")));
        return parts.isEmpty()?List.of():List.of(SUMMARY+String.join(" | ",parts));
    }

    /** Wave 1 bosses whose catalog plans receive the summary lines. */
    static boolean wave1(String boss) {
        return "General Graardor".equals(boss) || "Kree'arra".equals(boss) || "Dagannoth Kings".equals(boss);
    }

    /** Exposed for the coverage matrix. */
    static Optional<EncounterSupplyProfile> profile(String boss,String method) {
        return profileFor(boss,method,Map.of(),null);
    }
}
