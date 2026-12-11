# Operation Living Gielinor — Phase III candidate

The Living Current Activity page for TPT in the native RuneLite sidebar: a 38 px rail plus 227 px of content, 265 px in
all. It is opt-in, off by default, and leaves the Phase II reference (`92d5982`) untouched.

## Run

```
# Windows playtest launcher (PlaytestLauncher): add the flag, which passes -Draccoon.livingGielinor=true
<playtest launcher> --living-gielinor
# or any host launch
-Draccoon.livingGielinor=true                 # animated scenery, 12 fps, visible-only
-Draccoon.livingGielinor.motion=still         # static mode: scenery AND the shell's ambient motion stop
```

Without the flag, TPT shows the stock page and rail. The one shared change is that Zulrah becomes a personal boss-goal subject. Inside the page, "Pause scenery motion" toggles the scenery for the
session.

### Lab (development only, never packaged)

```
# genuine assets exported from YOUR local client cache (see cachetool/), else the painted fallback
LAB_UNPINNED=1 LAB_JVM="-Dlab.assets=$HOME/lab-assets" xvfb-run -a research/living-gielinor-phase-iii/lab/run-lab.sh shots OUT
LAB_MAIN=LivingLabPerf LAB_JVM="-Dlab.config=living ..." run-lab.sh perf OUT   # one config per JVM; see LivingLabPerf
run-lab.sh frames OUT                                                          # 96 real-time frames at 12 fps
```

## What the page answers, in order

1. **What am I doing?** The hero names the encounter or activity over a scene of that place, with an honest status
   line such as "Last kill recorded 42s ago", "Kill count read 8s ago", "Banking · clock paused" or "Logged out".
2. **How is this session going?** The "This login" plaque. Session kills come from verified consecutive KC-message
   increments and are kept separate from lifetime KC, which is the game's own count. Duration is shown as "1h 02m" and
   never truncates. Loot and supplies come from the session ledger, drawn as item sprites.
3. **What am I working toward?** The existing objective service. Zulrah is now a personal boss-goal subject, and a goal
   can be created from the page.
4. **Useful context.** The existing drop-odds model gives the chance of at least one rare by now, with the
   collection-log state.

State precedence is:

1. Active engine view.
2. Recent boss evidence (10 min).
3. Paused or banking view.
4. Live idle.

Signed out shows no account values. A demo scope is labelled as simulated and never reads live evidence. No competing
scheduler or detector was added: the page reads the session recorder, official KC, Burrow's engine feed, ObjectiveService
and DropOdds.

## Component map

| Layer | Classes |
|---|---|
| Framework (`ui/r02/living`) | `SceneDriver` (off-EDT composition on one shared worker, bounded queue, generation cancel, 1.6 Mpx `LayerCache`, visible-only clock subscription), `MeshPortrait` (software rasteriser for cache meshes: the client's `ModelData.light` port, game HSL palette, back-to-front translucency, 2x SSAA, frame-locked animation framing), `Diorama` (genuine-asset scene composer: sprite-textured water and bank, layered props with fog, reflection and waterline clip, margin and open-water props through the whole page), `Landscape` (painted fallback when there is no client), `Materials` (stone 9-slice plaques from the game's own frame sprites, stone tabs, rules, meters), `LivingParts`, `LivingType` |
| Page (`panel/activity/living`) | `LivingActivityPanel` (in-place updates; rebuild only when the section set changes; hidden ⇒ no work), `LivingModel` (pure rules), `EncounterEvidence`, `LivingScenes` (cache IDs and recolours), `LivingRail` (native rail sprites) |
| Seams | `EncounterArt` (mesh and sprite requests, NONE by default), `RouteContext.encounterArt()`, `ActivityModelView`, `DropOdds.Result.includedItemIds`, `PageHost.FULL_BLEED`, `AmbientClock.repaintOnTick` |
| Host | `RuneLiteEncounterArt`: allowlisted model, animation and sprite IDs only. Client-thread `loadModelData` → recolour a `shallowCopy` → `light()` → `applyTransformations`, then arrays are detached and handed off. Memoised, with an 8 s deadline. `SpriteManager.getSpriteAsync` |

## Provenance and licensing

- **Shipped art:** none. All game imagery is read at runtime from the player's installed client through RuneLite's
  supported APIs (`Client.loadModelData`, `loadAnimation`, `applyTransformations`, `SpriteManager`, `ItemManager`).
  Nothing from the cache is bundled, and no AI art is used.
- **Assets used:** Zulrah NPC 2042 (model 14408, idle sequence 5070); Zul-Andra shrine pillar, swamp trees, reeds,
  lilies, bubbles, venom pool and lamp; the sacrificial boat; riverside trees and props. Sprites: water 470, mud 444,
  stone frame 821–830, tab 812, and icons. Exact IDs and recolours are in `LivingScenes`.
- **Lab tools:** `lab/` and `cachetool/` are development only. `cachetool/` uses `osrscachereader@1.1.3`
  (BSD-2-Clause) with `osrscachereader-1.1.3-current-revision.patch`, which covers the current revision's int32
  model opcodes and tolerant definition loading. It reads only your own local cache (`root/cache` → your
  `jagexcache/oldschool/LIVE`). Exports (`lab-assets/`) and lab screenshots contain Jagex imagery and must not be
  committed or packaged.

## Package size

CI classpath-lock (ubuntu, Temurin 11.0.33, real RuneLite 1.13.8): the `raccoon-r02-playtest-host.jar` is 5,144,688 bytes for this branch and 4,979,612 bytes for the baseline `test/r02-windows-playtest` (ada9b70). The delta is **+165,076 bytes (+161.2 KiB)**, and the total is 4.91 MiB, under the 10 MiB limit.

## Performance

These are lab measurements, not client measurements: Xvfb, software Java2D, 2 vCPU. Zulrah is on screen at 265 px, with a
5 s warm-up and then a 20 s window. CPU is a percentage of one core.

| Config | Process CPU | EDT CPU | EDT event p95 | EDT queue p95 | Alloc | Scene ticks/20 s |
|---|---|---|---|---|---|---|
| Stock shell, static page (baseline) | 19.5% | 7.3% | 3.9 ms | 1.7 ms | 3.6 MB/s | – |
| Stock shell, reduced motion | 1.2% | 0.4% | 0.05 ms | 0.2 ms | 0.03 MB/s | – |
| Living, animated | 16.6% | 6.7% | 3.0 ms | 0.6 ms | 3.9 MB/s | 201 |
| Living, off-route | 19.0% | 8.0% | 4.0 ms | 1.6 ms | 3.9 MB/s | 0 |
| Living, sidebar hidden | 1.4% | 0.5% | 0.06 ms | 0.3 ms | 0.03 MB/s | 0 |
| Living, static mode (`motion=still`) | 1.5% | 0.5% | 0.07 ms | 0.25 ms | 0.03 MB/s | 0 |

Findings:

- The stock shell's always-on ambient motion (rail pulse, HeaderHero, meters at 30 fps) is the dominant idle cost.
  Production has no reduced-motion setting.
- The Living page costs no more than the stock shell. Its scenery runs at 12 fps on a clipped band, and composition
  happens off the EDT. Scene composes in steady state: 0.
- Hidden and off-route pages do no scenery work. A hidden page does no data work either (it catches up with one refresh
  when shown).
- Static mode takes the whole panel to about 1.5% of a core.

Proposed thresholds for a client-side gate, measured in the live client, are against the matched stock run:

- process CPU ≤ stock + 2 points
- EDT event p95 ≤ 8 ms
- EDT queue p95 ≤ 4 ms
- no steady-state composes
- hidden or off-route: zero scene ticks

## Tests

`livingActivityTests` (32 checks, wired into `check`) covers:

- encounter baseline and verified kills
- session versus lifetime
- duration format
- loot and supplies
- the Zulrah goal
- the 10-minute age-out
- active, banking and idle precedence
- account isolation
- signed-out and demo scopes
- in-place refresh with no rebuild
- no work while hidden, and catch-up on show
- the client-free, deterministic mesh renderer with translucency

`hostTests`, `launcherTests`, `hostStubCheck` and every R02 suite pass locally. `componentTests` (4) and `hardeningTests`
(1) fail identically on the untouched baseline `ada9b70` in this environment (JDK 21, fixture images). CI on the pinned
toolchain is authoritative.

## Live verification

| Item | Status |
|---|---|
| Real RuneLite 1.13.8 compile of `RuneLiteEncounterArt` | Done locally against the user's client jars, and in CI classpath-lock |
| Genuine cache rendering | Verified in the lab from the user's own cache, using the same decode path the host's APIs return |
| In-client run, live Zulrah kill, live KC message, banking and logout transitions | **UNVERIFIED** (no client session available) |
| In-client performance numbers | **BLOCKED** (needs a Windows client run; use the thresholds above) |

## Remaining issues

- Scene, prop and actor placement is tuned at 1x and 2x in the lab. Fractional Windows scaling (125% and 150%) has not
  been seen in the client.
- In the lab, item icons are approximated from inventory models. The host uses ItemManager's genuine images.
- The Zulrah idle loop uses the cache's frame lengths. The other Zulrah forms (magma and tanzanite) are not yet staged.
- No other boss has a full encounter scene yet. Those bosses fall back to the riverside or night scene with honest
  labels.
- Production would benefit from a user-facing reduced-motion setting for the whole shell. The static flag here is the
  candidate's version of it.
