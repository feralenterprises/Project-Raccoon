# Bank Memory integration candidate

This candidate integrates the original [PR #92](https://github.com/feralenterprises/Project-Raccoon/pull/92) commits through `681e9167d3cdfcddc655e311b112d543888eca6d` with Windows playtest `095348b27daaa56fcdde5569394c38c8a86aa898`. The engineering queue was checked at `7560e16d22b9444bf74390b48a4785a36b2fbd07`. PR #92 remains the category review. The candidate branch retains its ancestry and adds this integration receipt. The overlap review included the open Objectives, ACT-01, ACT-02, Settings, and Chronicle work. Those branches and the shared producers are outside this integration.

| Priority | Implementation verified |
| --- | --- |
| Categories and filters | PR #92 uses the same rules for captured and restored data. The exact-ID groups cover spell runes, cannon pieces, maces and Herblore vials. Recipe ingredients and native inventory-action evidence feed the existing categories. The default view and Clear cover the full bank. Other still exposes uncategorized entries. |
| Quantities, valuation and saved evidence | The P0 live capture gate, shared Account Store and existing Bank Memory model remain the authorities. Exact quantities are available in List and item detail, even when compact tiles abbreviate them. The estimate uses available RuneLite guide prices and shows partial coverage. A saved bank restores the original counts and time. Prices are session observations, so a fresh restore can be unpriced until RuneLite supplies prices. A partial read cannot replace a complete capture or assert current ownership. |
| Large-bank navigation | The base contains [STABILITY-001](https://github.com/feralenterprises/Project-Raccoon/pull/31), which bounds mounted item components in Grid and List, and the PAR-01 watchdog at `5cc80ee`. The current quantity-variant sprite renderer and callback reuse remain in the playtest path. The [PAR-06 proactive cache](https://github.com/feralenterprises/Project-Raccoon/pull/12) passes its isolated tests. Its ID-only renderer is still staged because Bank Memory uses quantity-dependent sprite variants. Signed-in freeze acceptance remains open. |

## Executed verification

| Check | Result |
| --- | --- |
| Frozen Bank Memory lane | 57/57, with the checksum-verified Lane Inputs and frozen review. |
| Retained bank and store restart | 28/28. Captured and Saved agreed on categories, names and quantities. The restored capture retained its original time and historical semantics. |
| All-route offscreen Bank Navigation | Passed with all 14 actual route registrations and 944 and 1,060 synthetic items. Grid mounted at most 44 item components and List at most 28. |
| 1,400-item Bank Performance Regression body | 22/22 at 2×. Sliced repaints took 30–39 ms. Cold category switches took up to 50 ms and warm switches up to 42 ms. The slowest measured interaction, Settings, took 68 ms. A scratch runner entered the existing test body directly. |
| Root Gradle 8.10 `check -x bankPerformanceTests` | Passed on Temurin 11.0.33+10, 43 tasks executed. R02 contracts 239/239, capture 28/28, account cache 30/30, bank header 54/54, P0 live 54/54, host 427/427, live doubles 140/140, isolated icon cache 27/27. Optional foundation, sprite-source and private-art gates were skipped. |
| Pinned native host compile | Passed against 49/49 SHA-256-matched RuneLite 1.13.8 runtime dependencies. |

The full performance runner's shadow-parity prelude remained incomplete locally. The headless navigation and performance measurements use synthetic accounts. Local heavyweight-canvas testing was blocked by the X server's inability to open a display socket. Prior Windows mixed-canvas results are available in PR #31.

## Windows RuneLite acceptance

After the candidate is cleared for signed-in testing, use the pinned candidate developer launch path described in [ACT-02 live acceptance](ACT-02-LIVE-ACCEPTANCE.md). In a clean checkout of `recovery/solis/bank-memory-integration`, compare `git rev-parse HEAD` with the published candidate head. Use the existing approved private inputs. Run `playtest\r02-playtest.cmd prepare` and `play-check`, then `play` when preflight reports READY. That document contains the complete commands. The owner quick launcher continues to validate the canonical Windows playtest branch.

1. Open the in-game bank and wait for **Captured**. In Supplies check cosmic, astral and air runes. In Gear check a mace and any available cannon pieces. In Materials check empty and filled vials and relevant Herblore ingredients. Find a reusable mould or another uncategorized item in Other. Apply Gear and a query, then use Clear. Search the full bank by both item name and exact ID.
2. Compare a large stack against the in-game bank in both Grid and List and open its detail. Compare exact count, per-item guide price, extended stack estimate and priced-type coverage. Move a small amount and reopen the game bank to confirm that a stable reread updates the count and capture time. Confirm missing prices remain visibly unpriced.
3. Fully exit and reopen the same account before opening the game bank. Confirm **Saved**, the previous last-verified time and the same counts and categories. Open the game bank for a fresh capture. Try a hop or a second account and check that one account's rows are never shown for the other.
4. At the usual Windows scale and at 150%, scroll a large bank to the end in both views. Repeat Bank Memory → Quests & Diaries, Settings and Feral Files while cold and warm. Use Back and verify controls respond, gameplay inputs still work, and a long quantity fits at the normal sidebar width. If the sidebar stalls, record the route, scale, time, current filter and whether game input continued. If possible, leave the client open for five seconds and collect `host/watchdog-events.log` and `host/events.log` from the latest play run. The [owner instructions](../playtest/OWNER-INSTRUCTIONS.md) list the run directory.
