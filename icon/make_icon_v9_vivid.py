"""Vivid petals (v1.0.6): the A4 pipeline (make_icon_v8_a4.py) with ONLY
the 8 petal base colours changed — their HSV saturation is raised
(S' = S + (1-S)*0.6, capped at 0.96; see boost_saturation) because the
user compared photos side by side and our petals looked pastel next to
the original QuickPic icon. Petal alpha/overlap, the M (7 stripes,
1.35px black lines, 5.5px white grid, A2 glow) — everything else is
byte-for-byte the A4 recipe. Output overwrites the master
(mypictures-icon-1024.png) and keeps a copy as mypictures-icon-A5-vivid.png.
"""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import colorsys
import numpy as np
from scipy import ndimage

S = 1024
C = S // 2
OUT = "/home/hatch/workspace/my-pictures/icon"

# ---------- base icon: identical to v4/v5/v6 ----------
icon = Image.new("RGBA", (S, S), (0, 0, 0, 0))
d = ImageDraw.Draw(icon)
d.rounded_rectangle([24, 24, S - 24, S - 24], radius=235, fill=(255, 255, 255, 255))

def boost_saturation(rgb, gain=0.6, cap=0.96):
    """v1.0.6 vivid petals: raise HSV saturation S' = S + (1-S)*gain
    (capped), hue and value unchanged. The old base colours measured
    S = 0.47-0.89 (purple/pink/blue quite pastel); after the boost all
    eight sit at S = 0.79-0.96, like the original QuickPic icon."""
    h, s, v = colorsys.rgb_to_hsv(*(c / 255.0 for c in rgb))
    s2 = min(cap, s + (1.0 - s) * gain)
    r, g, b = colorsys.hsv_to_rgb(h, s2, v)
    return tuple(int(round(c * 255)) for c in (r, g, b))


_petal_base = [
    (0,   (246, 139, 31)),
    (45,  (255, 210, 31)),
    (90,  (142, 221, 31)),
    (135, (20, 184, 166)),
    (180, (74, 125, 221)),
    (225, (142, 107, 200)),
    (270, (212, 103, 168)),
    (315, (238, 83, 79)),
]
petals = []
for _ang, _col in _petal_base:
    _new = boost_saturation(_col)
    _s_old = colorsys.rgb_to_hsv(*(_c / 255.0 for _c in _col))[1]
    _s_new = colorsys.rgb_to_hsv(*(_c / 255.0 for _c in _new))[1]
    print(f"petal {_ang:3d}: {_col} S={_s_old:.2f} -> {_new} S={_s_new:.2f}")
    petals.append((_ang, _new))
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

# ---------- rounded glyph at supersample: identical to v4/v5/v6 ----------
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

R_SS = 11 * SS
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

def solid_layer(color, m):
    im = Image.new("RGBA", (S, S), color + (255,))
    im.putalpha(m)
    return im

# ---------- A4 parameters ----------
TB = 1.35   # black line thickness, final px (unchanged from A3)
TW = 5.5    # white grid line thickness, final px (A3: 2.0) — sized for an obvious grid
TB_SS = TB * SS
TW_SS = TW * SS

# glyph bbox on the SS grid
ys_ss, xs_ss = np.where(rounded_ss)
gy0, gy1 = ys_ss.min(), ys_ss.max() + 1
gx0, gx1 = xs_ss.min(), xs_ss.max() + 1
print("glyph bbox SS:", gx0, gy0, gx1, gy1)

H_SS = S * SS
yy = np.arange(H_SS, dtype=np.float32)[:, None] * np.ones((1, H_SS), dtype=np.float32)

band_h_ss = (gy1 - gy0) / NB
zone_ss = TB_SS + TW_SS  # separator zone height (black + white)

stripe_masks = []
black_sep = np.zeros((H_SS, H_SS), dtype=bool)
white_sep = np.zeros((H_SS, H_SS), dtype=bool)
for i in range(NB):
    b_top = gy0 + i * band_h_ss
    b_bot = gy0 + (i + 1) * band_h_ss
    top_cut = b_top + (zone_ss / 2 if i > 0 else 0)          # upper half-zone belongs to band above's separator
    bot_cut = b_bot - (zone_ss / 2 if i < NB - 1 else 0)
    stripe_masks.append(rounded_ss & (yy >= top_cut) & (yy < bot_cut))
    if i < NB - 1:
        zc = b_bot  # boundary centre
        black_sep |= rounded_ss & (yy >= zc - zone_ss / 2) & (yy < zc - zone_ss / 2 + TB_SS)
        white_sep |= rounded_ss & (yy >= zc - zone_ss / 2 + TB_SS) & (yy < zc + zone_ss / 2)

black_ring_m = to_final(dilate_disk(rounded_ss, TB_SS))            # glyph + thin black ring
white_ring_m = to_final(dilate_disk(rounded_ss, TB_SS + TW_SS))    # glyph + black + white ring

# ---------- glow: A2 recipe, unchanged ----------
glow_src = to_final(dilate_disk(rounded_ss, (2 + 14) * SS))
glow = glow_src.filter(ImageFilter.GaussianBlur(34))
ga = np.asarray(glow).astype(np.float32) / 255.0
ga = np.clip(np.power(ga, 0.55) * 1.00, 0, 1)
glow_m = Image.fromarray((ga * 255).astype("uint8"))

# ---------- composite ----------
group = Image.new("RGBA", (S, S), (0, 0, 0, 0))
group = Image.alpha_composite(group, solid_layer((255, 255, 255), glow_m))       # A2 glow
group = Image.alpha_composite(group, solid_layer((255, 255, 255), white_ring_m)) # white grid ring (outer)
group = Image.alpha_composite(group, solid_layer((0, 0, 0), black_ring_m))       # thin black ring + underlay
group = Image.alpha_composite(group, solid_layer((255, 255, 255), to_final(white_sep)))  # white separator lines
group = Image.alpha_composite(group, solid_layer((0, 0, 0), to_final(black_sep)))        # black separator lines
for col, m_ss in zip(stripe_cols, stripe_masks):
    group = Image.alpha_composite(group, solid_layer(col, to_final(m_ss)))

iconNew = Image.alpha_composite(BASE_ICON.copy(), group)
iconNew.save(f"{OUT}/mypictures-icon-A5-vivid.png")
iconNew.save(f"{OUT}/mypictures-icon-1024.png")  # new master
print("vivid icon saved (A5 copy + master)")

# ---------- comparison 9: original QuickPic / old A4 / vivid ----------
ref = Image.open(f"{OUT}/icon-compare.png").convert("RGB").crop((40, 40, 460, 460))
vA4 = Image.open(f"{OUT}/mypictures-icon-A4-bigwhite.png").convert("RGBA")
W, H = 1500, 620
comp = Image.new("RGB", (W, H), (255, 255, 255))
cell = 420
xs = [40, 540, 1040]
comp.paste(ref.resize((cell, cell), Image.LANCZOS), (xs[0], 40))
bigA4 = vA4.resize((cell, cell), Image.LANCZOS)
comp.paste(bigA4, (xs[1], 40), bigA4)
bigNew = iconNew.resize((cell, cell), Image.LANCZOS)
comp.paste(bigNew, (xs[2], 40), bigNew)
try:
    lf = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc", 40)
except Exception:
    lf = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSerifCJK-Bold.ttc", 40)
cd = ImageDraw.Draw(comp)
for x, label in zip(xs, ["原图 QuickPic", "旧 A4", "新版 花瓣更鲜艳"]):
    cd.text((x + cell // 2, 520), label, font=lf, anchor="mm", fill=(40, 40, 40))
comp.save(f"{OUT}/icon-compare9.png")
print("compare9 saved")

# audit helpers
iconNew.crop((300, 300, 730, 730)).resize((860, 860), Image.LANCZOS).save("/tmp/icon_vivid_zoom.png")
iconNew.resize((96, 96), Image.LANCZOS).resize((480, 480), Image.NEAREST).save("/tmp/icon_vivid_96pix.png")
print("audit helpers saved")
