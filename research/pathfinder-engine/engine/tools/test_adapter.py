import copy
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
from pathlib import Path
import os
import unittest

from sim006_adapter import ContractError, fence_for, plan, unpack, validate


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


if __name__ == '__main__':
    unittest.main(verbosity=2)
