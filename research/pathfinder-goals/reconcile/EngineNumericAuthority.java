package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.reconcile;

import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Json;
import com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.NumericAuthority;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * Development transport to the research engine's numeric planner (dev/pathfinder-engine, held): it calls the engine's
 * own byte-level entry point {@code pf.NumericMain.reply}, exactly what its packaged numeric artifact runs, found on the
 * classpath at run time. Not part of the plugin; wiring a production transport is an integration step behind the gates.
 */
public final class EngineNumericAuthority implements NumericAuthority {
	private final Method reply;
	private final Set<String> skills;

	public EngineNumericAuthority(Set<String> declaredSkills) throws ReflectiveOperationException {
		reply = Class.forName("pf.NumericMain").getDeclaredMethod("reply", byte[].class);
		reply.setAccessible(true);
		skills = Collections.unmodifiableSet(declaredSkills);
	}

	@Override public Set<String> declaredSkills() { return skills; }

	@Override
	@SuppressWarnings("unchecked")
	public Map<String, Object> handle(Map<String, Object> request) {
		try {
			String out = (String) reply.invoke(null, (Object) Json.write(request).getBytes(StandardCharsets.UTF_8));
			return (Map<String, Object>) Json.parse(out);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("numeric authority unavailable", e);
		}
	}
}
