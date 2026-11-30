"""Independent synthetic state transitions for the Pathfinder Laboratory."""
from copy import deepcopy
from fnmatch import fnmatchcase
from hashlib import sha256
import hmac

from canonical import canonical
from validate_scenarios import Invalid, apply_ops, check_account_state, resolve_base, xp_for

LOCATIONS = {"bank", "inventory", "equipment"}
COMBAT = ("Attack", "Strength", "Defence", "Hitpoints", "Ranged", "Prayer", "Magic")
SKILLS = (*COMBAT, "Runecraft", "Construction", "Agility", "Herblore", "Thieving",
          "Crafting", "Fletching", "Slayer", "Hunter", "Mining", "Smithing", "Fishing",
          "Cooking", "Firemaking", "Woodcutting", "Farming", "Sailing")
AUTO = ("skill:*", "item:*@inventory", "item:*@equipment", "world", "membership")
ON_REQUEST = ("item:*@bank", "quest:*", "questPoints")


def fresh(value):
    return {"status": "VERIFIED_ZERO" if type(value) is int and value == 0 else "VERIFIED", "value": value}


def matches(key, patterns):
    return any(fnmatchcase(key, pattern) for pattern in patterns)


def quantity(state, key):
    evidence = state["facts"].get(key)
    if evidence is None:
        if key.startswith("item:") and state["coverage"].get(key.partition("@")[2]) == "COMPLETE":
            return 0
        raise Invalid("UNKNOWN_BASE", key)
    if evidence["status"] == "VERIFIED_ABSENT":
        return 0
    if evidence["status"] not in ("VERIFIED", "VERIFIED_ZERO") or type(evidence["value"]) is not int:
        raise Invalid("UNKNOWN_BASE", key)
    return evidence["value"]


def change(state, operations, quest_tags):
    facts, coverage = state["facts"], state["coverage"]
    for op in operations:
        if op["op"] == "setLevelsAtLeast":
            skills = op["skills"]
            skills = COMBAT if skills == "COMBAT" else SKILLS if skills == "ALL" else skills
            for skill in skills:
                key = f"skill:{skill}"
                old = facts.get(key, {})
                current = old.get("value", 0) if old.get("status") in ("VERIFIED", "VERIFIED_ZERO") else 0
                facts[key] = fresh(max(current, xp_for(op["level"])))
        elif op["op"] == "completeQuestsWhere":
            if op["tag"] not in quest_tags:
                raise Invalid("KNOWLEDGE", f"unknown quest tag {op['tag']}")
            for quest in quest_tags[op["tag"]]:
                facts[quest] = fresh("COMPLETE")
        else:
            if op["op"] == "addCoins":
                quantity(state, "coins")
            elif op["op"] == "addItem":
                quantity(state, f"item:{op['item']}@{op.get('location', 'bank')}")
            apply_ops(facts, coverage, [op], "world", strict_arith=True)
    check_account_state(facts, coverage, "world")


def conditions(rule, state):
    for key, value in rule.get("equals", {}).items():
        cell = state["facts"].get(key, {})
        if cell.get("status") not in ("VERIFIED", "VERIFIED_ZERO") or cell["value"] != value:
            return False
    return all(quantity(state, key) >= value for key, value in rule.get("atLeast", {}).items())


class World:
    def __init__(self, scenario, catalog, model):
        self.truth, self.seen, self.attempts, self.receipts = {}, {}, {}, {}
        self.violations = set()
        self.draws = []
        self.seed = scenario["world"]["outcomes"]["seed"]
        self.model = model
        self.overrides = {}
        for item in scenario["world"]["outcomes"].get("overrides", []):
            override_key = (item["action"], item["attempt"])
            if override_key in self.overrides or item["result"] != "FAIL" or not item.get("reason"):
                raise Invalid("OVERRIDE", f"invalid or duplicate override {override_key}")
            self.overrides[override_key] = item
        self.quest_tags = catalog.get("questTags", {})
        visibility = scenario.get("observation", {})
        self.auto = visibility.get("auto", AUTO)
        self.on_request = visibility.get("onRequest", ON_REQUEST)
        hidden = scenario["world"].get("truth", {})
        if hidden.keys() - scenario["accounts"].keys():
            raise Invalid("BAD_REFERENCE", "world truth includes an undefined account")
        for key, account in scenario["accounts"].items():
            base = resolve_base(account["base"], key)
            override = hidden.get(key, {})
            facts = deepcopy(base["facts"])
            facts.update(deepcopy(override.get("facts", {})))
            coverage = dict(base.get("coverage", {})) | override.get("coverage", {})
            state = {"facts": facts, "coverage": coverage}
            change(state, account.get("ops", []), self.quest_tags)
            self.truth[key] = state
            self.seen[key] = {"facts": {}, "coverage": {}}
        self.epoch = 0
        self.switch(scenario["start"]["account"])

    def switch(self, account):
        self.account = account
        self.epoch += 1
        self.revision = 0
        self.observe(self.auto)

    @property
    def state(self):
        return self.truth[self.account]

    @property
    def frame(self):
        return {"schema": "pathfinder.account/2", "accountKey": self.account,
                **deepcopy(self.seen[self.account])}

    @property
    def fence(self):
        return {"account": self.account, "epoch": self.epoch, "revision": self.revision}

    def observe(self, keys):
        visible = self.seen[self.account]
        real = self.state
        for key in real["facts"].keys() | visible["facts"].keys():
            if matches(key, keys):
                visible["facts"][key] = deepcopy(real["facts"].get(key, {"status": "UNKNOWN"}))
        for scope, pattern in {"bank": "item:*@bank", "inventory": "item:*@inventory",
                               "equipment": "item:*@equipment", "quests": "quest:*", "skills": "skill:*"}.items():
            if pattern in keys:
                visible["coverage"][scope] = real["coverage"].get(scope, "NONE")
                if visible["coverage"][scope] == "COMPLETE" and scope in LOCATIONS:
                    for key, cell in visible["facts"].items():
                        if key.endswith("@" + scope) and cell["status"] == "UNKNOWN" and key not in real["facts"]:
                            visible["facts"][key] = {"status": "VERIFIED_ABSENT"}
        self.revision += 1

    def request_observation(self, keys):
        real = self.state
        visible = self.seen[self.account]["facts"]
        allowed = set()
        for key in keys:
            if key in (*self.auto, *self.on_request) and "*" in key:
                allowed.add(key)
            elif matches(key, (*self.auto, *self.on_request)) and "*" not in key:
                visible.setdefault(key, {"status": "UNKNOWN"})
                location = key.partition("@")[2]
                if key.startswith("item:") and key not in real["facts"] and real["coverage"].get(location) == "COMPLETE":
                    visible[key] = {"status": "VERIFIED_ABSENT"}
                else:
                    allowed.add(key)
        self.observe(allowed)

    def roll(self, key, consumer):
        digest = hmac.new(str(self.seed).encode("ascii"), canonical(key), sha256).digest()
        sample = int.from_bytes(digest[:8], "big") >> 11
        self.draws.append({"key": key, "value": sample / (1 << 53), "consumer": consumer})
        return sample

    def apply_transitions(self, consumed, produced, assigned):
        quantities = consumed.keys() | produced.keys()
        next_state = deepcopy(self.state)
        for key in quantities:
            if key not in ("coins", "questPoints") and not key.startswith(("item:", "skill:")):
                raise Invalid("OUTCOME", f"non-quantity delta {key}")
            spend, reward = consumed.get(key, 0), produced.get(key, 0)
            if any(type(value) is not int or value < 0 for value in (spend, reward)):
                raise Invalid("OUTCOME", f"invalid quantity {key}")
            current = quantity(self.state, key)
            if spend > current:
                self.violations.add("OVERDRAW")
                raise Invalid("OVERDRAW", key)
            after = current - spend + reward
            next_state["facts"][key] = fresh(min(after, 200_000_000) if key.startswith("skill:") else after)
        if quantities.intersection(assigned):
            raise Invalid("OUTCOME", "the same fact appears in assignment and quantity effects")
        for key, value in assigned.items():
            if key in ("coins", "questPoints") or key.startswith(("item:", "skill:")):
                raise Invalid("OUTCOME", f"quantity assignment bypasses balance checks: {key}")
            next_state["facts"][key] = fresh(value)
        check_account_state(next_state["facts"], next_state["coverage"], "outcome")
        self.truth[self.account] = next_state
        self.observe(self.auto)

    def attempt(self, action, script=None):
        key = self.account, action
        index = self.attempts.get(key, 0) + 1
        rule = self.model.get("actions", {}).get(action)
        override = self.overrides.get((action, index))
        if script is None and rule is None:
            raise Invalid("OUTCOME", f"no independent rule for {action}")
        result, reason = "SUCCESS", None
        consumed, produced, assigned = {}, {}, {}
        if script is not None:
            if rule is not None and script["result"] in ("SUCCESS", "PARTIAL") and not conditions(rule, self.state):
                raise Invalid("OUTCOME", f"scripted success contradicts the preconditions for {action}")
            result, reason = script["result"], script.get("reason")
            consumed, produced = script.get("consumed", {}), script.get("produced", {})
            assigned = script.get("assigned", {})
        elif not conditions(rule, self.state):
            result, reason = "FAIL", "REQUIREMENT_MISSING"
        elif override:
            result, reason = "FAIL", override["reason"]
            consumed = rule.get("failureConsumed", {})
        else:
            consumed, produced = rule.get("consumed", {}), dict(rule.get("produced", {}))
            assigned = rule.get("assigned", {})
            for roll_index, drop in enumerate(rule.get("drops", []), 1):
                sample = self.roll([self.account, action, index, roll_index], "drop")
                if sample * drop["denominator"] < drop["numerator"] * (1 << 53):
                    item = drop["key"]
                    produced[item] = produced.get(item, 0) + drop["quantity"]
        if result == "FAIL" and (not reason or produced or assigned):
            raise Invalid("OUTCOME", f"failed action {action} needs a reason and cannot award resources")
        touched = consumed.keys() | produced.keys()
        before = {key: quantity(self.state, key) for key in touched}
        base = self.fence
        self.apply_transitions(consumed, produced, assigned)
        self.attempts[key] = index
        receipt = {"id": f"{self.epoch}:{self.account}:{action}:{index}", **base, "action": action,
                   "result": result, "reason": reason, "consumed": consumed, "produced": produced,
                   "before": before, "after": {key: quantity(self.state, key) for key in touched}}
        self.receipts[receipt["id"]] = receipt
        return receipt

    def check_receipt(self, receipt):
        # The Laboratory alone resolves attempts. Replayed receipts verify identity and never write state.
        if receipt.get("account") != self.account or receipt.get("epoch") != self.epoch:
            return "REJECTED"
        previous = self.receipts.get(receipt.get("id"))
        return "DUPLICATE" if previous == receipt else "REJECTED"

    def reached(self, goal):
        if goal not in self.model.get("goals", {}):
            raise Invalid("OUTCOME", f"no independent completion predicate for {goal}")
        return conditions(self.model["goals"][goal], self.state)
