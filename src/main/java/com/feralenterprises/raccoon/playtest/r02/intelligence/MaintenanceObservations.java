package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountMaintenance;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountMaintenance.Benefit;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountMaintenance.Claim;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.util.Text;

/** Transient upkeep observations. Native reads are confined to the client thread. */
final class MaintenanceObservations {
	private static final String DIARY_SOURCE = "Live diary claim flag";
	private static final String KINGDOM_SOURCE = "Live Kingdom counters";
	private static final String ESTIMATE_SOURCE = "RuneLite Kingdom login estimate";
	private static final String TEARS_NOTICE = "You are eligible to drink from the Tears of Guthix.";
	private static final Pattern KINGDOM_NOTICE = Pattern.compile(
		"Your Kingdom of Miscellania approval is ([0-9]{1,3})%, and your coffer has ([0-9][0-9,.]{0,13})([KMB]?) coins\\.");
	private static final int LOGIN_SETTLE_TICKS = 3;

	private final Client client;
	private long account = -1;
	private int ticks;
	private final EnumMap<Benefit, Claim> daily = new EnumMap<>(Benefit.class);
	private Claim tears;
	private Kingdom exact, estimate;
	private volatile Published latest;

	MaintenanceObservations(Client client) { this.client = client; }

	AccountMaintenance forAccount(long hash, Instant now) {
		Published p = latest;
		if (p == null || p.account != hash) return AccountMaintenance.UNKNOWN;
		Kingdom kingdom = p.kingdom;
		if (kingdom == null || !now.isBefore(kingdom.until))
			return new AccountMaintenance(p.claims, Evidence.unknown(), Evidence.unknown(), Evidence.unknown());
		String source = kingdom.estimated ? ESTIMATE_SOURCE : KINGDOM_SOURCE;
		return new AccountMaintenance(p.claims, Evidence.quantity(kingdom.coffer, kingdom.at, source),
			Evidence.count(kingdom.approval, kingdom.at, source), Evidence.unknown(), kingdom.estimated);
	}

	void reset() {
		account = -1;
		ticks = 0;
		daily.clear();
		exact = null;
		estimate = null;
		tears = null;
		latest = null;
	}

	private boolean identify() {
		if (!client.isClientThread() || client.getGameState() != GameState.LOGGED_IN) return false;
		long hash = client.getAccountHash();
		if (hash != account) {
			reset();
			account = hash;
		}
		var worlds = client.getWorldType();
		return hash != -1 && worlds != null && worlds.contains(WorldType.MEMBERS)
			&& java.util.Collections.disjoint(worlds, RuneLiteAccountObserver.NONSTANDARD_WORLDS);
	}

	boolean tick(Instant now) {
		boolean hadEvidence = latest != null;
		if (!identify()) return hadEvidence && latest == null;
		if (ticks < LOGIN_SETTLE_TICKS) {
			ticks++;
			if (ticks < LOGIN_SETTLE_TICKS) return false;
		}
		Instant endOfDay = now.truncatedTo(ChronoUnit.DAYS).plus(1, ChronoUnit.DAYS);
		// These are the same unlock and claim flags used by the pinned RuneLite Daily Task Indicator.
		daily(Benefit.BATTLESTAVES, VarbitID.VARROCK_DIARY_EASY_COMPLETE, VarbitID.ZAFF_LAST_CLAIMED, now, endOfDay);
		daily(Benefit.FLAX, VarbitID.KANDARIN_DIARY_EASY_COMPLETE, VarbitID.SEERS_FREE_FLAX, now, endOfDay);
		daily(Benefit.WILDERNESS_RUNES, VarbitID.WILDERNESS_DIARY_EASY_COMPLETE, VarbitID.LUNDAIL_LAST_CLAIMED, now, endOfDay);
		int coffer = varbit(VarbitID.MISC_COFFERS);
		int approval = varbit(VarbitID.MISC_APPROVAL);
		// The server only refreshes the Kingdom counters while the player is in Miscellania; elsewhere they still hold the
		// values from the last visit, before the daily decay (owner live audit 2026-12-12: 100% / 7.5M shown as verified
		// while the game's own login notice said 96% / 7.2M). They are current only when read inside the kingdom; a
		// reading taken there stays current until the next daily reset. Away from the kingdom only the login estimate is
		// published, labelled as an estimate, or nothing.
		if (client.getServerVarpValue(VarPlayerID.MISC_QUEST) > 0 && coffer >= 0 && approval >= 0 && approval <= 127
				&& atKingdom()) {
			int percent = approval * 100 / 127;
			if (exact == null || exact.coffer != coffer || exact.approval != percent || !exact.until.equals(endOfDay))
				exact = new Kingdom(coffer, percent, now, endOfDay, false);
		} else if (exact != null && !now.isBefore(exact.until)) exact = null;
		if (estimate != null && !now.isBefore(estimate.until)) estimate = null;
		if (tears != null && !now.isBefore(tears.validUntil)) tears = null;
		return publish();
	}

	private boolean atKingdom() {
		var local = client.getLocalPlayer();
		var location = local == null ? null : local.getWorldLocation();
		int region = location == null ? -1 : location.getRegionID();
		return region == 10044 || region == 10300;
	}

	private void daily(Benefit benefit, int unlock, int flag, Instant now, Instant expiry) {
		int value = varbit(unlock) == 1 ? varbit(flag) : -1;
		if (value < 0) {
			daily.remove(benefit);
			return;
		}
		AccountMaintenance.Status status = value == 0 ? AccountMaintenance.Status.AVAILABLE : AccountMaintenance.Status.CLAIMED;
		Claim before = daily.get(benefit);
		if (before == null || before.status != status || !before.validUntil.equals(expiry)) {
			daily.put(benefit, new Claim(AccountMaintenance.Confidence.VERIFIED, status, now, expiry, null, DIARY_SOURCE));
		}
	}

	private int varbit(int id) {
		try { return client.getServerVarbitValue(id); }
		catch (RuntimeException unread) { return -1; }
	}

	boolean chat(ChatMessageType type, String name, String body, Instant now) {
		if ((type != ChatMessageType.GAMEMESSAGE && type != ChatMessageType.CONSOLE)
				|| name != null && !name.isBlank() || body == null || !identify()) return false;
		String message = Text.removeTags(body).strip();
		Instant midnight = now.truncatedTo(ChronoUnit.DAYS).plus(1, ChronoUnit.DAYS);
		if (type == ChatMessageType.GAMEMESSAGE && message.equals(TEARS_NOTICE)) {
			tears = new Claim(AccountMaintenance.Confidence.VERIFIED, AccountMaintenance.Status.AVAILABLE,
				now, midnight, null, "Game login eligibility notice");
			return publish();
		}
		if (type != ChatMessageType.CONSOLE) return false;
		Matcher match = KINGDOM_NOTICE.matcher(message);
		if (!match.matches()) return false;
		try {
			int approval = Integer.parseInt(match.group(1));
			long amount = new BigDecimal(match.group(2).replace(",", "")).movePointRight(
				match.group(3).equals("K") ? 3 : match.group(3).equals("M") ? 6 : match.group(3).equals("B") ? 9 : 0).longValueExact();
			if (approval > 100 || amount < 0 || amount > Integer.MAX_VALUE) return false;
			estimate = new Kingdom(amount, approval, now, midnight, true);
			return publish();
		} catch (ArithmeticException | NumberFormatException invalid) {
			return false;
		}
	}

	boolean varChanged(int varp, int varbit) {
		if (tears == null || (varp != VarPlayerID.TOG_MINIGAME && varbit != VarbitID.TOG_MINIGAME_COLLECTING)) return false;
		tears = null;
		return publish();
	}

	private boolean publish() {
		Kingdom kingdom = exact != null && (estimate == null || !exact.at.isBefore(estimate.at)) ? exact
			: estimate != null ? estimate : exact;
		Published before = latest;
		if (before != null && before.account == account && before.kingdom == kingdom
				&& before.claims.size() == daily.size() + (tears == null ? 0 : 1)
				&& before.claims.get(Benefit.TEARS_OF_GUTHIX) == tears
				&& before.claims.entrySet().containsAll(daily.entrySet())) return false;
		EnumMap<Benefit, Claim> claims = new EnumMap<>(daily);
		if (tears != null) claims.put(Benefit.TEARS_OF_GUTHIX, tears);
		latest = new Published(account, Map.copyOf(claims), kingdom);
		return true;
	}

	private static final class Published {
		final long account;
		final Map<Benefit, Claim> claims;
		final Kingdom kingdom;

		Published(long account, Map<Benefit, Claim> claims, Kingdom kingdom) {
			this.account = account;
			this.claims = claims;
			this.kingdom = kingdom;
		}
	}

	private static final class Kingdom {
		final long coffer;
		final int approval;
		final Instant at, until;
		final boolean estimated;

		Kingdom(long coffer, int approval, Instant at, Instant until, boolean estimated) {
			this.coffer = coffer;
			this.approval = approval;
			this.at = at;
			this.until = until;
			this.estimated = estimated;
		}
	}
}
