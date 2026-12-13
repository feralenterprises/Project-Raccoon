package gg.feral.burrow.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Explicit encounter hazards; carrying anti-venom in a reference is not proof that a boss inflicts venom. */
final class EncounterProtectionRules {
    private EncounterProtectionRules() {}
    private static final Map<String,Set<String>> HAZARDS=load();
    static boolean venom(String boss){return HAZARDS.getOrDefault("VENOM",Set.of()).contains(boss);}
    static boolean poison(String boss){return HAZARDS.getOrDefault("POISON",Set.of()).contains(boss);}
    @SuppressWarnings("unchecked") private static Map<String,Set<String>> load(){
        try(var in=EncounterProtectionRules.class.getResourceAsStream("encounter-protection.json")){
            if(in==null)throw new FileNotFoundException("encounter-protection.json");
            Map<String,Set<String>> out=new HashMap<>();
            for(Object raw:(List<?>)MiniJson.parse(new String(in.readAllBytes(),StandardCharsets.UTF_8))){
                var row=(Map<String,Object>)raw;
                String hazard=(String)row.get("hazard");
                if(hazard==null)continue;
                out.computeIfAbsent(hazard,key->new HashSet<>()).add((String)row.get("boss"));
            }
            Map<String,Set<String>> frozen=new HashMap<>();
            out.forEach((hazard,bosses)->frozen.put(hazard,Set.copyOf(bosses)));
            return Map.copyOf(frozen);
        }catch(IOException e){throw new java.io.UncheckedIOException(e);}
    }
}
