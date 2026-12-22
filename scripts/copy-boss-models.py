"""Copies the boss models from BetterModel's generated resource pack into the client mod (#36).

BetterModel (server plugin) turns minecraft-assets/bettermodel/models/*.bbmodel into plugins/BetterModel/build.zip.
Every player has our mod, so the mod carries the pack; the server sends none. Only what the three bosses use is taken
(BetterModel's own player and armor models are left out).

Run after a .bbmodel changed and the server built its pack again (pack.use-obfuscation must be false):
    python scripts/copy-boss-models.py <server>/plugins/BetterModel/build.zip
"""
import json
import shutil
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TARGET = ROOT / "client-mod/src/main/resources/assets/bettermodel"
BOSSES = sorted(p.stem for p in (ROOT / "minecraft-assets/bettermodel/models").glob("*.bbmodel"))
BASE = "assets/bettermodel/"


def refs(node, keys):
    """Every "bettermodel:..." string under one of these keys, at any depth."""
    if isinstance(node, dict):
        for k, v in node.items():
            if isinstance(v, str) and v.startswith("bettermodel:") and (k in keys or "*" in keys):
                yield v.split(":", 1)[1]
            else:
                yield from refs(v, {"*"} if k == "textures" else keys)
    elif isinstance(node, list):
        for v in node:
            yield from refs(v, keys)


def main():
    pack = zipfile.ZipFile(sys.argv[1])
    names = set(pack.namelist())
    items = sorted(n for n in names if n.startswith(BASE + "items/model/")
                   and any(Path(n).stem.startswith(b + "_") for b in BOSSES))
    for boss in BOSSES:
        if not any(Path(n).stem.startswith(boss + "_") for n in items):
            sys.exit(f"{boss}: not in this pack (is pack.use-obfuscation off?)")
    take, todo = set(items), []
    for n in items:
        todo += [BASE + "models/" + r + ".json" for r in refs(json.loads(pack.read(n)), {"model"})]
    while todo:
        n = todo.pop()
        if n in take:
            continue
        if n not in names:
            sys.exit(f"missing in the pack: {n}")
        take.add(n)
        model = json.loads(pack.read(n))
        todo += [BASE + "models/" + r + ".json" for r in refs({"parent": model.get("parent")}, {"parent"})]
        for r in refs({"textures": model.get("textures", {})}, set()):
            png = BASE + "textures/" + r + ".png"
            if png not in names:
                sys.exit(f"missing in the pack: {png}")
            take.add(png)
            if png + ".mcmeta" in names:
                take.add(png + ".mcmeta")
    if TARGET.exists():
        shutil.rmtree(TARGET)
    for n in sorted(take):
        out = TARGET / n[len(BASE):]
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_bytes(pack.read(n))
    print(f"{len(take)} files, {sum(pack.getinfo(n).file_size for n in take) // 1024} KB: {', '.join(BOSSES)}")


main()
