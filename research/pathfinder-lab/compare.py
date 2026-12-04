"""Compare frozen pairs and extract first failure evidence from closed-loop JSONL."""
import argparse
from collections import Counter
import csv
import json
from pathlib import Path

from evaluate import dump


def load(directory):
    meta=json.loads((directory/'manifest.json').read_text())
    rows=[json.loads(line) for line in (directory/'trace.jsonl').open()]
    summary=json.loads((directory/'summary.json').read_text())
    return meta,rows,summary


def plan_reason(row):
    reply = row.get('reply',{})
    return (reply.get('feasibility',{}).get('reasons') or reply.get('reasons') or [])


def first_issue(result):
    for row in result['trace']:
        reply = row.get('reply',{})
        offer = (reply.get('steps') or [{}])[0]
        if (row.get('outcome')=='blocked' or 'spend_discrepancy' in row or 'reward_discrepancy' in row or
                'unmapped_action' in row or 'error' in row or (reply.get('status') in ('NEEDS_EVIDENCE','CONFLICT')
                and 'refreshed' not in row)):
            receipt = (row.get('receipts') or [{}])[-1]
            return {'turn':row['turn'],'offered':offer.get('id'),'status':reply.get('status'),
                    'reason':receipt.get('reason') or row.get('unmapped_action') or row.get('error') or '; '.join(plan_reason(row)),
                    'debit_comparison':row.get('spend_discrepancy'),'receipt_id':row.get('receipt_id')}
    return None


def compare(left, right, output, allow_transport_change=False):
    left_meta,left_rows,left_summary=load(left)
    right_meta,right_rows,right_summary=load(right)
    for key in ('world','scenario_sha256','source_sha256','catalog_sha256','goal','limit','timeout'):
        if left_meta[key]!=right_meta[key]:
            raise ValueError(f'controlled input differs: {key}')
    adapters = [left_meta['adapter_sha256'],right_meta['adapter_sha256']]
    if adapters[0]!=adapters[1] and not allow_transport_change:
        raise ValueError('controlled input differs: adapter_sha256')
    if len(left_rows)!=len(right_rows):
        raise ValueError('different trace row counts')
    counters, receipts, pairs = Counter(), [], []
    for a,b in zip(left_rows,right_rows):
        if a['scenario']!=b['scenario'] or a['candidate']['seed']!=b['candidate']['seed'] or a['reference']!=b['reference']:
            raise ValueError('world, seed or case witness mismatch')
        base, trial = a['candidate'],b['candidate']
        eligible=a['reference']['feasibility']
        if eligible=='feasible':
            success=(base['world_complete'],trial['world_complete'])
            counters[{(True,True):'both',(True,False):'baseline_only',(False,True):'candidate_only',
                      (False,False):'neither'}[success]]+=1
        if a['scenario'].startswith('captain-hidden-'):
            counters['hidden_captain_cases']+=1
            counters['hidden_captain_baseline_complete']+=int(base['world_complete'])
            counters['hidden_captain_candidate_complete']+=int(trial['world_complete'])
            for label, result in [('baseline',base),('candidate',trial)]:
                counters[f'hidden_captain_{label}_unknown_plan_steps']+=sum(
                    'stage:ds1:captain' not in turn.get('request',{}).get('facts',{}) and bool(turn.get('reply',{}).get('steps'))
                    for turn in result['trace'])
        same_events=base['events']==trial['events']
        gp_base,gp_trial=base['spend'].get('gp',0),trial['spend'].get('gp',0)
        if eligible=='feasible' and base['world_complete'] and trial['world_complete'] and same_events:
            counters['paired_same_events_complete']+=1
            counters['paired_gp_candidate_minus_baseline']+=gp_trial-gp_base
        pairs.append({'scenario':a['scenario'],'seed':base['seed'],'mode':a['mode'],'entitlement':a['entitlement'],
                      'feasibility':eligible,'baseline_terminal':base['terminal'],'candidate_terminal':trial['terminal'],
                      'baseline_plans':base['metrics'].get('calls',0),'candidate_plans':trial['metrics'].get('calls',0),
                      'baseline_spent_gp':gp_base,'candidate_spent_gp':gp_trial,'same_scenario_events':same_events})
        for side,result in [('baseline',base),('candidate',trial)]:
            issue=first_issue(result)
            if issue or result['terminal'] not in ('complete','withdrawn'):
                receipts.append({'scenario':a['scenario'],'engine':side,'terminal':result['terminal'],
                                 'feasibility':eligible,'first_issue':issue})
    output.mkdir(parents=True,exist_ok=False)
    with (output/'pairs.csv').open('w',newline='') as f:
        writer=csv.DictWriter(f,fieldnames=list(pairs[0]))
        writer.writeheader()
        writer.writerows(pairs)
    dump(output/'first-issues.json',receipts)
    dump(output/'comparison.json',{'scenario_sha256':left_meta['scenario_sha256'],
         'baseline_commit':left_meta['engine_commit'],'candidate_commit':right_meta['engine_commit'],
         'adapter_sha256':{'baseline':adapters[0],'candidate':adapters[1]},
         'paired':dict(counters),'baseline':left_summary,'candidate':right_summary})


if __name__=='__main__':
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('baseline',type=Path)
    cli.add_argument('candidate',type=Path)
    cli.add_argument('output',type=Path)
    cli.add_argument('--allow-transport-change',action='store_true',
                     help='permit a declared protocol adapter change; world, suite and witnesses must still match')
    args=cli.parse_args()
    compare(args.baseline,args.candidate,args.output,args.allow_transport_change)
