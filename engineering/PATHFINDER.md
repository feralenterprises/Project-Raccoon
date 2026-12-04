# Pathfinder coordination — GitHub-first

Owner decision: TPT is an open-source RuneLite plugin. Use this existing repository for all redistribution-cleared project-owned code, contracts, tests, synthetic development cases and data. No routine ZIP relays. This dispatch record supersedes previous ZIP-only/private-engine instructions, not source-license restrictions.

## Current branches and ownership
- Engine: dev/pathfinder-engine — Claude, PF-E02. Latest received source head 91b2dcc7f0a595be50356158625472aaf2729ae6 (PF-01d); recover that exact history or newer verified descendant, not a rewrite.
- Laboratory: dev/pathfinder-lab — ChatGPT Work, PF-L02. Independent world, fixtures and outcome validation; engine must not change these.
- Knowledge: dev/pathfinder-knowledge — ChatGPT Work, PF-K01. Existing PF-KNOWLEDGE-001 v0.1.0, 251 records. No numeric integration until DS1 qualification.
- Coordinator: engineering/queue. Only coordinator reconciles receipts and assigns integration. Main and canonical playtest untouched.

All three branches start at existing dev/pf-prep-001. Creation does not mean payloads have been imported. Each lane owner has its own working files and must import existing work once, preserve exact provenance/history, and return a GitHub commit SHA and path. If original history is separate, preserve it with a non-destructive import into a dedicated subdirectory and record original source SHA; no force push. Keep engine, lab and knowledge in distinct research/pathfinder-engine, research/pathfinder-lab, research/pathfinder-knowledge paths as appropriate, preserving existing prep files. Do not add lab or research data to plugin build. No extra implementation before source recovery verified.

## Engine lineage and qualification
ENGINE-003 c166175b6de41bffe1b4a25d9e009daa402d9e52 -> PF-01 8517ff0b1a3a4f6db839954ba2758ce35a89461c -> PF-01d 91b2dcc7f0a595be50356158625472aaf2729ae6. Independent development baseline 53/167 -> 61/167 feasible unfinished cases; PF-01d independent evaluation pending. 12 false READY offers, 40 deadlocks, 78 unmapped stops on previous candidates. Missing world coverage is not automatically an engine defect. Holdout outcomes/cases/seeds/traces remain restricted to independent evaluator; only report aggregate results after candidate frozen.

## Assignments
PF-E02: preserve interface and 98 frozen start cases; correct F2P ship purchase/plank/repair ordering, post-failure transport and repeated invalid recommendations. Pinned Java 11, red-to-green tests, exact SHA and interface version. Do not start numeric integration.
PF-L02: import existing independently authored lab and development cohort, expand Witch's House/Mudfoot and background receipt coverage; compare exact pinned candidates on the same world and seeds; do not change engine or weaken oracle. Report coverage gaps separately.
PF-K01: import and validate existing intake, pin provenance and compatibility notes, retain amount-bearing goal, fractional XP, observation precision and shared resource accounting requirements. Freeze further integration pending DS1 gate.

## Publication and handoff rules
Check every imported file for ownership, license, attribution, private account data, secrets and rights-restricted third-party source/assets. Publish only cleared material. Keep unverified/restricted files out of all public branches and history; record excluded path/digest/reason, use source references or reproducible retrieval where lawful. No blind holdout disclosure. Do not upload raw private archives or compiled binaries as a substitute for reviewable source. Public branches are public even before merge. No main/playtest edits or merges. No gameplay automation.

Each lane pulls assigned branch, records base and current head, claims assignment with coordinator, commits source and tests, and returns exact GitHub URL/SHA, changed paths, actual test output, unresolved blockers and license exclusions. Other lanes consume exact pinned commits, not moving heads. Acknowledgment is separate from dispatch. No automatic cross-session access or confirmation. If GitHub write access missing, report precise blocker; do not claim upload. 
