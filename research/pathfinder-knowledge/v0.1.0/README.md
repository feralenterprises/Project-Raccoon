# PF-K01 · Knowledge intake v0.1.0

Assigned lane: ChatGPT Work knowledge engineering · `dev/pathfinder-knowledge` · recovery from PF-PREP commit `4bad89ddd70b7cb8de7a7e4b174505732c603521`. State: source recovery and validation complete for the published subset. Numeric integration is frozen pending independent Dragon Slayer I qualification.

The original knowledge handback is `PF-KNOWLEDGE-001-v0.1.0.zip`, SHA-256 `26a0ab439c3b8a9e8ac3e09e88880046ac8f085af0f0026520b781fa6a92c880`. It was delivered as a hashed archive without standalone Git history. The five files in [RECOVERED-SHA256SUMS.txt](RECOVERED-SHA256SUMS.txt) retain their original bytes, including the validator, all compatibility probes, compatibility report and original outputs. The separate [publication inventory](PUBLICATION.md) identifies the original files retained privately.

The recovered intake has 251 action records: 74 Firemaking, 115 Herblore, 49 Construction and 13 Thieving. The intake is candidate knowledge outside the plugin build. The first numeric milestone is owned-stock Firemaking, contingent on DS1 qualification and the engine and host contracts. The [compatibility report](COMPATIBILITY.md) preserves the original findings against the shipped PF-01 binary, from commit `8517ff0b1a3a4f6db839954ba2758ce35a89461c`. That probe baseline predates PF-01d.

- **Amount-bearing goals.** Carry an explicit skill, target amount and validated threshold. PF-01's plain goal predicate completed at 1 XP.
- **Fractional XP.** Coordinate the units of awards, thresholds, receipts and caps. Keep nominal reward tenths exact until the contract changes together.
- **Observation precision.** Establish the precision of native observations and retain bounds and uncertainty through eligibility and receipt validation.
- **Shared resources.** Account for containers, noted items, transfers, local access and reusable tools. Reserve stock jointly across competing routes and reconcile actual item and coin changes through receipts.

## Reproduce the recovery

From this directory, validate the recovered GitHub payload with:

```sh
sha256sum -c RECOVERED-SHA256SUMS.txt
```

For the full private intake checks, use an authorized copy of the immutable source archive. Check its ZIP digest and extract it to a private working directory outside Git, then run the following inside the extracted directory:

```sh
sha256sum -c SHA256SUMS.txt
python3 -B -O tools/validate.py
python3 -B -O tools/probe_engine.py /absolute/private/path/to/pathfinder-engine.jar
```

The probe requires the pinned PF-01 JAR with SHA-256 `0e9b4ff4ef226ab88fedcf71e85497470c3773106d48bb9c9cbd7faeb80babc8`. The optional validator flag `--verify-source-bytes` fetches Wiki revisions for hash verification in memory. The private-run commands use authorized inputs outside this repository. No build or workflow changes are needed.

## Import verification

All 15 original handback manifest entries matched. Python 3.12.16 ran the intake validator in optimized mode and verified 251 records, 284 resources and 192 source pins. The 11 isolated compatibility probes reran on the pinned PF-01 binary with OpenJDK 21.0.13.1. Their JSON output matched the original evidence byte for byte. The historical validation output also records the producer's previous source re-fetch. These results do not qualify the numeric contract or the independent DS1 outcomes.
