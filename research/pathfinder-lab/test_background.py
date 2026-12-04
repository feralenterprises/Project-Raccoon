from pathlib import Path
import unittest

from bridge import observation, translate
from development_cohort import expanded
from evaluate import episode, reference_episode
from scenarios import scenario
from world import (AIR, BRONZE_ARROW, CHEESE, GLOVES, MIND, MUDFOOT, SHORTBOW, WITCH,
                   WITCH_FORMS, Action, State, run)


class BackgroundQuestTests(unittest.TestCase):
    def test_witch_rejects_f2p_even_for_member(self):
        state = State(membership=True,certified=[WITCH])
        after,outcome,debits,_ = run(state,[Action('background-quest',item=WITCH)])
        self.assertEqual((after,outcome,debits),(state,'blocked',{}))

    def test_witch_setback_preserves_garden_and_no_quest_reward(self):
        state = State(membership=True,member_world=True,qp=28,certified=[WITCH],
                      items={CHEESE:1},options={'witch_setbacks':1})
        advice = [Action('background-quest',item=WITCH)]
        failed,outcome,debits,receipts = run(state,advice)
        self.assertEqual((outcome,debits),('setback',{f'item:{CHEESE}':1}))
        self.assertEqual((failed.qp,failed.completed,failed.xp2),(28,[],{}))
        self.assertTrue(failed.has('witch-open-garden'))
        self.assertFalse(any(failed.has(form) for form in WITCH_FORMS))
        self.assertEqual(receipts[-1]['action']['name'],WITCH_FORMS[-1])
        finished,outcome,debits,_ = run(failed,advice)
        self.assertEqual((outcome,debits,finished.qp,finished.xp2),
                         ('applied',{},32,{'hitpoints':12650}))
        self.assertEqual(finished.items[GLOVES],1)
        self.assertEqual(run(finished,advice)[:3],(finished,'blocked',{}))

    def test_mudfoot_loot_precedes_turn_in_and_does_not_depend_on_forecast(self):
        state = State(iron=True,qp=31,gp=0,certified=[MUDFOOT])
        steps = translate({'id':f'quest:{MUDFOOT}','forecastOnly':{'gp':6000}},state)
        finished,outcome,paid,receipts = run(state,steps)
        self.assertEqual((outcome,finished.qp,finished.gp),('applied',32,500))
        self.assertEqual(finished.xp2,{})
        self.assertEqual(finished.items,{SHORTBOW:1,BRONZE_ARROW:79,AIR:80,MIND:80})
        self.assertEqual(paid,{f'item:{BRONZE_ARROW}':1})
        self.assertEqual([r['action']['name'] for r in receipts],
                         ['mudfoot-start','outlaw-ranger','outlaw-mage','outlaw-warrior',
                          'mudfoot-report','background-turn-in'])
        self.assertNotIn('gp',receipts[2]['changes'])
        self.assertEqual(run(finished,steps)[:3],(finished,'blocked',{}))

    def test_background_cost_rolls_back_if_unaffordable_and_grants_once(self):
        action = Action('background-quest',item='goblin-diplomacy')
        state = State(qp=27,gp=43,certified=[action.item],options={'background_gp_spend':{action.item:44}})
        self.assertEqual(run(state,[action])[:3],(state,'blocked',{}))
        state.gp = 44
        done,outcome,paid,_ = run(state,[action])
        self.assertEqual((outcome,paid,done.gp,done.qp),('applied',{'gp':44},0,32))
        self.assertEqual(run(done,[action])[:3],(done,'blocked',{}))

    def test_observed_witch_xp_roundtrip(self):
        state = State(membership=True,member_world=True,certified=[WITCH],xp2={'hitpoints':2308})
        done,outcome,_,_ = run(state,[Action('background-quest',item=WITCH)])
        self.assertEqual(outcome,'applied')
        self.assertEqual(observation(done,scenario('witch-frame',0),1,{})['facts']['xp:hitpoints'],
                         {'status':'VERIFIED','value':7479})

    def test_expanded_case_contracts(self):
        source = Path(__file__).with_name('paired-scenarios.json')
        cases = expanded(source)
        self.assertEqual(len(cases),191)
        for case in cases[-6:]:
            if case['expect']:
                self.assertEqual(reference_episode(case,65)['feasibility'],case['expect'],case['id'])

    def test_claims_are_compared_to_independent_rewards(self):
        case = scenario('bad-reward',123,qp=31,iron=True,gp=11500,certified=[MUDFOOT])
        result,_ = episode(case,lambda _: {'status':'CHECKPOINT','steps':[{
            'id':f'quest:{MUDFOOT}','spendIfSelected':{},'forecastOnly':{'gp':900,'qp':1}}]},1)
        self.assertEqual(result['final']['gp'],12000)
        self.assertEqual(result['metrics']['background_reward_differences'],1)
        self.assertEqual(result['metrics']['background_coverage_differences'],1)


if __name__ == '__main__':
    unittest.main()
