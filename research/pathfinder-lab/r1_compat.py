"""PF-E02-R1 observation and state-debit translation over the frozen lab."""
import e02_compat
from bridge import verified

PATCHES = 'state:ds1:hull-patches'
SEAWORTHY = 'state:ds1:seaworthy'
REPAIRS = ('ds1:ship', 'ds1:repair-again')


def observation(state, scenario, revision, masks):
    frame = e02_compat.observation(state, scenario, revision, masks)
    facts = frame['facts']
    facts.pop(SEAWORTHY, None)
    if PATCHES not in masks and SEAWORTHY not in masks:
        facts[PATCHES] = verified(state.repairs)
    elif PATCHES in masks and masks[PATCHES]['status'] in ('VERIFIED', 'CONFLICT'):
        facts[PATCHES] = masks[PATCHES]
    elif PATCHES not in masks and masks.get(SEAWORTHY) == verified(1):
        facts[PATCHES] = verified(3)
    else:
        facts.pop(PATCHES, None)
    return frame


def reference_observation(state, scenario, revision, masks):
    """Expose the same probe evidence through the historical binary port."""
    frame = e02_compat.observation(state, scenario, revision, masks)
    if PATCHES in masks:
        frame['facts'].pop(PATCHES, None)
        frame['facts'].pop(SEAWORTHY, None)
        if masks[PATCHES]['status'] == 'CONFLICT':
            frame['facts'][SEAWORTHY] = {'status': 'CONFLICT'}
    return frame


def run(state, actions):
    after, outcome, debits, receipts = e02_compat.run(state, actions)
    if SEAWORTHY in debits:
        # The historical adapter reports one binary transition. R1 reports observed patches lost.
        debits = {key: amount for key, amount in debits.items() if key != SEAWORTHY}
        debits[PATCHES] = state.repairs - after.repairs
    return after, outcome, debits, receipts
