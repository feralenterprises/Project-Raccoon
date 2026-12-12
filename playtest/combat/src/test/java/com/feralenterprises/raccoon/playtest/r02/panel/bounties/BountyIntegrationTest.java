package com.feralenterprises.raccoon.playtest.r02.panel.bounties;

import com.feralenterprises.raccoon.playtest.r02.combat.BurrowCombatAdvisor;
import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.host.AccountStore;
import com.feralenterprises.raccoon.playtest.r02.shared.*;
import com.feralenterprises.raccoon.ui.asset.AssetProvider;
import com.feralenterprises.raccoon.ui.theme.DefaultFontSource;
import com.feralenterprises.raccoon.ui.theme.UiContext;
import gg.feral.burrow.core.HybridRosters;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Real planner + real Swing job board, with synthetic ownership and no connected player. */
public final class BountyIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");
    private static FixtureSnapshot snapshot(boolean saved, int bolts) {
        var b = FixtureSnapshot.builder(AccountScope.of("live-synthetic", 1)).generation(1).revision(1)
            .membersWorld(Evidence.verified(true,NOW,"test")).bankOpen(Evidence.verified(!saved,NOW,"test"));
        for(String skill:AccountSkills.ALL)
            b.skill(skill,new SkillObservation(Evidence.verified(99,NOW,"test"), Evidence.unavailable()));
        for(String q:List.of("Desert Treasure I","Troll Stronghold","Death Plateau","The Fremennik Trials"))
            b.quest(q,Evidence.verified(QuestState.COMPLETE,NOW,"test"));
        Map<Integer,Long> owned = new HashMap<>();
        for(var roster:HybridRosters.all()) {
            if(!roster.boss().equals("Kree'arra")) continue;
            var items = new ArrayList<>(roster.supplies());
            for(var stage:roster.stages()) items.addAll(stage.gear());
            for(var i:items) if(i!=null && i.id()>0 && i.id()!=9142) {
                owned.merge(i.id(),(long)Math.max(1,i.amount())*4,Long::sum);
                b.observedItem(i.id(),new ObservedItem(i.name(),null,null));
            }
        }
        assertTrue(owned.containsKey(9419) && owned.containsKey(9243));
        if(bolts>0) owned.put(9142,(long)bolts);
        b.observedItem(9142,new ObservedItem("Mithril bolts",null,null));
        b.container(new ContainerObservation(Container.BANK,ContainerState.HISTORICAL,NOW,
            saved?AccountStore.SAVED_SOURCE:"test",owned));
        for(Container c:List.of(Container.INVENTORY,Container.EQUIPMENT))
            b.container(new ContainerObservation(c,ContainerState.CURRENT,NOW,"test",Map.of()));
        return b.build();
    }

    @Test public void realPlansReachBoard() throws Exception {
        for(boolean saved:List.of(true,false)) for(int bolts:List.of(0,5)) {
            FixtureSnapshot s = snapshot(saved,bolts);
            var advisor = new BurrowCombatAdvisor((event,detail)->{});
            var panel = new BountiesPanel[1];
            var complete = new AtomicBoolean();
            try {
                SwingUtilities.invokeAndWait(()->{
                    var ui = new UiContext(new DefaultFontSource(),(AssetProvider)Proxy.newProxyInstance(
                        AssetProvider.class.getClassLoader(),new Class<?>[]{AssetProvider.class},
                        (p,m,a)->m.getName().equals("provenance")?"test":null));
                    var registry = new Registry(List.of(),List.of());
                    var context = (RouteContext)Proxy.newProxyInstance(RouteContext.class.getClassLoader(),
                        new Class<?>[]{RouteContext.class}, (p,m,a)->{
                        switch(m.getName()){
                            case "ui": return ui;
                            case "registry": return registry;
                            case "assets": return R02Assets.none();
                            case "snapshot": return s;
                            case "combatAdvisor": return advisor;
                            case "onSnapshot": return (Subscription)()->{};
                            default: throw new AssertionError(m.getName());
                        }
                    });
                    var data = new BountiesData(List.of(
                        new BountiesData.Entry("kree","Kree'arra","","","","kree-arra",1,"ranged"),
                        new BountiesData.Entry("kraken","Kraken","","","","kraken",1)),Map.of());
                    panel[0] = new BountiesPanel(context,data);
                });
                long end = System.nanoTime()+60_000_000_000L;
                while(!complete.get() && System.nanoTime()<end) {
                    Thread.sleep(150);
                    SwingUtilities.invokeAndWait(()->{
                        panel[0].updateRows();
                        complete.set(BountiesPanel.find(panel[0],"bb-scan")==null);
                    });
                }
                assertTrue(complete.get(),"planner queue did not finish");
                SwingUtilities.invokeAndWait(()->{
                    var board=panel[0];
                    var r=board.model().result("kree");
                    var row=BountiesPanel.find(board,"bb-row-kree");
                    assertNotNull(row, "Kree should appear on the shortlist: "+r.readiness+" "+r.reason);
                    assertEquals(BountiesModel.Readiness.FIT,r.readiness);
                    String shown=row.getAccessibleContext().getAccessibleName();
                    System.out.println("BOUNTY PROBE saved="+saved+" bolts="+bolts+" "+r.readiness+" "+shown+" reason="+r.reason);
                    assertNull(BountiesPanel.find(board,"bb-row-kraken"));
                    assertEquals(BountiesModel.Readiness.TASK,board.model().result("kraken").readiness);
                    assertFalse((shown+r.reason).toLowerCase(Locale.ROOT).contains("mithril bolts"));
                    assertFalse(r.reason.contains("Waiting for Best in Bank"));
                    assertFalse(r.reason.contains("prayer unlocks"));
                });
            } finally {
                SwingUtilities.invokeAndWait(()->{if(panel[0]!=null)panel[0].dispose();advisor.close();});
            }
        }
    }
}
