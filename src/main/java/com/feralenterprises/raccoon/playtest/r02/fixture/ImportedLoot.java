package com.feralenterprises.raccoon.playtest.r02.fixture;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** A retained RuneLite Loot Tracker aggregate keyed by the exact configuration source. */
public final class ImportedLoot {
    private final String key, type, name;
    private final long encounters;
    private final Map<Integer, Long> items;

    public ImportedLoot(String key, String type, String name, long encounters, Map<Integer, Long> items) {
        this.key = Objects.requireNonNull(key);
        this.type = Objects.requireNonNull(type);
        this.name = Objects.requireNonNull(name);
        this.encounters = encounters;
        this.items = Collections.unmodifiableMap(new LinkedHashMap<>(items));
    }

    public String key() { return key; }
    public String type() { return type; }
    public String name() { return name; }
    public long encounters() { return encounters; }
    public Map<Integer, Long> items() { return items; }
}
