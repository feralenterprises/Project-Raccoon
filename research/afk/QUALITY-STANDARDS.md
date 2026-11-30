# Feral Labs — quality standards
Standing rules for every assignment and master package. Scale depth to the task; avoid paperwork that adds no value.

## Evidence
Prefer exact pinned source code and original official documentation/game mechanics, then reputable secondary sources. Check actual source paths, line ranges and revisions rather than relying on filenames or previous summaries. Record URL, revision/commit (where obtainable), retrieval date and relevant evidence. Cross-check consequential claims independently where feasible. Distinguish observed fact, source statement, calculation, estimate, community recommendation, hypothesis and unknown. Explain contradictions and inaccessible sources; never invent IDs, requirements, rates, tests or permissions. Source inspection is not proof of native behavior. Preserve source rights and license status; do not copy whole guides or redistribute uncleared material.

## Useful engineering output
Every assignment must reduce future implementation work. Include relevant existing integration points, current vs donor differences, concrete requirements, inputs/outputs, dependencies, constraints, and expected outcomes. Prefer structured data or existing schema-compatible knowledge where useful. Do not introduce a new schema/engine just for a report. Produce small patch/test candidates when feasible, otherwise a precise handoff. Never present pseudocode or an unrun fixture as an implemented fix.

## Gameplay knowledge
For OSRS methods and recommendations, consider early/mid/advanced account progression, Main/Ironman and relevant membership/world restrictions, actual hard requirements vs recommended levels, unlocks, gear, supplies, access, risk, costs, intensity and alternatives. Distinguish passive training from dedicated grinding, and theoretical rates from plausible sourced rates. Don't assume fastest/highest-level is best for all players. Do not infer an account can access content from mere ownership. Flag Wilderness exposure explicitly. Respect current game changes and source freshness. Reuse the same knowledge across Feral Friends, Pathfinder, Outfitter, Home and Bandit; no independent engines for each panel.

## Numerical integrity
Record formula, inputs, units, assumptions and rounding. Check representative calculations independently, including boundaries and zero/unknown cases. Account for mutually exclusive resources, secondary ingredients and shared stock; no double counting. For pets distinguish rate per eligible roll, rolls/time, expected time, and probability of at least one acquisition by time; state independence/variable-rate assumptions, and distinguish active play from calendar time. No guaranteed random drops or invented kills/hour. Use uncertainty/ranges or withhold unsupported estimates.

## Tests and self-review
Before publishing, try to disprove the result:
- Is an existing implementation or prior research overlooked?
- Does cited evidence actually support the claim? Is a counterexample or conflicting source missing?
- Would it fail for a different account, world, stale/unknown evidence or progression stage?
- Can an engineer implement this without repeating the research?
- Are the tests independent of the implementation, and would they fail on an incorrect solution?
- Is complexity justified by an observed requirement?
Correct material weaknesses or explicitly document them. Where applicable design positive, negative, edge, lifecycle/scope, and cross-consumer tests; run actual feasible checks and record commands/outcomes. Don't require a full build for a research-only task. Separate proposed tests from executed tests. Native claims need native evidence.

## Compilation and acceptance
Synthesize, do not concatenate. Resolve contradictory facts, naming, duplicates and overlap. Use shared services, actual current code and existing schema. Pin package inputs and identify rights/dependencies, remaining unknowns, independent acceptance and next implementation action. No READY_FOR_IMPLEMENTATION without independent reviewer evidence; no DELIVERED without actual canonical receipt. Self-review does not equal independent verification. Preserve useful partial work if blocked; route only what remains.

## Quality over volume
A small accurate, actionable result beats a large superficial report. Reuse prior work before research, and use enough evidence for the decision, not an arbitrary number of sources. No filler assignments, arbitrary quotas, generalized re-audits or routine owner questions.
