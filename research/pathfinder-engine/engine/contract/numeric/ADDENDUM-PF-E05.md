# PF-E05 addendum · `pathfinder.numeric/2` with timed historical bank evidence (opt-in)

Sources:
- the binding decisions in `engineering/queue@f5dbf93` (PF-E05);
- PF-K09 option B (`dev/pathfinder-knowledge@2c4c194`, `BANK-PROVENANCE.md`).

**PF-E05-R1** (`engineering/queue@63bd942`): `capturedAtUtc` also admits the explicit `+00:00` spelling of UTC, as bound before scoring at `a7e1ed48`; the raw-parse error behaviour is clarified. Nothing else changed. The original candidate `96f759c` stays as the independent evidence of the wire FAIL.

`pathfinder.numeric/1`, `pathfinder.engine.account/2`, [ADDENDUM-PF-E03](ADDENDUM-PF-E03.md), `pathfinder.interface/1`, and the accepted outputs and packaging source stay frozen as compatibility references. A request opts in only through `"schema": "pathfinder.numeric/2"`. Everything else takes the unchanged `numeric/1` path, byte for byte.

## Request

Same envelope, goals and evidence cells as `numeric/1` (ADDENDUM-PF-E03 §2, including same-kind completion and strict cells). The differences:

| Field | `numeric/2` |
|---|---|
| `schema` | `pathfinder.numeric/2` |
| `account.schema` | `pathfinder.engine.account/3` (same fields as account/2: `authority`, `account`, `epoch`, `revision`, `skills`, `containers`) |
| `containers` | Only `inventory` and `bank`, each optional |
| `inventory` | `{scope: "CURRENT", coverage: "COMPLETE"\|"PARTIAL", items}`. No other fields |
| `bank` | `{scope: "HISTORICAL", coverage: "COMPLETE"\|"PARTIAL", provenance, items}`. No other fields, **no `capturedRevision`** |
| `bank.provenance` | Exactly `{kind: "TIMED_BANK_CAPTURE", capturedAtUtc, origin}` |
| `capturedAtUtc` | The original source time, a string `YYYY-MM-DDTHH:MM:SS[.f{1,9}]` followed by an explicit UTC designator: `Z` or the equivalent `+00:00` (PF-E05-R1). It must be a valid calendar instant. Strict: no hour 24, no second 60, no empty fraction or more than nine digits, no signed year. `-00:00`, any nonzero offset, other offset spellings (`+0000`, `+00`), a missing designator and lowercase `z` are refused. It is echoed exactly as given; the `Z` and `+00:00` spellings of one instant plan identically |
| `origin` | `ACCEPTED_HOST_CAPTURE` or `SAME_ACCOUNT_STORE_RESTORE` |
| `items` | `{"item:N": {unnoted?, noted?}}`, as in numeric/1 |

**Errors.** Every error for a parsed `numeric/2` request carries `schema: pathfinder.numeric/2`. A body that is not a single valid JSON object (truncated, unparsable, or with duplicate keys) has no reliable schema. It gets the generic `pathfinder.numeric/1` `ERROR`/`MALFORMED` before schema identification and never a usable plan (accepted at PF-L09, `engineering/queue@63bd942`). Each of these is `MALFORMED`:
- unknown fields anywhere;
- a current bank, or a historical inventory;
- provenance on the inventory;
- a missing or invalid provenance, kind, origin or time;
- `capturedRevision` on the timed bank;
- any other container name;
- duplicate JSON keys (rejected by the parser, with the generic error above), so a request can never hold two bank views.

Pairing `numeric/2` with `account/2` is `SCHEMA` under numeric/2. Pairing `numeric/1` with `account/3` is `SCHEMA` under numeric/1. The goal, mode and limit errors keep their numeric/1 codes.

**Trust boundary.** The timestamp and origin are descriptive input from a trusted host; they don't authenticate themselves. The engine reads no wall clock and applies no TTL, future-time check or cross-clock ordering. The host must qualify the capture's account, world and mode, scope, clock and freshness before it submits one. Missing or unqualified evidence is omitted, never sent. Admission tells you only that the wire format is valid.

## Semantics

- **Coverage.** The bank is never current, so current coverage is never complete. As a result, `KNOWN_SHORTAGE` and `PREREQUISITE_MISSING` cannot occur in `numeric/2`. A tool missing from the inventory is `UNKNOWN`. Complete historical coverage never establishes current absence. An omitted bank or inventory is `UNKNOWN` coverage and is listed in `observe`.
- **Tiers.** The objective, method data and projection are unchanged (`FEWEST_ACTIONS`).
  - `confirmed`: current inventory only.
  - `conditional`: current plus the timed bank, with `basis: CONDITIONAL_ESTIMATE`. It is an estimate, not a guaranteed lower bound and not current owned stock.
- **Same item, same unnoted form in both sources.** Count the larger, never the sum (`overlapNotSummed`). `historicalUnitsRelied` lists the excess.
- **Mixed forms.** If the same base item appears in both sources and either side holds noted units, the item's whole historical group is excluded: unnoted and noted. It is listed in `stock.historicalExcluded` as `{item, reason: MIXED_FORM_OVERLAP}`. Current usable and current noted stock are kept.
- **Noted units.**
  - `stock.notedOwned` is current inventory only.
  - Timed-bank noted units for items that aren't excluded go in `stock.historicalNoted`. They are unusable and never summed with current units.
- **Tool.**
  - A current unnoted tinderbox is `AVAILABLE`.
  - A historical unnoted tinderbox, if not excluded, is `HISTORICAL_ONLY`. That supports at most `CONDITIONAL_REACHABLE`, never `CONFIRMED_REACHABLE`.
  - A historical noted tinderbox proves nothing.
- **Completion.** Completion and conflict are unchanged: only same-kind verified evidence decides them, and historical stock never completes a goal.
- **Reported provenance.** `stock.historicalSource = {container: "bank", kind, capturedAtUtc, origin, coverage}`, as received. `knowledge.engine` is `pf-e05`.

Synthetic examples are in [`v2/examples/`](v2/examples): a withdrawal with overlap, a mixed-form restore from a partial bank, an omitted bank, and a refused capture revision. `Pfe05NumericV2Tests` covers PF-K09 vectors V1–V7 and the admission matrix.

## Not covered (native obligations, unexecuted)

These are host obligations, and the engine can't test them:
- account custody and binding across sign-out, A→B→A account switches and hops;
- world and mode at capture;
- clock discontinuities, implausible future times, restore authenticity, stale asynchronous results;
- whether a qualifying host should submit a given capture at all.

There is no host adapter, R02 change, shared-contract change or new store.
