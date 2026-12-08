# GOALS-001 personal goals acceptance

## Evidence and consumers

Open **Feral Files → Objectives → Create personal goal**. Choose a metric, target and duration. **This login** ties the goal to the login the session recorder opened. **Across logins** persists progress for the signed-in account. World hops keep the same login. Goals can overlap and each starts from its own baseline.

| Metric | Producer |
| --- | --- |
| Sunken treasure | The Ræun chest observation requires the chest interaction, matching Thieving XP and a corroborating carried-item gain. Bank or inventory holdings do not count. |
| Prison of Ræun laps | The existing Ræun activity tracker supplies completed laps. Starting a lap or seeing an unmatched timing message yields no credit. |
| Sarachnis, Scurrius and Vorkath kills | The session recorder accepts consecutive native game-chat kill-count increases for registry-backed bosses. The first witnessed count establishes a baseline. Combat engagement, loot-only signals and historical lifetime counts supply no goal credit. |
| Skill XP gained | Accepted native XP deltas in the selected skill accumulate from the login recorder. Restored account XP totals supply no incremental credit. |
| Skill level | Exact verified account XP is compared with the selected level’s XP threshold. A goal for a level already reached can complete at creation. |

Feral Files owns goal management. Current Activity shows up to three relevant objectives and links to the journal. Contextual creation uses the same form and provider. In a finished login’s details, the journal links to objectives created for that login. All goal counters retain verified overshoot.

Home reads the account-scoped goal summary, prioritizes an active goal that matches Current Activity and links to the exact journal record. The shared summary includes verified progress, remaining quantity, fraction, state, evidence time, relevant activities and completion date. `verifiedCompletions(since)` is an idempotent achievement read model keyed by objective ID. A recorded personal goal is eligible for the weekly spotlight when the existing Home selection has no verified accomplishment to show.

The existing OBJ-001 service and checksummed account storage own these goals. The reader accepts the previous objective schema. It writes a new version when personal goals are present so earlier clients preserve the newer file as read-only. The session archive format stays compatible. A terminal login record can supply the last increment after restoration when the live report did not reach the sidebar before sign-out. Missing evidence preserves the last verified result.

Generic logs, other resource acquisitions, non-Ræun courses, boss counts outside the supported registry selection, collection log, pets, achievements, quests, Slayer tasks, diaries and efficiency goals need qualified producers or a metric contract. Current Activity can display relevant boss and skill goals only for activities the live detector recognizes. The legacy Burrow activity goal held an immediate activity target. GOALS-001 reuses the existing Raccoon port’s verified producers and OBJ-001 account book for multi-login custody.

## Signed-in Windows acceptance

Fetch `polish/goals-001-session-objectives` in a separate clean checkout. Run `git rev-parse HEAD` and compare it with the draft PR head. Follow [the candidate developer launch commands](ACT-02-LIVE-ACCEPTANCE.md#launch-the-candidate-on-windows) with the approved private inputs.

1. Sign in and open Feral Files. Create **Sunken treasure** with a small **Across logins** target while already carrying some. Confirm the existing stack adds no credit. Verify an invalid target such as zero is rejected.
2. In Current Activity during Prison of Ræun, use the contextual shortcut to create a second goal for **Ræun laps**, scoped to **This login**. Check both goals in Current Activity and use each journal link to open its exact record.
3. Open a reward chest and complete a lap. Compare the game’s reward quantity and lap receipt with both panels. Reopening panels and moving existing treasure between the bank and inventory should leave the totals stable.
4. Pause the treasure goal, collect another corroborated reward, resume, and collect again. Verify only the gain during the active period advances progress. Edit an active target and confirm its verified count stays accurate.
5. Hop worlds and continue in Ræun. Confirm both goals retain their login scope and progress. Log out before reaching the lap target. The journal should hide goals while signed out.
6. Exit RuneLite fully, relaunch the same candidate and sign back into the original account. Confirm the treasure goal resumes with the verified total and the prior login’s lap goal reads **Login ended · incomplete**. Verify it also appears in that login’s journal details.
7. Reach the treasure target. If the last reward crosses the target, verify the display keeps the actual quantity and marks the goal complete once. Confirm the historical completion date and evidence. Check that Home links to an active goal and shows the same verified count. Reopen the panel and repeat the restart.
8. If a second account is available, sign in to it and confirm its own objective list. Return to the original account and check its history. Compare standard and expanded widths and exercise Compact and Extra Large text.
9. Record the exact test SHA, the game-observed deltas, screenshots and any discrepancy. The automated test harness checks the Home summary and verified achievement output over the same evidence checkpoints.

The screenshot fixtures use a synthetic account and demonstrate Swing layout. Signed-in Windows evidence and owner approval are required before promotion.
