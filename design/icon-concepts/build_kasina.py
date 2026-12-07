"""Round three: variations on Kasina A (round 1), each moving one thing and keeping the rest.

The original stays the reference: a gradient flame with a pale core and a blue base, a dark wick,
and the flame's warm light on the teal wall. Each variation changes one axis: the flame's shape,
its size, the wall light, the contrast, the wick, or the ground.

Run:  python design/icon-concepts/build_kasina.py
Writes kasina-a<n>.svg (+ -mono) and kasina-a.html.
"""

import os

import build_icons as b
from build_icons import f, smooth_path, BG_EDGE

OUT = b.OUT

SHAPES = {
    # the round-one flame: rounded belly, waist, tip leaning in a slow S
    "original": (
        [(54, 79), (61.5, 74), (64.5, 64), (62, 53), (57.5, 43), (57, 33), (60, 24),
         (54.5, 31), (49.5, 42), (45, 54), (43.5, 65), (46.5, 74)],
        [(54, 77), (58.8, 72.5), (60, 64), (57.5, 55), (54.5, 48), (51.5, 56), (48.5, 64), (49.5, 72.5)],
    ),
    # taller, with the tip drawn out into the long whip the Flame scene's flame has
    "whip": (
        [(54, 79), (61, 74), (63.5, 64), (60.5, 54), (55.8, 45), (54.6, 36), (56.8, 28), (62.5, 19),
         (55.6, 25.5), (50.4, 34), (47, 44), (44.6, 55), (43.8, 66), (46.8, 74)],
        [(54, 77), (58.4, 72.5), (59.4, 64), (57, 55.5), (54, 49), (51.2, 56), (48.6, 64), (49.6, 72.5)],
    ),
    # perfectly upright and symmetric: the flame that does not move
    "upright": (
        [(54, 79), (61.5, 74), (64.5, 64), (62.6, 52.5), (58.6, 41), (54, 24), (49.4, 41),
         (45.4, 52.5), (43.5, 64), (46.5, 74)],
        [(54, 77), (58.8, 72.5), (60, 64), (57.6, 54), (54, 46.5), (50.4, 54), (48, 64), (49.2, 72.5)],
    ),
}

FLAME_STOPS = {
    "original": ("#FFF2C4", "#F7C873", "#E69A52", ".85", "#FFFBE6"),
    # the dark theme's softened flame: lower contrast for long sits
    "soft": ("#F6E6BE", "#E6C07E", "#C98C5E", ".8", "#FBF2DA"),
    # deeper, so it holds on a pale ground
    "deep": ("#FFE6A0", "#F0A846", "#C8612A", "1", "#FFF6D6"),
}

WALLS = {
    "original": ("56%", "55%", "#5E6E57", "#2C4A47", BG_EDGE),
    "lit": ("54%", "62%", "#827E5C", "#3A5650", "#12302F"),
    "night": ("50%", "60%", "#163638", "#0E282A", "#071718"),
    "pale": ("46%", "65%", "#EAF4F1", "#C9E6E4", "#9FCBC8"),
}


def flame_paths(shape, scale, bx, by):
    outer, core = SHAPES[shape]
    m = lambda pts: [(bx + (x - 54) * scale, by + (y - 79) * scale) for x, y in pts]
    return smooth_path(m(outer), close=True), smooth_path(m(core), close=True)


def make(shape="original", scale=1.0, by=79.0, colour="original", wall="original", glow=0.0,
         blue=0.9, wick="plain", wick_colour="#3B2F27"):
    o, c = flame_paths(shape, scale, 54, by)
    c0, c1, c2, c2o, core = FLAME_STOPS[colour]
    cy, r, w0, w1, w2 = WALLS[wall]
    s = scale
    defs = f"""<radialGradient id="warm" cx="50%" cy="{cy}" r="{r}">
        <stop offset="0" stop-color="{w0}"/><stop offset=".45" stop-color="{w1}"/>
        <stop offset="1" stop-color="{w2}"/></radialGradient>
      <linearGradient id="flame" x1="0" y1="1" x2="0" y2="0">
        <stop offset="0" stop-color="{c0}"/><stop offset=".45" stop-color="{c1}"/>
        <stop offset="1" stop-color="{c2}" stop-opacity="{c2o}"/></linearGradient>
      <radialGradient id="blue" cx="50%" cy="50%" r="50%">
        <stop offset="0" stop-color="#8FB4E6" stop-opacity="{blue}"/>
        <stop offset="1" stop-color="#8FB4E6" stop-opacity="0"/></radialGradient>
      <radialGradient id="glow" cx="50%" cy="50%" r="50%">
        <stop offset="0" stop-color="#F7C873" stop-opacity="{glow}"/>
        <stop offset=".55" stop-color="#F7C873" stop-opacity="{glow * 0.35}"/>
        <stop offset="1" stop-color="#F7C873" stop-opacity="0"/></radialGradient>
      <radialGradient id="dark" cx="50%" cy="65%" r="55%">
        <stop offset="0" stop-color="#6178A8" stop-opacity=".55"/>
        <stop offset="1" stop-color="#6178A8" stop-opacity="0"/></radialGradient>"""
    fg = ""
    if glow:
        fg += f'<circle cx="54" cy="{f(by - 26 * s)}" r="{f(34 * s)}" fill="url(#glow)"/>'
    fg += (f'<ellipse cx="54" cy="{f(by - 3 * s)}" rx="{f(9 * s)}" ry="{f(5 * s)}" fill="url(#blue)"/>'
           f'<path d="{o}" fill="url(#flame)"/>'
           f'<path d="{c}" fill="{core}" fill-opacity=".9"/>')
    if wick == "plain":
        fg += f'<rect x="{f(54 - s)}" y="{f(by - 6 * s)}" width="{f(2 * s)}" height="{f(8 * s)}" rx="{f(s)}" fill="{wick_colour}"/>'
        mono_wick = f'<rect x="{f(54 - s)}" y="{f(by - 2 * s)}" width="{f(2 * s)}" height="{f(5 * s)}" rx="{f(s)}"/>'
    else:  # "real": the dark cone of unburnt gas inside the core, and a bent wick with a glowing tip
        fg += (f'<ellipse cx="54" cy="{f(by - 6.5 * s)}" rx="{f(3.4 * s)}" ry="{f(6 * s)}" fill="url(#dark)"/>'
               f'<path d="M{f(54)},{f(by + 2 * s)} Q{f(54.2)},{f(by - 4 * s)} {f(55.6)},{f(by - 8.5 * s)}" '
               f'stroke="{wick_colour}" stroke-width="{f(1.8 * s)}" stroke-linecap="round" fill="none"/>'
               f'<circle cx="{f(55.6)}" cy="{f(by - 8.6 * s)}" r="{f(1.1 * s)}" fill="#E8874A"/>')
        mono_wick = (f'<path d="M54,{f(by + 2 * s)} Q54.2,{f(by - 4 * s)} 55.6,{f(by - 8.5 * s)}" '
                     f'stroke="#000" stroke-width="{f(1.8 * s)}" stroke-linecap="round" fill="none"/>')
    mono = f'<path fill-rule="evenodd" d="{o} {c}"/>' + mono_wick
    return dict(defs=defs, bg='<rect width="108" height="108" fill="url(#warm)"/>', fg=fg, mono=mono)


VARIANTS = [
    ("kasina", "A: round one", dict(),
     "The reference, unchanged."),
    ("kasina-a1", "A1: the long whip", dict(shape="whip"),
     "Taller and slimmer, the tip drawn out into the long whip of the Flame scene's flame. "
     "More alive; a little less still."),
    ("kasina-a2", "A2: upright", dict(shape="upright"),
     "Perfectly vertical and symmetric: the flame that never moves from its point. The calmest silhouette."),
    ("kasina-a3", "A3: larger", dict(scale=1.16, by=82),
     "The same flame 16% larger, filling the mask, so it carries further at 36 and 24 px."),
    ("kasina-a4", "A4: lit wall", dict(wall="lit", glow=0.45),
     "More of the flame's warm light on the wall, a soft glow round the flame: the candlelit room."),
    ("kasina-a5", "A5: night", dict(wall="night", glow=0.22),
     "No lit wall, just the flame in a dark teal room with a faint glow. The most contrast, the most quiet."),
    ("kasina-a6", "A6: real wick", dict(wick="real", blue=1.0),
     "A real candle's anatomy: the dark cone of unburnt gas inside the core and a bent wick with an ember tip."),
    ("kasina-a7", "A7: softened", dict(colour="soft", wall="original", glow=0.18),
     "The app's dark-theme flame, softened so its contrast doesn't tire the eyes: gentler gold, rosier tip."),
    ("kasina-a8", "A8: pale ground", dict(colour="deep", wall="pale", blue=0.75, wick_colour="#4A3526"),
     "The light theme's muted teal ground with a deeper amber flame. Stands out on a dark home screen."),
]


def build():
    data = []
    for key, title, params, blurb in VARIANTS:
        c = make(**params)
        defs = b.DEFS_BG + c["defs"]
        if key != "kasina":
            with open(os.path.join(OUT, f"{key}.svg"), "w", encoding="utf-8") as fh:
                fh.write(b.svg(defs, c["bg"] + c["fg"]))
            with open(os.path.join(OUT, f"{key}-mono.svg"), "w", encoding="utf-8") as fh:
                fh.write(b.svg("", f'<g fill="#000">{c["mono"]}</g>'))
        data.append(dict(key=key, title=title, blurb=blurb, defs=defs, bg=c["bg"], fg=c["fg"], mono=c["mono"]))
    lede = ("Round three: eight variations on Kasina A, each changing one thing and keeping the rest: "
            "the flame's shape, its size, the light on the wall, the contrast, the wick and the ground. "
            "The round-one flame is first, for reference.")
    with open(os.path.join(OUT, "kasina-a.html"), "w", encoding="utf-8") as fh:
        fh.write(b.preview(data, heading="Kasina A, explored", lede=lede))


if __name__ == "__main__":
    build()
    print("ok")
