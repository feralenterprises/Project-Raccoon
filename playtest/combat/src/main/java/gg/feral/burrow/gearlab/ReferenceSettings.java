package gg.feral.burrow.gearlab;

import gg.feral.burrow.gearlab.calc.*;
import gg.feral.burrow.gearlab.data.EncounterPhase;
import gg.feral.burrow.gearlab.data.Slot;
import java.util.*;

/**
 * TPT-BGS-W06. The player's own Best Gear Setup settings, read from RuneLite config group {@code bestgearsetup}
 * (the Plugin Hub plugin's group; every key and default below is BestGearSetupConfig v1.1.1 d7ef409, the Plugin Hub
 * commit). When Best Gear Setup is installed, Outfitter searches with these values exactly as
 * {@code BestGearSetupPlugin.buildSettings / runSearch} do, so "Best Gear Setup picks the gear" holds for the user's
 * actual settings, not only for the defaults. Outfitter constraints that still apply: owned items only, TPT's
 * mandatory encounter locks, and the Outfitter attack-type tab.
 */
public final class ReferenceSettings
{
	public static final String GROUP = "bestgearsetup";
	/** Every setting key the reference search reads (BestGearSetupConfig). */
	public static final List<String> KEYS = List.of("mode", "budget", "onSlayerTask", "ancientMagicks", "arceuusSpellbook",
		"membersItems", "ammoCount", "currentHitpoints", "wilderness", "limitWildernessRisk", "maxExpensiveItems",
		"expensiveItemThreshold", "charge", "markOfDarkness", "sunfireRunes", "kandarinDiary", "killSpecials", "specEnergy",
		"drainSpecs", "weaponPoison", "forinthrySurge", "soulreaperStacks", "miningLevel", "encounterPhase", "aoe",
		"aoeTargets", "requireFireProtection", "antifire", "protectMagic", "dmmItems", "betaItems", "bountyHunterItems",
		"requireAtlatlAmmoRecovery", "styleStab", "styleSlash", "styleCrush", "styleRanged", "styleMagic", "styleAtlatl",
		"weaponHands", "calcMode", "searchDepth", "attackXp", "strengthXp", "defenceXp", "fillMode", "defenceFocus",
		"fillMargin", "specVulnerability", "specTomeOfWater", "specElderMaul", "specDwh", "specEmberlight", "specArclight",
		"specTonalztics", "specBgsDamage", "specSeercullDamage", "specAyakDamage", "usePrayers", "thrall", "raidPotions",
		"taskMode", "meleePotionChoice", "rangedPotionChoice", "magicPotionChoice", "locks", "excluded", "blockedSpells",
		"forcedSpells");

	private final Map<String, String> raw;

	/** {@code raw}: key to saved string, absent = Best Gear Setup default. */
	public ReferenceSettings(Map<String, String> raw)
	{
		this.raw = raw == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(raw));
	}

	public Map<String, String> raw()
	{
		return raw;
	}

	private boolean bool(String key, boolean def)
	{
		String v = raw.get(key);
		return v == null ? def : Boolean.parseBoolean(v.trim());
	}

	private int integer(String key, int def)
	{
		try
		{
			String v = raw.get(key);
			return v == null ? def : Integer.parseInt(v.trim());
		}
		catch (NumberFormatException e)
		{
			return def;
		}
	}

	private double decimal(String key, double def)
	{
		try
		{
			String v = raw.get(key);
			return v == null ? def : Double.parseDouble(v.trim());
		}
		catch (NumberFormatException e)
		{
			return def;
		}
	}

	/** A setting as stored, or {@code def} when Best Gear Setup has none saved. */
	public String raw(String key, String def)
	{
		return text(key, def);
	}

	private String text(String key, String def)
	{
		String v = raw.get(key);
		return v == null ? def : v;
	}

	private <E extends Enum<E>> E enumValue(String key, Class<E> type, E def)
	{
		String v = raw.get(key);
		if (v == null)
		{
			return def;
		}
		try
		{
			return Enum.valueOf(type, v.trim());
		}
		catch (IllegalArgumentException e)
		{
			return def;
		}
	}

	public SearchMode mode()
	{
		return enumValue("mode", SearchMode.class, SearchMode.BUDGET);
	}

	public boolean usePrayers()
	{
		return bool("usePrayers", true);
	}

	public boolean thrall()
	{
		return bool("thrall", true);
	}

	public boolean markOfDarkness()
	{
		return bool("markOfDarkness", true);
	}

	public boolean killSpecials()
	{
		return bool("killSpecials", true);
	}

	public boolean raidPotions()
	{
		return bool("raidPotions", true);
	}

	public boolean kandarinDiary()
	{
		return bool("kandarinDiary", false);
	}

	public int ammoCount()
	{
		return integer("ammoCount", 0);
	}

	public int miningLevel()
	{
		return integer("miningLevel", 0);
	}

	public EncounterPhase encounterPhase()
	{
		return enumValue("encounterPhase", EncounterPhase.class, EncounterPhase.STANDARD);
	}

	public int targets()
	{
		return bool("aoe", false) ? integer("aoeTargets", 9) : 1;
	}

	/** taskMode AUTO = Best Gear Setup matches the live task; ON/OFF = its override. Null = AUTO. */
	public Boolean taskOverride()
	{
		String mode = text("taskMode", "AUTO").trim();
		return mode.equals("ON") ? Boolean.TRUE : mode.equals("OFF") ? Boolean.FALSE : null;
	}

	/** "best", "none" or a potion name, as BestGearSetupPlugin.getPotionChoice returns it. */
	public String potion(gg.feral.burrow.gearlab.data.CombatClass cls)
	{
		switch (cls)
		{
			case MELEE:
				return enumValue("meleePotionChoice", PotionOptions.Melee.class, PotionOptions.Melee.BEST).value();
			case RANGED:
				return enumValue("rangedPotionChoice", PotionOptions.Ranged.class, PotionOptions.Ranged.BEST).value();
			default:
				return enumValue("magicPotionChoice", PotionOptions.Magic.class, PotionOptions.Magic.BEST).value();
		}
	}

	/** Attack-type tabs enabled in Best Gear Setup (buildSettings styles). */
	public Set<AttackStyle.Type> styles()
	{
		Set<AttackStyle.Type> styles = EnumSet.noneOf(AttackStyle.Type.class);
		if (bool("styleStab", true)) styles.add(AttackStyle.Type.STAB);
		if (bool("styleSlash", true)) styles.add(AttackStyle.Type.SLASH);
		if (bool("styleCrush", true)) styles.add(AttackStyle.Type.CRUSH);
		if (bool("styleRanged", true)) styles.add(AttackStyle.Type.RANGED);
		if (bool("styleMagic", true)) styles.add(AttackStyle.Type.MAGIC);
		if (bool("styleAtlatl", true)) styles.add(AttackStyle.Type.ATLATL);
		return styles;
	}

	public Map<Slot, SlotLock> locks()
	{
		return SlotLock.parse(text("locks", ""));
	}

	public Set<Integer> excluded()
	{
		Set<Integer> ids = new LinkedHashSet<>();
		for (String part : text("excluded", "").split(","))
		{
			try
			{
				if (!part.trim().isEmpty())
				{
					ids.add(Integer.parseInt(part.trim()));
				}
			}
			catch (NumberFormatException ignored)
			{
			}
		}
		return ids;
	}

	/** BestGearSetupPlugin.buildSettings, with the search mode forced to Outfitter's owned-only. */
	public OptimizerSettings.OptimizerSettingsBuilder settings()
	{
		Set<String> spellbooks = new HashSet<>();
		spellbooks.add("standard");
		if (bool("ancientMagicks", true)) spellbooks.add("ancient");
		if (bool("arceuusSpellbook", true)) spellbooks.add("arceuus");
		return OptimizerSettings.builder()
			.mode(SearchMode.OWNED_ONLY)
			.budget(Math.max(0, Budget.parse(text("budget", "10m"))))
			.wildernessRiskLimited(bool("wilderness", false) && bool("limitWildernessRisk", false))
			.maxExpensiveItems(Math.max(0, Math.min(11, integer("maxExpensiveItems", 3))))
			.expensiveItemThreshold(Math.max(0, Budget.parse(text("expensiveItemThreshold", "1m"))))
			.spellbooks(spellbooks)
			.spellFilter(SpellFilter.parse(text("blockedSpells", ""), text("forcedSpells", "")))
			.styles(styles())
			.weaponHands(enumValue("weaponHands", WeaponHands.class, WeaponHands.ANY))
			.calcMode(enumValue("calcMode", CalcMode.class, CalcMode.DPS))
			.depth(enumValue("searchDepth", SearchDepth.class, SearchDepth.NORMAL))
			.attackXp(bool("attackXp", true))
			.strengthXp(bool("strengthXp", true))
			.defenceXp(bool("defenceXp", true))
			.membersItems(bool("membersItems", true))
			.dmmItems(bool("dmmItems", false))
			.betaItems(bool("betaItems", false))
			.bountyHunterItems(bool("bountyHunterItems", false))
			.requireAtlatlAmmoRecovery(bool("requireAtlatlAmmoRecovery", false))
			.fillMode(enumValue("fillMode", FillMode.class, FillMode.NONE))
			.defenceFocus(enumValue("defenceFocus", DefenceFocus.class, DefenceFocus.TARGET))
			.fillMarginPercent(decimal("fillMargin", 0))
			.ammoCount(ammoCount())
			.killSpecials(killSpecials())
			.specEnergy(enumValue("specEnergy", SpecEnergy.class, SpecEnergy.REGENERATION))
			.drainSpecs(enumValue("drainSpecs", DrainSpecs.class, DrainSpecs.EXPECTED))
			.requireFireProtection(bool("requireFireProtection", true))
			.antifire(enumValue("antifire", Antifire.class, Antifire.SUPER))
			.protectMagic(bool("protectMagic", true))
			.locks(locks())
			.excluded(excluded());
	}

	/** BestGearSetupPlugin.runSearch modifiers ({@code minedLevel} = the account's real Mining level). */
	public CombatModifiers modifiers(boolean kandarin, int minedLevel)
	{
		int mining = integer("miningLevel", 0);
		return CombatModifiers.builder()
			.currentHitpoints(integer("currentHitpoints", 0))
			.wilderness(bool("wilderness", false))
			.forinthrySurge(bool("forinthrySurge", false))
			.weaponPoison(enumValue("weaponPoison", WeaponPoison.class, WeaponPoison.NONE))
			.charge(bool("charge", false))
			.markOfDarkness(markOfDarkness())
			.sunfireRunes(bool("sunfireRunes", false))
			.kandarinDiary(kandarin)
			.soulreaperStacks(integer("soulreaperStacks", 0))
			.miningLevel(mining == 0 ? minedLevel : mining)
			.build();
	}

	/** BestGearSetupPlugin.specials: pre-fight defence reductions from the Fight settings. */
	public SpecialAttacks preFightSpecs()
	{
		return SpecialAttacks.builder()
			.vulnerability(bool("specVulnerability", false) || bool("specTomeOfWater", false))
			.tomeOfWater(bool("specTomeOfWater", false))
			.elderMaul(integer("specElderMaul", 0))
			.dragonWarhammer(integer("specDwh", 0))
			.emberlight(integer("specEmberlight", 0))
			.arclight(integer("specArclight", 0))
			.tonalztics(integer("specTonalztics", 0))
			.bandosGodswordDamage(integer("specBgsDamage", 0))
			.seercullDamage(integer("specSeercullDamage", 0))
			.ayakDamage(integer("specAyakDamage", 0))
			.build();
	}

	/** Saved values that differ from Best Gear Setup's defaults, for the plan notes and the diagnostic. */
	public Map<String, String> nonDefault()
	{
		ReferenceSettings defaults = new ReferenceSettings(Map.of());
		Map<String, String> out = new TreeMap<>();
		for (String key : KEYS)
		{
			if (!raw.containsKey(key))
			{
				continue;
			}
			String v = raw.get(key);
			String d = defaults.defaultText(key);
			if (d == null || !same(d, v.trim()))
			{
				out.put(key, v);
			}
		}
		return out;
	}

	private static boolean same(String a, String b)
	{
		if (a.equalsIgnoreCase(b))
		{
			return true;
		}
		try
		{
			return Double.parseDouble(a) == Double.parseDouble(b);
		}
		catch (NumberFormatException e)
		{
			return false;
		}
	}

	private String defaultText(String key)
	{
		switch (key)
		{
			case "mode": return "BUDGET";
			case "budget": return "10m";
			case "expensiveItemThreshold": return "1m";
			case "maxExpensiveItems": return "3";
			case "aoeTargets": return "9";
			case "specEnergy": return "REGENERATION";
			case "drainSpecs": return "EXPECTED";
			case "weaponPoison": return "NONE";
			case "encounterPhase": return "STANDARD";
			case "antifire": return "SUPER";
			case "weaponHands": return "ANY";
			case "calcMode": return "DPS";
			case "searchDepth": return "NORMAL";
			case "fillMode": return "NONE";
			case "defenceFocus": return "TARGET";
			case "fillMargin": return "0.0";
			case "taskMode": return "AUTO";
			case "meleePotionChoice": case "rangedPotionChoice": case "magicPotionChoice": return "BEST";
			case "specVulnerability": case "specTomeOfWater": return "false"; // W07: booleans, not "0" like the other spec* counts
			case "locks": case "excluded": case "blockedSpells": case "forcedSpells": return "";
			case "ancientMagicks": case "arceuusSpellbook": case "membersItems": case "markOfDarkness":
			case "killSpecials": case "requireFireProtection": case "protectMagic": case "usePrayers": case "thrall":
			case "raidPotions": case "attackXp": case "strengthXp": case "defenceXp":
			case "styleStab": case "styleSlash": case "styleCrush": case "styleRanged": case "styleMagic": case "styleAtlatl":
				return "true";
			default:
				return key.startsWith("spec") || key.endsWith("Level") || key.equals("ammoCount") || key.equals("currentHitpoints")
					|| key.equals("soulreaperStacks") ? "0" : "false";
		}
	}
}
