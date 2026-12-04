from copy import deepcopy
import unittest

from interface_adapter import ACTION_MODEL, SCHEMA, ContractError, normalize


class InterfaceAdapterTests(unittest.TestCase):
    def setUp(self):
        self.goal = 'quest:dragon-slayer-i'
        self.catalog = 'a'*64
        self.fence = {'authority':'test','account':'profile','epoch':1,'revision':2}
        self.reply = {
            'schema':SCHEMA,'type':'PLAN_RESPONSE','requestId':'profile:2',
            'goal':{'mode':'GOAL','id':self.goal},'fence':dict(self.fence),
            'knowledge':{'catalogSha256':self.catalog,'actionModelSha256':ACTION_MODEL},
            'status':'CHECKPOINT','readiness':{'basis':'ROUTE'},
            'feasibility':{'status':'FEASIBLE'},'observe':['stage:ds1:captain'],
            'recommendation':{'actionId':'ds1:elvarg','readyNow':False,'confirm':['fight']},
            'route':[{'index':0,'projection':'RECOMMENDED','actionId':'ds1:elvarg','kind':'ATTEMPT',
                      'requires':{},'consumes':{},'produces':{'stage:ds1:elvarg':1}},
                     {'index':1,'projection':'FORECAST','actionId':'ds1:finish','kind':'EXACT',
                      'requires':{'stage:ds1:elvarg':1},'consumes':{},'produces':{'qp':2}}]
        }

    def normalized(self, reply):
        return normalize(reply,self.fence,self.goal,'profile:2',self.catalog)

    def test_preserves_confirmation_and_ordered_forecast(self):
        answer = self.normalized(self.reply)
        self.assertEqual(answer['status'],'CHECKPOINT')
        self.assertEqual(answer['steps'][0]['id'],'ds1:elvarg')
        self.assertEqual(answer['steps'][1]['forecastOnly'],{'qp':2})
        self.assertEqual(answer['interface']['recommendation']['confirm'],['fight'])
        self.assertEqual(answer['interface']['observe'],['stage:ds1:captain'])

    def test_wrong_fence_or_recipe_is_rejected(self):
        wrong = deepcopy(self.reply)
        wrong['fence']['revision']=1
        with self.assertRaisesRegex(ContractError,'fence'):
            self.normalized(wrong)
        wrong = deepcopy(self.reply)
        wrong['knowledge']['actionModelSha256']='b'*64
        with self.assertRaisesRegex(ContractError,'knowledge'):
            self.normalized(wrong)

    def test_projection_cannot_be_promoted_to_recommendation(self):
        wrong = deepcopy(self.reply)
        wrong['route'][0]['projection']='FORECAST'
        with self.assertRaisesRegex(ContractError,'projection'):
            self.normalized(wrong)


if __name__ == '__main__':
    unittest.main()
