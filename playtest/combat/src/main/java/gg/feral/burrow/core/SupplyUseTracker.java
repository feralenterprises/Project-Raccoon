package gg.feral.burrow.core;

import gg.feral.burrow.inventory.SupplyCatalog;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Consumption requires BOTH an Eat/Drink action and its matching inventory change in the same login. */
public final class SupplyUseTracker {
    private static final int HALF_SUMMER_PIE = 7220;
    public static final class Use {
        private final int itemId;
        private final String name;
        Use(int itemId, String name) { this.itemId = itemId; this.name = name; }
        public int itemId() { return itemId; }
        public String name() { return name; }
    }

    private static final class Pending {
        final Object scope;
        final int id;
        final SupplyCatalog.Family family;
        final Map<Integer, Integer> before;
        final long tick;
        final boolean potion;

        Pending(Object scope, int id, SupplyCatalog.Family family, Map<Integer, Integer> before, long tick, boolean potion) {
            this.scope = scope;
            this.id = id;
            this.family = family;
            this.before = before;
            this.tick = tick;
            this.potion = potion;
        }
    }
    private final Map<String,Pending> pending=new LinkedHashMap<>();
    public boolean pending(){return !pending.isEmpty();}
    public void clear(){pending.clear();}
    public void action(Object scope,String option,int id,Map<Integer,Integer> before,long tick){
        String action=option==null?"":option.toLowerCase(Locale.ROOT);
        if (!action.equals("eat") && !action.equals("drink")) {
            if (inventoryMovement(action)) clear();
            return;
        }
        var family=SupplyCatalog.family(id).orElse(null);
        if (id == HALF_SUMMER_PIE) family = SupplyCatalog.SUMMER_PIE;
        if(scope==null || family==null || before.getOrDefault(id,0)<=0)return;
        boolean potion=family.potion();
        if(potion?!action.equals("drink"):!action.equals("eat") || family.role()!=SupplyCatalog.Role.FOOD)return;
        pending.put(potion?family.key():"food-"+id,new Pending(scope,id,family,Map.copyOf(before),tick,potion));
    }
    private static boolean inventoryMovement(String option) {
        return option.startsWith("drop") || option.startsWith("destroy") || option.startsWith("deposit")
            || option.startsWith("withdraw") || option.startsWith("decant") || option.startsWith("empty")
            || option.startsWith("wield") || option.startsWith("wear") || option.startsWith("remove")
            || option.startsWith("trade") || option.startsWith("use") || option.startsWith("mix");
    }

    public List<Use> observe(Object scope,Map<Integer,Integer> after,long tick,boolean bankOpen){
        if(bankOpen){clear();return List.of();}
        List<Use> out=new ArrayList<>();
        var it=pending.values().iterator();
        while(it.hasNext()){
            var p=it.next();if(p.scope!=scope || tick-p.tick>(p.potion ? 4 : 2) || tick<p.tick){it.remove();continue;}
            long decrease;
            if(p.potion) {
                long before=0,now=0;for(var item:p.family.items()){
                    before+=(long)p.before.getOrDefault(item.id(),0)*item.doses();now+=(long)after.getOrDefault(item.id(),0)*item.doses();
                }
                decrease=before-now;
            } else {
                decrease=(long)p.before.getOrDefault(p.id,0)-after.getOrDefault(p.id,0);
                if (p.id == SupplyCatalog.SUMMER_PIE.primary().id() && decrease == 1 &&
                        after.getOrDefault(HALF_SUMMER_PIE, 0) - p.before.getOrDefault(HALF_SUMMER_PIE, 0) != 1) {
                    it.remove();
                    continue;
                }
            }
            if (p.potion && decrease == 1) {
                int dose = p.family.items().stream().filter(item -> item.id() == p.id)
                    .findFirst().orElseThrow().doses();
                boolean consumedVariant = p.before.getOrDefault(p.id, 0) - after.getOrDefault(p.id, 0) == 1;
                boolean returnedVariant = dose == 1 || p.family.items().stream().anyMatch(item ->
                    item.doses() == dose - 1 && after.getOrDefault(item.id(), 0) - p.before.getOrDefault(item.id(), 0) == 1);
                if (!consumedVariant || !returnedVariant) { it.remove(); continue; }
            }
            if(decrease==1){
                String name=p.potion?p.family.name()+" (doses)":p.id == HALF_SUMMER_PIE ? "Half a summer pie (bites)" :
                    p.family.name()+(p.family.key().contains("pie")?" (bites)":"");
                out.add(new Use(p.potion ? p.family.primary().id() : p.id, name));it.remove();
            } else if (decrease != 0 && !awaitingPotionVariant(p, after)) it.remove();
        }
        return List.copyOf(out);
    }
    private static boolean awaitingPotionVariant(Pending pending, Map<Integer,Integer> after) {
        if (!pending.potion) return false;
        return pending.family.items().stream().allMatch(item -> {
            int expected = item.id() == pending.id ? 1 : 0;
            return pending.before.getOrDefault(item.id(), 0) - after.getOrDefault(item.id(), 0) == expected;
        });
    }

}
