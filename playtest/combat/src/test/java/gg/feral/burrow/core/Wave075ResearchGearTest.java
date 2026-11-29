package gg.feral.burrow.core;

import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.core.VerifiedOutfitterCatalog.Item;
import java.util.List;

/** Independent, executable W07.5 development regressions. No player account or live bank access. */
public final class Wave075ResearchGearTest {
  private static void check(boolean ok,String msg) { if(!ok) throw new AssertionError(msg); }
  private static int id(Item item){return item == null ? -1 : item.id();}
  private static void ratBone(String boss,String method,int weapon,int ammo) {
    check(StyleMethodPicker.isProvisional(boss,method,Tier.RECOMMENDED),boss+" rat-bone stays provisional");
    var selection=TieredOutfitterCatalog.find(boss,method,Tier.RECOMMENDED);
    check(selection!=null,boss+" rat-bone example");
    var p=selection.profile();
    check(id(p.gear().get(4))==weapon,boss+" rat-bone weapon");
    check(ammo<0 || id(p.gear().get(3))==ammo,boss+" rat-bone ammo");
    check(p.notes().stream().anyMatch(n->n.contains("RESEARCH DRAFT")),boss+" draft gate");
    check(p.gear().stream().noneMatch(item->item!=null && (item.id()==1169 || item.id()==579)),boss+" must not copy Brutus");
  }
  private static void profile(String boss,String method,int weapon,int ammo) {
    var choice=StyleMethodPicker.choose(boss,
        method.startsWith("Ranged")?CombatStyle.RANGED:CombatStyle.MAGIC,"",Tier.RECOMMENDED);
    check(choice!=null && choice.method().equals(EngineStyleMethods.MAGIC),boss+" owned magic routing");
    check(choice.coverage()==StyleMethodPicker.Coverage.ENGINE_ONLY,boss+" style chip must reach owned search");
    check(!StyleMethodPicker.isProvisional(boss,choice.method(),choice.gearTier()),boss+" owned search must not be provisional");
    check(StyleMethodPicker.isProvisional(boss,method,Tier.RECOMMENDED),boss+" may not feed Bank O");
    var selection=TieredOutfitterCatalog.find(boss,method,Tier.RECOMMENDED);
    check(selection!=null,boss+" must have a gear example");
    var p=selection.profile();
    check(p.gear().size()==11 && p.inventory().size()==28,boss+" 11+28 geometry");
    check(id(p.gear().get(4))==weapon,boss+" wrong weapon ID");
    check(ammo < 0 || id(p.gear().get(3))==ammo,boss+" incompatible ammo ID");
    check(p.notes().stream().anyMatch(n->n.contains("RESEARCH DRAFT")),boss+" missing source gate");
    check(TieredOutfitterCatalog.find(boss,method,Tier.ENTRY)==null,boss+" invented Entry gear");
    check(TieredOutfitterCatalog.find(boss,method,Tier.OPTIMAL)==null,boss+" invented Optimal gear");
  }
  private static boolean inventoryHasId(List<Item> items,int wanted) {
    return items.stream().anyMatch(i -> i!=null && i.id()==wanted);
  }
  public static void main(String[]args) {
    // Style chips use the owned engine search. The rat-bone rows stay explicit provisional drafts.
    var ranged=StyleMethodPicker.choose("Scurrius",CombatStyle.RANGED,"",Tier.RECOMMENDED);
    var magic=StyleMethodPicker.choose("Scurrius",CombatStyle.MAGIC,"",Tier.RECOMMENDED);
    check(ranged!=null && ranged.method().equals("Ranged · engine-only") && ranged.coverage()==StyleMethodPicker.Coverage.ENGINE_ONLY,
        "Scurrius ranged chip");
    check(magic!=null && magic.method().equals("Magic · engine-only") && magic.coverage()==StyleMethodPicker.Coverage.ENGINE_ONLY,
        "Scurrius magic chip");
    check(!StyleMethodPicker.isProvisional("Scurrius",ranged.method(),Tier.RECOMMENDED),"owned ranged search");
    ratBone("Scurrius","Ranged · rat-bone option",28794,892);
    ratBone("Scurrius","Magic · rat-bone option",28796,-1);
    profile("Giant Mole","Earth magic",1385,-1);
    var scurR=TieredOutfitterCatalog.find("Scurrius","Ranged · rat-bone option",Tier.RECOMMENDED).profile();
    var scurM=TieredOutfitterCatalog.find("Scurrius","Magic · rat-bone option",Tier.RECOMMENDED).profile();
    var moleM=TieredOutfitterCatalog.find("Giant Mole","Earth magic",Tier.RECOMMENDED).profile();
    check(scurR.gear().get(6)==null,"Bone bow must not equip shield");
    check(scurM.gear().get(3)==null,"Powered bone staff must not require external equipped ammo");
    check(scurM.notes().stream().anyMatch(n->n.contains("PRECHARGED")),"Must verify staff stored charges");
    check(inventoryHasId(moleM.inventory(),556)&&inventoryHasId(moleM.inventory(),562),"Earth Bolt rune budget");
    check(inventoryHasId(moleM.inventory(),4550),"Mole light must be LIT lantern ID 4550");
    var preloaded=BestBankPreloader.knownProfiles();
    for(var boss:List.of("Scurrius","Giant Mole","Obor","Bryophyta"))
      for(var method:TieredOutfitterCatalog.methods(boss))
        if(StyleMethodPicker.isProvisional(boss,method,Tier.RECOMMENDED))
          check(preloaded.stream().noneMatch(k->k.boss().equals(boss)&&k.method().equals(method)),
              "provisional research leaked into Best in Bank preloader: "+boss+"/"+method);
    for(var boss:List.of("Obor","Bryophyta")) {
      int key=boss.equals("Obor")?20754:22374;
      for(var style:List.of(CombatStyle.RANGED,CombatStyle.MAGIC)) {
        // OUTFITTER-SWEEP-01 (owner sweep 2026-11-17): a style click now opens the owned Gear Lab search; the keyless
        // research example remains a selectable method and keeps its caveats.
        var choice=StyleMethodPicker.choose(boss,style,"",Tier.RECOMMENDED);
        check(choice!=null && choice.coverage()==StyleMethodPicker.Coverage.ENGINE_ONLY,boss+" style click must open the owned search");
        var engine=TieredOutfitterCatalog.find(boss,choice.method(),Tier.RECOMMENDED).profile();
        check(!inventoryHasId(engine.inventory(),key),boss+" owned search cannot demand chest key every fight");
        var research=TieredOutfitterCatalog.methods(boss).stream().filter(m->StyleMethodPicker.isProvisional(boss,m,Tier.RECOMMENDED)
            && MethodStyles.of(boss,m).primary()==style).findFirst().orElse(null);
        check(research!=null,boss+" research example must stay selectable");
        var p=TieredOutfitterCatalog.find(boss,research,Tier.RECOMMENDED).profile();
        check(!inventoryHasId(p.inventory(),key),boss+" cannot demand chest key every fight");
        check(p.notes().stream().anyMatch(n->n.contains("FIRST ACCESS")),boss+" missing permanent first-access caveat");
      }
    }
    System.out.println("Wave075ResearchGearTest PASS: 3 styles, 4 keyless follow-up examples, provisional bank gates, lit light");
  }
}
