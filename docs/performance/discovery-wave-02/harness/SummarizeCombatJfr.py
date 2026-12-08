"""Summarize JDK 11 JFR JSON for the Best in Bank worker."""
from collections import Counter
import json
import sys

KINDS = (
    ("jdk.ExecutionSample", "sampledThread"),
    ("jdk.ObjectAllocationInNewTLAB", "eventThread"),
    ("jdk.ObjectAllocationOutsideTLAB", "eventThread"),
)
NAMES = ("BestBankPlanner", "HybridBankPlanner", "FeralGearLabBestBank", "TptOptimizerBridge",
         "GearOptimizer", "BankEvidence", "BestBankDiagnosis", "HybridTransitions")

with open(sys.argv[1], encoding="utf-8") as source:
    events = json.load(source)["recording"]["events"]
for kind, field in KINDS:
    selected = [e["values"] for e in events if e["type"] == kind
                and (e["values"].get(field) or {}).get("javaName") == "TrashPanda-Bank-Preload"]
    counts = Counter()
    methods = Counter()
    for event in selected:
        frames = [
            frame["method"]["type"]["name"].replace("/", ".") + "." + frame["method"]["name"]
            for frame in (event.get("stackTrace") or {}).get("frames", [])
        ]
        counts.update(name for name in NAMES if any(name in frame for frame in frames))
        first = next((frame for frame in frames if frame.startswith(("gg.feral", "com.feralenterprises"))), None)
        if first:
            methods[first] += 1
    print(f"{kind}: {len(selected)} worker records")
    for name in NAMES:
        print(f"  {name}: {counts[name]}")
    print("  First application frames:")
    for method, count in methods.most_common(6):
        print(f"    {method}: {count}")
