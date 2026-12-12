package gg.feral.burrow.core;

import java.util.*;
import gg.feral.burrow.bib.BossTaskMatrix;
import gg.feral.burrow.bib.SlayerTask;

/** C02 encounter gates, separate from wearing a kit. Missing host witnesses remain checks.
 * Registry facts plus reviewed alternatives: docs/C02-SOURCES.md. */
public final class EncounterAccess {
    private EncounterAccess() {}
    public static void review(String boss,String method,AccountContext account,SlayerTask task,
                              List<String> blockers,List<String> checks) {
        var entry=BossRegistry.find(boss).orElseThrow();
        // A members-only encounter cannot be marked accessible on a witnessed F2P world.
        if (account.worldAccess() == gg.feral.burrow.pathfinder.SuggestionEngine.WorldAccess.FREE
                && !BossRegistry.freeToPlay(entry.id()))
            blockers.add("Encounter access: " + entry.id() + " requires a members world");
        for(var sk:entry.skills().entrySet()) {
            if(entry.id().equals("Hespori") && sk.getKey().equals("Farming") && account.level("Farming",65)!=AccountContext.Check.MET) {
                Integer real=account.levelOf("Farming");
                if(real!=null && real<60)blockers.add("Encounter access: Farming 65 required for Hespori; real level "+real+" cannot reach it with the maximum +5 Farming boost");
                else checks.add("Encounter access: verify effective Farming 65 (boosts allowed); real level alone does not attest boosted Guild access");
            }
            else add(account.level(sk.getKey(),sk.getValue()),sk.getKey()+" "+sk.getValue()+" required for "+entry.id(),blockers,checks);
        }
        for(String quest:entry.quests()) {
            // Moons can be fought during their introductory quest; IN_PROGRESS is not a stage witness.
            if(quest.equals("Perilous Moons") && "IN_PROGRESS".equals(account.questStates().get(quest)))
                checks.add("Encounter access: verify Neypotzli access stage in Perilous Moons; full completion is not required for the quest fights");
            else add(account.quest(quest),quest+" completion required for "+entry.id(),blockers,checks);
        }
        switch (entry.id()) {
case "Barrows": {} break;
case "Zulrah": {
                String q=account.questStates().get("Regicide");
                if("NOT_STARTED".equals(q))blockers.add("Encounter access: Regicide must reach Port Tyras for Zulrah");
                else if(!"FINISHED".equals(q))checks.add("Encounter access: verify Regicide has reached Port Tyras; IN_PROGRESS alone does not establish that stage");
                checks.add("Encounter access: verify High Priestess Zul-Harcinqa sacrifice permission before boarding");
            } break;
case "Obor": case "Bryophyta":
                if (!account.verifiedGiantAccess().contains(entry.id())) {
                    String key = entry.id().equals("Obor") ? "giant" : "mossy";
                    checks.add("Encounter access: confirm unlock. First entry requires a " + key + " key.");
                }
                break;
case "Skotizo": checks.add("Encounter access: verify a complete dark totem for this attempt"); break;
case "Hespori": checks.add("Encounter access: verify a planted, fully grown Hespori; Farming level alone does not prove a fight is available"); break;
case "The Mimic": checks.add("Encounter access: verify a mimic casket and enabled Mimic encounter"); break;
case "Grotesque Guardians": checks.add("Encounter access: verify the brittle-key rooftop unlock"); break;
case "Abyssal Sire": checks.add("Encounter access: verify fairy-ring permission OR the Enter the Abyss access stage; neither is inferred from gear"); break;
case "Kraken": reviewKrakenTask(task, blockers, checks); break;
case "Lizardman Shamans": {
                if(method.toLowerCase(Locale.ROOT).contains("caves"))task(entry.id(),Set.of("lizardmen","lizardman shamans"),task,blockers,checks,false);
                else checks.add("Encounter access: use the task-free Canyon route; Lizardman Caves require a lizardman task");
            } break;
default: {} break;
}
        Set<String> required=gg.feral.burrow.Java11Compat.on(entry.id(), __sel45 -> { switch (__sel45) {
case "Grotesque Guardians": return Set.of("gargoyles","grotesque guardians");
case "Abyssal Sire": return Set.of("abyssal demons","abyssal sire");
case "Cerberus": return Set.of("hellhounds","cerberus");
case "Araxxor": return Set.of("araxytes","araxxor","spiders");
case "Thermonuclear smoke devil": return Set.of("smoke devils","thermonuclear smoke devil");
case "Alchemical Hydra": return Set.of("hydras","alchemical hydra");
case "Shellbane gryphon": return Set.of("gryphons","shellbane gryphon");
default: return Set.of();
} });
        if(!required.isEmpty())task(entry.id(),required,task,blockers,checks,entry.id().equals("Thermonuclear smoke devil"));
        if(Set.of("General Graardor","Kree'arra","Commander Zilyana","K'ril Tsutsaroth","Nex").contains(entry.id())) {
            // A hilt/CA route can bypass Troll Stronghold. Do not turn the walking route into a universal quest gate.
            checks.add("Encounter access: verify God Wars route (Troll Stronghold stage OR Easy Combat Achievements hilt), entry tools, and current follower KC OR an applicable ecumenical key");
        }
    }
    private static void task(String boss,Set<String> allowed,SlayerTask t,List<String>b,List<String>c,boolean diaryAlternative) {
        if(t==null || t.state==SlayerTask.State.UNKNOWN) {c.add("Encounter access: active "+String.join(" / ",new TreeSet<>(allowed))+" task unobserved" );return;}
        boolean match=t.state==SlayerTask.State.ACTIVE && allowed.contains(t.taskName.toLowerCase(Locale.ROOT))
            && t.master != SlayerTask.MASTER_KRYSTILIA;
        if(!match) {
            if(diaryAlternative)c.add("Encounter access: no matching task; verify unused one-kill Western Provinces Diary exception (93 Slayer still required)");
            else b.add("Encounter access: "+boss+" requires an active "+String.join(" / ",new TreeSet<>(allowed))+" task");
        } else if(t.master==SlayerTask.MASTER_KONAR && !boss.equalsIgnoreCase(t.taskName)) {
            // Type coverage and Konar's assigned location are separate gates.
            // A known wrong location blocks access; an unmodelled location stays a check.
            switch (BossTaskMatrix.coverage(boss, t)) {
case NOT_COVERED: b.add("Encounter access: Konar task area "
                    + Objects.toString(t.area, "unobserved") + " does not cover " + boss); break;
case UNCONFIRMED: c.add("Encounter access: verify assigned task area permits this encounter ("
                    + Objects.toString(t.area, "area unobserved") + ")"); break;
case COVERED: { } break;
}
        }
    }
    private static void reviewKrakenTask(SlayerTask task, List<String> blockers, List<String> checks) {
        if (task == null || task.state == SlayerTask.State.UNKNOWN) {
            checks.add("Encounter access: active Kraken or cave krakens task unobserved");
            return;
        }
        switch (BossTaskMatrix.coverage("Kraken", task)) {
case COVERED: { } break;
case UNCONFIRMED: checks.add("Encounter access: verify the assigned Kraken Cove task area"); break;
case NOT_COVERED: blockers.add("Encounter access: Kraken requires an active Kraken or cave krakens task valid for Kraken Cove"); break;
}
    }
    private static void add(AccountContext.Check state,String reason,List<String>b,List<String>c) {
        if(state==AccountContext.Check.UNMET)b.add("Encounter access: "+reason);
        else if(state==AccountContext.Check.UNKNOWN)c.add("Encounter access unobserved: "+reason);
    }
}
