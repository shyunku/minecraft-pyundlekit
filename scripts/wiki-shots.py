"""Crops the pictures of the WikiShots client game test into .local/wiki-shots.

The wiki build copies that folder (wiki/scripts/copy-shots.mjs); the pictures are not committed.

trade-post.png is not made here: that window needs a server, so it is cropped by hand from the
market-window picture of MarketWindowLiveTest, box (256, 122, 1024, 598).

Run the test first (in client-mod, with PYUNDLE_WIKI_SHOTS=1): gradlew runClientGameTest
Usage: python scripts/wiki-shots.py [folder with the screenshots]
"""
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SHOTS = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "client-mod/build/run/clientGameTest/screenshots"
OUT = ROOT / ".local/wiki-shots"

# picture in the wiki: (screenshot, crop box)
CROPS = {
    "menu-home": ("home", (0, 0, 1280, 588)),
    "menu-friends": ("friends", (0, 0, 1280, 655)),
    "menu-coords": ("coords", (0, 0, 1280, 680)),
    "settings-hud": ("settings-hud", (0, 0, 1280, 600)),
    "stats": ("stats", (0, 0, 1280, 720)),
    "achievements-header": ("achievements", (283, 82, 1248, 172)),
    "trade-market": ("trade-market", (0, 0, 1280, 490)),
    "trade-inbox": ("trade-inbox", (0, 0, 1280, 420)),
    "thirst-hud": ("thirst-hud", (584, 872, 1336, 1080)),
    "toast": ("toast", (1130, 862, 1920, 1062)),
}

for name, (shot, box) in CROPS.items():
    source = max(SHOTS.glob(f"*wiki-{shot}.png"), key=lambda p: p.stat().st_mtime)
    Image.open(source).convert("RGB").crop(box).save(OUT / f"{name}.png", optimize=True)
    print(name, source.name)
