#!/usr/bin/env python3
"""
Draws each level exactly as MapRenderer does (same layers, same order, same atlas regions),
from the layer dumps written by tools/verify/MapDump.kt. Used to check maps and art without a phone.

    python3 tools/artgen/render_preview.py [--paths]   -> build/preview/<level>.png
"""
import glob
import json
import os
import sys

from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
TILE = 32


def load_atlas(path):
    """Parses the libGDX atlas we write (classic format) into {(name, index): Image}."""
    page = None
    regions = {}
    cur = None
    with open(path) as f:
        lines = [l.rstrip("\n") for l in f]
    sheet = Image.open(os.path.join(os.path.dirname(path), lines[0])).convert("RGBA")
    for line in lines[1:]:
        if not line.strip():
            continue
        if not line.startswith(" ") and ":" not in line:
            cur = {"name": line}
            continue
        if cur is None:
            continue  # page header fields
        k, v = [s.strip() for s in line.split(":", 1)]
        cur[k] = v
        if k == "index":
            x, y = [int(n) for n in cur["xy"].split(",")]
            w, h = [int(n) for n in cur["size"].split(",")]
            regions[(cur["name"], int(v))] = sheet.crop((x, y, x + w, y + h))
    return regions


def render(dump, atlas, show_paths):
    w, h = dump["width"], dump["height"]
    W, H = w * TILE, h * TILE
    img = Image.new("RGBA", (W, H), (0, 0, 0, 255))
    rid = dump["region"]

    def put(region, index, x, y_world_bottom):
        """Blit with libGDX coordinates (x, y = bottom-left in y-up world)."""
        sprite = atlas[(region, index)]
        img.alpha_composite(sprite, (int(round(x)), int(round(H - y_world_bottom - sprite.height))))

    for y in range(h):
        for x in range(w):
            i = y * w + x
            put(f"{rid}/ground", dump["ground"][i], x * TILE, y * TILE)
            if dump["liquid"][i] >= 0:
                put(f"{rid}/liquid", dump["liquid"][i], x * TILE, y * TILE)
            if dump["road"][i] >= 0:
                put(f"{rid}/road", dump["road"][i], x * TILE, y * TILE)

    for sx, sy in dump["slots"]:
        pad = atlas[("common/pad", -1)]
        cx, cy = sx * TILE + 16, sy * TILE + 16
        put("common/pad", -1, cx - pad.width / 2, cy - pad.height / 2)
        put("common/pad_glow", -1, cx - pad.width / 2, cy - pad.height / 2)

    for sx, sy in dump["spawns"]:
        sp = atlas[("common/spawn", -1)]
        x = min(max(sx * TILE + 16 - sp.width / 2, 0), W - sp.width)
        put("common/spawn", -1, x, min(sy * TILE + 2, H - sp.height))

    # y-sorted objects: decor + gate (higher y drawn first)
    objs = [(d[1], f"{rid}/decor_{d[2]}", d[0]) for d in dump["decor"]]
    gx, gy = dump["gate"]
    gw = atlas[("common/gate", -1)].width
    objs.append((gy * TILE - 6, "common/gate", min(max(gx * TILE + 16, gw / 2), W - gw / 2)))
    objs.sort(key=lambda o: -o[0])
    for y, name, x in objs:
        sp = atlas[(name, -1)]
        put(name, -1, x - sp.width / 2, y)

    if show_paths:
        d = ImageDraw.Draw(img)
        colors = [(255, 80, 80, 255), (80, 200, 255, 255), (255, 230, 80, 255)]
        for k, p in enumerate(dump["paths"]):
            pts = [(px, H - py) for px, py in p["pts"]]
            d.line(pts, fill=colors[k % 3], width=2)
    return img


def main():
    atlas = load_atlas(os.path.join(ROOT, "assets", "gfx", "game.atlas"))
    out = os.path.join(ROOT, "build", "preview")
    os.makedirs(out, exist_ok=True)
    show_paths = "--paths" in sys.argv
    for f in sorted(glob.glob(os.path.join(ROOT, "build", "maps", "*.json"))):
        dump = json.load(open(f))
        img = render(dump, atlas, show_paths)
        dst = os.path.join(out, dump["id"] + ("_paths" if show_paths else "") + ".png")
        img.convert("RGB").save(dst)
        print("wrote", os.path.relpath(dst, ROOT))


if __name__ == "__main__":
    main()
