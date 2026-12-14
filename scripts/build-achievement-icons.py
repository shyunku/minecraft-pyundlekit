#!/usr/bin/env python3
"""Rasterize the client mod's pixel-art achievement icons (SVG) into PNG textures.

The SVGs in client-mod/src/main/icons are drawn on a 16x16 grid using only
<rect x y width height fill> elements, so they can be rasterized exactly with
the standard library. Run after editing an icon:

    python scripts/build-achievement-icons.py
"""
import pathlib
import re
import struct
import zlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
SOURCE = ROOT / "client-mod/src/main/icons"
TARGET = ROOT / "client-mod/src/main/resources/assets/pyundlekit/textures/gui/achievement"
RECT = re.compile(r'<rect\s+x="(\d+)"\s+y="(\d+)"\s+width="(\d+)"\s+height="(\d+)"\s+fill="#([0-9a-fA-F]{6})"\s*/>')
SIZE = 16


def rasterize(svg_text):
    pixels = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for x, y, w, h, color in RECT.findall(svg_text):
        rgb = tuple(int(color[i:i + 2], 16) for i in (0, 2, 4))
        for py in range(int(y), min(SIZE, int(y) + int(h))):
            for px in range(int(x), min(SIZE, int(x) + int(w))):
                pixels[py][px] = rgb + (255,)
    return pixels


def write_png(path, pixels):
    raw = b"".join(b"\x00" + b"".join(bytes(p) for p in row) for row in pixels)

    def chunk(kind, data):
        body = kind + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9))
    png += chunk(b"IEND", b"")
    path.write_bytes(png)


def main():
    TARGET.mkdir(parents=True, exist_ok=True)
    for svg in sorted(SOURCE.glob("*.svg")):
        write_png(TARGET / (svg.stem + ".png"), rasterize(svg.read_text(encoding="utf-8")))
        print("built", svg.stem)


if __name__ == "__main__":
    main()
