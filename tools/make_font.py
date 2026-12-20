#!/usr/bin/env python3
"""Bakes the game's outlined display font as a BMFont atlas (DejaVu Sans Bold)."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

OUT = Path("core/src/main/resources/fonts")
SIZE, STROKE, PAD, WIDTH = 64, 5, 4, 1024
chars = "".join(chr(c) for c in range(32, 127)) + "÷×·—’"
font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", SIZE)
ascent, descent = font.getmetrics()
glyphs, x, y, row = [], PAD, PAD, 0
for ch in chars:
    box = font.getbbox(ch, stroke_width=STROKE)
    w, h = max(box[2] - box[0], 1), max(box[3] - box[1], 1)
    if x + w + PAD > WIDTH:
        x, y, row = PAD, y + row + PAD, 0
    glyphs.append((ch, x, y, w, h, box))
    x, row = x + w + PAD, max(row, h)
height = 1
while height < y + row + PAD:
    height *= 2
image = Image.new("RGBA", (WIDTH, height), (255, 255, 255, 0))
draw = ImageDraw.Draw(image)
lines = []
for ch, gx, gy, w, h, box in glyphs:
    if ch != " ":
        draw.text((gx - box[0], gy - box[1]), ch, font=font, fill=(255, 255, 255, 255),
                  stroke_width=STROKE, stroke_fill=(14, 18, 34, 255))
    lines.append(f"char id={ord(ch)} x={gx} y={gy} width={w} height={h} xoffset={box[0]} yoffset={box[1]} "
                 f"xadvance={round(font.getlength(ch)) + 2} page=0 chnl=15")
OUT.mkdir(parents=True, exist_ok=True)
image.save(OUT / "game.png")
(OUT / "game.fnt").write_text(
    f'info face="DejaVu Sans Bold" size={SIZE} padding=0,0,0,0 spacing=0,0\n'
    f"common lineHeight={ascent + descent + STROKE * 2} base={ascent} scaleW={WIDTH} scaleH={height} pages=1\n"
    f'page id=0 file="game.png"\nchars count={len(lines)}\n' + "\n".join(lines) + "\n")
