# Regroup PR96 review reproduction

Tested source: candidate `fa17eabf2c8a33ecd799f5e8680277fcd431878e`; unchanged canonical dependencies `095348b27daaa56fcdde5569394c38c8a86aa898`. Source list: source-manifest.json. No source edits, stand-in account store, private inputs or live client. Author ObjectiveTests and independent RegroupReviewProbe are compiled as separate main classes against the actual selected source closure.

Runtime/compiler: Temurin 11.0.33+10, release11, Windows, headless. Initial Java17 tooling exploration was replaced by a full selected-source Java11 compilation before these executions. Two early launch attempts with an unquoted PowerShell -D property did not execute either test; corrected command quotes the property. Full Gradle, host assembly, client event production and pixel-level visual acceptance were not executed.

Commands after staging:
```powershell
$reviewSources = Get-ChildItem -Path $OutputDirectory/src -Recurse -Filter *.java | ForEach-Object FullName
& "$JavaHome/bin/javac.exe" --release 11 -encoding UTF-8 -d "$OutputDirectory/classes" $reviewSources
& "$JavaHome/bin/java.exe" '-Djava.awt.headless=true' -cp "$OutputDirectory/classes" com.feralenterprises.raccoon.playtest.r02.objective.ObjectiveTests
& "$JavaHome/bin/java.exe" '-Djava.awt.headless=true' -cp "$OutputDirectory/classes" com.feralenterprises.raccoon.playtest.r02.objective.RegroupReviewProbe $OutputDirectory
```

The sibling REPRODUCE.ps1 stages the manifest source bytes using read-only git show from a checkout containing both pinned commits. It creates only its chosen output directory and does not fetch, switch, reset, merge or edit the checkout.

## Actual output

First author invocation (exit1):
```text
FAIL changes wait until loaded
FAIL verified XP is the baseline
FAIL hop keeps the book
FAIL restart restores all three
OBJ-001 objectives: 99/103 checks passed
```

Second author invocation, unchanged sources (exit0):
```text
OBJ-001 objectives: 103/103 checks passed
```

The first lifecycle test assumes disk load cannot finish between distinct invokeAndWait calls. When it does, its supposed rejected create succeeds, shifting objective order/count and cascading three assertions. This is a test scheduling flaw; it is not evidence four independent production behaviors always fail.

Independent probe (exit0; exit status means the probe completed, **not** acceptance):
```text
pause-overlap: credited=1 xp=1000; paused interval 100..200, record starts 50 and lasts 600
unequal-current-timestamps: held=200; bank100@T, inventory100@T+60, conservative non-overlap bound100
before-signout: creates=true,true in-memory=2
after-signout: persisted=1; expected both accepted objectives=2
```

The save probe holds the real account worker with a CountDownLatch, accepts two creates, signs out before releasing the worker, then waits for queued work and EDT callbacks. The second accepted mutation is not persisted because binding clears the dirty old-account book. This is deterministic at the tested boundary, not an injected write error.

The pause probe uses a course record beginning before and spanning the paused interval. The ledger admits all XP by checking only the start. The owner's checklist expectation of no paused-lap credit is not satisfied for a session already running before pause. No fractional attribution is inferred.

**Holdings limit:** the synthetic all-CURRENT unequal-time input returns200, but canonical LiveSnapshots publishes the bank HISTORICAL. The direct helper vector is not established as reachable from live producer. It identifies a validation/precondition concern, not a demonstrated native double-count.

Probe inputs are invented fixture accounts and temporary files. No personal account data, game actions or production startup wiring is included.
