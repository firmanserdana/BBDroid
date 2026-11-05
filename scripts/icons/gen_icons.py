#!/usr/bin/env python3
"""BBDroid icons -> Android vector drawables app/src/main/res/drawable/ic_bb_<name>.xml (white, tinted at use).

Sources, in priority order:
  1. SUBWAY: the "Subway" icon set by Mariusz Ostrowski, CC BY 4.0 (third_party/subway-icons/, see README there).
  2. ICONS: original BBDroid line icons drawn for this project (used where Subway has no match; kept as an alternative set).
Also writes docs/screenshots/icon-set.png (needs ImageMagick `magick`).
No BlackBerry artwork. Run from the repo root:  python3 scripts/icons/gen_icons.py
"""
import pathlib
import re
import subprocess
import xml.etree.ElementTree as ET

STROKE = 1.75
# name -> list of (path, filled?)
ICONS = {
    "phone": [("M6.6,3.5 L9.2,3.5 L10.5,7.8 L8.6,9.4 C9.6,11.6 12.4,14.4 14.6,15.4 L16.2,13.5 L20.5,14.8 L20.5,17.4 "
               "C20.5,19 19.2,20.5 17.6,20.4 C10.4,19.9 4.1,13.6 3.6,6.4 C3.5,4.8 5,3.5 6.6,3.5 Z", False)],
    "search": [("M4.5,10.5 a6,6 0 1,0 12,0 a6,6 0 1,0 -12,0 M15,15 L20.5,20.5", False)],
    "camera": [("M3,7.5 H7 L8.5,5 H15.5 L17,7.5 H21 V19.5 H3 Z M8.5,13 a3.5,3.5 0 1,0 7,0 a3.5,3.5 0 1,0 -7,0", False)],
    "wifi": [("M2.5,9 C7.8,4.3 16.2,4.3 21.5,9 M5.5,12.3 C9.2,9.1 14.8,9.1 18.5,12.3 M8.6,15.6 C10.6,14 13.4,14 15.4,15.6", False),
             ("M10.8,19 a1.2,1.2 0 1,0 2.4,0 a1.2,1.2 0 1,0 -2.4,0 Z", True)],
    "bluetooth": [("M7,7.5 L16.5,16.5 L12,20.8 L12,3.2 L16.5,7.5 L7,16.5", False)],
    "airplane": [("M12,2.8 C12.9,2.8 13.4,3.6 13.4,4.6 L13.4,9.5 L21,14 L21,16 L13.4,13.6 L13.4,18 L15.5,19.6 L15.5,21 "
                  "L12,20 L8.5,21 L8.5,19.6 L10.6,18 L10.6,13.6 L3,16 L3,14 L10.6,9.5 L10.6,4.6 C10.6,3.6 11.1,2.8 12,2.8 Z", False)],
    "flashlight": [("M7,3 H17 V7 L14.5,11 V21 H9.5 V11 L7,7 Z M7,7 H17 M12,14 V16.5", False)],
    "rotate": [("M19.5,12 A7.5,7.5 0 1,1 16.8,6.2 M17.5,2.5 V6.8 H13.2", False)],
    "dnd": [("M3.5,12 a8.5,8.5 0 1,0 17,0 a8.5,8.5 0 1,0 -17,0 M8,12 H16", False)],
    "volume": [("M4,9.5 H7.5 L12,5.5 V18.5 L7.5,14.5 H4 Z M15.5,9 C16.8,10.6 16.8,13.4 15.5,15 M18.3,6.5 C21,9.8 21,14.2 18.3,17.5", False)],
    "settings": [("M4,7 H13 M17,7 H20 M4,12 H7 M11,12 H20 M4,17 H15 M19,17 H20 "
                  "M13,7 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0 M7,12 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0 M15,17 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0", False)],
    "brightness": [("M8.5,12 a3.5,3.5 0 1,0 7,0 a3.5,3.5 0 1,0 -7,0 M12,2.5 V5 M12,19 V21.5 M2.5,12 H5 M19,12 H21.5 "
                    "M5.3,5.3 L7.1,7.1 M16.9,16.9 L18.7,18.7 M5.3,18.7 L7.1,16.9 M16.9,7.1 L18.7,5.3", False)],
    "close": [("M6,6 L18,18 M18,6 L6,18", False)],
    "left": [("M14.5,5.5 L8,12 L14.5,18.5", False)],
    "right": [("M9.5,5.5 L16,12 L9.5,18.5", False)],
    "add": [("M12,5 V19 M5,12 H19", False)],
    "done": [("M4.5,12.5 L9.5,17.5 L19.5,6.5", False)],
    "reply": [("M10,5 L3.5,11 L10,17 M3.5,11 H14 C18,11 20.5,13.5 20.5,19", False)],
    "send": [("M3.5,4.5 L20.5,12 L3.5,19.5 L6.5,12 Z M6.5,12 H12", False)],
    "mark_read": [("M3.5,10 L12,4 L20.5,10 V20 H3.5 Z M3.5,10 L12,15.5 L20.5,10", False)],
    "mail": [("M3.5,6 H20.5 V18 H3.5 Z M3.5,6 L12,13 L20.5,6", False)],
    "delete": [("M4,6.5 H20 M9.5,6.5 V4 H14.5 V6.5 M6,6.5 L7,20.5 H17 L18,6.5 M10,10.5 V17 M14,10.5 V17", False)],
    "overflow": [("M2.8,12 a2.2,2.2 0 1,0 4.4,0 a2.2,2.2 0 1,0 -4.4,0 Z M9.8,12 a2.2,2.2 0 1,0 4.4,0 a2.2,2.2 0 1,0 -4.4,0 Z "
                  "M16.8,12 a2.2,2.2 0 1,0 4.4,0 a2.2,2.2 0 1,0 -4.4,0 Z", True)],
    "message": [("M4,5 H20 V16 H10 L5.5,20 V16 H4 Z", False)],
    "hub": [("M3.5,13 L6,4.5 H18 L20.5,13 V19.5 H3.5 Z M3.5,13 H8.5 L10,15.5 H14 L15.5,13 H20.5", False)],
    "other": [("M6,17 V11 C6,7.6 8.7,5 12,5 C15.3,5 18,7.6 18,11 V17 L19.5,18.5 H4.5 Z M10,21 H14", False)],
    "contact": [("M8,8 a4,4 0 1,0 8,0 a4,4 0 1,0 -8,0 M4.5,20.5 C4.5,16.5 7.8,14 12,14 C16.2,14 19.5,16.5 19.5,20.5", False)],
    "web": [("M3,12 a9,9 0 1,0 18,0 a9,9 0 1,0 -18,0 M3,12 H21 M12,3 C9.5,5.5 9.5,18.5 12,21 M12,3 C14.5,5.5 14.5,18.5 12,21", False)],
    "widget": [("M3.5,3.5 H10.5 V10.5 H3.5 Z M13.5,3.5 H20.5 V10.5 H13.5 Z M3.5,13.5 H20.5 V20.5 H3.5 Z", False)],
    "palette": [("M12,3.5 C7.3,3.5 3.5,7.3 3.5,12 C3.5,16.7 7.3,20.5 12,20.5 C13.2,20.5 13.8,19.6 13.3,18.6 C12.7,17.4 13.5,16 14.9,16 "
                 "H16.5 C18.7,16 20.5,14.2 20.5,12 C20.5,7.3 16.7,3.5 12,3.5 Z", False),
                ("M7.2,11 a1.2,1.2 0 1,0 2.4,0 a1.2,1.2 0 1,0 -2.4,0 Z M10.8,7.4 a1.2,1.2 0 1,0 2.4,0 a1.2,1.2 0 1,0 -2.4,0 Z "
                 "M14.6,10 a1.2,1.2 0 1,0 2.4,0 a1.2,1.2 0 1,0 -2.4,0 Z", True)],
}

# BBDroid name -> Subway SVG file (third_party/subway-icons/svg/)
SUBWAY = {
    "phone": "call", "search": "search", "camera": "camera", "wifi": "netwark", "bluetooth": "bluetooth",
    "airplane": "airplane-mode", "flashlight": "power", "rotate": "redo-icon", "dnd": "subtraction", "volume": "sound",
    "settings": "settong", "brightness": "brightest", "close": "multiply-1", "left": "left-arrow", "right": "right-arrow",
    "add": "add-1", "done": "tick", "mark_read": "tick", "reply": "reply", "send": "mail-icon", "mail": "massage",
    "hub": "massage-1", "delete": "delete", "message": "sms", "other": "bell", "contact": "admin", "web": "world",
    "widget": "four-box", "palette": "brush",
}
SVG_NS = "{http://www.w3.org/2000/svg}"


def svg_to_paths(svg_file):
    """Returns (viewport_w, viewport_h, [pathData]) for simple Illustrator SVGs (path/polygon/polyline/rect/circle)."""
    tree = ET.parse(svg_file)
    vb = [float(v) for v in tree.getroot().get("viewBox").split()]
    out = []
    for el in tree.iter():
        tag = el.tag.replace(SVG_NS, "")
        if el.get("transform"):
            raise ValueError(f"{svg_file}: transforms not supported")
        if tag == "path":
            out.append(" ".join(el.get("d").split()))
        elif tag in ("polygon", "polyline"):
            nums = re.findall(r"-?[\d.]+(?:e-?\d+)?", el.get("points"))
            pts = [f"{nums[i]},{nums[i + 1]}" for i in range(0, len(nums), 2)]
            out.append("M" + " L".join(pts) + (" Z" if tag == "polygon" else ""))
        elif tag == "rect":
            x, y = float(el.get("x", 0)), float(el.get("y", 0))
            w, h = float(el.get("width")), float(el.get("height"))
            out.append(f"M{x},{y} H{x + w} V{y + h} H{x} Z")
        elif tag == "circle":
            cx, cy, r = (float(el.get(k)) for k in ("cx", "cy", "r"))
            out.append(f"M{cx - r},{cy} a{r},{r} 0 1,0 {2 * r},0 a{r},{r} 0 1,0 {-2 * r},0 Z")
    return vb[2], vb[3], out


root = pathlib.Path(__file__).resolve().parents[2]
subway_dir = root / "third_party/subway-icons/svg"
res = root / "app/src/main/res/drawable"
res.mkdir(parents=True, exist_ok=True)
previews = []

for name in sorted(set(ICONS) | set(SUBWAY)):
    if name in SUBWAY:
        src = subway_dir / f"{SUBWAY[name]}.svg"
        vw, vh, paths = svg_to_paths(src)
        header = (f"<!-- \"{SUBWAY[name]}\" from the Subway icon set by Mariusz Ostrowski (github.com/pixle/subway),\n"
                  "     CC BY 4.0 (creativecommons.org/licenses/by/4.0). Converted to VectorDrawable; see third_party/subway-icons. -->")
        body = [f'    <path android:fillColor="#FFFFFFFF" android:pathData="{d}" />' for d in paths]
        previews.append(src)
    else:
        vw = vh = 24
        header = "<!-- Original BBDroid artwork, generated by scripts/icons/gen_icons.py. -->"
        body, svg_paths = [], []
        for d, filled in ICONS[name]:
            if filled:
                body.append(f'    <path android:fillColor="#FFFFFFFF" android:pathData="{d}" />')
                svg_paths.append(f'<path fill="#000" d="{d}"/>')
            else:
                body.append(
                    f'    <path android:strokeColor="#FFFFFFFF" android:strokeWidth="{STROKE}" android:strokeLineCap="round"\n'
                    f'        android:strokeLineJoin="round" android:fillColor="#00000000" android:pathData="{d}" />')
                svg_paths.append(f'<path fill="none" stroke="#000" stroke-width="{STROKE}" stroke-linecap="round" '
                                 f'stroke-linejoin="round" d="{d}"/>')
        tmp = root / "build/icons" / f"{name}.svg"
        tmp.parent.mkdir(parents=True, exist_ok=True)
        tmp.write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24">{"".join(svg_paths)}</svg>')
        if name == "overflow":
            previews.append(tmp)
    (res / f"ic_bb_{name}.xml").write_text(
        f'<?xml version="1.0" encoding="utf-8"?>\n{header}\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        f'    android:width="24dp" android:height="24dp" android:viewportWidth="{vw:g}" android:viewportHeight="{vh:g}">\n'
        + "\n".join(body) + "\n</vector>\n")

# Preview sheet of the icons the app actually uses.
try:
    tiles = []
    out_dir = root / "build/icons/png"
    out_dir.mkdir(parents=True, exist_ok=True)
    for src in previews:
        png = out_dir / (src.stem + ".png")
        subprocess.run(["magick", "-background", "none", "-density", "40" if src.parent == subway_dir else "600", str(src), "-resize", "64x64",
                        "-fill", "#EAEAEA", "-colorize", "100", "-background", "#0C0D0F", "-flatten", str(png)], check=True)
        tiles.append(str(png))
    subprocess.run(["magick", "montage", *tiles, "-background", "#0C0D0F", "-tile", "10x", "-geometry", "64x64+14+14",
                    str(root / "docs/screenshots/icon-set.png")], check=True)
except FileNotFoundError:
    print("ImageMagick not found; skipped preview sheet")

print(f"{len(set(ICONS) | set(SUBWAY))} icons written ({len(SUBWAY)} from Subway)")
