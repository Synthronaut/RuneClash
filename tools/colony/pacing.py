"""Campaign pacing experiment. Python 3.10+. Hours are productive game time at 1x.
These input rates are synthetic design targets, not measured gameplay or live rates.
"""
from math import floor
from itertools import accumulate

XP = [0, 0] + [v // 4 for v in accumulate(floor(n + 300 * 2 ** (n / 7)) for n in range(1, 99))]
assert XP[99] == 13_034_431
BUDGET = 16_000
PRESETS = {"Builder": (25, 20, 15), "Generalist": (20, 20, 18, 14, 10)}
for name, levels in PRESETS.items():
    left = BUDGET - sum(XP[level] for level in levels)
    assert left >= 0 and max(levels) <= 25
    print(name, levels, "remaining XP", left)

# Lower levels retain a visible learning period. Later tiers reward harder work.
BANDS = [(1, 6000), (30, 20000), (50, 50000), (70, 120000), (85, 200000)]
# Productive rate relative to the reference curve. Combat shares time across skills.
GROUPS = {
    1.35: "Cooking Firemaking Fletching",
    1.15: "Fishing Woodcutting Mining Thieving Hunter Agility",
    1.00: "Construction Crafting Smithing Herblore Runecraft",
    0.85: "Attack Strength Defence Hitpoints Ranged Magic Prayer Slayer",
    1.25: "Farming Sailing",
}
RATE = {name: rate for rate, names in GROUPS.items() for name in names.split()}
assert len(RATE) == 24 == sum(len(names.split()) for names in GROUPS.values())

def hours(level, multiplier, skill, duty=1):
    """Farming uses equivalent crop cycles. Sailing is a future planning slot."""
    return sum((XP[n+1]-XP[n]) / (multiplier * RATE[skill] * duty *
               max(rate for start, rate in BANDS if start <= n)) for n in range(1, level))

for name in RATE:
    assert hours(99, 3, name) > hours(99, 6, name) > hours(99, 7.5, name)
    assert 24 <= hours(99, 7.5, name, .25) <= 60
print("Construction: level, ordinary, focused, gold+focused (productive hours)")
for level in (30,50,70,85,90,99):
    print(level, *(round(hours(level,m,"Construction"),2) for m in (3,6,7.5)))
print("Gold+focus to 99: productive, 25% duty, 40% duty (hours)")
for skill in ("Cooking","Fishing","Construction","Ranged","Farming"):
    print(skill, *(round(hours(99,7.5,skill,d), 2) for d in (1,.25,.4)))
# One affinity, two focuses. Rotate one focus after mastery. No concurrent XP assumed.
plan = [("Construction",7.5), ("Cooking",6), ("Ranged",6)]
print("Three 99s at 50% combined duty:", round(sum(hours(99,m,s,.5) for s,m in plan),1))
