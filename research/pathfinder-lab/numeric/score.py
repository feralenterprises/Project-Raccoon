"""Black-box PF-E03 numerical scoring over independent public fixtures."""
import argparse
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from itertools import product
import json
from pathlib import Path
import subprocess
import time

from adapter import ITEMS, METHODS_SHA, SCHEMA, cell, request
from reference import CAP, GATES, NAMES, REWARDS, base_level, enumerate_projection

STARTS = (0, 2371, 2410, 2411, 13273, 13362, 13363, 61377, 61511, 61512, CAP - 1, CAP)
JAVA_FLAGS = ("-XX:-UsePerfData", "-XX:ActiveProcessorCount=1", "-XX:+UseSerialGC", "-Xms8m", "-Xmx64m")


def call(java, jar, message, command="numeric"):
    proc = subprocess.run([str(java), *JAVA_FLAGS, "-jar", str(jar), command],
                          input=json.dumps(message, sort_keys=True).encode(), capture_output=True, timeout=18)
    if proc.returncode:
        raise ValueError(f"engine exit {proc.returncode}: {proc.stderr.decode(errors='replace')[:300]}")
    return proc.stdout


def decode(raw, message):
    result = json.loads(raw)
    if result.get("schema") != SCHEMA or result.get("requestId") != message["requestId"]:
        raise ValueError("response schema or request fence mismatch")
    if result.get("type") == "NUMERIC_PLAN_RESPONSE":
        account = message["account"]
        if result["fence"] != {k: account[k] for k in ("authority", "account", "epoch", "revision")}:
            raise ValueError("account fence mismatch")
        if result["knowledge"]["methodsSha256"] != METHODS_SHA:
            raise ValueError("candidate method digest differs")
    return result


def grid():
    for start, stock in product(STARTS, product(range(3), repeat=4)):
        maximum = enumerate_projection(start, stock, CAP).maximum_xp
        for target in sorted({start, min(CAP, start + 41), min(CAP, maximum + 1), maximum}):
            yield start, stock, target


def replay(start, stock, projection):
    remaining = list(stock)
    xp, burns = start, 0
    for group in projection["groups"]:
        tier = ITEMS.index(group["item"])
        quantity = group["quantity"]
        if (type(quantity) is not int or not 0 < quantity <= remaining[tier] or xp < GATES[tier]
                or group["method"] != "fm:burn:" + NAMES[tier]
                or group["fromLevel"] != base_level(xp)
                or group["xpTenthsEach"] != REWARDS[tier] * 10):
            raise ValueError(f"illegal group {group}")
        useful_units = (CAP - xp + REWARDS[tier] - 1) // REWARDS[tier]
        if quantity > useful_units:
            raise ValueError("burns after reaching the cap")
        xp = min(CAP, xp + quantity * REWARDS[tier])
        burns += quantity
        remaining[tier] -= quantity
    if (projection["burns"], projection["projectedXpTenths"], projection["projectedXp"],
            projection["projectedLevel"]) != (burns, xp * 10, xp, base_level(xp)):
        raise ValueError("group replay and reported totals disagree")
    unused, locked = projection["unusedStock"], projection["unusableStock"]
    if dict(Counter(unused) + Counter(locked)) != {k: n for k, n in zip(ITEMS, remaining) if n}:
        raise ValueError("reported unused stock disagrees with the remaining inventory")
    return xp, burns


def score_answer(case, message, answer):
    start, stock, target = case
    expected = enumerate_projection(start, stock, target)
    wanted = {"max_xp": expected.maximum_xp, "max_level": expected.maximum_level,
              "min_burns": expected.fewest_burns, "observed": "COMPLETE" if start >= target else "NOT_COMPLETE",
              "reachability": "OBSERVED_COMPLETE" if start >= target else
              "CONFIRMED_REACHABLE" if expected.fewest_burns is not None else "KNOWN_SHORTAGE"}
    failures = []
    try:
        if "execution_error" in answer:
            raise ValueError(answer["execution_error"])
        selected = answer["projection"]["confirmed"]
        actual = {"max_xp": selected["maximumReachableXpTenths"] / 10,
                  "max_level": selected["maximumReachableLevel"],
                  "min_burns": selected["burns"] if selected["reachesTarget"] else None,
                  "observed": answer["observed"]["status"], "reachability": answer["reachability"]}
        failures.extend(k for k in wanted if wanted[k] != actual[k])
        for label in ("confirmed", "conditional"):
            try:
                value = answer["projection"][label]
                xp, _ = replay(start, stock, value)
                if value["reachesTarget"] != (xp >= target):
                    raise ValueError("reported target result disagrees with replay")
                if xp < target and xp != expected.maximum_xp:
                    raise ValueError("partial witness did not attain maximum")
                locked = {key: n for key, n, gate in zip(ITEMS, stock, GATES)
                          if n and expected.maximum_xp < gate}
                if value["unusableStock"] != locked:
                    failures.append(f"{label}_locked_stock")
            except (KeyError, TypeError, ValueError) as exc:
                failures.append(f"{label}_replay: {exc}")
    except (ValueError, KeyError, TypeError, subprocess.TimeoutExpired) as exc:
        answer = {"execution_error": str(exc)}
        failures.append("transport")
    return {"case": message["requestId"], "input": message, "expected": wanted, "actual": answer, "failures": failures}


def score_one(java, jar, case):
    start, stock, target = case
    key = f"grid-{start}-{''.join(map(str, stock))}-{target}"
    message = request(key, target, xp=cell("VERIFIED", start), stock=stock)
    try:
        answer = decode(call(java, jar, message), message)
    except (ValueError, KeyError, TypeError, subprocess.TimeoutExpired) as exc:
        answer = {"execution_error": str(exc)}
    return score_answer(case, message, answer)


def archived_rows(path):
    with path.open() as stream:
        for case, line in zip(grid(), stream, strict=True):
            row = json.loads(line)
            start, stock, target = case
            key = f"grid-{start}-{''.join(map(str, stock))}-{target}"
            if row["input"] != request(key, target, xp=cell("VERIFIED", start), stock=stock):
                raise ValueError(f"frozen request differs for {key}")
            yield score_answer(case, row["input"], row["actual"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", type=Path)
    parser.add_argument("--jar", type=Path)
    parser.add_argument("--replay-from", type=Path)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--jobs", type=int, default=8)
    args = parser.parse_args()
    if not args.replay_from and not (args.java and args.jar):
        parser.error("--java and --jar required for an engine run")
    args.out.mkdir(parents=True, exist_ok=False)
    start = time.monotonic()
    totals = Counter()
    with ThreadPoolExecutor(max_workers=args.jobs) as pool, (args.out / "grid.jsonl").open("w") as stream:
        rows = (archived_rows(args.replay_from) if args.replay_from
                else pool.map(lambda case: score_one(args.java, args.jar, case), grid()))
        for row in rows:
            totals["cases"] += 1
            totals["passed" if not row["failures"] else "with_findings"] += 1
            totals.update(row["failures"])
            stream.write(json.dumps(row, sort_keys=True) + "\n")
    print(json.dumps(dict(totals) | {"seconds": round(time.monotonic() - start, 1)}, sort_keys=True))


if __name__ == "__main__":
    main()
