"""Builds the Astrite / Adamantite textures and client models for the client mod.

The pictures follow the confirmed mock (#34.2): vanilla netherite pictures recolored
with our palettes. The vanilla pictures are read from the Minecraft client jar given
on the command line; only the recolored results are written into the mod resources.

usage: python scripts/ore-art/gen.py <minecraft-client.jar>
"""
import io
import json
import math
import sys
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "client-mod" / "src" / "main" / "resources" / "assets"
NS = RES / "pyundlekit"

LUN = {"o": "#0d0a19", "d": "#211837", "m": "#362756", "l": "#4d3a72", "h": "#6a5890", "c": "#8d8aa4"}
ADA = {"o": "#2b0c15", "d": "#5a1d31", "m": "#8a3150", "l": "#b44e6e", "h": "#dd8aa0", "c": "#f7d3dc"}
SUN = ["#3b1509", "#8a3818", "#cf5f22", "#f39236", "#ffc97a"]
ORANGE = 0.88
STOPS = [0, .22, .45, .7, 1]
TOOLS = ["pickaxe", "sword", "spear", "axe", "shovel", "hoe"]
ARMOR = ["helmet", "chestplate", "leggings", "boots"]
SPIKES = {"pickaxe": 4, "sword": 3, "spear": 2, "axe": 3, "shovel": 2, "hoe": 2, "helmet": 1, "chestplate": 1, "leggings": 1, "boots": 1}
VAN_FOR = {"fragment": "netherite_scrap", "ingot": "netherite_ingot", "template": "netherite_upgrade_smithing_template",
           "block": "block/netherite_block", "afrag": "netherite_scrap"}
# Adamantite ore spots and fragment: crimson, so the ore stands apart from nether gold ore
CRIMSON = ["#4a0610", "#8f0f22", "#d0203a", "#ff5a6a", "#ffb3b8"]
TRIMS = ["quartz", "iron", "netherite", "redstone", "copper", "gold", "emerald", "diamond", "lapis", "amethyst", "resin"]


def hx(h):
    return [int(h[i:i + 2], 16) for i in (1, 3, 5)]


def hsv(r, g, b):
    mx, mn = max(r, g, b), min(r, g, b)
    return {"s": (mx - mn) / mx if mx else 0, "v": mx / 255, "lum": (r * 0.3 + g * 0.59 + b * 0.11) / 255}


class Jar:
    def __init__(self, path):
        self.z = zipfile.ZipFile(path)

    def tex(self, name):
        p = name if "/" in name else "item/" + name
        im = Image.open(io.BytesIO(self.z.read(f"assets/minecraft/textures/{p}.png"))).convert("RGBA")
        return im


def ramp_for(mat):
    p = LUN if mat == "lun" else ADA
    r = [p[k] for k in "odmlh"]
    if mat == "lun":
        r[4] = p["c"]
    return r


def color_at(ramp, t):
    t = max(0.0, min(1.0, t))
    k = 0
    while k < 3 and t > STOPS[k + 1]:
        k += 1
    f = (t - STOPS[k]) / (STOPS[k + 1] - STOPS[k])
    a, b = hx(ramp[k]), hx(ramp[k + 1])
    return [round(a[j] + (b[j] - a[j]) * f) for j in range(3)]


def sunset(col, t, f):
    """Blend a ramp color toward the orange ramp by f (0 pink .. 1 orange)."""
    tt = max(0.0, min(1.0, t))
    k = 0
    while k < 3 and tt > STOPS[k + 1]:
        k += 1
    ff = (tt - STOPS[k]) / (STOPS[k + 1] - STOPS[k])
    a, b = hx(SUN[k]), hx(SUN[k + 1])
    oc = [(a[j] + (b[j] - a[j]) * ff) * ORANGE for j in range(3)]
    return [round(col[j] + (oc[j] - col[j]) * f) for j in range(3)]


def smooth(g):
    u = max(0.0, min(1.0, (g - 0.2) / 0.65))
    return u * u * (3 - 2 * u)


def build(jar, mat, name, src_name, dia_name=None):
    """Port of the mock's build(): recolor a 16x16 vanilla picture."""
    src = jar.tex(src_name)
    w, h = src.size
    n = w * h
    d = list(src.getdata())
    dia = list(jar.tex(dia_name).getdata()) if dia_name else None
    o = [list(px) for px in d]
    lun = mat == "lun"
    ramp = ramp_for(mat)
    tint = []
    for i in range(n):
        r, g, b, a = d[i]
        if a < 128:
            continue
        c = hsv(r, g, b)
        if name == "ore" and mat == "ada":
            if b < g * 0.7 or r > 200:
                tint.append(i)
            continue
        if name == "ore":
            if c["s"] > 0.35:
                tint.append(i)
            elif lun:
                o[i] = [int(r * .5 + 8), int(g * .45), int(b * .5 + 10), a]
            continue
        if lun and name == "template" and b - r > 30 and g - r > 30:
            continue  # the gem: turned blue below
        if dia and dia[i][3] > 0:
            R, G, B, _ = dia[i]
            if R > G > B and hsv(R, G, B)["s"] > 0.3:
                continue
        tint.append(i)

    def prj(i):
        x, y = i % w, i // w
        return y if name in ARMOR else x - y

    pmn = min((prj(i) for i in tint), default=0)
    pmx = max((prj(i) for i in tint), default=0)
    lums = [hsv(*d[i][:3])["lum"] for i in tint]
    rmn, rmx = (min(lums), max(lums)) if lums else (0, 1)
    L = [-1] * n
    for i in tint:
        lum = hsv(*d[i][:3])["lum"]
        t = lum / 0.5
        if name == "ore":
            t = 0.25 + t * 0.6
        if name == "raw":
            t = 0.08 + 0.9 * (lum - rmn) / max(0.01, rmx - rmn)
        L[i] = min(4, math.floor(t * 4.999))
        if lun and name not in ("ore", "block") and L[i] == 2 and (i * 37) % 13 == 0:
            t -= .15
        col = color_at(ramp, t)
        if mat == "ada":
            g = (prj(i) - pmn) / (pmx - pmn) if pmx > pmn else 0.5
            col = sunset(col, t, smooth(g))
        o[i] = col + [255]

    base = name.replace("_in_hand", "")
    if lun and base in SPIKES:
        def alpha(i):
            return 0 <= i < n and o[i][3] > 0
        cand = []
        for y in range(h):
            for x in range(w):
                i = y * w + x
                if alpha(i):
                    continue
                nb = [(dx, dy) for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0))
                      if 0 <= x + dx < w and 0 <= y + dy < h and alpha((y + dy) * w + x + dx)]
                if len(nb) != 1:
                    continue
                dx, dy = nb[0]
                j = (y + dy) * w + (x + dx)
                if L[j] < 0:
                    continue
                bx, by = x - dx, y - dy
                if 0 <= bx < w and 0 <= by < h and alpha(by * w + bx):
                    continue
                around = 0
                for yy in (-1, 0, 1):
                    for xx in (-1, 0, 1):
                        q = (y + dy + yy) * w + (x + dx + xx)
                        if 0 <= q < n and L[q] >= 0:
                            around += 1
                cand.append((10 - around, x, y))
        cand.sort(key=lambda c: (-c[0], c[2], c[1]))
        pick = []
        for _, x, y in cand:
            if len(pick) >= SPIKES[base]:
                break
            if all(abs(px - x) + abs(py - y) >= 5 for px, py in pick):
                pick.append((x, y))
        if base == "axe":
            pick = [(9, 0), (5, 5)]
        if base == "sword":
            for x, y in list(pick):
                m = (15 - y, 15 - x)
                if not alpha(m[1] * w + m[0]) and m not in pick:
                    pick.append(m)
        o0 = hx(ramp[0])
        for x, y in pick:
            o[y * w + x] = o0 + [255]

    if lun and name == "template":
        # the vanilla gem keeps its shape and three brightness steps, in blue
        gem = [i for i in range(n) if d[i][3] >= 128 and d[i][2] - d[i][0] > 30 and d[i][1] - d[i][0] > 30]
        levels = sorted({hsv(*d[i][:3])["lum"] for i in gem})
        blue = ["#4a7ddc", "#6aa2f5", "#c2dcff"]
        for i in gem:
            rank = levels.index(hsv(*d[i][:3])["lum"])
            k = min(2, rank * 3 // max(1, len(levels)))
            o[i] = hx(blue[k]) + [255]

    if mat == "ada" and name in ("ore", "afrag") and tint:
        lo, hi = rmn, rmx
        for i in tint:
            t = (hsv(*d[i][:3])["lum"] - lo) / max(0.01, hi - lo)
            u = min(3.999, t * 4)  # smooth along the ramp, like the mock
            a, b = hx(CRIMSON[int(u)]), hx(CRIMSON[int(u) + 1])
            f = u - int(u)
            o[i] = [int(a[j] + (b[j] - a[j]) * f) for j in range(3)] + [255]

    if name in ARMOR and name != "boots":
        xs = [i % w for i in range(n) if d[i][3] > 0]
        mn, mx = min(xs), max(xs)
        for y in range(h):
            for x in range(w):
                if x >= (mn + mx + 1) / 2:
                    continue
                xr = mn + mx - x
                if xr == x or xr > w - 1:
                    continue
                o[y * w + xr] = list(o[y * w + x])

    out = Image.new("RGBA", (w, h))
    out.putdata([tuple(p) for p in o])
    return out


def worn(jar, mat, layer):
    """Recolor the worn netherite armor layer (64x32): same ramp, Adamantite warms toward the feet."""
    src = jar.tex(f"entity/equipment/{layer}/netherite")
    w, h = src.size
    d = list(src.getdata())
    ramp = ramp_for(mat)
    out = []
    for i, (r, g, b, a) in enumerate(d):
        if a == 0:
            out.append((0, 0, 0, 0))
            continue
        x, y = i % w, i // w
        t = hsv(r, g, b)["lum"] / 0.5
        col = color_at(ramp, t)
        if mat == "ada":
            fy = max(0.0, min(1.0, (y - 20) / 12)) if y >= 16 else 0.0
            if y < 16:
                body = 0.1                      # helmet
            elif layer == "humanoid" and x < 16:
                body = 0.95                     # boots
            elif layer == "humanoid":
                body = 0.3 + 0.3 * fy           # chestplate (body and arms)
            elif x < 16:
                body = 0.65 + 0.3 * fy          # leggings legs
            else:
                body = 0.55                     # leggings waist
            col = sunset(col, t, smooth(body))
        out.append(tuple(col) + (a,))
    im = Image.new("RGBA", (w, h))
    im.putdata(out)
    return im


def save(im, rel):
    p = NS / "textures" / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    im.save(p)


def jdump(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def item_def(item_id, model_obj):
    jdump(NS / "items" / f"{item_id}.json", {"model": model_obj})


def simple(model):
    return {"type": "minecraft:model", "model": model}


def model(rel, obj):
    jdump(NS / "models" / f"{rel}.json", obj)


def main():
    jar = Jar(sys.argv[1])
    armor_over(jar)
    mats = {"lun": "astrite", "ada": "adamantite"}
    for mat, word in mats.items():
        # tools
        for t in TOOLS:
            iid = f"{word}_{t}"
            save(build(jar, mat, t, f"netherite_{t}", f"diamond_{t}"), f"item/{iid}.png")
            if t == "spear":
                save(build(jar, mat, "spear_in_hand", "netherite_spear_in_hand", "diamond_spear_in_hand"), f"item/{iid}_in_hand.png")
                model(f"item/{iid}", {"parent": "minecraft:item/generated", "textures": {"layer0": f"pyundlekit:item/{iid}"}})
                model(f"item/{iid}_in_hand", {"parent": "minecraft:item/spear_in_hand", "textures": {"layer0": f"pyundlekit:item/{iid}_in_hand"}})
                jdump(NS / "items" / f"{iid}.json", {
                    "model": {"type": "minecraft:select", "property": "minecraft:display_context",
                              "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": simple(f"pyundlekit:item/{iid}")}],
                              "fallback": simple(f"pyundlekit:item/{iid}_in_hand")},
                    "swap_animation_scale": 1.95})
            else:
                model(f"item/{iid}", {"parent": "minecraft:item/handheld", "textures": {"layer0": f"pyundlekit:item/{iid}"}})
                item_def(iid, simple(f"pyundlekit:item/{iid}"))
        # armor (item icons with trim overlays)
        for a in ARMOR:
            iid = f"{word}_{a}"
            save(build(jar, mat, a, f"netherite_{a}"), f"item/{iid}.png")
            model(f"item/{iid}", {"parent": "minecraft:item/generated", "textures": {"layer0": f"pyundlekit:item/{iid}"}})
            cases = []
            for tm in TRIMS:
                model(f"item/{iid}_{tm}_trim", {"parent": "minecraft:item/generated", "textures": {
                    "layer0": f"pyundlekit:item/{iid}", "layer1": f"minecraft:trims/items/{a}_trim_{tm}"}})
                cases.append({"when": f"minecraft:{tm}", "model": simple(f"pyundlekit:item/{iid}_{tm}_trim")})
            item_def(iid, {"type": "minecraft:select", "property": "minecraft:trim_material", "cases": cases,
                           "fallback": simple(f"pyundlekit:item/{iid}")})
        # worn armor
        for layer in ("humanoid", "humanoid_leggings"):
            save(worn(jar, mat, layer), f"entity/equipment/{layer}/{word}.png")
        jdump(NS / "equipment" / f"{word}.json", {"layers": {
            "humanoid": [{"texture": f"pyundlekit:{word}"}],
            "humanoid_baby": [{"texture": f"pyundlekit:{word}"}],
            "humanoid_leggings": [{"texture": f"pyundlekit:{word}"}]}})
        # materials
        flat = {"ingot": f"{word}_ingot"}
        if mat == "lun":
            flat.update({"fragment": "astrite_fragment", "template": "astrite_upgrade_smithing_template"})
        else:
            flat.update({"afrag": "adamantite_fragment"})
        for kind, iid in flat.items():
            save(build(jar, mat, kind, VAN_FOR[kind]), f"item/{iid}.png")
            model(f"item/{iid}", {"parent": "minecraft:item/generated", "textures": {"layer0": f"pyundlekit:item/{iid}"}})
            item_def(iid, simple(f"pyundlekit:item/{iid}"))
        # blocks
        blocks = {f"{word}_block": build(jar, mat, "block", "block/netherite_block")}
        if mat == "lun":
            blocks["meteor_block"] = build(jar, mat, "ore", "block/deepslate_diamond_ore")
        else:
            blocks["adamantite_ore"] = build(jar, mat, "ore", "block/nether_gold_ore")
        if mat == "ada":
            # the confirmed mock picture, kept as is (the ramp above rounds a few pixels one step apart)
            blocks["adamantite_ore"] = Image.open(Path(__file__).with_name("adamantite_ore.png")).convert("RGBA")
        for bid, im in blocks.items():
            save(im, f"block/{bid}.png")
            model(f"block/{bid}", {"parent": "minecraft:block/cube_all", "textures": {"all": f"pyundlekit:block/{bid}"}})
            item_def(bid, simple(f"pyundlekit:block/{bid}"))

    # carrier blocks: vanilla states the server uses for our blocks (see CustomBlock in the plugin)
    mc = RES / "minecraft" / "blockstates"
    jdump(mc / "petrified_oak_slab.json", {"variants": {
        "type=bottom": {"model": "minecraft:block/petrified_oak_slab"},
        "type=double": {"model": "pyundlekit:block/adamantite_ore"},
        "type=top": {"model": "minecraft:block/petrified_oak_slab_top"}}})
    for block, inside_model, ours in (("mushroom_stem", "mushroom_stem", {"astrite_block": ()}),
                                      ("brown_mushroom_block", "brown_mushroom_block", {"adamantite_block": ()}),
                                      ("red_mushroom_block", "red_mushroom_block", {"meteor_block": (), "meteor_core": ("north", "down")})):
        jdump(mc / f"{block}.json", mushroom_states(jar, block, ours))


def armor_over(jar):
    """Gold armor icons drawn over the vanilla row for armor above 20 (half: the grey right side is left out)."""
    gold = {(0xe6, 0xe7, 0xf2): "#fff3a0", (0xb8, 0xb9, 0xc4): "#f2c230", (0x69, 0x6a, 0x70): "#a8781a"}
    for kind in ("full", "half"):
        src = jar.tex(f"gui/sprites/hud/armor_{kind}")
        px = []
        for r, g, b, a in src.getdata():
            if a == 0 or (r, g, b) == (0x3d, 0x3d, 0x3d):
                px.append((0, 0, 0, 0))
            elif (r, g, b) in gold:
                px.append(tuple(hx(gold[(r, g, b)])) + (255,))
            else:
                px.append((r, g, b, a))
        out = Image.new("RGBA", src.size)
        out.putdata(px)
        save(out, f"gui/sprites/hud/armor_over_{kind}.png")


def mushroom_states(jar, block, ours):
    """
    Vanilla multipart, except that the states in ours (block id -> faces that are true) show our blocks instead.
    Ours are variants: a multipart block takes the particles of every state from its first model.
    """
    vanilla = json.loads(jar.z.read(f"assets/minecraft/blockstates/{block}.json"))
    faces = ["north", "east", "south", "west", "up", "down"]
    parts = []
    for part in vanilla["multipart"]:
        when = part["when"]
        (face, val), = when.items()
        if val == "false":
            others = [{f: "true"} for f in faces if f != face]
            part = {"apply": part["apply"], "when": {"AND": [{face: "false"}, {"OR": others}]}}
        parts.append(part)
    variants = {",".join(f"{f}={str(f in on).lower()}" for f in faces): {"model": f"pyundlekit:block/{bid}"} for bid, on in ours.items()}
    return {"variants": variants, "multipart": parts}


if __name__ == "__main__":
    main()
