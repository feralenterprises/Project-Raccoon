# PF-L08 · Independent numeric package audit

**Packaging PASS. Public semantic equivalence PASS.**

Tested exact packaging candidate `143c6ab4ed8d2603899bb398887c171ed4b1907e` against accepted numeric engine `1937d5247809ac694bf8cf9601400d540a065595` and legacy v1 reference `d929b8b240188fc76df0287921bd1cfe5dacbef7`. Lab base `b6cecf2c4f0efd6af64199bf85dc5f51acbd6b22`. This commit changes only this receipt and `numeric/{package_audit.py,PACKAGING-AUDIT.md}`. Frozen reference `fa95fac8417aba9b33898ab46e76ae3b4e07c248`, adapter `966cb75a8a2563a4d1e73d0cba329c7c1a5b25eb` and PF-L07 scorer and probes `492340a5359cc88a4b35a0c550a989144957dc01` retain their exact bytes.

## Archive and provenance

Two fresh isolated builds with Temurin `11.0.33+10` and Info-ZIP 3.0 yielded the same 25,706-byte JAR, matching the [hosted run](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47501706584). Two Corretto `11.0.33.1+1-LTS` builds also matched byte for byte. The Temurin download matched its published SHA-256 `c4b8eaf56c93b95b689ffc08d155df1bcdbbffb666f8f71d21d97aedaea6f0ec`. Artifact SHA-256 `39b5bc115b8454dfdb7940c5c8518b550094c889c9b503e0463ded4ab3154f9e`.

The 17 unique archive entries match both the declared and independently checked inventory. The manifest selects `pf.NumericMain` with no classpath. Entry modes and fixed timestamps match specification. All ten class files are Java 11 class files and match an independent compile of the five approved sources with empty classpath and source path. `jdeps` found `java.base` only and zero missing dependencies. There are no DS1 planner classes, held catalog or action model, fixtures, tests, evaluator sources, or private inputs in the archive.

The archive LICENSE and NOTICE match their exact source bytes. NOTICE credits RuneLite and Quest Helper and points to the [pinned facts and provenance](https://github.com/feralenterprises/Project-Raccoon/blob/449426b315dfdcb9c66935e7992a12bf811f8339/research/pathfinder-knowledge/firemaking-owned-stock/v0.1.0/facts.json). All four method tuples and the reusable tool matched that record. The verified `Json.java` source blob `440fb4104df41fa2fc6c65d9d545ab3af5c6330a` is the exact blob covered by the coordinator's scoped provenance decision. This review applies to the isolated development contents. Release and redistribution decisions remain separate.

## Semantic results

| Check | Independent result |
| --- | --- |
| Frozen grid | 3,291/3,291 across 972 start/stock pairs, zero exclusions |
| Frozen directed probes | 44/44, with request and response records matching the accepted candidate after dropping timings |
| Legacy interface | Five public example responses byte-identical across the full candidate, accepted numeric engine and legacy engine. Full candidate v1 refused numeric schema. |
| Committed numeric examples | 3/3 matched archived responses, and raw reply bytes agreed across both isolated invocation forms and the two full builds. |
| Entry-point boundary | Three invalid argument forms rejected. Exactly 2,000,000 bytes accepted and one byte over rejected. Five malformed inputs returned the expected numeric error. |
| Repeatability | Repeated numeric output byte-identical. Archived grid replay matched the fresh trace and the prior accepted PF-L07-R1 trace. |
| Supplemental engine-authored corpus | 244/244 requests matched bytes and exit codes across isolated, full candidate and accepted numeric engine |
| Public suites | 12 numeric and 40 DS1 lab self-tests, all public Java 11 engine suites, 21 adapter and seven interface tests passed. Restricted G02 remained unavailable. |

Grid SHA-256 `5a85021abd9421b87fc01cbbf1c6b680cf5ec20da4c63bd65633a6810e47c8d9`. Supplemental concatenated reply SHA-256 `1e36e49a3ace5c8ac548076a54b207b907c27cc5a297a52f94f0eda6ad1f953a`. The isolated artifact intentionally refuses legacy arguments. Legacy tests used the full research build.

[Reproduction commands](numeric/PACKAGING-AUDIT.md). No binary was published. PF-L06 remains blocked and indeterminate pending the private custodian handoff. Blind holdout, native integration and release gates remain outside this evaluation. The lab lane returns to HOLD.

## Archive entry digests

Three directory entries have no payload. The other 14 entries have the following SHA-256 values.

```text
1a091eef7f29ee641c585a61c832ccbc89a935e2a1fb6a5f9283198c901a3af3  META-INF/LICENSE
4e620ef28ba9597bf503bce40064241cf83e87b80f0d1f4d90145b1a62e558bb  META-INF/MANIFEST.MF
346be73e8c37de05e5c5725d3d01c15fa414e9fe8f369d20b686eafaeb996b16  META-INF/NOTICE
a62d511d8b5d0186e2ba968faf5920799755b2e044adaf45105bc2faf56b58dd  numeric/firemaking-owned-stock.json
70c24b8ccc1c5e49e6b65decacc7f83558615177e0e75bf12e4126315d4f1d3a  pf/Json.class
0f70f2478b69aea1331a67ef85fd265b0ff04368701c0f78d68c9f839df95f10  pf/Numeric$Evidence.class
228c20bcd667e74713fbb267612879b7e77ee0712f1483f159523ac37de34c01  pf/Numeric$Group.class
cf87236825f9ee04749a5db815593cfdce3626d9b3f7f43794b99b92772ac8c4  pf/Numeric$Method.class
1f49f430477c16e31bda7b9530e7a0b588ca5e69bcedcedc4a1f2344610358f4  pf/Numeric$Projection.class
9a1d37d7c398e6c68e63b359c4aa2e234a87eb2618ee53caee46fa19e3fe8b8c  pf/Numeric$Stock.class
97e88a5b4b437114c38f11cac6decc46b0807464302ebf575c0c3479a43c66fc  pf/Numeric.class
c50ae8520c8e2d9009aa003af10c0e8ed9e95abe7a0a20cbe5cfec9b64169aa2  pf/NumericMain.class
b0d5fc77a435e30d2c832a5795773a997f3f0205ad3b7346fbc89aed850e0b3b  pf/Values.class
891da83a957252b03e4888fc06fb64a1e0994cab578a94289c5fee1fb7947b68  pf/XpTable.class
```
