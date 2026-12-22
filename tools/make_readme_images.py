#!/usr/bin/env python3
"""Build the README images from phone screenshots (needs Pillow).

Usage: python tools/make_readme_images.py <screenshot_dir>
Expects full-screen captures named home.png, monitor.png, services.png, apps.png
and tools.png (adb exec-out screencap -p > home.png). Writes docs/images/.
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFilter

SRC = sys.argv[1]
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "docs", "images")
BG = (8, 11, 18)


def phone(name, width):
    im = Image.open(os.path.join(SRC, name)).convert("RGB")
    w, h = im.size
    im = im.crop((0, int(h * 0.045), w, h - int(h * 0.024)))  # drop status and gesture bars
    im = im.resize((width, im.height * width // w), Image.LANCZOS)
    box, radius = (0, 0, im.width - 1, im.height - 1), int(width * 0.075)
    mask = Image.new("L", im.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle(box, radius=radius, fill=255)
    out = Image.new("RGBA", im.size, (0, 0, 0, 0))
    out.paste(im, (0, 0), mask)
    ImageDraw.Draw(out).rounded_rectangle(box, radius=radius, outline=(255, 255, 255, 34), width=max(1, width // 260))
    return out


def save(img, name):
    path = os.path.join(OUT, name)
    img.save(path, optimize=True)
    print(f"{name}: {img.width}x{img.height}, {os.path.getsize(path) // 1024} KB")


for shot in ("home.png", "monitor.png", "services.png", "apps.png", "tools.png"):
    save(phone(shot, 400), shot)

W, H = 1600, 900
banner = Image.new("RGBA", (W, H), BG + (255,))
glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
d = ImageDraw.Draw(glow)
d.ellipse((W * 0.22, -H * 0.35, W * 0.78, H * 0.85), fill=(16, 185, 129, 105))
d.ellipse((-W * 0.1, H * 0.35, W * 0.4, H * 1.2), fill=(56, 189, 248, 70))
d.ellipse((W * 0.62, H * 0.45, W * 1.1, H * 1.25), fill=(167, 139, 250, 75))
banner = Image.alpha_composite(banner, glow.filter(ImageFilter.GaussianBlur(130)))
for name, width, angle, (x, y) in (("monitor.png", 330, -7, (230, 150)), ("services.png", 330, 7, (1040, 150)),
                                   ("home.png", 380, 0, (610, 70))):
    p = phone(name, width)
    shadow = Image.new("RGBA", (p.width + 120, p.height + 120), (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle((60, 70, p.width + 60, p.height + 60), radius=40, fill=(0, 0, 0, 190))
    shadow = shadow.filter(ImageFilter.GaussianBlur(28))
    if angle:
        p = p.rotate(angle, resample=Image.BICUBIC, expand=True)
        shadow = shadow.rotate(angle, resample=Image.BICUBIC, expand=True)
    banner.alpha_composite(shadow, (max(0, x - 60), max(0, y - 40)))
    banner.alpha_composite(p, (x, y))
save(banner.convert("RGB"), "banner.png")
