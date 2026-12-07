"""Generates the SamathaScope app-icon concepts as SVG, on the Android adaptive-icon grid.

Every icon is drawn in a 108x108 viewBox (the adaptive canvas). Launcher masks show the central
72 units; the safe zone that no mask ever cuts is the circle of radius 33 around (54, 54).

Each concept has three layers, as an adaptive icon does:
  bg   - background (shared deep-teal wash unless the concept needs its own light)
  fg   - foreground artwork
  mono - single-colour foreground for Android 13+ themed icons

Run:  python design/icon-concepts/build_icons.py
Writes one <name>.svg (bg+fg, square, full bleed), <name>-mono.svg, and preview.html.
"""

import math
import os
import random

OUT = os.path.dirname(os.path.abspath(__file__))

# Palette, taken from the app (FernScene DARK, Kasina, Tower ink-wash).
BG_CENTRE = "#1B474B"
BG_EDGE = "#0D2A2D"
SAGE = "#BFDDA4"
SEAFOAM = "#A2D6C8"
SKY = "#9CCFE3"
STEM = "#CFE6DC"
GOLD = "#F0CF7E"
GOLD_HOT = "#F8E3A8"
VIOLET = "#B7B2F4"


def f(v):
    return f"{v:.2f}".rstrip("0").rstrip(".")


def pts_path(points, close=False):
    d = "M" + " L".join(f"{f(x)},{f(y)}" for x, y in points)
    return d + (" Z" if close else "")


def smooth_path(points, close=False):
    """Catmull-Rom through points, as cubic Beziers."""
    n = len(points)
    if close:
        get = lambda i: points[i % n]
        rng = range(n)
    else:
        get = lambda i: points[max(0, min(n - 1, i))]
        rng = range(n - 1)
    x0, y0 = points[0]
    d = f"M{f(x0)},{f(y0)}"
    for i in rng:
        p0, p1, p2, p3 = get(i - 1), get(i), get(i + 1), get(i + 2)
        c1 = (p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6)
        c2 = (p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6)
        d += f" C{f(c1[0])},{f(c1[1])} {f(c2[0])},{f(c2[1])} {f(p2[0])},{f(p2[1])}"
    return d + (" Z" if close else "")


def bezier(p0, p1, p2, p3, n):
    out = []
    for i in range(n + 1):
        t = i / n
        a = (1 - t) ** 3
        b = 3 * (1 - t) ** 2 * t
        c = 3 * (1 - t) * t**2
        e = t**3
        out.append((a * p0[0] + b * p1[0] + c * p2[0] + e * p3[0],
                    a * p0[1] + b * p1[1] + c * p2[1] + e * p3[1]))
    return out


def resample(line, step):
    """Resample a polyline at even arc-length spacing."""
    out = [line[0]]
    carry = 0.0
    for (x0, y0), (x1, y1) in zip(line, line[1:]):
        seg = math.hypot(x1 - x0, y1 - y0)
        if seg == 0:
            continue
        t = step - carry
        while t <= seg:
            out.append((x0 + (x1 - x0) * t / seg, y0 + (y1 - y0) * t / seg))
            t += step
        carry = seg - (t - step)
    if out[-1] != line[-1]:
        out.append(line[-1])
    return out


def tangents(line):
    tg = []
    for i in range(len(line)):
        a = line[max(0, i - 1)]
        b = line[min(len(line) - 1, i + 1)]
        dx, dy = b[0] - a[0], b[1] - a[1]
        m = math.hypot(dx, dy) or 1
        tg.append((dx / m, dy / m))
    return tg


def tapered(line, w_start, w_end, cap_start=True, cap_end=True, profile=None):
    """Filled outline of a stroke whose width runs from w_start to w_end along the line
    (or follows profile(t) for t in 0..1), with round ends."""
    tg = tangents(line)
    n = len(line)
    left, right = [], []
    widths = []
    for i, ((x, y), (tx, ty)) in enumerate(zip(line, tg)):
        t = i / (n - 1)
        w = (profile(t) if profile else w_start + (w_end - w_start) * t) / 2
        widths.append(w)
        nx, ny = -ty, tx
        left.append((x + nx * w, y + ny * w))
        right.append((x - nx * w, y - ny * w))
    d = pts_path(left) + " L" + " L".join(f"{f(x)},{f(y)}" for x, y in reversed(right)) + " Z"
    for on, (x, y), w in ((cap_start, line[0], widths[0]), (cap_end, line[-1], widths[-1])):
        if on:
            d += (f" M{f(x - w)},{f(y)} A{f(w)},{f(w)} 0 1 0 {f(x + w)},{f(y)}"
                  f" A{f(w)},{f(w)} 0 1 0 {f(x - w)},{f(y)} Z")
    return d


def leaf(base, direction, length, width):
    """Lanceolate leaf from base pointing along direction (unit vector)."""
    dx, dy = direction
    nx, ny = -dy, dx
    tip = (base[0] + dx * length, base[1] + dy * length)
    c1 = (base[0] + dx * length * 0.35 + nx * width, base[1] + dy * length * 0.35 + ny * width)
    c2 = (base[0] + dx * length * 0.35 - nx * width, base[1] + dy * length * 0.35 - ny * width)
    return (f"M{f(base[0])},{f(base[1])} Q{f(c1[0])},{f(c1[1])} {f(tip[0])},{f(tip[1])} "
            f"Q{f(c2[0])},{f(c2[1])} {f(base[0])},{f(base[1])} Z")


def rot(v, deg):
    a = math.radians(deg)
    return (v[0] * math.cos(a) - v[1] * math.sin(a), v[0] * math.sin(a) + v[1] * math.cos(a))


def spiral(cx, cy, r_in, r_out, turns, start_deg, clockwise=True, n=220):
    """Log spiral from r_in (centre end) to r_out, returned centre-first."""
    k = math.log(r_out / r_in) / (turns * 2 * math.pi)
    pts = []
    for i in range(n + 1):
        t = turns * 2 * math.pi * i / n
        r = r_in * math.exp(k * t)
        a = math.radians(start_deg) + (t if clockwise else -t)
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts


DEFS_BG = f"""<radialGradient id="bg" cx="50%" cy="42%" r="62%">
  <stop offset="0" stop-color="{BG_CENTRE}"/><stop offset="1" stop-color="{BG_EDGE}"/>
</radialGradient>"""
BG = '<rect width="108" height="108" fill="url(#bg)"/>'


# ---------------------------------------------------------------------------------------------
# 1. Crozier: the fern from the Fern scene, unfurling around a gold still point.
# ---------------------------------------------------------------------------------------------
def fern_centerline(cx, cy):
    coil = spiral(cx, cy, 1.6, 17.5, 1.7, start_deg=180 + 1.7 * 360, clockwise=False)
    # leave the coil tangentially and fall to the stem base in a gentle S
    (ex, ey), (px, py) = coil[-1], coil[-2]
    tx, ty = ex - px, ey - py
    m = math.hypot(tx, ty)
    tx, ty = tx / m, ty / m
    base = (cx - 4, cy + 58)  # below the mask edge: the stem rises from the bottom, as in the scene
    stem = bezier((ex, ey), (ex + tx * 18, ey + ty * 18), (base[0] - 24, base[1] - 24), base, 80)
    return resample(coil + stem[1:], 0.6)


def crozier():
    cx, cy = 60, 46
    line = list(reversed(fern_centerline(cx, cy)))  # base first
    n = len(line)
    tg = tangents(line)
    stem_d = tapered(line, 4.6, 1.2, cap_start=False)
    leaves = []
    # pinnae along the stem and the outer coil, leaning toward the growing tip, shrinking toward it;
    # on the coil only the outside of the curve carries them, on the open stem both sides do
    k = 0
    for i in range(26, n, 9):
        x, y = line[i]
        tx, ty = tg[i]
        frac = i / n
        dist = math.hypot(x - cx, y - cy)
        if dist < 6.5:
            break
        nx, ny = -ty, tx
        on_coil = dist < 19.5
        if on_coil and (x - cx) * nx + (y - cy) * ny < 0:
            nx, ny = -nx, -ny
        L = 2.6 + 9.5 * (1 - frac) ** 1.1
        for s in ([1] if on_coil else [1, -1]):
            lean = 0.42
            dx, dy = nx * s * (1 - lean) + tx * lean, ny * s * (1 - lean) + ty * lean
            m = math.hypot(dx, dy)
            # the outer pinna is long, the inner short: never mirrored, as in the scene
            Ls = L if s == 1 else L * 0.72
            leaves.append((leaf((x, y), (dx / m, dy / m), Ls, Ls * 0.34), frac, k))
            k += 1
    leaf_svg = "".join(
        f'<path d="{d}" fill="{[SKY, SEAFOAM, SAGE][k % 3]}" fill-opacity="{f(0.62 + 0.3 * (1 - fr))}"/>'
        for d, fr, k in leaves)
    dot = (f'<circle cx="{cx}" cy="{cy}" r="7" fill="url(#gold-glow)"/>'
           f'<circle cx="{cx}" cy="{cy}" r="2.4" fill="{GOLD_HOT}"/>')
    defs = f"""<radialGradient id="gold-glow"><stop offset="0" stop-color="{GOLD}" stop-opacity=".55"/>
      <stop offset="1" stop-color="{GOLD}" stop-opacity="0"/></radialGradient>"""
    fg = leaf_svg + f'<path d="{stem_d}" fill="{STEM}"/>' + dot
    mono = ("".join(f'<path d="{d}"/>' for d, _, _ in leaves) + f'<path d="{stem_d}"/>'
            + f'<circle cx="{cx}" cy="{cy}" r="2.6"/>')
    return dict(defs=defs, fg=fg, mono=mono)


# ---------------------------------------------------------------------------------------------
# 2. Still S: one stroke, an S whose head curls into the crozier and ends at the still point.
# ---------------------------------------------------------------------------------------------
def still_s():
    cx, cy = 60, 38
    coil = spiral(cx, cy, 2.2, 12, 1.0, start_deg=230)
    (ex, ey), (px, py) = coil[-1], coil[-2]
    tx, ty = ex - px, ey - py
    m = math.hypot(tx, ty)
    tx, ty = tx / m, ty / m
    mid = (52, 60)
    lower = bezier((ex, ey), (ex + tx * 12, ey + ty * 12), (34, 52), mid, 50)
    tail = bezier(mid, (70, 68), (70, 86), (40, 82), 50)
    line = resample(coil + lower[1:] + tail[1:], 0.6)
    line = list(reversed(line))  # tail first
    d = tapered(line, 0, 0, profile=lambda t: 3.2 + 4.6 * math.sin(math.pi * min(1, t * 1.15)) ** 0.7 if t < 0.87 else 3.2)
    fg = (f'<path d="{d}" fill="{STEM}"/>'
          f'<circle cx="{cx}" cy="{cy}" r="7.5" fill="url(#gold-glow)"/>'
          f'<circle cx="{cx}" cy="{cy}" r="2.2" fill="{GOLD_HOT}"/>')
    defs = f"""<radialGradient id="gold-glow"><stop offset="0" stop-color="{GOLD}" stop-opacity=".6"/>
      <stop offset="1" stop-color="{GOLD}" stop-opacity="0"/></radialGradient>"""
    mono = f'<path d="{d}"/>'
    return dict(defs=defs, fg=fg, mono=mono)


# ---------------------------------------------------------------------------------------------
# 3. Kasina: the candle flame at its fixed point, its light on the wall behind.
# ---------------------------------------------------------------------------------------------
def kasina():
    # flame outline: rounded belly, waist, tip leaning in a slow S
    outer = [(54, 79), (61.5, 74), (64.5, 64), (62, 53), (57.5, 43), (57, 33), (60, 24),
             (54.5, 31), (49.5, 42), (45, 54), (43.5, 65), (46.5, 74)]
    core = [(54, 77), (58.8, 72.5), (60, 64), (57.5, 55), (54.5, 48), (51.5, 56), (48.5, 64), (49.5, 72.5)]
    outer_d = smooth_path(outer, close=True)
    core_d = smooth_path(core, close=True)
    defs = f"""<radialGradient id="warm" cx="50%" cy="56%" r="55%">
        <stop offset="0" stop-color="#5E6E57"/><stop offset=".45" stop-color="#2C4A47"/>
        <stop offset="1" stop-color="{BG_EDGE}"/></radialGradient>
      <linearGradient id="flame" x1="0" y1="1" x2="0" y2="0">
        <stop offset="0" stop-color="#FFF2C4"/><stop offset=".45" stop-color="#F7C873"/>
        <stop offset="1" stop-color="#E69A52" stop-opacity=".85"/></linearGradient>
      <radialGradient id="blue" cx="50%" cy="50%" r="50%">
        <stop offset="0" stop-color="#8FB4E6" stop-opacity=".9"/>
        <stop offset="1" stop-color="#8FB4E6" stop-opacity="0"/></radialGradient>"""
    bg = '<rect width="108" height="108" fill="url(#warm)"/>'
    fg = (f'<ellipse cx="54" cy="76" rx="9" ry="5" fill="url(#blue)"/>'
          f'<path d="{outer_d}" fill="url(#flame)"/>'
          f'<path d="{core_d}" fill="#FFFBE6" fill-opacity=".9"/>'
          f'<rect x="53" y="73" width="2" height="8" rx="1" fill="#3B2F27"/>')
    mono = f'<path d="{outer_d} {core_d}" fill-rule="evenodd"/><rect x="53" y="77" width="2" height="5" rx="1"/>'
    return dict(defs=defs, bg=bg, fg=fg, mono=mono)


# ---------------------------------------------------------------------------------------------
# 4. Settling trace: the raw frontal signal, restless at first, settling to a still point.
# ---------------------------------------------------------------------------------------------
def trace():
    rnd = random.Random(7)
    x0, x1, xs = 27, 84, 64  # start, end, where stillness is reached
    y = 56
    # a few irregular waves whose amplitude decays to nothing at xs
    peaks = []
    x = x0
    sign = -1
    while x < xs - 3:
        env = ((xs - x) / (xs - x0)) ** 1.25
        amp = 17 * env * (0.75 + 0.5 * rnd.random())
        peaks.append((x, y + sign * amp))
        sign = -sign
        x += 4.6 + 2.2 * (1 - env) + rnd.random() * 1.2
    peaks += [(xs - 1.5, y + sign * 1.2), (xs + 2, y), (72, y)]
    d_live = smooth_path(peaks)
    stroke = f'stroke-width="3.4" stroke-linecap="round" stroke-linejoin="round" fill="none"'
    fg = (f'<path d="{d_live}" stroke="{SEAFOAM}" {stroke}/>'
          f'<path d="M72,{y} H{x1}" stroke="{SEAFOAM}" stroke-opacity=".35" stroke-width="2" stroke-linecap="round"/>'
          f'<circle cx="72" cy="{y}" r="9" fill="url(#gold-glow)"/>'
          f'<circle cx="72" cy="{y}" r="4" fill="{GOLD_HOT}"/>')
    defs = f"""<radialGradient id="gold-glow"><stop offset="0" stop-color="{GOLD}" stop-opacity=".55"/>
      <stop offset="1" stop-color="{GOLD}" stop-opacity="0"/></radialGradient>"""
    mono = (f'<path d="{d_live}" stroke="#000" {stroke}/>'
            f'<circle cx="72" cy="{y}" r="4.6"/>')
    return dict(defs=defs, fg=fg, mono=mono)


# ---------------------------------------------------------------------------------------------
# 5. Quiet ridge: ink-wash hills from the Tower scene; the near ridge is the signal, and it
#    settles into still water under the moon.
# ---------------------------------------------------------------------------------------------
def ridge():
    far = [(-4, 70), (10, 58), (20, 50), (30, 57), (40, 47), (50, 55), (60, 52), (72, 58),
           (86, 54), (100, 60), (112, 58)]
    near = [(-4, 74), (12, 60), (20, 70), (27, 56), (35, 70), (42, 63), (49, 71), (56, 68),
            (63, 72.5), (72, 72), (84, 73), (112, 73)]
    far_d = smooth_path(far) + " L112,112 L-4,112 Z"
    near_d = smooth_path(near) + " L112,112 L-4,112 Z"
    defs = f"""<linearGradient id="sky" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0" stop-color="#14363A"/><stop offset="1" stop-color="#2A5A5C"/></linearGradient>
      <linearGradient id="mist" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0" stop-color="#CFE6DC" stop-opacity="0"/>
        <stop offset=".5" stop-color="#CFE6DC" stop-opacity=".16"/>
        <stop offset="1" stop-color="#CFE6DC" stop-opacity="0"/></linearGradient>
      <linearGradient id="farFill" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0" stop-color="#3F7476"/><stop offset="1" stop-color="#244B4E"/></linearGradient>
      <linearGradient id="water" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0" stop-color="#173B3E"/><stop offset="1" stop-color="#0B2124"/></linearGradient>"""
    bg = '<rect width="108" height="108" fill="url(#sky)"/>'
    fg = (f'<circle cx="68" cy="38" r="8.5" fill="#E4EEE8"/>'
          f'<path d="{far_d}" fill="url(#farFill)"/>'
          f'<rect x="0" y="56" width="108" height="16" fill="url(#mist)"/>'
          f'<path d="{near_d}" fill="url(#water)"/>'
          f'<path d="{smooth_path(near)}" fill="none" stroke="{SEAFOAM}" stroke-width="1.6" stroke-opacity=".9" stroke-linejoin="round"/>'
          f'<path d="M64,78 H74 M66.5,82 H71.5" stroke="#E4EEE8" stroke-opacity=".5" stroke-width="1.4" stroke-linecap="round"/>')
    mono = (f'<circle cx="68" cy="38" r="8.5"/>'
            f'<path d="{near_d}"/>')
    return dict(defs=defs, bg=bg, fg=fg, mono=mono)


# ---------------------------------------------------------------------------------------------
# 6. Plumb stone: the Tower scene's stone hanging still in its sling over the stack.
# ---------------------------------------------------------------------------------------------
def stone(x, y, w, h, seed):
    rnd = random.Random(seed)
    j = lambda: (rnd.random() - 0.5) * 1.6
    pts = [(x + 3 + j(), y + j()), (x + w * 0.5, y - 0.6 + j()), (x + w - 3 + j(), y + 0.4 + j()),
           (x + w + j() * 0.5, y + h * 0.5), (x + w - 2.5 + j(), y + h + j()),
           (x + w * 0.5, y + h + 0.5), (x + 2 + j(), y + h + j()), (x - 0.6 + j() * 0.5, y + h * 0.5)]
    return smooth_path(pts, close=True)


def plumb():
    hang = stone(41, 40, 26, 11, 3)
    s1 = stone(42.5, 58, 23, 9.5, 5)
    s2 = stone(39.5, 68, 29, 10.5, 8)
    defs = """<linearGradient id="stoneFill" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0" stop-color="#B9CFCB"/><stop offset="1" stop-color="#7D9995"/></linearGradient>"""
    rope = 'stroke-linecap="round" stroke-linejoin="round" fill="none"'
    fg = (f'<path d="M54,-2 V32 M54,32 L44,41 M54,32 L64,41" stroke="#D4C2A6" stroke-width="1.7" {rope}/>'
          f'<path d="{hang}" fill="url(#stoneFill)"/>'
          f'<path d="{s1}" fill="url(#stoneFill)"/>'
          f'<path d="{s2}" fill="url(#stoneFill)"/>'
          f'<path d="M44,67.6 Q50,65.8 56,67.4 T66,67.2" stroke="#8DB37E" stroke-width="2" {rope}/>'
          f'<circle cx="54" cy="32" r="1.6" fill="#D4C2A6"/>')
    mono = (f'<path d="M54,-2 V32 M54,32 L44,41 M54,32 L64,41" stroke="#000" stroke-width="2.2" {rope}/>'
            f'<path d="{hang}"/><path d="{s1}"/><path d="{s2}"/>')
    return dict(defs=defs, fg=fg, mono=mono)


# Current icon, for comparison.
def current():
    fg = ('<path fill="#fff" fill-rule="evenodd" d="M54,25A29,29 0,1 1,25 54,29,29 0,0 1,54 25ZM54,29A25,25 0,1 0,79 54,25,25 0,0 0,54 29Z"/>'
          '<path fill="#fff" fill-opacity=".7" fill-rule="evenodd" d="M54,36A18,18 0,1 1,36 54,18,18 0,0 1,54 36ZM54,40A14,14 0,1 0,68 54,14,14 0,0 0,54 40Z"/>'
          '<path fill="#fff" d="M54,47A7,7 0,1 1,47 54,7,7 0,0 1,54 47Z"/>')
    return dict(defs="", bg='<rect width="108" height="108" fill="#006666"/>', fg=fg,
                mono=fg.replace('fill="#fff"', ''))


CONCEPTS = [
    ("crozier", "Crozier", crozier,
     "The Fern scene distilled: a fiddlehead unfurling around a gold still point. "
     "The gold is the colour the app gives a return."),
    ("still-s", "Still S", still_s,
     "One brushstroke that is both the letter S and a crozier, its head curling in to the still point. "
     "The most scalable mark here; it survives 24 px and the notification bar."),
    ("kasina", "Kasina", kasina,
     "The candle flame, the classic samatha object, held at its fixed point with its warm light on the teal wall."),
    ("trace", "Settling trace", trace,
     "The 'scope' half of the name: a raw frontal signal, restless at first, damping out to a still point."),
    ("ridge", "Quiet ridge", ridge,
     "The Tower scene's ink-wash hills under the moon. The near ridge is the signal: jagged on the left, "
     "settling into still water on the right."),
    ("plumb", "Plumb stone", plumb,
     "The Tower scene's stone, hanging dead still in its sling over the stack: alignment and patience."),
]


LEDE = "Six directions drawn from the app's own scenes and palette (deep teal ink-wash, sage fern washes, the\ngold of a return). Each is an Android adaptive icon on the 108-unit grid, shown under several launcher masks, down to\n24&nbsp;px, as a themed (monochrome) icon, and as the status-bar mark for a running session."


def svg(defs, body, size=None, extra=""):
    s = f' width="{size}" height="{size}"' if size else ""
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108"{s}{extra}>'
            f'<defs>{defs}</defs>{body}</svg>')


def build():
    data = []
    for key, title, fn, blurb in CONCEPTS + [("current", "Current", current, "")]:
        c = fn()
        bg = c.get("bg", BG)
        defs = DEFS_BG + c["defs"]
        full = svg(defs, bg + c["fg"])
        mono = svg("", f'<g fill="#000">{c["mono"]}</g>')
        if key != "current":
            with open(os.path.join(OUT, f"{key}.svg"), "w", encoding="utf-8") as fh:
                fh.write(full)
            with open(os.path.join(OUT, f"{key}-mono.svg"), "w", encoding="utf-8") as fh:
                fh.write(mono)
        data.append(dict(key=key, title=title, blurb=blurb, defs=defs, bg=bg, fg=c["fg"], mono=c["mono"]))
    with open(os.path.join(OUT, "preview.html"), "w", encoding="utf-8") as fh:
        fh.write(preview(data))


def icon(c, size, shape, uid, themed=None):
    """Adaptive icon at `size` px, cropped by a launcher mask; the visible area is the middle 72/108."""
    defs = c["defs"].replace('id="', f'id="{uid}-').replace("url(#", f"url(#{uid}-")
    bg = c["bg"].replace("url(#", f"url(#{uid}-")
    fg = c["fg"].replace("url(#", f"url(#{uid}-")
    if themed:
        tbg, tfg = themed
        bg = f'<rect width="108" height="108" fill="{tbg}"/>'
        fg = f'<g fill="{tfg}" stroke-opacity="1">{c["mono"].replace("#000", tfg)}</g>'
    body = f'<g clip-path="url(#{uid}-mask)">{bg}{fg}</g>'
    masks = {
        "circle": '<circle cx="54" cy="54" r="36"/>',
        "squircle": '<path d="M54,18 C81,18 90,27 90,54 C90,81 81,90 54,90 C27,90 18,81 18,54 C18,27 27,18 54,18 Z"/>',
        "rounded": '<rect x="18" y="18" width="72" height="72" rx="16"/>',
        "drop": '<path d="M54,18 H90 V54 A36,36 0 1 1 54,18 Z"/>',
    }
    clip = f'<clipPath id="{uid}-mask">{masks[shape]}</clipPath>'
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72" width="{size}" height="{size}" '
            f'role="img" aria-label="{c["title"]} icon"><defs>{defs}{clip}</defs>{body}</svg>')


def preview(data, heading="SamathaScope icon concepts", lede=None):
    cards = []
    uid = 0

    def nid():
        nonlocal uid
        uid += 1
        return f"i{uid}"

    for c in data:
        hero = icon(c, 224, "circle", nid())
        shapes = "".join(f'<figure>{icon(c, 72, s, nid())}<figcaption>{s}</figcaption></figure>'
                         for s in ("squircle", "rounded", "drop"))
        ladder = "".join(f'<figure>{icon(c, s, "circle", nid())}<figcaption>{s}</figcaption></figure>'
                         for s in (64, 48, 36, 24))
        themed = (f'<figure class="wall light">{icon(c, 56, "circle", nid(), ("#D4E8E2", "#1E4B48"))}'
                  f'<figcaption>themed light</figcaption></figure>'
                  f'<figure class="wall dark">{icon(c, 56, "circle", nid(), ("#21302E", "#A9D3C7"))}'
                  f'<figcaption>themed dark</figcaption></figure>')
        notif = c["mono"].replace("#000", "currentColor")
        notif_svg = (f'<svg viewBox="18 18 72 72" width="20" height="20" fill="currentColor" aria-hidden="true">'
                     f'{notif}</svg>')
        cls = "concept current" if c["key"] == "current" else "concept"
        cards.append(f"""
<section class="{cls}" id="{c['key']}">
  <div class="hero">{hero}</div>
  <div class="info">
    <h2>{c['title']}</h2>
    <p>{c['blurb'] or 'The incumbent rings, for comparison.'}</p>
    <div class="row">{shapes}</div>
    <div class="row ladder">{ladder}</div>
    <div class="row">{themed}
      <figure class="statusbar"><span>21:52</span>{notif_svg}<figcaption>status bar</figcaption></figure>
    </div>
  </div>
</section>""")

    homes = []
    for wall in ("home-dark", "home-light"):
        row = "".join(f'<figure>{icon(c, 60, "squircle", nid())}<figcaption>{c["title"]}</figcaption></figure>'
                      for c in data)
        homes.append(f'<div class="home {wall}">{row}</div>')

    return f"""<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>SamathaScope Icons</title>
<style>
:root {{
  --bg: #081919; --panel: #0f2526; --ink: #E9F2F2; --muted: #9DBDBA; --line: #1f3b3c; --accent: #7AB3B3;
  color-scheme: dark;
}}
@media (prefers-color-scheme: light) {{ :root:not([data-theme="dark"]) {{
  --bg: #E6F1EF; --panel: #F4F9F8; --ink: #0F1B1B; --muted: #44605D; --line: #CADFDB; --accent: #1F6B6B;
  color-scheme: light; }} }}
:root[data-theme="dark"] {{ --bg: #081919; --panel: #0f2526; --ink: #E9F2F2; --muted: #9DBDBA; --line: #1f3b3c; --accent: #7AB3B3; }}
* {{ box-sizing: border-box; }}
body {{ margin: 0; background: var(--bg); color: var(--ink);
  font: 15px/1.5 "Segoe UI", system-ui, sans-serif; padding: 40px 16px 80px; }}
::selection {{ background: var(--accent); color: var(--bg); }}
main {{ max-width: 1040px; margin: 0 auto; }}
h1 {{ font-size: 28px; font-weight: 600; margin: 0 0 6px; letter-spacing: -0.01em; }}
.lede {{ color: var(--muted); margin: 0 0 32px; max-width: 68ch; }}
.home {{ display: flex; flex-wrap: wrap; gap: 18px 22px; padding: 22px; border-radius: 22px; margin-bottom: 14px; }}
.home-dark {{ background: radial-gradient(120% 140% at 20% 0%, #31454a, #0d1517); }}
.home-light {{ background: radial-gradient(120% 140% at 80% 0%, #f3ece0, #c9d6d2); }}
.home figure {{ margin: 0; width: 72px; text-align: center; }}
.home figcaption {{ font-size: 11px; margin-top: 4px; }}
.home-dark figcaption {{ color: #eef3f2; }} .home-light figcaption {{ color: #1d2a29; }}
.concept {{ display: grid; grid-template-columns: 240px 1fr; gap: 28px; padding: 28px 0; border-top: 1px solid var(--line); }}
.concept.current {{ opacity: .75; }}
.hero svg {{ display: block; filter: drop-shadow(0 6px 14px rgba(0,0,0,.35)); }}
h2 {{ font-size: 20px; font-weight: 600; margin: 0 0 4px; }}
.info p {{ margin: 0 0 16px; color: var(--muted); max-width: 62ch; }}
.row {{ display: flex; flex-wrap: wrap; align-items: flex-end; gap: 16px; margin-bottom: 14px; }}
figure {{ margin: 0; display: flex; flex-direction: column; align-items: center; gap: 4px; }}
figcaption {{ font-size: 11px; color: var(--muted); }}
.wall {{ padding: 10px; border-radius: 14px; }}
.wall.light {{ background: #EEF1EC; }} .wall.dark {{ background: #111816; }}
.wall figcaption {{ color: inherit; }} .wall.light figcaption {{ color: #3b4a47; }} .wall.dark figcaption {{ color: #b9c8c4; }}
.statusbar {{ flex-direction: row; gap: 6px; background: #000; color: #fff; padding: 8px 12px; border-radius: 10px;
  font-size: 13px; position: relative; }}
.statusbar figcaption {{ position: absolute; bottom: -20px; left: 0; right: 0; text-align: center; }}
@media (max-width: 640px) {{
  .concept {{ grid-template-columns: 1fr; }}
  .hero svg {{ width: 180px; height: 180px; }}
}}
</style></head>
<body><main>
<h1>{heading}</h1>
<p class="lede">{lede or LEDE}</p>
{''.join(homes)}
{''.join(cards)}
</main></body></html>"""


if __name__ == "__main__":
    build()
    print("ok")
