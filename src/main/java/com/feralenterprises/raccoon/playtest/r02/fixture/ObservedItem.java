package com.feralenterprises.raccoon.playtest.r02.fixture;

/**
 * What the game client itself says about one exact item ID (PLAY): its cache name, a coarse category from its own
 * inventory actions (Gear: wear/wield/equip; Supplies: eat/drink; otherwise null, never guessed) and RuneLite's
 * Grand Exchange guide price per item (null when RuneLite has none, e.g. untradeable) and whether the cache marks it
 * tradeable (null when not read). Never from the demo package.
 */
public final class ObservedItem {
	public static final String PRICE_SOURCE = "RuneLite Grand Exchange guide price";

	private final String name, group;
	private final Long unitPrice;
	private final Boolean tradeable;

	public ObservedItem(String name, String group, Long unitPrice) { this(name, group, unitPrice, null); }

	/** WILD-001: {@code tradeable} from the item's cache definition, or null when not read (never guessed). */
	public ObservedItem(String name, String group, Long unitPrice, Boolean tradeable) {
		if (group != null && !group.equals("Gear") && !group.equals("Supplies")) throw new IllegalArgumentException("group " + group);
		if (unitPrice != null && unitPrice <= 0) throw new IllegalArgumentException("a price is positive or unknown");
		this.name = name == null || name.trim().isEmpty() || name.equalsIgnoreCase("null") ? null : name;
		this.group = group;
		this.unitPrice = unitPrice;
		this.tradeable = tradeable;
	}

	/** The client's name for the item, or null when it gave none. */
	public String name() { return name; }
	/** "Gear", "Supplies" or null (not inferable). */
	public String group() { return group; }
	/** Per-item price, or null (unpriced). */
	public Long unitPrice() { return unitPrice; }
	/** The cache's tradeable flag, or null (not read). */
	public Boolean tradeable() { return tradeable; }

	/** Category from the item's own inventory actions (cache data), or null. */
	public static String groupOf(String[] inventoryActions) {
		if (inventoryActions == null) return null;
		boolean gear = false, supply = false;
		for (String a : inventoryActions) {
			if (a == null) continue;
			String x = a.trim().toLowerCase(java.util.Locale.ROOT);
			if (x.equals("wear") || x.equals("wield") || x.equals("equip")) gear = true;
			if (x.equals("eat") || x.equals("drink")) supply = true;
		}
		return gear ? "Gear" : supply ? "Supplies" : null;
	}

	@Override public boolean equals(Object o) {
		if (!(o instanceof ObservedItem)) return false;
		ObservedItem x = (ObservedItem) o;
		return java.util.Objects.equals(name, x.name) && java.util.Objects.equals(group, x.group) && java.util.Objects.equals(unitPrice, x.unitPrice) && java.util.Objects.equals(tradeable, x.tradeable);
	}
	@Override public int hashCode() { return java.util.Objects.hash(name, group, unitPrice, tradeable); }
}
