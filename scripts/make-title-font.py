"""Cuts the bold font of achievement titles (client-mod .../font/noto-sans-kr-700-titles.ttf).

Run again after changing a wording in TitleDefs.java:
    python scripts/make-title-font.py <NotoSansKR variable font (OFL), e.g. NotoSansKR-VF.ttf>
Only the letters the titles use are kept; anything else falls back to the regular face.
"""
import re
import sys
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

ROOT = Path(__file__).resolve().parent.parent
defs = (ROOT / "plugin/src/main/java/dev/shyunku/pyundlekit/achievement/TitleDefs.java").read_text(encoding="utf-8")
titles = re.findall(r'add\("[a-z0-9_]+", "([^"]+)"', defs)
chars = set("".join(titles)) | set(map(chr, range(32, 127)))

font = TTFont(sys.argv[1])
options = subset.Options()
options.layout_features = []
options.name_IDs = ["*"]
options.hinting = False
subsetter = subset.Subsetter(options)
subsetter.populate(unicodes=[ord(c) for c in chars])
subsetter.subset(font)
font = instancer.instantiateVariableFont(font, {"wght": 700})
missing = [c for c in chars if ord(c) not in font.getBestCmap()]
if missing:
    sys.exit(f"not in the font: {missing}")
out = ROOT / "client-mod/src/main/resources/assets/pyundlekit/font/noto-sans-kr-700-titles.ttf"
font.save(out)
print(len(titles), "titles,", out.stat().st_size, "bytes")
