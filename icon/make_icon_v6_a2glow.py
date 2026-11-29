"""A2: A version (thin black lines) with STRONGER white glow.
Only the glow changes vs make_icon_v5_candidates.py build(line_px=2, gap=3, black):
  v5/A glow: dilate (line+3)px, GaussianBlur 17, alpha = ga^0.65 * 0.92
  A2 glow:   dilate (line+14)px, GaussianBlur 34, alpha = ga^0.55 * 1.00
Everything else (petals, rounded glyph, 7 stripes, black lines, size/pos) identical.
Master is NOT overwritten.
"""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import numpy as np
from scipy import ndimage

S = 1024
C = S // 2
OUT = "/home/hatch/workspace/my-pictures/icon"

# ---------- base icon: identical to v4/v5 ----------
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

# ---------- rounded glyph: identical to v4/v5 ----------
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
MW = x1 - x0
print("M rounded bbox final:", bbox, "w,h =", MW, y1 - y0)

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

def build(line_px, gap, line_color, glow_extra, glow_blur, glow_pow, glow_scale):
    line_ss = dilate_disk(rounded_ss, line_px * SS)
    glow_ss = dilate_disk(rounded_ss, (line_px + glow_extra) * SS)
    line_m = to_final(line_ss)
    glow_src = to_final(glow_ss)
    glow = glow_src.filter(ImageFilter.GaussianBlur(glow_blur))
    ga = np.asarray(glow).astype(np.float32) / 255.0
    ga = np.power(ga, glow_pow) * glow_scale
    ga = np.clip(ga, 0, 1)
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
    return Image.alpha_composite(BASE_ICON.copy(), group), ga

# A reference (v5 glow recipe)
iconA, gaA = build(2, 3, (0, 0, 0), glow_extra=3, glow_blur=17, glow_pow=0.65, glow_scale=0.92)
# A2: stronger glow — wider dilation, bigger blur, higher alpha
iconA2, gaA2 = build(2, 3, (0, 0, 0), glow_extra=14, glow_blur=34, glow_pow=0.55, glow_scale=1.00)
iconA2.save(f"{OUT}/mypictures-icon-A2-glow.png")
print("A2 saved")

# ---------- audit: glow falloff vs base petals ----------
base_arr = np.asarray(BASE_ICON.convert("RGB")).astype(np.float32)
def lum(a):
    return 0.299 * a[..., 0] + 0.587 * a[..., 1] + 0.114 * a[..., 2]
base_lum = lum(base_arr)
ymid = (y0 + y1) // 2
print("sample row y =", ymid, " glyph x-range:", x0, x1)
for name, im, ga in [("A", iconA, gaA), ("A2", iconA2, gaA2)]:
    arr = lum(np.asarray(im.convert("RGB")).astype(np.float32))
    # glow alpha extent: max distance from glyph bbox where alpha > 0.05
    ys, xs = np.where(ga > 0.05)
    ext_x = max(x0 - xs.min(), xs.max() - x1)
    ext_y = max(y0 - ys.min(), ys.max() - y1)
    print(f"{name}: glow alpha>0.05 extent beyond glyph: x {ext_x}px ({ext_x/MW:.0%} of M width), y {ext_y}px")
    # brightness gain over base at distances left of glyph on centre row
    row = []
    for dist in [3, 10, 20, 30, 45, 60, 80, 100]:
        x = x0 - dist
        row.append(f"+{dist}px:{arr[ymid, x]-base_lum[ymid, x]:+.0f}")
    print(f"{name}: luminance gain left of M (row {ymid}):", " ".join(row))
    # peak glow alpha just outside glyph
    print(f"{name}: glow alpha at 3px left of M: {ga[ymid, x0-3]:.2f}, at 20px: {ga[ymid, x0-20]:.2f}, at 45px: {ga[ymid, x0-45]:.2f}")

# glyph interior identical between A and A2?
a_arr = np.asarray(iconA.convert("RGB")).astype(int)
a2_arr = np.asarray(iconA2.convert("RGB")).astype(int)
interior = glyph_arr > 200
diff = np.abs(a_arr - a2_arr)[interior]
print("glyph interior max channel diff A vs A2:", diff.max(), " mean:", diff.mean().round(3))

# ---------- comparison 6 ----------
vA = Image.open(f"{OUT}/mypictures-icon-A-thinblack.png").convert("RGBA")
W, H = 1500, 620
comp = Image.new("RGB", (W, H), (255, 255, 255))
cell = 420
xs = [40, 540, 1040]
bigA = vA.resize((cell, cell), Image.LANCZOS)
comp.paste(bigA, (xs[0], 40), bigA)
bigA2 = iconA2.resize((cell, cell), Image.LANCZOS)
comp.paste(bigA2, (xs[1], 40), bigA2)
small = iconA2.resize((96, 96), Image.LANCZOS)
comp.paste(small, (xs[2] + (cell - 96) // 2, 40 + (cell - 96) // 2), small)
try:
    lf = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc", 40)
except Exception:
    lf = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSerifCJK-Bold.ttc", 40)
cd = ImageDraw.Draw(comp)
for x, label in zip(xs, ["A 现版", "A2 发光加强版", "A2 桌面大小"]):
    cd.text((x + cell // 2, 520), label, font=lf, anchor="mm", fill=(40, 40, 40))
comp.save(f"{OUT}/icon-compare6.png")
print("compare6 saved")

# audit helpers
iconA2.crop((300, 300, 730, 730)).resize((860, 860), Image.LANCZOS).save("/tmp/icon_A2_zoom.png")
iconA.crop((300, 300, 730, 730)).resize((860, 860), Image.LANCZOS).save("/tmp/icon_A_zoom.png")
iconA2.resize((96, 96), Image.LANCZOS).resize((384, 384), Image.NEAREST).save("/tmp/icon_A2_96pix.png")
print("audit helpers saved")
