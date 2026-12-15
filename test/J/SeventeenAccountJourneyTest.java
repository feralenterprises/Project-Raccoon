package com.feralenterprises.raccoon.production;

import com.feralenterprises.raccoon.playtest.r02.assembly.R02Composition;
import com.feralenterprises.raccoon.playtest.r02.combat.BurrowCombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.shared.*;
import com.feralenterprises.raccoon.ui.asset.*;
import com.feralenterprises.raccoon.ui.component.StateNotice;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import javax.swing.SwingUtilities;

/** TPT-E2E-017: synthetic account journeys; no production account files or game login.
 * Exercises actual packaged routes, fixture publication, account transitions, and combat advisor.
 * Client event adapters, native feeds and real sprites need a separate live/replay qualification. */
public final class SeventeenAccountJourneyTest {
    static final Instant NOW = Instant.parse("2026-12-15T19:00:00Z");
    static final String SRC = "synthetic E2E-017";
    static final int[] BASIC = {1277,1153,1115,1067,1175,1731,882,841,556,558,315,995};
    static final int[] EARLY = {1333,1305,1127,1079,1163,1201,1725,3105,861,9185,9142,385,379,2434,2440,2442,2444,556,554,555,558,562};
    static final int[] MID = {4151,8850,12954,10551,4720,4722,10828,4708,4712,4714,2497,2503,1135,10499,6585,7462,11840,6737,11905,11235,9243,560,565,566,9075,13441,3144,6685,12695,12625,8013,12791,2434,2444,385};
    static final int[] LATE = {11832,11834,11826,11828,11830,19553,19547,19544,19720,22249,21012,11283,22003,12002,12821,13235,13237,13239,22981,21295,21006,11791,12904,12926,12902,12853,12692,21633,24417,22461,21791,22322,12018,13263,12000,11804,13576,11865,12006,11802,22978,21003,13652,12924,19675,11785,20997,22325,21015,24607,24589,29784,3024,27509,24416,21944,21946};
    static final class Profile {
        final String name, region, boss, style, spellbook;
        final FixtureSnapshot.AccountType type;
        final boolean member;
        final int combat, skilling, prayer, slayer, tier, kc;
        final ContainerState bank;
        final List<String> quests;
        Profile(String n,String region,FixtureSnapshot.AccountType type,boolean member,int combat,int skilling,int prayer,int slayer,int tier,ContainerState bank,String boss,String style,int kc,String spellbook,String... quests) {
            this.name=n;this.region=region;this.type=type;this.member=member;this.combat=combat;this.skilling=skilling;this.prayer=prayer;this.slayer=slayer;this.tier=tier;this.bank=bank;this.boss=boss;this.style=style;this.kc=kc;this.spellbook=spellbook;this.quests=List.of(quests);
        }
        String key(){return boss.toLowerCase(Locale.ROOT).replace("'","").replaceAll("[^a-z0-9]+","-");}
    }
    static final FixtureSnapshot.AccountType R=FixtureSnapshot.AccountType.REGULAR,I=FixtureSnapshot.AccountType.IRONMAN,H=FixtureSnapshot.AccountType.HARDCORE,U=FixtureSnapshot.AccountType.ULTIMATE,G=FixtureSnapshot.AccountType.GROUP;
    static final ContainerState C=ContainerState.CURRENT,S=ContainerState.HISTORICAL,N=ContainerState.UNAVAILABLE,P=ContainerState.INCOMPLETE;
    static final List<Profile> PROFILES=List.of(
        new Profile("01 Fresh F2P","Lumbridge",R,false,1,1,1,1,0,N,"Obor","melee",0,"standard"),
        new Profile("02 F2P veteran","Varrock sewers",R,false,45,35,31,1,1,C,"Bryophyta","melee",3,"standard","Dragon Slayer I"),
        new Profile("03 Fresh iron","Wintertodt",I,true,10,35,10,1,0,C,"Scurrius","melee",0,"standard","Cook's Assistant"),
        new Profile("04 Early hardcore","Gnome Stronghold",H,true,40,45,43,20,1,C,"Scurrius","melee",0,"standard","Tree Gnome Village"),
        new Profile("05 Ultimate iron","Ardougne",U,true,55,60,43,40,1,N,"Giant Mole","melee",0,"standard","Plague City"),
        new Profile("06 Group iron","Barrows",G,true,65,50,50,55,2,C,"Barrows","magic",35,"standard","Priest in Peril"),
        new Profile("07 Early member","Varrock",R,true,55,40,43,25,1,C,"Scurrius","melee",12,"standard","Dragon Slayer I"),
        new Profile("08 Questing iron","Tirannwn",I,true,70,65,55,60,2,C,"Zulrah","ranged",0,"standard","Dragon Slayer I","Underground Pass"),
        new Profile("09 Midgame iron","Zul-Andra",I,true,80,70,70,72,2,C,"Zulrah","magic",461,"standard","Regicide","Recipe for Disaster"),
        new Profile("10 Slayer specialist","Morytania",I,true,83,65,70,85,2,C,"Grotesque Guardians","melee",25,"standard","Priest in Peril"),
        new Profile("11 Supply starved","Ungael",I,true,85,65,70,80,1,C,"Vorkath","ranged",8,"standard","Dragon Slayer II","Dragon Slayer I"),
        new Profile("12 Skiller","Prifddinas",R,true,1,90,1,1,0,C,"Giant Mole","melee",0,"standard"),
        new Profile("13 Returning account","Falador",R,true,80,70,70,75,2,S,"Giant Mole","melee",100,"standard","Dragon Slayer I"),
        new Profile("14 Incomplete capture","God Wars Dungeon",R,true,85,70,70,80,2,P,"Commander Zilyana","ranged",15,"standard","Troll Stronghold"),
        new Profile("15 Wilderness mage","Scorpion Pit",I,true,90,75,77,85,2,C,"Scorpia","magic",20,"ancient","Desert Treasure I"),
        new Profile("16 Endgame main","Ungael",R,true,99,90,99,99,3,C,"Vorkath","ranged",2500,"standard","Dragon Slayer II","Dragon Slayer I","Recipe for Disaster"),
        new Profile("17 Endgame iron","Zul-Andra",I,true,99,95,90,99,3,C,"Zulrah","magic",2000,"lunar","Regicide","Lunar Diplomacy","Recipe for Disaster")
    );
    static String account(int i){return String.format(Locale.ROOT,"live-%012x",0x1700+i);}
    static Map<Integer,Long> stock(Profile p) {
        Map<Integer,Long> m=new LinkedHashMap<>();
        if(p.tier==0) for(int id:BASIC)m.put(id,1L);
        else {
            for(int id:BASIC)m.put(id,1L);
            for(int id:EARLY)m.put(id,1L);
            if(p.tier>=2)for(int id:MID)m.put(id,1L);
            if(p.tier>=3)for(int id:LATE)m.put(id,1L);
        }
        int supply=p.name.startsWith("11")?2:p.tier==0?10:p.tier==1?50:p.tier==2?300:2000;
        for(int id:new int[]{995,882,315,556,558})m.put(id,(long)supply);
        if(p.tier>=1)for(int id:new int[]{9142,385,379,2434,2440,2442,2444,554,555,562})m.put(id,(long)supply);
        if(p.tier>=2)for(int id:new int[]{9243,560,565,566,9075,13441,3144,6685,12695,12625})m.put(id,(long)supply);
        if(p.tier>=3)for(int id:new int[]{24607,24589,3024,21944,21946})m.put(id,(long)supply);
        return m;
    }
    static FixtureSnapshot snapshot(Profile p,int i,int epoch,int generation,long revision,boolean changed){
        Instant t=NOW.plusSeconds(revision);
        var b=FixtureSnapshot.builder(AccountScope.of(account(i),epoch)).generation(generation).revision(revision)
            .accountType(Evidence.verified(p.type,t,SRC)).membersWorld(Evidence.verified(p.member,t,SRC))
            .spellbook(Evidence.verified(p.spellbook,t,SRC)).questPoints(Evidence.count(p.quests.size()*2,t,SRC))
            .bankOpen(Evidence.verified(p.bank==C,t,SRC))
            .officialKc(p.key(),Evidence.count(p.kc+(changed?1:0),t,SRC))
            .activity(new ActivityObservation(changed?ActivityObservation.Mode.TRAVEL:p.bank==C?ActivityObservation.Mode.BANKING:ActivityObservation.Mode.IDLE,null,null,t,null,0,Evidence.verified(p.region,t,SRC)));
        for(String skill:AccountSkills.ALL){
            int level=List.of("attack","strength","defence","ranged","magic","hitpoints").contains(skill)?p.combat:p.skilling;
            if(skill.equals("hitpoints"))level=Math.max(10,level);
            if(skill.equals("prayer"))level=p.prayer;
            if(skill.equals("slayer"))level=p.slayer;
            if(skill.equals("agility")&&changed)level=Math.min(99,level+1);
            b.skill(skill,new SkillObservation(Evidence.count(level,t,SRC),Evidence.unknown()));
        }
        for(String q:List.of("Regicide","Dragon Slayer II","Priest in Peril","Desert Treasure I","Lunar Diplomacy"))
            b.quest(q,Evidence.verified(p.quests.contains(q)?QuestState.COMPLETE:QuestState.NOT_STARTED,t,SRC));
        for(String q:p.quests)b.quest(q,Evidence.verified(QuestState.COMPLETE,t,SRC));
        Map<Integer,Long> bank=stock(p);
        if(changed&&p.bank==C)bank.compute(995,(k,v)->v+1);
        b.container(p.bank==N?ContainerObservation.unavailable(Container.BANK):new ContainerObservation(Container.BANK,p.bank,t,SRC,bank));
        b.container(new ContainerObservation(Container.INVENTORY,ContainerState.CURRENT,t,SRC,Map.of(315,1L,995,1L)));
        b.container(new ContainerObservation(Container.EQUIPMENT,ContainerState.CURRENT,t,SRC,Map.of(1277,1L)));
        if(changed&&p.kc>0)b.obtainedCollectionItem(12922,Evidence.verified(true,t,SRC));
        return b.build();
    }
    static void check(boolean pass,String why){if(!pass)throw new AssertionError(why);}
    static void line(Profile p,String test,String result,String detail){
        System.out.println("JOURNEY|"+p.name+"|"+test+"|"+result+"|"+detail.replace('|','/').replace('\n',' '));
    }
    static final class Storage implements BurrowCombatAdvisor.LoadoutFiles{
        final Map<String,String> files=new ConcurrentHashMap<>();
        volatile String current;
        public String read(String f){return files.get(f);}
        public void replace(String f,String v){files.put(f,v);}
        public synchronized void compareAndReplace(String f,String expected,String v,BooleanSupplier valid)throws IOException{
            if(!valid.getAsBoolean()||!Objects.equals(expected,files.get(f)))throw new IOException("stale");
            files.put(f,v);
        }
        public BooleanSupplier binding(String account){return ()->account.equals(current);}
        public void capture(String key,String boss,String style,Consumer<CombatAdvisor.Loadout> done){done.accept(null);}
    }
    static void paint(R02Composition comp,RouteId route){
        comp.navigator().navigate(route.id());
        check(route.id().equals(comp.navigator().current()),"navigation "+route);
        check(comp.shell().currentHost()!=null,"missing host "+route);
        var shell=comp.shell();
        shell.setSize(263,900);shell.doLayout();
        BufferedImage img=new BufferedImage(263,900,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=img.createGraphics();
        try{shell.paint(g);}finally{g.dispose();}
    }
    static void runRouteShard(int from,int to)throws Exception{
        var catalogs=BundledSidebar.Catalogs.load();
        var ui=new UiContext((role,scale)->new Font("Dialog",Font.PLAIN,12),new AssetProvider(){
            public BufferedImage art(ArtKey k){return null;}
            public BufferedImage nativeSprite(NativeSprite s,Runnable r){return null;}
            public BufferedImage item(int id,int q,Runnable r){return null;}
            public String provenance(){return SRC;}
        });
        SwingUtilities.invokeAndWait(()->{
            R02Composition comp=new R02Composition(ui,catalogs.dispatcher,R02Assets.none(),catalogs.routes,true);
            try{
                check(comp.unregisteredRoutes().isEmpty(),"unregistered route");
                FixtureSnapshot prior=null;
                for(int i=from;i<to;i++){
                    Profile p=PROFILES.get(i);
                    int gen=catalogs.dispatcher.bind(),epoch=100+i;
                    FixtureSnapshot first=snapshot(p,i,epoch,gen,1,false);
                    comp.start(first);
                    check(comp.shell().scope().equals(first.scope()),"wrong scope "+p.name);
                    check(!comp.navigator().canGoBack(),"history crossed accounts");
                    if(prior!=null)check(!catalogs.dispatcher.publish(prior),"retired account accepted");
                    for(RouteId r:RouteId.values()){
                        try{paint(comp,r);line(p,"route-"+r.id(),"PASS","mounted and painted synthetic snapshot");}
                        catch(Throwable ex){line(p,"route-"+r.id(),"FAIL",ex.toString());throw ex;}
                    }
                    FixtureSnapshot updated=snapshot(p,i,epoch,gen,2,true);
                    check(catalogs.dispatcher.publish(updated),"revision refused");
                    check(catalogs.dispatcher.current()==updated,"not current");
                    check(!catalogs.dispatcher.publish(first),"stale revision accepted");
                    check(catalogs.dispatcher.listenerFailures()==0,"page listener exception");
                    for(RouteId r:new RouteId[]{RouteId.HOME,RouteId.BANK,RouteId.CHRONICLE,RouteId.PATHFINDER,RouteId.ACTIVITY})paint(comp,r);
                    line(p,"snapshot-refresh","PASS","new revision accepted; old revision rejected; five dependent routes revisited");
                    prior=updated;
                    comp.accountUnavailable(StateNotice.Presence.SIGNED_OUT,1000+i);
                    check(!catalogs.dispatcher.current().scope().signedIn(),"logout retained account");
                    check(!catalogs.dispatcher.publish(updated),"late account publication accepted");
                    line(p,"logout-isolation","PASS","neutral scope and retired generation");
                }
            }finally{comp.dispose();catalogs.dispatcher.retire();}
        });
    }
    static void runAdvisorShard(int from,int to)throws Exception{
        gg.feral.burrow.gearlab.TptOptimizerBridge.useGson(new com.google.gson.Gson());
        Storage storage=new Storage();
        BurrowCombatAdvisor advisor=BurrowCombatAdvisor.usingFiles((k,v)->{},storage);
        try{
            for(int i=from;i<to;i++){
                Profile p=PROFILES.get(i);storage.current=account(i);
                FixtureSnapshot s=snapshot(p,i,100+i,1,1,false);
                if(!advisor.supports(p.boss,p.style)){line(p,"best-in-bank","BLOCKED","unsupported requested method "+p.boss+" "+p.style);continue;}
                CompletableFuture<CombatAdvisor.Plan> f=new CompletableFuture<>();
                SwingUtilities.invokeAndWait(()->advisor.bestInBank(s,p.boss,List.of(p.style),CombatAdvisor.Mode.BALANCED,f::complete));
                CombatAdvisor.Plan plan=f.get(25,TimeUnit.SECONDS);
                check(plan!=null,"no plan "+p.name);
                check(plan.gear.size()==11&&plan.inventory.size()==28,"geometry "+p.name);
                if(p.bank==C){
                    Set<Integer> known=new HashSet<>();
                    for(Container c:new Container[]{Container.BANK,Container.INVENTORY,Container.EQUIPMENT})known.addAll(s.container(c).items().keySet());
                    for(CombatAdvisor.Cell cell:plan.gear)if(cell.kind==CombatAdvisor.Cell.Kind.OWNED)
                        check(known.contains(cell.itemId)||known.contains(cell.bankItemId),"unowned gear "+p.name+" "+cell.itemId);
                }
                line(p,"best-in-bank","OBSERVED",p.boss+" "+plan.status+"; "+plan.validity+"; verifiedReady="+plan.verifiedReady()+"; blockers="+plan.blockers+"; readiness="+plan.readiness+"; shortages="+plan.shortages);
                line(p,"bounty-fit","OBSERVED",advisor.bountyFit(p.boss,plan,p.style).name()+"; quests="+advisor.bountyQuests(p.boss)+"; levels="+advisor.bountyLevels(p.boss)+"; slayer="+advisor.slayerGate(s,p.boss));
            }
        }finally{advisor.close();}
    }
    public static void main(String[] args)throws Exception{
        check(PROFILES.size()==17,"profile count");
        runRouteShard(0,17);
        runAdvisorShard(0,17);
        System.out.println("E2E-017 completed; route checks and observations are not live client acceptance");
    }
}
