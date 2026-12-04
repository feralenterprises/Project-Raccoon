import unittest

import bridge
import e02_compat as e02
import world
from world import Action, HAMMER, LOG, NAIL, PLANK, FOOD

BRIEFED = ['started', 'oziach', 'briefed']


class SplitTransportTests(unittest.TestCase):
    def test_f2p_mill_requires_purchase_and_only_charges_once(self):
        state = world.State(gp=2300, flags=BRIEFED[:], items={LOG: 3})
        advice = {'id': 'opt:plank-sawmill:f2p'}
        actions = e02.translate(advice, state)
        blocked, outcome, debits, _ = e02.run(state, actions)
        self.assertIs(blocked, state)
        self.assertEqual((outcome, debits), ('blocked', {}))
        bought, outcome, debits, _ = e02.run(state, e02.translate({'id': 'ds1:buy-ship'}, state))
        self.assertEqual((outcome, debits), ('applied', {'gp': 2000}))
        milled, outcome, debits, _ = e02.run(bought, actions)
        self.assertEqual((outcome, debits), ('applied', {'gp': 300, f'item:{LOG}': 3}))
        self.assertEqual(milled.items[PLANK], 3)
        self.assertEqual(e02.run(milled, actions)[:3], (milled, 'blocked', {}))

    def test_mill_variants_respect_world(self):
        member = world.State(member_world=True, membership=True, gp=300, items={LOG: 3})
        free = world.State(gp=300, flags=['ship-owned'], items={LOG: 3})
        f2p = {'id': 'opt:plank-sawmill:f2p'}
        standard = {'id': 'opt:plank-sawmill', 'forecastOnly': {f'item:{PLANK}': 3}}
        self.assertEqual(e02.run(member, e02.translate(f2p, member))[1], 'blocked')
        self.assertEqual(e02.run(free, e02.translate(standard, free))[1], 'blocked')
        self.assertEqual(e02.run(member, e02.translate(standard, member))[1], 'applied')

    def test_partial_repair_charges_only_remaining_patch(self):
        state = world.State(flags=[*BRIEFED, 'ship-owned'], gp=0, repairs=2,
                            items={HAMMER: 1, PLANK: 1, NAIL: 30})
        after, outcome, debits, _ = e02.run(state, e02.translate({'id': 'ds1:ship'}, state))
        self.assertEqual((after.repairs, outcome, debits),
                         (3, 'applied', {f'item:{PLANK}': 1, f'item:{NAIL}': 30}))

    def test_fight_needs_actual_access_and_failed_attempt_debits_food(self):
        state = world.State(flags=[*BRIEFED, 'ship-owned', 'ned'], repairs=3,
                            items={FOOD: 3, HAMMER: 1, PLANK: 3, NAIL: 90},
                            options={'forced_failures': 1, 'fight_food': 1})
        fight = e02.translate({'id': 'ds1:elvarg'}, state)
        self.assertEqual(e02.run(state, fight)[1], 'blocked')
        self.assertEqual(e02.run(state, [Action('sail')]), world.run(state, [Action('sail')]))
        landed, outcome, debits, _ = e02.run(state, e02.translate({'id': 'ds1:sail'}, state))
        self.assertEqual((landed.location, landed.repairs, outcome, debits),
                         ('crandor', 0, 'applied', {'state:ds1:seaworthy': 1}))
        left, outcome, debits, _ = e02.run(landed, fight)
        self.assertEqual((left.location, outcome, debits), ('mainland', 'setback', {f'item:{FOOD}': 1}))
        self.assertEqual(e02.run(left, fight)[1], 'blocked')
        self.assertEqual(e02.run(left, e02.translate({'id': 'ds1:return-via-wall'}, left))[1], 'blocked')
        patched, outcome, debits, _ = e02.run(left, e02.translate({'id': 'ds1:repair-again'}, left))
        self.assertEqual((patched.repairs, outcome, debits),
                         (3, 'applied', {f'item:{PLANK}': 3, f'item:{NAIL}': 90}))
        landed, _, _, _ = e02.run(patched, e02.translate({'id': 'ds1:sail'}, patched))
        opened, _, _, _ = e02.run(landed, e02.translate({'id': 'ds1:open-wall'}, landed))
        mainland, _, _, _ = world.run(opened, [Action('leave-island')])
        returned, outcome, debits, _ = e02.run(mainland, e02.translate({'id': 'ds1:return-via-wall'}, mainland))
        self.assertEqual((returned.location, outcome, debits), ('crandor', 'applied', {}))

    def test_public_evidence_keeps_masked_location_unknown(self):
        account = world.State(flags=['sailed', 'ship-owned', 'wall'])
        case = {'id': 'mask-proof'}
        key = 'state:ds1:on-crandor'
        mask = {key: {'status': 'OMIT'}}
        before = bridge.observation(account, case, 1, mask)
        after = e02.observation(account, case, 1, mask)
        self.assertNotIn(key, after['facts'])
        self.assertEqual({k: after['facts'][k] for k in before['facts']}, before['facts'])
        self.assertEqual(after['facts']['state:ds1:seaworthy']['value'], 0)
        self.assertEqual(after['facts']['stage:ds1:crandor-wall']['value'], 1)


if __name__ == '__main__':
    unittest.main()
