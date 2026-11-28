# Verification receipt

Results are for the isolated source and packaged JAR in this handback. Linux x86_64, AMD EPYC 9V74, Corretto 11.0.33.1. Class file major version 55. The exact requested Temurin 11.0.33+10 was unavailable in this environment.

| Evidence | Result |
|---|---|
| Original DS1 regression suite | 56/56 passed against exact Claude source and fixtures |
| Engine assertions | 55 passed, including same-guard membership regression, CP04 and historical evidence cases, four controlled complete DS1 replays, and Bowfa sourcing |
| Transport tests | 7 passed under Python optimized mode, including 12 overlapping request scopes |
| Original versus migrated | Six comparison fixtures. Same original membership counterexample selected the member spawn on the original. New engine selected the eligible sawmill. |
| Four controlled fresh DS1 replays | 27 F2P main, 55 F2P Ironman, 25 members main, 28 members Ironman task actions. Controlled successful macro outcomes, not real players. |
| Raw warm benchmark | 540 timed plans, 60 per fixture after 25 per fixture in one warmed Java process |
| Warm p95 | 2.967–3.476 ms across the four fresh DS1 scenarios. 0.032–1.313 ms across the three Bowfa scenarios. |
| Cold p95 | 257.744–292.200 ms across three cases, each 9 separate Java CLI launches including catalog parsing and response serialization |
| Memory | Warm process 169,088 KiB peak RSS with `-Xmx128m`. Environment/JVM overhead included. Heap pool peaks recorded separately. |
| Package | Engine JAR 45,559 bytes. Uncompressed catalog 46,996 bytes. Final installed plugin footprint cannot be measured without integration. |

Raw files are under `evidence/`. Synthetic fixture quotes are controlled inputs. No native RuneLite or Windows UI runs, empirical progression speed claims or full SIM-006 population execution are implied.
