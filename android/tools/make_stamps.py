"""Turns the iPhone app's stamp pictures (SVG) into Android ones.

Run it after changing a stamp: python3 android/tools/make_stamps.py
"""

import pathlib
import re
import xml.etree.ElementTree as ET

root = pathlib.Path(__file__).resolve().parents[2]
stamps = root / "Ciunas/Assets.xcassets/Stamps"
out = root / "android/app/src/main/res/drawable"
SVG = "{http://www.w3.org/2000/svg}"


def number(text):
    return f"{round(float(text), 2):g}"


def path_data(text):
    return re.sub(r"-?\d+\.?\d*", lambda m: number(m.group()), text).strip()


def colour(text):
    if text in (None, "none"):
        return None
    return "#" + "".join(f"{round(float(p) * 2.55):02X}" for p in re.findall(r"([\d.]+)%", text))


def group(transform):
    """A group tag for an SVG matrix that only scales and moves."""
    a, b, c, d, x, y = map(float, re.findall(r"-?[\d.]+(?:e-?\d+)?", transform))
    assert b == 0 and c == 0, transform
    names = {"scaleX": a, "scaleY": d, "translateX": x, "translateY": y}
    return "<group" + "".join(f' android:{k}="{v:g}"' for k, v in names.items()) + ">"


def convert(node, clips):
    lines = []
    for item in node:
        tag = item.tag.removeprefix(SVG)
        if tag == "defs":
            continue
        ends = 0
        if "transform" in item.attrib:
            lines.append(group(item.get("transform")))
            ends += 1
        if tag == "g":
            if "clip-path" in item.attrib:
                name = item.get("clip-path")[5:-1]
                lines.append(f'<group><clip-path android:pathData="{clips[name]}" />')
                ends += 1
            lines += convert(item, clips)
        elif tag == "path":
            look = {"pathData": path_data(item.get("d")), "fillColor": colour(item.get("fill"))}
            if colour(item.get("stroke")):
                look |= {
                    "strokeColor": colour(item.get("stroke")),
                    "strokeWidth": item.get("stroke-width"),
                    "strokeLineCap": item.get("stroke-linecap"),
                    "strokeLineJoin": item.get("stroke-linejoin"),
                }
            lines.append("<path" + "".join(f' android:{k}="{v}"' for k, v in look.items() if v) + " />")
        else:
            raise SystemExit(f"Can't convert <{tag}>")
        lines += ["</group>"] * ends
    return lines


count = 0
for svg in sorted(stamps.glob("*/*.svg")):
    tree = ET.parse(svg).getroot()
    clips = {}
    for clip in tree.iter(f"{SVG}clipPath"):
        (shape,) = clip
        assert "transform" not in shape.attrib
        clips[clip.get("id")] = path_data(shape.get("d"))
    name = "stamp_" + svg.stem.removeprefix("stamp-").replace("-", "_")
    head = (
        '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="160dp"'
        ' android:height="196dp" android:viewportWidth="160" android:viewportHeight="196">'
    )
    (out / f"{name}.xml").write_text("\n".join([head, *convert(tree, clips), "</vector>"]) + "\n")
    count += 1
print(count, "stamps")
