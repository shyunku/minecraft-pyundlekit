"""Regenerate the hide-advancements datapack from a vanilla/Paper server jar.

Copies every non-recipe vanilla advancement and turns off its toast and chat
announcement, so the advancements keep working but stay silent.

Usage: python scripts/generate-hide-advancements.py <server.jar> <data_major>
"""
import json
import pathlib
import shutil
import sys
import zipfile

jar_path, data_major = sys.argv[1], int(sys.argv[2])
root = pathlib.Path(__file__).resolve().parent.parent / "minecraft-assets" / "datapacks" / "pyundle-hide-advancements"
prefix = "data/minecraft/advancement/"

if root.exists():
    shutil.rmtree(root)

count = 0
with zipfile.ZipFile(jar_path) as jar:
    for name in jar.namelist():
        if not name.startswith(prefix) or not name.endswith(".json"):
            continue
        relative = name[len(prefix):]
        if relative.startswith("recipes/"):
            continue
        data = json.loads(jar.read(name))
        display = data.get("display")
        if display is None:
            continue
        display["show_toast"] = False
        display["announce_to_chat"] = False
        target = root / "data" / "minecraft" / "advancement" / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        count += 1

(root / "pack.mcmeta").write_text(json.dumps({
    "pack": {
        "description": "Hide vanilla advancement toasts and chat announcements",
        "min_format": [data_major, 0],
        "max_format": [data_major, 0],
    }
}, indent=2) + "\n", encoding="utf-8")
print(f"wrote {count} advancements to {root}")
