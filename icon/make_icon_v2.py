from PIL import Image, ImageDraw, ImageFont, ImageFilter

S = 1024
C = S // 2
OUT = "/home/hatch/workspace/my-pictures/icon"

# ---------- base icon: petals identical to make_icon.py ----------
icon = Image.new("RGBA", (S, S), (0, 0, 0, 0))
d = ImageDraw.Draw(icon)
d.rounded_rectangle([24, 24, S - 24, S - 24], radius=235, fill=(255, 255, 255, 255))

petals = [
    (0,   (246, 139, 31)),
    (45,  (255, 210, 31)),
    (90,  (142, 221, 31)),
    (135, (20, 184, 166)),
    (180, (74, 125, 221)),
    (225, (142, 107, 200)),
    (270, (212, 103, 168)),
    (315, (238, 83, 79)),
]
petal_layer_all = Image.new("RGBA", (S, S), (0, 0, 0, 0))
for ang, col in petals:
    layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    ld.ellipse([C - 106, C - 190 - 178, C + 106, C - 190 + 178], fill=col + (168,))
    layer = layer.rotate(-ang, resample=Image.BICUBIC, center=(C, C))
    petal_layer_all = Image.alpha_composite(petal_layer_all, layer)
petal_layer_all = petal_layer_all.filter(ImageFilter.GaussianBlur(1.6))

mask = Image.new("L", (S, S), 0)
md = ImageDraw.Draw(mask)
md.rounded_rectangle([24, 24, S - 24, S - 24], radius=235, fill=255)
base = icon.copy()
tmp = Image.new("RGBA", (S, S), (0, 0, 0, 0))
tmp = Image.alpha_composite(tmp, petal_layer_all)
clipped = Image.new("RGBA", (S, S), (0, 0, 0, 0))
clipped.paste(tmp, (0, 0), mask)
icon = Image.alpha_composite(base, clipped)

# ---------- new centre M: horizontal-stripe grid letter ----------
# render glyph mask supersampled for clean edges
SS = 4
FONT_PATH = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FSIZE = 196  # a touch larger than v1's 148: grid letters need body to stay readable
glyph_big = Image.new("L", (S * SS, S * SS), 0)
gd = ImageDraw.Draw(glyph_big)
font_big = ImageFont.truetype(FONT_PATH, FSIZE * SS)
gd.text((C * SS, C * SS), "M", font=font_big, anchor="mm", fill=255)
glyph = glyph_big.resize((S, S), Image.LANCZOS)
bbox = glyph.getbbox()  # (x0, y0, x1, y1)
x0, y0, x1, y1 = bbox
print("M bbox:", bbox, "w,h =", x1 - x0, y1 - y0)

# white silhouette (glyph + outline) underneath
sil_big = Image.new("L", (S * SS, S * SS), 0)
sd = ImageDraw.Draw(sil_big)
sd.text((C * SS, C * SS), "M", font=font_big, anchor="mm", fill=255,
        stroke_width=11 * SS, stroke_fill=255)
sil = sil_big.resize((S, S), Image.LANCZOS)
white_layer = Image.new("RGBA", (S, S), (255, 255, 255, 255))
icon.paste(white_layer, (0, 0), sil)

# stripe layer: 7 horizontal bars, petal rainbow order top->bottom,
# thin gaps between bars (white silhouette shows through as seams)
stripe_cols = [
    (246, 139, 31),   # orange
    (238, 83, 79),    # red
    (255, 210, 31),   # yellow
    (142, 221, 31),   # lime green
    (20, 184, 166),   # teal
    (74, 125, 221),   # blue
    (142, 107, 200),  # purple
]
NB = len(stripe_cols)
GAP = 7
stripe_img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
stripe_mask = Image.new("L", (S, S), 0)
sm = ImageDraw.Draw(stripe_mask)
band_h = (y1 - y0) / NB
for i, col in enumerate(stripe_cols):
    by0 = y0 + i * band_h
    by1 = by0 + band_h - (GAP if i < NB - 1 else 0)
    layer = Image.new("RGBA", (S, S), col + (255,))
    band_mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(band_mask).rectangle([0, by0, S, by1], fill=255)
    stripe_img.paste(layer, (0, 0), band_mask)
    sm.rectangle([0, by0, S, by1], fill=255)
# stripes only inside glyph
final_mask = Image.composite(stripe_mask, Image.new("L", (S, S), 0), glyph)
# use glyph alpha to modulate: multiply masks
import numpy as np
fm = (np.asarray(final_mask).astype(np.float32) * np.asarray(glyph).astype(np.float32) / 255.0)
# final_mask already restricted to band rows; combine with glyph alpha properly:
combined = Image.fromarray(np.minimum(np.asarray(final_mask), np.asarray(glyph)).astype("uint8"))
icon.paste(stripe_img, (0, 0), combined)

icon.save(f"{OUT}/mypictures-icon-1024.png")
print("master v2 saved")

# ---------- comparison 2 ----------
old = Image.open(f"{OUT}/mypictures-icon-1024-v1dark.png").convert("RGBA")
W, H = 1500, 620
comp = Image.new("RGB", (W, H), (255, 255, 255))
cell = 420
xs = [40, 540, 1040]
old_big = old.resize((cell, cell), Image.LANCZOS)
comp.paste(old_big, (xs[0], 40), old_big)
new_big = icon.resize((cell, cell), Image.LANCZOS)
comp.paste(new_big, (xs[1], 40), new_big)
small = icon.resize((96, 96), Image.LANCZOS)
comp.paste(small, (xs[2] + (cell - 96) // 2, 40 + (cell - 96) // 2), small)

try:
    lf = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc", 40)
except Exception:
    lf = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSerifCJK-Bold.ttc", 40)
cd = ImageDraw.Draw(comp)
for x, label in zip(xs, ["现版深色 M", "新栅格彩条 M", "新图标·桌面大小"]):
    cd.text((x + cell // 2, 520), label, font=lf, anchor="mm", fill=(40, 40, 40))
comp.save(f"{OUT}/icon-compare2.png")
print("compare2 saved")
