from collections import defaultdict
import csv
import math
from pathlib import Path
import statistics
import sys

out = csv.writer(sys.stdout, lineterminator="\n")
out.writerow(('mode','fixture','samples','p50_ms','p95_ms','max_ms','max_expansions'))
for mode,arg in zip(('warm','cold'),sys.argv[1:]):
    groups = defaultdict(list)
    lines = Path(arg).read_text().splitlines()
    start = next(index for index,line in enumerate(lines) if line.startswith('fixture,'))
    for row in csv.DictReader(lines[start:]):
        groups[row['fixture']].append((int(row['ns']),int(row['expansions'])))
    for fixture,rows in groups.items():
        elapsed = sorted(n/1e6 for n,_ in rows)
        out.writerow((mode,fixture,len(elapsed),round(statistics.median(elapsed),3),
                      round(elapsed[math.ceil(.95*len(elapsed))-1],3),round(max(elapsed),3),
                      max(n for _,n in rows)))
