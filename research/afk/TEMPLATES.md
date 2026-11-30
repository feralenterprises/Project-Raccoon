# Feral Labs — receipt templates
Use proportionate detail. The examples describe required fields, not fictitious evidence. Preserve existing receipt paths and statuses. Never overwrite an immutable receipt; link a versioned follow-up if correction is required.

## Research / correction candidate
Path on afk/unverified: research/afk/results/AFK-NNN.md

Title: AFK-NNN — actual task / PAR
Status: CANDIDATE_UNVERIFIED
Baseline: exact canonical and donor SHA; date; relevant current ownership and conflict check.
Deliverable: what was actually produced; intended consumer and smallest usable scope.
Evidence: source URLs, pins, paths/lines, retrieval date, rights/limitations. Separate observed facts and inferred conclusions.
Findings: current behavior, donor behavior if applicable, diagnosis or gameplay method facts, unresolved uncertainties.
Implementation: exact existing integration points, structured records or text diff if useful, requirements, dependencies and non-goals.
Acceptance: independent expected outputs, positive/negative/boundary cases, relevant scope/freshness and cross-consumer cases; reproducible commands.
Verification: actual checks run and outcomes; proposed/unrun tests; self-review/counterexamples; missing native evidence.
Routing: next action and appropriate reviewer/engineer, no inferred assignment.

## Gameplay method record
Use an existing compatible schema when available; otherwise a simple structured candidate with:
method ID/name; skill/encounter/pet; account/world eligibility; hard requirements and recommended stage; unlocks; required gear/supplies; actions and outcome; resource consumption; rate unit/assumptions/range; per-roll chance and probability formula if applicable; active/calendar time; costs/risk/intensity; viable alternatives; source references/revisions/retrieval date; evidence confidence, rights and gaps. Include only applicable sourced fields. Unknown is not zero. Do not invent a new runtime schema.

## Escalation
Path on afk/escalations: research/afk/escalations/AFK-NNN.md
Task/PAR, exact baseline, work attempted, usable partial findings, precise blocker and evidence, remaining scope, smallest next action, recommended route, ownership/dependency check, conditions to resume. Link any existing candidate. No claim of reassignment unless confirmed.

## Master package
Path on afk/unverified: research/afk/masters/<domain>/<version>/
START-HERE.md: scope, readiness and sequence.
SOURCES.md: exact pinned provenance, rights, contradictions and resolution.
KNOWLEDGE.json or existing compatible format: applicable synthesized facts, not raw reports.
IMPLEMENTATION.md: current code integration, shared service reuse, dependencies, non-goals and work breakdown.
ACCEPTANCE.md: independent expected outcomes and reproducible checks.
MANIFEST.md: receipt IDs, hashes/pins where available, missing evidence, version/supersession, proposed reviewer.
Archival packages may instead supply a decision/result index and concrete continuation point. Follow queue master gates, update MASTER-INDEX.md, preserve versions.

## Owner-facing dispatch receipt
AFK-NNN — title
Progress: dispatched / total (separate candidate, escalated, independently verified and delivered counts where available)
Result: actual finding and deliverable in a few lines
Status: accurate state; tests executed vs outstanding
GitHub: verified immutable receipt and updated queue link
Next: eligible assignment or actual blocker
Next Assignment button (if supported), or type NEXT.
Do not expose lengthy research in chat unless requested. Do not claim verification merely because a file exists.
