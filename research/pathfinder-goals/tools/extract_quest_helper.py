#!/usr/bin/env python3
"""Extract a quest, miniquest and achievement-diary requirement graph from Quest Helper sources.

Reads the upstream Java source as text (never compiles or runs it). Every extracted requirement carries the
upstream file and line it came from. Anything the parser cannot classify is kept as an `other` requirement with
its source text, never dropped and never guessed.

Usage: extract_quest_helper.py <quest-helper checkout> <pinned commit> <output.json> [<runelite checkout> <runelite commit>]
Upstream: https://github.com/Zoinkwiz/quest-helper (BSD 2-Clause, (c) Zoinkwiz and contributors).
"""
import json
import os
import re
import sys

ROOT_SUB = "src/main/java/com/questhelper"
ITEM_IDS = {}
COLLECTIONS = {}
QUEST_NAMES = {}
VARBIT_IDS = {}


def java_string(arg):
    """Value of a Java string expression made only of literals joined with +; escapes are decoded, newlines become spaces."""
    parts = re.findall(r'"((?:[^"\\]|\\.)*)"', arg)
    if not parts or re.sub(r'"(?:[^"\\]|\\.)*"|\s|\+', "", arg):
        return arg.strip('"')
    text = "".join(parts)
    text = re.sub(r"\\n", " ", text)
    text = re.sub(r"\\(.)", r"\1", text)
    return re.sub(r"\s+", " ", text).strip()


def strip_comments(src):
    out, i, n = [], 0, len(src)
    while i < n:
        c = src[i]
        if c == '"':
            j = i + 1
            while j < n and src[j] != '"':
                j += 2 if src[j] == "\\" else 1
            out.append(src[i:j + 1]); i = j + 1
        elif src.startswith("//", i):
            j = src.find("\n", i); j = n if j < 0 else j
            out.append(" " * (j - i)); i = j
        elif src.startswith("/*", i):
            j = src.find("*/", i + 2); j = n if j < 0 else j + 2
            out.append("".join(ch if ch == "\n" else " " for ch in src[i:j])); i = j
        else:
            out.append(c); i += 1
    return "".join(out)


def match_paren(s, i):
    """s[i] == '('; return index of matching ')'."""
    depth, j, n = 0, i, len(s)
    while j < n:
        c = s[j]
        if c == '"':
            j += 1
            while j < n and s[j] != '"':
                j += 2 if s[j] == "\\" else 1
        elif c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
            if depth == 0:
                return j
        j += 1
    return -1


def split_args(s):
    args, depth, cur, i = [], 0, [], 0
    while i < len(s):
        c = s[i]
        if c == '"':
            j = i + 1
            while j < len(s) and s[j] != '"':
                j += 2 if s[j] == "\\" else 1
            cur.append(s[i:j + 1]); i = j + 1; continue
        if c in "([{<":
            depth += 1
        elif c in ")]}>":
            depth -= 1
        if c == "," and depth == 0:
            args.append("".join(cur).strip()); cur = []
        else:
            cur.append(c)
        i += 1
    if "".join(cur).strip():
        args.append("".join(cur).strip())
    return args


def expr_end(s, i):
    """From i (start of an expression), consume a full chained expression: new X(...).a(...).b(...)"""
    m = re.match(r"\s*(new\s+[\w.<>]+\s*|[\w.]+\s*)", s[i:])
    if not m:
        return i
    j = i + m.end()
    while True:
        k = j
        while k < len(s) and s[k] in " \t\r\n":
            k += 1
        if k < len(s) and s[k] == "(":
            e = match_paren(s, k)
            if e < 0:
                return k
            j = e + 1
            continue
        mm = re.match(r"\s*\.\s*\w+", s[j:])
        if mm:
            j += mm.end()
            continue
        return j


def line_of(src, idx):
    return src.count("\n", 0, idx) + 1


class FileModel:
    def __init__(self, path, rel):
        raw = open(path, encoding="utf-8").read()
        self.src = strip_comments(raw)
        self.rel = rel
        self.vars = {}
        for m in re.finditer(r"(?:\bvar\s+|\b[\w<>\[\]]+\s+)?\b(\w+)\s*=\s*(?=new\s)", self.src):
            start = m.end()
            end = expr_end(self.src, start)
            self.vars.setdefault(m.group(1), (self.src[start:end], line_of(self.src, start)))

    def method_body(self, name):
        m = re.search(r"\b" + name + r"\s*\(\s*\)\s*\{", self.src)
        if not m:
            return None, 0
        i = m.end() - 1
        depth, j = 0, i
        while j < len(self.src):
            if self.src[j] == "{":
                depth += 1
            elif self.src[j] == "}":
                depth -= 1
                if depth == 0:
                    return self.src[i + 1:j], i + 1
            j += 1
        return None, 0


def quantity_of(expr):
    m = re.search(r"\.quantity\(\s*(\d+)\s*\)", expr)
    return int(m.group(1)) if m else None


def parse_req(expr, fm, line, depth=0):
    expr = expr.strip()
    src = {"file": fm.rel, "line": line}
    if depth > 6:
        return {"kind": "other", "text": expr[:160], "source": src}
    m = re.match(r"new\s+(\w+)\s*\(", expr)
    if not m:
        ident = re.match(r"(\w+)", expr)
        if ident and ident.group(1) in fm.vars:
            vexpr, vline = fm.vars[ident.group(1)]
            r = parse_req(vexpr, fm, vline, depth + 1)
            q = quantity_of(expr[len(ident.group(1)):])
            if q is not None and r.get("kind") == "item":
                r["quantity"] = q
            return r
        return {"kind": "other", "text": expr[:160], "source": src}
    cls = m.group(1)
    close = match_paren(expr, m.end() - 1)
    args = split_args(expr[m.end():close]) if close > 0 else []
    tail = expr[close + 1:] if close > 0 else ""
    if cls == "QuestRequirement" and args:
        q = re.search(r"QuestHelperQuest\.(\w+)", args[0])
        state = re.search(r"QuestState\.(\w+)", ",".join(args[1:])) if len(args) > 1 else None
        if q:
            return {"kind": "quest", "quest": q.group(1), "state": state.group(1) if state else "FINISHED", "source": src}
    if cls == "SkillRequirement" and len(args) >= 2:
        sk = re.search(r"Skill\.(\w+)", args[0])
        lv = re.match(r"\s*(\d+)\s*$", args[1])
        if sk and lv:
            boost = None
            if len(args) >= 3 and args[2] in ("true", "false"):
                boost = args[2] == "true"
            return {"kind": "skill", "skill": sk.group(1), "level": int(lv.group(1)), "boostable": boost, "source": src}
    if cls == "QuestPointRequirement" and args and re.match(r"\d+$", args[0]):
        return {"kind": "questPoints", "points": int(args[0]), "source": src}
    if cls == "CombatLevelRequirement" and args and re.match(r"\d+$", args[0]):
        return {"kind": "combatLevel", "level": int(args[0]), "source": src}
    if cls == "ComplexRequirement":
        logic = "AND"
        rest = args
        if rest and rest[0].startswith("LogicType."):
            logic = rest[0].split(".")[1]; rest = rest[1:]
        name = java_string(rest[0]) if rest and rest[0].startswith('"') else None
        if name is not None:
            rest = rest[1:]
        return {"kind": "any" if logic == "OR" else "all", "logic": logic, "name": name,
                "of": [parse_req(a, fm, line, depth + 1) for a in rest], "source": src}
    if cls == "ItemRequirements":
        # A bundle of item requirements (AND by default, OR with LogicType.OR), each with its own quantity: keep the
        # members as a group instead of merging every id into one item of quantity 1.
        logic, rest = "AND", list(args)
        if rest and rest[0].startswith("LogicType."):
            logic = rest[0].split(".")[1]; rest = rest[1:]
        name = java_string(rest[0]) if rest and rest[0].startswith('"') else None
        if name is not None:
            rest = rest[1:]
        members = [parse_req(a, fm, line, depth + 1) for a in rest if a.strip()]
        if members and all(mb.get("kind") in ("item", "any", "all") for mb in members):
            g = {"kind": "any" if logic == "OR" else "all", "logic": logic, "name": name, "of": members, "itemGroup": True,
                 "consumed": ".isNotConsumed()" not in tail, "source": src}
            q = quantity_of(tail)
            if q is not None:
                g["quantity"] = q
            return g
    if cls in ("ItemRequirement", "KeyringRequirement", "TeleportItemRequirement", "ItemRequirements", "FollowerItemRequirement"):
        name = java_string(args[0]) if args and args[0].startswith('"') else (
            java_string(args[1]) if cls == "ItemRequirements" and len(args) > 1 and args[1].startswith('"') else None)
        if cls == "ItemRequirements" and args and args[0].startswith("LogicType."):
            name = java_string(args[1]) if len(args) > 1 and args[1].startswith('"') else name
        q = quantity_of(tail)
        if q is None and cls == "ItemRequirement" and len(args) >= 3 and re.match(r"\d+$", args[2]):
            q = int(args[2])
        ids, coll = [], None
        for a in args:
            for im in re.finditer(r"ItemID\.(\w+)", a):
                if im.group(1) in ITEM_IDS:
                    ids.append(ITEM_IDS[im.group(1)])
            cm = re.match(r"ItemCollections\.(\w+)", a)
            if cm and coll is None:
                coll = cm.group(1)
        r = {"kind": "item", "name": name, "quantity": q if q is not None else 1,
             "consumed": ".isNotConsumed()" not in tail, "source": src}
        if ids:
            r["itemIds"] = sorted(set(ids))
        if coll:
            r["collection"] = coll
            if coll in COLLECTIONS:
                r["itemIds"] = sorted(set(r.get("itemIds", [])) | set(COLLECTIONS[coll]))
        return r
    text = None
    for a in args:
        if a.startswith('"'):
            text = a.strip('"'); break
    if cls == "SpellbookRequirement" and args:
        sb = re.match(r"\s*Spellbook\.(\w+)\s*$", args[0])
        if sb:
            return {"kind": "spellbook", "spellbook": sb.group(1), "source": src}
    return {"kind": "other", "class": cls, "text": text, "source": src}


def collect_list(body, base, fm):
    """Requirements listed in a getGeneralRequirements-style body."""
    out = []
    # Every list builder Quest Helper uses for requirement lists (QuestUtil.toArrayList and singletonList were missed before).
    for m in re.finditer(r"(List\.of|Arrays\.asList|QuestUtil\.toArrayList|Collections\.singletonList|\.add|\.addAll)\s*\(", body):
        if m.group(1) == ".addAll":
            continue
        start = m.end() - 1
        end = match_paren(body, start)
        if end < 0:
            continue
        for a in split_args(body[start + 1:end]):
            if a and not a.startswith("new ArrayList"):
                out.append(parse_req(a, fm, line_of(fm.src, base + start)))
    return out


STRING_RE = r'"(?:[^"\\]|\\.)*"(?:\s*\+\s*"(?:[^"\\]|\\.)*")*'
ENEMY_RE = re.compile(r"^(.*?)\s*\((?:level|lvl)s?\s*([0-9]+)(?:\s*(?:-|–|/|to|and|,)\s*([0-9]+))?[^)]*\)", re.I)


def quest_extras(fm):
    """Items to bring, recommendations, combat requirements and rewards from a quest helper (no steps, no walkthrough)."""
    out = {}
    for method, key in (("getItemRequirements", "items"), ("getItemRecommended", "recommended")):
        body, base = fm.method_body(method)
        if body is not None:
            out[key] = collect_list(body, base, fm)
    body, base = fm.method_body("getCombatRequirements")
    if body is not None:
        fights = []
        for m in re.finditer(STRING_RE, body):
            text = java_string(m.group(0))
            e = ENEMY_RE.match(text)
            f = {"text": text, "source": {"file": fm.rel, "line": line_of(fm.src, base + m.start())}}
            if e:
                f["enemy"] = e.group(1).strip()
                f["level"] = int(e.group(2))
                if e.group(3):
                    f["levelMax"] = int(e.group(3))
            else:
                f["enemy"] = text.rstrip(".")
            fights.append(f)
        out["combat"] = fights
    rewards = {}
    qp = re.search(r"new\s+QuestPointReward\s*\(\s*(\d+)\s*\)", fm.src)
    if qp:
        rewards["questPoints"] = {"value": int(qp.group(1)), "source": {"file": fm.rel, "line": line_of(fm.src, qp.start())}}
    body, base = fm.method_body("getExperienceRewards")
    if body is not None:
        rewards["experience"] = [{"skill": m.group(1), "xp": int(m.group(2).replace("_", "")),
                                  "source": {"file": fm.rel, "line": line_of(fm.src, base + m.start())}}
                                 for m in re.finditer(r"new\s+ExperienceReward\s*\(\s*Skill\.(\w+)\s*,\s*([\d_]+)", body)]
    body, base = fm.method_body("getItemRewards")
    if body is not None:
        items = []
        for m in re.finditer(r"new\s+ItemReward\s*\(\s*(" + STRING_RE + r")\s*,\s*(?:ItemID\.(\w+)|(-?\d+))(?:\s*,\s*(\d+))?", body):
            it = {"name": java_string(m.group(1)), "quantity": int(m.group(4)) if m.group(4) else 1,
                  "source": {"file": fm.rel, "line": line_of(fm.src, base + m.start())}}
            if m.group(2) and m.group(2) in ITEM_IDS:
                it["itemId"] = ITEM_IDS[m.group(2)]
            items.append(it)
        rewards["items"] = items
    body, base = fm.method_body("getUnlockRewards")
    if body is not None:
        rewards["unlocks"] = [{"text": java_string(m.group(1)), "source": {"file": fm.rel, "line": line_of(fm.src, base + m.start())}}
                              for m in re.finditer(r"new\s+UnlockReward\s*\(\s*(" + STRING_RE + r")", body)]
    if rewards:
        out["rewards"] = rewards
    return out


def parse_panels(fm):
    body, base = fm.method_body("getPanels")
    if body is None:
        return []
    tasks = []
    # new PanelDetails(title, steps, reqs...) and PanelDetails.lockedPanel(title, displayCondition, lockingStep, steps, reqs...)
    for m in re.finditer(r"(new\s+PanelDetails|PanelDetails\s*\.\s*lockedPanel)\s*\(", body):
        start = m.end() - 1
        end = match_paren(body, start)
        args = split_args(body[start + 1:end])
        if not args or not args[0].startswith('"'):
            continue
        title = args[0].strip('"')
        first_req = 4 if "lockedPanel" in m.group(1) else 2
        reqs = [parse_req(a, fm, line_of(fm.src, base + start)) for a in args[first_req:]]
        tasks.append({"title": title, "requires": reqs, "source": {"file": fm.rel, "line": line_of(fm.src, base + start)}})
    return tasks


def main():
    root, commit, out = sys.argv[1], sys.argv[2], sys.argv[3]
    if len(sys.argv) > 4:  # optional RuneLite checkout: resolve ItemID constants to numeric item IDs
        src = open(os.path.join(sys.argv[4], "runelite-api/src/main/java/net/runelite/api/gameval/ItemID.java"), encoding="utf-8").read()
        for im in re.finditer(r"public static final int (\w+)\s*=\s*(\d+);", src):
            ITEM_IDS.setdefault(im.group(1), int(im.group(2)))
        vsrc = open(os.path.join(sys.argv[4], "runelite-api/src/main/java/net/runelite/api/gameval/VarbitID.java"), encoding="utf-8").read()
        for vm in re.finditer(r"public static final int (\w+)\s*=\s*(\d+);", vsrc):
            VARBIT_IDS.setdefault(vm.group(1), int(vm.group(2)))
        qsrc = open(os.path.join(sys.argv[4], "runelite-api/src/main/java/net/runelite/api/Quest.java"), encoding="utf-8").read()
        for qm in re.finditer(r"^\s*([A-Z][A-Z0-9_]*)\s*\(\s*-?\d+\s*,\s*\"((?:[^\"\\]|\\.)*)\"", qsrc, re.M):
            QUEST_NAMES[qm.group(1)] = qm.group(2).replace('\\"', '"')
        csrc = strip_comments(open(os.path.join(root, ROOT_SUB, "collections/ItemCollections.java"), encoding="utf-8").read())
        # Static id lists that enum entries refer to by name (e.g. SLAYER_HELMETS(SharedCollections.slayer_helmets)).
        shared = {}
        for sm in re.finditer(r"\b([a-z]\w*)\s*=\s*ImmutableList\.of\s*\(", csrc):
            send = match_paren(csrc, sm.end() - 1)
            shared[sm.group(1)] = [ITEM_IDS[x] for x in re.findall(r"ItemID\.(\w+)", csrc[sm.end():send]) if x in ITEM_IDS]
        cm = re.search(r"enum ItemCollections[^{]*\{", csrc)
        cbody = csrc[cm.end():]
        for em in re.finditer(r"^\s*([A-Z][A-Z0-9_]*)\s*\(", cbody, re.M):
            end = match_paren(cbody, em.end() - 1)
            inner = cbody[em.end():end]
            members = [ITEM_IDS[x] for x in re.findall(r"ItemID\.(\w+)", inner) if x in ITEM_IDS]
            for ref in re.findall(r"\b([a-z]\w*)\b", inner):
                members += [i for i in shared.get(ref, []) if i not in members]
            if members:
                COLLECTIONS[em.group(1)] = members
            if cbody[end + 1:].lstrip().startswith(";"):
                break
    qroot = os.path.join(root, ROOT_SUB)
    enum_src = strip_comments(open(os.path.join(qroot, "questinfo/QuestHelperQuest.java"), encoding="utf-8").read())
    classes = {}
    for dp, _, fs in os.walk(os.path.join(qroot, "helpers")):
        for f in fs:
            if f.endswith(".java"):
                classes.setdefault(f[:-5], os.path.join(dp, f))
    m = re.search(r"enum QuestHelperQuest\s*\{", enum_src)
    body = enum_src[m.end():]
    entries = []
    for em in re.finditer(r"^\s*([A-Z][A-Z0-9_]+)\s*\(", body, re.M):
        start = em.end() - 1
        end = match_paren(body, start)
        args = split_args(body[start + 1:end])
        if not args or not args[0].startswith("new "):
            continue
        helper = re.match(r"new\s+(\w+)", args[0]).group(1)
        typ = next((re.search(r"QuestDetails\.Type\.(\w+)", a).group(1) for a in args if "QuestDetails.Type." in a), None)
        diff = next((re.search(r"QuestDetails\.Difficulty\.(\w+)", a).group(1) for a in args if "QuestDetails.Difficulty." in a), None)
        name = next((a.strip('"') for a in args[1:] if a.startswith('"')), None)
        rl = next((re.match(r"Quest\.(\w+)", a).group(1) for a in args[1:] if re.match(r"Quest\.\w+$", a)), None)
        completion = None
        for i, a in enumerate(args):
            qv = re.match(r"QuestVarbits\.(\w+)$", a)
            if qv and i + 1 < len(args) and re.match(r"\d+$", args[i + 1]):
                completion = {"questVarbit": qv.group(1), "value": int(args[i + 1])}
        entries.append({"id": em.group(1), "helper": helper, "type": typ, "difficulty": diff, "name": name, "runeliteQuest": rl,
                        "_completion": completion})
        if body[end + 1:].lstrip().startswith(";"):
            break
    qvar = {}
    qvsrc = strip_comments(open(os.path.join(qroot, "questinfo/QuestVarbits.java"), encoding="utf-8").read())
    for vm in re.finditer(r"^\s*([A-Z][A-Z0-9_]*)\s*\(\s*VarbitID\.(\w+)\s*\)", qvsrc, re.M):
        qvar[vm.group(1)] = vm.group(2)
    nodes, unresolved = [], []
    for e in entries:
        path = classes.get(e["helper"])
        node = dict(e)
        comp = node.pop("_completion")
        if e["type"] == "ACHIEVEMENT_DIARY" and comp and comp["questVarbit"] in qvar and qvar[comp["questVarbit"]] in VARBIT_IDS:
            node["completionVarbit"] = {"name": qvar[comp["questVarbit"]], "id": VARBIT_IDS[qvar[comp["questVarbit"]]],
                                        "completeAtLeast": comp["value"]}
        if e["runeliteQuest"] in QUEST_NAMES:
            node["name"] = QUEST_NAMES[e["runeliteQuest"]]
        if not node["name"]:
            node["name"] = e["id"].replace("_", " ").title()
        if path is None:
            node["requires"] = []
            node["parseStatus"] = "helper source not found"
            unresolved.append(e["id"])
            nodes.append(node); continue
        rel = os.path.relpath(path, root).replace(os.sep, "/")
        fm = FileModel(path, rel)
        gb, gbase = fm.method_body("getGeneralRequirements")
        node["requires"] = collect_list(gb, gbase, fm) if gb is not None else []
        qp = re.search(r"new\s+QuestPointReward\s*\(\s*(\d+)\s*\)", fm.src)
        node["questPointReward"] = int(qp.group(1)) if qp else None
        node["source"] = {"file": rel}
        node["parseStatus"] = "ok" if gb is not None else "no getGeneralRequirements"
        if e["type"] != "ACHIEVEMENT_DIARY":
            node.update(quest_extras(fm))
        if e["type"] == "ACHIEVEMENT_DIARY":
            raw_tasks = [t for t in parse_panels(fm) if t["title"].lower() not in ("finishing off", "finishing up")]
            # Quest Helper lists one task twice when it can be done two ways (e.g. a route that depends on an
            # earlier unlock). Keep one task with alternative requirement sets instead of double counting it.
            merged, order = {}, []
            for t in raw_tasks:
                if t["title"] in merged:
                    first = merged[t["title"]]
                    if "alternatives" not in first:
                        first["alternatives"] = [{"requires": first.pop("requires"), "source": first["source"]}]
                    first["alternatives"].append({"requires": t["requires"], "source": t["source"]})
                else:
                    merged[t["title"]] = t; order.append(t["title"])
            node["tasks"] = [merged[k] for k in order]
        nodes.append(node)
    doc = {
        "schema": "pathfinder.goals.knowledge/1",
        "upstream": {"repository": "https://github.com/Zoinkwiz/quest-helper", "commit": commit, "license": "BSD-2-Clause",
                     "copyright": "Copyright (c) 2020, Zoinkwiz; Quest Helper contributors"},
        "alsoUses": None if len(sys.argv) < 6 else {"repository": "https://github.com/runelite/runelite", "commit": sys.argv[5],
                     "license": "BSD-2-Clause", "used": "quest display names (Quest.java) and numeric item ids (gameval/ItemID.java)"},
        "method": "Text extraction of QuestHelperQuest entries, getGeneralRequirements(), getQuestPointReward() and diary "
                  "getPanels() task requirements. Unclassified requirements are kept as kind=other with source text.",
        "nodes": nodes,
    }
    with open(out, "w", encoding="utf-8") as f:
        json.dump(doc, f, indent=1, ensure_ascii=False, sort_keys=False)
        f.write("\n")
    kinds = {}
    def walk(rs):
        for r in rs:
            kinds[r["kind"]] = kinds.get(r["kind"], 0) + 1
            walk(r.get("of", []))
    for n in nodes:
        walk(n.get("requires", []))
        for t in n.get("tasks", []):
            walk(t.get("requires", []))
            for alt in t.get("alternatives", []):
                walk(alt["requires"])
    types = {}
    for n in nodes:
        types[n["type"]] = types.get(n["type"], 0) + 1
    print(json.dumps({"nodes": len(nodes), "types": types, "requirementKinds": kinds, "unresolvedHelpers": unresolved}, indent=1))


if __name__ == "__main__":
    main()
