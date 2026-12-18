#!/usr/bin/env python3
"""Draws our own synthetic test images for the LLM bench and server tests.

No real photos (and never student photos) go to the Gemini free tier during development
(DECISIONS D-018). These are simple illustrations of everyday objects; replace or add real photos
you took yourself in this folder if you want a harder test.

Usage: python3 tools/test-images/make_test_images.py   (needs Pillow)
"""
import math
import os

from PIL import Image, ImageDraw

OUT = os.path.dirname(os.path.abspath(__file__))
W, H = 640, 640


def fan(path):
    img = Image.new("RGB", (W, H), (226, 222, 214))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 520, W, H], fill=(150, 120, 90))  # table
    d.ellipse([220, 470, 420, 540], fill=(60, 60, 64))  # base
    d.rectangle([305, 330, 335, 500], fill=(70, 70, 74))  # stand
    d.ellipse([150, 110, 490, 450], outline=(40, 40, 44), width=6)  # guard
    for r in range(40, 170, 32):
        d.ellipse([320 - r, 280 - r, 320 + r, 280 + r], outline=(90, 90, 96), width=2)
    for k in range(3):  # blades
        a = math.radians(90 + k * 120)
        pts = [(320, 280)]
        for t in (-0.35, 0.0, 0.35):
            pts.append((320 + 150 * math.cos(a + t), 280 - 150 * math.sin(a + t)))
        d.polygon(pts, fill=(70, 130, 200))
    d.ellipse([290, 250, 350, 310], fill=(200, 200, 205), outline=(40, 40, 44), width=3)  # hub
    d.rounded_rectangle([350, 300, 430, 360], radius=12, fill=(110, 110, 118))  # motor housing
    d.rectangle([250, 495, 290, 510], fill=(200, 40, 40))  # switch
    img.save(path, "JPEG", quality=85)


def bulb(path):
    img = Image.new("RGB", (W, H), (30, 32, 40))
    d = ImageDraw.Draw(img)
    d.ellipse([190, 80, 450, 360], fill=(250, 240, 190), outline=(230, 220, 160), width=4)  # glass
    d.line([(290, 340), (300, 220)], fill=(120, 120, 120), width=4)  # wires
    d.line([(350, 340), (340, 220)], fill=(120, 120, 120), width=4)
    zig = [(300, 220)] + [(305 + i * 7, 205 if i % 2 else 225) for i in range(1, 6)] + [(340, 220)]
    d.line(zig, fill=(255, 140, 20), width=4)  # filament
    d.rectangle([260, 360, 380, 460], fill=(170, 170, 175))  # screw base
    for y in range(370, 460, 18):
        d.line([(260, y), (380, y + 8)], fill=(120, 120, 125), width=4)
    d.ellipse([295, 455, 345, 490], fill=(60, 60, 60))  # contact
    img.save(path, "JPEG", quality=85)


def page(path):
    img = Image.new("RGB", (W, int(H * 1.3)), (250, 248, 240))
    d = ImageDraw.Draw(img)
    lines = [
        "Chapter 15: Light",
        "",
        "Light travels in a straight line.",
        "A plane mirror forms an image that is",
        "erect and of the same size as the object.",
        "The image is laterally inverted.",
        "Spherical mirrors can be concave or convex.",
        "A convex lens converges light.",
    ]
    for i, t in enumerate(lines):
        d.text((50, 60 + i * 44), t, fill=(20, 20, 20))
    img.save(path, "JPEG", quality=85)


if __name__ == "__main__":
    fan(os.path.join(OUT, "fan.jpg"))
    bulb(os.path.join(OUT, "bulb.jpg"))
    page(os.path.join(OUT, "page-light.jpg"))
    print("wrote fan.jpg, bulb.jpg, page-light.jpg to", OUT)
