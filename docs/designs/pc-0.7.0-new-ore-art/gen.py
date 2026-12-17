"""Original 16x16 pixel art for the new ore items (Lunite, Adamantite).
Hand-drawn shape maps + palettes; nothing is derived from Minecraft textures.
Writes out/<mat>_<item>.png and sheet.png (8x preview).
"""
import random
from pathlib import Path
from PIL import Image

OUT = Path(__file__).parent / "png"
OUT.mkdir(exist_ok=True)

# o outline, d dark, m mid, l light, h highlight; b/S/s wood (outline/dark/light); . empty
M = {}
M["sword"] = """
.............ooo
............ohho
...........ohlmo
..........ohlmo.
.........ohlmo..
........ohlmo...
.......ohlmo....
......ohlmo.....
..oo.ohlmo......
..odoohmo.......
...odomo........
....obdo........
...obsoddo......
..obso..oo......
.oSso...........
.ooo............
"""
M["pickaxe"] = """
.....oooooo.....
...oohlllmmoo...
..ohlmmooommdo..
.ohmo..obso.odo.
.omo..obso...odo
.oo..obso.....oo
....obso........
...obso.........
..obso..........
.obso...........
obso............
oSo.............
oo..............
................
................
................
"""
M["axe"] = """
......oooo......
.....ohhlmo.....
....ohllmmdo....
....ohlmmmdo....
....olmmmddo....
....odmmddobo...
.....oddoobso...
......oo.obso...
........obso....
.......obso.....
......obso......
.....obso.......
....obso........
...obso.........
..oSso..........
..ooo...........
"""
M["shovel"] = """
...........ooo..
..........ohhlo.
.........ohllmdo
.........olmmmdo
.........ommmddo
........obodddo.
.......obso.oo..
......obso......
.....obso.......
....obso........
...obso.........
..obso..........
.oSso...........
.ooo............
................
................
"""
M["hoe"] = """
.......oooooo...
......ohhllmmo..
......ooooomdo..
.........obodo..
........obso.o..
.......obso.....
......obso......
.....obso.......
....obso........
...obso.........
..obso..........
.oSso...........
.ooo............
................
................
................
"""
M["spear"] = """
............ooo.
...........ohho.
..........ohlmo.
.........ohlmdo.
........oolmdo..
.......obsodo...
......obso.o....
.....obso.......
....obso........
...obso.........
..obso..........
.obso...........
oSso............
ooo.............
................
................
"""
M["helmet"] = """
................
................
................
...oooooooooo...
..ohhllllllmdo..
..ohlmmmmmmmdo..
..olmmmmmmmmdo..
..olmooooooodo..
..olmo....omdo..
..olmo....omdo..
..oooo....oooo..
................
................
................
................
................
"""
M["chestplate"] = """
................
..oooo....oooo..
.ohllmo..omlldo.
.ohlmmooooommdo.
.olmmmmmmmmmmdo.
.ooolmmmmmmmdoo.
...olmmmmmmmdo..
...olmmmmmmmdo..
...olmmmmmmmdo..
...olmmmmmmmdo..
...olmmmmmmmdo..
...oddddddddoo..
....oooooooo....
................
................
................
"""
M["leggings"] = """
................
................
...oooooooooo...
...ohllllllmo...
...olmmmmmmdo...
...olmmoommdo...
...olmo..omdo...
...olmo..omdo...
...olmo..omdo...
...olmo..omdo...
...olmo..omdo...
...oddo..oddo...
...oooo..oooo...
................
................
................
"""
M["boots"] = """
................
................
................
................
.ooooo...ooooo..
.ohllo...ohllo..
.olmmo...olmmo..
.olmmo...olmmo..
.olmmo...olmmo..
oolmmo..oolmmo..
ohlmmmo.ohlmmmo.
olmmmdo.olmmmdo.
odddddo.odddddo.
ooooooo.ooooooo.
................
................
"""
M["ingot"] = """
................
................
................
................
................
......ooooooo...
....oohhhhllmo..
...ohhllllllmdo.
..ohllllllmmdo..
.ohlmmmmmmmddo..
.olmmmmmmdddo...
.odddddddddo....
..ooooooooo.....
................
................
................
"""
M["fragment"] = """
................
................
................
................
.....ooo........
....ohhlo.......
...ohllmmoo.....
..ohlmmmmddo....
..olmmhmmmddo...
..olmmmmmdddo...
...omdddddoo....
....ooodooo.....
.......o........
................
................
................
"""
M["raw"] = """
................
................
................
................
.....oooo.......
....ohhlmoooo...
...ohllmmmhlmo..
..ohllmmdmmmmdo.
..olmmmddmmlmdo.
..olmmdmmmmmddo.
...odmmmmmdddo..
...oddddoddoo...
....oooo.oo.....
................
................
................
"""
M["template"] = """
................
..oooooooooooo..
..ommmmmmmmmmo..
..omdddddddddo..
..omdmmmmmmddo..
..omdmmmmmmddo..
..omdmmmmmmddo..
..omdmmmmmmddo..
..omdmmmmmmddo..
..omdmmmmmmddo..
..omdmmmmmmddo..
..omdddddddddo..
..oooooooooooo..
................
................
................
"""

def grid(name):
    rows = [r for r in M[name].strip("\n").split("\n")]
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), (name, [len(r) for r in rows])
    return [list(r) for r in rows]

def hx(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))

def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))

WOOD = {"b": "#2b1d0e", "S": "#4a3419", "s": "#7a5a31"}
STONE = {"m": "#4c5058", "d": "#33363c", "o": "#1c1e22"}  # template plate
LUN = {"o": "#0d0a19", "d": "#211837", "m": "#362756", "l": "#4d3a72", "h": "#8d8aa4"}
ADA_PINK = {"o": "#2b0c15", "d": "#5a1d31", "m": "#8a3150", "l": "#b44e6e", "h": "#dd8aa0"}
ADA_ORANGE = {"o": "#3b1509", "d": "#8a3818", "m": "#cf5f22", "l": "#f39236", "h": "#ffc97a"}
ORANGE_BRIGHT = 0.88

TOOLS = ["sword", "pickaxe", "spear", "axe", "shovel", "hoe"]
ARMOR = ["helmet", "chestplate", "leggings", "boots"]

def metal_pixels(g):
    return [(x, y) for y in range(16) for x in range(16) if g[y][x] in "odmlh"]

def line(x0, y0, x1, y1):
    n = max(abs(x1 - x0), abs(y1 - y0))
    return [(round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n)) for i in range(n + 1)]

def handle(g, top, bottom=(1, 14)):
    for x, y in line(bottom[0], bottom[1], top[0], top[1]):
        for xx, yy, k in ((x, y, "S"), (x + 1, y, "s")):
            if 0 <= xx < 16 and 0 <= yy < 16 and g[yy][xx] == ".":
                g[yy][xx] = k

def fill(g, pts):
    for x, y in pts:
        if 0 <= x < 16 and 0 <= y < 16:
            g[y][x] = "m"

def shaped(name):
    """Tools from geometry: metal head ('m'), wooden handle; shading and outline are added later."""
    g = [["."] * 16 for _ in range(16)]
    if name == "pickaxe":
        pts = []
        for y in range(16):
            for x in range(16):
                dx, dy = x - 3.5, y - 12.5
                r = (dx * dx + dy * dy) ** .5
                if 8.0 <= r <= 10.6 and dx >= -1.5 and dy <= 1.5:
                    pts.append((x, y))
        fill(g, pts)
        handle(g, (8, 7))
    elif name == "axe":
        pts = []
        for x in range(3, 11):
            top = 1 + max(0, (x - 5)) // 2
            bot = 9 - max(0, x - 4)
            if x == 3:
                top, bot = 2, 8
            pts += [(x, y) for y in range(top, max(top, bot) + 1)]
        fill(g, pts)
        handle(g, (11, 3))
    elif name == "shovel":
        pts = []
        for y in range(16):
            for x in range(16):
                u = ((x - 11.5) + (y - 3.5)) / 2 ** .5   # across the handle
                v = ((x - 11.5) - (y - 3.5)) / 2 ** .5   # along the handle
                if (u / 2.6) ** 2 + (v / 3.4) ** 2 <= 1:
                    pts.append((x, y))
        fill(g, pts)
        handle(g, (8, 7))
    elif name == "hoe":
        fill(g, [(x, y) for y in (1, 2) for x in range(5, 12)] + [(5, 3), (6, 3), (5, 4)])
        handle(g, (10, 3))
    elif name == "spear":
        pts = []
        for y in range(16):
            for x in range(16):
                u = ((x - 12) + (y - 3)) / 2 ** .5
                v = ((x - 12) - (y - 3)) / 2 ** .5
                if abs(u) <= 1.7 * (1 - max(0, v) / 4.6) and -3.2 <= v <= 4.6:
                    pts.append((x, y))
        fill(g, pts)
        handle(g, (8, 7), (0, 15))
    elif name == "sword":
        blade = []
        for x, y in line(5, 10, 13, 2):
            blade += [(x, y), (x + 1, y), (x, y + 1), (x + 1, y - 1)]
        blade += [(14, 1), (14, 2), (13, 1)]
        fill(g, blade)
        for x, y in line(2, 8, 7, 13):
            g[y][x] = "d"
        handle(g, (4, 11), (1, 14))
    return g

def shade(g):
    """Light from the top-left: edges facing up/left are light, down/right dark."""
    out = [r[:] for r in g]
    E = lambda x, y: not (0 <= x < 16 and 0 <= y < 16) or g[y][x] not in "dmlh"
    for y in range(16):
        for x in range(16):
            if g[y][x] != "m":
                continue
            up, left, down, right = E(x, y - 1), E(x - 1, y), E(x, y + 1), E(x + 1, y)
            if up and left:
                out[y][x] = "h"
            elif up or left:
                out[y][x] = "l"
            elif down or right:
                out[y][x] = "d"
    return out

def outline(g):
    out = [r[:] for r in g]
    for y in range(16):
        for x in range(16):
            if g[y][x] != ".":
                continue
            nb = [g[y + dy][x + dx] for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)) if 0 <= x + dx < 16 and 0 <= y + dy < 16]
            nb = [k for k in nb if k != "."]
            if nb:
                out[y][x] = "o" if any(k in "dmlh" for k in nb) else "b"
    return out

def render(mat, name):
    if name in TOOLS:
        g = outline(shade(shaped(name)))
    else:
        g = grid(name)
    if mat == "lun":
        g = add_spikes(g, name)
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    pts = metal_pixels(g)
    proj = (lambda x, y: y) if name in ARMOR else (lambda x, y: x - y)
    if name in ("ingot", "fragment", "raw"):
        proj = lambda x, y: x - y * 0.6
    vals = [proj(x, y) for x, y in pts] or [0]
    lo, hi = min(vals), max(vals)
    for y in range(16):
        for x in range(16):
            k = g[y][x]
            if k == ".":
                continue
            if k in WOOD:
                c = hx(WOOD[k])
            elif name == "template" and k in "omd" and not is_emblem(x, y):
                c = hx(STONE[k])
            elif mat == "lun":
                c = hx(LUN[k])
            else:
                t = (proj(x, y) - lo) / max(1e-6, hi - lo)
                u = min(1, max(0, (t - 0.2) / 0.65))
                f = u * u * (3 - 2 * u)
                o = tuple(v * ORANGE_BRIGHT for v in hx(ADA_ORANGE[k]))
                c = mix(hx(ADA_PINK[k]), o, f)
            px[x, y] = (*c, 255)
    if name == "template":
        draw_emblem(px, mat)
    if name in ("helmet", "chestplate", "leggings"):
        mirror(px)
    return im

def is_emblem(x, y):
    return False

def draw_emblem(px, mat):
    if mat == "lun":
        # blue up arrow in the middle
        BLUE = [hx("#2a4f9e"), hx("#4f86e6"), hx("#a9cbff")]
        pts = [(7, 4, 2), (8, 4, 1), (6, 5, 2), (7, 5, 1), (8, 5, 1), (9, 5, 0), (5, 6, 2), (6, 6, 1), (7, 6, 1), (8, 6, 1), (9, 6, 0), (10, 6, 0),
               (7, 7, 1), (8, 7, 0), (7, 8, 1), (8, 8, 0), (7, 9, 1), (8, 9, 0), (7, 10, 1), (8, 10, 0)]
        for x, y, k in pts:
            px[x, y] = (*BLUE[k], 255)

def mirror(px):
    for y in range(16):
        for x in range(8):
            px[15 - x, y] = px[x, y]

def auto_spikes(g, name, n, keep=None):
    """Outward 1px spikes on the head's outline, spread apart, farthest from the grip first."""
    def at(x, y):
        return g[y][x] if 0 <= x < 16 and 0 <= y < 16 else "."
    cand = []
    for y in range(16):
        for x in range(16):
            if g[y][x] != ".":
                continue
            nb = [(dx, dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)) if at(x + dx, y + dy) != "."]
            if len(nb) != 1:
                continue
            dx, dy = nb[0]
            if at(x + dx, y + dy) != "o" or at(x + 2 * dx, y + 2 * dy) not in "dmlh":
                continue
            if any(at(x + a, y + b) in "bSs" for a in (-1, 0, 1) for b in (-1, 0, 1)):
                continue
            if keep and not keep(x, y):
                continue
            cand.append((-((x - 1) ** 2 + (y - 14) ** 2), x, y))
    cand.sort()
    pick = []
    for _, x, y in cand:
        if len(pick) >= n:
            break
        if all(abs(x - a) + abs(y - b) >= 6 for a, b in pick):
            pick.append((x, y))
    return pick

def add_spikes(g, name):
    if name in TOOLS:
        g = [r[:] for r in g]
        n = {"sword": 2, "pickaxe": 4, "axe": 2, "shovel": 2, "hoe": 2, "spear": 2}[name]
        pick = auto_spikes(g, name, n if name != "sword" else 1, (lambda x, y: x <= 5) if name == "axe" else None)
        if name == "sword":
            pick += [(15 - y, 15 - x) for x, y in pick]
        for x, y in pick:
            if g[y][x] == ".":
                g[y][x] = "o"
        return g
    return add_spikes_fixed(g, name)

def add_spikes_fixed(g, name):
    """Lunite: a few 1px spikes off the head's outline, kept symmetric (armor left-right, blades across the edge)."""
    g = [r[:] for r in g]
    SP = {
        "helmet": [(4, 2)],
        "chestplate": [(2, 0)],
        "leggings": [(2, 3)],
        "boots": [(1, 6), (9, 6)],
    }
    for x, y in SP.get(name, []):
        if g[y][x] == ".":
            g[y][x] = "o"
    return g

def block(mat):
    """Ingot block: bevelled plates."""
    im = Image.new("RGBA", (16, 16))
    px = im.load()
    for y in range(16):
        for x in range(16):
            if x in (0,) or y in (0,):
                k = "h"
            elif x == 15 or y == 15:
                k = "d"
            elif x == 7 or y == 7:
                k = "d"
            elif x == 8 or y == 8:
                k = "l"
            elif (x + 2 * y) % 11 == 0:
                k = "l"
            else:
                k = "m"
            if mat == "lun":
                c = hx(LUN[k])
            else:
                t = (x + (15 - y)) / 30
                f = t * t * (3 - 2 * t)
                c = mix(hx(ADA_PINK[k]), tuple(v * ORANGE_BRIGHT for v in hx(ADA_ORANGE[k])), f)
            px[x, y] = (*c, 255)
    return im

def meteor():
    """Charred meteor rock with violet glints."""
    rnd = random.Random(7)
    im = Image.new("RGBA", (16, 16))
    px = im.load()
    for y in range(16):
        for x in range(16):
            v = rnd.random()
            c = "#1c181d" if v < .33 else "#262127" if v < .66 else "#302a31"
            px[x, y] = (*hx(c), 255)
    for x, y in [(0, 7), (1, 7), (2, 8), (9, 0), (9, 1), (10, 2), (14, 8), (15, 8), (5, 15), (6, 14), (12, 13), (13, 13)]:
        px[x, y] = (*hx("#0e0b0f"), 255)
    for x, y, k in [(3, 2, "l"), (4, 3, "h"), (5, 3, "m"), (11, 5, "l"), (12, 5, "h"), (7, 10, "h"), (8, 10, "l"), (12, 12, "l"), (2, 12, "m")]:
        px[x, y] = (*hx(LUN[k]), 255)
    return im

def netherrack_ore():
    """Netherrack-like red rock with pink-orange ore chunks."""
    rnd = random.Random(11)
    im = Image.new("RGBA", (16, 16))
    px = im.load()
    reds = ["#5c1f1f", "#6e2626", "#7d2e2b", "#4a1818"]
    for y in range(16):
        for x in range(16):
            px[x, y] = (*hx(reds[int(rnd.random() * 4)]), 255)
    chunks = [(1, 2), (9, 1), (5, 7), (11, 9), (2, 12)]
    for cx, cy in chunks:
        shape = [(1, 0, "l"), (2, 0, "h"), (0, 1, "l"), (1, 1, "h"), (2, 1, "l"), (3, 1, "m"), (0, 2, "m"), (1, 2, "l"), (2, 2, "m"), (3, 2, "d"), (1, 3, "d"), (2, 3, "d")]
        for dx, dy, k in shape:
            x, y = cx + dx, cy + dy
            if x < 16 and y < 16:
                t = (x + (15 - y)) / 30
                c = mix(hx(ADA_PINK[k]), tuple(v * ORANGE_BRIGHT for v in hx(ADA_ORANGE[k])), t)
                px[x, y] = (*c, 255)
    return im

def solid_ore():
    """Alternative: a whole block of its own dark crimson rock with big ore veins, easy to spot on netherrack."""
    rnd = random.Random(5)
    im = Image.new("RGBA", (16, 16))
    px = im.load()
    rock = ["#2a1418", "#33191e", "#3d1f25", "#24100f"]
    for y in range(16):
        for x in range(16):
            px[x, y] = (*hx(rock[int(rnd.random() * 4)]), 255)
    for x in range(16):
        px[x, 0] = (*hx("#4a2a30"), 255)
        px[0, x] = (*hx("#4a2a30"), 255)
        px[x, 15] = (*hx("#180a0c"), 255)
        px[15, x] = (*hx("#180a0c"), 255)
    for cx, cy in [(2, 2), (9, 3), (4, 8), (11, 10), (6, 12)]:
        for dx, dy, k in [(1, 0, "l"), (2, 0, "h"), (0, 1, "l"), (1, 1, "h"), (2, 1, "l"), (3, 1, "m"), (0, 2, "m"), (1, 2, "l"), (2, 2, "m"), (3, 2, "d"), (1, 3, "d"), (2, 3, "d")]:
            x, y = cx + dx, cy + dy
            if 0 < x < 15 and 0 < y < 15:
                t = (x + (15 - y)) / 30
                px[x, y] = (*mix(hx(ADA_PINK[k]), tuple(v * ORANGE_BRIGHT for v in hx(ADA_ORANGE[k])), t), 255)
    return im

ITEMS = {
    "lun": ["ore", "fragment", "ingot", "block", "template"] + TOOLS + ARMOR,
    "ada": ["ore", "raw", "ingot", "block"] + TOOLS + ARMOR,
}

def make(mat, name):
    if name == "block":
        return block(mat)
    if name == "ore":
        return meteor() if mat == "lun" else netherrack_ore()
    return render(mat, name)

def main():
    sheet = Image.new("RGBA", (16 * 8 * 15 + 15 * 8, 16 * 8 * 2 + 8), (40, 40, 44, 255))
    for r, mat in enumerate(["lun", "ada"]):
        for i, name in enumerate(ITEMS[mat]):
            im = make(mat, name)
            im.save(OUT / f"{mat}_{name}.png")
            big = im.resize((128, 128), Image.NEAREST)
            sheet.alpha_composite(big, (i * 136, r * 136))
    solid_ore().save(OUT / "ada_ore_solid.png")
    sheet.save(Path(__file__).parent / "sheet.png")

if __name__ == "__main__":
    main()
