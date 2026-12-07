// PF-G-R3-Q independent acceptance probe (research harness, not product code). Build against the candidate classes:
// javac -cp <r02test:r02:main> R3AcceptanceProbe.java && java -cp .:<cp> R3AcceptanceProbe
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.*;
import java.util.*;
@SuppressWarnings("unchecked")
public class R3AcceptanceProbe {
  static Map<String,Object> node(Map<String,Object> plan,String id){ for(Object o:(List<Object>)plan.get("nodes")){Map<String,Object> n=(Map<String,Object>)o; if(id.equals(n.get("id"))) return n;} return null; }
  static Map<String,Object> acct(Map<String,Object> bank, boolean current, Map<String,String> quests){
    Map<String,Object> m=new LinkedHashMap<>(); m.put("name","probe"); Map<String,Object> sk=new LinkedHashMap<>();
    for(String s:new String[]{"ATTACK","STRENGTH","DEFENCE","HITPOINTS","RANGED","PRAYER","MAGIC","COOKING","WOODCUTTING","FLETCHING","FISHING","FIREMAKING","CRAFTING","SMITHING","MINING","HERBLORE","AGILITY","THIEVING","SLAYER","FARMING","RUNECRAFT","HUNTER","CONSTRUCTION","SAILING"}){Map<String,Object> e=new LinkedHashMap<>(); e.put("level",99L); sk.put(s,e);}
    m.put("skills",sk); m.put("quests",new LinkedHashMap<>(quests)); m.put("questsComplete",true);
    if(bank!=null){m.put("bank",bank); m.put("bankComplete",current); if(!current) m.put("bankNote","saved 3 h ago"); m.put("carried",new LinkedHashMap<>());}
    return m;
  }
  static void check(String n, boolean ok){ System.out.println((ok?"PASS ":"FAIL ")+n); }
  public static void main(String[] a) throws Exception {
    GoalPlanner p=new GoalPlanner(Knowledge.bundled());
    Map<String,Object> b12=new LinkedHashMap<>(); b12.put("560",12L);
    // 1. Shared objectives never double-count consumed stock: DT2 needs 8, A Tail of Two Cats 5 -> 13 across both.
    Map<String,Object> set=p.planObjectives(Arrays.asList("DESERT_TREASURE_II","A_TAIL_OF_TWO_CATS"), new Account(acct(b12,true,Map.of())), false);
    Map<String,Object> d=(Map<String,Object>) node(set,"item:[560]:8").get("detail");
    System.out.println("  set death runes: status="+node(set,"item:[560]:8").get("status")+" planDemand="+d.get("planDemand")+" sub="+node(set,"item:[560]:8").get("sub"));
    Map<String,Object> solo=p.plan("DESERT_TREASURE_II", new Account(acct(b12,true,Map.of())), false);
    System.out.println("  solo death runes: status="+node(solo,"item:[560]:8").get("status")+" sub="+node(solo,"item:[560]:8").get("sub"));
    check("XOBJ-DC 12 death runes cover DT2 alone (8) but not DT2 + Two Cats (13) planned together",
      "DONE".equals(node(solo,"item:[560]:8").get("status")) && !"DONE".equals(node(set,"item:[560]:8").get("status")));
    // 2. Single-goal results preserved: every node of the solo plan exists in the set with the same status, except shared-demand items.
    int diff=0, total=0; List<String> ex=new ArrayList<>();
    for(Object o:(List<Object>)solo.get("nodes")){Map<String,Object> n=(Map<String,Object>)o; Map<String,Object> s=node(set,(String)n.get("id")); total++;
      if(s==null || !Objects.equals(s.get("status"),n.get("status"))){ Map<String,Object> dd=s==null?null:(Map<String,Object>)s.get("detail"); if(s!=null && "ITEM".equals(s.get("kind")) && dd.get("planDemand")!=null) continue; diff++; if(ex.size()<5) ex.add(n.get("id")+" "+n.get("status")+"->"+(s==null?null:s.get("status")));}}
    check("SOLO-1 objective sets preserve every single-goal node and status (shared-demand items excepted): "+diff+"/"+total+" "+ex, diff==0);
    Map<String,Object> sp=(Map<String,Object>)((Map<String,Object>)((Map<String,Object>)set.get("objectives")).get("goals")).get("DESERT_TREASURE_II");
    check("SOLO-2 per-objective completion equals single-goal completion", ((Map<String,Object>)sp.get("progress")).equals(solo.get("progress")));
    // 3. No false completion from unknown combat readiness: every requirement met, every item owned, quest unfinished.
    Map<String,Object> rich=new LinkedHashMap<>(); for(Object o:(List<Object>)solo.get("nodes")){Map<String,Object> n=(Map<String,Object>)o; if("ITEM".equals(n.get("kind"))) for(Object id:(List<Object>)((Map<String,Object>)n.get("detail")).get("itemIds")) rich.put(String.valueOf(id),100000L);}
    Map<String,String> qs=new LinkedHashMap<>(); for(Object o:(List<Object>)solo.get("nodes")){Map<String,Object> n=(Map<String,Object>)o; Object qid=((Map<String,Object>)n.get("detail")).get("questId"); if(("QUEST".equals(n.get("kind"))||"MINIQUEST".equals(n.get("kind"))) && qid!=null && !"DESERT_TREASURE_II".equals(qid)) qs.put((String)qid,"FINISHED");}
    Map<String,Object> ready=p.plan("DESERT_TREASURE_II", new Account(acct(rich,true,qs)), false);
    Map<String,Object> pg=(Map<String,Object>)ready.get("progress");
    System.out.println("  ready-but-unfinished progress: "+pg+" goal="+node(ready,"quest:DESERT_TREASURE_II").get("status"));
    boolean fightDone=false; for(Object o:(List<Object>)ready.get("nodes")){Map<String,Object> n=(Map<String,Object>)o; if("FIGHT".equals(n.get("kind")) && "DONE".equals(n.get("status"))) fightDone=true;}
    check("FIGHT-2 unknown combat readiness never completes: no fight DONE, destination not DONE, progress below 100%",
      !fightDone && !"DONE".equals(node(ready,"quest:DESERT_TREASURE_II").get("status")) && ((Integer)pg.get("done"))<((Integer)pg.get("total")));
    // 4. Current vs historical evidence: the same bank saved (historical) proves nothing about now.
    Map<String,Object> hist=p.plan("DESERT_TREASURE_II", new Account(acct(rich,false,qs)), false);
    Map<String,Object> ph=(Map<String,Object>)hist.get("progress");
    System.out.println("  historical-bank progress: "+ph);
    check("EVID-1 a historical bank turns owned items into unknown, never done or zero; the total is unchanged",
      "UNKNOWN".equals(node(hist,"item:[560]:8").get("status")) && ph.get("total").equals(pg.get("total")) && ((Integer)ph.get("unknown"))>((Integer)pg.get("unknown")));
    Map<String,Object> none=p.plan("DESERT_TREASURE_II", new Account(acct(null,false,qs)), false);
    check("EVID-2 no bank at all is unknown, not zero", "UNKNOWN".equals(node(none,"item:[560]:8").get("status")));
  }
}
