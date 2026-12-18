import json
import re
from pathlib import Path
import openpyxl
from openpyxl.styles import Font, PatternFill, Alignment
from openpyxl.utils import get_column_letter

ITEMS_PATH = Path(r"C:\Users\Dev\Documents\RuneClash\assets\data\items.json")
OUT_PATH = Path(r"C:\Users\Dev\Documents\RuneClash\RuneClash_Items_Catalog.xlsx")

WEAR_SLOTS = {
    0: "Head",
    1: "Cape",
    2: "Neck",
    3: "Weapon",
    4: "Body",
    5: "Shield",
    7: "Legs",
    9: "Hands",
    10: "Feet",
    12: "Ring",
    13: "Ammo",
}

HEADERS = [
    "Include", "ID", "Name", "Slot / Type", "Lvl Req", "Speed",
    "Stab", "Slash", "Crush", "Magic", "Ranged", "Melee Str", "Ranged Str",
    "Stab Def", "Slash Def", "Crush Def", "Magic Def", "Ranged Def", "Prayer",
    "Price (GP)", "Stackable", "Members", "Examine", "Notes (For AI)",
]

BAD_SUBSTRINGS = (
    "broken", "burnt ", "rotten ", "spoiled ", "stale ", "ruined ", "damaged",
    "empty ", "(unf)", "(1)", "(2)", "(3)", "(0)", "(25)", "(50)", "(75)", "(100)",
    "(or)", "(g)", "(t)", "(h1)", "(h2)", "(h3)", "(h4)", "(h5)",
    "(l)", "(i)", "(ei)", "(e)", "(c)", "(u)", "(uncharged)", "(inactive)", "(active)",
    "(bh)", "(deadman)", "(lms)", "(pvp)", "(beta)", "(nz)", "(soul wars)", "(castle wars)",
    "(p)", "(p+)", "(p++)", "(kp)",
    "clue scroll", "casket", "key", "letter", "note", "scroll of",
    "book", "journal", "diary", "manual", "recipe", "certificate", "voucher",
    "pet ", "lil'", "baby ", "jar of ", "ornament kit", "dye", "paint",
    "half a ", "half ", "slice of ", "unfinished ", "incomplete ",
    "christmas", "easter", "halloween", "pumpkin", "santa ", "bunny ", "snowball",
    "cracker", "partyhat", "disk of returning", "toy ", "plush",
    "banner", "standard", "flag", "heraldic", "decorative", "cosmetic",
    "blighted ", "corrupt ", "vesta", "statius", "morrigan", "zuriel",
    "cat", "kitten", "overgrown", "wily", "clockwork", "rat",
    "dwarf remains", "goblin mail", "monkey", "greegree", "skull",
    "trophy", "statue", "figurine", "model ", "poster", "painting",
    "apron", "scarf", "sunglasses", "spectacles", "monocle",
)

RESOURCE_KEYWORDS = (
    " logs", " ore", " bar", " grimy ", " herb", " seed", " hide", " leather",
    " dragonhide", " bone", " bones", " essence", "uncut ", " pickaxe", " axe",
    "hatchet", "tinderbox", "hammer", "chisel", "knife", "harpoon", "plank",
    "bowstring", "feather", "coal", "raw ",
)


def has_combat_stats(it):
    p = it.get("params") or {}
    return any(int(p.get(str(k), 0)) != 0 for k in range(0, 12)) or int(p.get("23", 0)) != 0


def categorize(it):
    name = (it.get("name") or "").strip()
    low = name.lower()
    ops = [op.lower() for op in (it.get("inventoryOps") or []) if isinstance(op, str)]
    wp = it.get("wearpos1")

    if wp == 3 and has_combat_stats(it):
        return "Weapons", "Weapon"
    if wp == 13 or any(low.endswith(s) for s in (" rune", " arrow", " bolt", " bolts", " dart", " javelin", " thrownaxe")) or low.startswith("bolts "):
        return "Ammo & Runes", "Ammo/Rune"
    if wp in WEAR_SLOTS and has_combat_stats(it):
        return "Armor & Gear", WEAR_SLOTS[wp]
    if "eat" in ops:
        return "Food & Potions", "Food"
    if "drink" in ops:
        return "Food & Potions", "Potion"
    if any(k in low for k in RESOURCE_KEYWORDS) or "bury" in ops or "light" in ops:
        return "Resources & Skilling", "Skilling/Resource"
    if it.get("isTradeable") and ("teleport" in low or "pouch" in low or "cannon" in low or low == "coins"):
        return "Utility", "Utility"
    return None, None


def pget(params, key):
    val = params.get(str(key))
    return int(val) if val is not None else 0


def item_row(it, slot_label):
    params = it.get("params") or {}
    lvl = params.get("436")
    spd = params.get("14")
    return [
        False,
        it["id"],
        it.get("name", ""),
        slot_label,
        int(lvl) if lvl is not None else "",
        int(spd) if spd is not None else "",
        pget(params, 0),
        pget(params, 1),
        pget(params, 2),
        pget(params, 3),
        pget(params, 4),
        pget(params, 10),
        pget(params, 23),
        pget(params, 5),
        pget(params, 6),
        pget(params, 7),
        pget(params, 8),
        pget(params, 9),
        pget(params, 11),
        it.get("price", 0) or 0,
        bool(it.get("isStackable", False)),
        bool(it.get("isMembers", False)),
        it.get("examine") or "",
        "",
    ]


def main():
    print("Loading items.json...")
    items = json.loads(ITEMS_PATH.read_text(encoding="utf-8"))

    buckets = {
        "Weapons": [],
        "Armor & Gear": [],
        "Ammo & Runes": [],
        "Food & Potions": [],
        "Resources & Skilling": [],
        "Utility": [],
    }

    seen_names = set()
    skipped = 0
    for it in items:
        name = (it.get("name") or "").strip()
        if not name or name.lower() == "null":
            skipped += 1
            continue
        if it.get("noteTemplate", -1) != -1 or it.get("placeholderTemplate", -1) != -1:
            skipped += 1
            continue
        low = name.lower()
        if low in seen_names:
            skipped += 1
            continue
        if any(b in low for b in BAD_SUBSTRINGS):
            skipped += 1
            continue
        if re.search(r"\s(0|25|50|75|100)$", low):
            skipped += 1
            continue

        cat, slot_label = categorize(it)
        if not cat:
            skipped += 1
            continue
        seen_names.add(low)
        buckets[cat].append(item_row(it, slot_label))

    wb = openpyxl.Workbook()
    summary = wb.active
    summary.title = "Summary"

    header_fill = PatternFill(start_color="1F2937", end_color="1F2937", fill_type="solid")
    header_font = Font(color="FFFFFF", bold=True)

    summary.append(["RuneClash OSRS Item Catalog (MOBA-Filtered)", "", ""])
    summary["A1"].font = Font(size=14, bold=True)
    summary.append(["Filtered out:", "Broken/degraded items, burnt food, partial potion doses, quest/holiday/cosmetic junk, bank notes, placeholders, and duplicate variants.", ""])
    summary.append(["How to use:", "Check Column A (Include) for every item you want in RuneClash, and add notes in Column X.", ""])
    summary.append([])
    summary.append(["Category Tab", "Item Count", "Notes"])
    for cell in summary[5]:
        cell.fill = header_fill
        cell.font = header_font

    for cat, rows in buckets.items():
        summary.append([cat, len(rows), ""])
    summary.append(["Filtered out (unusable/duplicates)", skipped, ""])
    summary.column_dimensions["A"].width = 36
    summary.column_dimensions["B"].width = 64
    summary.column_dimensions["C"].width = 32

    col_widths = {
        1: 10, 2: 8, 3: 30, 4: 18, 5: 9, 6: 8,
        20: 12, 21: 10, 22: 10, 23: 46, 24: 32,
    }

    for cat, rows in buckets.items():
        ws = wb.create_sheet(title=cat)
        ws.append(HEADERS)
        for col_idx in range(1, len(HEADERS) + 1):
            c = ws.cell(row=1, column=col_idx)
            c.fill = header_fill
            c.font = header_font
            c.alignment = Alignment(horizontal="center")

        for r in rows:
            ws.append(r)

        ws.freeze_panes = "A2"
        ws.auto_filter.ref = f"A1:{get_column_letter(len(HEADERS))}{len(rows) + 1}"

        for col_idx in range(1, len(HEADERS) + 1):
            ws.column_dimensions[get_column_letter(col_idx)].width = col_widths.get(col_idx, 11)

    wb.save(OUT_PATH)
    print("Saved!", {k: len(v) for k, v in buckets.items()}, "total:", sum(len(v) for v in buckets.values()), "skipped:", skipped)


if __name__ == "__main__":
    main()
