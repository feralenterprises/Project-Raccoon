# NEXT receipt · engine lane

| Field | Value |
|---|---|
| Task | **PF-E04-PREP**: numeric-only packaging preparation (`engineering/queue@ca9931f`, unchanged at `54ae24a`) |
| Lane / branch | Engine (Claude) / `dev/pathfinder-engine` |
| Base | `fa65defc8c1443e3aecb317936a30b9a2568e659`, the receipt-only successor of accepted `1937d52` (PF-L07-R1 PASS `b6cecf2`) |
| **Source candidate** | **`143c6ab4ed8d2603899bb398887c171ed4b1907e`** |
| Hosted gate | [run 47501706584](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47501706584), Temurin-11.0.33+10, `LC_ALL=C`. Every step succeeded in attempt 1, and a rerun (attempt 2) reproduced every digest |
| **Artifact** (hosted Temurin 11, not uploaded) | `pathfinder-numeric.jar`, SHA-256 **`39b5bc115b8454dfdb7940c5c8518b550094c889c9b503e0463ded4ab3154f9e`**, 17 entries |
| Unchanged | Planner algorithm and numeric response semantics; `pathfinder.interface/1`; DS1 catalog `f3f7a1e0…`; action model `d1e43ab3…`; methods data `a62d511d…`; legacy `build.sh`, jar, entry points and all suites; frozen outputs; holdout. No other lanes, R02, main or playtest touched |

## Change (requirement 1: closure and isolated build)

- **Seam.** The accepted `Numeric` depended on the DS1 `Catalog` model only through six static value checks. They moved verbatim to the new `Values` class. `Catalog` delegates to them unchanged, and `Numeric` now references `Values`; that is its only edit.
- **Entry point.** The new `NumericMain` (`Main-Class`) is the isolated `pathfinder.numeric/1` entry point. The legacy `pathfinder-engine.jar numeric` now calls `NumericMain.reply`, so there is a single code path.
- **Opt-in build.** `build-numeric.sh` compiles only `package/numeric/SOURCES` (`Json`, `Values`, `XpTable`, `Numeric`, `NumericMain`) under `--release 11 -Xlint:all -Werror` with an empty classpath, so the compiler proves the closure. The archive is a deterministic zip, and its entries must equal `package/numeric/ALLOWLIST` exactly.
- **Inventory and provenance.** These are in [`engine/contract/numeric/PACKAGING.md`](engine/contract/numeric/PACKAGING.md).
  - Code: the project-authored classes listed above.
  - Data: the four PF-K03 tuples plus the tinderbox ID, unchanged.
  - Licence and attribution: the repository BSD-2 `META-INF/LICENSE` and a `META-INF/NOTICE` attributing RuneLite and Quest Helper contributors (BSD-2-Clause, by reference).
- **Exclusions, scanned on each build.** The held DS1 catalog and action model; the `Catalog`/`ActionModel`/`Planner`/`Ledger`/`Interface`/`Snapshot`/`LegacySnapshot`/`Main` classes; fixtures; SIM-006; holdout; test classes; private artifacts. No JAR was committed.

## Tests actually run (requirements 2–3)

- **Hosted (Temurin 11) and local (OpenJDK 21 `--release 11`):**
  - Engine 55, structural 9, planner 17, ledger 42, PF-01 12, PF-01d interface 21, route 20 and guard;
  - PF-E02 10, PF-E02-R1 14, PF-E03 23, PF-E03-R1 23;
  - catalog and action-model digests; numeric examples; adapter and interface conformance;
  - DS1 reference 56/56 (expected membership red), identical to the recorded log.
- **New `tools/verify_numeric_package.sh` (hosted step and local; [log](engine/pf-e04/verify-numeric-package.log)):**
  - allowlist equality with 17 entries; `jdeps` shows `java.base` only; the exclusion scan passes; LICENSE and NOTICE are present; the methods file is byte-identical;
  - the 3 public examples match the legacy entry point byte for byte, and the committed responses;
  - a usage error and an oversized request both exit with code 2, as in the legacy entry point;
  - a synthetic corpus of 244 requests is byte-identical against **accepted `1937d52`**, built from source in CI. Output SHA-256 is `1e36e49a…`, the same hosted and locally. The corpus covers all eight reachability classes, the MALFORMED, SCHEMA, LIMIT, UNKNOWN_SKILL, UNSUPPORTED_MODE and UNSUPPORTED_TYPE errors, and unparsable bodies.
- **Local only:**
  - the 5 legacy v1 interface examples are byte-identical to `1937d52`;
  - G02 privately, 98/98.
- **Development check, not qualification:** I ran the public PF-L07 scripts (`492340a`) unchanged against the artifact.
  - `score.py`: 3291/3291, and the trace SHA-256 `5a85021a…` equals the Laboratory's published PF-L07-R1 replay hash.
  - Directed: 44/44 probe checks, run through the script's own functions. Its legacy section calls the `interface` command, which the numeric-only artifact intentionally lacks.
- **Digests:**
  - On hosted Temurin 11, every non-class entry matches the local OpenJDK 21 build, including MANIFEST, LICENSE, NOTICE and methods. The class bytes differ by toolchain.
  - Hosted per-entry digests are in the run log, and the local ones are in `engine/pf-e04/CONTENTS.local-openjdk21.sha256`.

## Open, not decided here

- **Clearance of `Json`.** It is project-authored code from the original engine import (`edd3e65`) and already on this public branch. The coordinator should confirm it is cleared for redistribution in an artifact. If it is not, the seam is a replacement codec, and nothing else in the closure changes.
- **Native integration.** None: no PF-N01, R02, UI or host calls. Bank provenance is PF-K08/PF-K09; the artifact accepts unchanged `numeric/1` only.
- **No qualification or promotion claim.** The coordinator's acceptance note remains open: the original private custodian handoff, the rights hold and the release gates.

**HOLD** for independent packaging and equivalence evaluation.
