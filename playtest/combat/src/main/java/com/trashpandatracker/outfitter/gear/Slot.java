package com.trashpandatracker.outfitter.gear;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;

public enum Slot {
    HEAD,
    CAPE,
    NECK,
    AMMO,
    WEAPON,
    BODY,
    SHIELD,
    LEGS,
    HANDS,
    FEET,
    RING;

    public static Slot parse(String name) {
        return Slot.valueOf(name.trim().toUpperCase());
    }
}


/** Combat type a weapon can swing. Melee is three of these. */
