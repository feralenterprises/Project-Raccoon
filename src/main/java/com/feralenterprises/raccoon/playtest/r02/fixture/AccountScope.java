package com.feralenterprises.raccoon.playtest.r02.fixture;

import java.util.Objects;

/**
 * Who the fixture data belongs to: a demo account id (or none when signed out) and an epoch. A different account or
 * epoch is a different scope: the shell discards every route page and Back history.
 */
public final class AccountScope {
	private final String account;
	private final int epoch;

	private AccountScope(String account, int epoch) {
		if (account != null && account.isEmpty()) throw new IllegalArgumentException("empty account");
		this.account = account;
		this.epoch = epoch;
	}

	public static AccountScope of(String account, int epoch) { return new AccountScope(Objects.requireNonNull(account), epoch); }
	public static AccountScope signedOut(int epoch) { return new AccountScope(null, epoch); }

	/** Prefix of a live game account's opaque key (host LiveObservation.accountKey); demo accounts are "A", "B". */
	public static final String LIVE_PREFIX = "live-";

	/** Demo account id ("A", "B"), a live account's opaque key ("live-..."), or null when signed out. */
	public String account() { return account; }
	public boolean signedIn() { return account != null; }
	/** A real game account observed by the PLAY launch (never a demo). */
	public boolean live() { return account != null && account.startsWith(LIVE_PREFIX); }
	/** What the panels call this account: "Live account", "Demo A", or null when signed out. The live key is never shown. */
	public String label() { return account == null ? null : live() ? "Live account" : "Demo " + account; }
	public int epoch() { return epoch; }

	@Override
	public boolean equals(Object o) {
		return o instanceof AccountScope && Objects.equals(account, ((AccountScope) o).account) && epoch == ((AccountScope) o).epoch;
	}

	@Override
	public int hashCode() { return Objects.hash(account, epoch); }

	@Override
	public String toString() { return (account == null ? "logout" : account) + ":" + epoch; }
}
