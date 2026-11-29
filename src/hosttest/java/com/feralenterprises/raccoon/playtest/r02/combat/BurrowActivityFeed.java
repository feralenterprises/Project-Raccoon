package com.feralenterprises.raccoon.playtest.r02.combat;

import com.feralenterprises.raccoon.playtest.r02.shared.ActivityFeed;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * TEST DOUBLE, root hosttest classpath only (never in the host JAR, where playtest/combat provides the real class of
 * this name): records what the plugin glue passes to Current Activity, so LiveTests prove the glue without Burrow.
 * HostLifecycle loads it by the same name and constructor as the real feed.
 */
public final class BurrowActivityFeed implements ActivityFeed {
	public static final List<String> CALLS = Collections.synchronizedList(new ArrayList<>());
	public static volatile boolean wantsInventory;

	public BurrowActivityFeed(BiConsumer<String, String> record) { }

	@Override public void login(String accountKey, long tick) { CALLS.add("login " + accountKey); }
	@Override public void logout() { CALLS.add("logout"); }
	@Override public void xp(long tick, String eventId, String skill, long delta, long total) { CALLS.add("xp " + skill + " +" + delta + " =" + total); }
	@Override public void chat(long tick, String eventId, String message) { CALLS.add("chat " + message); }
	@Override public void inventory(long tick, Map<Integer, Integer> carried, Map<Integer, String> names) { CALLS.add("inventory " + carried); }
	@Override public void tick(long tick, boolean bankOpen, int[] regions, int x, int y, int plane, int animation, Map<Long, Integer> vars) {
		CALLS.add("tick bank=" + bankOpen + " at=" + x + "," + y + "," + plane + " anim=" + animation + " vars=" + vars);
	}
	@Override public int[][] polledVars() { return new int[][] {{0, 4171}, {1, 300}}; }
	@Override public boolean needsInventory() { return wantsInventory; }
}
