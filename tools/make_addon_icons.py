#!/usr/bin/env python3
"""Draws the 300x300 icons of the Microsoft Store tip add-ons into packaging/msstore-addons/.

Original artwork: no third-party logo may appear in a Store add-on.
"""
from pathlib import Path
from PIL import Image, ImageDraw

OUT = Path(__file__).resolve().parent.parent / "packaging/msstore-addons"
S = 4  # drawn four times too big, then reduced, for smooth edges
N = 300 * S
NAVY, GOLD, CREAM = (20, 26, 52), (255, 200, 60), (250, 240, 220)


def canvas():
    image = Image.new("RGBA", (N, N), NAVY + (255,))
    d = ImageDraw.Draw(image)
    d.rounded_rectangle((10 * S, 10 * S, N - 10 * S, N - 10 * S), 46 * S, outline=GOLD, width=6 * S)
    return image, d


def box(d, x0, y0, x1, y1, radius, fill):
    d.rounded_rectangle((x0 * S, y0 * S, x1 * S, y1 * S), radius * S, fill=fill)


def coffee():
    image, d = canvas()
    # steam
    for x in (115, 150, 185):
        d.arc(((x - 14) * S, 38 * S, (x + 14) * S, 78 * S), 90, 270, fill=CREAM, width=7 * S)
        d.arc(((x - 14) * S, 78 * S, (x + 14) * S, 118 * S), 270, 90, fill=CREAM, width=7 * S)
    # handle, cup, coffee, saucer
    d.ellipse((196 * S, 138 * S, 246 * S, 198 * S), outline=CREAM, width=12 * S)
    d.pieslice((64 * S, 100 * S, 216 * S, 250 * S), 0, 180, fill=CREAM)
    box(d, 64, 140, 216, 175, 0, CREAM)
    d.ellipse((72 * S, 128 * S, 208 * S, 154 * S), fill=(110, 66, 38))
    box(d, 40, 238, 240, 258, 10, GOLD)
    return image


def lunch():
    image, d = canvas()
    d.pieslice((62 * S, 70 * S, 238 * S, 210 * S), 180, 360, fill=(232, 150, 60))
    for x, y in ((115, 100), (150, 90), (185, 100), (135, 120), (170, 118)):
        d.ellipse((x * S, y * S, (x + 9) * S, (y + 5) * S), fill=CREAM)
    box(d, 58, 142, 242, 160, 9, (96, 190, 90))
    box(d, 66, 160, 234, 186, 12, (120, 66, 40))
    box(d, 58, 186, 242, 202, 8, (255, 214, 120))
    box(d, 66, 202, 234, 232, 14, (232, 150, 60))
    return image


def dinner():
    image, d = canvas()
    d.ellipse((72 * S, 62 * S, 228 * S, 218 * S), fill=CREAM)
    d.ellipse((96 * S, 86 * S, 204 * S, 194 * S), outline=(200, 190, 170), width=4 * S)
    d.ellipse((126 * S, 116 * S, 174 * S, 164 * S), fill=GOLD)
    # fork
    for x in (36, 48, 60):
        box(d, x, 82, x + 6, 130, 3, CREAM)
    box(d, 36, 120, 66, 140, 10, CREAM)
    box(d, 47, 134, 55, 238, 4, CREAM)
    # knife
    d.polygon([(244 * S, 82 * S), (262 * S, 96 * S), (262 * S, 160 * S), (244 * S, 160 * S)], fill=CREAM)
    box(d, 244, 156, 262, 238, 6, CREAM)
    return image


if __name__ == "__main__":
    OUT.mkdir(exist_ok=True)
    for name, draw in (("coffee", coffee), ("lunch", lunch), ("dinner", dinner)):
        draw().resize((300, 300), Image.LANCZOS).save(OUT / f"tip-{name}.png")
        print("tip-" + name + ".png")
