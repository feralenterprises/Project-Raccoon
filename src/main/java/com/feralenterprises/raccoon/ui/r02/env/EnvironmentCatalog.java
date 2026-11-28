package com.feralenterprises.raccoon.ui.r02.env;

import com.feralenterprises.raccoon.ui.r02.R02Json;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Every approved environment, keyed by encounter (Outfitter, Chronicle, Bounties) and by activity state (Current
 * Activity). Presentation data only: which encounter or activity is shown comes from account intelligence.
 */
public final class EnvironmentCatalog {
	private final Map<String, Environment> encounters, activities;

	private EnvironmentCatalog(Map<String, Environment> encounters, Map<String, Environment> activities) {
		this.encounters = Collections.unmodifiableMap(encounters);
		this.activities = Collections.unmodifiableMap(activities);
	}

	/** Parses {@code tokens/environments.json} (keys {@code outfitter_by_boss}, {@code activity_by_state}). */
	public static EnvironmentCatalog parse(String json) {
		Map<String, Object> root = R02Json.obj(R02Json.parse(json));
		return new EnvironmentCatalog(read(root.get("outfitter_by_boss")), read(root.get("activity_by_state")));
	}

	private static Map<String, Environment> read(Object section) {
		Map<String, Environment> m = new LinkedHashMap<>();
		for (Map.Entry<String, Object> e : R02Json.obj(section).entrySet()) m.put(e.getKey(), new Environment(e.getKey(), R02Json.obj(e.getValue())));
		return m;
	}

	public Optional<Environment> encounter(String encounterKey) { return Optional.ofNullable(encounters.get(encounterKey)); }
	public Optional<Environment> activity(String activityState) { return Optional.ofNullable(activities.get(activityState)); }
	public Map<String, Environment> encounters() { return encounters; }
	public Map<String, Environment> activities() { return activities; }
}
