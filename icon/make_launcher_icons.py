"""Generate launcher icon resources from the CURRENT master icon.

Same method as v1.0.0 (see BUILD_REPORT.md):
- adaptive foreground: master scaled to ~78% centered on a 432x432
  transparent canvas (background = white @color/ic_launcher_background)
- legacy icons: master resized per density; round = circle-masked
- render check sheet: adaptive composite under square / circle masks
  plus small sizes, on a light gray background

Run right before packaging; it reads icon/mypictures-icon-1024.png
fresh from disk at run time.
"""
import hashlib
import os

from PIL import Image, ImageDraw

ROOT = "/home/hatch/workspace/my-pictures"
ICON_DIR = os.path.join(ROOT, "icon")
RES = os.path.join(ROOT, "app/src/main/res")
MASTER = os.path.join(ICON_DIR, "mypictures-icon-1024.png")

with open(MASTER, "rb") as f:
    data = f.read()
print("master md5:", hashlib.md5(data).hexdigest(), "bytes:", len(data))
master = Image.open(MASTER).convert("RGBA")
assert master.size == (1024, 1024), master.size

# ---------- adaptive foreground: master at 78% on 432 canvas ----------
FG = 432
scaled = round(FG * 0.7825)  # 338, matches v1.0.0 (alpha bbox 55..376)
fg = Image.new("RGBA", (FG, FG), (0, 0, 0, 0))
m = master.resize((scaled, scaled), Image.LANCZOS)
off = (FG - scaled) // 2
fg.paste(m, (off, off), m)
fg.save(os.path.join(RES, "drawable/ic_launcher_fg.png"))
print("adaptive foreground ->", scaled, "px at offset", off)

# ---------- legacy icons ----------
DENSITIES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}
for folder, size in DENSITIES.items():
    out_dir = os.path.join(RES, folder)
    icon = master.resize((size, size), Image.LANCZOS)
    icon.save(os.path.join(out_dir, "ic_launcher.png"))
    # round: same artwork clipped by the inscribed circle
    mask = Image.new("L", (size * 4, size * 4), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, size * 4, size * 4], fill=255)
    mask = mask.resize((size, size), Image.LANCZOS)
    round_icon = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    round_icon.paste(icon, (0, 0), mask)
    round_icon.save(os.path.join(out_dir, "ic_launcher_round.png"))
print("legacy icons ->", ", ".join(f"{k} {v}px" for k, v in DENSITIES.items()))

# ---------- render check sheet (same layout as v1.0.0) ----------
W, H = 1400, 560
sheet = Image.new("RGB", (W, H), (237, 237, 237))


def adaptive_render(size):
    """White background + foreground, as the launcher composites it."""
    base = Image.new("RGBA", (size, size), (255, 255, 255, 255))
    f = fg.resize((size, size), Image.LANCZOS)
    base.alpha_composite(f)
    return base


def paste_masked(img, mask_kind, x, y, size):
    render = adaptive_render(size)
    mask = Image.new("L", (size * 4, size * 4), 0)
    d = ImageDraw.Draw(mask)
    if mask_kind == "circle":
        d.ellipse([0, 0, size * 4, size * 4], fill=255)
    else:  # squircle-ish rounded square
        d.rounded_rectangle([0, 0, size * 4, size * 4], radius=size, fill=255)
    mask = mask.resize((size, size), Image.LANCZOS)
    sheet.paste(render, (x, y), mask)


paste_masked(None, "square", 20, 30, 500)
paste_masked(None, "circle", 550, 30, 500)
small = adaptive_render(96)
sheet.paste(small, (1180, 90), small)
tiny = adaptive_render(48)
sheet.paste(tiny, (1210, 300), tiny)
sheet.save(os.path.join(ICON_DIR, "icon-render-check.png"))
print("render check -> icon/icon-render-check.png")
