# Engine import record (PF-E02)

Owner directive of 2026-12-03 (`engineering/PATHFINDER.md` at `engineering/queue@985616d`): Pathfinder engine development is GitHub-first on `dev/pathfinder-engine`. This directory holds the engine history that previously travelled as private git bundles. It was imported once and is non-destructive. Nothing outside `research/pathfinder-engine/engine/` changed.

## Method

Each original commit was replayed in order on top of `dev/pathfinder-engine@4bad89ddd70b7cb8de7a7e4b174505732c603521` (= `dev/pf-prep-001`). Its original tree went under this prefix with the excluded files below removed, and the original author, author date and message were kept. Every imported commit carries `Original-Commit`, `Original-Tree` and `Import-Excluded-Files` trailers. The head tree is blob-identical to PF-01d `91b2dcc` minus the excluded files, and no excluded blob is reachable from this branch. Source: the PF-01d bundle (`pf01d-engine.bundle`, SHA-256 `70e0831b28d9e1d879ebc34e8a4328a3eadf9932232a65b61faa2cb5a940af5c`), itself descended from the verified ENGINE-003 and PF-01 bundles.

| Original | Imported | Subject |
|---|---|---|
| `54ba2a8382476e1dd357ee661ae186c44f16fd7d` | `edd3e65a33e698bb9a4ed0366fde4e21e9dd7bfc` | ENGINE-001 isolated account-aware engine |
| `870a5ae1c436abf509d1df330609e3fde03553bc` | `1e86bc4277976a25698765dd8d2c4a7b46289c65` | ENGINE-002 hardening |
| `5fe981606e02b96bf702272ec961be0be3d688b8` | `ea00c1aaf3d4a3575189ed332d711d9720a18218` | ENGINE-003 readiness vs feasibility |
| `2ea74e854026e0a2bbce6c5ebf872f7e18798965` | `d9cedf0aa311fe58a5060610f19e3dbf1a20cfe8` | ENGINE-003 observed-outcome ledger |
| `4dc0c8778f90cc2aad9e394f3d15fab3eb9f2807` | `604f8f6f97c5a51363e96a062758a36cf8db671b` | ENGINE-003 mutation regressions |
| `c166175b6de41bffe1b4a25d9e009daa402d9e52` | `1d905d96644afee8846f3b62d29c05b1af69fa45` | ENGINE-003 handback |
| `9f46bce0626d2d2f2094499f33d9ccfc5ae9d60d` | `8de598631aa0584502dfe0a7baaed58f7bc3873a` | PF-01 red |
| `22555e7d8b7c95df043ba9015e7313a7054bdf1c` | `1d9795cba3cd051c0f74eacc408dc2037b9c4a7c` | PF-01 green |
| `8517ff0b1a3a4f6db839954ba2758ce35a89461c` | `d0820e07170f19dd6170fa4835b4e3b05ec3512d` | PF-01 handback |
| `bd7961ae3f145f9313ba3119cbdb8903dad17cc2` | `539aa081daca5fe6a5ca4a4b71fc66460a884fb0` | PF-01d feature + red |
| `bd69d4a07ac81dbb3268c77773d5f28a1500fdcd` | `d767415586167dea065a774eccb95c5c09d3d934` | PF-01d green |
| `91b2dcc7f0a595be50356158625472aaf2729ae6` | `66073b0455d5e8ac19c90ecf1591369ff09325b0` | PF-01d handback |

## Excluded from all public history

These files are FL-SIM-006 evaluator traces (frozen request frames, the evaluator's own actions and outcomes, and per-case results keyed by evaluator case or request). They are not project-engine work product, and evaluator cases, traces and outcomes stay with the independent evaluator. The engine lane keeps private copies. `Pf01dGuardTests` reports G02 as UNAVAILABLE without them (set `PF_RESTRICTED_DIR` to run it). Aggregate counts derived from them (`evidence/*replay98*.log`, `evidence/sim006-replay/audit-all-requests.log`, `evidence/pf01-poststart-audit.log`) remain.

| Path | SHA-256 (last version) | Reason |
|---|---|---|
| `evidence/sim006-replay/cases98.json` | `8edf326bcadb0d22…` | evaluator request frames and actions |
| `evidence/sim006-replay/cases98-comparison.csv` | `9a5a3f8f3f993faa…` | per-case rows with evaluator actions and outcomes |
| `evidence/sim006-replay/replay98-engine002.json` | `9d88c030e2ad51ab…` | per-case rows keyed by evaluator case |
| `evidence/sim006-replay/replay98-engine003.json` | `bec145cd3292a8b1…` | per-case rows keyed by evaluator case |
| `pf01/analysis/poststart-comparison.json` | `d6dfa75af22e9008…` | per-request rows keyed by evaluator request hash |
| `pf01/analysis/replay98-pf01.json` | `8c7695f74b04b966…` | per-case rows |
| `pf01d/analysis/replay98-pf01d.json` | `ffb41a71b3ec0494…` | per-case rows |

Exact digests of every excluded version are in `IMPORT-EXCLUDED.sha256`.

## Publication review (every imported path)

- **Code, tests, tools, build, docs, contracts, synthetic fixtures, benchmarks, logs:** authored by the project's engine lanes. No secrets, credentials, private account names or local paths (repository-wide history grep). The fixtures are synthetic.
- **`data/catalog.json`, `data/action-model.json`, `pf01/lab/*`, `contract/interface/examples/*`, `pf01d/golden/*`:** project-authored normalized game facts (identifiers, quantities, requirements) with per-row source links. They contain no copied wiki prose or images. The DS1 rows normalize the DS1 catalog already public in this repository at `research/pathfinder-ds1-001@3099aceb`. Item IDs match RuneLite's `ItemID` (BSD-2-Clause). The action-model notes are project prose. Attribution: game facts are cross-checked against the [Old School RuneScape Wiki](https://oldschool.runescape.wiki/) (text CC BY-NC-SA 3.0; see [Weird Gloop licensing](https://meta.weirdgloop.org/w/Licensing)). *Owner review flag:* earlier handbacks held this catalog private pending Research B review. This import treats project-normalized facts as project-owned and cleared under the 2026-12-03 directive. If the owner disagrees, the rows are removable without touching engine code.
- **`reference/Ds1Tests.java`:** byte copy of the public test at `3099aceb`.
- **Not included in any form:** private archives (ENGINE/SIM ZIPs), compiled jars, FL-SIM-005/006 histories, donor (Burrow) payloads, artwork, account data and independent holdout material.
