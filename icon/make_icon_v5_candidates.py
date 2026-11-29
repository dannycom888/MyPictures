"""Candidates A/B for the M line style, built on the exact v4 pipeline.
Only ONE variable changes per candidate; master is NOT overwritten.
A: black lines halved (ring 4->2px, seam gap 7->3px), colour stays black.
B: line colour -> deep navy #10275E, thickness unchanged (ring 4px, gap 7px).
Everything else (petals, rounded glyph, stripes, glow, size/position) = v4.
"""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import numpy as np
from scipy import ndimage

S = 1024
C = S // 2
OUT = "/home/hatch/workspace/my-pictures/icon"

# ---------- base icon: identical to v4 ----------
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
BASE_ICON = Image.alpha_composite(base, clipped)

# ---------- rounded glyph: identical to v4 ----------
SS = 4
FONT_PATH = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FSIZE = 196
font_big = ImageFont.truetype(FONT_PATH, FSIZE * SS)

def raw_glyph_ss():
    m = Image.new("L", (S * SS, S * SS), 0)
    dr = ImageDraw.Draw(m)
    dr.text((C * SS, C * SS), "M", font=font_big, anchor="mm", fill=255)
    return np.asarray(m) > 127

def erode_disk(shape, r):
    return ndimage.distance_transform_edt(shape) > r

def dilate_disk(shape, r):
    return shape | (ndimage.distance_transform_edt(~shape) <= r)

R_FINAL = 11
R_SS = R_FINAL * SS
g = raw_glyph_ss()
g = dilate_disk(erode_disk(g, R_SS), R_SS)
g = erode_disk(dilate_disk(g, R_SS), R_SS)
rounded_ss = g

def to_final(mask_bool):
    im = Image.fromarray((mask_bool.astype("uint8")) * 255)
    return im.resize((S, S), Image.LANCZOS)

glyph_m = to_final(rounded_ss)
bbox = glyph_m.getbbox()
x0, y0, x1, y1 = bbox
print("M rounded bbox final:", bbox, "w,h =", x1 - x0, y1 - y0)

stripe_cols = [
    (246, 139, 31), (238, 83, 79), (255, 210, 31), (142, 221, 31),
    (20, 184, 166), (74, 125, 221), (142, 107, 200),
]
NB = len(stripe_cols)
glyph_arr = np.asarray(glyph_m)

def solid_layer(color, m):
    im = Image.new("RGBA", (S, S), color + (255,))
    im.putalpha(m)
    return im

def build(line_px, gap, line_color):
    line_ss = dilate_disk(rounded_ss, line_px * SS)
    glow_ss = dilate_disk(rounded_ss, (line_px + 3) * SS)  # v3/v4 recipe
    line_m = to_final(line_ss)
    glow_src = to_final(glow_ss)
    glow = glow_src.filter(ImageFilter.GaussianBlur(17))
    ga = np.asarray(glow).astype(np.float32) / 255.0
    ga = np.power(ga, 0.65) * 0.92
    glow_m = Image.fromarray((ga * 255).astype("uint8"))

    group = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    group = Image.alpha_composite(group, solid_layer((255, 255, 255), glow_m))
    group = Image.alpha_composite(group, solid_layer(line_color, line_m))
    band_h = (y1 - y0) / NB
    for i, col in enumerate(stripe_cols):
        by0 = int(y0 + i * band_h)
        by1 = int(by0 + band_h - (gap if i < NB - 1 else 0))
        band = np.zeros((S, S), dtype="uint8")
        band[by0:by1, :] = 255
        band_mask = Image.fromarray(np.minimum(band, glyph_arr).astype("uint8"))
        group = Image.alpha_composite(group, solid_layer(col, band_mask))
    return Image.alpha_composite(BASE_ICON.copy(), group)

NAVY = (0x10, 0x27, 0x5E)  # #10275E
iconA = build(line_px=2, gap=3, line_color=(0, 0, 0))
iconA.save(f"{OUT}/mypictures-icon-A-thinblack.png")
print("A saved")
iconB = build(line_px=4, gap=7, line_color=NAVY)
iconB.save(f"{OUT}/mypictures-icon-B-navy.png")
print("B saved")

# ---------- comparison 5 ----------
v4 = Image.open(f"{OUT}/mypictures-icon-1024.png").convert("RGBA")
W, H = 1500, 1080
comp = Image.new("RGB", (W, H), (255, 255, 255))
cell = 420
xs = [40, 540, 1040]
for x, im in zip(xs, [v4, iconA, iconB]):
    big = im.resize((cell, cell), Image.LANCZOS)
    comp.paste(big, (x, 30), big)
try:
    lf = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc", 40)
except Exception:
    lf = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSerifCJK-Bold.ttc", 40)
cd = ImageDraw.Draw(comp)
for x, label in zip(xs, ["v4 现版", "A 黑线再细", "B 深蓝线"]):
    cd.text((x + cell // 2, 495), label, font=lf, anchor="mm", fill=(40, 40, 40))
xs2 = [290, 790]
for x, im, label in zip(xs2, [iconA, iconB], ["A 桌面大小", "B 桌面大小"]):
    small = im.resize((96, 96), Image.LANCZOS)
    comp.paste(small, (x + (cell - 96) // 2, 600), small)
    cd.text((x + cell // 2, 745), label, font=lf, anchor="mm", fill=(40, 40, 40))
comp.save(f"{OUT}/icon-compare5.png")
print("compare5 saved")

# audit helpers: centre zooms
for name, im in [("A", iconA), ("B", iconB)]:
    im.crop((330, 330, 700, 700)).resize((740, 740), Image.LANCZOS).save(f"/tmp/icon_{name}_zoom.png")
    im.resize((96, 96), Image.LANCZOS).resize((384, 384), Image.NEAREST).save(f"/tmp/icon_{name}_96pix.png")
print("audit helpers saved")
