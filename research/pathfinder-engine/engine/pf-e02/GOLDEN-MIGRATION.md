# PF-E02 golden migration (PF1D-G01)

The PF-01d goldens (from the PF-01 jar) were regenerated with the PF-E02 engine. Reviewed diff per fixture: same status, feasibility, first action, total projected GP and relative order of every shared step. The only differences are the intended ship and transport actions (buy-ship, sail, open-wall) and, where membership is F2P or unverified, the free-world sawmill service replacing the members-world one.

| Fixture | Status | First action | Projected GP | Added | Removed |
|---|---|---|---:|---|---|
| f2p-main-fresh | CHECKPOINT | quest:dorics-quest | 13910 | ds1:buy-ship, ds1:sail, ds1:open-wall | - |
| f2p-ironman-fresh | CHECKPOINT | quest:ernest-the-chicken | 12488 | ds1:buy-ship, opt:plank-sawmill:f2p, ds1:sail, ds1:open-wall | opt:plank-sawmill |
| members-main-fresh | CHECKPOINT | quest:ernest-the-chicken | 13813 | ds1:buy-ship, ds1:sail, ds1:open-wall | - |
| members-ironman-fresh | CHECKPOINT | quest:ernest-the-chicken | 12355 | ds1:buy-ship, ds1:sail, ds1:open-wall | - |
| unknown-membership-preferred | READY | ds1:start | 12300 | ds1:buy-ship, opt:plank-sawmill:f2p, ds1:sail, ds1:open-wall | opt:plank-sawmill |
| unknown-everything | NEEDS_EVIDENCE | - | 0 | - | - |
| bowfa-singer | READY | bowfa:sing-elf | 0 | - | - |

G02 (98 frozen SIM-006 START cases, restricted data, run with PF_RESTRICTED_DIR): decision fields identical on 98/98 (READY ds1:start, IMMEDIATE, NEEDS_EVIDENCE route). Diagnostic reasons grew on 98/98; every pinned reason is retained. The check now asserts exactly that.

## PF-E02-R1 (hull progress)

Goldens regenerated again after review. On all 7 fixtures the route (action IDs and order), status, first action and the projected GP, plank and nail totals are identical. Only the representation of hull state changed:
- `ds1:ship` forecasts `state:ds1:hull-patches: 3` instead of `state:ds1:seaworthy: 1`.
- `ds1:sail` requires and consumes three patches instead of one unit of seaworthiness.
- The `derived` list includes the hull counter's exact zero where it applies.

`unknown-everything` and `bowfa-singer` are byte-identical apart from the catalog digest.
