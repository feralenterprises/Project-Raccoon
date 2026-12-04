# PF-L04 · Independent transport verification

The candidate adapter changes how the lab translates observations and executes split engine actions. The historical lab at `0a4aed85ed6a54a28b1d3a451c6703f356afd038` continues to run through the original baseline runner. The 191 development cases, their seeds, the reference player, and the historical world source retain their exact bytes. The matched comparison requires identical reference witnesses for every case.

## Reproduce

From the repository root with Python 3.12 and Amazon Corretto `11.0.33.1+1-LTS`:

```sh
git fetch origin 0a4aed85ed6a54a28b1d3a451c6703f356afd038 996d576fcf1c6695ef3059053b512123a2375889 e01947624e43a96003d3d47158ec46a681da062b
python3 -O -m unittest discover -s research/pathfinder-lab
python3 research/pathfinder-lab/verify_development.py \
  --java-home /path/to/corretto-11 --out ../pf-l04-baseline
python3 research/pathfinder-lab/verify_e02.py \
  --java-home /path/to/corretto-11 --out ../pf-l04-candidate
python3 research/pathfinder-lab/compare_e02.py \
  ../pf-l04-baseline/development ../pf-l04-candidate/development
python3 research/pathfinder-lab/verify_e02.py --probes \
  --java-home /path/to/corretto-11 --out ../pf-l04-probes
```

The candidate run pins Git source `e01947624e43a96003d3d47158ec46a681da062b`, catalog `8e09edadef10377cb05330f21318cd2024b779e13e3a6eb887e1c687cba7d96d`, action model `2dd3490d884260ae3478f79ce7980083e9993f91912f3e62d21b97aa6e59004c` and the original `pathfinder.interface/1` envelope. The candidate preserves the runtime, test and data bytes at the originally reviewed `c446ae454d309b39edd555c785ffc9ab1985166f`. The runner builds with Corretto 11 and UTF-8. The two supplemental transport probes have their own output directory and denominator. Keep raw outputs outside tracked paths.

Each run writes `trace.jsonl`, `manifest.json` and `summary.json` under its evidence directory. Each trace row includes the scenario ID, observations, action offers, simulated outcomes and receipts. The comparison contains affected scenario IDs and transport receipt summaries. It also replays a suppressed Elvarg retry from the recorded world state when the trace shows a setback, restored access and a repeated observation. This diagnostic leaves the closed-loop score and deadlock count intact.

To inspect one full action sequence and its receipts:

```sh
jq --arg id f2p-sawmill-order \
  'select(.scenario == $id) | .candidate.trace' ../pf-l04-candidate/development/trace.jsonl
```

## Rules used for verification

- Buying the Lady Lumbridge costs 2,000 GP. Hull repair is a separate operation. The world charges one regular plank and 30 steel nails per patch. It charges only the patches still needed and checks for the hammer. Ned requires the repaired ship and the Crandor map.
- The F2P sawmill service requires ship ownership and can convert up to nine logs once at 100 GP per plank. The candidate offers a three-plank batch. The laboratory also checks the free world. The general sawmill service uses the members-world rule.
- Sailing requires a repaired ship and Ned. The crash ends seaworthiness. A loss can return the player to the mainland and consume food. Getting back requires either another repair and sailing or the previously opened wall.
- A fight offer performs the fight only. It cannot implicitly sail, repair or enter through the wall. Location, seaworthiness and the wall are observed from the simulated state. Unknown location is preserved when the case masks it. Synthetic combat and other quest capabilities retain their existing rules.

Sources: [Dragon Slayer I](https://oldschool.runescape.wiki/w/Dragon_Slayer_I), [Lady Lumbridge](https://oldschool.runescape.wiki/w/Lady_Lumbridge), [Sawmill operator](https://oldschool.runescape.wiki/w/Sawmill_operator).

The run checks development behavior and replay reproducibility. Hosted engine CI and any coordinator-approved blind holdout are separate gates.
