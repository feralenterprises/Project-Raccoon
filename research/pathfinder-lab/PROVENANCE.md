# PF-L02 import provenance

ChatGPT Work laboratory, on branch `dev/pathfinder-lab`. The parent is the recovered public preparation commit `4bad89ddd70b7cb8de7a7e4b174505732c603521`. This import recovers the standalone Independent Pathfinder Laboratory authored for Project Raccoon. The original implementation was delivered outside Git with archive SHA-256 `a2c2ad4d75af9eb0a83dca23ae0dd32210b867777e49cdb220ab12de8fc502fc`. There was no original lab Git root to merge.

The SHA-256 manifest in that delivery was independently verified. The Python source, factual source notes, and all 185 development cases below preserve the original bytes. README and historical report references were adjusted for the GitHub tree and public publication scope. Development case identities, profiles, and seeds describe fabricated accounts. The model code and synthetic data are project-authored. [Source attribution](SOURCES.md) documents the underlying game facts.

| Imported path | Original SHA-256 |
| --- | --- |
| `README.md` | `d2dac73df27e8b96bc99df212523b1dc7a4799da05dfa7d492d0eab2bcfd4a83` |
| `REPORT.md` | `b05ee9cea1b61b7a1c13053643b098af16476e5526b353a4e87f3bdbcc2543b9` |
| `SOURCES.md` | `c22524f26379568064048bc945e72c753bec87188d02037b46450d5e9aac9f0a` |
| `bridge.py` | `6d8cfd29ed7a64b4b5ac9f6fb75aea21f7e6195fc6e9b42d79e089da2b834596` |
| `compare.py` | `8573193ee24275c52e11b4d68e1efbee7dcf6f72b209c18d8456985531ea6b0d` |
| `evaluate.py` | `1b0b88fe48756c174cc616d5e63bf96c31938c967d0d23edc3716861bff40cd2` |
| `paired-scenarios.json` | `21b828976e8c189e2ca364f88683122aecf431974735640950597603e1fbfc37` |
| `reference.py` | `21333841b0e068bf2a2189d5b7b88e1dd6964108d3b6109fbaef867249f63312` |
| `run_pair.py` | `7063d841ae9d417f6bce68d39af16101adcd41b69d4ccd92bf24c439b9bed8ca` |
| `scenarios.py` | `4d89b611f1ee0f8dfa20e2fbecbbe01a08bcfaf5d22500628fcaf2b1342ba439` |
| `test_lab.py` | `e0135a63a61c31a45b21aef73b103c829a652c5c58fc05ee29e55a31cb46a119` |
| `transport.py` | `cfa9b911894d449ac80737b80b16f3e5f85bec9616fbeaed6c7aadeba83f726a` |
| `verify_trace.py` | `caeba9a64b4d1f77ccd8b3452519c41a5bb65937cf4ad959b68eadc636298ff3` |
| `world.py` | `41306fbf6c2405876b38d78ca36dc5b782b1685210bec441f283af9713dac17b` |

## Publication exclusions

| Original path or material | Identity | Reason |
| --- | --- | --- |
| `evidence/engine003/trace.jsonl` | `12a80d9ee3d19df686b9422d020ddb99cfd752ac7023f9baba820854c3f25522` | Archived execution output may carry planner or catalog details. Regenerate against approved inputs. |
| `evidence/pf01/trace.jsonl` | `b7d07c21c61a7e994601e7f56a7194d574c577bfa658979e019f04b344dc9f37` | Archived execution output may carry planner or catalog details. Regenerate against approved inputs. |
| `evidence/comparison/first-issues.json` | `fe2c12254c2e7dfe4a201c045cd84617be612dda140a1b1323b034b844c2840d` | Archived execution output may carry planner or catalog details. Regenerate against approved inputs. |
| `evidence/comparison/comparison.json` | `570c470c3d5c3e65fb8a89dde1bfe77bdec0e325c18b005d1cd8d4c08eb3dfc8` | Archived execution output may carry planner or catalog details. Regenerate against approved inputs. |
| `evidence/comparison/pairs.csv` | `97b25733ef0ec6079f2adaf1e61507862b9828ddfd77e942ae558ca499857572` | Archived execution output may carry planner or catalog details. Regenerate against approved inputs. |
| `evidence/verification/engine003-source-tests.log` | `c3b6a73c6edb32fc93754b55089e0bdef4388ae37121e05d5895715a9977baa3` | Archived execution output may carry planner or catalog details. Regenerate against approved inputs. |
| `evidence/verification/pf01-source-tests.log` | `4be0a43b556982c300f4737959b9e707ae67792edc1550fece6e2cb78469be3a` | Archived execution output may carry planner or catalog details. Regenerate against approved inputs. |
| Remaining raw run manifests, summaries and logs | Original archive manifest | Archived research evidence. Public aggregate results are in REPORT.md. |
| Engine JARs, source bundles, source archives, and catalogs | Reviewed external input pins in `run_pair.py` | Private inputs are supplied separately to authorized evaluators. |
| Independent blind holdout | Restricted original delivery | Cases, seeds, traces and per-case outcomes remain private. |
| Private SIM-005 checkpoint | Exact input SHA-256 in `scenarios.py` | The public cohort contains only the previously generated synthetic profiles. |

Verification for this import includes source-manifest checks, the intact synthetic development cohort hash, and the independent Python test suite. No production build consumes this directory.
