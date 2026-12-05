"""Independent bounded projection for already admitted timed-bank observations."""
from dataclasses import dataclass

from reference import CAP, GATES, THRESHOLDS, Projection, enumerate_projection

# Four fuel types in frozen oracle order, then the reusable tinderbox.
ZERO = (0, 0, 0, 0, 0)


@dataclass(frozen=True)
class Contents:
    unnoted: tuple[int, ...] = ZERO
    noted: tuple[int, ...] = ZERO
    complete: bool = True

    def __post_init__(self):
        for counts in (self.unnoted, self.noted):
            if len(counts) != len(ZERO) or any(type(n) is not int or n < 0 for n in counts):
                raise ValueError('invalid normalized stock')


@dataclass(frozen=True)
class TimedBank:
    contents: Contents
    captured_at_utc: str
    origin: str


@dataclass(frozen=True)
class Stock:
    current: tuple[int, ...]
    conditional: tuple[int, ...]
    current_noted: tuple[int, ...]
    historical_noted: tuple[int, ...]
    excluded_history: tuple[bool, ...]
    inventory_coverage: str
    bank_coverage: str
    capture: tuple[str, str] | None
    tool: str


def combine(inventory=None, bank=None):
    current = inventory if inventory is not None else Contents(complete=False)
    past = bank.contents if bank is not None else Contents(complete=False)
    excluded = tuple(bool((a or an) and (b or bn) and (an or bn))
                     for a, an, b, bn in zip(current.unnoted, current.noted, past.unnoted, past.noted))
    combined = tuple(a if omit else max(a, b)
                     for a, b, omit in zip(current.unnoted, past.unnoted, excluded))
    historical_noted = tuple(0 if omit else n for n, omit in zip(past.noted, excluded))
    tool = ('CURRENT' if current.unnoted[-1] else 'HISTORICAL_ONLY' if combined[-1]
            else 'UNKNOWN')
    return Stock(current.unnoted, combined, current.noted, historical_noted, excluded,
                 coverage(inventory), coverage(None if bank is None else bank.contents),
                 None if bank is None else (bank.captured_at_utc, bank.origin), tool)


def coverage(stock):
    return 'UNKNOWN' if stock is None else 'COMPLETE' if stock.complete else 'PARTIAL'


@dataclass(frozen=True)
class Fact:
    status: str = 'UNKNOWN'
    value: int | None = None


def numeric_observation(xp, level):
    if xp.status not in ('VERIFIED', 'PARTIAL', 'STALE', 'UNKNOWN') or level.status not in (
            'VERIFIED', 'STALE', 'UNKNOWN'):
        raise ValueError('invalid normalized observation status')
    lower, upper = None, CAP
    level_value = level.value if level.status == 'VERIFIED' else None
    xp_lower = xp.value if xp.status in ('VERIFIED', 'PARTIAL') else None
    if level.status == 'VERIFIED':
        if type(level_value) is not int or not 1 <= level_value <= 99:
            return None, True
        lower = THRESHOLDS[level_value - 1]
        upper = THRESHOLDS[level_value] - 1 if level_value < 99 else CAP
    if xp.status in ('VERIFIED', 'PARTIAL'):
        if type(xp_lower) is not int or not 0 <= xp_lower <= CAP or xp_lower > upper:
            return None, True
        if xp.status == 'VERIFIED' and lower is not None and xp_lower < lower:
            return None, True
        lower = max(lower or 0, xp_lower)
    return lower, False


@dataclass(frozen=True)
class Estimate:
    completion: str
    reachability: str
    baseline_xp: int | None
    current: Projection | None
    conditional: Projection | None
    stock: Stock


def evaluate(target, *, level_goal=False, xp=Fact(), level=Fact(), inventory=None, bank=None):
    if type(target) is not int or not (1 <= target <= 99 if level_goal else 0 <= target <= CAP):
        raise ValueError('invalid normalized goal')
    stock = combine(inventory, bank)
    baseline, conflict = numeric_observation(xp, level)
    if conflict:
        return Estimate('CONFLICT', 'CONFLICT', None, None, None, stock)
    required = level if level_goal else xp
    observed = ('COMPLETE' if required.value >= target else 'INCOMPLETE') if required.status == 'VERIFIED' else 'UNRESOLVED'
    if baseline is None:
        return Estimate(observed, 'UNKNOWN_PROGRESS', None, None, None, stock)
    goal = THRESHOLDS[target - 1] if level_goal else target
    current = enumerate_projection(baseline, stock.current[:-1], goal)
    conditional = enumerate_projection(baseline, stock.conditional[:-1], goal)
    if observed == 'COMPLETE':
        reach = 'OBSERVED_COMPLETE'
    elif stock.tool == 'CURRENT' and current.fewest_burns is not None:
        reach = 'CONFIRMED_REACHABLE'
    elif stock.tool != 'UNKNOWN' and conditional.fewest_burns is not None:
        reach = 'CONDITIONAL_REACHABLE'
    else:
        reach = 'UNKNOWN_COVERAGE'
    return Estimate(observed, reach, baseline, current, conditional, stock)


def locked_stock(available, projection):
    """Cap-surplus units have already met the gate."""
    return tuple(n if projection.maximum_xp < gate else 0 for n, gate in zip(available, GATES))
