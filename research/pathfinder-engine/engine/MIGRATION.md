# Migration and verification

## Exact foundations

- FERAL-PF-ARCH-001 research handback ZIP SHA-256 `26e768afc7f9e22f4b95bb9827c2d226c39e433f4ba01138b7c1e603029dc8f5`. Verified the enclosed manifest. Reused typed action, projection, scope and independent replay decisions. [Research handback](https://chatgpt.com/library?file_id=libfile_c7c21b8f65788191823f8025b49d8864&account_id=personal).
- Consolidated historical research pack SHA-256 `09a28da112f8b5945d207dd1405309ca4823e8b2a5ca25416e50c5d56099c1f0`. Verified all 36 payload hashes. Preserved W01–W09 and FL-SIM-005 at their prior identities. [Historical research pack](https://chatgpt.com/library?file_id=libfile_ea6b9edc45348191a93f9dfc5fc2e6ec&account_id=personal).
- Research B corrected CP04 `6f807d1d1ab4d8dd80cd88337073f4d4f8dd918b`, recovered outer SHA-256 `8163d9bf024b13b4cbed5fd133ea56eb24e545a2e208ab670f4d212fe6289233`. Reused findings and translated malformed-fact, duplicate, circular-route and unsupported-evidence controls. [CP04 handoff](https://chatgpt.com/library?file_id=libfile_195054e2e8948191823f0a70289803ef&account_id=personal).
- Claude DS1 `research/pathfinder-ds1-001@3099aceb2f3b4899b53f5f58ac6c0e00cf0b0b67`. All 25 locally recovered source, fixture and contract blobs were verified. Exact original catalog SHA-256 `cb87e150099e89105fcf85882da4a0b362fc08b531005a84508ce13a646e00e4`. [Pinned DS1 source](https://github.com/feralenterprises/Project-Raccoon/tree/3099aceb2f3b4899b53f5f58ac6c0e00cf0b0b67/research/pathfinder-ds1).

## DS1 behavior and changes

| Seam | Preserved or intentionally changed |
|---|---|
| Quest selection and reward benefits | Imported the 32 enabling-quest rows, QP threshold and stage rewards. Fixed XP, coins and item rewards can satisfy later predicates. Quest macros and their fixed grants remain one-shot. Guide milestones and combat suggestions do not become hard quest gates. Selectable lamps and automatic allocation are deferred. |
| Route selection | Ship, shield, Melzar, Oracle, Wormbrain, captain, fight and turn-in are actions. Both Wormbrain routes, priced market buys, eligible gathering, crafting and shop routes are producers. Supplemental skill recipes are authored input rows. Existing issued route preferences where their IDs map and eligibility is known are carried forward. |
| Eligibility defect | The same `MembershipGuard` rejected Claude's original selection of `opt:plank-members-spawn` with explicit preference and unknown membership. The new solver filters by verified permission before player preference. Green chooses the legal sawmill route. Known membership selects the preferred member spawn and stale membership withdraws it. The original test remains separate and red by design. |
| Ownership and world scope | Explicit combined holdings from bank, inventory and equipment. Complete bank alone does not prove account-wide absence. Current world can disallow members-only actions even when account membership is verified. Stale GP, price, XP, ownership or quest completion does not authorize readiness. Stale QP is deliberately stricter than original UNK-04. |
| Historical progress | Observed consumed stages suppress their supply producers. Legacy current completed quest entries can establish a QP lower bound within the reviewed catalog. Unsupported or unobserved fields stay visible as reasons. Bank Memory, native diary, sprite and donor behavior remain outside the runnable prototype. |
| Funding and resource order | Exact route inputs debit before outputs. Prices are snapshot evidence. Quest reward income can cover later expenses. The direct coin-spawn method is main-only here, requires confirmed access and returns only the next exact shortfall. Stronghold cash requires verified all-unclaimed state and access. Full funding stops earning advice. |
| Bowfa | Same solver selects tradable inactive market acquisition for an eligible funded main, or a seed/shard and self/elf recipe for an eligible member. Quest chain and eight SOTE skill gates are represented as milestone actions. Corrupted, recolored and inactive variants supported explicitly for ownership. The Saeldor variant does not satisfy it. |

## Retained and translated safeguards

Original 56/56 tests passed at the exact reference. The untouched suite is in `reference/Ds1Tests.java`. It runs against Claude's engine rather than forcing incompatible response shapes onto the new one. The new engine's tests exercise the migrated behaviors rather than reusing old assertion counts. The reference runner refuses mismatched Git blobs and verifies the preserved suite. Run it with the path to the pinned `research/pathfinder-ds1` directory.

The original and new planners were compared on four enriched fresh accounts, an empty-observation account and the membership counterexample. Enrichment declares inventory/equipment coverage, starting tool access and synthetic test quotes explicitly. Base fixtures remain separate. The new engine projected all four enriched DS1 routes and completed all four controlled synthetic replays. See `evidence/reference.log` and `evidence/engine-tests.log`. Plans can differ because of ordered affordability, inventory recipes, distinct quest rewards and scoped uncertainty. Replay turns count task actions and are different from the original model's larger macros.

The test-side interpreter verifies gate quantities, cost and reward identity, one-time awards, batch scaling and underflow. Controlled success is provided to that interpreter. A separate unsuccessful Gauntlet test confirms the attempted drop does not add a seed. This validation checks mechanics in the modeled scope and does not establish native outcomes or calibrated player behavior.

## Limits for independent review

- Remaining quest preparation is coarse-grained. The first quest macro requires the observer to confirm readiness, supplies and startability. Numeric estimates in generic training, combat, time and shard batches are research assumptions. No probability or market rate is promised. A future curator should replace manual checkpoints with per-action skills/items as evidence becomes available.
- Goal selection covers DS1 finish and Bowfa ownership. Bowfa wield requirements, charging, detailed SOTE tasks, ranged attack supplies in Wormbrain's combat checkpoint, precise boosts, and full account-specific training are separate follow-ups.
- UIM and GIM special storage/trading differences remain unspecified in the legacy bridge. Both fall back to unknown mode rather than enabling main-only trading. No native world, skill, stage or wallet readers are wired. Observation authority decides freshness before sending a frame.
- Runtime is Corretto Java 11.0.33.1 here. Pinned Temurin toolchain, native RuneLite, production integration, rights clearance, final distribution size and owner acceptance remain open. The source and catalog are a private review handback.

## ENGINE-003 addendum

ENGINE-002 rows above stay as written. ENGINE-003 adds plan/2 readiness/feasibility, progression-derived incompleteness and `pf.Ledger`. One assertion migration (partial-container route gap now read from `feasibility`) is recorded in [ENGINE-003.md](ENGINE-003.md). Catalog, weights, bounds and the legacy bridge are unchanged.
