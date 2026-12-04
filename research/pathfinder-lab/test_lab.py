import json
from copy import deepcopy
from dataclasses import asdict
import unittest

from bridge import observation, translate
from evaluate import episode, reference_episode
from reference import impossible
from scenarios import fixed, randomized, scenario, QUESTLINE, PREP, MAP
from world import Action, AIR, BAR, FOOD, HAMMER, KIT, LAW, NAIL, PLANK, SHIELD, State, TIERS, run, xp_at


class WorldRules(unittest.TestCase):
    def apply(self, s, *names):
        result, outcome, ledger, receipts = run(s,[Action(n) for n in names])
        self.assertEqual(outcome,'applied',receipts)
        return result, ledger

    def denied(self,s,*actions):
        original = deepcopy(asdict(s))
        after, outcome, debit, _ = run(s,actions)
        self.assertEqual(outcome,'blocked')
        self.assertEqual(debit,{})
        self.assertEqual(asdict(after),original)
        self.assertEqual(asdict(s),original)

    def test_qp_boundary_and_dialogues(self):
        self.denied(State(qp=31),Action('guildmaster-start'))
        s,_ = self.apply(State(qp=32),'guildmaster-start')
        self.denied(s,Action('guildmaster-brief'))
        s,_ = self.apply(s,'oziach-brief','guildmaster-brief')
        self.assertTrue(s.has('maze-key'))
        s,_ = self.apply(s,'duke-shield')
        self.assertEqual(s.items[SHIELD],1)

    def test_maze_and_oracle(self):
        s = State(flags=QUESTLINE[:],items=dict(KIT))
        self.denied(s,Action('demon'))
        s,_ = self.apply(s,*TIERS,'maze-chest')
        self.denied(s,Action('oracle-chest'))
        s,debit = self.apply(s,'ask-oracle','oracle-door','oracle-chest')
        self.assertEqual(debit,{f'item:{k}':1 for k in KIT})
        self.assertTrue(s.has('thalzar'))
        self.denied(s,Action('oracle-door'))

    def test_payment_and_spell(self):
        self.denied(State(gp=9999,flags=QUESTLINE[:]),Action('pay-wormbrain'))
        s,debit = self.apply(State(gp=10000,flags=QUESTLINE[:]),'pay-wormbrain')
        self.assertEqual((s.gp,debit),(0,{'gp':10000}))
        spell = State(flags=QUESTLINE[:],items={LAW:1,AIR:1},xp2={'magic':2*xp_at(32)},options={'ranged':True})
        self.denied(spell,Action('telegrab-lozar'))
        spell.xp2['magic'] = 2*xp_at(33)
        s,debit = self.apply(spell,'telegrab-lozar')
        self.assertEqual(debit,{f'item:{LAW}':1,f'item:{AIR}':1})
        self.assertEqual(s.xp2['magic'],2*(xp_at(33)+43))
        spell.items[AIR]=0
        spell.options['air_staff']=True
        _,debit = self.apply(spell,'telegrab-lozar')
        self.assertEqual(debit,{f'item:{LAW}':1})

    def test_shop_access_and_smith(self):
        s = State(iron=True,prices={NAIL:1},items={HAMMER:1,BAR:6},xp2={'smithing':2*xp_at(34)})
        self.denied(s,Action('market',90,NAIL))
        self.denied(s,Action('buy-nails',90))
        outcome, status, debit, _ = run(s,[Action('smith-nails',6)])
        self.assertEqual(status,'applied')
        self.assertEqual(outcome.items[NAIL],90)
        self.assertEqual(outcome.xp2['smithing'],s.xp2['smithing']+450)
        self.assertEqual(debit,{f'item:{BAR}':6})
        s.membership=s.member_world=True
        self.assertEqual(run(s,[Action('buy-nails',90)])[2],{'gp':270})

    def test_f2p_mill_service_and_partial_repair(self):
        s = State(flags=QUESTLINE[:],items={1511:12,HAMMER:1,NAIL:90},gp=2300)
        self.denied(s,Action('mill-planks',3))
        s,_,_,_ = run(s,[Action('buy-ship'),Action('mill-planks',3),Action('repair')])
        self.assertEqual(s.repairs,1)
        self.denied(s,Action('mill-planks'),Action('repair'))
        s,debit = self.apply(s,'repair','repair')
        self.assertEqual(s.repairs,3)
        self.assertEqual(debit,{f'item:{NAIL}':60,f'item:{PLANK}':2})

    def test_atomic_rollback(self):
        s = State(gp=2000,flags=QUESTLINE[:],items={HAMMER:1,NAIL:89,PLANK:3})
        self.denied(s,Action('buy-ship'),Action('repair'),Action('repair'),Action('repair'))

    def test_fight_failure_then_shortcut_and_turnin(self):
        origin = State(flags=[*QUESTLINE,*MAP,'ship-owned'],repairs=3,
                       items={FOOD:10},options={'forced_failures':1,'fight_food':4})
        s,_ = self.apply(origin,'sail','open-wall')
        s,status,debit,_ = run(s,[Action('fight-elvarg')])
        self.assertEqual((status,s.location,s.repairs,s.items[FOOD]),('setback','mainland',0,6))
        self.assertEqual(debit,{f'item:{FOOD}':4})
        self.denied(s,Action('oziach-report'))
        s,_ = self.apply(s,'return-via-wall','fight-elvarg','oziach-report')
        self.assertEqual((s.qp,s.xp2['strength'],s.xp2['defence']),(34,37300,37300))
        self.denied(s,Action('oziach-report'))

    def test_ship_repair_after_leave_without_shortcut(self):
        s,_ = self.apply(State(flags=[*QUESTLINE,*MAP,'ship-owned'],repairs=3,items=dict(PREP)),
                         'sail','leave-island')
        self.denied(s,Action('return-via-wall'))
        self.denied(s,Action('sail'))
        s,debits = self.apply(s,'repair','repair','repair','sail')
        self.assertEqual(debits,{f'item:{NAIL}':90,f'item:{PLANK}':3})
        self.assertEqual(s.location,'crandor')

    def test_reward_once(self):
        s = State(stronghold=True,certified=['cooks-assistant'])
        s,_ = self.apply(s,'claim-stronghold')
        self.denied(s,Action('claim-stronghold'))
        s,status,_,_ = run(s,[Action('background-quest',item='cooks-assistant')])
        self.assertEqual((status,s.qp,s.xp2['cooking']),('applied',33,600))
        self.denied(s,Action('background-quest',item='cooks-assistant'))


class Harness(unittest.TestCase):
    def test_frozen_generation_and_independent_certificates(self):
        self.assertEqual(list(randomized(451,8)),list(randomized(451,8)))
        self.assertNotEqual(list(randomized(451,8)),list(randomized(452,8)))
        for row in fixed():
            if row['expect']:
                self.assertEqual(reference_episode(row,65)['feasibility'],row['expect'],row['id'])
        self.assertIsNone(impossible(State(gp=0,coin_runs=1)))

    def test_frame_freshness_and_global_balance(self):
        case = scenario('unit',3, masks={'inventory':{'status':'STALE'}})
        from scenarios import load_state
        s = load_state(case)
        frame = observation(s,case,1,case['masks'])
        self.assertEqual(frame['containers']['inventory'],{'coverage':'STALE','items':{}})
        self.assertNotIn('state',frame)
        self.assertEqual(observation(s,case,2,{})['containers']['inventory']['items']['item:995'],s.gp)

    def test_false_complete(self):
        case = scenario('unit',1)
        result,_ = episode(case,lambda frame:{'status':'COMPLETE','steps':[]},10)
        self.assertEqual(result['terminal'],'false-complete')
        self.assertEqual(result['metrics']['false_complete'],1)

    def test_ready_block_and_deadlock(self):
        case = scenario('unit',1,qp=31)
        reply = {'status':'READY','steps':[{'id':'ds1:start','spendIfSelected':{}}]}
        result,_ = episode(case,lambda frame:reply,10)
        self.assertEqual(result['terminal'],'deadlock')
        self.assertEqual(result['metrics']['false_readiness'],1)

    def test_forecast_is_not_world_truth(self):
        case = scenario('unit',1)
        reply = {'status':'READY','steps':[{'id':'ds1:start','spendIfSelected':{'gp':25},
                 'forecastOnly':{'gp':9000,'quest:dragon-slayer-i':1}}]}
        result,_ = episode(case,lambda frame:reply,1)
        self.assertFalse(result['world_complete'])
        self.assertEqual(result['final']['gp'],12000)
        self.assertEqual(result['metrics']['ledger_mismatch'],1)

    def test_advice_needs_mapping_and_quantity(self):
        from transport import ContractError
        self.assertIsNone(translate({'id':'future:unknown'},State()))
        with self.assertRaises(ContractError):
            translate({'id':'opt:nails-smith','forecastOnly':{f'item:{NAIL}':91}},State())

    def test_refresh_and_commit_race(self):
        case = scenario('unit',1,gp=205,events=[{'trigger':'commit:opt:plank-ge','op':'price','item':960,'value':300}],
                        masks={'inventory':{'status':'STALE'}})
        frames=[]
        def ask(frame):
            frames.append(frame)
            if len(frames)==1:
                return {'status':'NEEDS_EVIDENCE','steps':[]}
            return {'status':'READY','steps':[{'id':'opt:plank-ge','forecastOnly':{'item:960':1},
                                              'spendIfSelected':{'gp':205}}]}
        result,_ = episode(case,ask,3)
        self.assertEqual(frames[1]['facts']['price:960']['value'],205)
        self.assertEqual(frames[2]['facts']['price:960']['value'],300)
        self.assertEqual(result['metrics']['commit_race_blocks'],1)
        self.assertEqual(result['spend'],{})


if __name__=='__main__':
    unittest.main()
