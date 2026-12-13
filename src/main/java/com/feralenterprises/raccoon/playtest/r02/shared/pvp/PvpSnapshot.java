package com.feralenterprises.raccoon.playtest.r02.shared.pvp;

import java.util.List;

/**
 * PVP-001: what the PvP page shows for one signed-in account. {@code fights} is newest first. {@code storageNote}
 * explains when fights could not be saved or read.
 */
public final class PvpSnapshot {
	public final boolean signedIn;
	public final String account;
	public final PvpMode currentArea;
	/** The Wilderness level now, when {@link #currentArea} is the Wilderness and the level was read; else null. */
	public final Integer wildernessLevel;
	public final boolean fightActive;
	public final RiskPreview.Result risk;
	public final List<FightRecord> fights;
	public final String storageNote;

	public PvpSnapshot(boolean signedIn, String account, PvpMode currentArea, boolean fightActive, RiskPreview.Result risk,
			List<FightRecord> fights, String storageNote) {
		this(signedIn, account, currentArea, null, fightActive, risk, fights, storageNote);
	}

	public PvpSnapshot(boolean signedIn, String account, PvpMode currentArea, Integer wildernessLevel, boolean fightActive,
			RiskPreview.Result risk, List<FightRecord> fights, String storageNote) {
		this.signedIn = signedIn;
		this.account = account;
		this.currentArea = currentArea;
		this.wildernessLevel = wildernessLevel;
		this.fightActive = fightActive;
		this.risk = risk == null ? RiskPreview.Result.unavailable("Not read yet.") : risk;
		this.fights = fights == null ? List.of() : List.copyOf(fights);
		this.storageNote = storageNote == null ? "" : storageNote;
	}

	public static final PvpSnapshot SIGNED_OUT = new PvpSnapshot(false, null, null, false, null, List.of(), "");

	public FightRecord last() { return fights.isEmpty() ? null : fights.get(0); }
}
