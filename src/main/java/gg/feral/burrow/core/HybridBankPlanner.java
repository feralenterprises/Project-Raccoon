package gg.feral.burrow.core;

import java.util.*;
import gg.feral.burrow.core.BestBankPlanner.*;
import gg.feral.burrow.core.HybridRosters.*;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.*;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.calc.SlotLock;
import gg.feral.burrow.gearlab.data.Slot;
import gg.feral.burrow.bib.SlayerTask;

/** The existing equipment engine, applied to small phase switches around one shared base set. */
final class HybridBankPlanner {
    private HybridBankPlanner() {}
    // Keep weapon/ammo/offhand-only switches when adding body/legs improves DPS by less than 10%.
    static final double COMPACT_DAMAGE_RATIO=0.90;
    private static final Set<Integer> CORE_SWITCH_SLOTS=Set.of(3,4,6);
    private static final Set<String> BLOOD_HEALING=Set.of("General Graardor","Kree'arra","Commander Zilyana","K'ril Tsutsaroth");
    private static final class Phase {
	private final Stage stage;
	private final FeralGearLabBestBank.Selection selection;
	public Phase(Stage stage, FeralGearLabBestBank.Selection selection) {
		this.stage = stage;
		this.selection = selection;
	}
	public Stage stage() { return stage; }
	public FeralGearLabBestBank.Selection selection() { return selection; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Phase)) return false;
		Phase o = (Phase) other;
		return java.util.Objects.equals(stage, o.stage) && java.util.Objects.equals(selection, o.selection);
	}
	@Override public int hashCode() { return java.util.Objects.hash(stage, selection); }
	@Override public String toString() { return "Phase[" + "stage=" + stage + ", " + "selection=" + selection + "]"; }
}

    static Plan plan(Roster r,String method,Tier tier,BankEvidence evidence,AccountContext ctx,ItemFacts facts,SlayerTask task,
                     Map<Integer,String> names,OwnedGearStats.Focus focus,AttackType attackType,CombatAssumptions assumptions) {
        return build(r,method,tier,evidence,ctx,facts,task,names,focus,attackType,assumptions,null);
    }
    private static Plan build(Roster r,String method,Tier tier,BankEvidence evidence,AccountContext ctx,ItemFacts facts,SlayerTask task,
                     Map<Integer,String> names,OwnedGearStats.Focus focus,AttackType attackType,CombatAssumptions assumptions,Joint fixed) {
        if(tier!=Tier.RECOMMENDED)throw new IllegalArgumentException("No supported hybrid tier");
        int minCasts = BossSupplyBudget.MIN_ATTACKS;
        Map<Integer,Integer> remaining=new HashMap<>(evidence.combined());
        List<String> blockers=new ArrayList<>(),checks=new ArrayList<>(),shortages=new ArrayList<>(),upgrades=new ArrayList<>(),options=new ArrayList<>();
        EncounterAccess.review(r.boss(),method,ctx,task,blockers,checks);
        r.levels().forEach((skill,level)->gate(ctx.level(skill,level),level+" "+skill,blockers,checks));
        for(String q:r.quests())gate(ctx.quest(q),q,blockers,checks);
        checks.add("Verify spellbook, loaded weapon charges and the supply budget before leaving.");
        if(!evidence.carriedObserved())checks.add("Worn and inventory containers were not observed; only bank stock is available.");
        if(evidence.historicalArchive())checks.add("Historical bank memory: planning only; reopen the bank before withdrawing.");
        var joint=fixed==null?jointSearch(r,method,evidence,ctx,facts,names,focus,task,attackType,assumptions):fixed;
        options.addAll(joint.notes());
        List<Phase> phases=new ArrayList<>();
        List<Stage> stages=new ArrayList<>();
        for(int n=0;n<r.stages().size();n++) {
            Stage ref=r.stages().get(n);
            Profile profile=new Profile(r.boss(),method,ref.style().label(),r.source(),ref.gear(),r.profile(method).inventory(),r.notes());
            Map<Slot,SlotLock> mandatory=mechanicLocks(r,ref,method);
            if(r.boss().equals("Zulrah") && !usableHeld(2550,evidence.combined(),ctx)) {
                for(int id:new int[]{20657,20655})if(usableHeld(id,evidence.combined(),ctx)) {
                    mandatory.put(Slot.RING,SlotLock.item(id));
                    checks.add("Ring of suffering: verify the enabled recoil effect and stored charges.");break;
                }
            }
            FeralGearLabBestBank.Selection selected;
            Map<Slot,SlotLock> availableLocks=new EnumMap<>(Slot.class);
            mandatory.forEach((slot,lock)-> {
                var item=TptOptimizerBridge.catalogEntryFor(lock.getItemId());
                boolean held=usableHeld(lock.getItemId(),evidence.combined(),ctx) || item!=null && item.getVariants()!=null &&
                    item.getVariants().stream().anyMatch(id->usableHeld(id,evidence.combined(),ctx));
                if(held)availableLocks.put(slot,lock);
            });
            selected=joint.selections().get(n);
            // Titans need +70 Magic accuracy. Relax only head/cape if the smaller switch cannot meet it.
            if(n>0 && r.boss().equals("Royal Titans") && ref.style()==CombatStyle.MAGIC && magicAttack(selected)<70) {
                Map<Slot,SlotLock> elemental=sharedLocks(stages.get(0).gear(),true);
                elemental.remove(Slot.HEAD);elemental.remove(Slot.CAPE);elemental.putAll(availableLocks);
                var sufficient=search(r,ref,profile,evidence,ctx,names,focus,task,attackType,assumptions,elemental);
                if(sufficient.ok() && magicAttack(sufficient)>=70)selected=sufficient;
            }
            BossSupplyBudget.reviewAmmo(selected, ref.label() + ": ", blockers);
            List<Item> gear=new ArrayList<>();
            for(int slot=0;slot<11;slot++) {
                var pick=selected.at(slot);
                gear.add(pick==null?null:new Item(pick.itemId(),pick.name(),pick.quantity()));
            }
            if(!selected.ok() || gear.get(4)==null || selected.damagePerSecond()<=0) {
                blockers.add(ref.label()+" phase: no usable owned "+ref.style().label()+" weapon/ammo setup · "+selected.failure());
                Item required=ref.gear().get(4);
                if(required!=null && !usableHeld(required.id(),evidence.combined(),ctx))
                    blockers.add("Switch "+required.name()+" not observed or not usable; select a usable "+ref.style().label()+" alternative");
            }
            boolean mechanicsMet=true;
            for(var lock:mandatory.entrySet())if(lock.getValue().getKind()==SlotLock.Kind.ITEM) {
                int slot=lock.getKey().ordinal(),id=lock.getValue().getItemId();
                var actual=gear.get(slot)==null?null:TptOptimizerBridge.catalogEntryFor(gear.get(slot).id());
                if(actual==null || actual.getId()!=id) {
                    mechanicsMet=false;
                    Item refItem=ref.gear().get(slot);
                    blockers.add(ref.label()+": essential "+(refItem==null?"item "+id:refItem.name())+" not observed or not usable");
                }
            }
            checks.addAll(selected.checks().stream().map(s->ref.label()+": "+s).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)));
            String when=mechanicsMet?phaseInstruction(r,ref,gear,selected):"Phase unavailable: required mechanic equipment is missing or unusable. Resolve the named blocker first.";
            Stage stage=new Stage(ref.label(),ref.style(),when,gear);
            stages.add(stage);phases.add(new Phase(stage,selected));
            options.add(ref.label()+": "+selected.summary());
            String weaponChoice=FeralGearLabBestBank.weaponChoiceLine(selected);
            if(weaponChoice!=null)options.add(ref.label()+": "+weaponChoice);
            if(selected.notes()!=null)for(String note:selected.notes())
                if(note.startsWith("Weapon unavailable: ") || note.startsWith(gg.feral.burrow.gearlab.calc.EncounterObjective.COMPARISON))options.add(ref.label()+": "+note);
            if(n>0) {
                int changed=0;
                for(int slot=0;slot<11;slot++)if(!sameId(gear.get(slot),stages.get(0).gear().get(slot)))changed++;
                options.add(ref.label()+": "+changed+" changed equipment slot(s); remaining gear is shared");
            }
        }
        if(joint.blocked()!=null)blockers.add(joint.blocked());
        // One physical item union; all phases use the same stack quantity for a shared ammo id.
        Map<Integer,Integer> union=new LinkedHashMap<>();
        for(Stage s:stages)for(Item i:s.gear())if(i!=null)union.merge(i.id(),i.amount(),Math::max);
        for(int n=0;n<stages.size();n++) {
            Stage s=stages.get(n);List<Item> gear=new ArrayList<>();
            for(Item i:s.gear())gear.add(i==null?null:new Item(i.id(),i.name(),union.get(i.id())));
            stages.set(n,new Stage(s.label(),s.style(),s.when(),gear));
        }
        union.forEach((id,quantity)-> {
            int available=remaining.getOrDefault(id,0);
            if(quantity>available)blockers.add("Equipment quantity exceeds observed stock: item "+id);
            remaining.computeIfPresent(id,(k,v)->v>quantity?v-quantity:null);
        });
        List<GearCell> worn=new ArrayList<>();
        for(int slot=0;slot<11;slot++) {
            Item ref=r.stages().get(0).gear().get(slot),pick=stages.get(0).gear().get(slot);
            var requirement=pick==null?null:BestBankPlanner.requirement(pick.id(),pick.id(),ctx);
            GearStatus status=pick==null?(ref==null?GearStatus.EMPTY:GearStatus.OPTIONAL_MISSING):
                requirement.status()!=null?requirement.status():ref!=null && ref.id()==pick.id()?GearStatus.OWNED:GearStatus.OWNED_SUBSTITUTE;
            worn.add(new GearCell(ref,pick,status,pick==null?"No item selected for the shared base set":"Feral Gear Lab phase pick"));
        }
        List<SupplyCell> inv=new ArrayList<>();
        Map<Integer,Item> switchItems=new LinkedHashMap<>();
        for(Item i:HybridRosters.switches(stages))switchItems.put(i.id(),i);
        for(Item ref:HybridRosters.switches(r.stages())) {
            Item pick=null;boolean missingWeapon=false;
            for(int n=1;n<r.stages().size();n++)for(int slot=0;slot<11;slot++) {
                Item source=r.stages().get(n).gear().get(slot),selected=stages.get(n).gear().get(slot);
                if(source!=null && source.id()==ref.id()) {
                    if(selected!=null && switchItems.containsKey(selected.id()))pick=selected;
                    if(slot==4 && selected==null)missingWeapon=true;
                }
            }
            if(pick!=null) {
                switchItems.remove(pick.id());
                inv.add(new SupplyCell(ref,pick,SupplyStatus.SWITCH_OWNED,"Owned compact switch; see phase guide"));
            } else inv.add(new SupplyCell(ref,null,missingWeapon?SupplyStatus.SWITCH_NOT_OBSERVED:SupplyStatus.EMPTY,
                missingWeapon?"Phase weapon not observed or not usable":"Shared base gear; this reference switch is not needed"));
        }
        List<Item> supplies=new ArrayList<>(r.supplies());
        // Remove obsolete reference spell stacks; retain only costs for spells actually selected.
        Map<Integer,Integer> runeBudget=new TreeMap<>(),oneCast=new TreeMap<>();
        for(Phase phase:phases)if(phase.selection().spellName()!=null) {
            Item weapon=phase.stage().gear().get(4),shield=phase.stage().gear().get(6);
            var costs=RexSpellCosts.required(phase.selection().spellName(),weapon==null?null:weapon.name(),shield==null?null:shield.name());
            if(costs==null)checks.add(phase.stage().label()+": selected spell rune costs are unmapped; verify supplies");
            else for(var entry:costs.entrySet()) {
                runeBudget.merge(entry.getKey(),entry.getValue()*minCasts,Integer::sum);
                oneCast.merge(entry.getKey(),entry.getValue(),Math::max);
            }
            checks.add(phase.stage().label()+": "+phase.selection().spellName()+"; rune budget is " + minCasts + " casts for this phase, not a measured trip or kill guarantee");
        }
        supplies.removeIf(i->gg.feral.burrow.inventory.SupplyCatalog.rune(i.id()).isPresent());
        runeBudget.forEach((id,count)->supplies.add(new Item(id,RexSpellCosts.name(id),count)));
        if(r.boss().equals("Zulrah") && !oneCast.isEmpty()) {
            var pouch=ctx.runePouch();
            var allocation=SpellRuneAllocation.allocate(oneCast,minCasts,remaining,pouch.usable(evidence)?pouch.runes():Map.of());
            if (allocation.casts() < minCasts)
                blockers.add("Selected spell: " + allocation.casts() + " / " + minCasts + " minimum casts available");
            if(allocation.casts()>0) {
                supplies.removeIf(i->runeBudget.containsKey(i.id()));
                allocation.loose().forEach((id,count)->supplies.add(new Item(id,RexSpellCosts.name(id),count)));
                if(!allocation.pouch().isEmpty()) {
                    Item item=new Item(pouch.itemId(),RunePouchEvidence.label(pouch.itemId()),1);
                    place(inv,new SupplyCell(item,item,SupplyStatus.STOCKED,
                        "Carried pouch: observed rune contents cover selected spell; not loose bank stock"),blockers);
                    remaining.computeIfPresent(pouch.itemId(),(id,count)->count>1?count-1:null);
                    options.add("Selected spell uses observed carried pouch runes: "+allocation.pouch());
                }

                options.add("Selected spell allocation: "+allocation.casts()+" casts; actual loose rune stacks and one carried pouch only");
            }
        }
        boolean guthanIncomplete=method.contains("Guthan") && blockers.stream().anyMatch(s->s.contains("Guthan"));
        if(guthanIncomplete) {
            blockers.add("Guthan set incomplete; healing method requires all four pieces");
            if("Dagannoth Kings".equals(r.boss()))
                options.add("No full Guthan set: this method's Entry or Optimal tier, or Rex · Melee/Ranged (engine-only), "
                    +"plans Rex without Guthan healing; sustain is not equivalent");
        }
        supplies.sort(Comparator.comparingInt(i->gg.feral.burrow.inventory.SupplyCatalog.family(i.id())
            .map(f->f.role()==gg.feral.burrow.inventory.SupplyCatalog.Role.FOOD?1:0).orElse(0)));
        for(Item ref:supplies) {
            if(r.boss().equals("Zulrah") && gg.feral.burrow.inventory.SupplyCatalog.family(ref.id())
                .map(f->f.role()==gg.feral.burrow.inventory.SupplyCatalog.Role.ANTIPOISON).orElse(false))continue;
            if(ref.id()==2550 && (union.containsKey(20657) || union.containsKey(20655))) {
                place(inv,new SupplyCell(ref,null,SupplyStatus.EMPTY,"Recoil covered by suffering; verify stored charges"),blockers);continue;
            }
            Item pick=null;SupplyStatus status=SupplyStatus.STOCKED;String note="Observed supply";
            for(int id:DoseFamilies.candidates(ref.id()))if(remaining.getOrDefault(id,0)>0) {
                int amount=Math.min(ref.amount(),remaining.get(id));
                pick=new Item(id,id==ref.id()?ref.name():ref.name().replaceAll("\\(\\d\\)","("+DoseFamilies.doses(id)+")"),amount);
                remaining.put(id,remaining.get(id)-amount);
                if(id!=ref.id()){status=SupplyStatus.LOWER_DOSE;note="Lower dose: verify supply duration";shortages.add(ref.name()+": lower dose");}
                else if(amount<ref.amount()){status=SupplyStatus.SHORT;shortages.add(ref.name()+": "+amount+" of "+ref.amount());}
                break;
            }
            if(pick==null) {
                var sub=gg.feral.burrow.inventory.SupplySubstitutes.find(ref.id(),remaining,ref.amount());
                if(sub.isPresent()) {
                    var alt=sub.get();pick=new Item(alt.item().id(),alt.item().name(),ref.amount());
                    remaining.put(pick.id(),remaining.getOrDefault(pick.id(),0)-pick.amount());note=alt.note();
                    if(!alt.equivalent())shortages.add(ref.name()+": using "+pick.name());
                } else {
                    status=SupplyStatus.NOT_OBSERVED;note="Not observed";shortages.add(ref.name()+" not observed");
                    if(ref.name().toLowerCase(Locale.ROOT).contains("rune") || ref.id()==12913 && !r.boss().equals("Zulrah") || ref.id()==954 || ref.id()==952)
                        blockers.add("Essential supply: "+ref.name()+" not observed");
                }
            }
            if (!r.boss().equals("Zulrah") && runeBudget.containsKey(ref.id()) && (pick == null || pick.amount() < ref.amount()))
                blockers.add("Essential supply: " + ref.name() + " below the planned cast budget");
            place(inv,new SupplyCell(ref,pick,status,note),blockers);
        }
        // Equipment and selected runes take precedence over optional reference food.
        for(Item i:switchItems.values())place(inv,new SupplyCell(i,i,SupplyStatus.SWITCH_OWNED,"Additional owned compact switch"),blockers);
        if(guthanIncomplete) {
            // #294 (native-run finding): the healing switch only works with the full set. An owned warspear must not
            // take a pack slot or read as a usable "owned compact switch" when the armour is incomplete.
            for(int n=0;n<inv.size();n++) {
                var c=inv.get(n);
                if(c.shown()!=null && c.status()==SupplyStatus.SWITCH_OWNED && c.shown().name()!=null
                        && c.shown().name().toLowerCase(Locale.ROOT).replace('\u2019','\'').startsWith("guthan's warspear"))
                    inv.set(n,new SupplyCell(c.planned(),null,SupplyStatus.EMPTY,
                        "Omitted: "+c.shown().name()+" is only useful with the full Guthan set, which this bank does not provide"));
            }
        }
        while(inv.size()<28)inv.add(new SupplyCell(null,null,SupplyStatus.EMPTY,""));
        // AFK-P06: the compact hybrid route also needs a Dusk finisher. A Granite hammer
        // used in any owned combat phase already satisfies it, without an extra tool slot.
        boolean phaseGranite=stages.stream().flatMap(stage->stage.gear().stream())
            .filter(Objects::nonNull).anyMatch(item->item.id()==GargoyleFinisherPacking.GRANITE_HAMMER);
        if (!("Grotesque Guardians".equals(r.boss()) && phaseGranite))
            GargoyleFinisherPacking.review(r.boss(),worn,inv,remaining,blockers,checks,options);
        // AFK-P07: a Barrows hybrid method must also surface an owned optional
        // Ghommal's hilt switch, without overriding phase-specific combat gear.
        boolean phaseHilt = "Barrows".equals(r.boss()) && stages.stream()
            .flatMap(stage->stage.gear().stream()).filter(Objects::nonNull)
            .anyMatch(item->BarrowsHiltPacking.supportsDrainProtection(item.id()));
        if (phaseHilt)
            options.add("Barrows: a phase already equips a Ghommal's hilt 2+; it prevents periodic Prayer drain only while worn");
        else BarrowsHiltPacking.review(r.boss(),worn,inv,remaining,options);
        int used=(int)inv.stream().filter(c->c.shown()!=null).count();
        if(r.boss().equals("Royal Titans")) {
            Stage magic=stages.stream().filter(s->s.style()==CombatStyle.MAGIC).findFirst().orElseThrow();
            int attack=magic.gear().stream().filter(Objects::nonNull).map(i->TptOptimizerBridge.catalogEntryFor(i.id()))
                .filter(Objects::nonNull).mapToInt(i->i.getMagicBonus()).sum();
            if(attack<70)blockers.add("Elemental magic switch has "+attack+" magic attack; 70 required for reliable elementals");
        }
        if(r.boss().equals("Yama")) {
            double damage=stages.stream().filter(s->s.style()==CombatStyle.MAGIC).findFirst().orElseThrow().gear().stream()
                .filter(Objects::nonNull).map(i->TptOptimizerBridge.catalogEntryFor(i.id())).filter(Objects::nonNull).mapToDouble(i->i.getMagicStr()).sum();
            if(damage<20)checks.add("Void flare method: magic damage is "+damage+"%; verify flare damage and purging special timing (20% recommended).");
        }
        List<SwitchCheck> switches=new ArrayList<>();
        for(int from=0;from<stages.size();from++)for(int to=0;to<stages.size();to++)if(from!=to){
            var transition=HybridTransitions.between(stages.get(from).gear(),stages.get(to).gear(),stages);
            String label=stages.get(from).label()+" -> "+stages.get(to).label();
            if(guthanIncomplete && (guthanStage(stages.get(from)) || guthanStage(stages.get(to)))) {
                // Owner sweep 2026-11-22: the Guthan healing phase is unavailable, so its switch guide must not tell the
                // player to equip a warspear they cannot use for healing.
                options.add(label+": unavailable · Guthan set incomplete");
                continue;
            }
            int startWorn=(int)stages.get(0).gear().stream().filter(Objects::nonNull).count();
            int fromWorn=(int)stages.get(from).gear().stream().filter(Objects::nonNull).count();
            int required=Math.max(0,transition.freeSlotsNeeded()+startWorn-fromWorn);
            switches.add(new SwitchCheck(label+": "+String.join(", ",transition.order()),transition.verified(),
                transition.verified() && 28-used>=required,required));
            options.add(label+": "+transition.actions()+" equipment actions; "+transition.freeSlotsNeeded()+" additional free slot(s); "+String.join(", ",transition.order()));
            if(!transition.verified())checks.add(label+": physical transition not verified");
        }
        Verdict verdict=!blockers.isEmpty()?Verdict.NOT_READY:!checks.isEmpty()?Verdict.VERIFY:
            !shortages.isEmpty()?Verdict.READY_SHORT_SUPPLIES:Verdict.READY;
        return new Plan(r.boss(),method,tier,tier,verdict,worn,inv,new ArrayList<>(new LinkedHashSet<>(blockers)),
            new ArrayList<>(new LinkedHashSet<>(checks)),shortages,used,28-used,switches,
            evidence.trustLine()+" · equipment: Feral Gear Lab compact phase search",null,
            List.of(tier.label()+": "+verdict+" · compact hybrid equipment from Feral Gear Lab"),upgrades,options,stages);
    }

    private static boolean guthanStage(Stage stage) {
        return stage.gear().stream().filter(Objects::nonNull)
            .anyMatch(i->i.name()!=null && i.name().toLowerCase(Locale.ROOT).contains("guthan"));
    }
    static final double COMPARABLE_HYBRID_RATIO=0.95;
    private static final class Joint {
	private final List<FeralGearLabBestBank.Selection> selections;
	private final List<String> notes;
	private final String blocked;
	public Joint(List<FeralGearLabBestBank.Selection> selections, List<String> notes, String blocked) {
		this.selections = selections;
		this.notes = notes;
		this.blocked = blocked;
	}
	public List<FeralGearLabBestBank.Selection> selections() { return selections; }
	public List<String> notes() { return notes; }
	public String blocked() { return blocked; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Joint)) return false;
		Joint o = (Joint) other;
		return java.util.Objects.equals(selections, o.selections) && java.util.Objects.equals(notes, o.notes) && java.util.Objects.equals(blocked, o.blocked);
	}
	@Override public int hashCode() { return java.util.Objects.hash(selections, notes, blocked); }
	@Override public String toString() { return "Joint[" + "selections=" + selections + ", " + "notes=" + notes + ", " + "blocked=" + blocked + "]"; }

        Joint(List<FeralGearLabBestBank.Selection> selections,List<String> notes){this(selections,notes,null);}
    }
    private static final class Candidate {
	private final List<FeralGearLabBestBank.Selection> selections;
	private final double score;
	private final double rawDps;
	private final int items;
	private final int clicks;
	private final int transitions;
	private final int worstActions;
	private final int foodSlots;
	private final int usedSlots;
	private final String rejection;
	public Candidate(List<FeralGearLabBestBank.Selection> selections, double score, double rawDps, int items, int clicks, int transitions, int worstActions, int foodSlots, int usedSlots, String rejection) {
		this.selections = selections;
		this.score = score;
		this.rawDps = rawDps;
		this.items = items;
		this.clicks = clicks;
		this.transitions = transitions;
		this.worstActions = worstActions;
		this.foodSlots = foodSlots;
		this.usedSlots = usedSlots;
		this.rejection = rejection;
	}
	public List<FeralGearLabBestBank.Selection> selections() { return selections; }
	public double score() { return score; }
	public double rawDps() { return rawDps; }
	public int items() { return items; }
	public int clicks() { return clicks; }
	public int transitions() { return transitions; }
	public int worstActions() { return worstActions; }
	public int foodSlots() { return foodSlots; }
	public int usedSlots() { return usedSlots; }
	public String rejection() { return rejection; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Candidate)) return false;
		Candidate o = (Candidate) other;
		return java.util.Objects.equals(selections, o.selections) && Double.compare(score, o.score) == 0 && Double.compare(rawDps, o.rawDps) == 0 && items == o.items && clicks == o.clicks && transitions == o.transitions && worstActions == o.worstActions && foodSlots == o.foodSlots && usedSlots == o.usedSlots && java.util.Objects.equals(rejection, o.rejection);
	}
	@Override public int hashCode() { return java.util.Objects.hash(selections, score, rawDps, items, clicks, transitions, worstActions, foodSlots, usedSlots, rejection); }
	@Override public String toString() { return "Candidate[" + "selections=" + selections + ", " + "score=" + score + ", " + "rawDps=" + rawDps + ", " + "items=" + items + ", " + "clicks=" + clicks + ", " + "transitions=" + transitions + ", " + "worstActions=" + worstActions + ", " + "foodSlots=" + foodSlots + ", " + "usedSlots=" + usedSlots + ", " + "rejection=" + rejection + "]"; }
}
    private static List<Item> gear(FeralGearLabBestBank.Selection s){
        List<Item> out=new ArrayList<>();for(int k=0;k<11;k++){var i=s.at(k);out.add(i==null?null:new Item(i.itemId(),i.name(),i.quantity()));}return out;
    }
    private static boolean voidBase(List<Item> base){
        return Set.of(8839,13072).contains(canonical(base.get(5)))
            && Set.of(8840,13073).contains(canonical(base.get(7))) && canonical(base.get(8))==8842;
    }
    private static int canonical(Item item){var data=item==null?null:TptOptimizerBridge.catalogEntryFor(item.id());return data==null?0:data.getId();}
    private static Item ownedCanonical(int id,BankEvidence ev,AccountContext ctx){
        for(int actual:new TreeSet<>(ev.combined().keySet())){var data=TptOptimizerBridge.catalogEntryFor(actual);
            if(data!=null && data.getId()==id && usableHeld(actual,ev.combined(),ctx))return new Item(actual,data.getName(),1);}
        return null;
    }
    private static Map<Slot,SlotLock> availableMechanics(Roster r,Stage ref,String method,BankEvidence ev,AccountContext ctx){
        var required=mechanicLocks(r,ref,method);
        if(r.boss().equals("Zulrah") && !usableHeld(2550,ev.combined(),ctx))for(int id:new int[]{20657,20655})
            if(usableHeld(id,ev.combined(),ctx)){required.put(Slot.RING,SlotLock.item(id));break;}
        Map<Slot,SlotLock> out=new EnumMap<>(Slot.class);
        required.forEach((slot,lock)->{var item=TptOptimizerBridge.catalogEntryFor(lock.getItemId());
            if(usableHeld(lock.getItemId(),ev.combined(),ctx) || item!=null && item.getVariants()!=null && item.getVariants().stream().anyMatch(id->usableHeld(id,ev.combined(),ctx)))out.put(slot,lock);});
        return out;
    }
    private static Joint jointSearch(Roster r,String method,BankEvidence ev,AccountContext ctx,ItemFacts facts,Map<Integer,String> names,
                                    OwnedGearStats.Focus focus,SlayerTask task,AttackType attack,CombatAssumptions assumptions){
        HybridExecution execution=assumptions==null?HybridExecution.DEFAULT:assumptions.hybridExecution();
        List<Profile> profiles=new ArrayList<>();List<Map<Slot,SlotLock>> mechanics=new ArrayList<>();
        List<FeralGearLabBestBank.Selection> independent=new ArrayList<>();
        for(Stage stage:r.stages()){
            var profile=new Profile(r.boss(),method,stage.style().label(),r.source(),stage.gear(),r.profile(method).inventory(),r.notes());
            var locks=availableMechanics(r,stage,method,ev,ctx);profiles.add(profile);mechanics.add(locks);
            independent.add(search(r,stage,profile,ev,ctx,names,focus,task,attack,assumptions,locks));
        }
        // Independent maximum-DPS outfits also keep harmless ammo worn across styles.
        // Re-score the exact outfit; only retain this change if calculated damage is preserved.
        var sharedAmmo=independent.stream().filter(FeralGearLabBestBank.Selection::ok).map(p->p.at(3)).filter(Objects::nonNull).findFirst().orElse(null);
        if(sharedAmmo!=null)for(int n=0;n<independent.size();n++)if(independent.get(n).ok() && independent.get(n).at(3)==null){
            var selected=independent.get(n);Map<Slot,SlotLock> locks=new EnumMap<>(Slot.class);
            for(int slot=0;slot<11;slot++){
                var item=selected.at(slot);locks.put(Slot.values()[slot],item==null?SlotLock.empty():SlotLock.item(item.catalogueId()));
            }
            locks.put(Slot.AMMO,SlotLock.item(sharedAmmo.catalogueId()));
            var withAmmo=search(r,r.stages().get(n),profiles.get(n),ev,ctx,names,focus,task,attack,assumptions,locks);
            if(withAmmo.ok() && withAmmo.damagePerSecond()+1e-9>=selected.damagePerSecond())independent.set(n,withAmmo);
        }
        // A candidate consists of a shared base and real phase searches around it. Cache within this one bank plan.
        Map<List<Integer>,Candidate> trials=new LinkedHashMap<>();
        java.util.function.BiFunction<List<Item>,Integer,Candidate> evaluateMode=(base,mode)->{
            FeralGearLabBestBank.checkCurrent();
            List<Integer> key=new ArrayList<>(base.stream().map(i->i==null?0:i.id()).collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList)));key.add(-mode-1);
            var known=trials.get(key);if(known!=null)return known;
            List<FeralGearLabBestBank.Selection> chosen=new ArrayList<>();
            for(int n=0;n<r.stages().size();n++){
                Stage ref=r.stages().get(n);var locks=sharedLocks(base,mode==1);
                // Compare a real three-way Void base with optional cape/offhand variants, not mixed Void armour.
                if(mode==2)locks.remove(Slot.CAPE);
                // BIB-003.2 seed for low limits: only the weapon changes (ammunition and offhand stay as in the base).
                if(mode==3)for(int slot:new int[]{3,6}){Item item=base.get(slot);var data=item==null?null:TptOptimizerBridge.catalogEntryFor(item.id());
                    locks.put(Slot.values()[slot],data==null?SlotLock.empty():SlotLock.item(data.getId()));}
                locks.putAll(mechanics.get(n));
                var pick=search(r,ref,profiles.get(n),ev,ctx,names,focus,task,attack,assumptions,locks);
                var relaxed=sharedLocks(base,true);relaxed.putAll(mechanics.get(n));
                if(r.boss().equals("Royal Titans") && ref.style()==CombatStyle.MAGIC && magicAttack(pick)<70){
                    relaxed.remove(Slot.HEAD);relaxed.remove(Slot.CAPE);relaxed.putAll(mechanics.get(n));
                    var sufficient=search(r,ref,profiles.get(n),ev,ctx,names,focus,task,attack,assumptions,relaxed);
                    if(sufficient.ok() && magicAttack(sufficient)>=70)pick=sufficient;
                }
                chosen.add(pick);
            }
            // Keep harmless ammunition equipped across styles, and re-score with it actually locked.
            // This avoids inventing a carried arrow switch while modeling an empty ammo slot.
            var ammo=chosen.stream().filter(FeralGearLabBestBank.Selection::ok).map(p->p.at(3)).filter(Objects::nonNull).findFirst().orElse(null);
            if(ammo!=null)for(int n=0;n<chosen.size();n++)if(chosen.get(n).ok() && chosen.get(n).at(3)==null){
                var locks=sharedLocks(gear(chosen.get(n)),false);
                for(int slot:new int[]{0,1,2,4,5,6,7,8,9,10}){
                    var item=chosen.get(n).at(slot);locks.put(Slot.values()[slot],item==null?SlotLock.empty():SlotLock.item(item.catalogueId()));
                }
                locks.put(Slot.AMMO,SlotLock.item(ammo.catalogueId()));
                var withAmmo=search(r,r.stages().get(n),profiles.get(n),ev,ctx,names,focus,task,attack,assumptions,locks);
                if(withAmmo.ok() && withAmmo.damagePerSecond()+1e-9>=chosen.get(n).damagePerSecond())chosen.set(n,withAmmo);
            }
            var candidate=candidate(r,method,ev,ctx,facts,names,focus,task,attack,assumptions,chosen);
            trials.put(key,candidate);return candidate;
        };
        int limit=assumptions==null?0:assumptions.switchLimit(r.boss());
        java.util.function.Function<List<Item>,Candidate> evaluate=base->{
            Candidate compact=evaluateMode.apply(base,0);
            Candidate expanded=evaluateMode.apply(base,voidBase(base)?2:1);
            Candidate best=expanded.score()>compact.score()?expanded:compact;
            if(limit>0 && limit<3){Candidate weaponOnly=evaluateMode.apply(base,3);if(weaponOnly.score()>best.score())best=weaponOnly;}
            return best;
        };
        // Aggressive may use independent complete phase outfits, but they must pass the same physical pack.
        trials.put(List.of(Integer.MIN_VALUE),candidate(r,method,ev,ctx,facts,names,focus,task,attack,assumptions,independent));
        for(var pick:independent)if(pick.ok())evaluate.apply(gear(pick));
        // Preserve the player's actually worn base as an explicit comparison seed, including folded variants.
        List<Item> wornBase=new ArrayList<>(Collections.nCopies(11,null));
        for(var entry:ev.equipment().entrySet()) {
            var item=TptOptimizerBridge.catalogEntryFor(entry.getKey());
            if(item!=null)wornBase.set(item.getSlot().ordinal(),new Item(entry.getKey(),names.getOrDefault(entry.getKey(),item.getName()),entry.getValue()));
        }
        Candidate wornComparison=null;
        if(wornBase.get(4)!=null) {
            evaluate.apply(wornBase);
            List<FeralGearLabBestBank.Selection> wornChoices=new ArrayList<>();
            for(int n=0;n<r.stages().size();n++) {
                Map<Slot,SlotLock> locks=new EnumMap<>(Slot.class);
                for(int slot=0;slot<11;slot++) {
                    // Exact worn starting kit; later styles may change helm/cape/weapon/offhand.
                    if(n>0 && Set.of(0,1,4,6).contains(slot))continue;
                    var item=wornBase.get(slot);var data=item==null?null:TptOptimizerBridge.catalogEntryFor(item.id());
                    locks.put(Slot.values()[slot],data==null?SlotLock.empty():SlotLock.item(data.getId()));
                }
                locks.putAll(mechanics.get(n));
                wornChoices.add(search(r,r.stages().get(n),profiles.get(n),ev,ctx,names,focus,task,attack,assumptions,locks));
            }
            wornComparison=candidate(r,method,ev,ctx,facts,names,focus,task,attack,assumptions,wornChoices);
            trials.put(List.of(Integer.MIN_VALUE+1),wornComparison);
        }
        for(var phase:r.stages())if(phase.gear().stream().filter(Objects::nonNull).allMatch(i->usableHeld(i.id(),ev.combined(),ctx)))evaluate.apply(phase.gear());
        // Set-aware candidates are essential: a Void helmet changes while top, robe and gloves stay shared.
        List<Item> first=gear(independent.get(0));
        for(int[] set:new int[][]{{8839,8840},{13072,13073}}){
            Item top=ownedCanonical(set[0],ev,ctx),legs=ownedCanonical(set[1],ev,ctx),gloves=ownedCanonical(8842,ev,ctx);
            if(top==null || legs==null || gloves==null)continue;
            var base=new ArrayList<>(first);base.set(5,top);base.set(7,legs);base.set(8,gloves);evaluate.apply(base);
        }
        if(trials.isEmpty())return new Joint(independent,List.of("Hybrid joint search: no usable complete phase candidate"));
        if(trials.values().stream().noneMatch(c->c.score()>0)) {
            var preview=trials.values().stream().min(Comparator.comparingInt(Candidate::items).thenComparingInt(Candidate::worstActions)).orElseThrow();
            String reason="No complete usable hybrid candidate: "+preview.rejection();
            return new Joint(preview.selections(),List.of(reason),reason);
        }
        Candidate strongest=trials.values().stream().max(Comparator.comparingDouble(Candidate::score)).orElseThrow();
        List<Item> base=gear(strongest.selections().get(0));
        // One deterministic shared-accessory refinement pass over phase-optimal and reviewed reference choices.
        for(int slot:new int[]{0,1,2,8,9,10}){
            if(slot==0 && voidBase(base))continue;
            Map<Integer,Item> choices=new LinkedHashMap<>();
            for(var pick:independent){Item i=gear(pick).get(slot);if(i!=null)choices.put(i.id(),i);}
            for(var stage:r.stages()){Item i=stage.gear().get(slot);if(i!=null && usableHeld(i.id(),ev.combined(),ctx))choices.put(i.id(),i);}
            for(Item item:choices.values()){
                var trial=new ArrayList<>(base);trial.set(slot,item);var result=evaluate.apply(trial);
                if(result.score()>strongest.score()+1e-9){strongest=result;base=gear(result.selections().get(0));}
            }
        }
        Candidate highestRaw=trials.values().stream().filter(c->c.score()>0).max(Comparator.comparingDouble(Candidate::rawDps)).orElseThrow();
        base=gear(highestRaw.selections().get(0));
        for(int slot:new int[]{0,1,2,8,9,10}) {
            if(slot==0 && voidBase(base))continue;
            Map<Integer,Item> choices=new LinkedHashMap<>();
            for(var pick:independent){Item item=gear(pick).get(slot);if(item!=null)choices.put(item.id(),item);}
            for(Item item:choices.values()) {
                var trial=new ArrayList<>(base);trial.set(slot,item);var result=evaluate.apply(trial);
                if(result.score()>0 && result.rawDps()>highestRaw.rawDps()+1e-9){highestRaw=result;base=gear(result.selections().get(0));}
            }
        }
        Candidate balanced=balanced(trials.values());
        Candidate aggressive=aggressive(trials.values());
        strongest=trials.values().stream().max(Comparator.comparingDouble(Candidate::score)).orElseThrow();
        GearSwapPreference preference=assumptions==null?GearSwapPreference.BALANCED:assumptions.gearSwaps(r.boss());
        Candidate preferred=preference==GearSwapPreference.AGGRESSIVE?aggressive:balanced;
        List<String> notes=new ArrayList<>();
        if(wornComparison!=null)notes.add(wornComparison.score()>0?
            candidateEvidence("Current worn kit + helm/cape/weapon/offhand alternatives",wornComparison,execution):
            "Current worn kit comparison unavailable: "+wornComparison.rejection());
        // Expose best complete normal/elite Void alternatives even when another shared base wins.
        Map<String,Candidate> comparisons=new LinkedHashMap<>();
        for(Candidate candidate:trials.values())if(candidate.score()>0){
            String kind=candidateKind(candidate);var old=comparisons.get(kind);
            if(old==null || candidate.score()>old.score())comparisons.put(kind,candidate);
        }
        for(var entry:comparisons.entrySet())notes.add(candidateEvidence(entry.getKey(),entry.getValue(),execution));
        if(r.boss().equals("Zulrah")) {
            notes.add("Zulrah selection: final rune, venom, food and switch-space allocation checked before scoring; fewer actions preferred within 5% of best feasible estimated score.");
            for(var entry:comparisons.entrySet())notes.add(String.format(Locale.ROOT,
                "%s comparison: %.1f%% below best feasible estimated score; %d carried switches. Void is compared as a complete set, not forced.",
                entry.getKey(),100*(1-entry.getValue().score()/strongest.score()),entry.getValue().items()));
        }
        notes.add("Gear Swaps: "+preference+" for "+r.boss());
        notes.add(limit>0?String.format(Locale.ROOT,"Equipment changes per style change: at most %d (your limit; enforced in the search). Selected worst style change: %d actions.",limit,preferred.worstActions())
            :String.format(Locale.ROOT,"Equipment changes per style change: no limit set. Selected worst style change: %d actions.",preferred.worstActions()));
        notes.add(String.format(Locale.ROOT,"Hybrid comparison: %.3f calculated DPS / %.3f estimated swap-adjusted DPS; %s selected after final inventory validation.",
            preferred.rawDps(),preferred.score(),preference));
        notes.add(modeEvidence("Balanced",balanced));
        notes.add(modeEvidence("Aggressive",aggressive));
        double gain=100*(aggressive.rawDps()/balanced.rawDps()-1);
        notes.add(String.format(Locale.ROOT,"Aggressive vs Balanced: %.2f%% calculated DPS gain; %d vs %d worst-direction actions; %d vs %d carried switch items; %d vs %d food slots.",
            gain,aggressive.worstActions(),balanced.worstActions(),aggressive.items(),balanced.items(),aggressive.foodSlots(),balanced.foodSlots()));
        if(sameCandidate(balanced,aggressive))notes.add("Both modes select the same setup: the highest calculated DPS candidate also wins the practical comparison; no artificial difference is introduced.");
        else notes.add("Balanced prefers fewer actual equipment actions within 5% of the best feasible swap-adjusted estimate, then more food space. Aggressive maximizes raw calculated DPS among feasible candidates.");
        notes.add(String.format(Locale.ROOT,"Swap-time estimate (UNMEASURED): %d ms per equipment action, %d style changes per fight; %.2f seconds added. Adjustable assumptions, not measured click speed or mistake probability.",
            execution.millisecondsPerItem(),execution.styleChangesPerFight(),execution.switchingSeconds(preferred.clicks(),preferred.transitions())));
        notes.add("Hybrid comparison assumes equal damage shares for damage phases; support phases remain mechanic-constrained. This bounded search is not proof of a global optimum or measured kill time.");
        notes.add("Selected hybrid: "+candidateEvidence(candidateKind(preferred),preferred,execution));
        return new Joint(preferred.selections(),List.copyOf(notes));
    }
    private static Candidate candidate(Roster r,String method,BankEvidence ev,AccountContext ctx,ItemFacts facts,Map<Integer,String> names,
                                       OwnedGearStats.Focus focus,SlayerTask task,AttackType attack,CombatAssumptions assumptions,
                                       List<FeralGearLabBestBank.Selection> chosen) {
        var execution=assumptions==null?HybridExecution.DEFAULT:assumptions.hybridExecution();
        List<Stage> stages=new ArrayList<>();List<Integer> damage=new ArrayList<>();double reciprocal=0;int weight=0;
        for(int n=0;n<chosen.size();n++) {
            var pick=chosen.get(n);stages.add(new Stage(r.stages().get(n).label(),r.stages().get(n).style(),"",gear(pick)));
            if(!pick.ok() || pick.damagePerSecond()<=0){reciprocal=Double.POSITIVE_INFINITY;continue;}
            boolean support=n>0 && (BLOOD_HEALING.contains(r.boss()) && r.stages().get(n).style()==CombatStyle.MAGIC
                || r.method().contains("Guthan") && r.stages().get(n).style()==CombatStyle.MELEE || r.stages().get(n).label().equals("Shield"));
            if(!support){reciprocal+=1/pick.damagePerSecond();weight++;damage.add(n);}
        }
        int clicks=0,worst=0;boolean valid=true;
        for(int from=0;from<stages.size();from++)for(int to=0;to<stages.size();to++)if(from!=to) {
            var transition=HybridTransitions.between(stages.get(from).gear(),stages.get(to).gear(),stages);
            valid&=transition.verified();worst=Math.max(worst,transition.actions());
        }
        if(damage.size()>1)for(int n=0;n<damage.size();n++)clicks+=HybridTransitions.between(stages.get(damage.get(n)).gear(),
            stages.get(damage.get((n+1)%damage.size())).gear(),stages).actions();
        var packed=LoadoutInventory.complete(build(r,method,Tier.RECOMMENDED,ev,ctx,facts,task,names,focus,attack,assumptions,
            new Joint(List.copyOf(chosen),List.of())),ev,ctx,facts);
        int food=(int)packed.inventory().stream().filter(LoadoutInventory::packed).filter(c->gg.feral.burrow.inventory.SupplyCatalog.family(c.shown().id())
            .map(f->f.role()==gg.feral.burrow.inventory.SupplyCatalog.Role.FOOD).orElse(false)).count();
        boolean fits=packed.blockers().isEmpty() && packed.switches().stream().allMatch(s->s.verified() && s.fits()) && (!r.boss().equals("Zulrah") || food>0);
        String rejection=String.join("; ",packed.blockers());
        // BIB-003.2: the player's maximum equipment actions per style transition is a feasibility rule inside the
        // search: a candidate whose worst verified transition needs more actions is never scored, so no selection,
        // refinement or comparison can pick it (nothing is trimmed afterwards).
        int limit=assumptions==null?0:assumptions.switchLimit(r.boss());
        boolean withinLimit=limit<=0 || worst<=limit;
        if(!withinLimit)rejection+="; needs "+worst+" equipment actions in its worst style change (your limit: "+limit+")";
        if(!valid)rejection+="; equipment transition unverified";
        if(packed.switches().stream().anyMatch(s->!s.fits()))rejection+="; insufficient physical switch space";
        if(r.boss().equals("Zulrah") && food==0)rejection+="; no food available in final inventory";
        double raw=reciprocal<=0?0:weight/reciprocal;int transitions=damage.size()>1?damage.size():0;
        double score=valid && fits && withinLimit?execution.adjustedDps(raw,TptOptimizerBridge.monsterHitpoints(chosen.get(0).target()),clicks,transitions):0;
        return new Candidate(List.copyOf(chosen),score,raw,HybridRosters.switches(stages).size(),clicks,transitions,worst,food,packed.usedSlots(),rejection);
    }
    private static Candidate balanced(Collection<Candidate> candidates){
        double best=candidates.stream().mapToDouble(Candidate::score).max().orElse(0);
        return candidates.stream().filter(c->c.score()>0 && c.score()+1e-9>=best*COMPARABLE_HYBRID_RATIO)
            .min(Comparator.comparingInt(Candidate::worstActions).thenComparingInt(Candidate::clicks)
                .thenComparing(Comparator.comparingInt(Candidate::foodSlots).reversed()).thenComparingInt(Candidate::items)
                .thenComparing(Comparator.comparingDouble(Candidate::score).reversed())).orElseThrow();
    }
    private static Candidate aggressive(Collection<Candidate> candidates){
        return candidates.stream().filter(c->c.score()>0).max(Comparator.comparingDouble(Candidate::rawDps)
            .thenComparingInt(Candidate::foodSlots).thenComparing(Comparator.comparingInt(Candidate::worstActions).reversed())).orElseThrow();
    }
    private static boolean sameCandidate(Candidate a,Candidate b){
        for(int n=0;n<a.selections().size();n++)if(!gear(a.selections().get(n)).equals(gear(b.selections().get(n)))
            || !Objects.equals(a.selections().get(n).spellName(),b.selections().get(n).spellName()))return false;
        return true;
    }
    private static String modeEvidence(String mode,Candidate candidate){
        return String.format(Locale.ROOT,"%s result: %.3f calculated DPS / %.3f estimated swap-adjusted DPS; %d worst-direction actions, %d carried switch items, %d occupied inventory cells, %d food cells.",
            mode,candidate.rawDps(),candidate.score(),candidate.worstActions(),candidate.items(),candidate.usedSlots(),candidate.foodSlots());
    }
    private static String candidateKind(Candidate c){
        int body=canonical(gear(c.selections().get(0)).get(5));
        return body==13072?"Elite Void":body==8839?"Void":"Other owned shared base";
    }
    private static String candidateEvidence(String kind,Candidate c,HybridExecution execution){
        List<String> phases=new ArrayList<>();
        for(var s:c.selections()){
            List<String> items=new ArrayList<>();for(int k=0;k<11;k++){var i=s.at(k);if(i!=null)items.add(i.name()+" ["+i.itemId()+"]");}
            phases.add(s.combatClass()+": "+String.join(", ",items)+"; "+(s.spellName()==null?"built-in/weapon attack":s.spellName())+String.format(Locale.ROOT," %.3f DPS",s.damagePerSecond()));
        }
        return String.format(Locale.ROOT,"Evaluated %s: %.3f combined raw / %.3f estimated swap-adjusted DPS; %d carried equipment slots, %.1f actions/transition, %.2fs estimated swapping. %s",kind,c.rawDps(),c.score(),c.items(),c.transitions()==0?0.0:(double)c.clicks()/c.transitions(),execution.switchingSeconds(c.clicks(),c.transitions()),String.join(" | ",phases));
    }

    private static FeralGearLabBestBank.Selection search(Roster r,Stage stage,Profile profile,BankEvidence evidence,
                    AccountContext ctx,Map<Integer,String> names,OwnedGearStats.Focus focus,SlayerTask task,
                    AttackType attackType,CombatAssumptions assumptions,Map<Slot,SlotLock> locks) {
        Set<String> spells=stage.style()!=CombatStyle.MAGIC?Set.of():BLOOD_HEALING.contains(r.boss())?Set.of("blood rush","blood burst","blood blitz","blood barrage"):
            r.boss().equals("Royal Titans")?Set.of("fire wave","water wave"):
            stage.gear().get(4)!=null && stage.gear().get(4).id()==29594?Set.of("dark demonbane"):Set.of();
        var selected=FeralGearLabBestBank.selectPhase(r.boss(),profile.method()+" · "+stage.label(),Tier.RECOMMENDED,profile,evidence,ctx,names,
            focus,task,attackType,assumptions,phaseTarget(r,stage),locks,spells);
        if(!r.boss().equals("Zulrah") || stage.style()!=CombatStyle.MAGIC || runeCastAvailable(selected,evidence,ctx))return selected;
        // Keep the same engine/settings. Restrict only infeasible spells, then compare a powered-staff alternative.
        Set<String> affordable=new TreeSet<>();
        for(var spell:TptOptimizerBridge.gameData().getSpells())for(int id:evidence.combined().keySet()) {
            var weapon=TptOptimizerBridge.catalogEntryFor(id);
            if(weapon==null || weapon.getSlot()!=Slot.WEAPON || !spell.castableWith(weapon.getCombatId()))continue;
            var costs=RexSpellCosts.required(spell.getLowerName(),weapon.getName(),null);
            if(costs!=null && SpellRuneAllocation.allocate(costs,BossSupplyBudget.MIN_ATTACKS,evidence.combined(),ctx.runePouch().usable(evidence)?ctx.runePouch().runes():Map.of()).casts() == BossSupplyBudget.MIN_ATTACKS)
                affordable.add(spell.getLowerName());
        }
        FeralGearLabBestBank.Selection best=null;
        while(!affordable.isEmpty()) {
            var next=FeralGearLabBestBank.selectPhase(r.boss(),profile.method()+" · "+stage.label(),Tier.RECOMMENDED,profile,evidence,ctx,names,
                focus,task,attackType,assumptions,phaseTarget(r,stage),locks,affordable);
            if(runeCastAvailable(next,evidence,ctx)){best=next;break;}
            if(next.spellName()==null || !affordable.remove(next.spellName().toLowerCase(Locale.ROOT)))break;
        }
        java.util.function.Function<Map<Integer,Integer>,Map<Integer,Integer>> poweredOnly=items->{
            Map<Integer,Integer> keep=new HashMap<>(items);keep.keySet().removeIf(id->{var item=TptOptimizerBridge.catalogEntryFor(id);
                return item!=null && item.getSlot()==Slot.WEAPON && !gg.feral.burrow.gearlab.calc.WeaponRules.isPoweredStaff(item);});return keep;};
        var poweredEvidence=new BankEvidence(poweredOnly.apply(evidence.bank()),poweredOnly.apply(evidence.inventory()),poweredOnly.apply(evidence.equipment()),
            evidence.population(),evidence.observedAtMillis(),evidence.bankStillOpen(),evidence.stale(),evidence.carriedAtMillis(),evidence.carriedObserved());
        var powered=FeralGearLabBestBank.selectPhase(r.boss(),profile.method()+" · "+stage.label(),Tier.RECOMMENDED,profile,poweredEvidence,ctx,names,
            focus,task,attackType,assumptions,phaseTarget(r,stage),locks,Set.of());
        if(runeCastAvailable(powered,evidence,ctx) && (best==null || powered.damagePerSecond()>best.damagePerSecond()))best=powered;
        return best==null?selected:best;
    }
    private static boolean runeCastAvailable(FeralGearLabBestBank.Selection selection,BankEvidence evidence,AccountContext ctx) {
        if(!selection.ok())return false;
        if(selection.spellName()==null)return true; // powered weapon charges remain an explicit manual check
        var costs=RexSpellCosts.required(selection.spellName(),selection.at(4)==null?null:selection.at(4).name(),selection.at(6)==null?null:selection.at(6).name());
        return costs!=null && SpellRuneAllocation.allocate(costs,BossSupplyBudget.MIN_ATTACKS,evidence.combined(),ctx.runePouch().usable(evidence)?ctx.runePouch().runes():Map.of()).casts() == BossSupplyBudget.MIN_ATTACKS;
    }

    private static Map<Slot,SlotLock> sharedLocks(List<Item> base,boolean allowBodyAndLegs) {
        Map<Slot,SlotLock> locks=new EnumMap<>(Slot.class);
        for(int slot=0;slot<11;slot++) {
            if(CORE_SWITCH_SLOTS.contains(slot) || slot==0 && voidBase(base) || allowBodyAndLegs && !voidBase(base) && (slot==5 || slot==7))continue;
            Item item=base.get(slot);var data=item==null?null:TptOptimizerBridge.catalogEntryFor(item.id());
            locks.put(Slot.values()[slot],data==null?SlotLock.empty():SlotLock.item(data.getId()));
        }
        return locks;
    }
    /** Granite hammer can finish Dusk, but is not a required drop to enter or win the fight. */
    static boolean mandatoryWeaponId(String boss,int itemId) {
        return Set.of(29594,27610,19481,21742,863).contains(itemId)
            && !("Grotesque Guardians".equals(boss) && itemId==GargoyleFinisherPacking.GRANITE_HAMMER);
    }
    private static Map<Slot,SlotLock> mechanicLocks(Roster roster,Stage stage,String method) {
        Map<Slot,SlotLock> locks=new EnumMap<>(Slot.class);
        for(int slot=0;slot<11;slot++) {
            Item item=stage.gear().get(slot);if(item==null)continue;
            boolean mandatory=method.contains("Guthan") && item.name().startsWith("Guthan")
                || roster.boss().equals("Zulrah") && slot==10
                || stage.label().equals("Shield") && roster.boss().equals("Phantom Muspah") && slot==3
                ;
            if(slot==4 && mandatoryWeaponId(roster.boss(),item.id()))mandatory=true;
            if(roster.boss().equals("Maggot King") && stage.label().equals("Larvae") && (slot==3 || slot==4))mandatory=true;
            if(mandatory) {
                var data=TptOptimizerBridge.catalogEntryFor(item.id());
                locks.put(Slot.values()[slot],SlotLock.item(data==null?item.id():data.getId()));
            }
        }
        return locks;
    }
    private static String phaseTarget(Roster r,Stage s) {
        if(r.boss().equals("Abyssal Sire"))return s.style()==CombatStyle.RANGED?"respiratory system":"abyssal sire (phase 2)";
        if(r.boss().equals("Kalphite Queen"))return s.style()==CombatStyle.RANGED?"kalphite queen (airborne)":"kalphite queen (crawling)";
        if(r.boss().equals("The Nightmare") && s.style()==CombatStyle.MAGIC)return "totem (the nightmare)";
        if(r.boss().equals("Phosani's Nightmare") && s.style()==CombatStyle.MAGIC)return "totem (phosani's nightmare)";
        if(r.boss().equals("Dagannoth Kings")) {
            if(r.method().contains("Guthan"))return s.style()==CombatStyle.MAGIC?"dagannoth rex":"spinolyp (spinolyp)";
            return s.style()==CombatStyle.MAGIC?"dagannoth rex":s.style()==CombatStyle.RANGED?"dagannoth prime":"dagannoth supreme";
        }
        return null;
    }
    private static String phaseInstruction(Roster roster,Stage ref,List<Item> gear,FeralGearLabBestBank.Selection result) {
        Item weapon=gear.get(4),reference=ref.gear().get(4);
        if(weapon==null)return "Phase unavailable: no usable owned "+ref.style().label()+" weapon/ammunition setup. Resolve the blocker first.";
        if(roster.boss().equals("Zulrah"))return "Use "+weapon.name()+(result.spellName()==null?"":" with "+result.spellName())+" for this "+ref.style().label()+" phase. "+ref.when()+
            (ref.style()==CombatStyle.MAGIC?" Verify the selected spellbook and weapon charges.":" Follow the rotation's overhead prayers.");
        if(reference!=null && weapon.id()!=reference.id())return "Use "+weapon.name()+(result.spellName()==null?"":" with "+result.spellName())+" for this "+ref.style().label()+" phase. The curated tactic assumes "+reference.name()+"; verify mechanics and timing for this alternative.";
        String when=ref.when();
        if(result.spellName()!=null && when.contains("Blood Barrage"))when=when.replace("Blood Barrage",result.spellName());
        return when;
    }
    private static int magicAttack(FeralGearLabBestBank.Selection selection) {
        int total=0;
        for(int slot=0;slot<11;slot++) {
            var pick=selection.at(slot);var item=pick==null?null:TptOptimizerBridge.catalogEntryFor(pick.itemId());
            if(item!=null)total+=item.getMagicBonus();
        }
        return total;
    }
    private static boolean sameId(Item a,Item b){return a==null?b==null:b!=null && a.id()==b.id();}
    private static void place(List<SupplyCell> cells,SupplyCell cell,List<String> blockers) {
        // Keep one genuine spare cell. Missing/unused references can be replaced by needed additional items.
        if(cells.size()<27){cells.add(cell);return;}
        for(int n=0;n<cells.size();n++)if(cells.get(n).status()==SupplyStatus.EMPTY){cells.set(n,cell);return;}
        Item item=cell.shown()!=null?cell.shown():cell.planned();
        boolean food=item!=null && gg.feral.burrow.inventory.SupplyCatalog.family(item.id())
            .map(f->f.role()==gg.feral.burrow.inventory.SupplyCatalog.Role.FOOD).orElse(false);
        if(food)return; // optional food is refilled after all essentials and switch space are reserved
        for(int n=cells.size()-1;n>=0;n--){
            Item old=cells.get(n).shown();
            if(old!=null && gg.feral.burrow.inventory.SupplyCatalog.family(old.id())
                .map(f->f.role()==gg.feral.burrow.inventory.SupplyCatalog.Role.FOOD && !f.potion()).orElse(false)) {
                cells.set(n,cell);return;
            }
        }
        blockers.add("Inventory capacity: no slot for "+(item==null?"planned item":item.name())+"; reduce switches or supplies before leaving");
    }
    private static void gate(AccountContext.Check c,String name,List<String> blockers,List<String> checks) {
        if(c==AccountContext.Check.UNMET)blockers.add(name+" requirement unmet");
        else if(c==AccountContext.Check.UNKNOWN)checks.add(name+" not verified");
    }
    private static boolean usableHeld(int id,Map<Integer,Integer> stock,AccountContext ctx) {
        if(stock.getOrDefault(id,0)<=0)return false;
        var requirement=BestBankPlanner.requirement(id,id,ctx);
        return requirement.status()!=GearStatus.LEVEL_UNMET && requirement.status()!=GearStatus.QUEST_UNMET;
    }
}
