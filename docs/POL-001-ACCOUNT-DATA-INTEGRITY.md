# POL-001 account data integrity

## Baseline and reproduction

Windows playtest at `11dcef858e3aaae7c99bb54453e509499c10c1eb` was the implementation base. Main was
`0f550725b503b60d942f17ee8c5e5c6619c06a71`, with the same source tree. The engineering queue was
`26e2c227d9db7c6680a44c210a9cd5ae65c40be8`. HOME-001 landed during review. The draft integrates the promoted
Windows playtest head `ece26c1fe9022f1c22e252a008c3cba1b9e79e84` and keeps its signed-out Home and tips.
The toolchain is Temurin 11.0.33+10, Gradle 8.10 and RuneLite 1.13.8.

A headless mount of the baseline PLAY session with the accepted lane inputs at `LOGIN_SCREEN` produced
`Demo A · Offline`, a Scurrius kill count of 12 and the Home card text `12 / 10 kills · demo goal`.
`PlaytestSession.start` and its login-screen transition both selected and published a frozen scenario in PLAY.
The count and target were separate fixture inputs. Logout also republished the selected demo, and discarded client
state readings could still drain from a queued Swing slot. The native tick did not always reread evidence when the
client hash changed without a phase change.

## Shared contract

PLAY is the default. The launcher passes a separate REVIEW mode to the existing isolated, no-login review profile.
The review retains its demo controls. PLAY creates its account view from the verified client binding, through
`LiveObservation`, `LiveFrame` and the existing Central Account Intelligence projection.

- Signed out, waiting for a verified identity, and reconnecting all publish a neutral scope. Personal route factories
  are withheld. Signed-out Home keeps its tips and sign-in prompt. Settings, Pathfinder reference views, Wiki
  Outfitter, Boss Chronicle reference views and Feral Friends reference views can read the empty snapshot. The existing per-source account readiness still applies after login.
- Scope change disposes scoped pages and their subscriptions, resets navigation history, retires Best in Bank offers
  and withdraws account services from old contexts. Chronicle's manual count editor and the existing Pathfinder map
  close with their page. Loot import invalidates its confirmation at the native account boundary.
- The raw phase and identity retire pending observations before Swing applies them. Late saved reads require the
  current account, presentation scope and generation. The next live reading after a transition gets a fresh
  presentation binding. The existing activity feed continues to handle world hops as interruptions to the same login.
- The existing account store restores only the authenticating account. A saved bank keeps its original time and
  historical source. Opening the bank runs the existing stability witness before updating it. The storage format and
  account history remain intact. Unknown skill XP, bank quantities and kill counts stay unknown.
- Home's milestone presentation preserves an eligible count above its target and shows completion. Invalid targets
  and counts carry no progress. Fixture values remain usable in the explicit review.

Home and Settings work can consume `RouteContext.snapshot()` and `RouteContext.preview()`. Personal actions and
services use the view's current scope. The existing Pathfinder activation policy applies. Native composition work on the host or Outfitter should reconcile the shared-file hunks before integration.
Pathfinder C2/C3 (#102 and #103) overlaps the native host, live frame, session or host tests. Best in Bank
retention (#105) overlaps Outfitter. The independent Home and Settings redesigns can use the same account contract.

## Windows acceptance at the draft PR’s exact head

Use the three existing verified owner input ZIPs. Work in a clean checkout of the exact candidate SHA in the PR and verify
it with `git rev-parse HEAD`. Use the existing owner playtest folder and approved RuneLite profiles. Use two game
test accounts with visibly different banks, boss counts or history, ideally one with no TPT history. The same RuneLite
configuration profile for both accounts exercises the account boundary separately from UI preferences.

The quick launcher follows canonical Windows playtest. For pre-promotion qualification of the candidate, set
`JAVA_HOME` to the existing Temurin 11.0.33+10 installation in a Command Prompt in the candidate checkout, extract the
verified review ZIP, and use the normal manual PLAY commands:

```bat
playtest\r02-playtest.cmd prepare
playtest\r02-playtest.cmd play-check --package "C:\Raccoon\Project-Raccoon-R02" --lane-inputs "C:\Raccoon\Project-Raccoon-R02-Lane-Inputs.zip" --art "C:\Raccoon\Project-Raccoon-R02-Art.zip"
playtest\r02-playtest.cmd play --package "C:\Raccoon\Project-Raccoon-R02" --lane-inputs "C:\Raccoon\Project-Raccoon-R02-Lane-Inputs.zip" --art "C:\Raccoon\Project-Raccoon-R02-Art.zip"
```

1. At the login screen, visit every rail destination and open Settings and Account Capture. Expect no demo or past
   account values, no active timer or readiness, and no Scurrius progress. Check Settings changes and expand the
   sidebar to at least 300 px. Open the permitted reference views and check their unavailable personal evidence.
2. Sign in to A. During the load, expect a waiting state until the account's identity is available. Check provider-level
   status in Capture. Before opening the game bank, verify that Bank Memory shows A's saved snapshot and capture
   time, or an unknown bank if A has no history. Open the bank and verify the witnessed update and quantities.
3. Visit Current Activity, Feral Files, Boss Chronicle, Feral Friends, Outfitter and XP Stash. Compare the personal
   values to A's evidence. Open Pathfinder's Full Map or the Chronicle manual count editor if available.
4. Hop worlds, then exercise a temporary connection interruption if practical. Check that waiting/reconnect copy
   replaces live values during the transition, that A returns, and that Feral Files retains one login session.
5. Log out from an open personal view. Revisit the panels and check that dialogs and old personal data are gone.
   Log in to B with the same RuneLite configuration and verify that A's history, bank, loadouts and pet state do
   not appear. Where B has no saved evidence, verify that unknown is distinct from a verified zero.
6. Restart, return to A, and verify saved bank provenance, history, pets and account-specific setups. Open the
   in-game bank again to witness a fresh capture. Repeat Bank Memory navigation with a large bank.
7. Return the tested SHA, outcomes for A → logout → B → restart → A, and any deviation with the account-identifying
   details redacted. Signed-in Windows acceptance is required before promotion.
