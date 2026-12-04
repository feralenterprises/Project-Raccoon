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

## One-word NEXT protocol (Pathfinder lanes)

For an agent already assigned to a Pathfinder lane, the owner's message `NEXT` authorizes exactly one bounded execution pass in that lane, including recovery, implementation or verification as specified by the active assignment. This protocol overrides the general UI/playtest dispatch procedure for Pathfinder; do not claim unrelated queue items or target canonical playtest.

On every NEXT:
1. Refresh this file and engineering/QUEUE.md from engineering/queue, then inspect your assigned branch, its latest commits and your own last receipt. Identify your lane from the established assignment and working branch (do not guess if identity is ambiguous). Resume an unfinished claimed assignment before considering a new READY item in your lane.
2. Use the active assignment below and any newer coordinator-approved queue instruction. If existing source import is not verified, make that the first pass; preserve original history/provenance. If the prior candidate awaits independent qualification, a prerequisite is not met, or no approved assignment exists, report WAITING/BLOCKED with the exact dependency rather than inventing new work or switching lanes. The knowledge lane remains frozen after intake until DS1 qualification and numeric contract approval.
3. Work only on your designated development branch and paths. Pin cross-lane dependencies to exact SHAs. Never change another lane, publish blind holdout cases, relax independent validation, or merge into main or canonical playtest. Use Java 11 where applicable; retain publication restrictions above.
4. Commit eligible work and a small lane-owned receipt at research/pathfinder-engine/NEXT-RECEIPT.md, research/pathfinder-lab/NEXT-RECEIPT.md, or research/pathfinder-knowledge/NEXT-RECEIPT.md respectively. If a receipt already exists, preserve prior receipts in Git history. Include task ID, lane, base and tested candidate SHA, changed paths, tests actually run and results, dependency pins, exclusions, unresolved blockers and recommended next action. Return the final pushed commit SHA and receipt URL in chat. Do not include sensitive or restricted test details.
5. The coordinator verifies the receipts and updates the shared queue using current file revisions. Only the coordinator advances assignments or approves integration; a receipt does not imply another agent has read it. No automatic promotion or cross-lane edits.

One NEXT is one pass, not unlimited authorization. A fresh session needs the repository, queue branch and lane identified once; existing sessions can use NEXT alone after receiving the GitHub-first directive. No automatic/background execution is implied.
