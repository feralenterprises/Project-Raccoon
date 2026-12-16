package gg.feral.burrow.core;

import java.util.Map;

/** Current-login pouch contents. Separate from physical loose stock and withdrawal authority. */
public final class RunePouchEvidence {
	private final int itemId;
	private final Map<Integer,Integer> runes;
	public int itemId() { return itemId; }
	public Map<Integer,Integer> runes() { return runes; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof RunePouchEvidence)) return false;
		RunePouchEvidence o = (RunePouchEvidence) other;
		return itemId == o.itemId && java.util.Objects.equals(runes, o.runes);
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, runes); }
	@Override public String toString() { return "RunePouchEvidence[" + "itemId=" + itemId + ", " + "runes=" + runes + "]"; }

    public static final RunePouchEvidence UNKNOWN=new RunePouchEvidence(0,Map.of());
    public RunePouchEvidence(int itemId, Map<Integer,Integer> runes) {
        runes=Map.copyOf(runes);
        if(itemId<0 || itemId==0 && !runes.isEmpty())throw new IllegalArgumentException("pouch witness");
        for(var e:runes.entrySet())if(e.getKey()<=0 || e.getValue()<=0)throw new IllegalArgumentException("positive runes");
		this.itemId = itemId;
		this.runes = runes;
	}
    // Exact usable RuneLite item IDs. A promissory note, placeholder or damaged form is not a pouch.
    private static final Map<Integer,String> NAMES=Map.of(12791,"Rune pouch",24416,"Rune pouch (l)",
        27281,"Divine rune pouch",27509,"Divine rune pouch (l)");
    public static boolean isPouch(int id) { return NAMES.containsKey(id); }
    public static boolean locked(int id) { return id==24416 || id==27509; }
    public static String label(int id) { return NAMES.get(id); }
    public static int capacity(int id) { return !isPouch(id) ? 0 : id==27281 || id==27509 ? 4 : 3; }

    /** One carried item and one coherent reading. Never infer its contents from a bank or saved loadout. */
    public static RunePouchEvidence read(Map<Integer,Long> inventory, java.util.function.IntUnaryOperator type,
                                         java.util.function.IntUnaryOperator quantity, java.util.function.IntUnaryOperator item) {
        if (inventory==null) return UNKNOWN;
        int pouch=0;
        for (int id:NAMES.keySet()) {
            long count=inventory.getOrDefault(id,0L);
            if (count==0) continue;
            if (count!=1 || pouch!=0) return UNKNOWN;
            pouch=id;
        }
        if (pouch==0) return UNKNOWN;
        Map<Integer,Integer> contents=new java.util.TreeMap<>();
        for (int slot=0;slot<capacity(pouch);slot++) {
            int kind=type.applyAsInt(slot), count=quantity.applyAsInt(slot);
            if (kind==0 && count==0) continue;
            if (kind<=0 || count<=0 || count>16000) return UNKNOWN;
            int id=item.applyAsInt(kind);
            if (!canStore(id)
                    || contents.put(id,count)!=null) return UNKNOWN;
        }
        return new RunePouchEvidence(pouch,contents);
    }

    public static boolean canStore(int itemId) {
        return gg.feral.burrow.inventory.SupplyCatalog.rune(itemId).isPresent()
            || SpellRuneAllocation.COMBINATIONS.containsKey(itemId);
    }

    /** An observed physical pouch can hide runes when no matching carried-content read exists. */
    public boolean contentsUnread(Map<Integer, ? extends Number> items, boolean carried) {
        for (var item : items.entrySet()) {
            if (!isPouch(item.getKey()) || item.getValue().longValue() <= 0) continue;
            if (!carried || item.getKey() != itemId || item.getValue().longValue() != 1) return true;
        }
        return false;
    }

    /** Combat resources only. Never add these runes to the physical bank, holdings or withdrawal grid. */
    static RunePouchEvidence forSpell(String boss, String method, BankEvidence evidence, AccountContext ctx) {
        var pouch=ctx.runePouch();
        if (!pouch.usable(evidence) || !ctx.membersEquipmentAllowedFor(boss) || EngineInventory.applies(boss,method)) return UNKNOWN;
        if (!BossRegistry.wilderness(boss)) return pouch;
        var risk=WildernessBestInBankPolicy.risk();
        if (risk==null || !locked(pouch.itemId) || risk.restricted(pouch.itemId,Map.of(),1)) return UNKNOWN;
        // The lock covers the pouch only. Check every stack at its actual quantity, including unrelated runes.
        for (var stack:pouch.runes.entrySet()) {
            int id=stack.getKey(), count=stack.getValue();
            if (risk.accountMode()==AccountModePreference.Mode.IRONMAN) {
                if (!evidence.bankStillOpen() || evidence.bank().getOrDefault(id,0)<count) return UNKNOWN;
            } else {
                long price=risk.prices().getOrDefault(id,0L);
                if (price<=0 || count>risk.budgetPerItem()/price) return UNKNOWN;
            }
        }
        return pouch;
    }

    /** Require two fully funded stacks. Never double-count a partial pouch stack and loose runes. */
    java.util.Set<Integer> covered(Map<Integer,Integer> costs) {
        if (costs==null || costs.size()<2 || runes.isEmpty()) return java.util.Set.of();
        java.util.Set<Integer> funded=new java.util.TreeSet<>();
        for (var cost:costs.entrySet())
            if (runes.getOrDefault(cost.getKey(),0)>=cost.getValue()*BossSupplyBudget.MIN_ATTACKS) funded.add(cost.getKey());
        return funded.size()>=2 ? funded : java.util.Set.of();
    }

    static String wildernessNote(BankEvidence original, AccountContext ctx, BestBankPlanner.Plan plan, WildernessDeathRisk risk) {
        int id=0;
        for (int candidate:new int[]{27509,24416,27281,12791}) {
            if (original.inventory().getOrDefault(candidate,0)>0) { id=candidate; break; }
            if (id==0 && original.combined().getOrDefault(candidate,0)>0) id=candidate;
        }
        if (id==0) return null;
        String prefix=label(id)+" · ";
        if (!locked(id)) return prefix+"Unlocked. Leave it banked to avoid losing the pouch and runes in PvP.";
        prefix+="Locked. Runes inside are still at risk in PvP. ";
        if (risk.restricted(id,Map.of(),1)) return prefix+"Outside Wilderness limits. "+risk.judge(id,1,Map.of(),1).reason();
        if (ctx==null || !ctx.runePouch().usable(original)) return prefix+"No verified carried contents. No casts credited.";
        if (forSpell(plan.boss(),plan.method(),original,ctx)==UNKNOWN) return prefix+"Rune risk exceeds the limit or is unverified.";
        for (var cell:plan.inventory()) if (LoadoutInventory.packed(cell) && cell.shown().id()==id)
            return prefix+"Covers multiple rune stacks in one slot.";
        return prefix+"No verified slot saving for this spell budget. Leave it banked.";
    }

    public boolean usable(BankEvidence evidence) {
        // P10: observing a carried pouch does NOT prove it contains usable runes.
        // Keep physical pouch identity distinct from its witnessed nonempty contents.
        return isPouch(itemId) && !runes.isEmpty() && runes.size()<=capacity(itemId)
            && runes.values().stream().allMatch(count -> count<=16000) && evidence!=null
            && evidence.carriedObserved() && !evidence.stale()
            && evidence.inventory().getOrDefault(itemId,0)==1;
    }
}
