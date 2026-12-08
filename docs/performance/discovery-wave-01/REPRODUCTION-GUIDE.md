# Reproduction guide

Use the discovery branch, which inherits the audited playtest commit. The report, scripts and raw text receipts live under this directory. Java sources are diagnostic programs and deliberately sit outside the production Gradle source sets. Use the pinned Temurin 11.0.33 / Gradle 8.10, the 1.13.8 client dependencies, and private pinned frozen package and lane ZIP already used for Project Raccoon. The lane ZIP SHA-256 is `1f6a821d37705b7c7acdca9d598c2c5e7f74f7462536c9bf0f9039086545cece`; the verification APIs check it and the frozen package. Use synthetic data only.

From repository root on Linux, set `RACCOON_PERF_PACKAGE` to the extracted Project-Raccoon-R02 directory and `RACCOON_PERF_LANE_ZIP` to the original Lane Inputs ZIP. Use authorized cached dependencies for the native modules.

```bash
./gradlew r02testClasses
wave=docs/performance/discovery-wave-01
out=$(mktemp -d)
cp_root=build/classes/java/main:build/classes/java/r02:build/resources/r02:build/classes/java/r02test
javac -cp "$cp_root" -d "$out" "$wave"/harness/{RefreshProbe,PathfinderProbe,SnapshotBench,BankBench}.java
for mode in counts lean without-chronicle; do
  java -Djava.awt.headless=true -XX:ActiveProcessorCount=2 -Xmx768m -cp "$out:$cp_root" RefreshProbe "$RACCOON_PERF_PACKAGE" "$RACCOON_PERF_LANE_ZIP" "$mode"
done
java -Djava.awt.headless=true -Xmx512m -cp "$out:$cp_root" com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.PathfinderProbe "$RACCOON_PERF_LANE_ZIP"
java -XX:ActiveProcessorCount=2 -Xmx512m -cp "$out:$cp_root" SnapshotBench
java -Djava.awt.headless=true -XX:ActiveProcessorCount=2 -Xmx768m -cp "$out:$cp_root" com.feralenterprises.raccoon.playtest.r02.panel.bank.BankBench

java -Djava.awt.headless=true -XX:ActiveProcessorCount=2 -Xmx768m   "-XX:StartFlightRecording=settings=profile,filename=$out/refresh.jfr,dumponexit=true"   -cp "$out:$cp_root" RefreshProbe "$RACCOON_PERF_PACKAGE" "$RACCOON_PERF_LANE_ZIP" lean
jfr print --json --stack-depth 32   --events jdk.ExecutionSample,jdk.ObjectAllocationInNewTLAB,jdk.ObjectAllocationOutsideTLAB,jdk.JavaMonitorWait   "$out/refresh.jfr" > "$out/events.json"
python3 "$wave/harness/summarize_jfr.py" "$out/events.json"
```

For combat probes, build `./gradlew -p playtest/host-plugin jar combatTestClasses` and resolve the pinned client runtime with `./gradlew -p playtest/host-plugin playtestClasspath`. Set `RACCOON_NATIVE_CP` to the absolute resolved runtime JARs joined with `:` on Linux. The Gradle task writes JAR paths as the third field after digest and coordinate.

```bash
native=playtest/host-plugin/build
cp_combat="$native/classes/java/main:$native/resources/main:$native/classes/java/combatTest:$native/resources/combatTest:$RACCOON_NATIVE_CP"
javac -cp "$cp_combat" -d "$out" "$wave"/harness/{AdvisorProbe,BankPlannerProbe,PreloadProbe}.java
for probe in AdvisorProbe BankPlannerProbe PreloadProbe; do
  java -Djava.awt.headless=true -XX:ActiveProcessorCount=2 -Xmx768m -cp "$out:$cp_combat" "com.feralenterprises.raccoon.playtest.r02.combat.$probe"
done
./gradlew -p playtest/account-observation observationTests historyReplaceTests observationStressSelfTest
./gradlew -p playtest/account-observation observationStress -PstressScale=1
```

Expected evidence is structural and relational. Equivalent snapshots while Home alone is shown yield no structural work. Mounting all routes increases per-publication work. Leaving Boss Chronicle unmounted reduces it. Same-account reconnect remains on Bank Memory and a different account goes Home. After disposal, fixture/UI listeners are zero. The held store experiment releases admitted writes and exits. Native tests may vary in measured time. Use JFR stack categories to identify hot work, allocation APIs for per-operation bytes and an actual native session for completed paints or retained heap.

The frozen pack, user records and binary JFR are excluded. The raw logs contain synthetic timing and count evidence. Native scripts, keyboard focus, menus and typical long-session workloads are specified in the [Windows validation plan](WINDOWS-VALIDATION-PLAN.md).
