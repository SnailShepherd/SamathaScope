"""More versions of the two directions picked from the first round: Kasina and Quiet ridge.

Same grid and layers as build_icons.py (108-unit adaptive canvas, bg / fg / mono).
Run:  python design/icon-concepts/build_variants.py
Writes kasina-<x>.svg / ridge-<x>.svg (+ -mono) and variants.html.
"""

import math
import os

import build_icons as b
from build_icons import f, smooth_path, bezier, resample, tapered, spiral, BG_EDGE, SEAFOAM, GOLD, GOLD_HOT

OUT = b.OUT

# --------------------------------------------------------------------------------------------
# Shared pieces
# --------------------------------------------------------------------------------------------
FLAME_OUTER = [(54, 79), (61.5, 74), (64.5, 64), (62, 53), (57.5, 43), (57, 33), (60, 24),
               (54.5, 31), (49.5, 42), (45, 54), (43.5, 65), (46.5, 74)]
FLAME_CORE = [(54, 77), (58.8, 72.5), (60, 64), (57.5, 55), (54.5, 48), (51.5, 56), (48.5, 64), (49.5, 72.5)]


def flame(scale, bx, by, flip_y=None):
    """Flame outline and core, scaled about its base (54, 79) and moved to (bx, by).
    flip_y mirrors it about that horizontal line (for a reflection)."""
    def m(pts):
        out = []
        for x, y in pts:
            X, Y = bx + (x - 54) * scale, by + (y - 79) * scale
            if flip_y is not None:
                Y = 2 * flip_y - Y
            out.append((X, Y))
        return out
    return smooth_path(m(FLAME_OUTER), close=True), smooth_path(m(FLAME_CORE), close=True)


FLAME_DEFS = """<linearGradient id="flame" x1="0" y1="1" x2="0" y2="0">
    <stop offset="0" stop-color="#FFF2C4"/><stop offset=".45" stop-color="#F7C873"/>
    <stop offset="1" stop-color="#E69A52" stop-opacity=".85"/></linearGradient>
  <radialGradient id="blue" cx="50%" cy="50%" r="50%">
    <stop offset="0" stop-color="#8FB4E6" stop-opacity=".9"/>
    <stop offset="1" stop-color="#8FB4E6" stop-opacity="0"/></radialGradient>"""


def warm_wall(cy="56%", inner="#5E6E57", mid="#2C4A47"):
    return f"""<radialGradient id="warm" cx="50%" cy="{cy}" r="55%">
    <stop offset="0" stop-color="{inner}"/><stop offset=".45" stop-color="{mid}"/>
    <stop offset="1" stop-color="{BG_EDGE}"/></radialGradient>"""


def lit_flame(scale, bx, by):
    o, c = flame(scale, bx, by)
    return (f'<ellipse cx="{f(bx)}" cy="{f(by - 3 * scale)}" rx="{f(9 * scale)}" ry="{f(5 * scale)}" fill="url(#blue)"/>'
            f'<path d="{o}" fill="url(#flame)"/>'
            f'<path d="{c}" fill="#FFFBE6" fill-opacity=".9"/>'), o, c


def hill(fn, x0=-4, x1=112, bottom=112, step=1.0):
    pts = []
    x = x0
    while x <= x1:
        pts.append((x, fn(x)))
        x += step
    return "M" + " L".join(f"{f(x)},{f(y)}" for x, y in pts) + f" L{x1},{bottom} L{x0},{bottom} Z"


def bump(x, c, w, h):
    return h * math.exp(-((x - c) / w) ** 2)


SKY = """<linearGradient id="sky" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#14363A"/><stop offset="1" stop-color="#2A5A5C"/></linearGradient>"""
MOON = "#E4EEE8"


# --------------------------------------------------------------------------------------------
# Kasina
# --------------------------------------------------------------------------------------------
def kasina_halo():
    flame_svg, o, _ = lit_flame(0.62, 54, 66)
    defs = warm_wall("50%", "#3E5A50", "#24443F") + FLAME_DEFS + """
  <radialGradient id="halo" cx="50%" cy="50%" r="50%">
    <stop offset="0" stop-color="#F6E3B0" stop-opacity=".42"/>
    <stop offset=".8" stop-color="#F6E3B0" stop-opacity=".2"/>
    <stop offset="1" stop-color="#F6E3B0" stop-opacity=".1"/></radialGradient>"""
    disc = '<circle cx="54" cy="51" r="21.5"/>'
    fg = (disc.replace("/>", ' fill="url(#halo)"/>') + flame_svg
          + '<rect x="53.3" y="62" width="1.4" height="5" rx=".7" fill="#3B2F27"/>')
    mono = f'<path fill-rule="evenodd" d="M32.5,51 A21.5,21.5 0 1 0 75.5,51 A21.5,21.5 0 1 0 32.5,51 Z {o}"/>'
    return dict(defs=defs, bg='<rect width="108" height="108" fill="url(#warm)"/>', fg=fg, mono=mono)


def kasina_candle():
    flame_svg, o, _ = lit_flame(0.6, 54, 64)
    defs = warm_wall("44%") + FLAME_DEFS + """
  <linearGradient id="wax" x1="0" y1="0" x2="1" y2="0">
    <stop offset="0" stop-color="#1A2422"/><stop offset=".45" stop-color="#3A3A31"/>
    <stop offset="1" stop-color="#151D1C"/></linearGradient>
  <radialGradient id="pool" cx="50%" cy="0%" r="100%">
    <stop offset="0" stop-color="#8A6A42" stop-opacity=".9"/>
    <stop offset="1" stop-color="#8A6A42" stop-opacity="0"/></radialGradient>"""
    body = '<path d="M44,67 Q54,64.5 64,67 V112 H44 Z"/>'
    fg = (body.replace("/>", ' fill="url(#wax)"/>')
          + '<path d="M44,67 Q54,64.5 64,67 V78 H44 Z" fill="url(#pool)"/>'
          + flame_svg + '<rect x="53.3" y="60" width="1.4" height="6" rx=".7" fill="#3B2F27"/>')
    mono = body + f'<path d="{o}"/>'
    return dict(defs=defs, bg='<rect width="108" height="108" fill="url(#warm)"/>', fg=fg, mono=mono)


def kasina_flat():
    o, c = flame(0.86, 54, 80)
    fg = (f'<circle cx="54" cy="76.5" r="3.4" fill="#86A9DA"/>'
          f'<path d="{o}" fill="{GOLD}"/>'
          f'<path d="{c}" fill="#FFF6DA"/>')
    mono = f'<path fill-rule="evenodd" d="{o} {c}"/>'
    return dict(defs="", bg='<rect width="108" height="108" fill="#123A3D"/>', fg=fg, mono=mono)


def kasina_smoke():
    # the snuffed wick, a thin curl of smoke rising and winding in on itself, as the session ends
    rise = bezier((54, 70), (46, 60), (64, 52), (55, 42), 60)
    upper = bezier((55, 42), (48, 34), (54, 24), (62, 27), 60)
    curl = bezier((62, 27), (66, 28.5), (65, 34), (60.5, 33), 30)
    line = resample(rise + upper[1:] + curl[1:], 0.5)  # wick first
    smoke = tapered(line, 0, 0, profile=lambda t: 2.8 * (1 - t) ** 1.2 + 0.7)
    defs = warm_wall("70%", "#3A4A44", "#233C3A") + """
  <linearGradient id="wax" x1="0" y1="0" x2="1" y2="0">
    <stop offset="0" stop-color="#1A2422"/><stop offset=".45" stop-color="#34413D"/>
    <stop offset="1" stop-color="#151D1C"/></linearGradient>
  <linearGradient id="smokeFade" gradientUnits="userSpaceOnUse" x1="0" y1="70" x2="0" y2="24">
    <stop offset="0" stop-color="#CFE6DC" stop-opacity=".95"/>
    <stop offset="1" stop-color="#CFE6DC" stop-opacity=".55"/></linearGradient>
  <radialGradient id="ember"><stop offset="0" stop-color="#FFB25A"/>
    <stop offset=".5" stop-color="#E0702E" stop-opacity=".6"/>
    <stop offset="1" stop-color="#E0702E" stop-opacity="0"/></radialGradient>"""
    body = '<path d="M44,77 Q54,74.5 64,77 V112 H44 Z"/>'
    fg = (body.replace("/>", ' fill="url(#wax)"/>')
          + f'<path d="{smoke}" fill="url(#smokeFade)"/>'
          + '<rect x="53.2" y="69" width="1.6" height="7" rx=".8" fill="#2B2420"/>'
          + '<circle cx="54" cy="70" r="4" fill="url(#ember)"/><circle cx="54" cy="70" r="1.1" fill="#FFD08A"/>')
    mono = body + f'<path d="{smoke}"/><rect x="53.2" y="69" width="1.6" height="7" rx=".8"/>'
    return dict(defs=defs, bg='<rect width="108" height="108" fill="url(#warm)"/>', fg=fg, mono=mono)


def kasina_still_water():
    horizon = 64
    flame_svg, o, _ = lit_flame(0.56, 54, horizon - 1.5)
    ro, rc = flame(0.5, 54, horizon - 1.5, flip_y=horizon)
    defs = warm_wall("46%") + FLAME_DEFS + f"""
  <linearGradient id="refl" gradientUnits="userSpaceOnUse" x1="0" y1="{horizon}" x2="0" y2="{horizon + 32}">
    <stop offset="0" stop-color="#F7D58F" stop-opacity=".3"/>
    <stop offset="1" stop-color="#F7D58F" stop-opacity="0"/></linearGradient>
  <linearGradient id="water" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#173B3E"/><stop offset="1" stop-color="#0A1F21"/></linearGradient>"""
    fg = (f'<rect x="0" y="{horizon}" width="108" height="{108 - horizon}" fill="url(#water)"/>'
          f'<path d="M18,{horizon} H90" stroke="#9FC3BB" stroke-opacity=".35" stroke-width=".8"/>'
          f'<path d="{ro}" fill="url(#refl)"/>'
          f'<path d="M54,{horizon + 2} V{horizon + 22}" stroke="url(#refl)" stroke-width="1.6" stroke-linecap="round"/>'
          + flame_svg)
    mono = (f'<path d="{o}"/>'
            f'<path d="M45,{horizon + 4} H63 M47.5,{horizon + 9} H60.5 M50,{horizon + 14} H58 M52,{horizon + 19} H56" '
            f'stroke="#000" stroke-width="2.4" stroke-linecap="round" fill="none"/>')
    return dict(defs=defs, bg='<rect width="108" height="108" fill="url(#warm)"/>', fg=fg, mono=mono)


# --------------------------------------------------------------------------------------------
# Quiet ridge
# --------------------------------------------------------------------------------------------
def ridge_moon_water():
    water = 65
    far = lambda x: 60 - bump(x, 30, 13, 11) - bump(x, 52, 9, 5) - bump(x, 90, 16, 6)
    near = lambda x: water - bump(x, 22, 12, 13) - bump(x, 40, 9, 6) + max(0, (x - 46)) * 0.6
    near_c = lambda x: min(water, near(x))
    defs = SKY + """
  <linearGradient id="farFill" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#3F7476"/><stop offset="1" stop-color="#2A5759"/></linearGradient>
  <linearGradient id="water" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#1B4346"/><stop offset="1" stop-color="#0B2124"/></linearGradient>"""
    refl = (f'M60,{water + 5} H76 M62.5,{water + 9.5} H73.5 M65,{water + 14} H71 M67,{water + 18.5} H69')
    fg = (f'<circle cx="68" cy="37" r="7.5" fill="{MOON}"/>'
          f'<path d="{hill(far)}" fill="url(#farFill)"/>'
          f'<rect x="0" y="{water}" width="108" height="{108 - water}" fill="url(#water)"/>'
          f'<path d="{hill(near_c)}" fill="#0F2C2F"/>'
          f'<path d="{refl}" stroke="{MOON}" stroke-opacity=".7" stroke-width="2" stroke-linecap="round"/>')
    mono = (f'<circle cx="68" cy="37" r="7.5"/><path d="{hill(near_c, bottom=water + 1)}"/>'
            f'<path d="{refl}" stroke="#000" stroke-width="2.4" stroke-linecap="round" fill="none"/>')
    return dict(defs=defs, bg='<rect width="108" height="108" fill="url(#sky)"/>', fg=fg, mono=mono)


def ridge_line():
    pts = [(-4, 70), (14, 56), (21, 69), (28, 52), (36, 68), (43, 60), (50, 69), (57, 66),
           (64, 70), (72, 69.5), (84, 70), (112, 70)]
    line = smooth_path(pts)
    fg = (f'<circle cx="66" cy="38" r="9" fill="{MOON}"/>'
          f'<path d="{line} L112,112 L-4,112 Z" fill="#0C2528"/>'
          f'<path d="{line}" fill="none" stroke="{SEAFOAM}" stroke-width="3" stroke-linejoin="round" stroke-linecap="round"/>')
    mono = f'<circle cx="66" cy="38" r="9"/><path d="{line} L112,112 L-4,112 Z"/>'
    return dict(defs="", bg='<rect width="108" height="108" fill="#16403F"/>', fg=fg, mono=mono)


def ridge_ink():
    # light theme: deep teal ink washes on pale paper, as in the Fern scene's light palette
    layers = [
        (lambda x: 54 - bump(x, 26, 12, 10) - bump(x, 70, 14, 7), 0.16),
        (lambda x: 60 - bump(x, 44, 11, 9) - bump(x, 88, 12, 6), 0.3),
        (lambda x: 66 - bump(x, 18, 10, 9) - bump(x, 60, 14, 5), 0.55),
        (lambda x: 73 - bump(x, 36, 13, 7) - bump(x, 86, 10, 4), 0.92),
    ]
    defs = """<radialGradient id="paper" cx="45%" cy="35%" r="70%">
    <stop offset="0" stop-color="#F3F7F4"/><stop offset="1" stop-color="#CFE1DD"/></radialGradient>"""
    fg = f'<circle cx="69" cy="36" r="7.5" fill="#E2A93A"/>'
    for fn, a in layers:
        fg += f'<path d="{hill(fn)}" fill="#0B4E53" fill-opacity="{a}"/>'
    mono = f'<circle cx="69" cy="36" r="7.5"/><path d="{hill(layers[2][0])}" fill-opacity=".5"/><path d="{hill(layers[3][0])}"/>'
    return dict(defs=defs, bg='<rect width="108" height="108" fill="url(#paper)"/>', fg=fg, mono=mono)


def ridge_tower():
    near = lambda x: 72 - bump(x, 66, 11, 9) - bump(x, 28, 14, 5)
    far = lambda x: 62 - bump(x, 34, 12, 10) - bump(x, 82, 13, 6)
    top = near(66)
    stones = [(58.5, 9.5, 4.2), (60, 7, 3.8), (59, 8.5, 3.6), (61, 6.2, 3.2)]  # (x, width, height)
    y = top + 0.6
    st = ""
    for i, (x, w, h) in enumerate(stones):
        y -= h
        xx = 66 - w / 2 + (x - 60) * 0.25
        st += f'<rect x="{f(xx)}" y="{f(y)}" width="{f(w)}" height="{f(h - 0.5)}" rx="{f(h * 0.45)}"/>'
    defs = SKY + """
  <linearGradient id="farFill" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#3F7476"/><stop offset="1" stop-color="#244B4E"/></linearGradient>
  <linearGradient id="stoneFill" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#C9DCD7"/><stop offset="1" stop-color="#8FA9A4"/></linearGradient>"""
    fg = (f'<circle cx="40" cy="36" r="7" fill="{MOON}"/>'
          f'<path d="{hill(far)}" fill="url(#farFill)"/>'
          f'<g fill="url(#stoneFill)">{st}</g>'
          f'<path d="{hill(near)}" fill="#0F2C2F"/>')
    mono = f'<circle cx="40" cy="36" r="7"/>{st}<path d="{hill(near)}"/>'
    return dict(defs=defs, bg='<rect width="108" height="108" fill="url(#sky)"/>', fg=fg, mono=mono)


def ridge_big_moon():
    cx, cy, r = 54, 50, 21
    far = lambda x: 64 - bump(x, 62, 12, 10) - bump(x, 30, 10, 4)
    near = lambda x: 74 - bump(x, 34, 13, 9) - bump(x, 84, 11, 5)
    # mono: the moon trimmed above the far hill with a hair of gap, then the near hill
    moon_pts = []
    for i in range(181):
        a = 2 * math.pi * i / 180
        x, y = cx + r * math.cos(a), cy + r * math.sin(a)
        moon_pts.append((x, min(y, far(x) - 2.2)))
    moon_cut = "M" + " L".join(f"{f(x)},{f(y)}" for x, y in moon_pts) + " Z"
    defs = SKY + f"""
  <radialGradient id="moonFill" cx="42%" cy="38%" r="70%">
    <stop offset="0" stop-color="#F1F5F0"/><stop offset="1" stop-color="#C9DAD3"/></radialGradient>
  <linearGradient id="farFill" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#3F7476"/><stop offset="1" stop-color="#244B4E"/></linearGradient>"""
    birds = ('M55,37 q2.2,-1.8 4.4,0 q2.2,-1.8 4.4,0 M62.5,42.5 q1.7,-1.4 3.4,0 q1.7,-1.4 3.4,0')
    fg = (f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="url(#moonFill)"/>'
          f'<path d="{hill(far)}" fill="url(#farFill)"/>'
          f'<path d="{hill(near)}" fill="#0F2C2F"/>'
          f'<path d="{birds}" fill="none" stroke="#173B3E" stroke-width="1.3" stroke-linecap="round" stroke-linejoin="round"/>')
    mono = f'<path d="{moon_cut}"/><path d="{hill(near)}"/>'
    return dict(defs=defs, bg='<rect width="108" height="108" fill="url(#sky)"/>', fg=fg, mono=mono)


VARIANTS = [
    ("kasina", "Kasina A (round 1)", b.kasina,
     "The first-round flame: gradient flame with a blue base, warm light on the teal wall."),
    ("kasina-halo", "Kasina B: still halo", kasina_halo,
     "A smaller flame inside the perfectly still halo that sustained calm gathers in the Flame scene. "
     "The disc is itself a kasina, and the themed icon is a light disc with the flame cut out of it."),
    ("kasina-candle", "Kasina C: candle", kasina_candle,
     "The scene as you see it: the dark candle rising from the bottom edge, its rim lit by the flame."),
    ("kasina-flat", "Kasina D: flat gold", kasina_flat,
     "No gradients: a gold flame, a pale core and the blue base as one dot. The crispest at 24 px."),
    ("kasina-smoke", "Kasina E: the curl of smoke", kasina_smoke,
     "The end of a sit: the snuffed wick's ember and a thin ribbon of smoke rising in a slow S, "
     "the calm S of the fern stem. Quiet, and unlike any other app icon."),
    ("kasina-water", "Kasina F: still water", kasina_still_water,
     "The flame over a still surface, mirrored without a ripple. Bridges the flame and the ridge."),
    ("ridge", "Ridge A (round 1)", b.ridge,
     "The first-round ridge: misty hills under the moon, the near ridge settling from jagged to still water."),
    ("ridge-water", "Ridge B: moon in still water", ridge_moon_water,
     "Hills on the left, open still water on the right with the moon's reflection laid on it in four strokes."),
    ("ridge-line", "Ridge C: one line", ridge_line,
     "The ridge drawn as a single signal line, jagged to flat, under the moon. Flat colour, no mist; "
     "the most graphic of the ridges."),
    ("ridge-ink", "Ridge D: ink on paper", ridge_ink,
     "The light theme: four deep-teal ink washes on pale paper, fading with distance, and a gold sun. "
     "Stands out on a dark home screen."),
    ("ridge-tower", "Ridge E: tower on the hill", ridge_tower,
     "The Tower scene in one glance: a small stone stack on the near hill, the moon over the far one."),
    ("ridge-moon", "Ridge F: rising moon", ridge_big_moon,
     "A large moon held behind the hills, a V of birds crossing it. The moon is also the white-disc kasina."),
]


def build():
    data = []
    for key, title, fn, blurb in VARIANTS:
        c = fn()
        bg = c.get("bg", b.BG)
        defs = b.DEFS_BG + c["defs"]
        if key not in ("kasina", "ridge"):
            with open(os.path.join(OUT, f"{key}.svg"), "w", encoding="utf-8") as fh:
                fh.write(b.svg(defs, bg + c["fg"]))
            with open(os.path.join(OUT, f"{key}-mono.svg"), "w", encoding="utf-8") as fh:
                fh.write(b.svg("", f'<g fill="#000">{c["mono"]}</g>'))
        data.append(dict(key=key, title=title, blurb=blurb, defs=defs, bg=bg, fg=c["fg"], mono=c["mono"]))
    lede = ("Round two: five new versions each of the two directions you picked, Kasina and Quiet ridge, "
            "next to the first-round versions. Same 108-unit adaptive grid, launcher masks, size ladder, "
            "themed icons and status-bar mark as before.")
    with open(os.path.join(OUT, "variants.html"), "w", encoding="utf-8") as fh:
        fh.write(b.preview(data, heading="Kasina and Quiet ridge, round two", lede=lede))


if __name__ == "__main__":
    build()
    print("ok")
