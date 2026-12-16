package gg.feral.burrow.core.activity;

import java.util.Map;
import java.util.Objects;

/**
 * CA-BUILD-01: plain values the host forwards to {@link ActivityEngine}. No RuneLite types.
 *
 * <p>{@code tick} is the host's monotonic game-tick counter for the current login. The host is the only
 * RuneLite event subscriber; the engine never reads the client. An {@code eventId}, when present, lets the
 * engine reject a repeated delivery of the same event.
 */
public interface Observation {
    long tick();

    /** One game tick passed. Drives timers; carries no evidence. */
    static final class Tick implements Observation {
	private final long tick;
	public Tick(long tick) {
		this.tick = tick;
	}
	public long tick() { return tick; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Tick)) return false;
		Tick o = (Tick) other;
		return tick == o.tick;
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick); }
	@Override public String toString() { return "Tick[" + "tick=" + tick + "]"; }
}

    /**
     * An XP gain TPT's existing verified pipeline already accepted (a {@code SessionXpGain}). The engine never
     * derives XP itself. {@code currentXp} is the skill's XP after the gain, or -1 when the host does not know it.
     */
    static final class XpGain implements Observation {
	private final long tick;
	private final String eventId;
	private final String skill;
	private final long delta;
	private final long currentXp;
	private final String boss;
	public long tick() { return tick; }
	public String eventId() { return eventId; }
	public String skill() { return skill; }
	public long delta() { return delta; }
	public String boss() { return boss; }
	public long currentXp() { return currentXp; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof XpGain)) return false;
		XpGain o = (XpGain) other;
		return tick == o.tick && java.util.Objects.equals(eventId, o.eventId) && java.util.Objects.equals(skill, o.skill) && delta == o.delta && currentXp == o.currentXp && Objects.equals(boss, o.boss);
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, eventId, skill, delta, currentXp, boss); }
	@Override public String toString() { return "XpGain[" + "tick=" + tick + ", " + "eventId=" + eventId + ", " + "skill=" + skill + ", " + "delta=" + delta + ", " + "currentXp=" + currentXp + "]"; }

        public XpGain(long tick, String eventId, String skill, long delta, long currentXp) {
            this(tick, eventId, skill, delta, currentXp, null);
        }

        public XpGain(long tick, String eventId, String skill, long delta, long currentXp, String boss) {
            Objects.requireNonNull(eventId, "eventId");
            Objects.requireNonNull(skill, "skill");
            if (delta <= 0 || currentXp < -1) throw new IllegalArgumentException("invalid accepted XP gain");
		this.tick = tick;
		this.eventId = eventId;
		this.skill = skill;
		this.delta = delta;
		this.currentXp = currentXp;
		this.boss = boss;
	}
    }

    /** Whether TPT's verified XP feed is delivering gains right now, with the host's reason when it is not. */
    static final class XpFeed implements Observation {
	private final long tick;
	private final boolean available;
	private final String reason;
	public XpFeed(long tick, boolean available, String reason) {
		this.tick = tick;
		this.available = available;
		this.reason = reason;
	}
	public long tick() { return tick; }
	public boolean available() { return available; }
	public String reason() { return reason; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof XpFeed)) return false;
		XpFeed o = (XpFeed) other;
		return tick == o.tick && available == o.available && java.util.Objects.equals(reason, o.reason);
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, available, reason); }
	@Override public String toString() { return "XpFeed[" + "tick=" + tick + ", " + "available=" + available + ", " + "reason=" + reason + "]"; }
}

    /** A game chat line. {@code eventId} may be null when the host has no stable id. */
    static final class Chat implements Observation {
	private final long tick;
	private final String eventId;
	private final String text;
	public long tick() { return tick; }
	public String eventId() { return eventId; }
	public String text() { return text; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Chat)) return false;
		Chat o = (Chat) other;
		return tick == o.tick && java.util.Objects.equals(eventId, o.eventId) && java.util.Objects.equals(text, o.text);
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, eventId, text); }
	@Override public String toString() { return "Chat[" + "tick=" + tick + ", " + "eventId=" + eventId + ", " + "text=" + text + "]"; }

        public Chat(long tick, String eventId, String text) { Objects.requireNonNull(text, "text");
		this.tick = tick;
		this.eventId = eventId;
		this.text = text;
	}
    }

    /** Exact game-object menu interaction, not proof of completion. */
    static final class RaeunClick implements Observation {
        private final long tick;
        private final int objectId;
        public RaeunClick(long tick, int objectId) { this.tick = tick; this.objectId = objectId; }
        public long tick() { return tick; }
        public int objectId() { return objectId; }
    }

    /** The game/spam channel's lap duration message; a course witness is required separately. */
    static final class RaeunLapReceipt implements Observation {
        private final long tick;
        private final String eventId, text;
        public RaeunLapReceipt(long tick, String eventId, String text) { this.tick = tick; this.eventId = eventId; this.text = text; }
        public long tick() { return tick; }
        public String eventId() { return eventId; }
        public String text() { return text; }
    }

    /** The complete carried inventory (item id to quantity) after a change. A snapshot, never a delta. */
    static final class Inventory implements Observation {
	private final long tick;
	private final Map<Integer, Integer> counts;
	private final Map<Integer, String> names;
	public long tick() { return tick; }
	public Map<Integer, Integer> counts() { return counts; }
	public Map<Integer, String> names() { return names; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Inventory)) return false;
		Inventory o = (Inventory) other;
		return tick == o.tick && java.util.Objects.equals(counts, o.counts) && java.util.Objects.equals(names, o.names);
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, counts, names); }
	@Override public String toString() { return "Inventory[" + "tick=" + tick + ", " + "counts=" + counts + ", " + "names=" + names + "]"; }

        public Inventory(long tick, Map<Integer, Integer> counts, Map<Integer, String> names) {
            counts = Map.copyOf(counts);
            names = Map.copyOf(names);
		this.tick = tick;
		this.counts = counts;
		this.names = names;
	}
        /** Existing callers without item-name evidence remain unverified. */
        public Inventory(long tick,Map<Integer,Integer> counts) {
            this(tick,counts,Map.of());
        }
    }

    /** A bank or deposit interface opened or closed. Inventory changes while open are transfers. */
    static final class Bank implements Observation {
	private final long tick;
	private final boolean open;
	public Bank(long tick, boolean open) {
		this.tick = tick;
		this.open = open;
	}
	public long tick() { return tick; }
	public boolean open() { return open; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Bank)) return false;
		Bank o = (Bank) other;
		return tick == o.tick && open == o.open;
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, open); }
	@Override public String toString() { return "Bank[" + "tick=" + tick + ", " + "open=" + open + "]"; }
}

    /** The local player's animation id. Adapters treat listed ids as "still working", never as a count. */
    static final class Animation implements Observation {
	private final long tick;
	private final int animationId;
	public Animation(long tick, int animationId) {
		this.tick = tick;
		this.animationId = animationId;
	}
	public long tick() { return tick; }
	public int animationId() { return animationId; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Animation)) return false;
		Animation o = (Animation) other;
		return tick == o.tick && animationId == o.animationId;
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, animationId); }
	@Override public String toString() { return "Animation[" + "tick=" + tick + ", " + "animationId=" + animationId + "]"; }
}

    /** A menu action on a carried item (for example "Drop"). */
    static final class ItemAction implements Observation {
	private final long tick;
	private final String option;
	private final int itemId;
	public long tick() { return tick; }
	public String option() { return option; }
	public int itemId() { return itemId; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof ItemAction)) return false;
		ItemAction o = (ItemAction) other;
		return tick == o.tick && java.util.Objects.equals(option, o.option) && itemId == o.itemId;
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, option, itemId); }
	@Override public String toString() { return "ItemAction[" + "tick=" + tick + ", " + "option=" + option + ", " + "itemId=" + itemId + "]"; }

        public ItemAction(long tick, String option, int itemId) { Objects.requireNonNull(option, "option");
		this.tick = tick;
		this.option = option;
		this.itemId = itemId;
	}
    }

    /** A recognised gem-stall steal click, or a subsequent click that interrupts that interaction. */
    static final class GemStallInteraction implements Observation {
	private final long tick;
	private final boolean stealing;
	public GemStallInteraction(long tick, boolean stealing) {
		this.tick = tick;
		this.stealing = stealing;
	}
	public long tick() { return tick; }
	public boolean stealing() { return stealing; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof GemStallInteraction)) return false;
		GemStallInteraction o = (GemStallInteraction) other;
		return tick == o.tick && stealing == o.stealing;
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, stealing); }
	@Override public String toString() { return "GemStallInteraction[" + "tick=" + tick + ", " + "stealing=" + stealing + "]"; }
}

    /**
     * The map regions the client has loaded (template regions inside instances, as RuneLite's own Nightmare Zone and
     * Motherlode plugins read them) and the local player's plane. Lets an adapter decide whether the player is in
     * its place.
     */
    static final class Place implements Observation {
	private final long tick;
	private final int[] mapRegions;
	private final int plane;
	public long tick() { return tick; }
	public int[] mapRegions() { return mapRegions; }
	public int plane() { return plane; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Place)) return false;
		Place o = (Place) other;
		return tick == o.tick && java.util.Objects.equals(mapRegions, o.mapRegions) && plane == o.plane;
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, mapRegions, plane); }
	@Override public String toString() { return "Place[" + "tick=" + tick + ", " + "mapRegions=" + mapRegions + ", " + "plane=" + plane + "]"; }

        public Place(long tick, int[] mapRegions, int plane) { mapRegions = mapRegions == null ? new int[0] : mapRegions.clone();
		this.tick = tick;
		this.mapRegions = mapRegions;
		this.plane = plane;
	}
        public boolean contains(int region) { for (int r : mapRegions) if (r == region) return true; return false; }
    }

    /** Loot RuneLite reported for an NPC kill (item id to quantity). Belongs only to activities that accept loot. */
    static final class Loot implements Observation {
	private final long tick;
	private final String source;
	private final Map<Integer, Integer> items;
	private final Map<Integer, String> names;
	public long tick() { return tick; }
	public String source() { return source; }
	public Map<Integer, Integer> items() { return items; }
	public Map<Integer, String> names() { return names; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Loot)) return false;
		Loot o = (Loot) other;
		return tick == o.tick && java.util.Objects.equals(source, o.source) && java.util.Objects.equals(items, o.items) && java.util.Objects.equals(names, o.names);
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, source, items, names); }
	@Override public String toString() { return "Loot[" + "tick=" + tick + ", " + "source=" + source + ", " + "items=" + items + ", " + "names=" + names + "]"; }

        public Loot(long tick, String source, Map<Integer, Integer> items, Map<Integer, String> names) { items = Map.copyOf(items); names = Map.copyOf(names); source = source == null ? "" : source;
		this.tick = tick;
		this.source = source;
		this.items = items;
		this.names = names;
	}
    }

    /** A varbit ({@code varp} false) or varp ({@code varp} true) value the game reported this tick. */
    static final class Var implements Observation {
	private final long tick;
	private final boolean varp;
	private final int id;
	private final int value;
	public Var(long tick, boolean varp, int id, int value) {
		this.tick = tick;
		this.varp = varp;
		this.id = id;
		this.value = value;
	}
	public long tick() { return tick; }
	public boolean varp() { return varp; }
	public int id() { return id; }
	public int value() { return value; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Var)) return false;
		Var o = (Var) other;
		return tick == o.tick && varp == o.varp && id == o.id && value == o.value;
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, varp, id, value); }
	@Override public String toString() { return "Var[" + "tick=" + tick + ", " + "varp=" + varp + ", " + "id=" + id + ", " + "value=" + value + "]"; }
}

    /** The local player's world position. Used only to label an idle gap as travel. */
    static final class Position implements Observation {
	private final long tick;
	private final int x;
	private final int y;
	private final int plane;
	public Position(long tick, int x, int y, int plane) {
		this.tick = tick;
		this.x = x;
		this.y = y;
		this.plane = plane;
	}
	public long tick() { return tick; }
	public int x() { return x; }
	public int y() { return y; }
	public int plane() { return plane; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Position)) return false;
		Position o = (Position) other;
		return tick == o.tick && x == o.x && y == o.y && plane == o.plane;
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, x, y, plane); }
	@Override public String toString() { return "Position[" + "tick=" + tick + ", " + "x=" + x + ", " + "y=" + y + ", " + "plane=" + plane + "]"; }
}

    /**
     * Progress of a long-term assignment the game itself reports (for example a Slayer task count).
     * An assignment has its own lifecycle and is not an activity session.
     */
    static final class AssignmentProgress implements Observation {
	private final long tick;
	private final String adapterId;
	private final String key;
	private final String label;
	private final long remaining;
	private final long original;
	public long tick() { return tick; }
	public String adapterId() { return adapterId; }
	public String key() { return key; }
	public String label() { return label; }
	public long remaining() { return remaining; }
	public long original() { return original; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof AssignmentProgress)) return false;
		AssignmentProgress o = (AssignmentProgress) other;
		return tick == o.tick && java.util.Objects.equals(adapterId, o.adapterId) && java.util.Objects.equals(key, o.key) && java.util.Objects.equals(label, o.label) && remaining == o.remaining && original == o.original;
	}
	@Override public int hashCode() { return java.util.Objects.hash(tick, adapterId, key, label, remaining, original); }
	@Override public String toString() { return "AssignmentProgress[" + "tick=" + tick + ", " + "adapterId=" + adapterId + ", " + "key=" + key + ", " + "label=" + label + ", " + "remaining=" + remaining + ", " + "original=" + original + "]"; }

        public AssignmentProgress(long tick, String adapterId, String key, String label, long remaining, long original) {
            Objects.requireNonNull(adapterId, "adapterId");
            Objects.requireNonNull(key, "key");
            label = label == null ? key : label;
		this.tick = tick;
		this.adapterId = adapterId;
		this.key = key;
		this.label = label;
		this.remaining = remaining;
		this.original = original;
	}
    }
}
