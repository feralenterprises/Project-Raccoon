package gg.feral.burrow.core;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.OwnedGearStats.Focus;
import gg.feral.burrow.bib.SlayerTask;
import java.util.*;
import gg.feral.burrow.core.BestBankPlanner.Plan;
import gg.feral.burrow.inventory.SupplyCatalog;
import gg.feral.burrow.inventory.SupplySubstitutes;

/** End-to-end qualification with fixed synthetic banks. No account files, network or live client. */
public final class EncounterQualification {
    private static ItemFacts facts;
    private static final Tier TIER = Tier.RECOMMENDED;
    private static final List<String> BOSSES=List.of("Blood Moon", "Blue Moon", "Eclipse Moon", "Zulrah", "Vorkath", "Giant Mole", "Commander Zilyana", "Scorpia");
    private static String method(String boss) {return boss.equals("Commander Zilyana")?"Wiki · Ranged":TieredOutfitterCatalog.methods(boss).get(0);}
    private static AccountContext account(int level){
        Map<String,Integer> levels=new HashMap<>();
        for(String skill:List.of("Attack","Defence","Strength","Magic","Prayer","Ranged","Slayer","Agility","Hunter","Cooking","Fishing","Herblore","Mining","Hitpoints"))levels.put(skill,level);
        Map<String,String> quests=new HashMap<>();
        for(String name:List.of("Dragon Slayer I","Dragon Slayer II","Regicide","Perilous Moons","Recipe for Disaster","Monkey Madness I","Desert Treasure I","The Fremennik Isles","The Fremennik Trials","Animal Magnetism"))quests.put(name,"FINISHED");
        return new AccountContext(levels,quests).withWorldAccess(gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.MEMBERS);
    }
    private static Map<Integer,Integer> stock(int level) {
        Map<Integer,Integer> map=new TreeMap<>();
        for(int id:new int[]{
            4151,8850,12954,1187,1201,10551,4720,4722,10828,4708,4712,4714,4753,4757,4759,
            4736,4738,2497,2503,1135,1007,6570,10499,6585,1725,1712,7462,3105,11840,6737,
            2550,12601,12603,12605,11773,10887,11905,11907,9185,11235,1540,9672,9674,9676,9678,
            6889,2412,4087,3755,4091,4093,4097,1523,11941,952,4701,12625,2434,2444,6685,
            24598,385,24589,2446,29784,22209,12913,8013})map.put(id,10);
        if(level>=90)for(int id:new int[]{
            11832,11834,11826,11828,11830,19553,19547,19544,19720,22249,21012,11283,22003,12002,12821,
            13235,13237,13239,22981,21295,21006,11791,12904,12926,12902,12853,12692,21633,24417,22461,
            21791,22322,12018,13263,12000})map.put(id,3);
        for(int id:new int[]{
            9243,9242,9144,21944,21946,560,565,556,557,554,555,562,558,561,563,
            24607})map.put(id,2000);
        map.put(29784,12);map.put(385,100);map.put(24589,100);return map;
    }
    private static BankEvidence bank(Map<Integer,Integer> stock){return new BankEvidence(stock,Map.of(),Map.of(),BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT,100,true,false,100,true);}
    private static WildernessDeathRisk risk(Map<Integer,Integer> stock){
        Map<Integer,Long> prices=new HashMap<>();stock.keySet().forEach(id->prices.put(id,100L));
        return WildernessDeathRisk.standardRules().withAccountMode(AccountModePreference.Mode.MAIN).withPrices(prices).withKit(100000,3);
    }

    private static Plan plan(String boss, Map<Integer,Integer> stock, AccountContext account, Focus focus) {
        var plan = BestBankPlanner.plan(boss, method(boss), TIER, bank(stock), account, facts, Map.of(), Map.of(), focus);
        assert plan.inventory().size() == 28 && plan.usedSlots() + plan.freeSlots() == 28;
        assert plan.usedSlots() == plan.inventory().stream().filter(LoadoutInventory::packed).count();
        Map<Integer,Integer> taken = new HashMap<>();
        for (var g : plan.gear()) if (g.status().physicallyOwned() && g.shown()!=null)
            taken.merge(g.shown().id(), Math.max(1,g.shown().amount()), Integer::sum);
        for (var c : plan.inventory()) if (LoadoutInventory.packed(c))
            taken.merge(c.shown().id(), c.shown().amount(), Integer::sum);
        taken.forEach((id,n) -> { assert n <= stock.getOrDefault(id,0) : boss+" overdraw "+id; });
        return plan;
    }

    private static int packed(Plan plan, int id) {
        return plan.inventory().stream().filter(c -> LoadoutInventory.packed(c) && c.shown().id()==id)
            .mapToInt(c -> c.shown().amount()).sum();
    }

    private static void compare(int level) {
        Map<Integer,Integer> stock = stock(level);
        var ctx = account(level);
        var ev = bank(stock);
        WildernessBestInBankPolicy.enable(risk(stock));
        for (String boss : BOSSES) {
            String method = method(boss);
            var profile = TieredOutfitterCatalog.find(boss,method,TIER).profile();
            double top = 0;
            int baseSlash = 0, basePrayer = 0;
            for (Focus mode : List.of(Focus.DPS,Focus.BALANCED,Focus.DEFENSIVE)) {
                var sel = FeralGearLabBestBank.select(boss,method,TIER,profile,ev,ctx,Map.of(),mode,
                    SlayerTask.UNKNOWN,AttackType.ANY_MELEE,CombatAssumptions.DEFAULT);
                assert sel.ok() : sel.failure();
                double dps = sel.damagePerSecond();
                int slash=0, stab=0, crush=0, ranged=0, magic=0, prayer=0;
                StringJoiner gear = new StringJoiner(", ");
                for (var item : sel.worn()) if (item != null) {
                    var g = TptOptimizerBridge.catalogItem(item.catalogueId());
                    gear.add(item.name());
                    slash+=g.getSlashDef(); stab+=g.getStabDef(); crush+=g.getCrushDef();
                    ranged+=g.getRangedDef(); magic+=g.getMagicDef(); prayer+=g.getPrayerBonus();
                }
                if (mode == Focus.DPS) { top=dps; baseSlash=slash; basePrayer=prayer; }
                assert dps>0 && dps<=top+1e-8 : boss+" DPS order";
                double floor = boss.equals("Blood Moon") ? .88 : boss.equals("Giant Mole") ? .96 :
                    Set.of("Scorpia","Zulrah","Vorkath").contains(boss) ? .94 : .92;
                assert dps+1e-8 >= top*(mode==Focus.DEFENSIVE ? .80 : floor) : boss+" floor";
                if (boss.equals("Blood Moon") && level==78 && mode!=Focus.DPS) {
                    assert dps < top*.99 && slash >= baseSlash+25 : "Blood Moon trade missing";
                    if (mode==Focus.DEFENSIVE) assert slash >= baseSlash+70;
                }
                if (boss.equals("Giant Mole") && mode==Focus.BALANCED) assert prayer>basePrayer;
                if (boss.equals("Vorkath")) {
                    assert sel.at(1).itemId()==10499 && sel.at(6)!=null;
                    assert sel.at(3).quantity() >= BossSupplyBudget.MIN_ATTACKS;
                }
                Plan plan=plan(boss,stock,ctx,mode);
                assert plan.blockers().isEmpty() : boss+" "+plan.blockers();
                for (int i=0;i<11;i++) if (sel.at(i)!=null)
                    assert plan.gear().get(i).shown().id()==sel.at(i).itemId() : boss+" final gear drift";
                if (mode!=Focus.DPS) assert plan.options().stream().anyMatch(line -> line.contains("weighted defence,"));
                System.out.printf(Locale.ROOT,"%d %s %s %.4f %d/%d/%d/%d/%d/%d %s%n",
                    level,boss,mode,dps,slash,stab,crush,ranged,magic,prayer,gear);
            }
        }
    }

    private static AccountContext skills(int cook,int fish,int hunt,int herb) {
        var original=account(78);
        var levels=new TreeMap<>(original.realLevels());
        levels.put("Cooking",cook); levels.put("Fishing",fish); levels.put("Hunter",hunt);
        if (herb>0) levels.put("Herblore",herb); else levels.remove("Herblore");
        return new AccountContext(levels,original.questStates());
    }

    private static void camps() {
        var stock=stock(78);
        for (String boss:List.of("Blood Moon","Blue Moon","Eclipse Moon")) {
            for (AccountContext ctx:List.of(skills(30,20,19,38),skills(30,19,20,38))) {
                var plan=plan(boss,stock,ctx,Focus.BALANCED);
                assert plan.shortages().isEmpty() : plan.shortages();
                assert packed(plan,385)==0 && packed(plan,2434)==0 && plan.freeSlots()>=24;
                var route=PrePotRoutine.plan(boss,method(boss),TIER,bank(stock),null,null,ctx,ctx.worldAccess());
                assert route.steps().size()==3 && route.steps().stream().allMatch(s ->
                    s.itemId()==0 && s.stock()==PrePotRoutine.Stock.INSTRUCTION);
                assert route.steps().get(1).detail().contains(ctx.levelOf("Hunter")==20 ? "moss lizards":"bream");
                assert route.steps().get(2).detail().contains("grubs");
            }
            var low=plan(boss,stock,skills(29,20,20,37),Focus.BALANCED);
            assert packed(low,385)==10 && packed(low,2434)==2;
            assert low.checks().stream().anyMatch(s -> s.contains("30 Cooking"));
            var unknown=plan(boss,stock,skills(30,20,20,0),Focus.BALANCED);
            assert packed(unknown,385)==0 && packed(unknown,2434)==2;
            assert unknown.checks().stream().anyMatch(s -> s.contains("38 Herblore"));
            var food=plan(boss,stock,skills(30,19,19,38),Focus.BALANCED);
            assert packed(food,385)==10 && packed(food,2434)==0;
        }
        var blocked=plan("Blood Moon",stock,new AccountContext(account(78).realLevels(),
            Map.of("Perilous Moons","NOT_STARTED")),Focus.BALANCED);
        assert blocked.blockers().stream().anyMatch(s -> s.contains("Perilous Moons"));
    }

    private static void poison() {
        var ctx=account(95);
        var stock=stock(95);
        int sac=SupplyCatalog.ARAXYTE_VENOM_SAC.primary().id();
        assert SupplySubstitutes.bestOwned(2446,Map.of(sac,1)).isPresent();
        assert SupplySubstitutes.bestOwned(2446,Map.of(sac,1),true).isEmpty();
        assert SupplySubstitutes.bestOwned(12905,Map.of(sac,1)).isEmpty();
        assert !BossSupplyBudget.iceSacks("Zulrah","ice barrage",stock);
        assert !BossSupplyBudget.iceSacks("Scorpia","blood barrage",stock);
        assert !BossSupplyBudget.iceSacks("Scorpia","ice barrage",Map.of(24607,249));
        assert BossSupplyBudget.iceSacks("Scorpia","ice burst",Map.of(24607,250));
        stock.remove(12913); stock.remove(2446); stock.remove(565); stock.remove(560);
        for (int n : new int[]{12,1,35}) {
            stock.put(sac,n);
            WildernessBestInBankPolicy.enable(risk(stock));
            var p=plan("Scorpia",stock,ctx,Focus.BALANCED);
            assert p.blockers().isEmpty() : p.blockers();
            assert packed(p,sac)==Math.min(n,12) && packed(p,24607)==300;
            assert p.shortages().isEmpty() : p.shortages();
            assert p.inventory().stream().anyMatch(c -> LoadoutInventory.packed(c) && c.shown().id()==sac
                && c.note().contains("4 damage") && c.warning()==BestBankPlanner.SupplyWarning.CAUTION);
            assert packed(p,1523)==1 && packed(p,2503)==0 && packed(p,2497)==0;
            assert p.shortages().stream().noneMatch(s -> s.contains("venom sac"));
        }
        stock.remove(sac);
        var missing=plan("Scorpia",stock,ctx,Focus.BALANCED);
        assert missing.blockers().stream().anyMatch(s -> s.startsWith("Poison protection"));
        for (int id:new int[]{179,2448,5952,12913}) {
            stock.put(id,1);
            WildernessBestInBankPolicy.enable(risk(stock));
            var p=plan("Scorpia",stock,ctx,Focus.BALANCED);
            assert packed(p,id)==1 && p.blockers().isEmpty() : p.blockers();
            assert p.shortages().stream().noneMatch(s -> s.contains("venom sac"));
            stock.remove(id);
        }
        stock.put(sac,4);
        stock.put(24589,3);
        Map<Integer,Long> prices=new HashMap<>();
        stock.keySet().forEach(id -> prices.put(id,100L));
        prices.put(sac,30000L);
        prices.put(24607,400L);
        prices.put(2503,200000L);
        WildernessBestInBankPolicy.enable(risk(stock).withPrices(prices).withKit(100000,0),true);
        var restricted=plan("Scorpia",stock,ctx,Focus.BALANCED);
        assert packed(restricted,2503)==0 && packed(restricted,1523)==1 && packed(restricted,24589)<=3;
        assert packed(restricted,sac)==3 && packed(restricted,24607)==250;
        assert restricted.blockers().isEmpty() : restricted.blockers();
        var iron=ScorpiaSupplies.limit(bank(stock),WildernessDeathRisk.standardRules(),Map.of());
        assert iron.combined().get(sac)==2 && stock.get(sac)==4;
        WildernessBestInBankPolicy.disable();
        var gate=BestBankPlanner.plan("Scorpia",method("Scorpia"),TIER,bank(stock),ctx,facts);
        assert gate.verdict()==BestBankPlanner.Verdict.NOT_AVAILABLE_WILDERNESS;
    }

    private static void escapeSwitches() {
        var ctx=account(95);
        for (int[] fixture : new int[][]{{13072,13073,0,0},{4712,4714,1,0},{4091,4093,1,1}}) {
            var stock=stock(95);
            stock.remove(385); // Only blighted fish can fill released slots.
            for (int id:new ArrayList<>(stock.keySet())) {
                var item=TptOptimizerBridge.catalogEntryFor(id);
                if (item!=null && (item.getSlot()==gg.feral.burrow.gearlab.data.Slot.BODY
                    || item.getSlot()==gg.feral.burrow.gearlab.data.Slot.LEGS) && id!=2503 && id!=2497) stock.remove(id);
            }
            stock.put(fixture[0],1);
            stock.put(fixture[1],1);
            if (fixture[0]==13072) { stock.put(11663,1); stock.put(8842,1); }
            var risk=risk(stock);
            WildernessBestInBankPolicy.enable(risk);
            var off=plan("Scorpia",stock,ctx,Focus.BALANCED);
            assert packed(off,2503)==0 && packed(off,2497)==0 && packed(off,24589)==21;
            long revision=WildernessBestInBankPolicy.revision();
            WildernessBestInBankPolicy.enable(risk,true);
            assert revision!=WildernessBestInBankPolicy.revision();
            var on=plan("Scorpia",stock,ctx,Focus.BALANCED);
            assert on.gear().get(5).shown().id()==fixture[0] && on.gear().get(7).shown().id()==fixture[1];
            assert packed(on,2503)==fixture[2] && packed(on,2497)==fixture[3];
            assert packed(on,24589)==packed(off,24589)-fixture[2]-fixture[3];
            for (var p:List.of(off,on)) {
                assert p.blockers().isEmpty() && p.usedSlots()==28 && p.shortages().isEmpty() : p.shortages();
                assert packed(p,1523)==1 && packed(p,29784)==12 && packed(p,24607)==300;
            }
            System.out.println("Scorpia "+on.gear().get(5).shown().name()+" body/chaps "+packed(on,2503)+"/"+packed(on,2497)
                +" mantas off/on "+packed(off,24589)+"/"+packed(on,24589));
            if (fixture[0]!=4091) continue;
            var single=ScorpiaSupplies.switches(on.gear(),bank(stock),ctx,stock,1);
            assert single.size()==1 && single.get(0).shown().id()==2503 && single.get(0).note().contains("+25");
            assert ScorpiaSupplies.switches(on.gear(),bank(stock),ctx,stock,0).isEmpty();
            assert ScorpiaSupplies.switches(on.gear(),bank(stock),account(60),stock,2).isEmpty();
            assert ScorpiaSupplies.switches(on.gear(),bank(stock),AccountContext.UNKNOWN,stock,2).isEmpty();
            stock.put(2503,1);
            stock.put(2497,1);
            WildernessBestInBankPolicy.enable(WildernessDeathRisk.standardRules(),true);
            assert ScorpiaSupplies.switches(on.gear(),bank(stock),ctx,stock,2).isEmpty();
            WildernessBestInBankPolicy.enable(risk.withPrices(Map.of(2503,200000L)),true);
            assert ScorpiaSupplies.switches(on.gear(),bank(stock),ctx,stock,2).isEmpty();
            WildernessBestInBankPolicy.disable();
            assert WildernessBestInBankPolicy.escapeRisk()==null;
        }
    }

    private static void boundaries() {
        var ev=bank(stock(78));
        var profile=TieredOutfitterCatalog.find("Blood Moon",method("Blood Moon"),TIER).profile();
        for (int herb:new int[]{38,44,45,54,55}) {
            var selection=FeralGearLabBestBank.select("Blood Moon",method("Blood Moon"),TIER,profile,
                ev,skills(30,20,20,herb),Map.of(),Focus.BALANCED,SlayerTask.UNKNOWN,AttackType.ANY_MELEE,
                CombatAssumptions.DEFAULT);
            assert selection.trace().boostedLevels().get("attack")== (herb>=45 ? 94 : 88);
            assert selection.trace().boostedLevels().get("strength")== (herb>=55 ? 94 : 88);
        }
        // No alternative in storage. The same setup must be returned without a synthetic change.
        var only=bank(Map.of(4151,1));
        for (Focus mode:List.of(Focus.DPS,Focus.BALANCED,Focus.DEFENSIVE)) {
            var pick=FeralGearLabBestBank.select("Blood Moon",method("Blood Moon"),TIER,profile,
                only,account(78),Map.of(),mode,SlayerTask.UNKNOWN,AttackType.SLASH,
                new CombatAssumptions(Set.of(),false,false,true,true,true,null));
            assert pick.ok() && pick.at(4).itemId()==4151 && pick.worn().stream().filter(Objects::nonNull).count()==1;
        }
    }

    public static void main(String[] args) {
        TptOptimizerBridge.useGson(new com.google.gson.Gson());
        facts=ItemFacts.catalogDerived();
        try {
            compare(78);
            compare(95);
            boundaries();
            camps();
            poison();
            escapeSwitches();
            System.out.println("PASS objectives, camps, protection, Wilderness and allocation");
        } finally {
            WildernessBestInBankPolicy.disable();
        }
    }
}
