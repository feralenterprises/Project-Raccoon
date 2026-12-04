"""Public supplemental cases kept outside the frozen development denominator."""
import argparse
import json
from pathlib import Path

from scenarios import MAP, QUESTLINE, scenario
from world import FOOD, HAMMER, NAIL, PLANK, SHIELD


def cases():
    ship = [*QUESTLINE, *[flag for flag in MAP if flag not in ('map', 'ned')], 'ship-owned']
    gear = {FOOD: 8, HAMMER: 1, SHIELD: 1}
    return [
        scenario('e02-already-wrecked-no-wall', 7301, iron=True, gp=0, location='mainland',
                 flags=[*ship, 'map', 'ned', 'sailed'], attempts={'fight-elvarg': 1},
                 items={**gear, NAIL: 90, PLANK: 3}, expect='feasible'),
        scenario('e02-only-one-patch-left', 7302, iron=True, gp=0, flags=ship, repairs=2,
                 items={**gear, NAIL: 30, PLANK: 1}, expect='feasible'),
    ]


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', type=Path, required=True)
    args = parser.parse_args()
    args.out.write_text(json.dumps(cases(), indent=2, sort_keys=True) + '\n')
