"""Item-only death scenarios. Run with Python 3.10+. No match simulation."""
from collections import Counter
from dataclasses import dataclass, replace
from itertools import product

# Sample RuneClash recipes. The first element is also the reduced payout.
RECIPES = {
    "whip": ("magic logs", "magic logs", "ruby"),
    "plate": ("oak logs", "iron bar"),
    "shortbow": ("flax", "logs"),
}


@dataclass(frozen=True)
class Stack:
    name: str
    kind: str = "gear"
    count: int = 1
    worn: bool = False
    sealed: bool = False

    def __post_init__(self):
        if self.kind not in ("gear", "tool", "supply", "cargo") or self.count < 1:
            raise ValueError("Invalid stack")
        if self.sealed and (self.kind != "gear" or self.count != 1 or self.name not in RECIPES):
            raise ValueError("Only individual eligible gear can be sealed")


def seal(item, bank, *, at_workshop):
    if not at_workshop or item.sealed:
        raise ValueError("Need an unsealed item at the home workshop")
    protected = replace(item, sealed=True)
    cost = Counter(RECIPES[item.name])
    if not cost <= bank:
        raise ValueError("Insufficient ingredients")
    bank.subtract(cost)
    return protected


def death(items, payout="full"):
    if payout not in ("full", "reduced"):
        raise ValueError("Unknown payout")
    kept, dropped = [], Counter()
    for item in items:
        if item.kind == "tool":
            kept.append(item)
        elif item.sealed:
            kept.append(replace(item, sealed=False))
            recipe = RECIPES[item.name]
            dropped.update(recipe if payout == "full" else recipe[:1])
        else:
            dropped[item.name] += item.count
    return kept, dropped


def return_ticks(regear, steps, respawn=8):
    if min(regear, steps, respawn) < 0:
        raise ValueError("Negative time or distance")
    return respawn + regear + (steps + 1) // 2


def check():
    for name, worn, payout in product(RECIPES, (True, False), ("full", "reduced")):
        item = Stack(name, worn=worn)
        assert death([item]) == ([], Counter({name: 1}))
        recipe = Counter(RECIPES[name])
        bank = recipe.copy()
        protected = seal(item, bank, at_workshop=True)
        assert not +bank
        kept, bundle = death([protected], payout)
        assert kept == [item] and bundle <= recipe
        assert bundle == (recipe if payout == "full" else Counter(RECIPES[name][:1]))
        assert death(kept) == ([], Counter({name: 1}))
    for item, bank, home in [
        (Stack("whip"), Counter(ruby=1), True),
        (Stack("whip"), Counter(RECIPES["whip"]), False),
        (Stack("whip", sealed=True), Counter(RECIPES["whip"]), True),
        (Stack("arrows", "supply", 50, True), Counter(RECIPES["whip"]), True),
    ]:
        before = bank.copy()
        try:
            seal(item, bank, at_workshop=home)
        except ValueError:
            assert bank == before
        else:
            raise AssertionError("Invalid seal accepted")
    tool = Stack("hammer", "tool")
    assert death([tool, Stack("arrows", "supply", 50, True),
                  Stack("ore", "cargo", 3)]) == ([tool], Counter(arrows=50, ore=3))
    assert death([]) == ([], Counter())
    assert return_ticks(10, 40) == 38 and return_ticks(10, 41) == 39


if __name__ == "__main__":
    check()
    print("Item and timing checks passed.")
    for payout in ("full", "reduced"):
        for n in (1, 5):
            cost = Counter(RECIPES["whip"] * n)
            bank = cost.copy()
            items = []
            for _ in range(n):
                items.extend([seal(Stack("whip"), bank, at_workshop=True),
                              Stack("food", "supply", 4), Stack("hammer", "tool")])
            kept, pile = death(items, payout)
            print(f"{n} deaths, {payout}: {n} whips and {n} hammers kept, "
                  f"ground {dict(pile)}, fresh seal cost {dict(cost)}")
            assert len(kept) == 2 * n and not +bank
    for regear in (0, 10, 20):
        print(f"40 steps, {regear} regear ticks: {return_ticks(regear, 40) * 0.6:.1f}s")
