"""Bounded, public Firemaking oracle. Model units are whole XP throughout."""
from dataclasses import dataclass
from decimal import Decimal, localcontext
from enum import Enum

CAP = 200_000_000
MAX_LOGS = 10
NAMES = ("normal", "oak", "willow", "maple")
REWARDS = (40, 60, 90, 135)
REQUIRED_LEVELS = (1, 15, 30, 45)


def skill_thresholds():
    # Mathematical client threshold curve. Floor points per term, then divide cumulative points by four.
    with localcontext() as context:
        context.prec = 60
        points = 0
        thresholds = [0]
        for level in range(1, 99):
            growth = Decimal(2) ** (Decimal(level) / 7)
            points += level + int(300 * growth)
            thresholds.append(points // 4)
    return tuple(thresholds)


THRESHOLDS = skill_thresholds()
GATES = tuple(THRESHOLDS[level - 1] for level in REQUIRED_LEVELS)


def base_level(xp):
    return sum(threshold <= xp for threshold in THRESHOLDS)


class Status(Enum):
    VERIFIED = "verified"
    UNKNOWN = "unknown"
    STALE = "stale"
    CONFLICT = "conflict"


class Stock(Enum):
    CURRENT = "current"
    HISTORICAL = "historical"
    NOTED = "noted"
    UNKNOWN = "unknown"


@dataclass(frozen=True)
class Observation:
    status: Status = Status.UNKNOWN
    value: int | None = None


@dataclass(frozen=True)
class Lot:
    identity: str
    tier: str
    quantity: int
    source: Stock


@dataclass(frozen=True)
class Projection:
    maximum_xp: int
    maximum_level: int
    fewest_burns: int | None
    target_witness: tuple[str, ...] | None
    maximum_witness: tuple[str, ...]


def valid_stock(counts):
    return (len(counts) == len(NAMES)
            and all(type(value) is int and value >= 0 for value in counts)
            and sum(counts) <= MAX_LOGS)


def enumerate_projection(start, counts, target):
    """Visit all legal debit vectors in action-count layers. No yield-based choice."""
    if not valid_stock(counts):
        raise ValueError("stock is outside the small-stock oracle")
    if any(type(x) is not int or not 0 <= x <= CAP for x in (start, target)):
        raise ValueError("XP is outside the supported client domain")
    initial = (0,) * len(NAMES)
    frontier = {initial: ()}
    target_witness = None
    maximum, maximum_witness = start, ()
    while frontier:
        following = {}
        for consumed, path in sorted(frontier.items(), key=lambda row: row[1]):
            xp = min(CAP, start + sum(n * gain for n, gain in zip(consumed, REWARDS)))
            if target_witness is None and xp >= target:
                target_witness = path
            if xp > maximum:
                maximum, maximum_witness = xp, path
            if xp == CAP:
                continue
            for i, (n, available, gate) in enumerate(zip(consumed, counts, GATES)):
                if n < available and xp >= gate:
                    debit = consumed[:i] + (n + 1,) + consumed[i + 1:]
                    next_path = path + (NAMES[i],)
                    if debit not in following or next_path < following[debit]:
                        following[debit] = next_path
        frontier = following
    burns = None if target_witness is None else len(target_witness)
    return Projection(maximum, base_level(maximum), burns, target_witness, maximum_witness)


def stock_vectors(lots):
    current = [0] * len(NAMES)
    historical = current.copy()
    noted = current.copy()
    groups = {}
    uncertain = False
    for lot in lots:
        if (not isinstance(lot.identity, str) or not lot.identity or lot.tier not in NAMES
                or type(lot.quantity) is not int or not 0 <= lot.quantity <= MAX_LOGS
                or not isinstance(lot.source, Stock)):
            raise ValueError("invalid resource lot")
        groups.setdefault(lot.identity, []).append(lot)
    for group in groups.values():
        # A logical lot seen in overlapping captures is unresolved until reconciled.
        lot = group[0]
        if len(group) != 1 or lot.source is Stock.UNKNOWN:
            uncertain = True
            continue
        destination = {Stock.CURRENT: current, Stock.HISTORICAL: historical, Stock.NOTED: noted}[lot.source]
        destination[NAMES.index(lot.tier)] += lot.quantity
    combined = tuple(a + b for a, b in zip(current, historical))
    if not valid_stock(combined):
        raise ValueError("stock is outside the small-stock oracle")
    return tuple(current), combined, tuple(noted), uncertain


def known(observation, low, high):
    if not isinstance(observation.status, Status) or observation.status is Status.CONFLICT:
        raise ValueError("conflicting evidence")
    if observation.status is not Status.VERIFIED:
        return None
    if type(observation.value) is not int or not low <= observation.value <= high:
        raise ValueError("observed value is outside the supported domain")
    return observation.value


@dataclass(frozen=True)
class Evaluation:
    completion: str
    reachability: str
    tool: str
    current: Projection | None = None
    including_history: Projection | None = None
    noted: tuple[int, ...] = ()


def evaluate(*, xp=Observation(), level=Observation(), target, base_level_goal=False,
             lots=(), complete_coverage=False, tool=Observation()):
    # Normalized lab facts only. No bank access, inventory slot, scene or action input.
    if type(target) is not int or not (1 <= target <= 99 if base_level_goal else 0 <= target <= CAP):
        raise ValueError("unsupported whole-XP or base-level goal")
    goal_xp = THRESHOLDS[target - 1] if base_level_goal else target
    try:
        observed_xp = known(xp, 0, CAP)
        observed_level = known(level, 1, 99)
        if observed_xp is not None and observed_level is not None and base_level(observed_xp) != observed_level:
            raise ValueError("XP and observed base level disagree")
    except ValueError:
        return Evaluation("CONFLICT", "UNRESOLVED", "UNRESOLVED")
    try:
        tool_value = known(tool, 0, 1)
        prerequisite = "UNKNOWN" if tool_value is None else "PRESENT" if tool_value else "MISSING"
    except ValueError:
        prerequisite = "UNRESOLVED"
    observed = observed_level if base_level_goal else observed_xp
    status = "NEEDS_EVIDENCE" if observed is None else "COMPLETE" if observed >= target else "INCOMPLETE"
    current, combined, noted, disputed = stock_vectors(lots)
    if observed_xp is None:
        return Evaluation(status, "NO_XP_BASELINE", prerequisite, noted=noted)
    confirmed = enumerate_projection(observed_xp, current, goal_xp)
    conditional = None if current == combined else enumerate_projection(observed_xp, combined, goal_xp)
    if confirmed.fewest_burns is not None:
        coverage = "CONFIRMED_STOCK"
    elif conditional is not None and conditional.fewest_burns is not None:
        coverage = "CONDITIONAL_STOCK"
    elif complete_coverage and not disputed and conditional is None:
        coverage = "KNOWN_SHORTAGE"
    else:
        coverage = "UNKNOWN_COVERAGE"
    return Evaluation(status, coverage, prerequisite, confirmed, conditional, noted)
