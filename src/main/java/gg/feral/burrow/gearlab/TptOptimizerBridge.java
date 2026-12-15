package gg.feral.burrow.gearlab;
import gg.feral.burrow.gearlab.data.Spell;

import com.google.gson.Gson;
import gg.feral.burrow.gearlab.calc.AttackStyle;
import gg.feral.burrow.gearlab.calc.CombatContext;
import gg.feral.burrow.gearlab.calc.CombatModifiers;
import gg.feral.burrow.gearlab.calc.CalcMode;
import gg.feral.burrow.gearlab.calc.DefenceFocus;
import gg.feral.burrow.gearlab.calc.EncounterObjective;
import gg.feral.burrow.gearlab.calc.EncounterPhases;
import gg.feral.burrow.gearlab.calc.FillMode;
import gg.feral.burrow.gearlab.calc.MonsterStates;
import gg.feral.burrow.gearlab.calc.Optimizer;
import gg.feral.burrow.gearlab.calc.OptimizerSettings;
import gg.feral.burrow.gearlab.calc.PlayerLevels;
import gg.feral.burrow.gearlab.calc.PotionChoice;
import gg.feral.burrow.gearlab.calc.SearchMode;
import gg.feral.burrow.gearlab.calc.SetupResult;
import gg.feral.burrow.gearlab.calc.SlotLock;
import gg.feral.burrow.gearlab.calc.SpecialAttacks;
import gg.feral.burrow.gearlab.calc.WeaponRules;
import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.gearlab.data.EncounterPhase;
import gg.feral.burrow.gearlab.data.GameData;
import gg.feral.burrow.gearlab.data.GameDataLoader;
import gg.feral.burrow.gearlab.data.GearItem;
import gg.feral.burrow.gearlab.data.Monster;
import gg.feral.burrow.gearlab.data.OffensivePrayer;
import gg.feral.burrow.gearlab.data.Potion;
import gg.feral.burrow.gearlab.data.Slot;
import gg.feral.burrow.gearlab.data.WikiMonsters;
import java.io.IOException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.runelite.client.game.ItemVariationMapping;

/**
 * TPT-C05 (TPT-authored, not donor code). The single entry point from TrashPanda Tracker into the Feral Gear Lab
 * optimizer ({@link Optimizer#optimize}). It lives in the donor package only so it can call the donor's
 * package-private {@link PrayerUnlocks} and {@link BoostAccess} exactly as the donor plugin does.
 *
 * <p>Search the attack tabs separately, then compare their worn results under a shared damage floor.
 * Inputs follow the
 * donor defaults (bundled Wiki game data and monster, standard encounter phase, full-health state with whole-fight
 * health states, strongest offensive prayer the levels and observed unlocks allow, best OWNED potion boost, donor
 * fill mode NONE) except where a TPT product constraint is stated:
 * <ul>
 *   <li>{@link SearchMode#OWNED_ONLY} (the donor default is "owned + 10m budget"; Outfitter plans owned gear only).
 *   <li>Thrall, Mark of Darkness and kill-special rotation are explicit {@link Request} inputs, default OFF: TPT does
 *       not observe the Arceuus spellbook, and the bank layout holds one worn set. The native TPT host now supplies
 *       the owner's ON defaults (or explicit saved OFF settings). Compare both plugins with matching inputs.
 *   <li>Raid potions off (no TPT Best in Bank boss is a raid).
 * </ul>
 */
public final class TptOptimizerBridge
{
	/** Engine identity reported in every trace. */
	public static final String ENGINE = "Feral Gear Lab optimizer (Best Gear Setup v1.1.1 d7ef409, gg.feral.burrow.gearlab.calc.Optimizer)";

	private static volatile Gson configuredGson;
	private static volatile GameData data;
	private static volatile String loadFailure;

	private TptOptimizerBridge()
	{
	}

	/** Bind the running client's JSON service before opening the planner. */
	public static synchronized void useGson(Gson gson) {
		if (configuredGson == null) configuredGson = java.util.Objects.requireNonNull(gson);
	}

	private static Gson gson() {
		Gson current = configuredGson;
		if (current == null) throw new IllegalStateException("Gear Lab needs the host Gson");
		return current;
	}

	/** Inputs, already translated and trust-filtered by the TPT adapter. */
	public static final class Request
	{
		public String monster;
        /** Required spells for a hybrid mechanic. Empty preserves the reference search. */
        public Set<String> phaseSpells=Collections.emptySet();
		public CombatClass combatClass;
		/** Real levels; null entries were not observed and are searched as 99 (the donor's assumed-levels rule). */
		public Integer attack, strength, defence, ranged, magic, prayer, hitpoints, slayer, mining;
		/** Trusted physical holdings (bank + inventory + worn) after the TPT trust filter. */
		public Map<Integer, Long> holdings = Collections.emptyMap();
		public boolean onSlayerTask;
		/** Default donor mode is NONE. Outfitter requests its own zero-loss armour fill. */
		public FillMode fillMode = FillMode.NONE;
		/** Null without a verified local Moonlight potion route. */
		public Integer moonlightHerblore;
		public boolean karuulmDungeon;
		/** TPT-BGS-W04: the donor's Thrall setting (donor default ON). Off unless explicitly enabled. */
		public boolean thrall;
		/** TPT-BGS-W04: the donor's Mark of Darkness setting (donor default ON). Off unless explicitly enabled. */
		public boolean markOfDarkness;
		/** TPT-BGS-W04: the donor's "special attacks during the kill" setting (donor default ON). */
		public boolean killSpecials;
		/**
		 * TPT-BGS-W04: gated prayers the account was observed to have unlocked (donor {@code PrayerUnlocks.read}).
		 * Null = not observed: the donor then assumes every gated prayer is unlocked, and so does this bridge.
		 */
		public Set<String> prayerUnlocks;
		/** TPT-BGS-W04: the donor's Kandarin hard diary flag (enchanted bolt bonus). False unless observed. */
		public boolean kandarinDiary;
		/**
		 * TPT-BGS-W06: the player's saved Best Gear Setup settings (config group bestgearsetup). Null = not installed:
		 * the W04 behaviour (reference defaults with the Outfitter thrall/specials toggles) applies.
		 */
		public ReferenceSettings reference;
		/** Optimizer slot locks (the donor's own constraint mechanism): TPT mandatory/recommended protection. */
		public Map<Slot, SlotLock> locks = Collections.emptyMap();
		/** Minimum held stack for consumed ammunition (the donor's Ammo quantity); 0 does not count ammo. */
		public int ammoCount;
		/** The donor's Kourend &amp; Kebos elite diary flag (Karuulm boots exemption). TPT does not observe diaries. */
		public boolean kourendEliteDiary;
		/**
		 * OUTFITTER-SWEEP-02: the donor's "Members items" setting. False restricts the search to free-to-play equipment
		 * based on observed world eligibility, not boss availability. Defaults to true for legacy callers.
		 */
		public boolean membersItems = true;
		/**
		 * TPT-PARITY-W02: restrict the search to these attack types (Best Gear Setup's separate Stab/Slash/Crush
		 * buttons). Null keeps the class default; types outside the class are ignored.
		 */
		public Set<AttackStyle.Type> attackTypes;
	}

	/** What the optimizer returned, plus the inputs it actually ran with (for the audit trace). */
	public static final class Outcome
	{
		public final SetupResult result;
		public final String failure;
		public final PlayerLevels levels;
		public final Map<CombatClass, OffensivePrayer> prayers;
		public final Map<String, Integer> boostedLevels;
		public final String monster;
		public final Set<AttackStyle.Type> styles;
		/** TPT-BGS-W04: the combat assumptions the search actually ran with, for the trace and comparisons. */
		public String assumptions = "";
		public String objective = "";
		/** TPT-BGS-W06: the exact request as one JSON line, replayable against the reference engine. */
		public String replay = "";
		private CombatContext combatContext;
		private Set<Integer> excludedItems = Set.of();

		public CombatContext combatContext() { return combatContext; }
		public Set<Integer> excludedItems() { return excludedItems; }

		Outcome(SetupResult result, String failure, PlayerLevels levels, Map<CombatClass, OffensivePrayer> prayers,
			Map<String, Integer> boostedLevels, String monster, Set<AttackStyle.Type> styles)
		{
			this.result = result;
			this.failure = failure;
			this.levels = levels;
			this.prayers = prayers;
			this.boostedLevels = boostedLevels;
			this.monster = monster;
			this.styles = styles;
		}
	}

	/** Bundled Wiki data, parsed once. Null when the bundled resources cannot be read. */
	public static GameData gameData()
	{
		GameData loaded = data;
		if (loaded != null || loadFailure != null)
		{
			return loaded;
		}
		synchronized (TptOptimizerBridge.class)
		{
			if (data == null && loadFailure == null)
			{
				try
				{
					OwnershipRules.init(gson());
					data = new GameDataLoader(gson()).loadGameData();
				}
				catch (IOException | RuntimeException e)
				{
					loadFailure = "Feral Gear Lab game data could not be loaded: " + e;
				}
			}
			return data;
		}
	}

	/** TPT-BGS-W04: account facts the donor plugin reads before a search. Null entries were not observed. */
	public static final class AccountFacts
	{
		private final Set<String> prayerUnlocks;
		private final Boolean kandarinHardDiary;
		private final Boolean kourendEliteDiary;

		AccountFacts(Set<String> prayerUnlocks, Boolean kandarinHardDiary, Boolean kourendEliteDiary)
		{
			this.prayerUnlocks = prayerUnlocks == null ? null : Collections.unmodifiableSet(new java.util.TreeSet<>(prayerUnlocks));
			this.kandarinHardDiary = kandarinHardDiary;
			this.kourendEliteDiary = kourendEliteDiary;
		}

		public Set<String> prayerUnlocks()
		{
			return prayerUnlocks;
		}

		public Boolean kandarinHardDiary()
		{
			return kandarinHardDiary;
		}

		public Boolean kourendEliteDiary()
		{
			return kourendEliteDiary;
		}
	}

	/**
	 * TPT-BGS-W04: read the same account facts as the donor ({@code PrayerUnlocks.read}, the Kandarin hard and Kourend
	 * elite diary varbits). Client thread only; the caller must have verified the logged-in account.
	 */
	public static AccountFacts observeAccount(net.runelite.api.Client client)
	{
		Set<String> unlocks = PrayerUnlocks.read(client);
		return new AccountFacts(unlocks, diary(client, "KANDARIN_DIARY_HARD_COMPLETE"), diary(client, "KOUREND_DIARY_ELITE_COMPLETE"));
	}

	/** A diary-complete varbit by its RuneLite gameval name; null (unknown) if this client build lacks the name. */
	private static Boolean diary(net.runelite.api.Client client, String varbitName)
	{
		try
		{
			int varbit = net.runelite.api.gameval.VarbitID.class.getField(varbitName).getInt(null);
			return client.getVarbitValue(varbit) == 1;
		}
		catch (ReflectiveOperationException | RuntimeException e)
		{
			return null;
		}
	}

	/**
	 * Strongest offensive prayer the bundled prayer list allows for these levels and unlocks.
	 * An empty unlock set keeps gated prayers locked. A null set is treated as empty, not as "all unlocked".
	 */
	public static gg.feral.burrow.gearlab.data.OffensivePrayer bestOffensivePrayer(
			CombatClass combatClass, PlayerLevels levels, Set<String> unlocks) {
		GameData loaded = gameData();
		if (loaded == null || combatClass == null || levels == null) return null;
		return PrayerUnlocks.best(loaded.getPrayers(combatClass), levels,
			PrayerUnlocks.available(unlocks == null ? Set.of() : unlocks));
	}

	/** Whether the bundled monster snapshot has this exact variant. */
	public static boolean hasMonster(String name)
	{
		try
		{
			return name != null && WikiMonsters.get(gson()).monster(name) != null;
		}
		catch (IOException | RuntimeException e)
		{
			return false;
		}
	}

	/**
	 * TPT-STYLES-W07: whether the engine allows this combat class at all against the monster (immunities such as
	 * Kraken melee, Dusk ranged and magic). A class that passes may still find no weapon that can reach, e.g. melee
	 * at Kree'arra needs a halberd; the search itself reports that.
	 */
	public static boolean classAllowed(String name, CombatClass cls)
	{
		try
		{
			Monster m = name == null ? null : WikiMonsters.get(gson()).monster(name);
			return Optimizer.combatClassAllowed(m, cls);
		}
		catch (IOException | RuntimeException e)
		{
			return false;
		}
	}

	/** TPT-PARITY-W02: bundled Hitpoints of a monster variant, or -1 when unknown (used for time-to-kill). */
	public static int monsterHitpoints(String name)
	{
		try
		{
			if (name == null)
			{
				return -1;
			}
			Monster m = WikiMonsters.get(gson()).monster(name);
			if (m == null)
			{
				m = WikiMonsters.get(gson()).monster(name.toLowerCase(java.util.Locale.ROOT));
			}
			return m == null ? -1 : m.getHitpoints();
		}
		catch (IOException | RuntimeException e)
		{
			return -1;
		}
	}

	/**
	 * Largest listed max hit across the bundled monster variant's attack styles, or -1 when the variant or its attacks
	 * are unknown. Survival planning input only: it is a single-attack ceiling, not an expected damage rate.
	 */
	public static int monsterMaxHit(String name)
	{
		try
		{
			if (name == null)
			{
				return -1;
			}
			Monster m = WikiMonsters.get(gson()).monster(name);
			if (m == null)
			{
				m = WikiMonsters.get(gson()).monster(name.toLowerCase(java.util.Locale.ROOT));
			}
			if (m == null || m.getAttackStyles() == null || m.getAttackStyles().isEmpty())
			{
				return -1;
			}
			int max = -1;
			for (Monster.MonsterAttack attack : m.getAttackStyles().values())
			{
				if (attack != null)
				{
					max = Math.max(max, attack.getMaxHit());
				}
			}
			return max > 0 ? max : -1;
		}
		catch (IOException | RuntimeException e)
		{
			return -1;
		}
	}

	/** The catalogue entry for an item id or any id folded into it, or null. */
	public static GearItem catalogItem(int id)
	{
		GameData d = gameData();
		return d == null ? null : d.findItem(id);
	}

	/** TPT-INV2: the catalogue entry a held id is, or is a folded variant of (Karil's crossbow 100 -> Karil's crossbow). */
	public static GearItem catalogEntryFor(int heldId)
	{
		GearItem direct = catalogItem(heldId);
		if (direct != null)
		{
			return direct;
		}
		for (int entry : heldVariantEntries().getOrDefault(heldId, Collections.emptySet()))
		{
			GearItem g = catalogItem(entry);
			if (g != null)
			{
				return g;
			}
		}
		return null;
	}

	/** Combat classes the donor's weapon rules say this catalogue weapon can be used with, in Melee/Ranged/Magic order. */
	public static List<CombatClass> weaponClasses(int weaponId)
	{
		GearItem w = catalogItem(weaponId);
		if (w == null || w.getSlot() != Slot.WEAPON)
		{
			return Collections.emptyList();
		}
		List<CombatClass> out = new java.util.ArrayList<>();
		for (CombatClass c : CombatClass.values())
		{
			if (WeaponRules.supports(w, c))
			{
				out.add(c);
			}
		}
		return out;
	}

	/** Whether this catalogue weapon is a powered staff, whose charges the bank cannot show (donor weapon rules). */
	public static boolean poweredStaff(int weaponId)
	{
		GearItem w = catalogItem(weaponId);
		return w != null && WeaponRules.isPoweredStaff(w);
	}

	/** Whether this catalogue weapon fires ammunition from the ammo slot (donor weapon rules). */
	public static boolean firesAmmoSlot(int weaponId)
	{
		GearItem w = catalogItem(weaponId);
		return w != null && WeaponRules.firesAmmoSlot(w);
	}

	/** Run the Feral Gear Lab optimizer. Deterministic for identical inputs. */
	public static Outcome optimize(Request r)
	{
		return optimize(r, () -> false);
	}

	/** An aborted search has no usable outcome, even if the optimizer has scored some candidates. */
	public static Outcome optimize(Request r, BooleanSupplier cancelled)
	{
		checkCancelled(cancelled);
		Objects.requireNonNull(r.combatClass);
		GameData d = gameData();
		if (d == null)
		{
			return new Outcome(null, loadFailure, null, Map.of(), Map.of(), r.monster, Set.of());
		}
		Monster base;
		try
		{
			base = WikiMonsters.get(gson()).monster(r.monster);
		}
		catch (IOException | RuntimeException e)
		{
			return new Outcome(null, "Feral Gear Lab monster data could not be read: " + e, null, Map.of(), Map.of(), r.monster, Set.of());
		}
		if (base == null)
		{
			return new Outcome(null, "Feral Gear Lab has no bundled monster \"" + r.monster + "\"", null, Map.of(), Map.of(), r.monster, Set.of());
		}
		PlayerLevels levels = new PlayerLevels(lv(r.attack), lv(r.strength), lv(r.defence), lv(r.ranged), lv(r.magic),
			lv(r.prayer), lv(r.hitpoints), lv(r.slayer));

		// Donor order (runSearch): phase stats, full-health state, then pre-fight defence reductions (Fight settings).
		ReferenceSettings ref = r.reference;
		SpecialAttacks preFight = ref == null ? SpecialAttacks.builder().build() : ref.preFightSpecs();
		Monster scaled = base;
		scaled.setPhase(ref == null ? EncounterPhase.STANDARD : ref.encounterPhase());
		EncounterPhases.applyStats(scaled);
		Monster monster = preFight.apply(MonsterStates.atHealth(scaled, 0));

		Set<AttackStyle.Type> styles = stylesFor(r.combatClass, r.attackTypes);
		if (ref != null)
		{
			styles.retainAll(ref.styles()); // attack types turned off in Best Gear Setup are not searched there either
		}
		if (styles.isEmpty())
		{
			return new Outcome(null, "Feral Gear Lab: the selected attack type does not apply to " + r.combatClass.getDisplayName(),
				null, Map.of(), Map.of(), r.monster, Set.of());
		}
		OptimizerSettings.OptimizerSettingsBuilder builder = ref != null ? ref.settings()
			.kourendEliteDiary(r.kourendEliteDiary).karuulmDungeon(r.karuulmDungeon).styles(styles)
			.ammoCount(Math.max(ref.ammoCount(), r.ammoCount))
			.locks(mergedLocks(ref.locks(), r.locks)) : null;
		if (builder != null)
		{
			// The active world's eligibility wins over saved reference setting toggles.
			builder.membersItems(r.membersItems);
		}
		OptimizerSettings settings = builder != null ? builder.build() : OptimizerSettings.builder()
			.mode(SearchMode.OWNED_ONLY)
			.styles(styles)
			.killSpecials(r.killSpecials)
			.fillMode(r.fillMode == null ? FillMode.NONE : r.fillMode)
			.defenceFocus(DefenceFocus.TARGET)
			.fillMarginPercent(0)
			.kourendEliteDiary(r.kourendEliteDiary)
			.karuulmDungeon(r.karuulmDungeon)
			.locks(new EnumMap<>(r.locks.isEmpty() ? new EnumMap<Slot, SlotLock>(Slot.class) : r.locks))
			.ammoCount(Math.max(0, r.ammoCount))
			.membersItems(r.membersItems)
			// Donor defaults (BestGearSetupConfig: standard always, ancient and arceuus on). TPT does not observe the
			// spellbook or spell unlocks; the planner reports the chosen spell as a check.
			.spellbooks(new java.util.HashSet<>(java.util.Arrays.asList("standard", "ancient", "arceuus")))
			.build();

		boolean trade = r.fillMode == FillMode.BALANCED || r.fillMode == FillMode.DEFENSIVE;
		if (trade || r.fillMode == FillMode.DEFENCE_EMPTY_ARMOUR)
		{
			// Saved lab sorts (accuracy, max hit) must not change the BiB damage baseline.
			settings = settings.toBuilder().calcMode(CalcMode.DPS).fillMode(FillMode.DEFENCE_EMPTY_ARMOUR)
				.fillMarginPercent(0).resultsPerClass(3).build();
		}
        if(!r.phaseSpells.isEmpty()) {
            Set<String> allowed=new java.util.LinkedHashSet<>();
            for(Spell spell:d.getSpells())if(r.phaseSpells.contains(spell.getLowerName()) && settings.getSpellFilter().allows(spell))
                allowed.add(spell.getLowerName());
            if(allowed.isEmpty())return new Outcome(null,"Required phase spells are disabled by the selected settings",null,Map.of(),Map.of(),r.monster,styles);
            settings=settings.toBuilder().spellFilter(gg.feral.burrow.gearlab.calc.SpellFilter.of(settings.getSpellFilter().getBlocked(),allowed)).build();
        }
		Map<Integer, Long> holdings = new TreeMap<>(r.holdings);
		Set<Integer> owned = expand(holdings.keySet());

		Map<CombatClass, OffensivePrayer> prayers = new EnumMap<>(CombatClass.class);
		Predicate<String> available = PrayerUnlocks.available(r.prayerUnlocks);
		for (CombatClass cls : ref != null && !ref.usePrayers() ? new CombatClass[0] : CombatClass.values())
		{
			OffensivePrayer p = PrayerUnlocks.best(d.getPrayers(cls), levels, available);
			if (p != null)
			{
				prayers.put(cls, p);
			}
		}
		Predicate<Potion> boosts = BoostAccess.allowed(SearchMode.OWNED_ONLY, owned, ref != null && ref.raidPotions());
		String meleePotion = ref == null ? PotionChoice.BEST : ref.potion(CombatClass.MELEE);
		String rangedPotion = ref == null ? PotionChoice.BEST : ref.potion(CombatClass.RANGED);
		String magicPotion = ref == null ? PotionChoice.BEST : ref.potion(CombatClass.MAGIC);
		int attack = PotionChoice.boostedLevel(d, "attack", levels.getAttack(), meleePotion, boosts, monster);
		int strength = PotionChoice.boostedLevel(d, "strength", levels.getStrength(), meleePotion, boosts, monster);
		if (r.moonlightHerblore != null && PotionChoice.BEST.equalsIgnoreCase(meleePotion))
		{
			attack = moonlightLevel(levels.getAttack(), r.moonlightHerblore >= 45);
			strength = moonlightLevel(levels.getStrength(), r.moonlightHerblore >= 55);
		}
		int ranged = PotionChoice.boostedLevel(d, "ranged", levels.getRanged(), rangedPotion, boosts, monster);
		int magic = PotionChoice.boostedLevel(d, "magic", levels.getMagic(), magicPotion, boosts, monster);
		Map<String, Integer> boosted = new TreeMap<>();
		boosted.put("attack", attack);
		boosted.put("strength", strength);
		boosted.put("ranged", ranged);
		boosted.put("magic", magic);

		CombatModifiers.CombatModifiersBuilder mods = CombatModifiers.builder()
			.markOfDarkness(r.markOfDarkness)
			.kandarinDiary(r.kandarinDiary);
		if (r.mining != null)
		{
			mods.miningLevel(r.mining);
		}
		boolean onTask = ref != null && ref.taskOverride() != null ? ref.taskOverride() : r.onSlayerTask;
		CombatContext ctx = new CombatContext(monster, levels, onTask, attack, strength, ranged, magic, prayers,
			ref == null ? r.thrall : ref.thrall())
			.withFightOptions(ref == null ? 1 : ref.targets(), 0)
			.withModifiers(ref == null ? mods.build() : ref.modifiers(r.kandarinDiary, r.mining == null ? 99 : r.mining))
			.withHealthStates(hp -> preFight.apply(MonsterStates.atHealth(scaled, hp)));

		// Rank actual worn output, excluding special switches the inventory does not carry.
		java.util.function.ToLongFunction<GearItem> priceFn = item -> 0L;
		SetupResult best = null;
		Map<Optimizer, List<SetupResult>> tabs = new java.util.LinkedHashMap<>();
		for (AttackStyle.Type type : AttackStyle.Type.values())
		{
			if (!styles.contains(type))
			{
				continue;
			}
			checkCancelled(cancelled);
			Optimizer optimizer = new Optimizer(d, ctx, settings.toBuilder().styles(EnumSet.of(type)).build(), owned::contains,
				id -> holdings.getOrDefault(id, 0L), priceFn);
			List<SetupResult> results = optimizer.optimize(r.combatClass, cancelled);
			checkCancelled(cancelled);
			tabs.put(optimizer, results);
			SetupResult tab = results.isEmpty() ? null : results.get(0);
			if (tab != null && (best == null || tab.wornDps().getDps() > best.wornDps().getDps() + 1e-9))
			{
				best = tab;
			}
		}
		if (best == null && r.combatClass == CombatClass.RANGED && (r.attackTypes == null || r.attackTypes.isEmpty()))
		{
			// Best Gear Setup's separate Atlatl tab: used only when the Ranged tab has no owned setup at all
			// (e.g. an atlatl-only ranged bank), never to override a Ranged-tab result.
			styles = EnumSet.of(AttackStyle.Type.ATLATL);
			Optimizer atlatl = new Optimizer(d, ctx, settings.toBuilder().styles(styles).build(), owned::contains,
				id -> holdings.getOrDefault(id, 0L), priceFn);
			List<SetupResult> alt = atlatl.optimize(r.combatClass, cancelled);
			checkCancelled(cancelled);
			tabs.put(atlatl, alt);
			best = alt.isEmpty() ? null : alt.get(0);
		}
		String objective = "";
		if (trade && best != null)
		{
			SetupResult baseline = best;
			EncounterObjective policy = EncounterObjective.forTarget(base, r.combatClass, r.fillMode, best.getLoadout(), r.prayer);
			double minimum = policy.minimum(best.wornDps().getDps());
			for (var tab : tabs.entrySet())
			{
				for (SetupResult seed : tab.getValue())
				{
					if (seed.wornDps().getDps() < minimum) continue;
					SetupResult candidate = tab.getKey().refine(seed, policy, minimum, cancelled);
					if (policy.score(candidate) > policy.score(best) + 1e-9) best = candidate;
				}
			}
			objective = policy.explain(baseline, best);
		}
		Outcome outcome = new Outcome(best, best == null ? "Feral Gear Lab found no usable " + searched(r.combatClass, styles)
			+ " setup among the trusted owned items" : null, levels, prayers, boosted, r.monster, styles);
		outcome.objective = objective;
		outcome.combatContext = ctx;
		outcome.excludedItems = settings.getExcluded();
		outcome.assumptions = assumptions(r);
		outcome.replay = replayJson(r, owned);
		return outcome;
	}

	private static int moonlightLevel(int base, boolean strong)
	{
		return base + (strong ? 5 + base * 15 / 100 : 3 + base / 10);
	}

	private static void checkCancelled(BooleanSupplier cancelled)
	{
		if (cancelled.getAsBoolean()) throw new CancellationException();
	}

	/** Best Gear Setup's own Gear-panel locks, with Outfitter's mandatory encounter locks taking their slots. */
	static Map<Slot, SlotLock> mergedLocks(Map<Slot, SlotLock> reference, Map<Slot, SlotLock> mandatory)
	{
		Map<Slot, SlotLock> out = new EnumMap<>(Slot.class);
		if (reference != null)
		{
			out.putAll(reference);
		}
		if (mandatory != null)
		{
			out.putAll(mandatory);
		}
		return out;
	}

	/** TPT-BGS-W06: the request as JSON, replayable against the reference engine. */
	static String replayJson(Request r, Set<Integer> owned)
	{
		Map<String, Object> m = new java.util.LinkedHashMap<>();
		m.put("monster", r.monster);
		m.put("objective", r.fillMode);
		m.put("moonlightHerblore", r.moonlightHerblore);
		m.put("combatClass", r.combatClass == null ? null : r.combatClass.name());
		m.put("attackTypes", r.attackTypes == null ? null : r.attackTypes.stream().map(Enum::name).sorted().collect(java.util.stream.Collectors.toList()));
		// attack, strength, defence, ranged, magic, prayer, hitpoints, slayer as requested (null = unknown, 99 used)
		m.put("levels", java.util.Arrays.asList(r.attack, r.strength, r.defence, r.ranged, r.magic, r.prayer, r.hitpoints, r.slayer));
		m.put("mining", r.mining);
		m.put("onSlayerTask", r.onSlayerTask);
		m.put("karuulmDungeon", r.karuulmDungeon);
		m.put("kourendEliteDiary", r.kourendEliteDiary);
		m.put("kandarinDiary", r.kandarinDiary);
		m.put("thrall", r.thrall);
		m.put("markOfDarkness", r.markOfDarkness);
		m.put("killSpecials", r.killSpecials);
		m.put("prayerUnlocks", r.prayerUnlocks == null ? null : new java.util.TreeSet<>(r.prayerUnlocks));
		m.put("ammoCount", r.ammoCount);
        if(!r.phaseSpells.isEmpty())m.put("phaseSpells",new java.util.TreeSet<>(r.phaseSpells));
		Map<String, String> locks = new TreeMap<>();
		r.locks.forEach((slot, lock) -> locks.put(slot.name(), String.valueOf(lock)));
		m.put("locks", locks);
		m.put("holdings", new TreeMap<>(r.holdings));
		m.put("bestGearSetupSettings", r.reference == null ? null : r.reference.raw());
		return gson().newBuilder().disableHtmlEscaping().serializeNulls().create().toJson(m);
	}

	/** One stable line: which donor settings this search used (owned only, fill, thrall, specials, unlocks, diaries). */
	public static String assumptions(Request r)
	{
		String fill = r.fillMode == FillMode.DEFENCE_EMPTY_ARMOUR ? "empty armour (0% DPS loss)" :
			r.fillMode == FillMode.BALANCED ? "Balanced (encounter defence and prayer economy, bounded DPS loss)" :
			r.fillMode == FillMode.DEFENSIVE ? "Defensive (encounter protection, 80% damage floor)" :
			r.reference != null ? r.reference.raw("fillMode", "NONE") : (r.fillMode == null ? FillMode.NONE : r.fillMode).name();
		return "owned only; fill " + fill
			+ "; thrall " + ((r.reference == null ? r.thrall : r.reference.thrall()) ? "on" : "off")
			+ "; mark of darkness " + ((r.reference == null ? r.markOfDarkness : r.reference.markOfDarkness()) ? "on" : "off")
			+ "; specials during kill " + ((r.reference == null ? r.killSpecials : r.reference.killSpecials()) ? "on" : "off")
			+ "; prayer unlocks " + (r.prayerUnlocks == null ? "not observed (all assumed)" : new java.util.TreeSet<>(r.prayerUnlocks))
			+ "; Kandarin hard " + (r.kandarinDiary ? "yes" : "no/unknown")
			+ "; Kourend elite " + (r.kourendEliteDiary ? "yes" : "no/unknown")
			+ (r.reference == null ? "; Best Gear Setup settings: not found (its defaults, Outfitter toggles)"
				: "; Best Gear Setup settings: yours" + (r.reference.nonDefault().isEmpty() ? " (all default)"
					: " (changed: " + r.reference.nonDefault() + ")"));
	}

	/** "Melee", or the single melee attack type searched ("Slash"). */
	private static String searched(CombatClass cls, Set<AttackStyle.Type> styles)
	{
		if (cls == CombatClass.MELEE && styles.size() == 1)
		{
			String t = styles.iterator().next().name();
			return t.charAt(0) + t.substring(1).toLowerCase(java.util.Locale.ROOT);
		}
		return cls.getDisplayName();
	}

	/** TPT-PARITY-W02: the class's attack types, narrowed to the requested ones when given. */
	public static Set<AttackStyle.Type> stylesFor(CombatClass cls, Set<AttackStyle.Type> requested)
	{
		Set<AttackStyle.Type> all = stylesFor(cls);
		if (requested == null || requested.isEmpty())
		{
			return all;
		}
		Set<AttackStyle.Type> out = EnumSet.noneOf(AttackStyle.Type.class);
		for (AttackStyle.Type t : requested)
		{
			if (all.contains(t))
			{
				out.add(t);
			}
		}
		return out;
	}

	/** The optimizer's per-class attack types, as the donor plugin's attack-type tabs map to classes. */
	static Set<AttackStyle.Type> stylesFor(CombatClass cls)
	{
		switch (cls)
		{
			case MELEE:
				return EnumSet.of(AttackStyle.Type.STAB, AttackStyle.Type.SLASH, AttackStyle.Type.CRUSH);
			case RANGED:
				// TPT-BGS-W04: Best Gear Setup searches each attack type as its own tab; its Ranged tab is RANGED
				// only (the atlatl has a separate tab that Outfitter does not offer).
				return EnumSet.of(AttackStyle.Type.RANGED);
			default:
				return EnumSet.of(AttackStyle.Type.MAGIC);
		}
	}

	private static int lv(Integer level)
	{
		return level == null ? 99 : level;
	}

	/**
	 * Verbatim donor rule ({@code OwnedItems.expand}, which needs RuneLite client types and is not bundled):
	 * exact holdings plus reviewed charge states; resale components are not separately held items.
	 */
	static Set<Integer> expand(Set<Integer> actual)
	{
		Set<Integer> all = new HashSet<>(actual);
		for (int id : actual)
		{
			for (int variant : ItemVariationMapping.getVariations(ItemVariationMapping.map(id)))
			{
				if (OwnershipRules.equivalent(id, variant) && ItemCosts.equivalent(id, variant))
				{
					all.add(variant);
				}
			}
		}
		// TPT-BGS-W10: a held variant that the catalogue folds into an entry (Ahrim's hood 100, elite void top (l),
		// slayer helmet (i) from another imbue source) has that entry's stats, so the entry is owned. Best Gear Setup
		// 1.1.1 reached the same items only through bank placeholders of the base item; owning the variant is the
		// real evidence. Unusable states (uncharged, broken) are removed by the trust filter before this point.
		for (int id : actual)
		{
			for (int entry : heldVariantEntries().getOrDefault(id, Collections.emptySet()))
			{
				all.add(entry);
			}
		}
		return Collections.unmodifiableSet(all);
	}

	private static volatile Map<Integer, Set<Integer>> heldVariantEntries;

	/** variant id -> catalogue entry ids listing it as a variant (equipment and weapons). */
	static Map<Integer, Set<Integer>> heldVariantEntries()
	{
		Map<Integer, Set<Integer>> map = heldVariantEntries;
		if (map != null)
		{
			return map;
		}
		Map<Integer, Set<Integer>> built = new HashMap<>();
		try
		{
			GameData d = gameData();
			if (d == null)
			{
				return Collections.emptyMap();
			}
			for (Slot slot : Slot.values())
			{
				for (GearItem item : d.getItems(slot))
				{
					for (int v : item.getVariants())
					{
						if (v != item.getId())
						{
							built.computeIfAbsent(v, k -> new HashSet<>()).add(item.getId());
						}
					}
				}
			}
		}
		catch (RuntimeException e)
		{
			return Collections.emptyMap();
		}
		heldVariantEntries = built;
		return built;
	}
}
