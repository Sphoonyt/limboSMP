#!/usr/bin/env python3
"""
Generates the HUD art + font:  python3 tools/gen_hud.py
  Two XP-style cooldown bars drawn over the hunger bar (action bar text), plus the tab-list wisp.
  Keep the code points in sync with input/CooldownHud.java.
  If the bars sit a little high or low on your client, change ASCENT / RAISED (bigger = higher).
"""
import json, os
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), "..", "resourcepack", "assets", "limbo")
TEX = os.path.join(ROOT, "textures", "hud")
os.makedirs(os.path.join(TEX, "bar"), exist_ok=True)

W, H, STEPS = 40, 5, 38
ASCENT, RAISED = -18, -8      # RAISED: used while air bubbles (or a mount's health) occupy that row

def bar(level):
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    for x in range(W):
        for y in range(H):
            edge = x in (0, W - 1) or y in (0, H - 1)
            if edge:
                if not (x in (0, W - 1) and y in (0, H - 1)):
                    v = 14
                else:
                    continue
            elif x - 1 < level:
                v = (255, 205, 150)[y - 1]
            else:
                v = (78, 58, 46)[y - 1]
            if not edge and x % 6 == 0:
                v = int(v * 0.72)          # xp-bar style notches
            im.putpixel((x, y), (v, v, v, 255))
    return im

providers = [{"type": "space", "advances": {"\ue150": 101, "\ue152": 41}}]
for i in range(STEPS + 1):
    bar(i).save(os.path.join(TEX, "bar", f"{i:02d}.png"))
    for base, ascent in ((0xE200, ASCENT), (0xE240, RAISED)):
        providers.append({"type": "bitmap", "file": f"limbo:hud/bar/{i:02d}.png", "ascent": ascent, "height": H, "chars": [chr(base + i)]})

# ---- black wisp (tab list: <name> <wisp> <spirit>)
wisp = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
wd = ImageDraw.Draw(wisp)
wd.ellipse([3, 6, 12, 15], fill=(0, 0, 0, 255))
wd.polygon([(4, 9), (11, 9), (9, 4), (10, 0), (7, 3), (6, 6)], fill=(0, 0, 0, 255))
wd.polygon([(11, 9), (14, 11), (12, 14)], fill=(0, 0, 0, 255))
rim = wisp.copy()
for x in range(16):
    for y in range(16):
        if wisp.getpixel((x, y))[3] == 0 and any(0 <= x + dx < 16 and 0 <= y + dy < 16 and wisp.getpixel((x + dx, y + dy))[3] > 0
                                                 for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            rim.putpixel((x, y), (92, 92, 110, 255))
rim.putpixel((6, 11), (120, 120, 140, 255)); rim.putpixel((7, 11), (120, 120, 140, 255))
rim.save(os.path.join(TEX, "wisp.png"))
providers.append({"type": "bitmap", "file": "limbo:hud/wisp.png", "ascent": 8, "height": 9, "chars": ["\ue140"]})

with open(os.path.join(ROOT, "font", "hud.json"), "w") as f:
    json.dump({"providers": providers}, f, indent=2)
