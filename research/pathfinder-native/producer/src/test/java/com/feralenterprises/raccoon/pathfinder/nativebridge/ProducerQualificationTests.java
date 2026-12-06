package com.feralenterprises.raccoon.pathfinder.nativebridge;
import com.feralenterprises.raccoon.playtest.r02.fixture.*;
import com.feralenterprises.raccoon.playtest.r02.host.*;
import com.feralenterprises.raccoon.pathfinder.nativebridge.ObserverDoubles.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import javax.swing.SwingUtilities;
import static com.feralenterprises.raccoon.pathfinder.nativebridge.ProducerBoundaryAudit.Gap.*;

public final class ProducerQualificationTests {
 private static int checks;
 private static final Instant T=Instant.parse("2026-12-05T20:00:00Z");
 private static final long ACCOUNT=7, OTHER=8;
 private static final String A=LiveObservation.accountKey(ACCOUNT), B=LiveObservation.accountKey(OTHER);
 private static void check(boolean c,String name){if(!c)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
 private static BankCapture.Raw raw(long before,long after,List<BankCapture.Slot> slots,int tabs) {
  return new BankCapture.Raw(true,true,true,false,before,after,slots,tabs);
 }
 private static LiveObservation observe(Client c,Map<Integer,Long> bank,Instant bankAt,String owner,
       Map<Integer,Long> event,String eventOwner,boolean settled,Instant now) {
  return PinnedObserver.observe(c,bank,bankAt,owner,null,event,eventOwner,null,null,false,settled,now);
 }
 private static FixtureSnapshot frame(LiveObservation r,int generation,long revision) {
  return LiveSnapshots.build(r,AccountScope.of(r.accountKey(),1),generation,revision);
 }
 private static ProducerBoundaryAudit.Result inspect(FixtureSnapshot s,BankCapture.Accepted b,AccountStore store,Instant now)throws Exception{
  final ProducerBoundaryAudit.Result[] r={null};
  SwingUtilities.invokeAndWait(()->{
   FixtureDispatcher d=new FixtureDispatcher(new Registry(List.of(),List.of()),new FixtureClock(now));
   d.bind();check(d.publish(s),"actual dispatcher accepts tested publication");
   r[0]=ProducerBoundaryAudit.inspect(d,s,b,store,now,Duration.ofSeconds(30));
  });return r[0];
 }
 public static void main(String[]args)throws Exception{
  captureAndRestore(Path.of(args[0]));
  currentReadPaths();
  lifecycleAndClock();
  System.out.println("PF-N01-B producer boundary: "+checks+" assertions passed; native admission BLOCKED");
 }
 private static void currentReadPaths()throws Exception{
  Client c=new Client();c.inventory=new ItemContainer(new Item(1511,5),new Item(590,1));
  LiveObservation direct=observe(c,null,null,null,null,null,false,T);
  check(direct.inventory().equals(Map.of(1511,5L,590,1L)),"direct native observe method preserves exact ids and quantities");
  c.inventory=null;
  LiveObservation event=observe(c,null,null,null,direct.inventory(),A,false,T);
  check(event.inventory().equals(direct.inventory()),"same-account event copy recovers missing direct inventory");
  check(event.observedAt().equals(direct.observedAt()),"direct and event-copy paths carry indistinguishable publication timestamp");
  check(observe(c,null,null,null,direct.inventory(),B,false,T).inventory()==null,"foreign event copy withheld");
  LiveObservation missing=observe(c,null,null,null,null,null,false,T);
  check(missing.inventory()==null,"missing source stays unknown");
  LiveObservation empty=observe(c,null,null,null,null,null,true,T);
  check(empty.inventory()!=null&&empty.inventory().isEmpty(),"already-qualified settled-empty flag yields empty; predicate itself not executed");
  FixtureSnapshot directFrame=frame(direct,1,1), eventFrame=frame(event,1,1), emptyFrame=frame(empty,1,1);
  check(directFrame.container(Container.INVENTORY).items().equals(eventFrame.container(Container.INVENTORY).items())
    &&directFrame.container(Container.INVENTORY).observedAt().equals(eventFrame.container(Container.INVENTORY).observedAt()),"snapshot erases direct/event source path");
  check(emptyFrame.container(Container.INVENTORY).state()==ContainerState.CURRENT,"settled-empty publishes current verified empty");
  check(frame(missing,1,1).container(Container.INVENTORY).state()==ContainerState.UNAVAILABLE,"unobserved inventory never becomes verified zero");
  check(directFrame.skill("firemaking").exactXp().hasValue()&&directFrame.skill("firemaking").exactXp().value()==0,"producer preserves observed zero XP");
  check(directFrame.accountType().status()==EvidenceStatus.UNAVAILABLE||!directFrame.accountType().hasValue(),"base snapshot has no qualified account mode");
  ProducerBoundaryAudit.Result result=inspect(directFrame,null,null,T);
  check(result.skillTimeWithinProbeHorizon&&result.inventoryTimeWithinProbeHorizon,"source-shaped current cells timely under explicit test horizon");
  check(result.gaps.contains(ORDINARY_WORLD_NOT_CARRIED)&&result.gaps.contains(ACCOUNT_MODE_UNQUALIFIED)
    &&result.gaps.contains(AUTHENTICATED_RUN_NOT_CARRIED)&&!result.mayIssueAdmission(),"timely membership and shape cannot authenticate planning admission");
  c.world=EnumSet.of(net.runelite.api.WorldType.PVP);
  LiveObservation special=observe(c,null,null,null,null,null,true,T);
  check(Boolean.FALSE.equals(special.membersWorld())&&Boolean.FALSE.equals(empty.membersWorld()),"ordinary free and special free worlds collapse to same members flag");
  c.account=-1;
  check(observe(c,null,null,null,null,null,true,T)==null,"unavailable account hash withheld");
  c.account=ACCOUNT;c.inventory=new ItemContainer(new Item(100001,2));
  FixtureSnapshot unknown=frame(observe(c,null,null,null,null,null,false,T),1,1);
  check(unknown.container(Container.INVENTORY).items().containsKey(100001),"unknown synthetic exact id retained; no guessed noted alias");
  check(inspect(unknown,null,null,T).gaps.contains(EXACT_FORMS_UNQUALIFIED),"producer descriptions do not qualify noted forms");
  NativeEvidenceAdapter adapter=new NativeEvidenceAdapter("pf-n01-b-probe");
  adapter.publish(directFrame,null);
  check(adapter.request(new NativeEvidenceAdapter.Goal(NativeEvidenceAdapter.GoalKind.CLIENT_XP,3200),T).isEmpty(),"accepted adapter refuses bare producer snapshot without fabricated admission");
 }
 private static void captureAndRestore(Path root)throws Exception{
  BankCapture capture=new BankCapture();
  List<BankCapture.Slot> slots=List.of(new BankCapture.Slot(1511,80,true),new BankCapture.Slot(590,1,true),new BankCapture.Slot(100001,2,true));
  BankCapture.Raw valid=raw(ACCOUNT,ACCOUNT,slots,3);
  check(capture.offer(valid,1,T)==BankCapture.Outcome.STABILIZING,"bank first read not accepted");
  check(capture.offer(valid,1,T)==BankCapture.Outcome.STABILIZING,"same tick cannot finish capture");
  check(capture.offer(valid,2,T.plusSeconds(1))==BankCapture.Outcome.ACCEPTED,"distinct stable tick accepts capture");
  BankCapture.Accepted first=capture.accepted();
  check(first.account==ACCOUNT&&first.items.get(1511)==80&&first.at.equals(T.plusSeconds(1)),"accepted bank has exact owner, quantity and original instant");
  check(capture.offer(raw(ACCOUNT,OTHER,slots,3),3,T.plusSeconds(2))==BankCapture.Outcome.IDENTITY_CHANGED&&capture.accepted()==first,"identity change preserves prior capture, never reattributes");
  check(capture.offer(raw(ACCOUNT,ACCOUNT,slots,920),4,T.plusSeconds(3))==BankCapture.Outcome.POPULATING&&capture.accepted()==first,"partial bank cannot replace accepted history");
  capture.closed();capture.offer(valid,5,T.plusSeconds(10));
  check(capture.accepted()==first,"reopen requires fresh witness before replacing old time");
  capture.offer(valid,6,T.plusSeconds(11));BankCapture.Accepted reopened=capture.accepted();
  check(reopened!=first&&reopened.at.equals(T.plusSeconds(11))&&reopened.items.equals(first.items),"complete reopen refreshes unchanged capture only after witness");
  Client c=new Client();c.inventory=new ItemContainer(new Item(590,1));
  LiveObservation r=observe(c,reopened.items,reopened.at,A,null,null,false,T.plusSeconds(20));
  FixtureSnapshot s=frame(r,1,1);
  check(s.container(Container.BANK).state()==ContainerState.HISTORICAL,"accepted bank publishes historical, not current bank");
  check(s.container(Container.BANK).observedAt().equals(reopened.at),"publication keeps capture instant rather than re-stamping bank");
  ProducerBoundaryAudit.Result live=inspect(s,reopened,null,T.plusSeconds(20));
  check(live.bankLineage==ProducerBoundaryAudit.BankLineage.ACCEPTED_CAPTURE_VALUES_MATCH,"actual capture and publication values match lineage");
  check(live.gaps.contains(CAPTURE_WORLD_MODE_NOT_CARRIED)&&live.gaps.contains(HISTORICAL_CLOCK_POLICY_NOT_QUALIFIED)&&!live.mayIssueAdmission(),"accepted capture still lacks admission context");
  check(observe(c,reopened.items,reopened.at,B,null,null,false,T.plusSeconds(20)).bank()==null,"foreign bank omitted by actual observe method");
  Path dir=Files.createTempDirectory(root,"bank-store-");
  AccountStore store=new AccountStore(dir,(kind,message)->{});
  store.request(A,()->{});store.flush();SwingUtilities.invokeAndWait(()->{});
  store.update(A,r);store.flush();store.close();
  AccountStore restored=new AccountStore(dir,(kind,message)->{});
  try{
   restored.request(A,()->{});restored.request(B,()->{});restored.flush();SwingUtilities.invokeAndWait(()->{});
   AccountStore.Saved saved=restored.cached(A);
   check(saved!=null&&saved.bank.equals(reopened.items)&&saved.bankAt.equals(reopened.at),"actual disk restore preserves bank quantities and capture instant");
   check(restored.cached(B).bank==null,"another account file has no foreign bank");
   LiveObservation after=observe(c,null,null,null,null,null,false,T.plusSeconds(25));
   FixtureSnapshot back=LiveSnapshots.build(after,saved,AccountScope.of(A,2),1,1);
   ProducerBoundaryAudit.Result stored=inspect(back,null,restored,T.plusSeconds(25));
   check(stored.bankLineage==ProducerBoundaryAudit.BankLineage.SAME_ACCOUNT_CACHE_VALUES_MATCH,"restore matches existing same-key cache, no second bank store");
   check(back.container(Container.BANK).source().equals(AccountStore.SAVED_SOURCE)&&back.container(Container.BANK).observedAt().equals(reopened.at),"restored bank is saved historical with original time");
   check(!stored.mayIssueAdmission()&&stored.gaps.contains(CAPTURE_WORLD_MODE_NOT_CARRIED),"legacy restore omitted from trusted bank witness rather than qualified from current world");
   Properties p=new Properties();try(java.io.Reader reader=Files.newBufferedReader(dir.resolve(A+".properties"))){p.load(reader);}
   check(p.containsKey("bank.at")&&!p.containsKey("bank.world")&&!p.containsKey("bank.mode"),"actual serialized record has no capture world/mode context");
  }finally{restored.close();}
  capture.reset();check(capture.accepted()==null,"logout reset withdraws accepted capture");
  BankCapture empty=new BankCapture();BankCapture.Raw zero=raw(ACCOUNT,ACCOUNT,List.of(),0);
  empty.offer(zero,1,T);empty.offer(zero,2,T);
  check(empty.accepted()==null,"empty bank needs third distinct witness");
  empty.offer(zero,3,T);
  check(empty.accepted()!=null&&empty.accepted().items.isEmpty(),"three distinct empty-bank witnesses preserve verified zero");
 }
 private static void lifecycleAndClock()throws Exception{
  Client c=new Client();c.inventory=new ItemContainer(new Item(1511,1));
  LiveObservation reading=observe(c,null,null,null,null,null,false,T);
  ProducerBoundaryAudit.Result expired=inspect(frame(reading,1,1),null,null,T.plusSeconds(30));
  check(!expired.skillTimeWithinProbeHorizon&&!expired.inventoryTimeWithinProbeHorizon,"expiry boundary is exclusive, source timestamps not publication revision");
  ProducerBoundaryAudit.Result future=inspect(frame(reading,1,1),null,null,T.minusSeconds(1));
  check(!future.skillTimeWithinProbeHorizon&&!future.inventoryTimeWithinProbeHorizon,"future source time after clock rollback is not fresh");
  LiveObservation copied=reading.toBuilder(T.plusSeconds(60)).build();
  check(copied.inventory().equals(reading.inventory())&&copied.observedAt().equals(T.plusSeconds(60)),"toBuilder can restamp unchanged current source: producer-owned freshness required");
  SwingUtilities.invokeAndWait(()->{
   FixtureDispatcher d=new FixtureDispatcher(new Registry(List.of(),List.of()),new FixtureClock(T));d.bind();
   FixtureSnapshot one=frame(reading,1,1);check(d.publish(one),"dispatcher admits first producer object");
   check(!d.publish(one),"dispatcher rejects repeated object");
   FixtureSnapshot two=frame(reading,1,2);check(d.publish(two),"dispatcher admits newer revision");
   check(ProducerBoundaryAudit.inspect(d,one,null,null,T,Duration.ofSeconds(30)).gaps.contains(NOT_ACCEPTED_PUBLICATION),"old object cannot be assessed as currently accepted");
   d.bind();check(!d.publish(two),"old generation refused after binding change");
   FixtureSnapshot b=LiveSnapshots.build(LiveObservation.builder(B,T).build(),AccountScope.of(B,2),2,1);
   check(d.publish(b),"new account published under new binding");
   d.bind();FixtureSnapshot again=LiveSnapshots.build(reading,AccountScope.of(A,3),3,1);
   check(d.publish(again),"A to B to A needs new scope/binding");
   FixtureSnapshot signed=FixtureSnapshot.builder(AccountScope.signedOut(4)).generation(3).revision(1).build();
   check(d.publish(signed),"newer signed-out scope delivered");
   check(ProducerBoundaryAudit.inspect(d,signed,null,null,T,Duration.ofSeconds(30)).gaps.contains(NO_LIVE_ACCOUNT),"signed-out publication cannot qualify");
   d.retire();check(!d.publish(again),"retired dispatcher refuses old account");
  });
  List<Runnable> held=new ArrayList<>();List<String> events=new ArrayList<>();
  LiveDispatch raw=new LiveDispatch(new LiveDispatch.Target(){
   public void phase(ClientPhase p){events.add("phase");}public void live(LiveObservation o){events.add("read:"+o.accountKey());}
  },held::add);
  raw.gameState("LOGGED_IN");raw.live(reading);raw.gameState("HOPPING");raw.gameState("LOADING");raw.live(LiveObservation.builder(B,T).build());
  held.forEach(Runnable::run);
  check(events.equals(List.of("phase","read:"+A,"phase","phase","read:"+B)),"actual raw dispatcher preserves separate slots across hop/loading");
  check(ClientPhase.ofGameState("HOPPING")==ClientPhase.ofGameState("LOGGED_IN"),"phase alone loses raw hop identity; raw retirement hookup still required");
 }
}
