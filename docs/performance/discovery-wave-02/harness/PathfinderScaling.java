package com.feralenterprises.raccoon.playtest.r02.panel.pathfinder;

import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.*;
import java.lang.management.ManagementFactory;
import java.util.*;
import java.util.function.Supplier;

public final class PathfinderScaling {
    static final com.sun.management.ThreadMXBean THREADS =
        (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    static volatile Object sink;

    private static Account fixture(int size, String state, long xp) {
        var bank = new LinkedHashMap<String, Object>();
        for (int i = 0; i < size; i++) bank.put(Integer.toString(40000 + i), 1L);
        if (size > 0) bank.put("1511", 500L);
        var data = new LinkedHashMap<String, Object>();
        Map<String,Object> skills = new LinkedHashMap<>();
        for (String skill : List.of("ATTACK", "STRENGTH", "DEFENCE", "HITPOINTS", "RANGED", "PRAYER", "MAGIC",
            "COOKING", "WOODCUTTING", "FLETCHING", "FISHING", "FIREMAKING", "CRAFTING", "SMITHING", "MINING",
            "HERBLORE", "AGILITY", "THIEVING", "SLAYER", "FARMING", "RUNECRAFT", "HUNTER", "CONSTRUCTION")) {
            skills.put(skill, Map.of("level", 50L, "xp", skill.equals("FIREMAKING") ? xp : 101333L));
        }
        data.put("skills", skills);
        data.put("questsComplete", true);
        if (state.equals("complete")) {
            data.put("quests", Map.of("THE_DIG_SITE", "FINISHED", "TEMPLE_OF_IKOV", "FINISHED", "THE_TOURIST_TRAP", "FINISHED",
                "TROLL_STRONGHOLD", "FINISHED", "PRIEST_IN_PERIL", "FINISHED", "WATERFALL_QUEST", "FINISHED"));
        }
        if (!state.equals("unknown")) {
            data.put("bank", bank);
            data.put("bankComplete", !state.equals("historical"));
            data.put("bankNote", state.equals("historical") ? "saved" : "current");
        }
        return new Account(data);
    }

    static void measure(String label, int n, Supplier<?> f) {
        long id = Thread.currentThread().getId();
        long startCpu = THREADS.getCurrentThreadCpuTime();
        long startBytes = THREADS.getThreadAllocatedBytes(id);
        long[] elapsed = new long[n];
        for (int i = 0; i < n; i++) {
            long start = System.nanoTime();
            sink = f.get();
            elapsed[i] = System.nanoTime() - start;
        }
        long cpu = THREADS.getCurrentThreadCpuTime() - startCpu;
        long bytes = THREADS.getThreadAllocatedBytes(id) - startBytes;
        Arrays.sort(elapsed);
        System.out.printf(Locale.ROOT,"%s n=%d median=%.3f p95=%.3f max=%.3f cpu_ms=%.3f KiB/op=%.1f%n",
            label,n,elapsed[n/2]/1e6,elapsed[(int)Math.ceil(n*.95)-1]/1e6,elapsed[n-1]/1e6,cpu/1e6,bytes/1024.0/n);
    }

    static void goal(GoalPlanner planner, String id, Account account, String label) {
        long start = System.nanoTime();
        var plan = planner.plan(id, account, false);
        var nodes = (List<?>) plan.get("nodes");
        if (nodes == null || nodes.isEmpty()) throw new AssertionError(id);
        System.out.printf(Locale.ROOT, "goal %s/%s first_ms=%.3f graph=%d progress=%s%n",
            id,label,(System.nanoTime()-start)/1e6,nodes.size(),plan.get("progress"));
        var repeat = planner.plan(id,account,false);
        if (!plan.equals(repeat)) throw new AssertionError("Nondeterministic " + id);
        measure("plan/" + id + "/" + label, 12, () -> planner.plan(id,account,false));
        measure("model/" + id + "/" + label, 12, () -> new GoalMapModel(plan));
    }

    public static void main(String[] args) throws Exception {
        THREADS.setThreadCpuTimeEnabled(true);
        long start = System.nanoTime(), alloc = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
        var knowledge = Knowledge.bundled();
        System.out.printf(Locale.ROOT,"knowledge first_ms=%.3f KiB=%.1f nodes=%d same_instance=%s%n",
            (System.nanoTime()-start)/1e6,(THREADS.getThreadAllocatedBytes(Thread.currentThread().getId())-alloc)/1024.0,
            knowledge.nodes.size(),knowledge==Knowledge.bundled());
        var planner = new GoalPlanner(knowledge);
        for (String id : List.of("DESERT_TREASURE_II", "DRAGON_SLAYER_II", "SONG_OF_THE_ELVES",
                "MONKEY_MADNESS_II", "ARDOUGNE_HARD", "skill:FIREMAKING:75")) {
            goal(planner,id,fixture(400,"current",101333),"400-current");
        }
        for (int size : new int[]{100,800,1400}) {
            goal(planner,"DESERT_TREASURE_II",fixture(size,"current",101333),size+"-current");
        }
        goal(planner,"DESERT_TREASURE_II",fixture(800,"historical",101333),"800-historical");
        goal(planner,"DESERT_TREASURE_II",fixture(800,"complete",101333),"800-some-completed");
        goal(planner,"skill:FIREMAKING:75",fixture(0,"unknown",101333),"unknown-bank");
        var batch = new ArrayList<Account>();
        for (int i = 0; i < 24; i++) batch.add(fixture(400,"current",101333+i));
        var cursor = new java.util.concurrent.atomic.AtomicInteger();
        measure("plan/DT2/repeated-XP-only",24,() -> planner.plan("DESERT_TREASURE_II",batch.get(cursor.getAndIncrement()),false));
        goal(planner,"GOAL:GRANDMASTER_QUESTS",fixture(400,"current",101333),"400-current");
    }
}
