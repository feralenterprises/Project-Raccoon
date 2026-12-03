"""PF-01 direct engine probes on hand-built DS1 frames (private). Prints readiness/feasibility per probe."""
import copy, json, subprocess, sys
jar = sys.argv[1]
base = json.load(open(__import__("pathlib").Path(__file__).resolve().parents[3] / "contract/fixtures/eligible-unknown-downstream.json"))["frame"]
V = lambda x: {"status": "VERIFIED", "value": x}
def frame(stages=None, facts=None, inv=None, bank=None, drop=(), **top):
    f = copy.deepcopy(base); f["account"] = "probe"
    for s, val in (stages or {}).items(): f["facts"][f"stage:ds1:{s}"] = V(val)
    for k in drop: f["facts"].pop(k, None)
    for k, val in (facts or {}).items(): f["facts"][k] = V(val)
    if inv is not None: f["containers"]["inventory"] = {"coverage": "COMPLETE", "items": inv}
    if bank is not None: f["containers"]["bank"] = {"coverage": "COMPLETE", "items": bank}
    if inv is not None and bank is not None: f["containers"]["equipment"] = {"coverage": "COMPLETE", "items": {}}
    if inv is not None: f["containers"]["inventory"]["items"]["item:995"] = f["facts"]["gp"]["value"]
    if not f["containers"]["inventory"]["items"].get("item:995"): f["containers"]["inventory"]["items"].pop("item:995", None)
    f.update(top); return f
def plan(f):
    p = subprocess.run(["java", "-jar", jar, "plan", "quest:dragon-slayer-i"], input=json.dumps(f), capture_output=True, text=True)
    if p.returncode: return {"error": p.stderr.strip()}
    return json.loads(p.stdout)
ALL = {"item:2347": 1, "item:960": 3, "item:1539": 90, "item:1791": 1, "item:1907": 1, "item:950": 1, "item:301": 1}
probes = {
 "P1 lozar verified done, start unobserved": frame(stages={"lozar": 1}, drop=["stage:ds1:start"], inv=ALL, bank={"item:1540": 1}, facts={"gp": 5000}),
 "P2 completed goal": frame(stages={s: 1 for s in ["start","melzar","thalzar","lozar","ship","captain","elvarg","finish"]}, facts={"quest:dragon-slayer-i": 1, "qp": 34}),
 "P3 completed quest, stages unobserved": frame(drop=["stage:ds1:"+s for s in ["start","melzar","thalzar","lozar","ship","captain","elvarg","finish"]], facts={"quest:dragon-slayer-i": 1, "qp": 34}),
 "P4 started, no shield anywhere (complete coverage)": frame(stages={"start": 1}, inv=ALL, bank={}, facts={"gp": 20000}),
 "P5 ship done, nails 0, planks 0": frame(stages={"start": 1, "ship": 1, "lozar": 1}, inv={"item:1791": 1, "item:1907": 1, "item:950": 1, "item:301": 1}, bank={"item:1540": 1}, facts={"gp": 0}),
 "P6 quest done but finish stage 0 (contradiction)": frame(facts={"quest:dragon-slayer-i": 1}),
 "P7 captain done, everything else unobserved except shield": frame(stages={"captain": 1}, drop=["stage:ds1:"+s for s in ["start","melzar","thalzar","lozar","ship","elvarg","finish"]], bank={"item:1540": 1}, inv={}),
 "P5b same, captain observed 0": frame(stages={"start": 1, "ship": 1, "lozar": 1, "captain": 0}, inv={"item:1791": 1, "item:1907": 1, "item:950": 1, "item:301": 1}, bank={"item:1540": 1}, facts={"gp": 0}),
 "P5c fresh-start variant: start 1, all later stages 0, captain unobserved": frame(stages={"start": 1}, inv=ALL, bank={"item:1540": 1}, facts={"gp": 20000}),
 "P8 elvarg done, finish 0": frame(stages={s: 1 for s in ["start","melzar","thalzar","lozar","ship","captain","elvarg"]}),
}
for name, f in probes.items():
    r = plan(f)
    if "error" in r: print(f"{name}: ERROR {r['error']}"); continue
    print(f"{name}:\n   readiness={r['readiness']} feasibility={r['feasibility']['status']} {r['feasibility']['reasons'][:3]}\n   steps={[s['id'] for s in r['steps']]} derived={r.get('derived')}")
