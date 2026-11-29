# BANDIT-001 — Solis handoff

Bandit is a Java 11 question-and-answer prototype on `dev/r02-bandit-001` from `cdd1348`. It accepts a shared account snapshot and data already used by the panels. The developer console runs on existing Demo A/B data and can switch accounts while retaining independent goals and preferences.

```sh
./gradlew banditConsole -PbanditLaneInputs=/path/to/Project-Raccoon-R02-Lane-Inputs.zip
./gradlew banditTests -PbanditLaneInputs=/path/to/Project-Raccoon-R02-Lane-Inputs.zip
```

Try “Can I do Dragon Slayer II?”, “My goal is Bowfa”, “What's next?”, “Can I train Firemaking with my bank?”, “Can I reach level 70?”, “Am I ready for Vorkath?”, and “How many Logs do I have?”. Use `/account B` and repeat the questions. The console consumes the supplied checksum-verified Lane Inputs. The engine itself accepts data the host has already loaded.

## Reasoning and reuse

| Source | Bandit uses |
| --- | --- |
| Account Memory | Scoped snapshots, per-container quantities, skill levels and exact XP. Missing evidence remains unknown. A complete current bank can verify absence, while partial stock can only establish a lower bound. |
| Pathfinder | Existing quest catalogue, dependencies and Bow of Faerdhinen milestone model. The engine walks supplied quest dependencies, checks observed prerequisites and ranks listed skill gaps by levels remaining. A banked-supplies preference changes the first action it explains. Level gap ranks are not time or cost estimates. |
| Outfitter and Best in Bank | Checks the approved default reference kit against witnessed stock by item ID. An optional `GearAssessment` consumes readiness from a caller-provided Best in Bank result after account, epoch, generation, revision and encounter match. A kit stock check alone leaves access and readiness open. |
| XP Stash | Calls the existing calculator using the complete current bank, level-eligible default methods and available secondary ingredients. A target-level forecast also needs verified exact XP unless the current level already meets it. |
| Boss Chronicle, Feral Files, Current Activity, Feral Friends | Reads official count keys, archive availability and records, activity mode and pet collection evidence. Replay, saved and unseen observations are identified in the answer. |

Burrow's [SpoonsTipService](https://github.com/feralenterprises/Burrow/blob/eb962df3962eb56b258ee065e50c9ee1d457e479/Project-Burrow/src/main/java/gg/feral/burrow/experience/SpoonsTipService.java) separates evidence, recommendation selection, and account-specific preference state. Its [SuggestionEngine](https://github.com/feralenterprises/Burrow/blob/eb962df3962eb56b258ee065e50c9ee1d457e479/Project-Burrow/src/main/java/gg/feral/burrow/pathfinder/SuggestionEngine.java) keeps requirements met, unmet and unknown separate. [PathfinderAccountTruth](https://github.com/feralenterprises/Burrow/blob/eb962df3962eb56b258ee065e50c9ee1d457e479/Project-Burrow/src/main/java/gg/feral/burrow/pathfinder/PathfinderAccountTruth.java) validates identity, session and freshness before answering ownership questions. Bandit applies those patterns through Raccoon's existing data and Java 11 types. Spoons' Java 17 selector, tip calendar, account store, and donor catalogues stay with Burrow.

## Integration and limits

- Mount after P0 acceptance. Bind one Bandit session to the current account scope and generation. Run questions sequentially on a dedicated worker with a bounded pending slot, then post results to Swing only if the scope, revision and request are still current. Dispose on account or host binding change. The prototype has no client calls, network, model, gameplay actions or runtime dependencies.
- Supply already-loaded panel catalogues and same-revision planner evidence. Save the goal key and preference through approved account settings. Restore from the trusted per-account partition. Follow-up context belongs to the current session. Console preferences survive account switches within one run.
- The English parser covers a bounded set of intents and approved names. It cannot answer arbitrary game questions, price or time forecasts, or certify requirements outside supplied coverage. At this baseline Outfitter has a reference kit and no wired account-verified Best in Bank result. The prototype includes a typed handoff with synthetic regressions for ready, blocked, stale and foreign assessments.
- Native gameplay timing, integrated planner publication, approved persistent settings and the integrated package size remain acceptance work. The prototype does not change the active P0 host, account capture or panel rendering.

## Verification

On Temurin 11.0.33 and Gradle 8.10, 44 Bandit checks and 410 existing XP Stash, P0, host, signature and R02 contract assertions passed. Private frozen-review-package checks were skipped. Console smoke test confirmed the Demo A goal survived switching to B and back, with no goal carried into B. The 1,000-question warm harness measured 0.494 ms p95 and 9.584 ms maximum. These are offline engine timings.

The native playtest host JAR built against the locked RuneLite 1.13.8 compile dependencies and measured 1,046,222 bytes (26,333 bytes above the canonical host baseline). SHA-256 `0e399ec41602cb3ccc54a11da5293868aa2128f59fb7a3e59768bb3ec3b60fd6`. The console and private input ZIP are outside the host JAR.
