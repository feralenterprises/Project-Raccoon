# PF-N01-B — producer qualification checkpoint

**Bounded fallback completed; native producer wiring/admission BLOCKED.** This pass follows engineering/queue at 7560e16d22b9444bf74390b48a4785a36b2fbd07. It preserves accepted adapter 28129693fc770d5a92d865eb3762cbe27a30a2d3 and engine 96f3919c1443e4b0f304d54ac2a474c973d204ec. There is no new engine, bank store, game observer, Admission issuer, production startup wiring or accepted live plan.

## Ownership decision before edits

Native base: 081248cd649eba9eb91c4335b3eba34b9c01736f. Refreshed canonical: 095348b27daaa56fcdde5569394c38c8a86aa898. BankCapture, AccountStore, LiveObservation, LiveSnapshots and LiveDispatch blobs are identical at those two heads; no canonical merge is needed for this bounded probe. The observer fragment is pinned to current canonical separately.

Open producer diffs inspected: #78 Spindel, #60 Chronicle/account calibration, #96 Objectives, #92 Bank, #93 Friends, #65 historical bank controls, and new #98 XP Stash. #85–90 are retained ACT-02 component history already integrated through #91, not missing producer changes.

| Required seam | Actual ownership / conflict | Result |
|---|---|---|
| R02PlaytestPlugin.observe / readLive / offerBank / raw GameState and item definitions | Activity integration / Solis, open #78 edits the same class; current ACT-02 acceptance work retains this seam | No edits without coordinated producer scope |
| HostLifecycle publication consumer, raw retirement and store shutdown | Host/publication owner; #96 Claude edits this class; #65 retains older edits | No startup/lifecycle changes in this pass |
| FixtureSnapshot, account-mode projection, NativeAccountIntelligence / observer | Work/Chronicle owner, open #60 | Do not change current mode semantics or mint capture-time mode from current mode |
| BankCapture.Accepted and AccountStore.Saved/format/parse | Existing central bank/store producer lineage, no distinct overlap in reviewed open diffs | Context preservation here alone cannot collect the missing facts; safe producer-owned interface still needs the protected collector/publication paths above |
| Bank classification #92, Friends #93, XP Stash #98 | Downstream consumers | No changes; not substitutes for exact item-form provenance |

The approved dispatch explicitly requires an executable qualification harness and precise BLOCKED paths when overlap or authority is unresolved. This is that checkpoint, not a substitute for the missing producer implementation. Only research/pathfinder-native files changed; the coordinator queue and other lane branches remain untouched.

## Implemented

- ProducerBoundaryAudit: opt-in read-only diagnostics over the actual accepted FixtureDispatcher object, LiveSnapshots output, BankCapture.Accepted and existing same-key AccountStore cache. Identifies timestamp/lineage matches and missing guarantees. It never emits NativeEvidenceAdapter.Admission; its reported gaps prevent admission even when cells look timely. Matching maps/source labels are not authentication.
- ProducerQualificationTests: actual BankCapture/AccountStore/LiveSnapshots/FixtureDispatcher/LiveDispatch execution; native observer method bodies are extracted unchanged from the pinned project source and compiled with small author-owned host doubles.
- Source manifest: 46 exact Git blob identities, including current project producer classes, the accepted native source/test closure, and accepted numeric source/resources/license/notice. No remote data is fetched implicitly by the runner.
- Opt-in Python 3 verifier, separate from existing verify.sh and plugin build. Existing adapter isolation and independent lab expectations are unchanged.

## What actually passed

Temurin 11.0.33+10, release 11, UTF-8, -Xlint:all -Werror, Windows headless. One completed verification run:

| Test / boundary | Executed result |
|---|---|
| Exact source identities | 46/46 Git blobs matched before compilation |
| Accepted adapter author suite | 214 assertions / 33 isolated planner requests; original 82/27 retained; R1 section 19; FixtureDispatcher 7/7; LiveDispatch 2/2; engine threshold metadata 99/99 |
| Existing BankCaptureTests | 28 passed, 0 failed |
| New producer boundary suite | 61 assertions passed; admission correctly remains BLOCKED |
| Numeric test closure | Exactly 17 allowlisted JAR entries; jdeps java.base only |
| Extracted observe/read/items bodies | Unchanged fragment SHA-256 e6dd2bd1108ea499dd6793198319ea2c6e6afd4d9da2feef217e06ebd6dbb05e |

The 7/7, 2/2 and 99/99 figures are sub-results of 214, not extra assertions. The new suite includes 6 accepted-publication setup assertions; 61 is not a count of 61 independent gameplay scenarios.

### Demonstrated source behavior

- Direct inventory read and same-account event-copy produce the same source/time shape; foreign event data is withheld. Missing is unavailable; an already-qualified settled-empty flag yields current empty. **The native widget/tick predicate that establishes that flag was not executed**; it remains an integration/native obligation.
- Verified zero Firemaking XP survives projection. Skill/inventory timestamps can be checked against an explicit test horizon; this is not a newly approved production TTL. An expired/future time is refused by the diagnostic check. toBuilder can restamp unchanged source data, so a new revision/time is not independent freshness evidence.
- A free ordinary-world double and a free PVP-world double both become membersWorld=false. That flag cannot issue ordinary-world eligibility. Base LiveSnapshots has no qualified mode; the optional shared intelligence projection may supply current mode, but that does not prove the mode at an earlier bank capture.
- BankCapture requires stable distinct ticks; partial/identity-changed reads retain prior capture; close/reopen refreshes time only after a new witness; logout reset clears capture; verified empty requires three distinct witnesses.
- The accepted bank is published HISTORICAL with its original instant. Exact same-account capture values can be matched; a foreign bank is omitted by the actual observer method.
- Actual disk serialization/reopen preserves quantities and bank.at; another key has no foreign bank. Legacy format has no bank.world or bank.mode. The audit reports missing capture context and does not make a bank witness from a current eligible world.
- Unknown synthetic item ID100001 stays an exact unknown ID, never a guessed noted alias or verified absence. Minimal doubles do not test live ItemComposition note/placeholder mappings.
- Actual FixtureDispatcher checks repeated/old objects, generation change, A→B→A, signed-out publication and retirement. Actual LiveDispatch preserves slots around raw HOPPING/LOADING, while its ClientPhase alone collapses those states. Existing adapter raw-invalidation regression remains required; no production hookup is claimed.
- The unchanged adapter refuses a real producer-shaped snapshot without an Admission. No positive planning admission was fabricated.

### Packaging limitation

The source and entry closure are pinned to the accepted numeric engine. The portable Python ZIP test transport has SHA-256 d121efeb14b877f5a053b11ceab772e6c84f41b9ba4f602e05f7f634d564eed6. It is **not** the accepted Info-ZIP artifact 717e19afce9105d71cc37d20be2b1362c386e25c84588e307a879319552c090c. This pass does not claim to have reproduced that artifact byte-for-byte; the prior independent lab reproduction remains authoritative. Neither JAR is published by this pass. No arithmetic or data file was edited.

## Reproduction

With a read-only checkout containing all pinned objects, Python 3 and Temurin 11.0.33+10:

```powershell
$env:JAVA_HOME = '<Temurin-11.0.33+10>'
python research/pathfinder-native/producer/verify.py --repository '<checkout>'
```

For an offline materialized source tree, pass --pinned-root '<tree>'; every path must match sources.json's Git blob SHA. The local GitHub clone attempt failed DNS in this environment, so the executed run used exact GitHub-connector source copies, independently hash-checked before compilation. Test output stays in a fresh scratch directory. The script starts only test Java subprocesses, never RuneLite.

## Smallest next coordinated implementation seam

Coordinator should clear the existing Activity/host and Chronicle owners for one read-only provenance change before PF-N01-B resumes implementation:

1. At actual client capture, preserve authenticated run/binding and before/after identity, full eligible-world classification, observed current mode and its source time, inventory read path plus original source observation identity/time, and cache-backed exact item forms. Do not attach those facts by parsing a source label.
2. Carry that qualification with the accepted BankCapture into the existing AccountStore record/version and restore path; legacy records remain visible bank history but cannot issue a qualified planning witness. Preserve original time and fail closed on absent context. No second store.
3. Consume the exact accepted publication at the existing host seam on both new and same scope, and retire the adapter on raw signout/hop/account/shutdown before late callbacks. Preserve the existing dispatcher/raw-boundary requirements and independent lab's frozen 18/19 mismatch. No live-authority claim until actual wiring is exercised.

Those are the existing dispatch's producer obligations, not newly approved shared-path edits. The coordinator must resolve owners/path scope; no feature PR or production integration is opened here.

## Native evidence checklist — pending

| Read-only native observation | Required visible / recorded evidence |
|---|---|
| First usable signed-in publication | Actual authenticated binding, ordinary-world/mode evidence, per-source times; no plan from login placeholders |
| Direct, event-copy, settled-empty inventory | Read path and original source time retained; real settled-grid/tick checks; empty distinct from unknown |
| Open bank / failed read / partial / reopen | Exact accepted capture, original time and context; failed read never refreshes accepted provenance |
| Same account restore / legacy record | Trusted custody/context survives restart; legacy unqualified history omitted from planner, not erased from Bank Memory |
| Hop, signout, A→B→A, late response | Raw retirement occurs before queued work; no stale plan, cross-account stock or response revival |
| Exact relevant normal/noted/placeholder forms | Cache witness maps only the observed exact IDs; unknown forms remain unknown; no inferred ownership |
| Small Firemaking target and clock/expiry | Existing accepted numeric engine; live stock vs historical estimates honestly labeled; no historical “confirmed shortage/completion”; expire/rollback/renewal behavior matches independent gate |

No signed-in client, native pixels, private account data, full R02 suite, full RuneLite signature gate, seven-example replay or private holdout was executed in this pass. Live admission stays BLOCKED/INDETERMINATE; PF-L06 and rights restrictions remain. **HOLD after this bounded handback.**
