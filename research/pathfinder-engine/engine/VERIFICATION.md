# ENGINE-002 verification receipt

Baseline `54ba2a8382476e1dd357ee661ae186c44f16fd7d`. Solis independently verified that handback. The new regression probes ran through the CLI and SIM-006 transport with unchanged request and response schema IDs.

| Change | Red on ENGINE-001 | Green on ENGINE-002 |
|---|---|---|
| Verified member and missing, unknown, or stale world | Bowfa singer was published as READY in each case | CHECKPOINT with a world verification reason in each case. A verified members world restores READY. |
| DS1 Elvarg complete with explicit incomplete start and captain | Finish was published as READY | CONFLICT, no steps and no success forecast. |
| Evidence boundaries | Covered by new controls | Unknown/stale predecessor observations do not prove incompletion. An explicit incomplete ancestor is caught even when the intermediate stage is unknown. The legacy DS1 mapping and conflict-before-completion behavior also pass. |

- 55/55 retained engine assertions, 9/9 structural checks, 11/11 SIM-006 adapter tests under `python -O`, and 56/56 pinned original DS1 reference tests passed.
- The four synthetic fresh fixtures declare their test worlds explicitly. Two existing completion tests now clear synthetic intermediate-stage details before observing only quest completion, so the frames represent an incomplete survey rather than contradictory verified negatives.
- Runtime was Corretto Java 11.0.33.1 with class file major version 55. The corrected executable is 46,740 bytes. Pinned Temurin, native RuneLite, Solis acceptance of this revision, and independent SIM-006 population execution remain open.
- Baseline hashes and red assertions are under `evidence/hardening-*`. For a red rerun, place the two added regression methods from `tools/test_adapter.py` into the ENGINE-001 source layout. Use the ENGINE-001 binary and catalog there, then run `python3 -O tools/test_adapter.py AdapterTests.test_membership_does_not_verify_current_world AdapterTests.test_contradictory_ds1_stages_fail_closed`. Run the complete test file on ENGINE-002 for green.
- The retained benchmark CSVs, example plans and original environment log are ENGINE-001 receipts. The hardening build log identifies the new JAR and catalog hashes.
