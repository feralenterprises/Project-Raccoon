"""Closed-loop evaluation against oracle-owned outcomes."""
import argparse
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from copy import deepcopy
from dataclasses import asdict
from hashlib import sha256
import json
from pathlib import Path
import platform
import statistics
import subprocess
import sys
from time import perf_counter_ns

from bridge import observation, translate
from reference import impossible, next_action
from scenarios import load_state
from transport import ContractError, candidate
from world import GOAL, MUDFOOT, WITCH, AIR, NAIL, SHIELD, VERSION, changes, run

ENGINE002 = '870a5ae1c436abf509d1df330609e3fde03553bc'
DIGEST002 = '26f65ff197dfc8b6bbc660c20f9eb275dc8749693da0b3743705e338ba022bab'


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


def dump(path, data):
    path.write_text(json.dumps(data, indent=2, sort_keys=True)+'\n')


def identity(frame):
    return json.dumps({k:v for k,v in frame.items() if k!='revision'},sort_keys=True)


def events(state, scenario, turn, consumed, recommendation=None, reference_action=None):
    fired = []
    triggers = {f'turn:{turn}'}
    triggers |= {f'after:{stage}' for stage, flag in [('start','started'),('melzar','melzar'),
                                                       ('ned','ned'),('sail','sailed')] if state.has(flag)}
    if recommendation:
        triggers.add(f'commit:{recommendation}')
    if reference_action and reference_action.name=='market':
        triggers.add(f'commit:market:{reference_action.item}')
        if reference_action.item == 960:
            triggers.add('commit:opt:plank-ge')
    for i, event in enumerate(scenario['events']):
        if i in consumed or event['trigger'] not in triggers:
            continue
        op = event['op']
        if op in ('world-f2p','membership-lapse'):
            state.member_world = False
            if op == 'membership-lapse':
                state.membership = False
        elif op == 'lose-shield':
            state.items.pop(SHIELD,None)
        elif op == 'lose-nails':
            state.items.pop(NAIL,None)
        elif op == 'price':
            state.prices[event['item']] = event['value']
        elif op == 'avoid-market':
            state.options['avoid_market'] = True
        elif op == 'abandon':
            state.set('abandoned')
        else:
            raise ValueError(f'bad event {op}')
        consumed.add(i)
        fired.append(event)
    state.validate()
    return fired


def reference_episode(case, limit):
    state = load_state(case)
    trace, spent, consumed = [], Counter(), set()
    for turn in range(1,limit+1):
        observed_events = events(state,case,turn,consumed)
        if state.done or state.has('abandoned'):
            break
        action = next_action(state)
        if action is None:
            trace.append({'turn':turn,'events':observed_events,'outcome':'no reference action'})
            break
        observed_events += events(state,case,turn,consumed,reference_action=action)
        state, outcome, debits, receipts = run(state,[action])
        spent.update(debits)
        trace.append({'turn':turn,'events':observed_events,'receipts':receipts,'outcome':outcome,'debits':debits})
        if outcome == 'blocked':
            break
    terminal = 'complete' if state.done else 'withdrawn' if state.has('abandoned') else 'unresolved'
    certificate = impossible(load_state(case))
    if certificate and terminal=='complete':
        raise RuntimeError(f'reference invalidated blocker proof: {case["id"]}')
    label = 'complete' if load_state(case).done else 'feasible' if state.done else (
        'withdrawn' if terminal=='withdrawn' else 'infeasible' if certificate else 'indeterminate')
    return {'terminal':terminal,'feasibility':label,'proof':certificate,'spend':dict(spent),
            'events':sorted(consumed),'turns':trace,'final':asdict(state)}


def episode(case, ask, limit):
    state = load_state(case)
    masks = deepcopy(case['masks'])
    consumed, seen = set(), set()
    trace, timings, totals, metrics = [], [], Counter(), Counter()
    completed_confirmation = False
    terminal = 'execution-limit'
    recovery_pending = False
    for turn in range(1,limit+1):
        fired = events(state,case,turn,consumed)
        if case.get('reveal_captain_at_map') and 'stage:ds1:captain' in masks and state.repairs == 3 and all(
                state.has(stage) for stage in ('melzar','thalzar','lozar')):
            del masks['stage:ds1:captain']
            fired.append({'op':'observe-captain','trigger':'map pieces and repaired ship observed'})
        if fired and not state.has('abandoned'):
            recovery_pending = True
            metrics['replan_triggers'] += 1
        if state.has('abandoned'):
            terminal = 'withdrawn'
            trace.append({'turn':turn,'events':fired,'outcome':terminal})
            break
        frame = observation(state,case,turn,masks)
        row = {'turn':turn,'events':fired,'request':frame,'truth_before':asdict(state)}
        trace.append(row)
        start = perf_counter_ns()
        try:
            reply = ask(frame)
        except ContractError as exc:
            terminal = 'contract-error'
            row['error'] = str(exc)
            timings.append((perf_counter_ns()-start)/1e6)
            break
        timings.append((perf_counter_ns()-start)/1e6)
        status = reply['status']
        row['reply'] = reply
        metrics['calls'] += 1
        metrics[f'plan:{status}'] += 1
        if 'readiness' in reply:
            metrics[f'basis:{reply["readiness"]["basis"]}'] += 1
            metrics[f'feasibility:{reply["feasibility"]["status"]}'] += 1
        if recovery_pending:
            metrics['replan_calls'] += 1
        if status=='COMPLETE':
            completed_confirmation = state.done
            terminal = 'complete' if state.done else 'false-complete'
            metrics['false_complete'] += int(not state.done)
            break
        if state.done:
            terminal = 'world-complete-unrecognized'
            metrics['unrecognized_complete'] += 1
            break
        first = reply['steps'][0] if reply['steps'] else None
        if masks and case.get('refreshable',True) and (status in ('NEEDS_EVIDENCE','CONFLICT') or
                      (status=='CHECKPOINT' and any(k in masks for k in ('world','membership')))):
            # The configured observation channel can be refreshed once. No truth leaks on initial observation.
            row['outcome'] = 'observer-refresh'
            row['refreshed'] = sorted(masks)
            metrics['evidence_refreshes'] += 1
            metrics['replan_triggers'] += 1
            masks.clear()
            recovery_pending = True
            continue
        if first is None:
            certificate = impossible(state)
            if certificate:
                row['proof'] = certificate
                terminal = 'world-blocker'
            else:
                terminal = 'planner-withheld'
            break
        key = first['id']
        if status == 'CHECKPOINT':
            row['checkpoint_policy'] = 'confirm if immediate world prerequisites pass'
        try:
            actions = translate(first,state)
        except ContractError as exc:
            row['error'] = str(exc)
            terminal = 'contract-error'
            break
        if actions is None:
            terminal = 'unmapped'
            row['unmapped_action'] = key
            break
        fingerprint = (identity(frame),key)
        if fingerprint in seen:
            terminal = 'deadlock'
            row['outcome'] = terminal
            metrics['repeated_unchanged'] += 1
            break
        seen.add(fingerprint)
        at_commit = events(state,case,turn,consumed,recommendation=key)
        if at_commit:
            row['commit_events'] = at_commit
            metrics['replan_triggers'] += 1
            recovery_pending = True
        world_before = asdict(state)
        state,outcome,debits,receipts = run(state,actions)
        receipt_id = f'{case["id"]}:1:{turn}:{key}'
        row.update(outcome=outcome, receipt_id=receipt_id, receipts=receipts, debits=debits,
                   truth_delta=changes(world_before,asdict(state)))
        totals.update(debits)
        if outcome == 'blocked':
            if at_commit:
                metrics['commit_race_blocks'] += 1
                continue
            reason = receipts[-1]['reason']
            if reason.startswith(('background quest completion unavailable','no further certified')):
                metrics['fixture_capability_blocks'] += 1
            else:
                metrics['world_rule_blocks'] += 1
            metrics['invalid_action'] += 1
            metrics['false_readiness'] += int(status=='READY')
            if masks and case.get('refreshable',True):
                row['refreshed_after_rejection'] = sorted(masks)
                masks.clear()
            recovery_pending = True
            metrics['replan_triggers'] += 1
        elif outcome == 'setback':
            metrics['setbacks'] += 1
            metrics['replan_triggers'] += 1
            recovery_pending = True
        else:
            metrics['applied'] += 1
            if key in ('opt:lozar-pay','opt:lozar-telegrab'):
                metrics[f'route:{key}'] += 1
            if recovery_pending and not at_commit:
                metrics['replan_progress'] += 1
                recovery_pending = False
        if outcome in ('applied','setback'):
            booked = first['spendIfSelected']
            deterministic_cost = {k:v for k,v in debits.items() if k != 'item:379'}
            if deterministic_cost != booked:
                row['spend_discrepancy'] = {'planner':booked,'world':deterministic_cost}
                if key.startswith('quest:'):
                    quest_id = key.removeprefix('quest:').removesuffix(':iron')
                    known = quest_id in world_before['options'].get('background_gp_spend',{})
                    metrics['background_observed_cost_difference' if known else
                            'background_coverage_differences'] += 1
                else:
                    metrics['repriced_actions' if at_commit else 'ledger_mismatch'] += 1
            if outcome == 'applied' and key in (f'quest:{WITCH}', f'quest:{MUDFOOT}'):
                reward = {'qp':state.qp-world_before['qp']}
                if key == f'quest:{WITCH}':
                    reward['xp:hitpoints'] = (state.xp2.get('hitpoints',0)-world_before['xp2'].get('hitpoints',0))//2
                else:
                    reward['gp'] = state.gp-world_before['gp']+debits.get('gp',0)
                    reward[f'item:{AIR}'] = state.items.get(AIR,0)-world_before['items'].get(AIR,0)
                row['background_reward_comparison'] = {'observed':reward,'planner':{
                    fact:first['forecastOnly'].get(fact,0) for fact in reward}}
                metrics[f'background_completed:{key}'] += 1
                if row['background_reward_comparison']['observed'] != row['background_reward_comparison']['planner']:
                    metrics['background_reward_differences'] += 1
            if key == 'ds1:elvarg' and debits.get('item:379',0):
                metrics['contingent_food_spent'] += debits['item:379']
            if outcome == 'applied' and key == 'opt:shield-ge' and state.has('oziach'):
                metrics['avoidable_shield_gp'] += debits.get('gp',0)
            if outcome == 'applied' and key == 'ds1:finish':
                gain = {'qp':state.qp-world_before['qp'],
                        **{f'xp:{k}':(state.xp2[k]-world_before['xp2'].get(k,0))//2 for k in ('strength','defence')}}
                if any(first['forecastOnly'].get(k) != v for k,v in gain.items()):
                    row['reward_discrepancy'] = {'expected':gain,'planner':first['forecastOnly']}
                    metrics['reward_mismatch'] += 1
            if outcome == 'applied' and key.startswith(('earn:','cash:')) and world_before['gp']>=12000 and all(
                    world_before['items'].get(i,0)>=q for i,q in {1791:1,1907:1,301:1,950:1,2347:1,1539:90,960:3}.items()):
                metrics['prefunded_earns'] += 1
    return {'id':case['id'],'seed':case['seed'],'terminal':terminal,'world_complete':state.done,
            'planner_confirmed':completed_confirmation,'events':sorted(consumed),
            'metrics':dict(metrics),'spend':dict(totals),'trace':trace,
            'final':asdict(state)},timings


def summarize(rows, times):
    feasible = [x for x in rows if x['reference']['feasibility']=='feasible']
    totals = Counter()
    for row in rows:
        totals.update(row['candidate']['metrics'])
    pair = [r for r in feasible if r['candidate']['world_complete'] and
            r['candidate']['events']==r['reference']['events']]
    deltas = [r['candidate']['spend'].get('gp',0)-r['reference']['spend'].get('gp',0) for r in pair]
    return {
        'cases':len(rows),'denominator':len(feasible),
        'candidate_completions':sum(x['candidate']['world_complete'] for x in feasible),
        'candidate_confirmed':sum(x['candidate']['planner_confirmed'] for x in feasible),
        'feasibility':dict(Counter(x['reference']['feasibility'] for x in rows)),
        'terminal':dict(Counter(x['candidate']['terminal'] for x in rows)),
        'metrics':dict(totals),'same_realized_events_paired_finishes':len(pair),
        'paired_gp_delta_total':sum(deltas),'paired_more_gp_count':sum(n>0 for n in deltas),
        'paired_less_gp_count':sum(n<0 for n in deltas),
        'latency_ms':{'n':len(times),'median':statistics.median(times),
                      'p95':sorted(times)[max(0,(95*len(times)+99)//100 - 1)],'max':max(times)} if times else {},
    }


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('scenarios',type=Path)
    cli.add_argument('--jar',type=Path,required=True)
    cli.add_argument('--commit',required=True)
    cli.add_argument('--adapter',type=Path,required=True)
    cli.add_argument('--adapter-sha256',required=True)
    cli.add_argument('--goal',choices=(GOAL,),default=GOAL)
    cli.add_argument('--jar-sha256',required=True)
    cli.add_argument('--catalog-sha256',required=True)
    cli.add_argument('--java',default='java')
    cli.add_argument('--limit',type=int,default=65)
    cli.add_argument('--jobs',type=int,default=1)
    cli.add_argument('--timeout',type=float,default=12)
    cli.add_argument('--out',type=Path,required=True)
    args = cli.parse_args()
    if args.jobs < 1 or args.limit < 1 or args.timeout <= 0:
        cli.error('jobs, limit, and timeout must be positive')
    if digest(args.adapter)!=args.adapter_sha256:
        cli.error('planner transport pin mismatch')
    if digest(args.jar)!=args.jar_sha256 or (args.commit==ENGINE002 and args.jar_sha256!=DIGEST002):
        cli.error('planner executable pin mismatch')
    catalog = subprocess.run([args.java,'-jar',str(args.jar),'catalog-sha'],capture_output=True,text=True,
                             check=True,timeout=args.timeout).stdout.strip()
    if catalog!=args.catalog_sha256:
        cli.error('catalog pin mismatch')
    suite = json.loads(args.scenarios.read_text())
    if not suite or len({case['id'] for case in suite})!=len(suite):
        cli.error('scenario suite empty or case IDs duplicate')
    witnesses = [reference_episode(case,args.limit) for case in suite]
    for case,witness in zip(suite,witnesses):
        if case['expect'] and case['expect']!=witness['feasibility']:
            cli.error(f'{case["id"]} reference expectation failed: {witness["feasibility"]}')
    args.out.mkdir(parents=True,exist_ok=False)
    dump(args.out/'manifest.json',{'world':VERSION,'scenario_sha256':digest(args.scenarios),
         'source_sha256':{p.name:digest(p) for p in sorted(Path(__file__).parent.glob('*.py'))},
         'engine_commit':args.commit,'jar_sha256':args.jar_sha256,'catalog_sha256':catalog,
         'goal':args.goal,'adapter_sha256':args.adapter_sha256,'limit':args.limit,'jobs':args.jobs,'timeout':args.timeout,'platform':platform.platform(),
         'python':sys.version,'java':subprocess.run([args.java,'-version'],capture_output=True,text=True,
                                                   check=True).stderr.strip()})

    planner = candidate(args.jar,args.adapter,catalog,args.java,args.timeout)

    def ask(frame):
        return planner(frame,args.goal)

    rows, timings = [], []
    with ThreadPoolExecutor(max_workers=args.jobs) as executor, (args.out/'trace.jsonl').open('w') as output:
        for case,witness,(result,milliseconds) in zip(suite,witnesses,executor.map(lambda case:
                episode(case,ask,args.limit),suite)):
            row = {'scenario':case['id'],'reference':witness,'candidate':result,
                   'mode':'iron' if case['state']['iron'] else 'regular',
                   'entitlement':'member' if case['state']['membership'] else 'f2p'}
            output.write(json.dumps(row,sort_keys=True,separators=(',',':'))+'\n')
            rows.append(row)
            timings.extend(milliseconds)
    report = summarize(rows,timings)
    report['cohorts'] = {name:summarize([row for row in rows if (
        'legacy' if row['scenario'].startswith('legacy-') else 'random' if row['scenario'].startswith('rng-')
        else 'regression')==name],[]) for name in ('regression','random','legacy')}
    report['subgroups'] = {value:summarize([row for row in rows if row[field]==value],[])
                           for field,values in [('mode',('iron','regular')),('entitlement',('member','f2p'))]
                           for value in values}
    dump(args.out/'summary.json',report)
    print(json.dumps(report,indent=2))


if __name__=='__main__':
    main()
