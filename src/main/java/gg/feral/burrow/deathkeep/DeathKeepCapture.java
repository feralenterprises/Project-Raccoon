package gg.feral.burrow.deathkeep;

import java.util.List;
import java.util.Map;

/**
 * TPT-WILD-NATIVE-S1: one read-only observation of the native Items Kept on Death window.
 *
 * <p>Everything here is what the game client showed or held at one moment. Nothing is estimated. A field the
 * client did not expose is {@code null} (UNKNOWN), never zero or empty. Raw marker IDs and quantities are kept
 * next to every decoded category so a later decoder fix can re-read old captures.
 *
 * <p>This is evidence for TPT-WILD-NATIVE-002 S2 (parity fixtures). It is not a risk estimate and it must never
 * be shown to the player as a recommendation.
 */
public final class DeathKeepCapture {
	private final int schemaVersion;
	private final State state;
	private final List<String> reasons;
	private final long generation;
	private final Context context;
	private final Toggles toggles;
	private final boolean itemsContainerPresent;
	private final boolean markerContainerPresent;
	private final List<Entry> entries;
	private final List<Drawn> drawn;
	private final Map<String, String> sectionHeaders;
	private final FeeHeader feeHeader;
	private final Long feeFromMarkers;
	private final String valueTextRaw;
	private final Long guideRisk;
	private final List<Slot> inventory;
	private final List<Slot> equipment;
	private final int bondsInInventory;
	public int schemaVersion() { return schemaVersion; }
	public State state() { return state; }
	public List<String> reasons() { return reasons; }
	public long generation() { return generation; }
	public Context context() { return context; }
	public Toggles toggles() { return toggles; }
	public boolean itemsContainerPresent() { return itemsContainerPresent; }
	public boolean markerContainerPresent() { return markerContainerPresent; }
	public List<Entry> entries() { return entries; }
	public List<Drawn> drawn() { return drawn; }
	public Map<String, String> sectionHeaders() { return sectionHeaders; }
	public FeeHeader feeHeader() { return feeHeader; }
	public Long feeFromMarkers() { return feeFromMarkers; }
	public String valueTextRaw() { return valueTextRaw; }
	public Long guideRisk() { return guideRisk; }
	public List<Slot> inventory() { return inventory; }
	public List<Slot> equipment() { return equipment; }
	public int bondsInInventory() { return bondsInInventory; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof DeathKeepCapture)) return false;
		DeathKeepCapture o = (DeathKeepCapture) other;
		return schemaVersion == o.schemaVersion && java.util.Objects.equals(state, o.state) && java.util.Objects.equals(reasons, o.reasons) && generation == o.generation && java.util.Objects.equals(context, o.context) && java.util.Objects.equals(toggles, o.toggles) && itemsContainerPresent == o.itemsContainerPresent && markerContainerPresent == o.markerContainerPresent && java.util.Objects.equals(entries, o.entries) && java.util.Objects.equals(drawn, o.drawn) && java.util.Objects.equals(sectionHeaders, o.sectionHeaders) && java.util.Objects.equals(feeHeader, o.feeHeader) && java.util.Objects.equals(feeFromMarkers, o.feeFromMarkers) && java.util.Objects.equals(valueTextRaw, o.valueTextRaw) && java.util.Objects.equals(guideRisk, o.guideRisk) && java.util.Objects.equals(inventory, o.inventory) && java.util.Objects.equals(equipment, o.equipment) && bondsInInventory == o.bondsInInventory;
	}
	@Override public int hashCode() { return java.util.Objects.hash(schemaVersion, state, reasons, generation, context, toggles, itemsContainerPresent, markerContainerPresent, entries, drawn, sectionHeaders, feeHeader, feeFromMarkers, valueTextRaw, guideRisk, inventory, equipment, bondsInInventory); }
	@Override public String toString() { return "DeathKeepCapture[" + "schemaVersion=" + schemaVersion + ", " + "state=" + state + ", " + "reasons=" + reasons + ", " + "generation=" + generation + ", " + "context=" + context + ", " + "toggles=" + toggles + ", " + "itemsContainerPresent=" + itemsContainerPresent + ", " + "markerContainerPresent=" + markerContainerPresent + ", " + "entries=" + entries + ", " + "drawn=" + drawn + ", " + "sectionHeaders=" + sectionHeaders + ", " + "feeHeader=" + feeHeader + ", " + "feeFromMarkers=" + feeFromMarkers + ", " + "valueTextRaw=" + valueTextRaw + ", " + "guideRisk=" + guideRisk + ", " + "inventory=" + inventory + ", " + "equipment=" + equipment + ", " + "bondsInInventory=" + bondsInInventory + "]"; }


    public static final int SCHEMA_VERSION = 1;

    public DeathKeepCapture(int schemaVersion, State state, List<String> reasons, long generation, Context context, Toggles toggles, boolean itemsContainerPresent, boolean markerContainerPresent, List<Entry> entries, List<Drawn> drawn, Map<String, String> sectionHeaders, FeeHeader feeHeader, Long feeFromMarkers, String valueTextRaw, Long guideRisk, List<Slot> inventory, List<Slot> equipment, int bondsInInventory) {
        reasons = List.copyOf(reasons);
        entries = List.copyOf(entries);
        drawn = List.copyOf(drawn);
        sectionHeaders = Map.copyOf(sectionHeaders);
        inventory = inventory == null ? null : List.copyOf(inventory);
        equipment = equipment == null ? null : List.copyOf(equipment);
		this.schemaVersion = schemaVersion;
		this.state = state;
		this.reasons = reasons;
		this.generation = generation;
		this.context = context;
		this.toggles = toggles;
		this.itemsContainerPresent = itemsContainerPresent;
		this.markerContainerPresent = markerContainerPresent;
		this.entries = entries;
		this.drawn = drawn;
		this.sectionHeaders = sectionHeaders;
		this.feeHeader = feeHeader;
		this.feeFromMarkers = feeFromMarkers;
		this.valueTextRaw = valueTextRaw;
		this.guideRisk = guideRisk;
		this.inventory = inventory;
		this.equipment = equipment;
		this.bondsInInventory = bondsInInventory;
	}

    /** Research §4.2 capture states. Only COMPLETE is a result; PARTIAL is stored separately as diagnostic evidence. */
    public enum State { PENDING, COMPLETE, PARTIAL, STALE, NO_RESPONSE, INCOMPLETE, INVALIDATED, UNKNOWN }

    /** Where the toggle values came from. */
    public enum ToggleSource { SCRIPT_972_ARGS, UNAVAILABLE }

    /**
     * Arguments of clientscript 972 {@code deathkeep_init(int0 skull, int1 protect, int2 wildernessLevel, int3 pvp,
     * string0 banner, int4 protectedCount, obj5..obj8)}. {@code skullValue} is kept raw: it may be a timer, not a flag.
     */
    public static final class Toggles {
	private final ToggleSource source;
	private final Integer skullValue;
	private final Boolean protectItem;
	private final Integer wildernessLevel;
	private final Boolean pvp;
	private final String banner;
	private final Integer protectedCount;
	private final List<Integer> protectedIds;
	public ToggleSource source() { return source; }
	public Integer skullValue() { return skullValue; }
	public Boolean protectItem() { return protectItem; }
	public Integer wildernessLevel() { return wildernessLevel; }
	public Boolean pvp() { return pvp; }
	public String banner() { return banner; }
	public Integer protectedCount() { return protectedCount; }
	public List<Integer> protectedIds() { return protectedIds; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Toggles)) return false;
		Toggles o = (Toggles) other;
		return java.util.Objects.equals(source, o.source) && java.util.Objects.equals(skullValue, o.skullValue) && java.util.Objects.equals(protectItem, o.protectItem) && java.util.Objects.equals(wildernessLevel, o.wildernessLevel) && java.util.Objects.equals(pvp, o.pvp) && java.util.Objects.equals(banner, o.banner) && java.util.Objects.equals(protectedCount, o.protectedCount) && java.util.Objects.equals(protectedIds, o.protectedIds);
	}
	@Override public int hashCode() { return java.util.Objects.hash(source, skullValue, protectItem, wildernessLevel, pvp, banner, protectedCount, protectedIds); }
	@Override public String toString() { return "Toggles[" + "source=" + source + ", " + "skullValue=" + skullValue + ", " + "protectItem=" + protectItem + ", " + "wildernessLevel=" + wildernessLevel + ", " + "pvp=" + pvp + ", " + "banner=" + banner + ", " + "protectedCount=" + protectedCount + ", " + "protectedIds=" + protectedIds + "]"; }

        public Toggles(ToggleSource source, Integer skullValue, Boolean protectItem, Integer wildernessLevel, Boolean pvp, String banner, Integer protectedCount, List<Integer> protectedIds) { protectedIds = protectedIds == null ? null : List.copyOf(protectedIds);
		this.source = source;
		this.skullValue = skullValue;
		this.protectItem = protectItem;
		this.wildernessLevel = wildernessLevel;
		this.pvp = pvp;
		this.banner = banner;
		this.protectedCount = protectedCount;
		this.protectedIds = protectedIds;
	}
        public static Toggles unavailable() { return new Toggles(ToggleSource.UNAVAILABLE, null, null, null, null, null, null, null); }
        /** Native button "PK Skull active" is drawn ON when int0 > 0. */
        public Boolean skulled() { return skullValue == null ? null : skullValue > 0; }
        /** Native button "Wilderness beyond level 20" is drawn ON when int2 >= 21. */
        public Boolean beyondLevel20() { return wildernessLevel == null ? null : wildernessLevel >= 21; }
    }

    /**
     * One non-empty DEATHKEEP_ITEMS (584) slot with its DIANGO_HOLS_SACK (468) marker in the same slot.
     * {@code markerId}/{@code markerQuantity} are null when 468 was absent or that slot was empty.
     * {@code perUnitValue} = marker quantity - 1 for GRAVE / GRAVE_DOWNGRADED / COINS, otherwise null.
     * {@code entryFee} mirrors proc 979: quantity x per-unit fee, replaced by the cap on 32-bit overflow;
     * null outside GRAVE categories or when the cap is unknown.
     */
    public static final class Entry {
	private final int slot;
	private final int itemId;
	private final int quantity;
	private final Integer markerId;
	private final Integer markerQuantity;
	private final DeathKeepCategory category;
	private final Long perUnitValue;
	private final Long entryFee;
	public Entry(int slot, int itemId, int quantity, Integer markerId, Integer markerQuantity, DeathKeepCategory category, Long perUnitValue, Long entryFee) {
		this.slot = slot;
		this.itemId = itemId;
		this.quantity = quantity;
		this.markerId = markerId;
		this.markerQuantity = markerQuantity;
		this.category = category;
		this.perUnitValue = perUnitValue;
		this.entryFee = entryFee;
	}
	public int slot() { return slot; }
	public int itemId() { return itemId; }
	public int quantity() { return quantity; }
	public Integer markerId() { return markerId; }
	public Integer markerQuantity() { return markerQuantity; }
	public DeathKeepCategory category() { return category; }
	public Long perUnitValue() { return perUnitValue; }
	public Long entryFee() { return entryFee; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Entry)) return false;
		Entry o = (Entry) other;
		return slot == o.slot && itemId == o.itemId && quantity == o.quantity && java.util.Objects.equals(markerId, o.markerId) && java.util.Objects.equals(markerQuantity, o.markerQuantity) && java.util.Objects.equals(category, o.category) && java.util.Objects.equals(perUnitValue, o.perUnitValue) && java.util.Objects.equals(entryFee, o.entryFee);
	}
	@Override public int hashCode() { return java.util.Objects.hash(slot, itemId, quantity, markerId, markerQuantity, category, perUnitValue, entryFee); }
	@Override public String toString() { return "Entry[" + "slot=" + slot + ", " + "itemId=" + itemId + ", " + "quantity=" + quantity + ", " + "markerId=" + markerId + ", " + "markerQuantity=" + markerQuantity + ", " + "category=" + category + ", " + "perUnitValue=" + perUnitValue + ", " + "entryFee=" + entryFee + "]"; }
}

    /** One drawn child of a native section widget, read with Widget getters only. */
    public static final class Drawn {
	private final String section;
	private final int index;
	private final int itemId;
	private final int quantity;
	private final int borderType;
	private final String checkTextRaw;
	private final String checkText;
	private final DeathKeepDecoder.CheckKind checkKind;
	public Drawn(String section, int index, int itemId, int quantity, int borderType, String checkTextRaw, String checkText, DeathKeepDecoder.CheckKind checkKind) {
		this.section = section;
		this.index = index;
		this.itemId = itemId;
		this.quantity = quantity;
		this.borderType = borderType;
		this.checkTextRaw = checkTextRaw;
		this.checkText = checkText;
		this.checkKind = checkKind;
	}
	public String section() { return section; }
	public int index() { return index; }
	public int itemId() { return itemId; }
	public int quantity() { return quantity; }
	public int borderType() { return borderType; }
	public String checkTextRaw() { return checkTextRaw; }
	public String checkText() { return checkText; }
	public DeathKeepDecoder.CheckKind checkKind() { return checkKind; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Drawn)) return false;
		Drawn o = (Drawn) other;
		return java.util.Objects.equals(section, o.section) && index == o.index && itemId == o.itemId && quantity == o.quantity && borderType == o.borderType && java.util.Objects.equals(checkTextRaw, o.checkTextRaw) && java.util.Objects.equals(checkText, o.checkText) && java.util.Objects.equals(checkKind, o.checkKind);
	}
	@Override public int hashCode() { return java.util.Objects.hash(section, index, itemId, quantity, borderType, checkTextRaw, checkText, checkKind); }
	@Override public String toString() { return "Drawn[" + "section=" + section + ", " + "index=" + index + ", " + "itemId=" + itemId + ", " + "quantity=" + quantity + ", " + "borderType=" + borderType + ", " + "checkTextRaw=" + checkTextRaw + ", " + "checkText=" + checkText + ", " + "checkKind=" + checkKind + "]"; }
}

    /** The GRAVE section header. {@code fee} is null unless mode is FEE. */
    public static final class FeeHeader {
	private final Mode mode;
	private final Long fee;
	public FeeHeader(Mode mode, Long fee) {
		this.mode = mode;
		this.fee = fee;
	}
	public Mode mode() { return mode; }
	public Long fee() { return fee; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof FeeHeader)) return false;
		FeeHeader o = (FeeHeader) other;
		return java.util.Objects.equals(mode, o.mode) && java.util.Objects.equals(fee, o.fee);
	}
	@Override public int hashCode() { return java.util.Objects.hash(mode, fee); }
	@Override public String toString() { return "FeeHeader[" + "mode=" + mode + ", " + "fee=" + fee + "]"; }

        public enum Mode { FEE, DROPPED, LOST, ABSENT, UNRECOGNISED }
    }

    /** A carried slot: container slot index, item ID, quantity. */
    public static final class Slot {
	private final int slot;
	private final int itemId;
	private final int quantity;
	public Slot(int slot, int itemId, int quantity) {
		this.slot = slot;
		this.itemId = itemId;
		this.quantity = quantity;
	}
	public int slot() { return slot; }
	public int itemId() { return itemId; }
	public int quantity() { return quantity; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Slot)) return false;
		Slot o = (Slot) other;
		return slot == o.slot && itemId == o.itemId && quantity == o.quantity;
	}
	@Override public int hashCode() { return java.util.Objects.hash(slot, itemId, quantity); }
	@Override public String toString() { return "Slot[" + "slot=" + slot + ", " + "itemId=" + itemId + ", " + "quantity=" + quantity + "]"; }
}

    /**
     * {@code accountKey} is a one-way digest of the RuneLite account hash. It separates accounts without storing the hash.
     * {@code ironmanVarbit} (%ironman, varbit 1777) and {@code hcMainVarbit} (%hc_main, varbit 16684) are null when unreadable.
     */
    public static final class Context {
	private final String accountKey;
	private final Integer ironmanVarbit;
	private final Integer hcMainVarbit;
	private final List<String> worldTypes;
	private final Integer clientRevision;
	private final String pluginVersion;
	private final List<Integer> scriptsSeen;
	private final long capturedAtMillis;
	private final int tick;
	public String accountKey() { return accountKey; }
	public Integer ironmanVarbit() { return ironmanVarbit; }
	public Integer hcMainVarbit() { return hcMainVarbit; }
	public List<String> worldTypes() { return worldTypes; }
	public Integer clientRevision() { return clientRevision; }
	public String pluginVersion() { return pluginVersion; }
	public List<Integer> scriptsSeen() { return scriptsSeen; }
	public long capturedAtMillis() { return capturedAtMillis; }
	public int tick() { return tick; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Context)) return false;
		Context o = (Context) other;
		return java.util.Objects.equals(accountKey, o.accountKey) && java.util.Objects.equals(ironmanVarbit, o.ironmanVarbit) && java.util.Objects.equals(hcMainVarbit, o.hcMainVarbit) && java.util.Objects.equals(worldTypes, o.worldTypes) && java.util.Objects.equals(clientRevision, o.clientRevision) && java.util.Objects.equals(pluginVersion, o.pluginVersion) && java.util.Objects.equals(scriptsSeen, o.scriptsSeen) && capturedAtMillis == o.capturedAtMillis && tick == o.tick;
	}
	@Override public int hashCode() { return java.util.Objects.hash(accountKey, ironmanVarbit, hcMainVarbit, worldTypes, clientRevision, pluginVersion, scriptsSeen, capturedAtMillis, tick); }
	@Override public String toString() { return "Context[" + "accountKey=" + accountKey + ", " + "ironmanVarbit=" + ironmanVarbit + ", " + "hcMainVarbit=" + hcMainVarbit + ", " + "worldTypes=" + worldTypes + ", " + "clientRevision=" + clientRevision + ", " + "pluginVersion=" + pluginVersion + ", " + "scriptsSeen=" + scriptsSeen + ", " + "capturedAtMillis=" + capturedAtMillis + ", " + "tick=" + tick + "]"; }

        public Context(String accountKey, Integer ironmanVarbit, Integer hcMainVarbit, List<String> worldTypes, Integer clientRevision, String pluginVersion, List<Integer> scriptsSeen, long capturedAtMillis, int tick) {
            worldTypes = worldTypes == null ? null : List.copyOf(worldTypes);
            scriptsSeen = List.copyOf(scriptsSeen);
		this.accountKey = accountKey;
		this.ironmanVarbit = ironmanVarbit;
		this.hcMainVarbit = hcMainVarbit;
		this.worldTypes = worldTypes;
		this.clientRevision = clientRevision;
		this.pluginVersion = pluginVersion;
		this.scriptsSeen = scriptsSeen;
		this.capturedAtMillis = capturedAtMillis;
		this.tick = tick;
	}
    }

    /** Short identity of what was observed, used to skip writing an identical consecutive capture. */
    public String fingerprint() {
        return String.valueOf(toggles) + '|' + entries + '|' + drawn + '|' + feeHeader + '|' + valueTextRaw + '|' + inventory + '|' + equipment;
    }

    public String toJson() { return DeathKeepJson.write(this); }
}
