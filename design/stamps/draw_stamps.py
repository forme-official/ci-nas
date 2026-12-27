"""Draws the county stamps in the same line style as the core set.

    python3 design/stamps/draw_stamps.py

Each drawing uses a 100 x 124 space (0,0 is the top left of the picture).
Writes design/stamps/<name>.svg and the matching image set in the app.
Names, places and the text on the back live in Ciunas/Resources/stamps.json.
"""

import json
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parents[2]
ART = ROOT / "design/stamps"
ASSETS = ROOT / "Ciunas/Assets.xcassets/Stamps"
INK = "rgb(10%, 10%, 9%)"
PAPER = "rgb(96%, 94%, 89%)"

# The perforated edge and inner border come from an existing stamp.
FRAME = "\n".join(re.findall(r"<path[^>]*/>", (ART / "core-dolmen.svg").read_text())[1:3])


def p(d, w=1.6, fill="none"):
    return f'<path fill="{fill}" stroke="{INK}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round" d="{d}"/>'


def solid(d, w=1.6):
    """A shape that hides what is behind it."""
    return p(d, w, PAPER)


def circle(x, y, r, w=1.6, fill="none"):
    return p(f"M{x-r} {y} A{r} {r} 0 1 0 {x+r} {y} A{r} {r} 0 1 0 {x-r} {y} Z", w, fill)


def rect(x, y, a, b, w=1.6, fill=PAPER):
    return p(f"M{x} {y} H{x+a} V{y+b} H{x} Z", w, fill)


def waves(*rows, x0=0, x1=100):
    out = ""
    for y in rows:
        d = f"M{x0} {y}"
        for x in range(x0, x1, 10):
            d += f" q2.5 -3 5 0 t5 0"
        out += p(d, 1.3)
    return out


def birds(*spots):
    return "".join(p(f"M{x-5} {y+1} q2.5 -3 5 0 q2.5 -3 5 0", 1.1) for x, y in spots)


def cloud(x, y):
    return p(f"M{x} {y} a5 5 0 0 1 8 -5 a7 7 0 0 1 13 0 a5 5 0 0 1 8 5", 1.4)


def grass(y, x0=4, x1=98, step=10):
    return "".join(p(f"M{x} {y+5} l2 -5 l2 5", 1) for x in range(x0, x1, step))


def tree(x, y, r=6):
    return p(f"M{x} {y} v{-r*1.2}", 1.4) + circle(x, y - r * 2, r, 1.4, PAPER)


def sun(x, y, r=7):
    return circle(x, y, r, 1.5)


def merlons(x, y, n, w=3, h=4):
    d = f"M{x} {y}"
    for i in range(n):
        d += f" v{-h} h{w} v{h}" + (f" h{w}" if i < n - 1 else "")
    return p(d, 1.4)


def arch(x, y, w, h, s=1.4, fill="none"):
    return p(f"M{x} {y} V{y-h+w*.7} Q{x} {y-h+w*.2} {x+w/2} {y-h} Q{x+w} {y-h+w*.2} {x+w} {y-h+w*.7} V{y} Z", s, fill)


BENBULBEN = "M0 70 L14 66 L28 42 L36 39 L78 38 L88 44 L100 58"

STAMPS = {
    # Sligo
    "sligo-knocknarea": cloud(8, 24) + birds((70, 20), (80, 27))
    + p("M0 84 C20 80 24 56 42 53 L64 53 C80 56 84 78 100 82", 1.8)
    + solid("M42 53 L47 45 Q53 41 59 45 L64 53 Z") + p("M49 49 h3 M54 46 h3 M56 50 h3", 1)
    + p("M20 78 l3 -6 M30 72 l3 -8 M72 66 l4 7 M80 74 l4 7", 1) + p("M0 92 Q50 86 100 92", 1.3)
    + grass(98) + p("M0 112 H100", 1.2),
    "sligo-rosses-point": sun(18, 20) + birds((84, 18), (76, 26))
    + solid("M41 88 L43 70 H57 L59 88 Z", 1.8) + p("M42 79 H58", 1.1)
    + solid("M45 70 V55 H55 V70 M50 57 V70") + solid("M44 57 L45 41 H55 L56 57 Z")
    + solid("M55 41 L76 37 L77 41 L56 47 Z") + p("M45 42 L39 54 L42 56", 1.6)
    + circle(50, 35.5, 4.5, 1.5, PAPER) + p("M43.5 32 H56.5 M46 32 L47 27 H53 L54 32", 1.5)
    + p("M24 92 L32 87 H68 L78 92", 1.7) + waves(94, 102, 110),
    "sligo-mullaghmore": cloud(64, 24) + birds((22, 26), (32, 20))
    + solid("M28 72 V50 H60 V72 Z", 1.8) + p("M28 50 L36 40 L44 50 M44 50 L52 42 L58 50")
    + solid("M57 72 V34 H67 V72 Z", 1.8) + p("M55 34 L62 21 L69 34 Z")
    + "".join(rect(x, y, 4, 5, 1.1) for x, y in ((33, 55), (42, 55), (50, 55), (33, 64), (50, 64), (60, 40), (60, 52)))
    + arch(41, 72, 6, 8, 1.2) + p("M0 80 L16 72 H80 L86 84 L96 92", 1.8)
    + p("M84 82 l-3 10 M78 76 l-3 14 M70 76 l-2 12 M60 78 l-1 10", 1) + waves(98, 106, 114),
    "sligo-carrowmore": sun(82, 20) + p("M0 56 C18 54 24 38 38 37 H52 C66 39 74 54 100 56", 1.3)
    + p("M41 37 L45 32 L49 37", 1.2)
    + solid("M34 86 L36 70 H43 L44 86 Z") + solid("M58 86 L58 69 H65 L68 86 Z") + solid("M47 85 L48 72 H54 L55 85 Z", 1.3)
    + solid("M27 70 Q30 56 46 54 Q66 53 75 66 Q74 71 66 71 L34 72 Z", 1.9)
    + "".join(solid(f"M{x} {y} q1 -7 6 -7 q6 0 6 7 Z", 1.4) for x, y in ((6, 90), (80, 90), (16, 102), (34, 107), (54, 107), (72, 102)))
    + p("M0 86 H24 M76 86 H100", 1.2),
    "sligo-innisfree": cloud(12, 22) + p("M0 52 Q20 36 42 48 Q66 30 100 50", 1.4)
    + "".join(tree(x, y, r) for x, y, r in ((30, 78, 6), (70, 78, 6), (40, 76, 8), (60, 76, 8), (50, 75, 9)))
    + solid("M18 82 Q24 75 50 74 Q76 75 82 82 Z", 1.8) + p("M26 87 H44 M52 87 H74 M36 91 H62", 1.1)
    + waves(98, 114) + solid("M56 103 Q68 111 80 103 Z", 1.5) + p("M64 98 L60 108 M72 98 L76 108", 1.2),
    "sligo-lissadell": cloud(60, 22) + birds((24, 24)) + tree(8, 86, 7) + tree(93, 86, 7)
    + rect(17, 52, 66, 34, 1.8) + p("M15 52 H85 M17 56 H83", 1.3)
    + "".join(rect(x, 45, 6, 7, 1.3) for x in (25, 47, 69))
    + "".join(rect(x, y, 4, 6, 1.1) for y in (60, 73) for x in (21, 30, 66, 75))
    + rect(39, 56, 22, 30, 1.5) + "".join(rect(x, 60, 4, 6, 1.1) for x in (43, 53)) + arch(46, 86, 8, 13, 1.3)
    + p("M0 86 H100", 1.6) + p("M44 86 L34 118 M56 86 L66 118", 1.3) + grass(98, 4, 30) + grass(98, 74, 98),
    "sligo-drumcliffe": cloud(62, 20) + p(BENBULBEN, 1.4) + p("M36 40 v7 M44 40 v9 M52 40 v8 M60 40 v9 M68 40 v8 M76 40 v9", 1)
    + solid("M70 94 L72 56 L76 58 L79 54 L83 58 L86 56 L88 94 Z", 1.7) + p("M71 68 h5 M80 64 h6 M72 80 h6 M80 86 h7", 1) + rect(77, 70, 4, 7, 1.2)
    + circle(36, 48, 12, 1.7, PAPER) + circle(36, 48, 8, 1.2, PAPER)
    + solid("M32 88 L33 53 H22 V43 H33 V30 H39 V43 H50 V53 H39 L40 88 Z", 1.8)
    + p("M34 60 h4 M34 67 h4 M33.5 74 h5 M33.5 81 h5", 1) + rect(26, 88, 20, 6, 1.6)
    + p("M0 94 H100", 1.5) + grass(101),
    "sligo-abbey": birds((20, 20), (30, 27)) + solid("M52 90 V38 L70 22 L88 38 V90 Z", 1.8)
    + arch(60, 72, 20, 38, 1.5) + p("M66.7 72 V46 M73.3 72 V46 M62 47 Q70 54 78 47", 1.1)
    + solid("M52 90 V58 L46 60 L40 55 L30 58 L20 54 L12 60 V90 Z", 1.8)
    + "".join(arch(x, 90, 8, 20, 1.4) for x in (15, 27, 39)) + p("M62 82 h6 M74 80 h7 M82 60 h4 M54 54 h4", 1)
    + p("M0 90 H100", 1.6) + grass(98),
    # Cork
    "cork-fastnet": birds((18, 28), (28, 21)) + p("M58 30 L92 22 M58 33 L94 36 M42 30 L10 40 M58 26 L84 12", 1)
    + solid("M41 78 L44 38 H56 L59 78 Z", 1.8) + rect(45, 27, 10, 9, 1.4) + p("M43 27 Q50 17 57 27 Z M50 21 V17 M42 38 H58 M50 27 V36", 1.4)
    + "".join(rect(48.5, y, 3, 5, 1) for y in (44, 55, 66))
    + solid("M10 98 L18 88 L26 90 L34 78 L44 76 L60 78 L70 82 L78 92 L88 98 Z", 1.8) + p("M30 88 l5 6 M48 82 l-3 10 M62 84 l5 8", 1)
    + p("M6 96 q4 -9 9 -3 M84 96 q5 -9 9 -2", 1.3) + waves(100, 108, 116),
    "cork-cobh": cloud(10, 22) + solid("M40 74 V46 L56 34 L62 40 V74 Z", 1.7) + arch(46, 64, 7, 14, 1.2)
    + solid("M62 74 V36 H74 V74 Z", 1.8) + solid("M62 36 L68 9 L74 36 Z", 1.7) + p("M68 9 V5 M66 7 H70", 1.2) + arch(65.5, 52, 5, 10, 1.1)
    + "".join(solid(f"M{x} 96 V{y} L{x+7} {y-6} L{x+14} {y} V96 Z", 1.5) + rect(x + 3, y + 3, 3, 4, 1) + rect(x + 8, y + 3, 3, 4, 1) + rect(x + 5.5, 89, 3, 7, 1)
              for x, y in ((1, 84), (15, 82), (29, 80), (43, 78), (57, 80), (71, 82), (85, 84)))
    + p("M0 96 H100", 1.7) + waves(104, 112),
    "cork-blarney": cloud(66, 24) + birds((18, 22), (27, 29)) + tree(10, 94, 7) + tree(90, 94, 8) + tree(80, 95, 5)
    + solid("M34 86 V34 H66 V86 Z", 1.8) + solid("M31 36 V28 H69 V36 Z", 1.7) + merlons(31, 28, 7, 2.92, 4.5)
    + p("M35 36 v3 M41 36 v3 M47 36 v3 M53 36 v3 M59 36 v3 M65 36 v3", 1.2)
    + solid("M22 88 V50 H34 V88 Z", 1.7) + merlons(22, 50, 2, 4, 4)
    + "".join(arch(x, y, 4, 7, 1.1) for x, y in ((43, 54), (55, 54), (43, 70), (55, 70), (26, 66)))
    + solid("M14 98 L20 87 L32 85 H68 L76 90 L82 98 Z", 1.7) + p("M30 91 l3 5 M46 89 l-2 6 M62 90 l3 5", 1) + p("M0 98 H100", 1.4) + grass(104),
    "cork-shandon": cloud(4, 26) + birds((84, 24)) + rect(32, 60, 36, 40, 1.8) + rect(36, 42, 28, 18, 1.7) + rect(41, 29, 18, 13, 1.5)
    + p("M41 29 Q42 20 50 19 Q58 20 59 29 M50 19 V13", 1.5)
    + p("M42 11 Q50 5 57 10 L61 6.5 V14 L57 11 Q50 15 42 11 Z", 1.3, PAPER)
    + circle(50, 51, 6.5, 1.4, PAPER) + p("M50 51 V47 M50 51 L53 53", 1.2) + arch(47, 40, 6, 8, 1.1)
    + arch(38, 80, 6, 13, 1.2) + arch(56, 80, 6, 13, 1.2) + arch(45, 100, 10, 15, 1.4)
    + solid("M2 100 V84 L12 76 L22 84 H32 V100 Z", 1.5) + solid("M98 100 V84 L88 76 L78 84 H68 V100 Z", 1.5)
    + rect(8, 88, 4, 5, 1) + rect(88, 88, 4, 5, 1) + p("M0 100 H100", 1.6) + p("M0 110 H30 M40 110 H62 M72 110 H100", 1),
    "cork-mizen": sun(50, 20, 6) + birds((26, 26), (76, 24))
    + p("M0 50 L22 48 L27 62 L24 78 L30 98", 1.8) + p("M100 44 L80 48 L74 62 L78 78 L72 98", 1.8)
    + p("M8 56 l2 20 M16 56 l1 26 M12 84 l3 12 M88 54 l-2 24 M94 52 l-1 18 M86 84 l-3 12", 1)
    + p("M26 60 Q50 36 75 60", 1.8) + p("M20 48 H82 M20 43 H82", 1.5)
    + p("M20 43 V48 M30 43 V56 M40 43 V50 M50 43 V48 M60 43 V50 M70 43 V56 M82 43 V48", 1.1)
    + rect(88, 35, 8, 9, 1.3) + waves(100, 108, 116),
    "cork-gougane-barra": p("M0 58 L20 30 L36 50 L58 22 L80 48 L100 34", 1.5) + p("M20 30 l3 12 M58 22 l-3 14 M62 30 l4 12", 1)
    + "".join(solid(f"M{x-6} 82 L{x} {y} L{x+6} 82 Z", 1.4) for x, y in ((18, 58), (28, 52), (76, 54), (86, 60)))
    + solid("M38 84 V68 L46 58 H64 V84 Z", 1.7) + p("M46 58 L54 68 V84 M54 68 H68 L64 58", 1.5) + p("M46 58 V50 M43.5 53 H48.5", 1.3)
    + arch(43, 84, 6, 11, 1.3) + arch(57, 80, 4, 8, 1.1) + solid("M64 68 H68 V84 H64", 1.4)
    + p("M8 84 H94 Q88 92 50 92 Q14 92 8 84", 1.7) + p("M30 98 H56 M62 98 H76 M40 104 H64", 1.1) + waves(112),
    "cork-dursey": cloud(8, 22) + birds((82, 20)) + p("M0 34 Q50 52 100 40 M0 38 Q50 56 100 44", 1.3)
    + p("M10 82 L14 26 H20 L24 82 M12 60 H22 M13 44 H21 M12 60 L21 44 M22 60 L13 44 M11 76 H23 L12 60", 1.4)
    + p("M55 48 V58", 1.6) + solid("M44 60 Q44 57 47 57 H63 Q66 57 66 60 V76 H44 Z", 1.8) + rect(47, 61, 7, 7, 1.2) + rect(56, 61, 7, 7, 1.2) + p("M44 71 H66", 1.1)
    + p("M0 82 H28 L36 96", 1.8) + p("M100 72 Q86 74 80 86 L72 96", 1.8) + p("M8 88 l3 8 M20 87 l3 9 M90 82 l-3 12", 1) + waves(100, 108, 116),
    "cork-drombeg": p("M0 58 Q24 50 48 57 Q76 64 100 54", 1.4) + p("M38 55.5 A12 12 0 0 1 62 60", 1.6) + p("M50 38 V32 M37 43 L32 38 M63 44 L68 39 M32 53 L25 51 M68 55 L75 53", 1.2)
    + "".join(solid(f"M{x} {y} L{x+1} {y-h} L{x+w-2} {y-h-2} L{x+w} {y} Z", 1.5)
              for x, y, w, h in ((30, 78, 7, 11), (44, 76, 7, 10), (58, 76, 7, 11), (71, 79, 7, 11), (17, 85, 8, 13), (82, 86, 8, 13), (10, 97, 9, 18), (82, 99, 9, 20), (26, 105, 10, 16), (64, 106, 10, 17)))
    + solid("M42 108 L43 100 L58 99 L59 108 Z", 1.6) + grass(113, 4, 98, 12),
    "cork-kinsale": sun(84, 18, 6) + birds((20, 20), (30, 26))
    + p("M8 74 L24 34 L38 40 H62 L76 34 L92 74 L72 72 L50 86 L28 72 Z", 1.9, PAPER)
    + p("M17 68 L28 42 L39 46 H61 L72 42 L83 68 L71 66 L50 78 L29 66 Z", 1.2)
    + solid("M34 60 V52 L40 48 L46 52 V60 Z", 1.3) + solid("M54 60 V52 L60 48 L66 52 V60 Z", 1.3) + rect(46, 64, 8, 6, 1.2)
    + waves(94, 114) + solid("M22 104 H42 L38 109 H26 Z", 1.5) + p("M32 104 V88 L42 101 Z M30 101 V91 L23 101 Z", 1.3, PAPER),
    "cork-baltimore": sun(18, 20) + birds((78, 22), (68, 29))
    + solid("M38 70 Q40 40 47 26 H53 Q60 40 62 70 Z", 1.9) + circle(50, 22, 3.5, 1.5, PAPER) + p("M44 44 Q46 36 47 32", 1)
    + p("M0 82 L14 74 L36 70 H66 L76 80 L74 90 L82 98", 1.8) + p("M66 76 l2 14 M56 76 l1 14 M44 78 v12 M30 80 l-1 10", 1)
    + p("M84 66 Q92 60 100 62 M84 66 L80 72 H100", 1.3) + waves(100, 108, 116),
}

for name, art in STAMPS.items():
    svg = (
        '<?xml version="1.0" encoding="UTF-8"?>\n'
        '<svg xmlns="http://www.w3.org/2000/svg" width="160" height="196" viewBox="0 0 160 196">\n'
        '<defs><clipPath id="window"><path d="M20.72 20.72 H139.28 V175.28 H20.72 Z"/></clipPath></defs>\n'
        f'{FRAME.splitlines()[0]}\n<g clip-path="url(#window)"><g transform="matrix(1.1856, 0, 0, 1.246452, 20.72, 20.72)">\n'
        + art.replace("/><", "/>\n<")
        + f"\n</g></g>\n{FRAME.splitlines()[1]}\n</svg>\n"
    )
    (ART / f"{name}.svg").write_text(svg)
    folder = ASSETS / f"stamp-{name}.imageset"
    folder.mkdir(exist_ok=True)
    (folder / f"{name}.svg").write_text(svg)
    (folder / "Contents.json").write_text(json.dumps({
        "images": [{"filename": f"{name}.svg", "idiom": "universal"}],
        "info": {"author": "xcode", "version": 1},
        "properties": {"preserves-vector-representation": True},
    }, indent=2) + "\n")
print(f"Drew {len(STAMPS)} stamps")
