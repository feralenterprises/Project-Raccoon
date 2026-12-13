package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals;

import java.util.Map;
import java.util.Set;

/**
 * The one authoritative numeric progression system, as the goal planner sees it (owner response 2026-12-06: reconcile
 * with the research engine; preserve one authoritative numeric progression intelligence system).
 *
 * <p>The authority is the research engine's numeric planner ({@code pathfinder.numeric/1}, engine {@code pf-e03};
 * {@code dev/pathfinder-engine}). This port is transport-neutral: one strict request map in, one response map out,
 * exactly as the engine's {@code Numeric.handle} or its packaged {@code numeric} artifact exchange them. The plugin
 * never links the engine itself; wiring a transport is an integration step behind the existing gates.
 *
 * <p>For every skill the authority declares, the goal planner uses the authority's observed status for completion and
 * its owned-stock projection, and computes neither itself. Skills it does not declare keep the planner's own options,
 * marked {@code provisional} until the authority's methods data covers them.
 */
public interface NumericAuthority {
	/** Skills the authority's methods data declares, in the engine's lowercase form (e.g. "firemaking"). */
	Set<String> declaredSkills();

	/** Answers one {@code pathfinder.numeric/1} request with its response (never throws for bad input: ERROR replies). */
	Map<String, Object> handle(Map<String, Object> request);
}
