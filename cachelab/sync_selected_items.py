"""
Reads checked items (Include == TRUE) from RuneClash_Items_Catalog.xlsx,
writes selected_items.json, and exports their .glb 3D models into assets/models/items/
and game/assets/models/items/.
"""
import json
import shutil
import subprocess
from pathlib import Path
import openpyxl

ROOT = Path(r"C:\Users\Dev\Documents\RuneClash")
XLSX = ROOT / "RuneClash_Items_Catalog.xlsx"
OUT_JSON = ROOT / "selected_items.json"
CACHELAB = ROOT / "cachelab"
ASSETS_ITEMS = ROOT / "assets" / "models" / "items"
GAME_ITEMS = ROOT / "game" / "assets" / "models" / "items"

TABS = ["Weapons", "Armor & Gear", "Ammo & Runes", "Food & Potions", "Resources & Skilling", "Utility"]


def main():
    wb = openpyxl.load_workbook(XLSX, data_only=True)
    selected = []
    for tab in TABS:
        if tab not in wb.sheetnames:
            continue
        ws = wb[tab]
        headers = [c.value for c in ws[1]]
        for row in ws.iter_rows(min_row=2, values_only=True):
            if not row or row[0] is not True:
                continue
            entry = dict(zip(headers, row))
            entry["Category"] = tab
            selected.append(entry)

    OUT_JSON.write_text(json.dumps(selected, indent=2), encoding="utf-8")
    print(f"Saved {len(selected)} selected items to {OUT_JSON}")

    GAME_ITEMS.mkdir(parents=True, exist_ok=True)
    for item in selected:
        item_id = int(item["ID"])
        inv_glb = ASSETS_ITEMS / f"item_{item_id}_inv.glb"
        if not inv_glb.exists():
            subprocess.run(
                ["node", "export-model.mjs", "--item", str(item_id)],
                cwd=CACHELAB,
                check=False,
            )
        for glb in ASSETS_ITEMS.glob(f"item_{item_id}_*.glb"):
            shutil.copy2(glb, GAME_ITEMS / glb.name)

    print(f"Synced .glb models for {len(selected)} items into {GAME_ITEMS}")


if __name__ == "__main__":
    main()
