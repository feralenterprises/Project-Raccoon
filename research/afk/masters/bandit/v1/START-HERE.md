# Bandit master package — start here
AFK-089 v1 | PACKAGE_CANDIDATE_UNVERIFIED | 2026-11-30 Pacific
Feature A6Y3V (Bandit / OSRS companion), dependent C6N2W, B8L5Q, R8N4D. Canonical 05298f3e365cd8b9288b5f0d16294e6f8dceb003; prototype 1210c8cff9dda1e86ca66654bb40eccdc2dbac0e; donor historical eb962df3962eb56b258ee065e50c9ee1d457e479. No release or implementation authorization.

## Decision and scope
All 11 AFK-037–047 receipts reconciled. Retain deterministic Java companion as deferred design, reject tested bundled models and external service dependency. First proposed slice: a single explicit bank-stock question, e.g. "How many Logs do I have in my bank?" plus help, clarification and unsupported/out-of-scope responses. Uses existing shared bank observation, not independent calculation or account data. No new UI, goal persistence, transcript, multi-turn fallback, gameplay action, model or network.
This is an independently reviewable *deferred synthetic slice*, not READY_FOR_IMPLEMENTATION. Core parity and owner signed-in Bank Memory acceptance still pending; PR #15 draft unmergeable; PR #16 production gate excludes Bandit. No integration during parity. Explicit owner authorization and re-pin required before implementation. No gate bypass. Existing AFK-086–088 packages and handoff unchanged.
## Read order
- [SOURCES.md](SOURCES.md) — pinned inputs, rights and reconciliations.
- [DECISIONS.md](DECISIONS.md) — archived approaches, scope and excluded dependencies.
- [IMPLEMENTATION.md](IMPLEMENTATION.md) — exact seams and ordered future work.
- [ACCEPTANCE.md](ACCEPTANCE.md) — red/green expectations, no tests executed.
- [MANIFEST.md](MANIFEST.md) — immutable receipt coverage, limitations and routing.
No KNOWLEDGE.json: no new game mechanics or runtime schema, existing Evidence and ContainerObservation are authoritative; structured acceptance vectors in ACCEPTANCE.md.
## Next action
Solis independent review only. After core acceptance and explicit future approval, isolate bank-stock synthetic test slice on then-current canonical; do not merge prototype wholesale. Native/UI/production work requires later approval, verified rights and whole-distribution gate. No assigned engineer or feature closure.
