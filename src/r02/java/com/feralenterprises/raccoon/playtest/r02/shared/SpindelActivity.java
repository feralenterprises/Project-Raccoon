package com.feralenterprises.raccoon.playtest.r02.shared;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Client-tick evidence for the Current Activity view, scoped by the owning ActivityFeed login. */
public final class SpindelActivity {
	private static final long IDLE_TICKS = 17;
	private static final Pattern KC = Pattern.compile("Your Spindel kill count is(?:: *| +)([0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)\\.?");
	private static final Pattern COLOUR = Pattern.compile("</?col(?:=[0-9a-fA-F]{1,8})?>");

	private long tick = -1, lastTarget = -1, activeTicks, deathTick = -1, receiptTick = -1;
	private int target = -1, highestCount, kills;
	private boolean active;

	public void sample(long now, int index) {
		if (now <= tick) return;
		if (active && index >= 0 && index == target && now - tick == 1) activeTicks++;
		tick = now;
		active = index >= 0;
		if (active) {
			target = index;
			lastTarget = now;
		} else if (lastTarget >= 0 && now - lastTarget >= IDLE_TICKS) {
			lastTarget = deathTick = receiptTick = -1;
			target = -1;
			kills = 0;
			activeTicks = 0;
		}
	}

	public void death(long now, int index) {
		if (lastTarget < 0 || now < lastTarget || now - lastTarget > 1 || target != index) return;
		target = -1;
		deathTick = now;
		pair();
	}

	public void receipt(long now, String message) {
		if (message == null || message.length() > 160) return;
		var match = KC.matcher(COLOUR.matcher(message).replaceAll(""));
		if (!match.matches()) return;
		int count;
		try { count = Integer.parseInt(match.group(1).replace(",", "")); }
		catch (NumberFormatException invalid) { return; }
		if (count <= highestCount) return;
		highestCount = count; // absolute receipt prevents duplicates; its value is never a session delta
		if (lastTarget < 0 || now < lastTarget || now - lastTarget > 2) return;
		receiptTick = now;
		pair();
	}

	private void pair() {
		if (deathTick < 0 || receiptTick < 0 || Math.abs(deathTick - receiptTick) > 1) return;
		kills++;
		deathTick = receiptTick = -1;
	}

	public ActivityFeed.View view(String account) {
		if (lastTarget < 0) return null;
		long seconds = activeTicks * 3 / 5;
		String time = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
		return new ActivityFeed.View(account, "Spindel", active ? "Active" : "Idle", active, List.of(
			new ActivityFeed.Row("Active time", time, "", 0, false),
			new ActivityFeed.Row("Session kills", kills == 0 ? "—" : Integer.toString(kills), kills == 0 ? "Awaiting witnessed kill" : "", 0, false)),
			List.of("Active time uses consecutive target observations. Kills require a matched defeat and game count receipt."), 0);
	}
}
