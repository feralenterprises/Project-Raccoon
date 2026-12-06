package com.feralenterprises.raccoon.playtest.r02.intelligence;

import java.util.*;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.StructComposition;
import net.runelite.api.gameval.VarPlayerID;

/** Burrow's six-tier completion reader, bounded for Java 11 playtest. The cache supplies boss identity
 * directly (boss-name enum 3971, task boss param 1312); no copied Wiki catalogue or guessed title mapping.
 * No game inputs, network, or persistence outside the existing account ledger. */
final class CombatAchievementReader {
    static final int[] TIERS = {3981,3982,3983,3984,3985,3986};
    static final int BOSS_ENUM = 3971, ID = 1306, NAME = 1308, BOSS = 1312;
    static final int[] WORDS = {
        VarPlayerID.CA_TASK_COMPLETED_0,
        VarPlayerID.CA_TASK_COMPLETED_1,
        VarPlayerID.CA_TASK_COMPLETED_2,
        VarPlayerID.CA_TASK_COMPLETED_3,
        VarPlayerID.CA_TASK_COMPLETED_4,
        VarPlayerID.CA_TASK_COMPLETED_5,
        VarPlayerID.CA_TASK_COMPLETED_6,
        VarPlayerID.CA_TASK_COMPLETED_7,
        VarPlayerID.CA_TASK_COMPLETED_8,
        VarPlayerID.CA_TASK_COMPLETED_9,
        VarPlayerID.CA_TASK_COMPLETED_10,
        VarPlayerID.CA_TASK_COMPLETED_11,
        VarPlayerID.CA_TASK_COMPLETED_12,
        VarPlayerID.CA_TASK_COMPLETED_13,
        VarPlayerID.CA_TASK_COMPLETED_14,
        VarPlayerID.CA_TASK_COMPLETED_15,
        VarPlayerID.CA_TASK_COMPLETED_16,
        VarPlayerID.CA_TASK_COMPLETED_17,
        VarPlayerID.CA_TASK_COMPLETED_18,
        VarPlayerID.CA_TASK_COMPLETED_19,
        VarPlayerID.CA_TASK_COMPLETED_20
    };
    static final int MAX_STRUCTS_PER_TICK = 24, MAX_CATALOGUE = 2048;
    private static final class Task {
        final int id, tier; final String name, boss;
        Task(int id, int tier, String name, String boss) {this.id=id;this.tier=tier;this.name=name;this.boss=boss;}
        boolean same(Task t) {return tier==t.tier && name.equals(t.name) && boss.equals(t.boss);}
    }
    private final Map<Integer,Task> tasks = new LinkedHashMap<>();
    private final Set<Integer> conflicts = new HashSet<>();
    private final Set<Integer> seenStructs = new HashSet<>();
    private int tier, cursor, nextTick, attempts;
    private int[] structs;
    private boolean scanned, dirty=true, cataloguePartial;
    private Map<String,Object> lastRows = Map.of();
    private Set<String> lastUnread = Set.of();
    static boolean watches(int varp) {for(int word:WORDS) if(word==varp)return true;return false;}
    void dirty() {dirty=true;}
    void reset() {
        tasks.clear();conflicts.clear();seenStructs.clear();tier=cursor=nextTick=attempts=0;
        structs=null;scanned=false;dirty=true;cataloguePartial=false;lastRows=Map.of();lastUnread=Set.of();
    }
    static Boolean completion(int taskId,int local,int server,boolean ready) {
        if(taskId<0 || taskId/32>=WORDS.length || !ready)return null;
        int mask=1<<(taskId%32);
        if((local&mask)!=(server&mask))return null;
        return (server&mask)!=0;
    }
    static final class Reading {
        final Map<String,Object> rows; final Set<String> unread; final boolean complete;
        Reading(Map<String,Object> rows, Set<String> unread, boolean complete) {
            this.rows=Map.copyOf(rows);this.unread=Set.copyOf(unread);this.complete=complete;
        }
    }
    Reading tick(Client client,int tick) {
        if(!scanned) {
            if(tick<nextTick)return null;
            loadSlice(client);
            if(!scanned)return null;
            if(tasks.isEmpty() && ++attempts<3) {
                tier=cursor=0;structs=null;scanned=false;seenStructs.clear();conflicts.clear();
                cataloguePartial=false;nextTick=tick+20;return null;
            }
        }
        if(!dirty && tick<nextTick)return null;
        dirty=false;nextTick=tick+10;
        int[] local=new int[WORDS.length],server=new int[WORDS.length];
        boolean[] readable=new boolean[WORDS.length];
        boolean ready=false;
        for(int i=0;i<WORDS.length;i++) {
            try {
                local[i]=client.getVarpValue(WORDS[i]);server[i]=client.getServerVarpValue(WORDS[i]);
                readable[i]=true;ready|=(local[i]&server[i])!=0;
            } catch(RuntimeException unavailable) { /* unread group stays unknown */ }
        }
        Map<String,Object> rows=new LinkedHashMap<>();
        Set<String> unread=new LinkedHashSet<>();
        for(Task t:tasks.values()) {
            String key="task:"+t.id+":";
            rows.put(key+"name",t.name); rows.put(key+"boss",t.boss);rows.put(key+"tier",t.tier);
            int word=t.id/32;
            Boolean done=word<WORDS.length && readable[word]?completion(t.id,local[word],server[word],ready):null;
            if(done==null)unread.add(key+"done");else rows.put(key+"done",done);
        }
        boolean complete = !cataloguePartial && !tasks.isEmpty() && unread.isEmpty() && ready;
        rows.put("complete", complete);
        // Do not re-publish identical periodic samples. A change/disagreement is published on the next sample.
        if(rows.equals(lastRows)&&unread.equals(lastUnread))return null;
        lastRows=Map.copyOf(rows);lastUnread=Set.copyOf(unread);
        return new Reading(rows, unread, complete);
    }
    private void loadSlice(Client client) {
        int work=0;
        while(tier<TIERS.length && work<MAX_STRUCTS_PER_TICK) {
            try {
                if(structs==null) {
                    EnumComposition e=client.getEnum(TIERS[tier]);
                    structs=e==null?null:e.getIntVals();cursor=0;
                    if(structs==null || structs.length==0 || structs.length>MAX_CATALOGUE) {
                        cataloguePartial=true;tier++;structs=null;continue;
                    }
                }
                EnumComposition bosses=client.getEnum(BOSS_ENUM);
                while(cursor<structs.length && work<MAX_STRUCTS_PER_TICK) {
                    int sid=structs[cursor++];work++;
                    if(!seenStructs.add(sid)) {cataloguePartial=true;continue;}
                    if(seenStructs.size()>MAX_CATALOGUE) {cataloguePartial=true;scanned=true;return;}
                    try {
                        StructComposition s=client.getStructComposition(sid);
                        if(s==null){cataloguePartial=true;continue;}
                        int id=s.getIntValue(ID);
                        String name=s.getStringValue(NAME);
                        int bossId=s.getIntValue(BOSS);
                        String boss=bosses==null?null:bosses.getStringValue(bossId);
                        if(id<0 || id>=MAX_CATALOGUE || name==null || name.isBlank() || name.length()>200 ||
                            boss==null || boss.isBlank() || boss.equalsIgnoreCase("null") || boss.length()>200) {
                            cataloguePartial=true;continue;
                        }
                        if(conflicts.contains(id))continue;
                        Task t=new Task(id,tier+1,name.strip(),boss.strip());
                        Task old=tasks.putIfAbsent(id,t);
                        if(old!=null&&!old.same(t)){tasks.remove(id);conflicts.add(id);cataloguePartial=true;}
                    }catch(RuntimeException unavailable){cataloguePartial=true;}
                }
                if(cursor==structs.length){tier++;structs=null;}
            }catch(RuntimeException unavailable){cataloguePartial=true;tier++;structs=null;}
        }
        scanned=tier==TIERS.length;
    }
}
