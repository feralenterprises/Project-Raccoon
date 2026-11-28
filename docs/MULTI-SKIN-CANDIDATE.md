# Multi-skin, self-contained candidate (`dev/r02-skins`)

## Status
- **Branch:** an isolated development branch built on the canonical playtest commit `bf22e99`.
- **Review:** it is **not reviewed and not promoted**.
- **Untouched:** `main` and `test/r02-windows-playtest`.

## What changed
1. **Skins.** The skin engine is data-only (`ui/r02/skin`).
   - **Classic Burrow** is the approved R02 look. It is the default and is pixel-identical to the approved values, because every colour resolves to its approved value.
   - **Ashen Burrow** is a second built-in skin.
   - Skins can be switched under **Settings → Appearance → Skin**. The switch is immediate and is saved.
   - Switching rebuilds no page, changes no layout, and resets no navigation, data or account state.
   - Community skins are data-only packages that fall back to Classic Burrow. See [SKINS.md](SKINS.md) and [skin-template/](skin-template/).
2. **Built-in art.** 85 cleared images are committed: the Construction Kit art plus verified derivatives.
   - Authentic OSRS art comes from RuneLite at runtime.
   - 70 approved images still pending provenance are not committed and not discarded. They are listed in [ASSET-PROVENANCE.json](ASSET-PROVENANCE.json).
   - The private art pack is now optional. It only fills in those 70.
3. **No private ZIP for normal use.**
   - **Reference catalogs ship in `src/r02/resources/raccoon/r02/reference`**, in folders by licence:
     - `project/`
     - `osrs-wiki/`: CC BY-NC-SA 3.0, with `LICENSE.txt` and `SOURCES.txt` (URLs and revision ids).
     - `banked-experience/`: BSD 2-Clause.
     - `empty/`: placeholders that hold no data.
   - **Every destination loads without inputs.**
   - **Before a live reading the panel is signed out**, and every destination shows its unavailable state.
   - **Demo A/B is never available in a normal install.**
   - **PLAY needs no private ZIP.** The no-login review (the offline simulator) still uses the private review and lane inputs, and stays development-only.
   - **Attribution** is under **Settings → About & credits** and in `reference/NOTICE.txt`.

## Tests
| Suite | Result |
|---|---|
| `skinTests` | 64/64 with the development inputs (`-Pr02Review`, `-Pr02LaneInputs`); 57 plus 6 skipped without them |
| `selfContainedTests` | 22/22, with no inputs |
| Lane suites (Activity, Account, Bank, Bounties, Capture, Files, Friends, Home, Combat, Pathfinder, Progression, Quests, Settings, Tools, XP Stash) | All unchanged and green with the private inputs |
| ContractTests | 227/227 with the package |
| HostTests, LiveTests, LauncherTests, Route, Hardening, Adaptive, Component | Same results as the baseline |

**HostTests contract change.** "No inputs" now means "built-in reference", not "no lane is called". This is deliberate.

## Open items for the reviewer and owner
- **Pending-provenance art.** Without the optional pack, four rail icons (Home, Files, Bank, Chronicle) show their monogram, and portraits are absent. No creation record was found for these icons.
- **Classic Burrow contrast.** The approved primary button text measures 3.88:1. This is reported, not changed, because it is the approved design. Ashen Burrow passes 4.5:1 everywhere it is checked.
- **Demo wording.** Some lane copy still says "demo", "simulated" or "offline preview" in a normal install (Settings reset buttons, Current Activity "Simulated", footers). There is no data behind it, but the wording should follow the production mode.
- **Duplicated images.** The presentation extract (1.76 MB) embeds cleared images as base64 that also ship as PNGs. It can be reduced by referencing art by hash.
- **Plugin Hub.** Compatibility, in particular with the CC BY-NC-SA data, must be verified before any public release.
