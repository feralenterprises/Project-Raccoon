package gg.feral.burrow.gearlab;

import com.google.gson.Gson;
import gg.feral.burrow.bib.SlayerTask;
import gg.feral.burrow.core.AccountContext;
import gg.feral.burrow.core.BankEvidence;
import gg.feral.burrow.core.CombatAssumptions;
import gg.feral.burrow.core.FeralGearLabBestBank;
import gg.feral.burrow.core.OwnedGearStats;
import gg.feral.burrow.core.TieredOutfitterCatalog;
import gg.feral.burrow.core.TieredOutfitterCatalog.Tier;
import gg.feral.burrow.gearlab.calc.SetupResult;
import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.gearlab.data.GearItem;
import gg.feral.burrow.gearlab.data.OffensivePrayer;
import gg.feral.burrow.gearlab.data.Slot;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/**
 * TPT-BGS-W04 TPT harness for the shared fixtures. Two TPT entry points per case:
 * (1) the optimizer bridge, which must equal the reference harness exactly for matched settings, and
 * (2) for Kree'arra rows, the full Outfitter adapter (FeralGearLabBestBank.select: trust filter, TPT requirement
 *     registry, encounter locks, ammo quantity, physical-id resolution) so TPT-only constraints are visible.
 * Variants in the objective column: DPS, DPS+THRALL (thrall + Mark of Darkness), DPS+SPECIALS, DPS+THRALL+SPECIALS.
 */
public final class TptAuditJUnitTest {
    private static final Gson GSON = new Gson();
    @Test public void pairedFixtures() throws Exception {
        Path fixtures=Paths.get("PARITY_FIXTURES.csv");
        if (!Files.exists(fixtures)) { System.out.println("TptAuditJUnitTest: no PARITY_FIXTURES.csv in project dir; skipped (kit only)"); return; }
        List<String> rows=Files.readAllLines(fixtures,StandardCharsets.UTF_8);
        Path out=Paths.get("build","tpt-results.jsonl"); Files.createDirectories(out.getParent());
        try (BufferedWriter w=Files.newBufferedWriter(out,StandardCharsets.UTF_8)) {
            for (int i=1;i<rows.size();i++) {
                if (rows.get(i).trim().isEmpty()) continue;
                String[] a=rows.get(i).split(",",-1);
                if (a.length!=6) throw new IllegalArgumentException("Bad fixture line "+(i+1));
                Map<String,Object> record=new LinkedHashMap<>();
                record.put("case",a[0]); record.put("monster",a[1]); record.put("class",a[2]);
                record.put("level",Integer.valueOf(a[3])); record.put("objective",a[4]);
                try { solve(a,record); }
                catch (Throwable e) {
                    record.put("status","ERROR"); StringWriter sw=new StringWriter();
                    e.printStackTrace(new PrintWriter(sw)); record.put("error",sw.toString());
                }
                w.write(GSON.toJson(record)); w.newLine(); w.flush();
            }
        }
    }
    private static void solve(String[] a,Map<String,Object> record) {
        int level=Integer.parseInt(a[3]);
        Map<Integer,Long> owned=new TreeMap<>();
        for (String p:a[5].split(";")) { String[] x=p.split(":"); owned.put(Integer.parseInt(x[0]),Long.parseLong(x[1])); }
        boolean thrall=a[4].contains("+THRALL"), specials=a[4].contains("+SPECIALS");
        TptOptimizerBridge.Request r=new TptOptimizerBridge.Request();
        r.monster=a[1]; r.combatClass=CombatClass.valueOf(a[2]); r.holdings=owned;
        r.attack=r.strength=r.defence=r.ranged=r.magic=r.prayer=r.hitpoints=r.slayer=level;
        r.thrall=r.markOfDarkness=thrall; r.killSpecials=specials;
        TptOptimizerBridge.Outcome o=TptOptimizerBridge.optimize(r);
        record.put("assumptions",o.assumptions);
        if (o.result==null) { record.put("status","NO_RESULT"); record.put("failure",o.failure); }
        else {
            OffensivePrayer prayer=o.prayers.get(r.combatClass);
            record.put("prayer",prayer==null?null:prayer.getName());
            record.put("boosted",Arrays.asList(o.boostedLevels.get("attack"),o.boostedLevels.get("strength"),
                o.boostedLevels.get("ranged"),o.boostedLevels.get("magic")));
            save(record,o.result);
        }
        if (a[1].startsWith("kree'arra")) adapter(a, level, owned, thrall, specials, record);
    }
    /** The complete Outfitter selection for the matching Kree'arra method (bank evidence = the fixture bank). */
    private static void adapter(String[] a, int level, Map<Integer,Long> owned, boolean thrall, boolean specials, Map<String,Object> record) {
        String style=a[2].charAt(0)+a[2].substring(1).toLowerCase(Locale.ROOT);
        String boss="Kree'arra";
        Optional<String> method=TieredOutfitterCatalog.methods(boss).stream()
            .filter(m->style.equals(TieredOutfitterCatalog.style(boss,m)))
            .filter(m->TieredOutfitterCatalog.find(boss,m,Tier.RECOMMENDED)!=null).findFirst();
        if (method.isEmpty()) { record.put("adapterStatus","NO_TPT_METHOD"); return; }
        var profile=TieredOutfitterCatalog.find(boss,method.get(),Tier.RECOMMENDED).profile();
        Map<Integer,Integer> bank=new TreeMap<>(); owned.forEach((k,v)->bank.put(k,(int)Math.min(Integer.MAX_VALUE,v)));
        var ev=new BankEvidence(bank,Map.of(),Map.of(),BankEvidence.Population.STABLE_TAB_COUNTS_CONSISTENT,1L,true,false);
        Map<String,Integer> lv=new LinkedHashMap<>();
        for (String s:List.of("Attack","Strength","Defence","Ranged","Magic","Prayer","Hitpoints","Slayer","Mining")) lv.put(s,level);
        var ctx=new AccountContext(lv,Map.of());
        var assumptions=CombatAssumptions.DEFAULT.withSettings(thrall,thrall,specials);
        var sel=FeralGearLabBestBank.select(boss,method.get(),Tier.RECOMMENDED,profile,ev,ctx,Map.of(),
            OwnedGearStats.Focus.DPS,SlayerTask.UNKNOWN,null,assumptions);
        record.put("adapterMethod",method.get());
        record.put("adapterStatus",sel.ok()?"OK":"NO_RESULT");
        if (!sel.ok()) { record.put("adapterFailure",sel.failure()); return; }
        Map<String,Object> gear=new LinkedHashMap<>();
        Slot[] slots=Slot.values();
        for (int i=0;i<11;i++) { var p=sel.at(i); gear.put(slots[i].name(),p==null?null:p.catalogueId()); }
        record.put("adapterGear",gear);
        record.put("adapterExcluded",sel.trace().excluded());
        record.put("adapterLocks",sel.trace().locks());
        record.put("adapterDps",sel.trace().dps());
    }
    private static void save(Map<String,Object> record,SetupResult result) {
        record.put("status","OK");
        Map<String,Object> gear=new LinkedHashMap<>(); Map<String,Object> names=new LinkedHashMap<>();
        for (Slot s:Slot.values()) {
            GearItem i=result.getLoadout().get(s);
            gear.put(s.name(),i==null?null:i.getId()); names.put(s.name(),i==null?null:i.getName());
        }
        record.put("gear",gear); record.put("gearNames",names);
        record.put("attackType",result.getAttackType()==null?null:result.getAttackType().name());
        record.put("spell",result.getLoadout().getSpell()==null?null:result.getLoadout().getSpell().getName());
        record.put("loadedAmmo",result.getLoadout().getLoadedAmmo()==null?null:result.getLoadout().getLoadedAmmo().getId());
        record.put("special",result.getSpecial()==null||result.getSpecial().getWeapon()==null?null:result.getSpecial().getWeapon().getName());
        record.put("thrall",result.getThrall()==null?null:result.getThrall().getDisplayName());
        record.put("dps",result.getDps().getDps()); record.put("maxHit",result.getDps().getMaxHit());
        record.put("accuracy",result.getDps().getAccuracy());
    }
}
