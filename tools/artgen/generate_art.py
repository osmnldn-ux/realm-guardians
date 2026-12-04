#!/usr/bin/env python3
"""
Realm Guardians - original pixel-art generator.

Every sprite is drawn here from palette-indexed arrays (no external assets), then scaled 2x
(16-bit look: each art pixel = 2x2 world pixels) and packed into a libGDX texture atlas.

    python3 tools/artgen/generate_art.py            # writes assets/gfx/game.png + game.atlas
                                                     # and android/res/mipmap-*/ic_launcher.png
Deterministic: same script -> byte-identical output.
"""
import math
import os
import random
import sys

import numpy as np
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SCALE = 2          # art pixel -> world pixel
T = 16             # tile size in art pixels (32 world px)


def hexc(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


# --------------------------------------------------------------------------------------
# Palettes. Each region has its own ramps (dark -> light) for a consistent look.
# --------------------------------------------------------------------------------------
OUTLINE = "#1a1210"
SHADOW = (10, 8, 12, 90)

REGIONS = {
    "meadows": dict(
        ground=["#2f5a26", "#3e7a2e", "#4f9637", "#64ad43", "#86c95a"],
        road=["#6b4a2b", "#8a6239", "#a77c4a", "#c39a62", "#d9b77e"],
        liquid=["#1d3f6e", "#2a5d9a", "#3b7fc4", "#62a6e0", "#b4e0f8"],
        shore=["#9c8150", "#c8ad72"],
        liquid_kind="water",
    ),
    "forest": dict(
        ground=["#1a2f1d", "#233f27", "#2d5131", "#3b663d", "#517f4d"],
        road=["#3a2a1d", "#52402b", "#6a5439", "#836c4d", "#9e8763"],
        liquid=["#16302c", "#1f4640", "#2a5f55", "#3f7f6c", "#79b090"],
        shore=["#3a2c1c", "#5e4a2e"],
        liquid_kind="swamp",
    ),
    "wastes": dict(
        ground=["#4a2418", "#61301e", "#7a4127", "#965632", "#b56f42"],
        road=["#2e2622", "#453932", "#5d4f46", "#79695c", "#978574"],
        liquid=["#5a0e05", "#a3200a", "#e04a12", "#ff8a1f", "#ffd96a"],
        shore=["#1c1412", "#33241e"],
        liquid_kind="lava",
    ),
    "citadel": dict(
        ground=["#8496ae", "#a6b6ca", "#c3d1e1", "#dce6f1", "#f4f8fc"],
        road=["#3e4c60", "#54667b", "#6c8097", "#8b9eb4", "#a9bacd"],
        liquid=["#2a5f86", "#3f86b0", "#64b0d4", "#9bd6ee", "#e0f6fd"],
        shore=["#eef4fa", "#ffffff"],
        liquid_kind="ice",
    ),
}

WOOD = ["#2e1c10", "#4a2f19", "#6a4426", "#8c5d36", "#ad7a4b"]
STONE = ["#30333b", "#4d525d", "#6f7682", "#959ca8", "#c0c6cf"]
LEAF_MEADOW = ["#1d4520", "#2a632b", "#3b8333", "#55a543", "#83cb5f"]
LEAF_DARK = ["#0f2618", "#173a23", "#1f4e2e", "#2c673b", "#3f8550"]
PINE = ["#0e2a1f", "#163d2b", "#1f5238", "#2b6a47", "#3e875a"]
SNOW = ["#9fb2c8", "#c4d3e3", "#e1eaf4", "#f6f9fd", "#ffffff"]
ICE = ["#2f5f9a", "#4787cc", "#74b4ec", "#aedaf9", "#e8f7ff"]
OBSID = ["#120c16", "#221a2a", "#382b44", "#54436a", "#7d6a98"]
REDROCK = ["#3b1a12", "#5a2a1b", "#7c3d26", "#9e5535", "#c27349"]
BONE = ["#6e6555", "#998f7b", "#c6bba3", "#e6dec8", "#fbf6e8"]
GOLD = ["#6b4a0f", "#a8761a", "#d9a72c", "#f5d25a", "#fff3b0"]
BANNER = ["#14254d", "#1f3a78", "#2e56a8", "#4878d0", "#78a6ee"]
PURPLE = ["#1e0f2e", "#3a1a5a", "#5e2a8e", "#8a46c4", "#c08af0"]


class Sprite:
    """Palette-indexed image. Index 0 is transparent."""

    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = np.zeros((h, w), dtype=np.uint8)
        self.pal = [(0, 0, 0, 0)]
        self._lookup = {}

    def c(self, color):
        """Palette index for a color (hex string or RGBA tuple)."""
        rgba = hexc(color) if isinstance(color, str) else tuple(color)
        if rgba not in self._lookup:
            self._lookup[rgba] = len(self.pal)
            self.pal.append(rgba)
        return self._lookup[rgba]

    def set(self, x, y, color):
        x, y = int(x), int(y)
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y, x] = self.c(color)

    def get(self, x, y):
        if 0 <= x < self.w and 0 <= y < self.h:
            return self.px[y, x]
        return 0

    def fill(self, color):
        self.px[:, :] = self.c(color)

    def rect(self, x0, y0, x1, y1, color):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.set(x, y, color)

    def rgba(self, scale=SCALE):
        pal = np.array(self.pal, dtype=np.uint8)
        img = pal[self.px]
        if scale != 1:
            img = img.repeat(scale, axis=0).repeat(scale, axis=1)
        return img


# --------------------------------------------------------------------------------------
# Drawing helpers
# --------------------------------------------------------------------------------------
LIGHT = (-0.55, -0.75)  # light comes from the upper-left (image coords, y down)


def shade_index(nx, ny, levels=5, jitter=0.0, rng=None):
    nz = math.sqrt(max(0.0, 1 - nx * nx - ny * ny))
    lit = -(nx * LIGHT[0] + ny * LIGHT[1]) * 0.9 + nz * 0.55
    if rng is not None and jitter:
        lit += (rng.random() - 0.5) * jitter
    # map lit (~ -0.9..1.3) into ramp 1..levels-1 (ramp[0] reserved for deep shade / outline)
    t = (lit + 0.5) / 1.6
    return max(1, min(levels - 1, int(1 + t * (levels - 1))))


def blob(s, cx, cy, rx, ry, ramp, rng=None, jitter=0.0, only_empty=False):
    for y in range(int(cy - ry - 1), int(cy + ry + 2)):
        for x in range(int(cx - rx - 1), int(cx + rx + 2)):
            nx = (x + 0.5 - cx) / rx
            ny = (y + 0.5 - cy) / ry
            if nx * nx + ny * ny <= 1.0:
                if only_empty and s.get(x, y):
                    continue
                s.set(x, y, ramp[shade_index(nx, ny, len(ramp), jitter, rng)])


def tri(s, cx, top, bottom, half_w, ramp, rng=None, snow=None):
    """Upright triangle (pine layer), lit from the left."""
    for y in range(top, bottom + 1):
        t = (y - top + 1) / (bottom - top + 1)
        hw = half_w * t
        for x in range(int(math.floor(cx - hw)), int(math.ceil(cx + hw))):
            nx = (x + 0.5 - cx) / max(hw, 0.5)
            idx = 3 if nx < -0.25 else (2 if nx < 0.35 else 1)
            if rng and rng.random() < 0.15:
                idx = max(1, idx - 1)
            col = ramp[idx]
            if snow and y - top <= 1 + int(t * 1.5) and rng and rng.random() < 0.85:
                col = snow[3 if nx < 0.2 else 2]
            s.set(x, y, col)


def outline(s, color=OUTLINE):
    oi = s.c(color)
    src = s.px.copy()
    solid = src != 0
    edge = np.zeros_like(solid)
    edge[1:, :] |= solid[:-1, :]
    edge[:-1, :] |= solid[1:, :]
    edge[:, 1:] |= solid[:, :-1]
    edge[:, :-1] |= solid[:, 1:]
    s.px[(~solid) & edge] = oi


def ground_shadow(s, cx, cy, rx, ry):
    """Soft contact shadow, drawn only under transparent pixels (after outline)."""
    si = s.c(SHADOW)
    for y in range(int(cy - ry), int(cy + ry) + 1):
        for x in range(int(cx - rx), int(cx + rx) + 1):
            nx = (x + 0.5 - cx) / rx
            ny = (y + 0.5 - cy) / ry
            if nx * nx + ny * ny <= 1 and s.get(x, y) == 0 and 0 <= x < s.w and 0 <= y < s.h:
                s.px[y, x] = si


def line(s, x0, y0, x1, y1, color):
    n = int(max(abs(x1 - x0), abs(y1 - y0))) + 1
    for i in range(n):
        t = i / max(1, n - 1)
        s.set(round(x0 + (x1 - x0) * t), round(y0 + (y1 - y0) * t), color)


# --------------------------------------------------------------------------------------
# Tiles
# --------------------------------------------------------------------------------------
def ground_tile(region, variant, seed):
    p = REGIONS[region]
    g = p["ground"]
    rng = random.Random(seed)
    s = Sprite(T, T)
    s.fill(g[2])
    for y in range(T):
        for x in range(T):
            r = rng.random()
            if r < 0.13:
                s.set(x, y, g[1])
            elif r < 0.22:
                s.set(x, y, g[3])
    if region == "meadows" or region == "forest":
        tufts = [2, 5, 3, 7][variant]
        for _ in range(tufts):
            x, y = rng.randrange(1, T - 1), rng.randrange(2, T)
            s.set(x, y, g[3]); s.set(x - 1, y - 1, g[4]); s.set(x + 1, y - 1, g[3])
        if variant == 2:
            for _ in range(2):
                x, y = rng.randrange(1, T - 1), rng.randrange(1, T - 1)
                s.set(x, y, "#f2e6a0" if region == "meadows" else "#8fa86a")
        if variant == 3:
            for _ in range(10):
                s.set(rng.randrange(T), rng.randrange(T), g[0])
    elif region == "wastes":
        cracks = [1, 2, 2, 3][variant]
        for _ in range(cracks):
            x, y = rng.randrange(T), rng.randrange(T)
            for _ in range(rng.randrange(3, 7)):
                s.set(x, y, g[0]); s.set(x + 1, y, g[1])
                x += rng.choice([-1, 0, 1]); y += rng.choice([0, 1])
        if variant == 3:
            for _ in range(3):
                s.set(rng.randrange(T), rng.randrange(T), "#ff8a1f")
    else:  # citadel snow
        for _ in range([3, 5, 4, 6][variant]):
            s.set(rng.randrange(T), rng.randrange(T), g[4])
        if variant >= 2:
            for _ in range(4):
                x, y = rng.randrange(1, T - 1), rng.randrange(1, T - 1)
                s.set(x, y, g[0] if variant == 3 else g[1])
    return s


def edge_tile(region, mask, kind, seed):
    """Auto-tile for road (kind='road') or liquid (kind='liquid'). mask bits: N=1 E=2 S=4 W=8."""
    p = REGIONS[region]
    g = p["ground"]
    rng = random.Random(seed)
    s = Sprite(T, T)
    ramp = p[kind]
    # base fill
    for y in range(T):
        for x in range(T):
            r = rng.random()
            if kind == "road":
                col = ramp[2] if r > 0.25 else (ramp[1] if r < 0.12 else ramp[3])
            else:
                col = ramp[2] if r > 0.1 else ramp[1]
            s.set(x, y, col)
    if kind == "road":
        for _ in range(4):  # pebbles
            x, y = rng.randrange(2, T - 2), rng.randrange(2, T - 2)
            s.set(x, y, ramp[4]); s.set(x + 1, y + 1, ramp[0])
    else:
        lk = p["liquid_kind"]
        if lk in ("water", "swamp"):
            for _ in range(3):
                x, y = rng.randrange(2, T - 4), rng.randrange(3, T - 2)
                for i in range(3):
                    s.set(x + i, y, ramp[3])
                s.set(x + 1, y - 1, ramp[4] if lk == "water" else ramp[3])
            if lk == "swamp":
                for _ in range(2):
                    x, y = rng.randrange(2, T - 2), rng.randrange(2, T - 2)
                    s.set(x, y, "#5f8a3a"); s.set(x + 1, y, "#7aa44a")  # lily pads
        elif lk == "lava":
            for _ in range(5):
                blob_x, blob_y = rng.randrange(T), rng.randrange(T)
                for dy in range(-1, 2):
                    for dx in range(-1, 2):
                        if rng.random() < 0.7:
                            s.set(blob_x + dx, blob_y + dy, ramp[3])
                s.set(blob_x, blob_y, ramp[4])
            for _ in range(3):
                x, y = rng.randrange(T), rng.randrange(T)
                s.set(x, y, ramp[0]); s.set(x + 1, y, ramp[1])  # cooling crust
        else:  # ice
            for _ in range(2):
                x, y = rng.randrange(T), rng.randrange(T)
                for i in range(4):
                    s.set(x + i, y - i, ramp[4] if i % 2 == 0 else ramp[3])
            x, y = rng.randrange(T), rng.randrange(T)
            for _ in range(5):
                s.set(x, y, ramp[1]); x += rng.choice([-1, 1]); y += 1

    # borders on sides without a neighbor: [ground, (shore), dark edge]
    if kind == "road":
        bands = [g[2], ramp[0]]
    else:
        bands = [g[2], p["shore"][1], p["shore"][0], ramp[1]]
        if p["liquid_kind"] == "ice":
            bands = [g[2], p["shore"][1], ramp[3], ramp[1]]
    depth = len(bands)

    def band_at(x, y):
        """Return band index (0 = outermost) or None if pixel is inside."""
        dists = []
        if not mask & 1: dists.append(y)               # N is top row (image y=0)
        if not mask & 4: dists.append(T - 1 - y)       # S
        if not mask & 8: dists.append(x)               # W
        if not mask & 2: dists.append(T - 1 - x)       # E
        # rounded convex corners
        corners = []
        if not mask & 1 and not mask & 8: corners.append((x, y))
        if not mask & 1 and not mask & 2: corners.append((T - 1 - x, y))
        if not mask & 4 and not mask & 8: corners.append((x, T - 1 - y))
        if not mask & 4 and not mask & 2: corners.append((T - 1 - x, T - 1 - y))
        d = min(dists) if dists else 99
        r = depth + 2.0
        for cx, cy in corners:
            if cx < r and cy < r:
                dd = r - math.hypot(r - cx - 0.5, r - cy - 0.5)
                d = min(d, int(math.floor(dd)))
        return d if d < depth else None

    for y in range(T):
        for x in range(T):
            b = band_at(x, y)
            if b is None:
                continue
            b = max(0, b)
            # irregular outer edge: sometimes extend ground one band inward
            if b == 1 and rng.random() < 0.25:
                b = 0
            col = bands[b]
            if b == 0:
                r = rng.random()
                col = g[2] if r > 0.2 else (g[1] if r < 0.1 else g[3])
            s.set(x, y, col)
    return s


# --------------------------------------------------------------------------------------
# Decor
# --------------------------------------------------------------------------------------
def tree_round(leaf, seed, w=18, h=24, wide=1.0):
    rng = random.Random(seed)
    s = Sprite(w, h)
    cx = w / 2
    s.rect(int(cx) - 1, h - 9, int(cx), h - 2, WOOD[2])
    s.set(int(cx) - 1, h - 8, WOOD[3]); s.set(int(cx), h - 4, WOOD[1])
    blob(s, cx, h - 14, 7.2 * wide, 6.2, leaf, rng, 0.35)
    blob(s, cx - 4.2 * wide, h - 11, 3.8, 3.2, leaf, rng, 0.35)
    blob(s, cx + 4.2 * wide, h - 11, 3.8, 3.2, leaf, rng, 0.35)
    for _ in range(10):  # leaf texture
        x, y = rng.randrange(w), rng.randrange(h - 8)
        if s.get(x, y) and s.get(x, y + 1):
            s.set(x, y, leaf[rng.choice([1, 3])])
    outline(s)
    ground_shadow(s, cx, h - 1.5, 6 * wide, 1.6)
    return s


def pine(seed, snowy=False, ramp=PINE):
    rng = random.Random(seed)
    w, h = 16, 26
    s = Sprite(w, h)
    cx = w / 2
    s.rect(int(cx) - 1, h - 5, int(cx), h - 2, WOOD[1])
    tri(s, cx, 1, 10, 4.5, ramp, rng, SNOW if snowy else None)
    tri(s, cx, 6, 16, 6.2, ramp, rng, SNOW if snowy else None)
    tri(s, cx, 11, 21, 7.6, ramp, rng, SNOW if snowy else None)
    outline(s)
    ground_shadow(s, cx, h - 1.5, 5.5, 1.5)
    return s


def bush(leaf, seed, w=12, h=9, snow=False, berries=None):
    rng = random.Random(seed)
    s = Sprite(w, h)
    blob(s, w / 2, h - 4.2, 4.8, 3.4, leaf, rng, 0.4)
    blob(s, w / 2 - 2.5, h - 5.2, 2.6, 2.4, leaf, rng, 0.3)
    blob(s, w / 2 + 2.6, h - 4.8, 2.6, 2.2, leaf, rng, 0.3)
    if snow:
        for x in range(w):
            for y in range(h):
                if s.get(x, y) and not s.get(x, y - 1) and rng.random() < 0.9:
                    s.set(x, y, SNOW[3]); s.set(x, y + 1, SNOW[2]) if rng.random() < 0.5 else None
    if berries:
        for _ in range(3):
            x, y = rng.randrange(2, w - 2), rng.randrange(2, h - 3)
            if s.get(x, y):
                s.set(x, y, berries)
    outline(s)
    ground_shadow(s, w / 2, h - 1.2, 4.5, 1.2)
    return s


def rock(ramp, seed, w=11, h=8, cap=None, cap_ramp=None):
    rng = random.Random(seed)
    s = Sprite(w, h)
    blob(s, w / 2 - 0.5, h - 3.8, 4.6, 3.2, ramp, rng, 0.25)
    blob(s, w / 2 + 2, h - 3.0, 2.4, 2.0, ramp, rng, 0.2)
    if cap:
        for x in range(w):
            for y in range(h):
                if s.get(x, y) and not s.get(x, y - 1):
                    s.set(x, y, cap_ramp[3])
                    if rng.random() < 0.6:
                        s.set(x, y + 1, cap_ramp[2])
    s.set(int(w / 2) - 2, h - 5, ramp[4])
    outline(s)
    ground_shadow(s, w / 2, h - 1, 4.8, 1.2)
    return s


def flowers(seed, colors):
    rng = random.Random(seed)
    s = Sprite(11, 7)
    for i in range(5):
        x = 1 + i * 2 + rng.randrange(0, 2)
        top = rng.randrange(1, 4)
        for y in range(top + 1, 7):
            s.set(x, y, LEAF_MEADOW[3] if y % 2 else LEAF_MEADOW[2])
        col = colors[rng.randrange(len(colors))]
        s.set(x, top, col); s.set(x - 1, top, col); s.set(x + 1, top, col); s.set(x, top - 1, col)
        s.set(x, top, "#fff6c0")
    return s


def stump(seed):
    s = Sprite(10, 8)
    s.rect(2, 3, 7, 6, WOOD[2])
    s.rect(2, 3, 3, 6, WOOD[3])
    s.rect(6, 3, 7, 6, WOOD[1])
    blob(s, 5, 3, 3.2, 1.6, [WOOD[1], WOOD[3], WOOD[4], WOOD[4], WOOD[4]])
    s.set(5, 3, WOOD[2]); s.set(4, 3, WOOD[3])
    outline(s)
    ground_shadow(s, 5, 7, 4.5, 1)
    return s


def mushroom(seed):
    s = Sprite(9, 9)
    s.rect(3, 4, 5, 7, "#e9e2cf"); s.rect(5, 4, 5, 7, "#c7bfa8")
    red = ["#5a1212", "#8f2420", "#c73a2e", "#e8604c", "#ff8f78"]
    for y in range(0, 5):
        for x in range(0, 9):
            nx = (x + 0.5 - 4.5) / 4.3
            ny = (y + 0.5 - 4.6) / 4.0
            if nx * nx + ny * ny <= 1 and y <= 4:
                s.set(x, y, red[shade_index(nx, ny)])
    for (x, y) in [(3, 1), (6, 2), (2, 3)]:
        s.set(x, y, "#fff4e0")
    outline(s)
    ground_shadow(s, 4.5, 8, 3.2, 0.9)
    return s


def fern(seed):
    rng = random.Random(seed)
    s = Sprite(13, 9)
    for ang in [-70, -40, -15, 15, 40, 70]:
        a = math.radians(ang - 90)
        for r in range(1, 6):
            x = 6.5 + math.cos(a) * r * 1.2
            y = 8 + math.sin(a) * r
            s.set(x, y, PINE[3] if r < 4 else PINE[4])
            if r % 2 == 0:
                s.set(x + 1, y, PINE[2])
    outline(s, "#0c1a10")
    return s


def dead_tree(seed):
    s = Sprite(16, 22)
    c = WOOD[1]
    s.rect(7, 8, 8, 20, c); s.rect(7, 8, 7, 20, WOOD[2])
    line(s, 7, 12, 3, 7, c); line(s, 3, 7, 2, 4, c)
    line(s, 8, 10, 12, 5, c); line(s, 12, 5, 14, 4, c)
    line(s, 7, 8, 6, 2, c); line(s, 8, 8, 9, 1, c)
    line(s, 4, 9, 1, 9, c)
    outline(s)
    ground_shadow(s, 8, 20.5, 5, 1.3)
    return s


def spire(ramp, seed, w=11, h=22, glow=None):
    rng = random.Random(seed)
    s = Sprite(w, h)
    cx = w / 2
    for y in range(h - 1):
        t = (y + 1) / (h - 1)
        hw = 1 + 3.8 * t ** 0.8
        for x in range(int(cx - hw), int(math.ceil(cx + hw))):
            nx = (x + 0.5 - cx) / hw
            idx = 3 if nx < -0.3 else (2 if nx < 0.4 else 1)
            if rng.random() < 0.12:
                idx = max(1, idx - 1)
            s.set(x, y, ramp[idx])
    for _ in range(4):
        y = rng.randrange(5, h - 3)
        x = int(cx + rng.randrange(-2, 2))
        s.set(x, y, ramp[0])
    if glow:
        for _ in range(3):
            y = rng.randrange(8, h - 3)
            s.set(int(cx) + rng.randrange(-1, 2), y, glow)
    outline(s)
    ground_shadow(s, cx, h - 1, 5, 1.2)
    return s


def shards(ramp, seed, w=12, h=12, count=3, tall=9, glow=None):
    rng = random.Random(seed)
    s = Sprite(w, h)
    base = h - 2
    xs = [w / 2 - 3, w / 2 + 2.5, w / 2][:count]
    hs = [tall * 0.7, tall * 0.6, tall][:count]
    for cx, ht in sorted(zip(xs, hs), key=lambda t: t[1]):
        for y in range(int(base - ht), base + 1):
            t = (y - (base - ht)) / ht
            hw = 0.6 + 1.6 * min(1.0, t * 1.8)
            for x in range(int(cx - hw), int(math.ceil(cx + hw))):
                nx = (x + 0.5 - cx) / hw
                s.set(x, y, ramp[4] if nx < -0.4 else (ramp[3] if nx < 0.2 else ramp[2]))
        s.set(int(cx) - 1, int(base - ht) + 2, ramp[4])
    if glow:
        s.set(int(w / 2), base - 2, glow)
    outline(s, "#101828" if ramp is ICE else OUTLINE)
    ground_shadow(s, w / 2, h - 1, 5, 1)
    return s


def bones(seed):
    s = Sprite(12, 7)
    b = BONE
    # skull
    blob(s, 3.5, 3.2, 2.6, 2.3, b)
    s.set(2, 3, OUTLINE); s.set(4, 3, OUTLINE); s.set(3, 5, b[1])
    # ribs / long bone
    line(s, 6, 5, 11, 3, b[3]); s.set(6, 4, b[4]); s.set(11, 2, b[4]); s.set(11, 4, b[3])
    line(s, 7, 6, 9, 6, b[2])
    outline(s)
    return s


def drybush(seed):
    rng = random.Random(seed)
    s = Sprite(12, 9)
    cols = ["#5e3a1c", "#80522a", "#a2703c", "#c08b4c"]
    for ang in range(-80, 81, 20):
        a = math.radians(ang - 90)
        ln = rng.randrange(4, 7)
        for r in range(ln):
            s.set(6 + math.cos(a) * r, 8 + math.sin(a) * r * 0.95, cols[min(3, r // 2)])
    outline(s)
    return s


# --------------------------------------------------------------------------------------
# Common sprites
# --------------------------------------------------------------------------------------
def build_pad():
    s = Sprite(24, 15)
    cx, cy = 12, 7.5
    for y in range(15):
        for x in range(24):
            nx = (x + 0.5 - cx) / 11.5
            ny = (y + 0.5 - cy) / 7.0
            d = nx * nx + ny * ny
            if d <= 1.0:
                if d > 0.62:  # stone rim, lit from top-left
                    idx = 4 if (nx + ny) < -0.6 else (3 if (nx + ny) < 0.3 else 2)
                    if (x * 7 + y * 3) % 11 == 0:
                        idx = 1  # mortar joints
                    s.set(x, y, STONE[idx])
                else:
                    s.set(x, y, STONE[1] if d > 0.45 else "#3a3f4a")
    for (x, y) in [(12, 2), (12, 12), (4, 7), (19, 7)]:  # runes
        s.set(x, y, GOLD[2])
    outline(s)
    return s


def pad_glow():
    s = Sprite(24, 15)
    cx, cy = 12, 7.5
    for y in range(15):
        for x in range(24):
            nx = (x + 0.5 - cx) / 11.5
            ny = (y + 0.5 - cy) / 7.0
            d = nx * nx + ny * ny
            if 0.40 < d <= 0.62:
                s.set(x, y, (255, 226, 120, 230))
            elif 0.25 < d <= 0.40:
                s.set(x, y, (255, 210, 90, 110))
            elif d <= 0.25:
                s.set(x, y, (255, 200, 80, 45))
    for (x, y) in [(12, 2), (12, 12), (4, 7), (19, 7)]:
        s.set(x, y, (255, 250, 210, 255))
    return s


def kingdom_gate():
    w, h = 30, 36
    s = Sprite(w, h)
    st = STONE
    # wall between towers
    s.rect(7, 12, 22, h - 2, st[2])
    for y in range(12, h - 1, 3):  # brick rows
        for x in range(7 + (y // 3) % 2 * 2, 23, 4):
            s.set(x, y, st[1])
    # towers
    for tx in (1, 21):
        s.rect(tx, 6, tx + 7, h - 2, st[3])
        s.rect(tx + 5, 6, tx + 7, h - 2, st[2])
        s.rect(tx, 6, tx, h - 2, st[4])
        for bx in range(tx, tx + 8, 3):  # battlements
            s.rect(bx, 3, bx + 1, 5, st[3])
            s.set(bx, 3, st[4])
        s.rect(tx + 3, 12, tx + 4, 15, "#1b1d24")  # arrow slit
        s.set(tx + 3, 12, st[0])
    # gate arch
    for y in range(18, h - 1):
        for x in range(10, 20):
            nx = (x + 0.5 - 15) / 5.0
            ny = (y + 0.5 - 22) / 5.0
            if y >= 22 or nx * nx + ny * ny <= 1:
                s.set(x, y, WOOD[2] if (x % 3) else WOOD[1])
    for x in range(10, 20):
        s.set(x, 27, "#3b3f47"); s.set(x, 31, "#3b3f47")  # iron bands
    s.set(17, 29, GOLD[3])
    # banners
    for bx in (3, 23):
        s.rect(bx, 16, bx + 3, 25, BANNER[2])
        s.rect(bx, 16, bx, 25, BANNER[3])
        s.set(bx + 1, 26, BANNER[2]); s.set(bx + 2, 26, BANNER[2]); s.set(bx + 1, 27, BANNER[1])
        s.set(bx + 1, 19, GOLD[3]); s.set(bx + 2, 19, GOLD[3]); s.set(bx + 1, 20, GOLD[2]); s.set(bx + 2, 21, GOLD[2])
    # flag on top
    s.rect(14, 2, 14, 11, WOOD[1])
    s.rect(15, 2, 18, 4, BANNER[3]); s.set(19, 3, BANNER[2])
    outline(s)
    ground_shadow(s, 15, h - 1, 14, 1.2)
    return s


def spawn_rift():
    w, h = 20, 18
    s = Sprite(w, h)
    # stone arch
    for y in range(h):
        for x in range(w):
            nx = (x + 0.5 - 10) / 9.5
            ny = (y + 0.5 - 10) / 9.5
            d = nx * nx + ny * ny
            if y >= 10 and abs(nx) <= 1:
                d = nx * nx
            if d <= 1:
                if d > 0.55:
                    s.set(x, y, STONE[3] if nx < 0 else STONE[2])
                else:
                    inner = (nx * nx + ((y + 0.5 - 12) / 7) ** 2)
                    s.set(x, y, PURPLE[3] if inner < 0.15 else (PURPLE[2] if inner < 0.5 else PURPLE[1]))
    for (x, y) in [(9, 9), (11, 12), (8, 14)]:
        s.set(x, y, PURPLE[4])
    outline(s)
    return s


def white_pixel():
    s = Sprite(4, 4)
    s.fill("#ffffff")
    return s


def app_icon():
    """24x24 base: blue shield, gold rim, white tower."""
    s = Sprite(24, 24)
    for y in range(24):
        for x in range(24):
            nx = (x + 0.5 - 12) / 10.5
            top = y < 12
            inside = abs(nx) <= 1 and (y >= 2) and (top or abs(nx) <= 1 - ((y - 12) / 11) ** 1.6)
            if inside:
                edge = abs(nx) > 0.82 or y < 4 or (not top and abs(nx) > 0.7 * (1 - ((y - 12) / 11) ** 1.6))
                s.set(x, y, GOLD[3] if edge else (BANNER[3] if x < 12 else BANNER[2]))
    # tower
    s.rect(9, 9, 14, 18, "#f2f2ee"); s.rect(13, 9, 14, 18, "#c9cbd3")
    for bx in (9, 11, 13):
        s.rect(bx, 7, bx, 8, "#f2f2ee")
    s.rect(11, 15, 12, 18, WOOD[1])
    s.set(11, 11, "#2a2a33"); s.set(12, 11, "#2a2a33")
    outline(s, "#0e1428")
    return s


# --------------------------------------------------------------------------------------
# Atlas packing
# --------------------------------------------------------------------------------------
class Packer:
    """Shelf packer. Tiles get 2px edge extrusion to avoid seams when the camera zooms."""

    def __init__(self):
        self.items = []  # (name, index, rgba ndarray, extrude)

    def add(self, name, sprite_or_img, index=None, extrude=False):
        img = sprite_or_img.rgba() if isinstance(sprite_or_img, Sprite) else sprite_or_img
        self.items.append((name, index, img, extrude))

    def pack(self, out_png, out_atlas):
        pad = 2
        order = sorted(range(len(self.items)), key=lambda i: (-self.items[i][2].shape[0], self.items[i][0]))
        for size in (512, 1024, 2048):
            placements = {}
            x = y = shelf_h = 0
            ok = True
            for i in order:
                h, w = self.items[i][2].shape[:2]
                cw, ch = w + pad * 2, h + pad * 2
                if x + cw > size:
                    x = 0; y += shelf_h; shelf_h = 0
                if y + ch > size:
                    ok = False
                    break
                placements[i] = (x + pad, y + pad)
                x += cw
                shelf_h = max(shelf_h, ch)
            if ok:
                break
        else:
            sys.exit("Atlas overflow: split into pages")
        sheet = np.zeros((size, size, 4), dtype=np.uint8)
        lines = [os.path.basename(out_png), f"size: {size}, {size}", "format: RGBA8888",
                 "filter: Nearest, Nearest", "repeat: none"]
        for i in sorted(placements, key=lambda i: (self.items[i][0], self.items[i][1] or 0)):
            name, index, img, extrude = self.items[i]
            px, py = placements[i]
            h, w = img.shape[:2]
            sheet[py:py + h, px:px + w] = img
            if extrude:
                sheet[py - pad:py, px:px + w] = img[0:1, :]
                sheet[py + h:py + h + pad, px:px + w] = img[h - 1:h, :]
                sheet[py - pad:py + h + pad, px - pad:px] = sheet[py - pad:py + h + pad, px:px + 1]
                sheet[py - pad:py + h + pad, px + w:px + w + pad] = sheet[py - pad:py + h + pad, px + w - 1:px + w]
            lines += [name, "  rotate: false", f"  xy: {px}, {py}", f"  size: {w}, {h}",
                      f"  orig: {w}, {h}", "  offset: 0, 0", f"  index: {-1 if index is None else index}"]
        Image.fromarray(sheet, "RGBA").save(out_png, optimize=True)
        with open(out_atlas, "w", newline="\n") as f:
            f.write("\n".join(lines) + "\n")
        used = sum((it[2].shape[0] + 4) * (it[2].shape[1] + 4) for it in self.items)
        print(f"atlas {size}x{size}: {len(self.items)} regions, {100 * used / size / size:.0f}% used")


DECOR_BUILDERS = {
    "meadows": {
        "oak": lambda: tree_round(LEAF_MEADOW, 11),
        "bush": lambda: bush(LEAF_MEADOW, 12, berries="#d8384a"),
        "rock": lambda: rock(STONE, 13),
        "flowers": lambda: flowers(14, ["#e84a5f", "#f6d743", "#b56cf0", "#ffffff"]),
        "stump": lambda: stump(15),
    },
    "forest": {
        "pine": lambda: pine(21),
        "darkoak": lambda: tree_round(LEAF_DARK, 22, w=20, h=25, wide=1.15),
        "mushroom": lambda: mushroom(23),
        "fern": lambda: fern(24),
        "mossrock": lambda: rock(STONE, 25, cap=True, cap_ramp=LEAF_DARK),
    },
    "wastes": {
        "deadtree": lambda: dead_tree(31),
        "spire": lambda: spire(REDROCK, 32, glow="#ff9a2a"),
        "obsidian": lambda: shards(OBSID, 33, glow="#ff6a1a"),
        "bones": lambda: bones(34),
        "drybush": lambda: drybush(35),
    },
    "citadel": {
        "snowpine": lambda: pine(41, snowy=True),
        "icespire": lambda: shards(ICE, 42, w=14, h=22, tall=19),
        "crystal": lambda: shards(ICE, 43),
        "snowrock": lambda: rock(STONE, 44, cap=True, cap_ramp=SNOW),
        "frostbush": lambda: bush(["#16323a", "#24505a", "#36707a", "#52949c", "#7fbcc2"], 45, snow=True),
    },
}


def main():
    import json
    import re
    regions_json = os.path.join(ROOT, "assets", "data", "regions.json")
    with open(regions_json, encoding="utf-8") as f:
        data = json.loads(re.sub(r"^\s*//.*$", "", f.read(), flags=re.M))

    packer = Packer()
    for rdef in data["regions"]:
        rid = rdef["id"]
        base_seed = sum(ord(c) for c in rid) * 1000
        for v in range(4):
            packer.add(f"{rid}/ground", ground_tile(rid, v, base_seed + v), v, extrude=True)
        for mask in range(16):
            packer.add(f"{rid}/road", edge_tile(rid, mask, "road", base_seed + 100 + mask), mask, extrude=True)
            packer.add(f"{rid}/liquid", edge_tile(rid, mask, "liquid", base_seed + 200 + mask), mask, extrude=True)
        for d in rdef["decor"]:
            builder = DECOR_BUILDERS.get(rid, {}).get(d["name"])
            if builder is None:
                sys.exit(f"No sprite builder for decor '{rid}/{d['name']}'")
            packer.add(f"{rid}/decor_{d['name']}", builder())

    packer.add("common/pad", build_pad())
    packer.add("common/pad_glow", pad_glow())
    packer.add("common/gate", kingdom_gate())
    packer.add("common/spawn", spawn_rift())
    packer.add("common/pixel", white_pixel(), extrude=True)

    gfx = os.path.join(ROOT, "assets", "gfx")
    os.makedirs(gfx, exist_ok=True)
    packer.pack(os.path.join(gfx, "game.png"), os.path.join(gfx, "game.atlas"))

    icon = app_icon()
    for folder, scale in [("mdpi", 2), ("hdpi", 3), ("xhdpi", 4), ("xxhdpi", 6), ("xxxhdpi", 8)]:
        d = os.path.join(ROOT, "android", "res", f"mipmap-{folder}")
        os.makedirs(d, exist_ok=True)
        Image.fromarray(icon.rgba(scale), "RGBA").save(os.path.join(d, "ic_launcher.png"), optimize=True)
    print("icons written")


if __name__ == "__main__":
    main()
