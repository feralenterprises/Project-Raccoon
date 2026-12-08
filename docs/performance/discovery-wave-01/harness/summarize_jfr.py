"""Summarize JDK 11 JFR JSON without exporting machine paths or absolute event times."""
import json
import sys
from collections import Counter

EVENTS = [
    ('jdk.ExecutionSample', 'sampledThread'),
    ('jdk.ObjectAllocationInNewTLAB', 'eventThread'),
    ('jdk.ObjectAllocationOutsideTLAB', 'eventThread'),
    ('jdk.JavaMonitorWait', 'eventThread'),
]
METHODS = (
    'FixtureDispatcher.apply', 'ChroniclePanel.renderRows', 'CombatUi.icon',
    'AreaAveragingScaleFilter', 'PathfinderPanel.onSnapshot', 'GoalSession.rebuild', 'AccountStore.update',
)

def frame_names(value):
    return [
        frame['method']['type']['name'].replace('/', '.') + '.' + frame['method']['name']
        for frame in (value.get('stackTrace') or {}).get('frames', [])
    ]

def main():
    with open(sys.argv[1], encoding='utf-8') as source:
        events = json.load(source)['recording']['events']
    for kind, thread_key in EVENTS:
        selected = [event['values'] for event in events if event['type'] == kind]
        edt = [value for value in selected if (value.get(thread_key) or {}).get('javaName', '').startswith('AWT-EventQueue')]
        counts = Counter(match for value in edt for match in METHODS if any(match in frame for frame in frame_names(value)))
        print(f'{kind}: {len(selected)} total, {len(edt)} EDT')
        for match in METHODS:
            print(f'  {match}: {counts[match]}')

if __name__ == '__main__':
    main()
