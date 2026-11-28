package pf;
import java.nio.file.*; import java.util.*;
/** Scratch evaluation runner (not part of either engine). Plans every request in a JSON array in-process. */
public final class BatchPlan { public static void main(String[] a) throws Exception {
  Catalog c = Main.catalog(); Planner p = new Planner(c);
  List<?> reqs = (List<?>) Json.parse(Files.readString(Path.of(a[0])));
  List<Object> out = new ArrayList<>();
  for (Object o : reqs) { Map<String,Object> r = Catalog.object(o);
    Map<String,Object> res = new LinkedHashMap<>(p.plan(new Snapshot(Catalog.object(r.get("request"))), "quest:dragon-slayer-i").json());
    res.remove("alternatives"); res.put("key", r.get("key")); out.add(res); }
  Files.writeString(Path.of(a[1]), Json.write(out));
}}
