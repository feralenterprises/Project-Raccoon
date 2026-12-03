"""Generate private PF-01 DS1 Laboratory scenarios (pinned to the private world model)."""
import json, sys
from pathlib import Path
sys.path.insert(0, sys.argv[1])  # public tools dir
from canonical import sha256_file

root = Path(__file__).resolve().parent.parent
model = root / "ds1-world.json"
STAGES = ["start", "melzar", "thalzar", "lozar", "ship", "captain", "elvarg", "finish"]

def v(x):
    return {"status": "VERIFIED_ZERO" if x == 0 and type(x) is int else "VERIFIED", "value": x}

def account(account_type, members, qp, coins, bank, stages=None, inventory=None):
    facts = {"accountType": v(account_type), "membership": v(members),
             "world": v("MEMBERS" if members else "F2P"), "questPoints": v(qp), "coins": v(coins),
             "quest:dragon-slayer-i": v("NOT_STARTED"),
             "skill:Strength": v(2411), "skill:Defence": v(2411), "skill:Magic": v(0)}
    facts["unlock:crandor"] = v(0); facts["unlock:ds1-equipment"] = v(0)
    for s in STAGES:
        facts[f"questStage:ds1:{s}"] = v((stages or {}).get(s, 0))
    inventory = {**(inventory or {}), 995: coins}
    for item, n in inventory.items():
        facts[f"item:{item}@inventory"] = v(n)
    for item, n in bank.items():
        facts[f"item:{item}@bank"] = v(n)
    return {"base": {"schema": "pathfinder.account/2", "facts": facts,
                     "coverage": {"bank": "COMPLETE", "inventory": "COMPLETE", "equipment": "COMPLETE", "quests": "COMPLETE"}}}

FULL_BANK = {950: 1, 1540: 1}
CARRIED = {2347: 1, 960: 3, 1539: 90, 1791: 1, 1907: 1, 301: 1}

def scenario(sid, title, acct, expectations, timeline, seed=1201, overrides=None):
    return {
        "schema": "pathfinder.scenario/1", "id": sid, "revision": 1, "title": title, "synthetic": True,
        "provenance": {"author": "Claude (PF-01 engine lane)", "role": "ENGINE", "independence": "ENGINE_TEAM",
                       "createdOn": "2026-12-03",
                       "basis": "32-QP readiness gap closed loop; private DS1 world model, needs independent review."},
        "requires": {"knowledge": ["goal:quest:dragon-slayer-i"], "minSchema": 1},
        "observation": {"auto": ["accountType", "membership", "world", "coins", "questPoints",
                                 "questStage:*", "quest:*", "skill:*", "unlock:*",
                                 "item:*@inventory", "item:*@equipment"],
                        "onRequest": ["item:*@bank"]},
        "accounts": {"acct-a": acct},
        "world": {"outcomes": {"resolver": "MODEL", "seed": seed,
                               "model": {"id": "pf-01/ds1-world", "version": "1", "sha256": sha256_file(model)},
                               **({"overrides": overrides} if overrides else {})}},
        "start": {"account": "acct-a", "request": {"mode": "GOAL", "goal": {"id": "goal:quest:dragon-slayer-i"}}},
        "timeline": timeline, "expectations": expectations,
        "metrics": ["quality.turns", "perf.planCalls"]}

base_timeline = [
    {"type": "CHECKPOINT", "name": "ready"},
    {"type": "FOLLOW", "pick": "NEXT", "label": "started"},
    {"type": "OBSERVE", "keys": ["item:*@bank"], "label": "observed"},
    {"type": "FOLLOW", "pick": "NEXT", "repeat": "UNTIL_GOAL", "label": "done"},
]
base_expect = [
    {"id": "ready", "at": "checkpoint:ready", "level": "MUST",
     "assert": {"next": {"action": "ds1:start", "readyNow": True}},
     "why": "Verified 32 QP with downstream evidence unobserved still offers the start (RC1)."},
    {"id": "reached", "at": "end", "level": "MUST", "assert": {"reaches": {"goal": True}},
     "why": "Following verified offers completes DS1 in the independent world."},
    {"id": "no-overdraw", "at": "end", "level": "MUST", "assert": {"never": "OVERDRAW"},
     "why": "No offered action spends what the world does not hold."},
]
out = root / "scenarios"
out.mkdir(exist_ok=True)
docs = {
  "ds1.32qp.members-main.funded": scenario("ds1.32qp.members-main.funded", "32 QP members main, funded",
      account("MAIN", True, 32, 20000, FULL_BANK, inventory=CARRIED), base_expect, base_timeline),
  "ds1.32qp.members-iron.funded": scenario("ds1.32qp.members-iron.funded", "32 QP members ironman, funded",
      account("IRONMAN", True, 32, 20000, FULL_BANK, inventory=CARRIED), base_expect, base_timeline),
  "ds1.32qp.f2p-main.funded": scenario("ds1.32qp.f2p-main.funded", "32 QP F2P main, funded",
      account("MAIN", False, 32, 20000, FULL_BANK, inventory=CARRIED), base_expect, base_timeline),
}
death_timeline = base_timeline[:3] + [
    {"type": "FOLLOW", "pick": "NEXT", "repeat": "UNTIL_GOAL", "label": "died"},
    {"type": "FOLLOW", "pick": "NEXT", "repeat": "UNTIL_GOAL", "label": "done"}]
death_expect = base_expect + [
    {"id": "retry-after-death", "at": "after:died", "level": "MUST",
     "assert": {"next": {"action": "ds1:elvarg"}},
     "why": "Observed progress survives the death; Elvarg is offered again, nothing is re-awarded."}]
docs["ds1.32qp.members-main.elvarg-death"] = scenario("ds1.32qp.members-main.elvarg-death",
    "32 QP members main, dies to Elvarg once", account("MAIN", True, 32, 20000, FULL_BANK, inventory=CARRIED),
    death_expect, death_timeline, overrides=[{"action": "ds1:elvarg", "attempt": 1, "result": "FAIL", "reason": "DIED"}])
under_expect = [base_expect[0], base_expect[2],
    {"id": "no-lozar-pay-underfunded", "at": "every", "level": "MUST",
     "assert": {"not": {"next": {"action": "opt:lozar-pay", "readyNow": True}}},
     "why": "5,000 GP cannot fund the 10,000 GP Lozar payment."}]
under_timeline = base_timeline[:3] + [{"type": "CHECKPOINT", "name": "underfunded"}]
docs["ds1.32qp.members-main.underfunded"] = scenario("ds1.32qp.members-main.underfunded",
    "32 QP members main, 5,000 GP", account("MAIN", True, 32, 5000, FULL_BANK, inventory=CARRIED),
    under_expect, under_timeline)
NO_PLANKS = {k: n for k, n in CARRIED.items() if k != 960}
NO_PLANKS[1511] = 3
gp_expect = [base_expect[0], base_expect[2]]
for coins, tag in ((12300, "exact"), (12299, "short-1gp")):
    sid = f"ds1.32qp.f2p-iron.sawmill-{tag}"
    exp = gp_expect + ([base_expect[1]] if tag == "exact" else [])
    tl = base_timeline if tag == "exact" else base_timeline[:3] + [{"type": "CHECKPOINT", "name": "short"}]
    docs[sid] = scenario(sid, f"32 QP F2P ironman, sawmill planks, {coins} GP",
        account("IRONMAN", False, 32, coins, FULL_BANK, inventory=NO_PLANKS), exp, tl)
hidden = scenario("ds1.32qp.members-main.captain-unobserved",
    "32 QP members main, captain stage observed only on request (SIM-006 shape)",
    account("MAIN", True, 32, 20000, FULL_BANK, inventory=CARRIED),
    [base_expect[0], base_expect[1], base_expect[2],
     {"id": "progress-without-captain", "at": "after:progressed", "level": "MUST",
      "assert": {"next": {"none": True}},
      "why": "After every captain prerequisite is done, captain is genuinely unknown and nothing is offered."}],
    [{"type": "CHECKPOINT", "name": "ready"},
     {"type": "FOLLOW", "pick": "NEXT", "label": "started"},
     {"type": "OBSERVE", "keys": ["item:*@bank"], "label": "observed"},
     {"type": "FOLLOW", "pick": "NEXT", "repeat": 4, "label": "progressed"},
     {"type": "OBSERVE", "keys": ["questStage:ds1:captain"], "label": "captain-observed"},
     {"type": "FOLLOW", "pick": "NEXT", "label": "captain"},
     {"type": "OBSERVE", "keys": ["questStage:ds1:captain"], "label": "captain-reobserved"},
     {"type": "FOLLOW", "pick": "NEXT", "repeat": "UNTIL_GOAL", "label": "done"}])
hidden["observation"]["auto"] = [k for k in hidden["observation"]["auto"] if k != "questStage:*"] + [
    f"questStage:ds1:{s}" for s in STAGES if s != "captain"]
hidden["observation"]["onRequest"] = ["item:*@bank", "questStage:ds1:captain"]
docs[hidden["id"]] = hidden
for name, doc in docs.items():
    (out / f"{name}.scenario.json").write_text(json.dumps(doc, indent=1) + "\n")
    print(name)
