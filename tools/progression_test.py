"""Budget test for proposed RuneClash XP rates. Python 3.10+, no dependencies.
A productive tick represents the work credited by completed actions.
Travel, banking, deaths and idle time earn nothing in this comparison.
"""
from collections import Counter

KNOTS = [(1, 0), (10, 120), (15, 200), (20, 300), (30, 500), (40, 840),
         (50, 1250), (60, 2000), (70, 3000), (75, 3600), (80, 4300),
         (81, 4500), (90, 6200), (95, 7800), (99, 10000)]
XP = {a+i: x + (y-x)*i//(b-a)
      for (a,x),(b,y) in zip(KNOTS,KNOTS[1:]) for i in range(b-a)}
XP[99] = CAP = 10000


def level(xp):
    return max(lv for lv, minimum in XP.items() if xp >= minimum)


# Each row represents a rotation of related actions, not rewards for every click.
# The primary, supporting and incidental activities average 11/10/7 XP per
# productive tick. Wasted credit at the cap is never redirected.
PLANS = {
    "Boss hunter": ({"Attack":20, "Strength":20, "Prayer":15, "Slayer":10,
                     "Defence":10}, [
        ("Attack", "Hitpoints", "Slayer"),
        ("Strength", "Slayer", "Hitpoints"),
        ("Defence", "Prayer", "Slayer"),
        ("Ranged", "Agility", "Hunter"),
        ("Magic", "Runecraft", "Prayer"),
        ("Hunter", "Agility", "Ranged"),
        ("Runecraft", "Magic", "Agility"),
        ("Prayer", "Defence", "Hitpoints"),
        ("Agility", "Hunter", "Thieving"),
        ("Thieving", "Crafting", "Herblore")]),
    "Town builder": ({"Mining":20, "Smithing":15, "Construction":20,
                      "Crafting":10, "Defence":10, "Attack":10, "Strength":10}, [
        ("Mining", "Smithing", "Crafting"),
        ("Woodcutting", "Construction", "Firemaking"),
        ("Crafting", "Fletching", "Smithing"),
        ("Construction", "Firemaking", "Agility"),
        ("Ranged", "Hitpoints", "Slayer"),
        ("Firemaking", "Agility", "Hunter"),
        ("Fletching", "Hunter", "Crafting"),
        ("Agility", "Thieving", "Slayer"),
        ("Smithing", "Mining", "Construction"),
        ("Farming", "Herblore", "Cooking")]),
    "Field cook": ({"Fishing":20, "Cooking":20, "Herblore":15, "Farming":10,
                    "Ranged":10, "Defence":10}, [
        ("Fishing", "Cooking", "Firemaking"),
        ("Farming", "Herblore", "Hunter"),
        ("Hunter", "Ranged", "Slayer"),
        ("Firemaking", "Woodcutting", "Agility"),
        ("Herblore", "Thieving", "Agility"),
        ("Cooking", "Firemaking", "Fishing"),
        ("Ranged", "Hitpoints", "Slayer"),
        ("Woodcutting", "Fletching", "Agility"),
        ("Agility", "Thieving", "Slayer"),
        ("Slayer", "Hitpoints", "Ranged")])
}


def simulate(name, productive=70, minutes=50, *, milestones=True, lamps=2,
             tasks=3, assist=True, spread=False, starter=True):
    assert 0 <= productive <= 100 and minutes > 0
    bonuses, plan = PLANS[name]
    xp = Counter({s: XP[n] for s, n in bonuses.items()}) if starter else Counter()
    xp["Hitpoints"] = XP[10]
    budget = sum(xp.values())
    rates = (11, 10, 7) if assist else (11, 0, 0)
    def add(skill, points):
        nonlocal budget
        budget += points
        xp[skill] = min(CAP, xp[skill] + points)

    def award(points):
        # Fund the most advanced unfinished skill.
        eligible = [s for s in xp if XP[10] <= xp[s] < CAP]
        if eligible:
            add(max(eligible, key=xp.__getitem__), points)

    for minute in range(1, minutes+1):
        for tick in range(productive):
            active = [r for r in plan if xp[r[0]] < CAP]
            if not active:
                break
            row = active[((minute-1)//2) % min(3, len(active))] if spread else active[0]
            for skill, points in zip(row, rates):
                add(skill, points)
        # Use only awards earned before the cutoff, not the event at minute 50.
        if minute % 10 == 0 and minute < minutes and milestones:
            award(800)
        if minute % 10 == 8 and lamps:
            award(800)
            lamps -= 1
        if minute % 5 == 1 and minute > 5 and tasks:
            add("Slayer", 400)
            tasks -= 1
    assert sum(xp.values()) <= budget
    assert all(0 <= v <= CAP for v in xp.values())
    return {s:level(v) for s,v in xp.items()}


def count(result):
    return sum(v == 99 for v in result.values())


if __name__ == "__main__":
    assert all(level(XP[v]) == v and level(XP[v]-1) == v-1 for v in range(2,100))
    print("Seconds per focused 99 without bonuses:", ((CAP+10)//11)*0.6)
    no_events = dict(milestones=False, lamps=0, tasks=0)
    print("Columns are productive time percentages: 50, 60, 70, 75, 80, 90")
    for name in PLANS:
        assert count(simulate(name, productive=0, **no_events)) == 0
        assert 5 <= count(simulate(name, 70)) <= 10
        assert 7 <= count(simulate(name, 75)) <= 9
        print(name, simulate(name))
        for label, options in [
            ("primary only", dict(**no_events, assist=False)),
            ("linked only", no_events),
            ("milestones only", dict(lamps=0, tasks=0)),
            ("typical", {}),
            ("rotating", dict(spread=True)),
            ("all events", dict(lamps=5, tasks=9)),
        ]:
            print(label, [count(simulate(name, p, **options)) for p in (50, 60, 70, 75, 80, 90)])
        print("at 10,20,30,40,50:", [count(simulate(name, minutes=t)) for t in range(10,51,10)])
