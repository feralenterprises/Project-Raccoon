package pf;
import java.nio.file.*; import java.util.*;
/** PF-01d evidence: writes the 480 matrix states and 600 seeded fuzz states as plan requests (synthetic, no frozen data). */
public final class DumpStates { public static void main(String[] a) throws Exception {
  List<Object> out = new ArrayList<>();
  String[] cells = {"f2p-main-fresh","f2p-ironman-fresh","members-main-fresh","members-ironman-fresh"};
  for (String cell : cells) for (int p=-1;p<=18;p++) for (long c : new long[]{-1,0,50000}) for (boolean s : new boolean[]{false,true}) {
    long coins = c < 0 ? new Snapshot(EngineTests.read(cell)).read("gp").lower : c;
    out.add(Map.of("key", "M:"+cell+":"+p+":"+coins+":"+s, "request", Pf01dRouteMatrixTests.state(cell,p,coins,s))); }
  for (Catalog.Action x : EngineTests.CATALOG.actions.values())
    if (x.kind.equals("QUEST") && x.access.equals("ANY") && x.mode.equals("ANY") && x.id.startsWith("quest:")) Pf01dRouteMatrixTests.F2P_QUESTS.add(x.id);
  Random r = new Random(20261203L);
  for (int i=0;i<600;i++) { Map<String,Object> f = Pf01dRouteMatrixTests.randomFrame(r);
    try { new Snapshot(f); } catch (IllegalArgumentException e) { continue; }
    out.add(Map.of("key","F:"+i,"request",f)); }
  Files.writeString(Path.of(a[0]), Json.write(out)); System.out.println(out.size()+" states"); }}
