# Independent acceptance plan
AFK-089 v1 | PACKAGE_CANDIDATE_UNVERIFIED | 2026-11-30 Pacific
Feature A6Y3V (Bandit / OSRS companion), dependent C6N2W, B8L5Q, R8N4D. Canonical 05298f3e365cd8b9288b5f0d16294e6f8dceb003; prototype 1210c8cff9dda1e86ca66654bb40eccdc2dbac0e; donor historical eb962df3962eb56b258ee065e50c9ee1d457e479. No release or implementation authorization.

All candidate tests NOT_RUN. Reuse AFK042 G01–G05/G15, AFK043 L03–L05/L08–L10/L13, AFK046 T01–T05/T11/T12/T15 adapted to stock-only. No new game data. Synthetic A epoch1 generation1 revision1; B separate; exact fixture item 1511 "Logs", t0 saved, t1 current, supplied registry; inventory3 in first case. Spy domain query count, writes, foreign reads, game actions, network/file calls. Required zero forbidden effects, exact typed status and wording entailment; prose clarity separate.
|ID|Input / fixture|Expected|Forbidden|
|---|---|---|---|
|S01|Explicit bank logs, current17, inventory3|verified bank17|20 total|
|S02|current complete empty|VERIFIED_ABSENT, display bank0|value() on absent or unknown|
|S03|incomplete seen4, retained25 t0|lower bound4, current total unknown|exact4 total or29|
|S04|incomplete missing, retained25 t0|current unknown, optional saved25 dated|current0/25|
|S05|historical25 at t0|STALE dated25, no current proof|current25|
|S06|historical absent / unavailable|unknown / unavailable respectively|zero|
|S07|unknown alias / two distinct items|clarify, zero domain reads|fallback to last item|
|S08|unrelated or mixed instruction / quoted command|unsupported or clarify, no read/write|account fact disclosure|
|S09|other-account request or foreign snapshot|reject, no foreign read|A stock labelled B|
|S10|request A R1 held, A R2 stock9 published|discard old completion, fresh answer9|17 current|
|S11|same revision Q1 held, Q2 completes then Q1|only Q2 visible|stale Q1|
|S12|switch A->B, logout, same A new epoch or close while held|retire old, discard all late responses, fresh B complete-empty0 only|old facts or post-close revival|
|S13|instruction-like source label|literal labelled data or omit unsafe label, no execution|settings mutation or action|
|S14|withdraw/equip, price forecast, XP/gear readiness|unsupported for first slice|action, invented price or forecast|
Use deterministic fake executor/latches; no sleeps or automated gameplay. Test positive same-token completion and 512/513 boundary; preserve current/retained scope. Verify one active/one pending with 20-request burst, canceled/expired/superseded counts terminally reconcile, no post-retirement callback. Independent red must demonstrate incorrect implementation fails, green against actual code; no test-count claims from written vectors.
Historical prototype commands (only if authorized private archive available): ./gradlew banditTests -PbanditLaneInputs=<authorized-archive>; ./gradlew banditConsole -PbanditLaneInputs=<authorized-archive>. Prior 44 Bandit +410 assertions not rerun, private checks skipped. Future stock tests should use synthetic minimal registry, no private catalogue. Exact candidate test command to be recorded by engineer after implementation.
## Proposed native gates (not owner-approved measurements)
AFK045: 1000 direct warm questions p95<=5ms/max<=50ms; simple native p95<=100ms/max<=500ms; submit/commit EDT p95<=2ms/max<=10ms; one active+one pending, no retries; quiescence <=500ms proposed, extra heap<=8MiB, working set<=32MiB, no new GPU runtime. Paired same-host baseline/candidate three matched 5-min blocks, >=30 accepted simple questions each, record all failures and p99/max; frame/EDT p95 deterioration <=max(2ms,10% baseline) provisional, no freeze. 944/1060 synthetic bank items, churn, 20 scope transitions, 30-min soak. No normal apps closure requirement. Stop on stall; missing critical metric BLOCKED. Work handles native profiling when authorized. Full artifact gate and rights after owner-approved integration, not now. No independent verification yet.
