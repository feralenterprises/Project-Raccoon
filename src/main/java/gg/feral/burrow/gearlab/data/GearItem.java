package gg.feral.burrow.gearlab.data;

import gg.feral.burrow.gearlab.ItemCosts;
import gg.feral.burrow.gearlab.OwnershipRules;
import com.google.gson.annotations.SerializedName;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.runelite.api.gameval.ItemID;

/**
 * A piece of equipment or a weapon from the bundled data. Weapons carry the extra
 * weapon-only fields (speed, styles, ammunition); armour leaves them at their defaults.
 */
public class GearItem
{
	private int id;
	private String name;
	/** Original snapshot identity for stat-identical cosmetics whose display name has a prefix. */
	private String combatName;
	/** Snapshot id of the item a stat-identical cosmetic copies, so it casts the same spells; null for snapshot items. */
	private Integer combatId;
	/** Fixed acquisition price used by offline tests; the plugin prices items from RuneLite at search time. */
	private long price;
	private boolean tradeable;
	private boolean members;

	/** Item ids folded into this entry (ornament kits, charges, recolours). */
	private List<Integer> variants;

	/** Filled in by {@link GameData} from the slot the item was listed under. */
	private transient Slot slot;
	/** Derived from the names and id; cleared by their setters. Transient keeps them out of Gson and equals. */
	private transient String lowerCombatName;
	private transient Boolean dmmEquipment;

	@SerializedName("stab_bonus")
	private int stabBonus;
	@SerializedName("slash_bonus")
	private int slashBonus;
	@SerializedName("crush_bonus")
	private int crushBonus;
	@SerializedName("ranged_bonus")
	private int rangedBonus;
	@SerializedName("magic_bonus")
	private int magicBonus;
	@SerializedName("melee_str")
	private int meleeStr;
	@SerializedName("ranged_str")
	private int rangedStr;
	/** Magic damage bonus in percent. */
	@SerializedName("magic_str")
	private double magicStr;
	@SerializedName("prayer_bonus")
	private int prayerBonus;

	@SerializedName("stab_def")
	private int stabDef;
	@SerializedName("slash_def")
	private int slashDef;
	@SerializedName("crush_def")
	private int crushDef;
	@SerializedName("ranged_def")
	private int rangedDef;
	@SerializedName("magic_def")
	private int magicDef;

	@SerializedName("attack_req")
	private int attackReq = 1;
	@SerializedName("strength_req")
	private int strengthReq = 1;
	@SerializedName("defence_req")
	private int defenceReq = 1;
	@SerializedName("ranged_req")
	private int rangedReq = 1;
	@SerializedName("magic_req")
	private int magicReq = 1;
	@SerializedName("prayer_req")
	private int prayerReq = 1;
	@SerializedName("hitpoints_req")
	private int hitpointsReq = 1;
	@SerializedName("slayer_req")
	private int slayerReq = 1;
	/** Combined combat level gate (e.g. black masks), separate from individual skill levels. */
	private int combatReq;

	// Weapon-only fields
	@SerializedName("two_handed")
	private boolean twoHanded;
	private String subcategory;
	@SerializedName("attack_speed")
	private int attackSpeed;
	private List<String> styles;
	private List<Integer> ammunition;

	public List<String> getStyles()
	{
		return styles == null ? Collections.emptyList() : styles;
	}

	public List<Integer> getVariants()
	{
		return variants == null ? Collections.emptyList() : variants;
	}

	/** Catalogue folding alone is not evidence that a cosmetic or earned upgrade is owned. */
	public List<Integer> getOwnershipVariants()
	{
		return getVariants().stream().filter(variant -> variant == id || OwnershipRules.equivalent(id, variant)
			&& ItemCosts.equivalent(id, variant))
			.collect(Collectors.toList());
	}

	public List<Integer> getAmmunition()
	{
		return ammunition == null ? Collections.emptyList() : ammunition;
	}

	public String getSubcategory()
	{
		return subcategory == null ? "" : subcategory;
	}

	public String getName()
	{
		return name == null ? "" : name;
	}

	public void setName(String name)
	{
		this.name = name;
		lowerCombatName = null;
		dmmEquipment = null;
	}

	public void setCombatName(String combatName)
	{
		this.combatName = combatName;
		lowerCombatName = null;
	}

	public void setId(int id)
	{
		this.id = id;
		dmmEquipment = null;
	}

	/** {@link #getCombatName()} in lower case; the search matches it for every candidate it scores. */
	public String getLowerCombatName()
	{
		String lower = lowerCombatName;
		if (lower == null)
		{
			lower = getCombatName().toLowerCase(Locale.ROOT);
			lowerCombatName = lower;
		}
		return lower;
	}

	/** Spell lists name snapshot ids, so a folded cosmetic shown separately checks them as its original. */
	public int getCombatId()
	{
		return combatId == null ? id : combatId;
	}

	/** Combat effects keep the original snapshot identity when a folded cosmetic is shown separately. */
	public String getCombatName()
	{
		return combatName == null ? getName() : combatName;
	}

	/** Deadman variants, including corrupted weapons whose API names omit the DMM suffix. */
	public boolean isDmmEquipment()
	{
		Boolean dmm = dmmEquipment;
		if (dmm == null)
		{
			dmm = dmmEquipmentUncached();
			dmmEquipment = dmm;
		}
		return dmm;
	}

	private boolean dmmEquipmentUncached()
	{
		switch (id)
		{
			// Armageddon reward cosmetics: named "(Deadman)" but usable on main-game worlds.
			case ItemID.DEADMAN_AGS:
			case ItemID.DEADMAN_VOIDWAKER:
			case ItemID.DEADMAN_NIGHTMARE_STAFF_VOLATILE:
			case ItemID.DEADMAN_DARKBOW:
			case ItemID.DEADMAN_MA2_ZAMORAK_CAPE:
			case ItemID.DEADMAN_MA2_GUTHIX_CAPE:
			case ItemID.DEADMAN_MA2_SARADOMIN_CAPE:
				return false;
			default:
				break;
		}
		String lower = getName().toLowerCase(Locale.ROOT);
		if (lower.contains("(dmm)") || lower.contains("(deadman)"))
		{
			return true;
		}
		switch (id)
		{
			case ItemID.DEADMAN_BLIGHTED_VOIDWAKER:
			case ItemID.DEADMAN_BLIGHTED_DRAGON_CLAWS:
			case ItemID.DEADMAN_BLIGHTED_AGS:
			case ItemID.DEADMAN_BLIGHTED_TWISTED_BOW:
			case ItemID.DEADMAN_BLIGHTED_SCYTHE_OF_VITUR:
			case ItemID.DEADMAN_BLIGHTED_SCYTHE_OF_VITUR_UNCHARGED:
			case ItemID.DEADMAN_BLIGHTED_TUMEKENS_SHADOW:
			case ItemID.DEADMAN_BLIGHTED_DARK_BOW:
			case ItemID.DEADMAN_BLIGHTED_VOLATILE_STAFF:
				return true;
			default:
				return false;
		}
	}

	/** Bounty Hunter variants, including the untagged blighted Vesta's longsword. */
	public boolean isBountyHunterEquipment()
	{
		String lower = getName().toLowerCase(Locale.ROOT);
		return lower.contains("(bh)") || lower.contains("(bounty hunter)")
			|| lower.equals("vesta's blighted longsword")
			|| id == ItemID.BH_VESTAS_LONGSWORD || id == ItemID.BH_VESTAS_LONGSWORD_INACTIVE;
	}

	/** Historical Leagues rewards; a separate DMM variant keeps its existing access category. */
	public boolean isLeagueEquipment()
	{
		if (isDmmEquipment())
		{
			return false;
		}
		String lower = getName().toLowerCase(Locale.ROOT);
		for (String name : new String[]{"the dogsword", "drygore blowpipe", "amulet of the monarchs", "emperor ring",
			"devil's element", "nature's reprisal", "gloves of the damned", "crystal blessing", "sunlight spear",
			"sunlit bracers", "thunder khopesh", "thousand-dragon ward"})
		{
			if (lower.equals(name) || lower.startsWith(name + " ("))
			{
				return true;
			}
		}
		return false;
	}

	/** Explicitly labelled beta equipment. */
	public boolean isBetaEquipment()
	{
		String lower = getName().toLowerCase(Locale.ROOT);
		return lower.contains("(beta)") || lower.startsWith("beta ");
	}

	@Override
	public String toString()
	{
		return name;
	}

	// ---- generated by tools/delombok.py (TPT-C05) ----
	public int getId()
	{
		return this.id;
	}

	public void setCombatId(final Integer combatId)
	{
		this.combatId = combatId;
	}

	public long getPrice()
	{
		return this.price;
	}

	public void setPrice(final long price)
	{
		this.price = price;
	}

	public boolean isTradeable()
	{
		return this.tradeable;
	}

	public void setTradeable(final boolean tradeable)
	{
		this.tradeable = tradeable;
	}

	public boolean isMembers()
	{
		return this.members;
	}

	public void setMembers(final boolean members)
	{
		this.members = members;
	}

	public void setVariants(final List<Integer> variants)
	{
		this.variants = variants;
	}

	public Slot getSlot()
	{
		return this.slot;
	}

	public void setSlot(final Slot slot)
	{
		this.slot = slot;
	}

	public void setLowerCombatName(final String lowerCombatName)
	{
		this.lowerCombatName = lowerCombatName;
	}

	public Boolean getDmmEquipment()
	{
		return this.dmmEquipment;
	}

	public void setDmmEquipment(final Boolean dmmEquipment)
	{
		this.dmmEquipment = dmmEquipment;
	}

	public int getStabBonus()
	{
		return this.stabBonus;
	}

	public void setStabBonus(final int stabBonus)
	{
		this.stabBonus = stabBonus;
	}

	public int getSlashBonus()
	{
		return this.slashBonus;
	}

	public void setSlashBonus(final int slashBonus)
	{
		this.slashBonus = slashBonus;
	}

	public int getCrushBonus()
	{
		return this.crushBonus;
	}

	public void setCrushBonus(final int crushBonus)
	{
		this.crushBonus = crushBonus;
	}

	public int getRangedBonus()
	{
		return this.rangedBonus;
	}

	public void setRangedBonus(final int rangedBonus)
	{
		this.rangedBonus = rangedBonus;
	}

	public int getMagicBonus()
	{
		return this.magicBonus;
	}

	public void setMagicBonus(final int magicBonus)
	{
		this.magicBonus = magicBonus;
	}

	public int getMeleeStr()
	{
		return this.meleeStr;
	}

	public void setMeleeStr(final int meleeStr)
	{
		this.meleeStr = meleeStr;
	}

	public int getRangedStr()
	{
		return this.rangedStr;
	}

	public void setRangedStr(final int rangedStr)
	{
		this.rangedStr = rangedStr;
	}

	public double getMagicStr()
	{
		return this.magicStr;
	}

	public void setMagicStr(final double magicStr)
	{
		this.magicStr = magicStr;
	}

	public int getPrayerBonus()
	{
		return this.prayerBonus;
	}

	public void setPrayerBonus(final int prayerBonus)
	{
		this.prayerBonus = prayerBonus;
	}

	public int getStabDef()
	{
		return this.stabDef;
	}

	public void setStabDef(final int stabDef)
	{
		this.stabDef = stabDef;
	}

	public int getSlashDef()
	{
		return this.slashDef;
	}

	public void setSlashDef(final int slashDef)
	{
		this.slashDef = slashDef;
	}

	public int getCrushDef()
	{
		return this.crushDef;
	}

	public void setCrushDef(final int crushDef)
	{
		this.crushDef = crushDef;
	}

	public int getRangedDef()
	{
		return this.rangedDef;
	}

	public void setRangedDef(final int rangedDef)
	{
		this.rangedDef = rangedDef;
	}

	public int getMagicDef()
	{
		return this.magicDef;
	}

	public void setMagicDef(final int magicDef)
	{
		this.magicDef = magicDef;
	}

	public int getAttackReq()
	{
		return this.attackReq;
	}

	public void setAttackReq(final int attackReq)
	{
		this.attackReq = attackReq;
	}

	public int getStrengthReq()
	{
		return this.strengthReq;
	}

	public void setStrengthReq(final int strengthReq)
	{
		this.strengthReq = strengthReq;
	}

	public int getDefenceReq()
	{
		return this.defenceReq;
	}

	public void setDefenceReq(final int defenceReq)
	{
		this.defenceReq = defenceReq;
	}

	public int getRangedReq()
	{
		return this.rangedReq;
	}

	public void setRangedReq(final int rangedReq)
	{
		this.rangedReq = rangedReq;
	}

	public int getMagicReq()
	{
		return this.magicReq;
	}

	public void setMagicReq(final int magicReq)
	{
		this.magicReq = magicReq;
	}

	public int getPrayerReq()
	{
		return this.prayerReq;
	}

	public void setPrayerReq(final int prayerReq)
	{
		this.prayerReq = prayerReq;
	}

	public int getHitpointsReq()
	{
		return this.hitpointsReq;
	}

	public void setHitpointsReq(final int hitpointsReq)
	{
		this.hitpointsReq = hitpointsReq;
	}

	public int getSlayerReq()
	{
		return this.slayerReq;
	}

	public void setSlayerReq(final int slayerReq)
	{
		this.slayerReq = slayerReq;
	}

	public int getCombatReq()
	{
		return this.combatReq;
	}

	public void setCombatReq(final int combatReq)
	{
		this.combatReq = combatReq;
	}

	public boolean isTwoHanded()
	{
		return this.twoHanded;
	}

	public void setTwoHanded(final boolean twoHanded)
	{
		this.twoHanded = twoHanded;
	}

	public void setSubcategory(final String subcategory)
	{
		this.subcategory = subcategory;
	}

	public int getAttackSpeed()
	{
		return this.attackSpeed;
	}

	public void setAttackSpeed(final int attackSpeed)
	{
		this.attackSpeed = attackSpeed;
	}

	public void setStyles(final List<String> styles)
	{
		this.styles = styles;
	}

	public void setAmmunition(final List<Integer> ammunition)
	{
		this.ammunition = ammunition;
	}

	public GearItem()
	{
	}

	@java.lang.Override
	public boolean equals(final java.lang.Object o)
	{
		if (o == this) return true;
		if (!(o instanceof GearItem)) return false;
		final GearItem other = (GearItem) o;
		if (!other.canEqual((java.lang.Object) this)) return false;
		if (this.id != other.id) return false;
		final java.lang.Object this$name = this.name;
		final java.lang.Object other$name = other.name;
		if (this$name == null ? other$name != null : !this$name.equals(other$name)) return false;
		final java.lang.Object this$combatName = this.combatName;
		final java.lang.Object other$combatName = other.combatName;
		if (this$combatName == null ? other$combatName != null : !this$combatName.equals(other$combatName)) return false;
		final java.lang.Object this$combatId = this.combatId;
		final java.lang.Object other$combatId = other.combatId;
		if (this$combatId == null ? other$combatId != null : !this$combatId.equals(other$combatId)) return false;
		if (this.price != other.price) return false;
		if (this.tradeable != other.tradeable) return false;
		if (this.members != other.members) return false;
		final java.lang.Object this$variants = this.variants;
		final java.lang.Object other$variants = other.variants;
		if (this$variants == null ? other$variants != null : !this$variants.equals(other$variants)) return false;
		if (this.stabBonus != other.stabBonus) return false;
		if (this.slashBonus != other.slashBonus) return false;
		if (this.crushBonus != other.crushBonus) return false;
		if (this.rangedBonus != other.rangedBonus) return false;
		if (this.magicBonus != other.magicBonus) return false;
		if (this.meleeStr != other.meleeStr) return false;
		if (this.rangedStr != other.rangedStr) return false;
		if (java.lang.Double.compare(this.magicStr, other.magicStr) != 0) return false;
		if (this.prayerBonus != other.prayerBonus) return false;
		if (this.stabDef != other.stabDef) return false;
		if (this.slashDef != other.slashDef) return false;
		if (this.crushDef != other.crushDef) return false;
		if (this.rangedDef != other.rangedDef) return false;
		if (this.magicDef != other.magicDef) return false;
		if (this.attackReq != other.attackReq) return false;
		if (this.strengthReq != other.strengthReq) return false;
		if (this.defenceReq != other.defenceReq) return false;
		if (this.rangedReq != other.rangedReq) return false;
		if (this.magicReq != other.magicReq) return false;
		if (this.prayerReq != other.prayerReq) return false;
		if (this.hitpointsReq != other.hitpointsReq) return false;
		if (this.slayerReq != other.slayerReq) return false;
		if (this.combatReq != other.combatReq) return false;
		if (this.twoHanded != other.twoHanded) return false;
		final java.lang.Object this$subcategory = this.subcategory;
		final java.lang.Object other$subcategory = other.subcategory;
		if (this$subcategory == null ? other$subcategory != null : !this$subcategory.equals(other$subcategory)) return false;
		if (this.attackSpeed != other.attackSpeed) return false;
		final java.lang.Object this$styles = this.styles;
		final java.lang.Object other$styles = other.styles;
		if (this$styles == null ? other$styles != null : !this$styles.equals(other$styles)) return false;
		final java.lang.Object this$ammunition = this.ammunition;
		final java.lang.Object other$ammunition = other.ammunition;
		if (this$ammunition == null ? other$ammunition != null : !this$ammunition.equals(other$ammunition)) return false;
		return true;
	}

	protected boolean canEqual(final java.lang.Object other)
	{
		return other instanceof GearItem;
	}

	@java.lang.Override
	public int hashCode()
	{
		final int PRIME = 59;
		int result = 1;
		result = result * PRIME + this.id;
		final java.lang.Object $name = this.name;
		result = result * PRIME + ($name == null ? 43 : $name.hashCode());
		final java.lang.Object $combatName = this.combatName;
		result = result * PRIME + ($combatName == null ? 43 : $combatName.hashCode());
		final java.lang.Object $combatId = this.combatId;
		result = result * PRIME + ($combatId == null ? 43 : $combatId.hashCode());
		final long $price = this.price;
		result = result * PRIME + (int) ($price >>> 32 ^ $price);
		result = result * PRIME + (this.tradeable ? 79 : 97);
		result = result * PRIME + (this.members ? 79 : 97);
		final java.lang.Object $variants = this.variants;
		result = result * PRIME + ($variants == null ? 43 : $variants.hashCode());
		result = result * PRIME + this.stabBonus;
		result = result * PRIME + this.slashBonus;
		result = result * PRIME + this.crushBonus;
		result = result * PRIME + this.rangedBonus;
		result = result * PRIME + this.magicBonus;
		result = result * PRIME + this.meleeStr;
		result = result * PRIME + this.rangedStr;
		final long $magicStr = java.lang.Double.doubleToLongBits(this.magicStr);
		result = result * PRIME + (int) ($magicStr >>> 32 ^ $magicStr);
		result = result * PRIME + this.prayerBonus;
		result = result * PRIME + this.stabDef;
		result = result * PRIME + this.slashDef;
		result = result * PRIME + this.crushDef;
		result = result * PRIME + this.rangedDef;
		result = result * PRIME + this.magicDef;
		result = result * PRIME + this.attackReq;
		result = result * PRIME + this.strengthReq;
		result = result * PRIME + this.defenceReq;
		result = result * PRIME + this.rangedReq;
		result = result * PRIME + this.magicReq;
		result = result * PRIME + this.prayerReq;
		result = result * PRIME + this.hitpointsReq;
		result = result * PRIME + this.slayerReq;
		result = result * PRIME + this.combatReq;
		result = result * PRIME + (this.twoHanded ? 79 : 97);
		final java.lang.Object $subcategory = this.subcategory;
		result = result * PRIME + ($subcategory == null ? 43 : $subcategory.hashCode());
		result = result * PRIME + this.attackSpeed;
		final java.lang.Object $styles = this.styles;
		result = result * PRIME + ($styles == null ? 43 : $styles.hashCode());
		final java.lang.Object $ammunition = this.ammunition;
		result = result * PRIME + ($ammunition == null ? 43 : $ammunition.hashCode());
		return result;
	}
}
