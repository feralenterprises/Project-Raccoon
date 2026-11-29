# Burrow combat core — Java 11 port for Raccoon R02

**Source:** `feralenterprises/Burrow`, `Project-Burrow/`, commit `eb962df3962eb56b258ee065e50c9ee1d457e479`.

**Licence:** the Feral Gear Lab BSD 2-Clause licence and third-party notices ship unchanged in
`src/main/resources/META-INF/feral-gear-lab/`.

## What is here

| Path | Contents |
|---|---|
| `src/main/java` | 221 Burrow classes plus `gg.feral.burrow.Java11Compat`, translated from Java 17 to Java 11 (see below). |
| `src/main/resources` | The data those classes load: Feral Gear Lab wiki game data and monsters, status immunities, Outfitter master loadouts and item requirements, intelligence catalogs, strategy loadouts, encounter protection and Ironman replacements. |
| `src/test/java` | 104 of Burrow's own regression test sources (89 test classes), translated the same way, plus Raccoon's adapter tests. Their assertions are unchanged. |
| `src/test/shim` | An offline JUnit 5 subset (annotations, `Assertions`, `@TempDir`, `@Timeout`) and `BurrowTestRunner`. Using it means Raccoon's locked classpath gains no new dependency. |
| `test-classes.txt` | The test classes the runner executes. |
| `tools/` | The translation and selection scripts and the closure list, kept as the record of how the port was made. |

The class set is the dependency closure of these Burrow entry points:

- `FeralGearLabBestBank`, `BestBankPlanner` and `BestBankPreloader`;
- `Outfitter`;
- `PrePotPlanner` and `PrePotRoutine`;
- `CustomLoadoutStore`;
- `WildernessBestInBankPolicy`;
- `WikiStrategyLoadouts`;
- Current Activity: `core.activity.ActivityEngine`, `Activities` (its adapters) and `CurrentActivityText` (R02 Current
  Activity recovery; Burrow's activity detection, active time, idle detection and session progression).

These are Feral Gear Lab and Best in Bank, the wiki and Best in Bank loadouts, custom loadouts, pre-pot routines and Wilderness safety. Burrow's UI and RuneLite plugin layers are not part of it.

The port depends on Gson, Guava, `javax.inject` and a few RuneLite types: `gameval.ItemID`, `gameval.VarbitID`, the deprecated `api.ItemID`, `Prayer`, `ItemVariationMapping` and `ItemMapping`. RuneLite provides all of them at runtime. It therefore builds only in `playtest/host-plugin`, against the locked RuneLite 1.13.8 client. Raccoon's root build stays dependency-free.

## How the translation works

`tools/down11.py` translates mechanically, using a lexer that respects strings, characters and comments:

- **Records** become `final` classes (and `static` when nested). The canonical constructor folds in compact-constructor bodies. Accessors, `equals`, `hashCode` and `toString` are generated only where the record does not define them. Record semantics are kept: `Double.compare` and `Float.compare` for floating-point components, `Objects.equals` for references, and the `Name[a=…, b=…]` string form.
- **Arrow switch statements** become classic `case:` blocks. A `break` is added only where an arm can complete normally.
- **Switch expressions** become `Java11Compat.on(selector, s -> { switch (s) { … return …; } })`. The selector is passed in rather than captured. An exhaustive enum switch gets the `IncompatibleClassChangeError` default that javac itself generates. A switch whose `int` arms feed a `double` target uses `onDouble`, matching Java's numeric promotion.
- **Multi-label `case A, B:`** becomes `case A: case B:`.
- **`Stream.toList()`** becomes an unmodifiable list collector that allows nulls, as `toList()` does.
- **`sealed`, `non-sealed` and `permits`** are removed.

`tools/manual11.py` and `tools/manualtest11.py` apply the remaining hand conversions, each of which must match exactly once:

- pattern-matching `instanceof` becomes a test followed by a cast;
- text blocks become ordinary literals, using Java's exact text-block algorithm;
- `HexFormat` (Java 17) becomes an equivalent hex loop;
- `String.formatted` (Java 15) becomes `String.format`.

The result compiles with `--release 11`, so every API call is checked against the Java 11 library.

## Evidence

All 92 test classes in `test-classes.txt` pass against the translated core: **626 passed, 0 failed, 15 skipped**
(Burrow combat 487, Burrow Current Activity 128, Raccoon adapter and store 11). The skipped tests are the ones marked
`@Disabled` in Burrow itself. Two Burrow activity tests are not ported: one drives Burrow's own UI, one its boss-trip
recorder, neither of which is in the closure.

```
./gradlew -p playtest/host-plugin combatTests
```

CI runs this in the classpath-lock job (Ubuntu and Windows), on the real locked RuneLite client classpath.

## Regenerating

1. Copy the classes listed in `tools/closure-classes.json` from Burrow `eb962df` into a fresh tree.
2. Run `tools/down11.py`, then `tools/manual11.py <tree>`; for the Current Activity classes, `tools/manual11_activity.py
   <tree>` and then `tools/instanceof11.py` (statement-scoped pattern-matching `instanceof`).
3. Diff the result against `src/main/java`.

`tools/select_tests.py` recomputes the portable test set. A test qualifies when every Burrow class it uses is either in the closure or is itself a portable test, and it uses no Mockito and no RuneLite types outside the list above.
