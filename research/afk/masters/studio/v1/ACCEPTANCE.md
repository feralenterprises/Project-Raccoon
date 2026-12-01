# Independent acceptance — deferred layout admission
AFK-090 v1 | PACKAGE_CANDIDATE_UNVERIFIED | 2026-11-30 Pacific
Feature S4G8L (Studio), related R8N4D (assets/release). Canonical 05298f3e365cd8b9288b5f0d16294e6f8dceb003; donor historical eb962df3962eb56b258ee065e50c9ee1d457e479. Deferred standalone editor; no runtime activation or implementation approval.

Prior AFK049/050 Node observations are historical baseline; all proposed green checks NOT_RUN. Work from exact R04 archive disposable copy, no master mutations. Load data/engine.js, js/engine.js, js/state.js and js/pro.js per AFK050 harness (Node v22.16.0, window=global, stub only unused DOM/storage). Synthetic blank Classic Burrow project. Compare independent expected table with actual buildPackage problems, parse and skin import. Use real Blob ZIP and JSON manifest roundtrip. Test exact shape and prior project state, not just thrown error.
|ID|Home layout payload|Expected|
|---|---|---|
|V01|{}|Valid /1|
|V02|order:[home-other,home-next]|Valid /2; remaining baseline order appended|
|V03|spaceAbove:{home-other:12}|Valid /2; exact spacing|
|V04|order:[home-footer]|Refuse|
|V05|hidden:[home-profile-action] or [home-next]|Refuse both|
|V06|spaceAbove:{home-footer:12}|Refuse; AFK049 red|
|V07|spaceAbove:{home-other:25}|Refuse; AFK049 red|
|V08|spaceAbove:{home-other:1.5}|Refuse; AFK049 red|
|V09|order:[home-next,home-next]|Refuse; AFK049 red|
|V10|spaceAbove:{home-other:0} or :24|Valid bounds|
|V11|spacing negative, string, null, unknown key, malformed shape|Refuse per actual archived native field rules; verify null/optional semantics directly before finalizing|
|V12|unrecognized route or route field; malformed order/hidden|Refuse per actual native field rules|
|V13|protected spacing project JSON and ZIP skin import|Reject before committing; last valid project and undo history unchanged; AFK050 R12/R13 red|
|V14|valid project serialize/parse; valid /1 and /2 skin ZIP + JSON import/re-export|Equivalent supported manifest; committed history not restored across projects|
|V15|unsupported project /2 and skin /3|Refuse|
|V16|PR-032_rough_timber reference-only style, missing asset, rail-home replacement|Valid reference no duplicate PNG; reject missing and locked replacement; AFK051 prior assertions|
Do not claim general skin validation from Home subset. Additional routes from existing catalog only as needed. Re-run 51 grammar checks using actual tests/values.test.js (AFK048), check approved.js and embedded HTML hashes unchanged. Prior project state checks require same object identity/values where relevant and no new storage write on invalid import. Preserve original format compatibility and UI export errors.
## Browser/native gates
Work in approved Windows browser, actual save/export/reopen, valid and invalid inputs; DOM node identity and bound values unchanged, profile footer action still functions. Synthetic reordering only, reset returns approved baseline, no new shipped design. Preview content225/rail38 => shell263, shell280 => content242; test actual widths separately, no cropped text/controls/art. Use local approved originals; no browser run here. Native SkinCheck only if exact archived engine recovered and separately approved; original R03 patch not applied. Full current ArtPack hashes and rights required before distribution. Archived skin payload limit 2,000,000 B, 80 files, 524288 B/image, max side1024; production whole artifact limit separate. PR-032 archived asset 160x160, 20172 B SHA256 ca9f1e985729b635b4e7d6a39017da120f67d60c9dcd1cdb984824e3199bc135, exact opposite edges equal; visual/native still unverified. No independent acceptance.
Separate future state isolation test R14/R15 and Paste U01–U08 remain linked in sources; do not merge them into layout slice or count as passed. If fresh browser timing cannot reproduce, mark NOT_REPRODUCED, stop speculative fix.
