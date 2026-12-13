package com.feralenterprises.raccoon.playtest.r02.fixture;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The exact skill set of the pinned RuneLite client (1.13.8, {@code net.runelite.api.Skill.values()}: 24 skills including
 * Sailing; the deprecated OVERALL is not an enum constant), by lower-case name, in enum order. A live skills reading is
 * complete only when every one of these has a real level; any missing or extra name never makes it complete.
 */
public final class AccountSkills {
	public static final List<String> ALL = Collections.unmodifiableList(Arrays.asList(
		"attack", "defence", "strength", "hitpoints", "ranged", "prayer", "magic", "cooking", "woodcutting", "fletching",
		"fishing", "firemaking", "crafting", "smithing", "mining", "herblore", "agility", "thieving", "slayer", "farming",
		"runecraft", "hunter", "construction", "sailing"));

	private AccountSkills() { }
}
