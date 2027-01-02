"""Prints every screenshot in a folder as one small JPEG, as text, for the build log."""

import base64
import io
import pathlib
import sys

from PIL import Image

files = sorted(pathlib.Path(sys.argv[1]).glob("*.png"))
across, width, gap = 6, 360, 10
pictures = [Image.open(f).convert("RGB") for f in files]
height = round(width * pictures[0].height / pictures[0].width)
rows = -(-len(files) // across)
sheet = Image.new("RGB", (across * (width + gap), rows * (height + gap)), "white")
for i, picture in enumerate(pictures):
    spot = (i % across * (width + gap), i // across * (height + gap))
    sheet.paste(picture.resize((width, height), Image.LANCZOS), spot)
out = io.BytesIO()
sheet.save(out, "JPEG", quality=80)
text = base64.b64encode(out.getvalue()).decode()
for i in range(0, len(text), 2000):
    print("PIC:" + text[i : i + 2000])

# Full size, for the Play Store listing.
for file in files:
    if file.name.startswith("store-"):
        text = base64.b64encode(file.read_bytes()).decode()
        for i in range(0, len(text), 4000):
            print(f"FULL:{file.stem}:" + text[i : i + 4000])
