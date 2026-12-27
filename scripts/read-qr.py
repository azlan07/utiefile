#!/usr/bin/env python3
"""Reads the codes that QrCodeTest wrote to a folder with a real reader. Needs: pip install zxing-cpp pillow numpy"""
import pathlib, sys
import zxingcpp
from PIL import Image

wrong = 0
files = sorted(pathlib.Path(sys.argv[1]).glob("*.txt"), key=lambda p: int(p.stem))
for file in files:
    text, *rows = file.read_text().split("\n")
    picture = Image.new("L", (len(rows) + 8, len(rows) + 8), 255)
    for y, row in enumerate(rows):
        for x, cell in enumerate(row):
            if cell == "1":
                picture.putpixel((x + 4, y + 4), 0)
    found = zxingcpp.read_barcodes(picture.resize((picture.width * 4, picture.height * 4), 0))
    if [f.text for f in found] != [text]:
        wrong += 1
        print("cannot read", file.name, [f.text for f in found])
print(f"{len(files) - wrong} of {len(files)} read")
sys.exit(wrong > 0 or not files)
