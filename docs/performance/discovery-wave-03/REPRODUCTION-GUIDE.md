# Reproduction guide

Use the published discovery branch to access harnesses and its audited playtest source. Work in a disposable checkout. Use repository-pinned Temurin 11.0.33, Gradle 8.10, RuneLite 1.13.8 dependencies and the original verified lane files. Set `RACCOON_PERF_PACKAGE` to extracted Project-Raccoon-R02, `RACCOON_PERF_LANE_ZIP` to R02 Lane Inputs ZIP. The package and lane readers verify inputs. The lane digest is `1f6a821d37705b7c7acdca9d598c2c5e7f74f7462536c9bf0f9039086545cece`. Assets and private data are excluded from the evidence.

```bash
./gradlew r02testClasses hosttestClasses hostPluginClasses
w=docs/performance/discovery-wave-03
prior=docs/performance/discovery-wave-01
out=$(mktemp -d)
classes=$(find build/classes/java build/resources -mindepth 1 -maxdepth 1 -type d | paste -sd:)
python3 "$w/harness/instrument-bank.py" \
  "$(find src/hosttest -name BankNativeLifecycleTests.java)" \
  "$w/harness/NativeResourceProbe.inc" "$out/BankNativeLifecycleTests.java"
javac -cp "$classes" -d "$out" "$prior/harness/RefreshProbe.java" \
  "$w"/harness/{ResourceProbe,PersistenceProbe,IconVariantProbe}.java "$out/BankNativeLifecycleTests.java"
opts=(-Djava.awt.headless=true -XX:ActiveProcessorCount=2 -Xmx768m -cp "$out:$classes")
for mode in retention assets; do
  java "${opts[@]}" ResourceProbe "$RACCOON_PERF_PACKAGE" "$RACCOON_PERF_LANE_ZIP" "$mode"
done
java "${opts[@]}" PersistenceProbe
java "${opts[@]}" com.feralenterprises.raccoon.playtest.r02.runelite.BankNativeLifecycleTests
java "${opts[@]}" com.feralenterprises.raccoon.playtest.r02.runelite.IconVariantProbe
```

The bank runner adds counters to a temporary copy of an existing test and runs it against the declared stub classpath. ResourceProbe fabricates scoped evidence and mounts the real route factories. Ablations are diagnostic only. PersistenceProbe manages its own scratch directory, uses no personal data and deletes its synthetic records. Timings should be reproduced with quiet processes and compared on the same machine.

For startup timings distinguish first call in a fresh process from physically cold disk. Use the [prior JFR procedure](../discovery-wave-01/REPRODUCTION-GUIDE.md) to capture fresh allocation and GC stacks. For signed-in native data follow the [Windows validation plan](WINDOWS-VALIDATION-PLAN.md).
