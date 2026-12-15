package com.feralenterprises.raccoon.playtest.r02.shared;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Wilderness Best in Bank preferences (ported from Project Burrow's TrashPanda settings): an explicit opt-in, the Main-mode
 * GP limit per carried item and how many high-value items the kit may use. Death outcomes are judged only from this
 * account's own Items Kept on Death captures; {@link #status()} tells the player what is still needed. EDT for reads.
 */
public abstract class WildernessSettings {
	public static final WildernessSettings NONE = new WildernessSettings() {
		@Override public boolean available() { return false; }
		@Override public boolean enabled() { return false; }
		@Override public int itemBudget() { return 100_000; }
		@Override public int protectedSlots() { return 3; }
		@Override public String status() { return ""; }
		@Override public void setEnabled(boolean on) { }
		@Override public void setItemBudget(int gp) { }
		@Override public void setProtectedSlots(int slots) { }
	};

	private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

	public abstract boolean available();
	public abstract boolean enabled();
	public boolean escapeSwitches() { return false; }
	public void setEscapeSwitches(boolean on) { }
	public abstract int itemBudget();
	public abstract int protectedSlots();
	public abstract String status();
	public abstract void setEnabled(boolean on);
	public abstract void setItemBudget(int gp);
	public abstract void setProtectedSlots(int slots);

	public void addListener(Runnable listener) { listeners.add(listener); }
	public void removeListener(Runnable listener) { listeners.remove(listener); }
	protected void changed() { for (Runnable r : listeners) r.run(); }
}
