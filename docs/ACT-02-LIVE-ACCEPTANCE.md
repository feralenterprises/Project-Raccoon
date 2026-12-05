# ACT-02 live acceptance

Test the exact head listed on the integration pull request. Keep the ordinary playtest checkout on its usual branch. Use a separate clean checkout of the published candidate branch, with the GitHub remote fetched and the normal private inputs in `%USERPROFILE%\RaccoonPlaytest\inputs`.

## Launch the candidate on Windows

Close RuneLite and the Burrow developer client. The Jagex Launcher can stay open. Use a regular Windows account. From PowerShell in the candidate checkout:

```powershell
git rev-parse HEAD
$env:JAVA_HOME = Join-Path $env:USERPROFILE 'RaccoonPlaytest\jdk\jdk-11.0.33+10'
$inputs = Join-Path $env:USERPROFILE 'RaccoonPlaytest\inputs'
$review = Join-Path $inputs 'Project-Raccoon-R02'
$lanes = Join-Path $inputs 'Project-Raccoon-R02-Lane-Inputs.zip'
$art = Join-Path $inputs 'Project-Raccoon-R02-Art.zip'
.\playtest\r02-playtest.cmd prepare
.\playtest\r02-playtest.cmd play-check --package "$review" --lane-inputs "$lanes" --art "$art"
```

Compare the printed SHA to the integration PR. If preflight reports `RESULT: READY`, run:

```powershell
.\playtest\r02-playtest.cmd play --package "$review" --lane-inputs "$lanes" --art "$art"
```

Use RuneLite’s **Jagex Accounts** button if sign-in is needed. The standard `PLAY-RACCOON.cmd` checks the canonical playtest branch. The developer launcher above checks the candidate’s GitHub provenance, toolchain, build and private inputs without changing the canonical branch.

## Run the course

| Case | What to compare |
| --- | --- |
| High intensity | Record starting Agility and Thieving XP. Run a high-intensity lap. Compare the game’s lap message against both Current Activity lap counts, the displayed lap time and the attributed XP. |
| Low intensity | Run a low-intensity lap through an in-course loading screen. Confirm the pending obstacle completes, and that the loading transition adds no unfinished lap. |
| Mixed | Play your usual two idle routes and the rest actively. Note the starting click, the game’s automatic completion and XP for each idle route. Check that normal movement never becomes a hands-free share. The fast and slow obstacle rows report matched click-to-XP time. |
| Chest | Record the game’s Thieving XP and inventory before and after opening a chest. Confirm Current Activity reports the exact Sunken treasure increase once. Banking, picking up unrelated items, and opening a chest without witnessed treasure must never create a reward count. |
| Interruptions | Separately bank, start a course obstacle and hop, and leave the course idle. Confirm unfinished laps and pending evidence stay with their original course. Run another lap on the same login and check the new course totals after expiry. |
| Save and restart | End the session, exit RuneLite and reopen the same signed-in account. Open the saved Prison of Ræun record from Home and Feral Files. Compare lap count, active time, attributed Agility and Thieving XP, reward quantity and source with Current Activity’s final readings. The login record covers all observed XP. |
| Layout | At 225, 263 and 280 px, check the cave, wisps, text wrapping, sidebar and navigation at normal and large bold text. Open Data details. Hide the panel and check that ambient motion stops until it is shown again. |

Capture the game messages and before/after values along with the candidate SHA. For unmatched XP, capture the last observed object ID, the amount and the sequence of click, animation, loading, and XP. For a missing reward, capture the item name and quantity, any source message, and the order of the Thieving XP and inventory changes. Keep account identifiers and private inputs out of public receipts.

Owner acceptance requires the actual client evidence for all three route patterns and the restart. Current implementation leaves hands-free percentages, automatic XP without a verified pairing, coins, marks, and unavailable value estimates unresolved. Record those observations explicitly when reviewing the candidate.
