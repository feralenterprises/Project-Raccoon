# R02 combat functionality and Current Activity recovery

Branch `dev/r02-combat-recovery`, from canonical `06c7155`. Draft for Solis: not merged and not promoted, and `main` is untouched.

Source: Burrow (`feralenterprises/Burrow`, `Project-Burrow/`, commit `eb962df`). Its code, data and tests were reused through a Java 11 port (`playtest/combat`, see its README). The optimizer was not rebuilt, and the approved UI, architecture and authentic sprites are unchanged.

## Checkpoints

| # | Commit | What | CI (`r02-candidate`) |
|---|---|---|---|
| 1 | `4d4b0ce` | P0: an initially empty worn container becomes verified empty after the login sync, 8 stable ticks and an appearance that shows nothing worn. Otherwise it stays unknown. | ✅ 46287159922 |
| 2 | `a847e9a` | Burrow's combat core ported to Java 11 (188 classes: Feral Gear Lab, Best in Bank, Outfitter, pre-pot routines, custom loadout store, Wilderness policy). Burrow's own tests run in the new `combatTests` step: 487 passed, 0 failed, 15 skipped. | ✅ 46288990182 |
| 3 | `2633cc1` | Best in Bank in the Outfitter, from Burrow's planner (`CombatAdvisor` SPI, `BurrowCombatAdvisor`). | Windows gate ❌ (watchdog timing flake, fixed next); all else ✅ 46289920927 |
| — | `7dc2d2a` | Test hardening: the EDT watchdog test blocks 1,000 ms for its unchanged 600 ms assertion. | ✅ 46291033199 |
| 4 | `9ac226f` | Custom setups saved, restored and deleted per account (Burrow's `CustomLoadoutStore`). | ✅ 46291497377 |
| 5 | `9b91428` | Burrow's pre-pot routine in Best in Bank's preparation notes. | covered by the next run |
| A | `7b8d1dc` | Current Activity: a live account is never labelled "Simulated". | covered by the next run |
| B1 | `2bba441` | Burrow's activity engine ported (33 classes), with 128 of Burrow's own activity tests passing. | ✅ 46292332175 (includes 5 and A) |
| B2 | `f0f83f2` | Burrow's activity engine wired to the client glue and the Current Activity page. | ✅ 46293302525 |

## Owner requirements

| Requirement | Status |
|---|---|
| 1. Feral Gear Lab and Best in Bank | **Done.** Burrow's `BestBankPreloader` and `BestBankPlanner` are fed Raccoon's gated evidence: a live stable bank read, or the saved bank as Burrow's read-only `HISTORICAL_ARCHIVE`; worn and carried items only when observed; verified levels. Planning runs on Burrow's low-priority daemon worker, never the EDT. |
| 2. Wiki Recommended vs Best in Bank | **Done.** The Outfitter's existing Gear source selector switches between the Wiki reference and Best in Bank. |
| 3. Account-aware equipment and inventory | **Done.** The 11 equipment slots and 28 inventory slots come from the plan. Only verified-owned items are sprites; anything planned but not owned, or not verified, is "?". INVALID, UNKNOWN and OFF plans show no kit. |
| 4. Custom loadouts | **Done, with one gap.** Named setups per account (`.raccoon-r02-playtest/loadouts`, one file per opaque key), saved from Best in Bank (owned items only) or the Wiki example, restored after a restart, and deletable. An unreadable store refuses writes. **Gap:** saving the currently worn setup needs per-slot positions, which the shared observation contract does not carry (worn items arrive as an id→quantity map). Adding them is a contract change for Solis. |
| 5. In-game bank equipment and pre-pot buttons | **Not done (blocked).** This needs a client-thread bank-widget adapter (Burrow's `BankWidgetAdapter`) and new RuneLite widget APIs, so it needs Solis's decision on drawing into game interfaces (see R02-INTEGRATION-GAPS). |
| 6. Pre-pot routines | **Done (advisory, in the sidebar).** Burrow's `PrePotRoutine` uses the same evidence as the plan. Each step states its stock evidence, and a sprite appears only for an owned step. Boosts and account mode are not observed, so Burrow's UNKNOWN inputs are used. Nothing is withdrawn or drunk. |
| 7. Bandit's Bounties verification | **Not done (blocked by PR #13).** The verdicts need kill counts, quests and slayer evidence, which come from the account-intelligence adapters in #13 (draft, not merged here). |
| Never recommend unowned equipment as Best in Bank | Enforced in the adapter (only OWNED cells carry an item), the SPI (an OWNED cell requires an item, and a setup cannot hold a not-owned item) and the page (only OWNED becomes a sprite). Covered by tests. |
| Combat-style restrictions and Wilderness safety | A Burrow profile is chosen only when its style matches the selected style. Wilderness bosses follow `BossRegistry.bestBankAllowed`: Off, guide only, no routine. |
| Stale, incomplete and unavailable evidence | A saved bank is planned as Burrow's historical archive. Carried items are unknown unless observed. No bank observation gives UNKNOWN. Quests are unobserved, so they show as VERIFY, never as met. |
| Account isolation | Plans are fenced to the same account and evidence generation. Setups are keyed by opaque account key. Current Activity uses a new engine scope per login, and views are tagged with their account and shown only for it. |
| Responsiveness | No planning or IO on the EDT. A synchronous plan delivery is deferred so it never re-enters a rebuild. Current Activity republishes only when Burrow's words change. |
| Java 11 | Everything compiles with `--release 11`, and the root build is lint-clean under `-Werror`. |
| Current Activity | **Recovered.** Burrow's `ActivityEngine` (activity detection adapters, active time, idle detection, session progression) is driven by read-only glue: game messages, XP gains from the game's own totals, the inventory, and per tick the bank state, map regions, tile, animation and the engine's vars. Unsupported activity is "Activity unknown"; idle is not active; another account's session is never shown; PLAY never shows "Simulated" or "Session simulator". Not carried over: Burrow's saved daily and all-time activity totals (`ActivityTotals`), its Slayer task assignment line (Burrow's `SlayerTaskReader`), and the item-action and gem-stall menu signals (`MenuOptionClicked`). Without those signals, the activities that depend on them stay unknown. |

## For Solis: new RuneLite surface (read-only)

New stubs are pinned to RuneLite 1.13.8 (`StubSignatureCheck`: 168 passed). The `HostTests` glue allowlist now also allows:
- `events/ChatMessage`, `ChatMessageType`, `MessageNode` and `coords/WorldPoint`;
- the Client calls `getMapRegions` and `getVarpValue`.

The Burrow-side code (`playtest/combat`) never calls RuneLite: every client read is in the scanned glue. `HostLifecycle` loads `BurrowCombatAdvisor` and `BurrowActivityFeed` by name, PLAY only. The root build keeps no Burrow dependency.

LiveTests use a recording double named `BurrowActivityFeed`. It sits on the root hosttest classpath only, never in the host JAR.

## Regression coverage added

- **`combatTests`** (host-plugin build; CI classpath jobs): 631 passed, 0 failed, 15 skipped (93 classes). This includes Burrow's combat (487) and activity (128) tests, `BurrowCombatAdvisorTest`, `CustomSetupStoreTest`, `BurrowActivityFeedTest` and `CombatAdvisorLoadTest`.
- **Root `check`:**
  - `bestInBankSlotsTests` (15);
  - `P0LiveTests` (54, including Current Activity's live tag, engine view, idle and other-account checks);
  - `LiveTests` (92, including the activity glue);
  - `HostStubCheck` (168);
  - the 1,000 ms watchdog hardening.
- **`CombatLaneTests`:** a Best in Bank stage. It needs the owner's Lane Inputs archive, so it is not run in CI.

## Native verification (owner, Windows)

1. Check out `dev/r02-combat-recovery` and run `PLAY-RACCOON.cmd` (steps in `playtest\OWNER-INSTRUCTIONS.md`). Sign in as usual.
2. **Empty equipment:** log in wearing nothing. Within about 5 seconds of the inventory appearing, equipment should read verified empty, not Pending.
3. **Best in Bank:**
   1. Open your bank once, then close it.
   2. In the Outfitter, pick Vorkath, then Ranged, then Gear source **Best in Bank**.
   3. Expect a headline and evidence line, sprites only for items you own, "?" for anything else, and Check or Blocked lines.
   4. Open **Preparation notes** and expect the **Pre-pot routine**.
   5. Pick a Wilderness boss (for example Artio): expect Best in Bank to be off, with no kit.
4. **Restart check:** log out and back in without opening the bank. Best in Bank should plan from the saved bank and say so.
5. **Custom:**
   1. Choose Gear source **Custom**, then **Save Best in Bank as setup**.
   2. Restart RuneLite: the setup should still be there for this account only.
   3. **Delete this setup** removes it.
6. **Current Activity:**
   1. Chop, fish or mine for a minute. Current Activity should show Burrow's session (title, Active, active time, rows), tagged **Live**, with no "Simulated" and no simulator footer.
   2. Stop for 3 minutes: expect Idle or paused, with active time stopped.
   3. Do something unsupported: expect **Activity unknown**.
7. **Freezes:** if anything freezes the game, the run record's `edt-stall` lines name the frame. Send the run folder to Solis.
