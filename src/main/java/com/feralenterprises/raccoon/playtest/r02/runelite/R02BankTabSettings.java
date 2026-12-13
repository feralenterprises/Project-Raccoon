package com.feralenterprises.raccoon.playtest.r02.runelite;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(R02SavedBankTabs.GROUP)
public interface R02BankTabSettings extends Config {
	enum Placement {
		AUTO("Auto"), HEADER("Header");

		private final String label;
		Placement(String label) { this.label = label; }
		@Override public String toString() { return label; }
	}

	@ConfigItem(keyName = R02SavedBankTabs.PLACEMENT, name = "Bank control placement",
		description = "Auto uses the bank rail when available. Header uses the bank header. Changes apply when you reopen the bank.",
		position = 0, hidden = true)
	default Placement placement() { return Placement.AUTO; }

	@ConfigItem(keyName = R02SavedBankTabs.RESTORE_PERSONAL, name = "Restore personal Bank Tags",
		description = "Restore the personal tabs backed up by Raccoon the next time you open your bank.", position = 1)
	default boolean restorePersonal() { return false; }

	@ConfigItem(keyName = R02SavedBankTabs.RESTORE_OWNED, name = "Restore deleted Raccoon tabs",
		description = "Add back any deleted Raccoon tabs the next time you open your bank.", position = 2)
	default boolean restoreOwned() { return false; }
}
