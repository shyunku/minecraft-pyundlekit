"""Cuts the pictures of the item and mob pages out of the WikiMobCapture screenshots (needs Pillow and numpy).

python cut-pictures.py <screenshots> <wiki-items.json> <out>

Every mob and every sheet of items is captured once on black and once on white; the difference gives the transparency.
Writes <out>/items/<id>.png (32x32), <out>/mobs/<id>.png (up to 360 px) and <out>/mobs-small/<id>.png (up to 80 px).
"""
import glob
import json
import os
import sys

import numpy as np
from PIL import Image

shots, items, out = sys.argv[1:4]
COLUMNS, ROWS = 35, 19  # WikiMobCapture.Items


def clear(black, white):
    k, w = (np.asarray(Image.open(p).convert("RGB")).astype(float) for p in (black, white))
    a = np.clip(1 - (w - k).mean(axis=2) / 255, 0, 1)
    a[a < 0.02] = 0
    rgb = np.where(a[..., None] > 0, k / np.maximum(a[..., None], 1e-3), 0).clip(0, 255)
    return Image.fromarray(np.dstack([rgb, a * 255]).round().astype("uint8"), "RGBA")


for d in ("items", "mobs", "mobs-small"):
    os.makedirs(os.path.join(out, d), exist_ok=True)

mobs = 0
for black in sorted(glob.glob(os.path.join(shots, "*_wikimob-*-black.png"))):
    name = os.path.basename(black).split("_wikimob-")[1][: -len("-black.png")]
    white = glob.glob(os.path.join(shots, f"*_wikimob-{name}-white.png"))[0]
    image = clear(black, white)
    box = image.getbbox()
    if not box:
        print("empty:", name)
        continue
    image = image.crop(box)
    for folder, size in (("mobs", 360), ("mobs-small", 80)):
        small = image.copy()
        small.thumbnail((size, size), Image.LANCZOS)
        small.save(os.path.join(out, folder, name + ".png"), optimize=True)
    mobs += 1

order = json.load(open(items, encoding="utf-8"))["order"]
page = COLUMNS * ROWS
for n in range((len(order) + page - 1) // page):
    black, white = (glob.glob(os.path.join(shots, f"*_wikiitems-{n}-{c}.png"))[0] for c in ("black", "white"))
    sheet = clear(black, white)
    for i, name in enumerate(order[n * page : (n + 1) * page]):
        x, y = 2 + i % COLUMNS * 36, 2 + i // COLUMNS * 36
        cell = sheet.crop((x, y, x + 32, y + 32))
        if not cell.getbbox():
            print("empty:", name)
        cell.save(os.path.join(out, "items", name + ".png"), optimize=True)
print(mobs, "mobs,", len(order), "items")
