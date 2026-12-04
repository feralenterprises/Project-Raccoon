"""PF-01d public interface transport for the independent Pathfinder lab."""
import json
import re
import subprocess

SCHEMA = 'pathfinder.interface/1'
ACTION_MODEL = '6afb846e87c19098993eea51e25f8e0126a9bf01bd6dbc87d06f533704623e1f'
STATUSES = {'READY', 'CHECKPOINT', 'COMPLETE', 'NEEDS_EVIDENCE', 'CONFLICT', 'UNSUPPORTED', 'SEARCH_BUDGET'}
ID = re.compile(r'[a-z][a-z0-9:_-]{0,127}\Z')
FENCE = ('authority','account','epoch','revision')


class ContractError(ValueError):
    pass


def require(condition, message):
    if not condition:
        raise ContractError(message)


def normalize(response, account, goal, request_id, catalog_digest):
    require(isinstance(response,dict) and response.get('schema') == SCHEMA,'interface schema mismatch')
    require(response.get('requestId') == request_id,'interface request ID mismatch')
    if response.get('type') == 'ERROR':
        raise ContractError(f'interface error {response.get("code")}: {response.get("message")}')
    require(response.get('type') == 'PLAN_RESPONSE','missing interface plan response')
    fence = response.get('fence')
    require(isinstance(fence,dict) and fence == {k:account[k] for k in FENCE}
            and all(type(fence[k]) is type(account[k]) for k in FENCE),'interface fence mismatch')
    knowledge = response.get('knowledge')
    require(isinstance(knowledge,dict) and knowledge.get('catalogSha256') == catalog_digest
            and knowledge.get('actionModelSha256') == ACTION_MODEL,'interface knowledge pin mismatch')
    require(response.get('goal') == {'mode':'GOAL','id':goal},'interface goal mismatch')
    status, route = response.get('status'), response.get('route')
    require(isinstance(status,str) and status in STATUSES and isinstance(route,list),'invalid interface route')
    readiness, feas = response.get('readiness'), response.get('feasibility')
    require(isinstance(readiness,dict) and readiness.get('basis') in ('ROUTE','IMMEDIATE','NONE')
            and isinstance(feas,dict) and isinstance(feas.get('status'),str),'invalid interface readiness or feasibility')
    observe = response.get('observe')
    require(isinstance(observe,list) and all(isinstance(k,str) and ID.fullmatch(k) for k in observe),
            'invalid interface observation request')
    first = response.get('recommendation')
    if status in ('READY','CHECKPOINT'):
        require(bool(route) and isinstance(route[0],dict) and isinstance(first,dict)
                and first.get('actionId') == route[0].get('actionId')
                and first.get('readyNow') is (status=='READY'),'interface recommendation disagrees with route')
    else:
        require(first is None and not route,'interface offered action with no readiness')
    steps = []
    for index, row in enumerate(route):
        require(isinstance(row,dict) and row.get('index') == index
                and row.get('projection') == ('RECOMMENDED' if index == 0 else 'FORECAST'),
                'invalid interface route projection')
        action_id = row.get('actionId')
        require(isinstance(action_id,str) and ID.fullmatch(action_id),'invalid interface action identifier')
        for field in ('requires','consumes','produces'):
            quantities = row.get(field)
            require(isinstance(quantities,dict) and all(isinstance(k,str) and ID.fullmatch(k)
                    and type(v) is int and 0<v<=2**53-1 for k,v in quantities.items()),
                    f'invalid interface {field}')
        steps.append({'id':action_id,'kind':row.get('kind'),'requires':row['requires'],
                      'spendIfSelected':row['consumes'],'forecastOnly':row['produces']})
    return {'status':status,'steps':steps,'readiness':readiness,'feasibility':feas,
            'reasons':response.get('reasons',[]),'interface':{'observe':observe,'recommendation':first,
            'certainty':response.get('certainty'),'search':response.get('search')}}


def plan(jar, account, goal, catalog_digest, java='java', timeout=12):
    request_id = f'{account["account"]}:{account["revision"]}'
    message = {'schema':SCHEMA,'type':'PLAN_REQUEST','requestId':request_id,
               'account':account,'goal':{'mode':'GOAL','id':goal}}
    wire = json.dumps(message,allow_nan=False).encode()
    require(len(wire)<=2_000_000,'interface request exceeds cap')
    try:
        proc = subprocess.run([java,'-jar',str(jar),'interface'],input=wire,capture_output=True,
                              timeout=timeout)
        require(proc.returncode==0 and len(proc.stdout)<=2_000_000,'interface process failed or reply exceeds cap')
        response = json.loads(proc.stdout)
    except (OSError,subprocess.TimeoutExpired,UnicodeError,json.JSONDecodeError) as exc:
        raise ContractError('interface invocation or response parsing failed') from exc
    return normalize(response,account,goal,request_id,catalog_digest)
