"""Build the PF-L02 expansion from the immutable public development cohort."""
import argparse
from hashlib import sha256
import json
from pathlib import Path

from scenarios import scenario
from world import MUDFOOT, WITCH

SOURCE_SHA256 = '21b828976e8c189e2ca364f88683122aecf431974735640950597603e1fbfc37'


def expanded(source):
    raw = source.read_bytes()
    if sha256(raw).hexdigest() != SOURCE_SHA256:
        raise ValueError('unexpected frozen development cohort')
    cases = json.loads(raw)
    # The historical synthetic profiles get an explicit additional gameplay certificate.
    # Preserve their IDs, initial quantities, existing certificates and encounter seeds.
    for case in cases:
        if 'legacy_profile' in case:
            case['state']['certified'].append(MUDFOOT)
            if case['state']['membership']:
                case['state']['certified'].append(WITCH)
        elif case['id'] == 'new-ironman':
            case['state']['certified'].append(MUDFOOT)
    cases.extend([
        scenario('witch-house-members-witness',4401, qp=28, membership=True,member_world=True,
                 certified=[WITCH],expect='feasible'),
        scenario('witch-house-world-restriction',4402,qp=28,membership=True,
                 certified=[WITCH],expect=None),
        scenario('witch-house-setback-retry',4403,qp=28,membership=True,member_world=True,
                 certified=[WITCH],options={'witch_setbacks':1},expect='feasible'),
        scenario('mudfoot-f2p-iron-witness',4404,qp=31,iron=True,gp=11500,
                 certified=[MUDFOOT],expect='feasible'),
        scenario('background-receipt-paid',4405,qp=27,gp=12050,certified=['goblin-diplomacy'],
                 options={'background_gp_spend':{'goblin-diplomacy':44}},expect='feasible'),
        scenario('background-receipt-overdraw',4406,qp=31,gp=2,certified=['vampyre-slayer'],
                 options={'background_gp_spend':{'vampyre-slayer':3}},expect=None),
    ])
    return cases


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source',type=Path,default=Path(__file__).with_name('paired-scenarios.json'))
    parser.add_argument('--out',type=Path,required=True)
    args = parser.parse_args()
    args.out.write_text(json.dumps(expanded(args.source),indent=2,sort_keys=True)+'\n')
