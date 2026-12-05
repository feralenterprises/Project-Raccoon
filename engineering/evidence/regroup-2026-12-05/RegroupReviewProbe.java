package com.feralenterprises.raccoon.playtest.r02.objective;
import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.host.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.swing.SwingUtilities;
public final class RegroupReviewProbe {
 static final Instant T=ObjectiveTests.T0;
 static void edt(Runnable r)throws Exception{SwingUtilities.invokeAndWait(r);}
 static void drain(AccountStore s)throws Exception{for(int i=0;i<5;i++){s.flush();edt(()->{});}}
 public static void main(String[]args)throws Exception{
  ObjectiveBook b=ObjectiveBook.empty(ObjectiveTests.A).add(ObjectiveTests.agility(ObjectiveTests.X,T,null));
  b=b.setState(ObjectiveTests.X,Objective.State.PAUSED,T.plusSeconds(100)).setState(ObjectiveTests.X,Objective.State.ACTIVE,T.plusSeconds(200));
  ArchiveRecord spanning=ObjectiveTests.raeun("spanning-pause",T.plusSeconds(50),3,600,1000,2);
  b=b.observe(new ObjectiveTests.Snap(ObjectiveTests.A,1).archive(spanning).build(),T.plusSeconds(700));
  System.out.println("pause-overlap: credited="+b.ledger(ObjectiveTests.X).contributions.size()+" xp="+b.ledger(ObjectiveTests.X).total("xp","agility")+"; paused interval 100..200, record starts 50 and lasts 600");
  FixtureSnapshot unequal=new ObjectiveTests.Snap(ObjectiveTests.A,1)
   .container(Container.BANK,ContainerState.CURRENT,T,ObjectiveTests.LIVE,ObjectiveTests.items(ObjectiveTests.MARK,100))
   .container(Container.INVENTORY,ContainerState.CURRENT,T.plusSeconds(60),ObjectiveTests.LIVE,ObjectiveTests.items(ObjectiveTests.MARK,100))
   .container(Container.EQUIPMENT,ContainerState.CURRENT,T.plusSeconds(60),ObjectiveTests.LIVE,Map.of()).build();
  System.out.println("unequal-current-timestamps: held="+new Holdings(unequal).count(ObjectiveTests.MARK).quantity+"; bank100@T, inventory100@T+60, conservative non-overlap bound100");
  Path dir=Files.createTempDirectory(Paths.get(args[0]),"objectives-");
  AccountStore store=new AccountStore(dir,(a,c)->{});
  AtomicReference<FixtureSnapshot> current=new AtomicReference<>(new ObjectiveTests.Snap(ObjectiveTests.A,1).build());
  AtomicReference<ObjectiveService> service=new AtomicReference<>();
  edt(()->{service.set(new ObjectiveService(store,current::get,null,()->T,(a,c)->{}));service.get().sync();});
  drain(store);
  CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
  store.submitIntelligenceWork(p->{entered.countDown();try{if(!release.await(10,TimeUnit.SECONDS))throw new IllegalStateException("timeout");}catch(InterruptedException e){throw new RuntimeException(e);}});
  if(!entered.await(10,TimeUnit.SECONDS))throw new IllegalStateException("worker not held");
  edt(()->{
   ObjectiveService s=service.get();
   boolean one=s.create(current.get().scope(),ObjectiveTemplates.GRACEFUL,Map.of());
   boolean two=s.create(current.get().scope(),ObjectiveTemplates.FREMENNIK,Map.of());
   System.out.println("before-signout: creates="+one+","+two+" in-memory="+s.book().objectives.size());
   current.set(FixtureSnapshot.builder(AccountScope.signedOut(2)).generation(1).revision(1).build());
   s.sync();
  });
  release.countDown();drain(store);
  System.out.println("after-signout: persisted="+ObjectiveBookFile.read(dir,ObjectiveTests.A).book.objectives.size()+"; expected both accepted objectives=2");
  store.close();
 }
}


