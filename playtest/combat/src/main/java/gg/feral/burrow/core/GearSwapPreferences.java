package gg.feral.burrow.core;

import java.util.*;
import java.util.function.*;

/** Account + supported boss preference, using the host's existing local ConfigManager storage. */
public final class GearSwapPreferences {
    private final Function<String,String> read;
    private final BiConsumer<String,String> write;
    public GearSwapPreferences(Function<String,String> read,BiConsumer<String,String> write){
        this.read=Objects.requireNonNull(read);this.write=Objects.requireNonNull(write);
    }
    public static List<String> bosses(){return HybridRosters.all().stream().map(HybridRosters.Roster::boss).distinct().sorted().collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), java.util.Collections::unmodifiableList));}
    public static boolean supported(String boss){return bosses().contains(boss);}
    public static String key(long account,String boss){
        if(account==-1L || !supported(boss))throw new IllegalArgumentException("Authenticated account and supported boss required");
        return "gear_swaps_"+Long.toUnsignedString(account,16)+"_"+boss.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","_");
    }
    public GearSwapPreference resolve(long account,String boss){
        if(account==-1L || !supported(boss))return GearSwapPreference.BALANCED;
        String value=read.apply(key(account,boss));
        try{return value==null?GearSwapPreference.BALANCED:GearSwapPreference.valueOf(value);}
        catch(IllegalArgumentException invalid){return GearSwapPreference.BALANCED;}
    }
    public void save(long account,String boss,GearSwapPreference preference){write.accept(key(account,boss),Objects.requireNonNull(preference).name());}
    public Map<String,GearSwapPreference> snapshot(long account){
        Map<String,GearSwapPreference> result=new LinkedHashMap<>();
        for(String boss:bosses())result.put(boss,resolve(account,boss));return Map.copyOf(result);
    }
}
