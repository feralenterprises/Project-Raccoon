package com.feralenterprises.raccoon.playtest.r02.acceptance;

import com.feralenterprises.raccoon.playtest.r02.host.BankCapture;
import com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Outcome;
import com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Raw;
import com.feralenterprises.raccoon.playtest.r02.host.BankCapture.Slot;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Solis review of PR #14 (blocker): a null, unfilled or partially populated BANK container was timestamped and saved
 * as a witnessed bank, overwriting saved stock. The gate (Burrow's semantics) must accept only an open, ready, PIN-free,
 * identity-stable, fully populated read, seen identically twice (three times when empty), and keep the previous bank
 * on any failure.
 */
public final class BankCaptureTests {
	private static int passed, failed;
	static final Instant T = Instant.parse("2026-11-29T12:00:00Z");
	static final long A = 5L, B = 6L;

	static void check(String name, boolean ok) {
		if (ok) passed++; else failed++;
		System.out.println((ok ? "PASS " : "FAIL ") + name);
	}

	static List<Slot> slots(int... idQty) {
		List<Slot> s = new ArrayList<>();
		for (int i = 0; i < idQty.length; i += 2) s.add(new Slot(idQty[i], idQty[i + 1], true));
		return s;
	}

	static Raw open(long acct, List<Slot> s, int tabs) { return new Raw(true, true, true, false, acct, acct, s, tabs); }

	public static void main(String[] args) {
		BankCapture g = new BankCapture();
		List<Slot> full = slots(995, 1_000_000, 1511, 85, 4151, 1);

		check("a missing BANK container is not a bank (not empty, not accepted)", g.offer(open(A, null, 0), T) == Outcome.CONTAINER_UNAVAILABLE && g.accepted() == null);
		check("a single good read waits for its stability witness", g.offer(open(A, full, 3), T) == Outcome.STABILIZING && g.accepted() == null);
		check("the same read on the next tick is accepted with exact quantities", g.offer(open(A, full, 3), T.plusMillis(600)) == Outcome.ACCEPTED
			&& g.accepted().account == A && g.accepted().items.get(995) == 1_000_000L && g.accepted().items.size() == 3);
		BankCapture.Accepted first = g.accepted();

		// Every failure keeps the previous accepted bank.
		check("partially populated (3 slots, tab counts sum 920) is rejected, previous bank kept", g.offer(open(A, full, 920), T) == Outcome.POPULATING && g.accepted() == first);
		check("an unfilled container (items not received) is rejected, previous kept", g.offer(open(A, null, 3), T) == Outcome.CONTAINER_UNAVAILABLE && g.accepted() == first);
		check("bank PIN open is rejected", g.offer(new Raw(true, true, true, true, A, A, full, 3), T) == Outcome.PIN_OPEN && g.accepted() == first);
		check("bank items widget not ready (Bank Tags rebuild) is rejected", g.offer(new Raw(true, true, false, false, A, A, full, 3), T) == Outcome.WIDGET_NOT_READY && g.accepted() == first);
		check("bank closed is rejected", g.offer(new Raw(true, false, false, false, A, A, full, 3), T) == Outcome.WIDGET_NOT_READY);
		check("not logged in is rejected", g.offer(new Raw(false, true, true, false, A, A, full, 3), T) == Outcome.NOT_LOGGED_IN);
		check("account unavailable (-1) is rejected", g.offer(open(-1, full, 3), T) == Outcome.IDENTITY_UNAVAILABLE);
		check("account changed during the read is rejected", g.offer(new Raw(true, true, true, false, A, B, full, 3), T) == Outcome.IDENTITY_CHANGED && g.accepted() == first);
		List<Slot> bad = slots(995, 10);
		bad.add(new Slot(77_777, 1, false));
		check("an unreadable item definition blocks the whole read", g.offer(open(A, bad, 2), T) == Outcome.BAD_DEFINITION && g.accepted() == first);
		List<Slot> huge = new ArrayList<>(Collections.nCopies(BankCapture.MAX_ENTRIES + 1, new Slot(995, 1, true)));
		check("an implausibly large container is rejected", g.offer(open(A, huge, 3), T) == Outcome.TOO_LARGE);

		// Stability resets on any difference; an interleaved failure restarts the witness.
		List<Slot> deposited = slots(995, 1_000_000, 1511, 85, 4151, 1, 385, 20);
		check("a changed bank needs its own two identical reads", g.offer(open(A, deposited, 4), T) == Outcome.STABILIZING && g.accepted() == first);
		g.offer(open(A, null, 4), T);
		check("a failed read between two good ones restarts the witness", g.offer(open(A, deposited, 4), T) == Outcome.STABILIZING && g.accepted() == first);
		check("then accepted", g.offer(open(A, deposited, 4), T.plusSeconds(1)) == Outcome.ACCEPTED && g.accepted().items.get(385) == 20L);

		// Placeholders (quantity 0), empty slots and bank fillers are not items.
		BankCapture p = new BankCapture();
		List<Slot> withPlaceholders = slots(995, 5, 1511, 0, -1, 0, BankCapture.FILLER, 1);
		p.offer(open(A, withPlaceholders, 4), T);
		p.offer(open(A, withPlaceholders, 4), T);
		check("placeholders, empty slots and fillers are excluded", p.accepted() != null && p.accepted().items.equals(Collections.singletonMap(995, 5L)));

		// A genuinely empty bank: accepted only after the longer witness, and distinct from absent.
		BankCapture e = new BankCapture();
		check("an empty bank is not accepted on two reads", e.offer(open(A, slots(), 0), T) == Outcome.STABILIZING && e.offer(open(A, slots(), 0), T) == Outcome.STABILIZING && e.accepted() == null);
		check("an empty bank is accepted on the third identical read as verified empty", e.offer(open(A, slots(), 0), T) == Outcome.ACCEPTED && e.accepted().items.isEmpty());

		// Another account: its reads never extend A's witness and never become A's bank.
		BankCapture w = new BankCapture();
		w.offer(open(A, full, 3), T);
		check("a read of account B does not complete account A's witness", w.offer(open(B, full, 3), T) == Outcome.STABILIZING && w.accepted() == null);
		w.offer(open(B, full, 3), T);
		check("account B's own stable read is attributed to B only", w.accepted() != null && w.accepted().account == B);

		// Relog: the session's accepted bank is forgotten.
		w.reset();
		check("relog forgets the session's accepted bank", w.accepted() == null && !w.stabilizing());

		// Solis follow-up at 8852d6f: distinct ticks, close resets the witness, a witnessed reopen refreshes the time.
		BankCapture t = new BankCapture();
		check("two reads in the same game tick are one witness", t.offer(open(A, full, 3), 7, T) == Outcome.STABILIZING && t.offer(open(A, full, 3), 7, T) == Outcome.STABILIZING && t.accepted() == null);
		check("a read on the next tick completes it", t.offer(open(A, full, 3), 8, T) == Outcome.ACCEPTED);
		BankCapture.Accepted opened = t.accepted();
		check("repeated reads in the same opening keep the same accepted bank (nothing to republish)", t.offer(open(A, full, 3), 9, T.plusSeconds(1)) == Outcome.ACCEPTED && t.accepted() == opened
			&& !t.awaitingWitness());
		t.offer(open(A, deposited, 4), 10, T.plusSeconds(2));
		t.closed();
		check("closing the bank discards an unfinished witness", t.offer(open(A, deposited, 4), 11, T.plusSeconds(3)) == Outcome.STABILIZING && t.accepted() == opened && t.awaitingWitness());
		t.closed();
		t.offer(open(A, full, 3), 20, T.plusSeconds(60));
		check("a witnessed reopen with unchanged contents refreshes the accepted time", t.offer(open(A, full, 3), 21, T.plusSeconds(61)) == Outcome.ACCEPTED
			&& t.accepted() != opened && t.accepted().items.equals(opened.items) && t.accepted().at.equals(T.plusSeconds(61)));
		check("an opening is awaited until its newest read is accepted", new BankCapture().awaitingWitness());

		System.out.println("BankCaptureTests: " + passed + " passed, " + failed + " failed");
		System.exit(failed == 0 ? 0 : 1);
	}
}
