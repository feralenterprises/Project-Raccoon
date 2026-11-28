import copy
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
from pathlib import Path
import os
import unittest

from sim006_adapter import ContractError, apply_receipt, fence_for, plan, unpack, validate, validate_decision


ROOT = Path(__file__).resolve().parents[1]
JAR = ROOT / 'build' / 'pathfinder-engine.jar'
DIGEST = hashlib.sha256((ROOT / 'data' / 'catalog.json').read_bytes()).hexdigest()
JAVA = str(Path(os.environ['JAVA_HOME']) / 'bin' / 'java') if 'JAVA_HOME' in os.environ else 'java'
GOAL = 'quest:dragon-slayer-i'
FRAME = json.loads((ROOT / 'fixtures' / 'unknown-membership-preferred.json').read_text())


class AdapterTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.valid = plan(JAR, FRAME, GOAL, DIGEST, java=JAVA)

    def test_parallel_fences(self):
        def request(index):
            frame = copy.deepcopy(FRAME)
            frame.update(account=f'concurrent-{index}', revision=index)
            result = plan(JAR, frame, GOAL, DIGEST, java=JAVA)
            self.assertEqual(result['fence'], fence_for(frame))
            self.assertNotIn('opt:plank-members-spawn', [x['id'] for x in result['steps']])
        with ThreadPoolExecutor(max_workers=4) as pool:
            list(pool.map(request, range(12)))

    def test_mutated_output_rejected(self):
        for field,value in [('status','INVALID'), ('steps',[]), ('goal','item:bowfa'),
                            ('fence',{'epoch':2}), ('forecastGoal',False), ('catalogSha256','0'*64)]:
            with self.subTest(field=field):
                modified = dict(self.valid, **{field:value})
                with self.assertRaises(ContractError):
                    validate(modified, fence_for(FRAME), GOAL, DIGEST)

    def test_previous_response_rejected_after_rebind(self):
        scope = dict(fence_for(FRAME), epoch=2)
        with self.assertRaises(ContractError):
            validate(self.valid, scope, GOAL, DIGEST)

    def test_duplicate_json_rejected(self):
        with self.assertRaises(ContractError):
            unpack(b'{"scope":"old","scope":"new"}')

    def test_reject_bad_request_fence(self):
        with self.assertRaises(ContractError):
            plan(JAR, dict(FRAME, epoch=True), GOAL, DIGEST, java=JAVA)

    def test_timeout_is_actionless(self):
        with self.assertRaises(ContractError):
            plan(JAR, FRAME, GOAL, DIGEST, java=JAVA, timeout=0.00001)

    def test_membership_does_not_verify_current_world(self):
        base = json.loads((ROOT / 'fixtures' / 'bowfa-singer.json').read_text())
        for world in (None, {'status':'UNKNOWN'}, {'status':'STALE','value':'MEMBERS'}):
            with self.subTest(world=world):
                frame = dict(base)
                if world is None:
                    frame.pop('world')
                else:
                    frame['world'] = world
                result = plan(JAR, frame, 'item:bowfa', DIGEST, java=JAVA)
                self.assertEqual(result['status'], 'CHECKPOINT')
                self.assertEqual(result['steps'][0]['id'], 'bowfa:sing-elf')
                self.assertTrue(any('world' in reason for reason in result['reasons']))
        observed = plan(JAR, base, 'item:bowfa', DIGEST, java=JAVA)
        self.assertEqual(observed['status'], 'READY')

    def test_contradictory_ds1_stages_fail_closed(self):
        frame = {
            'schema':'pathfinder.engine.account/1', 'authority':'fixture',
            'account':'progression-contradiction', 'epoch':1, 'revision':1,
            'facts': {key:{'status':'VERIFIED','value':value} for key,value in {
                GOAL:0, 'stage:ds1:start':0, 'stage:ds1:captain':0,
                'stage:ds1:elvarg':1, 'stage:ds1:finish':0,
            }.items()},
        }
        result = plan(JAR, frame, GOAL, DIGEST, java=JAVA)
        self.assertEqual(result['status'], 'CONFLICT')
        self.assertEqual(result['steps'], [])
        self.assertFalse(result['forecastGoal'])

    def test_progression_unknowns_and_transitive_conflicts(self):
        frame = {
            'schema':'pathfinder.engine.account/1', 'authority':'fixture',
            'account':'progression-transitive', 'epoch':1, 'revision':1,
            'facts': {key:{'status':'VERIFIED','value':value} for key,value in {
                GOAL:0, 'stage:ds1:elvarg':1, 'stage:ds1:finish':0,
            }.items()},
        }
        result = plan(JAR, frame, GOAL, DIGEST, java=JAVA)
        self.assertEqual(result['status'], 'READY')
        self.assertEqual(result['steps'][0]['id'], 'ds1:finish')
        frame['facts']['stage:ds1:start'] = {'status':'STALE','value':0}
        self.assertEqual(plan(JAR, frame, GOAL, DIGEST, java=JAVA)['status'], 'READY')
        frame['facts']['stage:ds1:start'] = {'status':'VERIFIED','value':0}
        self.assertEqual(plan(JAR, frame, GOAL, DIGEST, java=JAVA)['status'], 'CONFLICT')
        frame['facts'] = {
            GOAL:{'status':'VERIFIED','value':1},
            'stage:ds1:finish':{'status':'VERIFIED','value':0},
        }
        other_goal = plan(JAR, frame, 'item:bowfa', DIGEST, java=JAVA)
        self.assertEqual(other_goal['status'], 'CONFLICT')
        self.assertEqual(other_goal['steps'], [])

    def test_legacy_stage_contradiction(self):
        frame = copy.deepcopy(FRAME)
        frame['quests']['states']['Dragon Slayer I'] = 'IN_PROGRESS'
        frame['questStages'] = {'Dragon Slayer I':{'status':'VERIFIED','value':['ds1:elvarg']}}
        result = plan(JAR, frame, GOAL, DIGEST, java=JAVA)
        self.assertEqual(result['status'], 'CONFLICT')
        self.assertFalse(result['steps'])

    def test_untrusted_ready_attempt_rejected(self):
        modified = copy.deepcopy(self.valid)
        modified['steps'][0].update(kind='ATTEMPT')
        with self.assertRaises(ContractError):
            validate(modified, fence_for(FRAME), GOAL, DIGEST)


def sim006_shape(qp=32, membership='MEMBERS'):
    """Synthetic copy of the SIM-006 START_DS1-eligible frame shape (not a frozen cohort file)."""
    facts = {k: {'status': 'VERIFIED', 'value': 0} for k in
             ['stage:ds1:' + s for s in ('start', 'melzar', 'thalzar', 'lozar', 'ship', 'elvarg', 'finish')] + [GOAL]}
    facts.update(gp={'status': 'VERIFIED', 'value': 975}, qp={'status': 'VERIFIED', 'value': qp})
    return {'schema': 'pathfinder.engine.account/1', 'authority': 'fixture', 'account': 'adapter-sim006',
            'epoch': 1, 'revision': 1, 'accountType': {'status': 'VERIFIED', 'value': 'MAIN'},
            'membership': {'status': 'VERIFIED', 'value': membership}, 'questCoverage': 'PARTIAL',
            'facts': facts, 'containers': {'inventory': {'coverage': 'PARTIAL', 'items': {}}}}


def start_receipt(frame, attempt='a1', **over):
    r = {'schema': 'pathfinder.engine.receipt/1', 'source': 'OBSERVED', 'authority': frame['authority'],
         'account': frame['account'], 'epoch': frame['epoch'], 'baseRevision': frame['revision'],
         'actionId': 'ds1:start', 'attemptId': attempt, 'outcome': 'SUCCEEDED', 'consumed': {},
         'rewards': {'stage:ds1:start': 1}, 'observedBefore': {'stage:ds1:start': 0},
         'observedAfter': {'stage:ds1:start': 1}}
    r.update(over)
    return r


class Engine003AdapterTests(unittest.TestCase):
    def test_immediate_start_on_unresolved_route(self):
        result = plan(JAR, sim006_shape(), GOAL, DIGEST, java=JAVA)
        self.assertEqual((result['status'], result['readiness']['basis'], result['feasibility']['status']),
                         ('READY', 'IMMEDIATE', 'NEEDS_EVIDENCE'))
        self.assertEqual([s['id'] for s in result['steps']], ['ds1:start'])
        self.assertFalse(result['forecastGoal'])
        self.assertIn('stage:ds1:captain', result['derived'])

    def test_unknown_immediate_requirement_not_ready(self):
        frame = sim006_shape()
        frame['facts']['qp'] = {'status': 'UNKNOWN'}
        result = plan(JAR, frame, GOAL, DIGEST, java=JAVA)
        self.assertNotEqual(result['status'], 'READY')
        self.assertEqual(result['steps'], [])

    def test_immediate_contract_mutations_rejected(self):
        valid = plan(JAR, sim006_shape(), GOAL, DIGEST, java=JAVA)
        fence = fence_for(sim006_shape())
        for change in (lambda p: p.update(forecastGoal=True),
                       lambda p: p['steps'].append(dict(p['steps'][0], id='ds1:melzar', status='FORECAST')),
                       lambda p: p['feasibility'].update(status='UNSUPPORTED'),
                       lambda p: p['readiness'].update(action='ds1:finish'),
                       lambda p: p.update(schema='pathfinder.engine.plan/1')):
            modified = copy.deepcopy(valid)
            change(modified)
            with self.subTest(modified=modified['readiness']), self.assertRaises(ContractError):
                validate(modified, fence, GOAL, DIGEST)

    def test_receipt_roundtrip_duplicate_and_overdraw(self):
        frame = sim006_shape()
        receipt = start_receipt(frame)
        accepted = apply_receipt(JAR, frame, receipt, DIGEST, java=JAVA)
        self.assertEqual(accepted['verdict'], 'ACCEPTED')
        self.assertEqual(accepted['frame']['revision'], 2)
        duplicate = apply_receipt(JAR, accepted['frame'], receipt, DIGEST, java=JAVA)
        self.assertEqual(duplicate['verdict'], 'DUPLICATE')
        replanned = plan(JAR, accepted['frame'], GOAL, DIGEST, java=JAVA)
        self.assertNotEqual(replanned['readiness']['action'], 'ds1:start')
        pay = start_receipt(accepted['frame'], 'pay1', actionId='opt:lozar-pay', consumed={'gp': 10000},
                            rewards={'stage:ds1:lozar': 1}, observedBefore={'gp': 975, 'stage:ds1:lozar': 0},
                            observedAfter={'gp': -9025, 'stage:ds1:lozar': 1})
        refused = apply_receipt(JAR, accepted['frame'], pay, DIGEST, java=JAVA)
        self.assertEqual(refused['verdict'], 'REJECTED')
        self.assertIn('overdraw gp', refused['reason'])

    def test_receipt_tampering_rejected(self):
        frame = sim006_shape()
        receipt = start_receipt(frame)
        good = apply_receipt(JAR, frame, receipt, DIGEST, java=JAVA)
        for change in (lambda d: d.update(verdict='MAYBE'), lambda d: d.update(attemptId='other'),
                       lambda d: d['frame'].update(revision=7), lambda d: d.update(catalogSha256='0' * 64)):
            modified = copy.deepcopy(good)
            change(modified)
            with self.assertRaises(ContractError):
                validate_decision(modified, frame, receipt, DIGEST)
        refused = dict(good, verdict='REJECTED')
        with self.assertRaises(ContractError):
            validate_decision(refused, frame, receipt, DIGEST)

    def test_forecast_receipt_rejected(self):
        frame = sim006_shape()
        result = apply_receipt(JAR, frame, start_receipt(frame, source='FORECAST'), DIGEST, java=JAVA)
        self.assertEqual(result['verdict'], 'REJECTED')
        self.assertIsNone(result['frame'])

    def test_parallel_receipts_isolated(self):
        def request(index):
            frame = dict(sim006_shape(), account=f'receipt-{index}', revision=index + 1)
            r = apply_receipt(JAR, frame, start_receipt(frame, f'p{index}'), DIGEST, java=JAVA)
            self.assertEqual((r['verdict'], r['frame']['account'], r['frame']['revision']), ('ACCEPTED', f'receipt-{index}', index + 2))
        with ThreadPoolExecutor(max_workers=4) as pool:
            list(pool.map(request, range(12)))


class ContractFixtureTests(unittest.TestCase):
    """The three coordination-contract fixtures; expectations live in the fixture files themselves."""
    DIR = ROOT / 'contract' / 'fixtures'

    def check_plan(self, case):
        result = plan(JAR, case['frame'], case['goal'], DIGEST, java=JAVA)
        e = case['expect']
        self.assertEqual((result['status'], result['readiness']['basis'], result['readiness']['action'],
                          result['feasibility']['status'], result['forecastGoal']),
                         (e['status'], e['basis'], e['action'], e['feasibility'], e['forecastGoal']))
        if 'derivedIncludes' in e:
            self.assertIn(e['derivedIncludes'], result['derived'])

    def test_eligible_action_with_unknown_downstream(self):
        self.check_plan(json.loads((self.DIR / 'eligible-unknown-downstream.json').read_text()))

    def test_unknown_immediate_requirement(self):
        case = json.loads((self.DIR / 'unknown-immediate-requirement.json').read_text())
        self.check_plan(case)
        decision = apply_receipt(JAR, case['frame'], case['receipt'], DIGEST, java=JAVA)
        self.assertEqual(decision['verdict'], case['expectVerdict'])

    def test_failed_action_then_depletion_and_changed_evidence(self):
        case = json.loads((self.DIR / 'failed-then-depletion.json').read_text())
        frame = case['frame']
        for step in case['sequence']:
            decision = apply_receipt(JAR, frame, step['receipt'], DIGEST, java=JAVA)
            self.assertEqual(decision['verdict'], step['expectVerdict'], decision['reason'])
            if 'reasonIncludes' in step:
                self.assertIn(step['reasonIncludes'], decision['reason'])
            if decision['verdict'] == 'ACCEPTED':
                frame = decision['frame']
                inv = frame['containers']['inventory']['items']
                for key, value in step['expectAfter'].items():
                    actual = frame['revision'] if key == 'revision' else inv.get(key, 0) + frame['containers']['bank']['items'].get(key, 0)
                    self.assertEqual(actual, value, key)
        after = plan(JAR, frame, case['goal'], DIGEST, java=JAVA)
        self.assertTrue(after['steps'] and after['steps'][0]['kind'] == 'ATTEMPT', 'seed still contingent after failures')
        changed = case['changedEvidence']
        decision = apply_receipt(JAR, case['frame'], changed['receipt'], DIGEST, java=JAVA)
        self.assertEqual(decision['verdict'], changed['expectVerdict'])
        self.assertIsNone(decision['frame'])
        reobserved = copy.deepcopy(case['frame'])
        reobserved['revision'] = 2
        reobserved['containers']['bank']['items']['item:23962'] = changed['reobservedShards']
        resubmit = dict(changed['receipt'], baseRevision=2, attemptId='c2')
        recovered = apply_receipt(JAR, reobserved, resubmit, DIGEST, java=JAVA)
        self.assertEqual(recovered['verdict'], 'ACCEPTED')
        self.assertEqual(recovered['balances']['item:23962']['after'], 165)


if __name__ == '__main__':
    unittest.main(verbosity=2)
