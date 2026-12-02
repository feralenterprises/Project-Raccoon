package com.feralenterprises.raccoon.playtest.r02.intelligence;

import java.util.*;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.MenuAction;
import net.runelite.api.StructComposition;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.Widget;

/** Account-local, owner-triggered collection-log search capture. Game cache traversal and the
 * search transmit event are documented by WikiSync (Plugin Hub pin 1ff4ea06); no WikiSync network,
 * manifest, account or bitset index is used. RuneLite's published collection-search exception is
 * the only menu action. No automatic search, no game-world action. */
final class FullCollectionReader {
    static final int TRANSMIT=4100, RESTORE=2240, MAX_ITEMS=5000, MAX_PAGES=500, TIMEOUT=12;
    private Set<Integer> catalogue=Set.of();
    private final Set<Integer> obtained=new HashSet<>();
    private int start=-1,last=-1,expected,total;
    private boolean invalid;
    void clear(){catalogue=Set.of();obtained.clear();start=last=-1;invalid=false;}
    private static boolean personalOpen(Client c){
        Widget w=c.getWidget(InterfaceID.Collection.SEARCH_TOGGLE);
        return w!=null&&!w.isHidden()&&NativeLogReaders.personalLog(c);
    }
    private static int agreed(Client c,int varp){
        int v=c.getVarpValue(varp);return v==c.getServerVarpValue(varp)?v:-1;
    }
    boolean begin(Client c,int tick){
        if(start>=0)return false;
        try{
            if(!personalOpen(c))return false;
            expected=agreed(c,VarPlayerID.COLLECTION_COUNT);total=agreed(c,VarPlayerID.COLLECTION_COUNT_MAX);
            if(expected<0||total<=0||expected>total||total>MAX_ITEMS)return false;
            catalogue=catalogue(c);
            // Never certify negative slots against a partial or incompatible cache.
            if(catalogue.size()!=total){clear();return false;}
            obtained.clear();invalid=false;start=tick;last=-1;
            c.menuAction(-1, InterfaceID.Collection.SEARCH_TOGGLE, MenuAction.CC_OP, 1, -1, "Search", null);
            c.runScript(RESTORE);
            return true;
        }catch(RuntimeException unavailable){clear();return false;}
    }
    private static Set<Integer> catalogue(Client c){
        Set<Integer> items=new HashSet<>(), pages=new HashSet<>();
        int[] groups=values(c,2102);
        if(groups.length==0||groups.length>20)throw new IllegalStateException("bad log tabs");
        for(int group:groups){
            StructComposition tab=c.getStructComposition(group);
            if(tab==null)throw new IllegalStateException("missing log tab");
            int[] sub=values(c,tab.getIntValue(683));
            for(int page:sub){
                if(!pages.add(page))continue;
                if(pages.size()>MAX_PAGES)throw new IllegalStateException("too many log pages");
                StructComposition p=c.getStructComposition(page);
                if(p==null)throw new IllegalStateException("missing log page");
                for(int id:values(c,p.getIntValue(690))){
                    if(id<=0)throw new IllegalStateException("bad log item");
                    items.add(id);
                    if(items.size()>MAX_ITEMS)throw new IllegalStateException("too many log items");
                }
            }
        }
        EnumComposition replacements=c.getEnum(3721);
        if(replacements==null||replacements.getKeys()==null)throw new IllegalStateException("missing log replacements");
        for(int old:replacements.getKeys())items.remove(old);
        return Set.copyOf(items);
    }
    private static int[] values(Client c,int id){
        EnumComposition e=c.getEnum(id);
        if(e==null||e.getIntVals()==null||e.getIntVals().length>MAX_ITEMS)throw new IllegalStateException("missing log enum");
        return e.getIntVals();
    }
    void event(Client c,ScriptPreFired e,int tick){
        if(start<0||e==null||e.getScriptId()!=TRANSMIT)return;
        try{
            if(!personalOpen(c)||e.getScriptEvent()==null){invalid=true;return;}
            Object[] a=e.getScriptEvent().getArguments();
            if(a==null||a.length<2||!(a[1] instanceof Integer)){invalid=true;return;}
            int id=(Integer)a[1];
            if(!catalogue.contains(id)){invalid=true;return;}
            obtained.add(id);last=tick;
            if(obtained.size()>expected)invalid=true;
        }catch(RuntimeException unreadable){invalid=true;}
    }
    static Map<String,Object> complete(Set<Integer> catalogue,Set<Integer> obtained,int expected,int total,boolean witnessed){
        if(!witnessed||expected<0||total<=0||expected>total||catalogue.size()!=total||
            obtained.size()!=expected||!catalogue.containsAll(obtained))return Map.of();
        Map<String,Object> rows=new LinkedHashMap<>();
        for(int id:catalogue)rows.put("item:"+id,obtained.contains(id));
        rows.put("full:obtained",expected);rows.put("full:listed",total);
        return Map.copyOf(rows);
    }
    Map<String,Object> tick(Client c,int tick){
        if(start<0)return Map.of();
        try{
            if(invalid||!personalOpen(c)||tick-start>TIMEOUT){clear();return Map.of();}
            if(last<0||tick-last<2)return Map.of();
            if(obtained.size()<expected)return Map.of();
            if(agreed(c,VarPlayerID.COLLECTION_COUNT)!=expected||agreed(c,VarPlayerID.COLLECTION_COUNT_MAX)!=total){
                clear();return Map.of();
            }
            Map<String,Object> rows=complete(catalogue,obtained,expected,total,true);
            clear();return rows;
        }catch(RuntimeException unavailable){clear();return Map.of();}
    }
}
