#!/usr/bin/env python3
"""Assemble les rendus de ScreenshotTest.planche en une planche JPEG par véhicule.
Usage : python3 tools/planche.py app/build/screenshots/planche docs/captures/v14"""
import sys, os, glob
from PIL import Image, ImageDraw, ImageFont
src, dst = sys.argv[1], sys.argv[2]
os.makedirs(dst, exist_ok=True)
names = {"1_off": "OFF", "2_contact": "contact", "3_jour": "moteur tournant, jour", "4_nuit": "moteur tournant, nuit", "6_extinction": "extinction"}
try:
    font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 20)
except OSError:
    font = ImageFont.load_default()
ids = sorted({os.path.basename(f).split("__")[0] for f in glob.glob(os.path.join(src, "*__*.png"))})
for vid in ids:
    fs = sorted(glob.glob(os.path.join(src, vid + "__*.png")))
    W, H = 640, 288
    cols = 3; rows = (len(fs) + cols - 1) // cols
    sheet = Image.new("RGB", (W * cols, (H + 30) * rows), (12, 12, 14))
    d = ImageDraw.Draw(sheet)
    for i, f in enumerate(fs):
        tag = os.path.basename(f)[len(vid) + 2:-4]
        label = names.get(tag) or ("mode " + tag.split("_", 2)[-1] if tag.startswith("5_mode") else tag)
        im = Image.open(f).convert("RGB").resize((W, H), Image.LANCZOS)
        x, y = (i % cols) * W, (i // cols) * (H + 30)
        sheet.paste(im, (x, y + 30))
        d.text((x + 10, y + 4), label, fill=(230, 230, 230), font=font)
    sheet.save(os.path.join(dst, vid + ".jpg"), quality=82)
    print(vid, len(fs))
