# PF-E04-PREP · numeric-only artifact (preparation, not a release)

Assignment: `engineering/queue@ca9931f` (unchanged by `54ae24a`). Base: `fa65defc`, the receipt-only successor of the accepted candidate `1937d52` (PF-L07-R1 PASS, `dev/pathfinder-lab@b6cecf2`).

`bash build-numeric.sh` builds an opt-in, isolated Java 11 artifact, `build/numeric/pathfinder-numeric.jar`. It answers `pathfinder.numeric/1` and nothing else. (PF-E05 later added the opt-in `pathfinder.numeric/2` to the same `Numeric` class; see [ADDENDUM-PF-E05](ADDENDUM-PF-E05.md). The inventory and allowlist are unchanged.) The legacy build (`build.sh`), its jar, its entry points and its tests are unchanged, and the legacy `numeric` command now calls the same `NumericMain.reply` code path. The artifact is not uploaded, not a plugin dependency, and not part of the R02 build.

## Dependency closure

The accepted `Numeric` used six static value checks on `Catalog`, the DS1 catalog model. Shipping `Catalog` would have pulled DS1 engine code into the artifact. Those six methods (`text`, `key`, `unsigned`, `positive`, `object`, `list`) moved verbatim into the new `Values` class. `Catalog` delegates to it, so behaviour and messages are unchanged, and `Numeric` calls `Values` directly. Nothing else in `Numeric` changed.

`build-numeric.sh` compiles only the five sources in [`package/numeric/SOURCES`](../../package/numeric/SOURCES) with an empty classpath and source path. Any reference outside the closure is a compile error. `jdeps` then confirms that the jar depends on `java.base` only.

## Inventory (exactly [`package/numeric/ALLOWLIST`](../../package/numeric/ALLOWLIST))

| Entry | Source | Provenance |
|---|---|---|
| `pf/Json.class` | `src/main/java/pf/Json.java` | Project-authored minimal JSON reader/writer (`edd3e65`), unchanged |
| `pf/Values.class` | `src/main/java/pf/Values.java` | Project-authored. Moved verbatim from `Catalog.java` (`edd3e65`) |
| `pf/XpTable.class` | `src/main/java/pf/XpTable.java` | Project-authored implementation of the standard XP formula (PF-E03 `7429ca3`) |
| `pf/Numeric*.class` (6) | `src/main/java/pf/Numeric.java` | Accepted planner (`1937d52`). Only its helper class reference changed |
| `pf/NumericMain.class` | `src/main/java/pf/NumericMain.java` | New isolated entry point. Same I/O as `pathfinder-engine.jar numeric` |
| `numeric/firemaking-owned-stock.json` | `data/numeric/firemaking-owned-stock.json` | The four approved PF-K03 tuples plus the tinderbox ID (`dev/pathfinder-knowledge@449426b`), SHA-256 `a62d511d…`, unchanged |
| `META-INF/LICENSE` | repository `LICENSE` | Project BSD 2-Clause licence |
| `META-INF/NOTICE` | `package/numeric/NOTICE` | Required attribution: RuneLite and Quest Helper contributors (BSD-2-Clause), by reference to the PF-K03 record |
| `META-INF/MANIFEST.MF` | written by `build-numeric.sh` | `Main-Class: pf.NumericMain` |
| `META-INF/`, `numeric/`, `pf/` | — | Directory entries |

**Excluded and checked.**
- The held DS1 catalog (`catalog.json`) and action model (`action-model.json`);
- `Catalog`, `ActionModel`, `Planner`, `Ledger`, `Interface`, `Snapshot`, `LegacySnapshot` and `Main`;
- fixtures, goldens, SIM-006 replay data, holdout material, test classes and private artifacts.

## Determinism

The archive is written by `zip -X` with fixed UTC timestamps, fixed modes, the manifest first and a C-locale entry order. The Java 11 `jar` tool is avoided here because it stamps `META-INF` with the build time.

On one toolchain the jar digest is reproducible. Class bytes depend on the `javac` build: the hosted Temurin 11.0.33+10 gate prints the authoritative `ARTIFACT.sha256` and per-entry `CONTENTS.sha256`. A local OpenJDK 21 `--release 11` build differs only in the `.class` entries.

## Verification

`bash tools/verify_numeric_package.sh`, run after `build.sh`, with `ACCEPTED_JAR` set to a build of `1937d52` in CI:
1. Closure-only compile and allowlist equality.
2. `jdeps`: `java.base` only.
3. Exclusion scan of the entry names. The LICENSE and NOTICE are present, and the methods file is byte-identical to the approved data.
4. The three public examples match three ways: the artifact output equals `pathfinder-engine.jar numeric` byte for byte, the committed responses, and the output with the `numeric` argument.
5. A usage error and a request over 2,000,000 bytes both exit with code 2, as in the legacy entry point.
6. [`tools/numeric_equivalence.py`](../../tools/numeric_equivalence.py): an engine-authored synthetic corpus of 244 requests is byte-identical against the accepted candidate. The corpus covers every reachability class, the malformed, schema, limit and mode errors, and raw unparsable bodies.

## Open (for review, not decided here)

- Whether `Json`, from the original engine import, is cleared for redistribution beyond this public branch. It is project-authored and already public here, but the coordinator owns the clearance decision. If it isn't cleared, the seam is a replacement JSON codec, and nothing else in the closure changes.
- No native or host integration (PF-N01); bank provenance is the subject of PF-K08 and PF-K09. The artifact accepts only the unchanged `numeric/1` request.
