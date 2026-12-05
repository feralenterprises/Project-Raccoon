# PF-L09-PREP · Timed-bank independent gate

This public gate freezes a lab-owned oracle, expected results and design-level wire fixtures before PF-E05 evaluation. It derives timed-bank rules from [PF-K09-PREP at 2c4c194](https://github.com/feralenterprises/Project-Raccoon/blob/2c4c194d3412815eb69239152ff6a7d2e02d3678/research/pathfinder-knowledge/native-readiness/v0.1.0/BANK-PROVENANCE.md) and the [binding decisions at f5dbf93](https://github.com/feralenterprises/Project-Raccoon/blob/f5dbf936f923470167536383debcc7895460d859/engineering/QUEUE.md). The four-log arithmetic reuses the unchanged [PF-L07 lab oracle](../README.md). No PF-E05 implementation or output informed the gate.

## Expected comparisons

| Dimension | Frozen expectation |
| --- | --- |
| Current versus historical stock | Current inventory provides the confirmed tier. A single independently admitted historical bank can affect only the conditional tier. Missing containers remain unknown. A qualified partial container supplies its verified positive quantities. A latest partial view and a retained older complete view are two alternatives at the producer. Only the selected view is submitted. |
| Potential overlap | For a base item with only unnoted counts across both sources, the conditional capacity is the larger count. If both sources contain the base item and either contains a noted quantity, exclude the whole historical group for that item. Preserve current quantity and form, keep non-overlapping historical noted units separately labelled, and never count any noted units as usable fuel. An unrelated historical tier remains eligible even if another tier is excluded. |
| Tool and coverage | Check material objectives independently of the reusable tinderbox. Current verified unnoted tool permits confirmed reachability. A historical-only unnoted tool supports conditional reachability. Noted units provide no usable tool. Missing inventory or bank evidence and complete historical coverage cannot establish a global shortage. A known sufficient current plan can still be confirmed with positive partial inventory evidence. |
| Completion | Contradictory authoritative facts prevent completion and projection. COMPLETE requires the verified same-kind fact. Cross-kind and partial bounds can supply a conservative projection, including zero additional burns, without certifying completion. Stale evidence provides no current starting bound. |
| Projection | Compare minimum burns and maximum reachable whole XP independently in each tier. Compare projected levels using the frozen threshold curve. Independently replay grouped quantities against eligible fuel and the cap. Preserve stock conservation and tool retention. Surplus after the cap remains unused. A level-locked tier remains unusable. |
| Scope and wire | Numeric/2 with account/3 is separate from numeric/1 with account/2. Scope admits current inventory and one timed historical bank. The bank requires original UTC instant and an allowed origin, with no capture revision. Unknown fields, unsupported scopes or coverage, wrong schema pairing, disallowed provenance and malformed time must refuse without usable bank projection. |
| Metadata | Preserve original capture time and origin with the conditional estimate. Report current and conditional potential distinctly. Do not claim an exact historical overlap amount, a confirmed stock increase, or a guaranteed lower bound from timed bank. Neither capture metadata nor age can provide verified completion. |

The semantic inputs are normalized synthetic facts and already-admitted observations. The actual candidate adapter will have to map them to a published wire contract without relaxing these expectations. `UNKNOWN` tool in the local model means no usable evidence for an actionable route. Known local absence and noted ownership can be more specific labels once the contract defines them.

## Frozen denominators and reproduction

| Set | Cases | Purpose |
| --- | ---: | --- |
| Bounded normalized semantics | 29 | Paired current and conditional objectives with explicit expected statuses, replay and eligibility |
| Larger single-fuel arithmetic | 4 | 80-log history, 30/80 overlap, and independently selected 20-log partial or 80-log retained views, beyond the ten-log reference bound |
| Wire design requests | 31 | 5 admissions, 24 refusals, 1 UTC notation review, 1 host-only future-clock case |
| Overlap matrix | 81 | Local oracle self-check of two-source form quantities 0–2, single normal-log tier |
| Existing compatibility gate | 3,291 grid targets and 44 directed probes | Next pass must preserve numeric/1 results, trace digest, legacy behavior and the previously accepted numeric-only artifact |

Future candidate reporting should show the **33 semantic cases** and **29 decisive wire cases** separately. The two unscored wire cases and 81 local oracle checks do not enter those denominators. If a required case lacks a concrete representation, report its explicit exclusion and why. The old package gate also retains the three examples, five legacy responses, numeric refusal, 244 supplemental byte checks and previous build/isolation boundary checks. The frozen legacy artifact remains numeric/1 only.

From the repository root:

```sh
lab=research/pathfinder-lab/numeric
LC_ALL=C PYTHONPATH="$lab" python3 -B -m unittest discover -s "$lab/timed_bank" -v
LC_ALL=C PYTHONPATH="$lab" python3 -B "$lab/timed_bank/vectors.py" > ../pf-l09-vectors.json
sha256sum ../pf-l09-vectors.json
```

The generated public bundle is `pf-l09-prep/1`, SHA-256 `3bc7475b917a2497ccd700d5a50bb8925ecfd47f86c94aa1ad33050469041535`. The fingerprint test catches changed vectors and expectations.

## Contract details for coordinator review

- **UTC notation.** Positive vectors use `Z`, including fractional seconds. The nonzero-offset fixture does not express its timestamp at UTC. Confirm whether equivalent `+00:00` spelling is accepted and if output normalizes it. That vector is unscored. The output must still identify the same original observation instant.
- **Tool labels and precedence.** Decide how wire labels distinguish missing, noted-only and unknown under inventory-only evidence and if a future explicit scoped absence witness is supported. The frozen checks separate material potential and reject actionable reachability when no usable current or conditional tool has been observed. The conditional tool case cannot prove current availability. The timing rule for overlap applies to base-item forms, including any tool form admitted by the concrete wire.
- **Response mapping.** Confirm exact error codes, normalized names for partial or unknown coverage, historical noted and excluded-group fields, and whether any reported historical units are estimated capacity or units required by a particular grouped witness. The core comparisons are quantities, evidence scope and outcome. There is no exact-route tie requirement. The request envelope is a design fixture until the adapter is pinned.

## Future native obligations

These cases require trusted producer and lifecycle evidence. They stay outside the wire score and were unexecuted.

| Future evidence test | Required outcome |
| --- | --- |
| Capture and witnessed reopen | A genuinely new accepted capture carries its original source time. A republication cannot supply a new bank witness. |
| A→B→A and sign-out | Fence old pending results and admit only a capture independently bound to the authenticated current account. |
| Same-account hop or rebind | Invalidate pre-transition results and requalify any surviving capture against the new scope and trustworthy world/mode context. |
| Same-account restart and restored time | An eligible same-account store restore preserves the original time and restore origin. Unknown capture-time world/mode or untrusted custody keeps it out of planning. |
| Current read partial or fails | Select one admissible bank view. Do not add a partial read to its prior retained bank. |
| Future-looking or discontinuous clock | Omit questionable evidence under a trusted host policy. The planner has no wall clock or TTL verification. A valid timestamp string cannot authenticate freshness. |
| Transfer and noted conversion | Verify exact forms at source. Transfers can overlap, and changes in time or quantity do not prove disjointness. Ambiguous historical groups stay excluded. |

No parser proves source authenticity, account ownership, capture/world eligibility or freshness. The later native boundary needs an approved policy and verified observations before any integration claim.
