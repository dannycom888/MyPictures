from PIL import Image, ImageDraw, ImageFont, ImageFilter
import numpy as np
from scipy import ndimage

S = 1024
C = S // 2
OUT = "/home/hatch/workspace/my-pictures/icon"

# ---------- base icon: petals identical to make_icon.py / v2 / v3 ----------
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

# ---------- centre M v4: ROUNDED glyph, then stripes -> black lines -> glow ----------
# Rounding is done morphologically at supersampled resolution with exact
# Euclidean-disk opening (rounds convex corners) + closing (rounds concave
# corners: V-valley shoulders / inner notches), radius R_FINAL px.
SS = 4
FONT_PATH = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FSIZE = 196  # same as v2/v3: M size/position unchanged
font_big = ImageFont.truetype(FONT_PATH, FSIZE * SS)

def raw_glyph_ss():
    m = Image.new("L", (S * SS, S * SS), 0)
    dr = ImageDraw.Draw(m)
    dr.text((C * SS, C * SS), "M", font=font_big, anchor="mm", fill=255)
    return np.asarray(m) > 127

def erode_disk(shape, r):
    # keep pixels whose distance to background exceeds r
    return ndimage.distance_transform_edt(shape) > r

def dilate_disk(shape, r):
    return shape | (ndimage.distance_transform_edt(~shape) <= r)

R_FINAL = 11                      # corner radius at final 1024 size
R_SS = R_FINAL * SS
g = raw_glyph_ss()
g = dilate_disk(erode_disk(g, R_SS), R_SS)   # opening: round outer corners
g = erode_disk(dilate_disk(g, R_SS), R_SS)   # closing: round inner corners
rounded_ss = g

BLACK_PX = 4
black_ss = dilate_disk(rounded_ss, BLACK_PX * SS)          # glyph + 4px ring
glow_ss = dilate_disk(rounded_ss, (BLACK_PX + 3) * SS)     # v3 used +3px

def to_final(mask_bool):
    im = Image.fromarray((mask_bool.astype("uint8")) * 255)
    return im.resize((S, S), Image.LANCZOS)

glyph_m = to_final(rounded_ss)
black_m = to_final(black_ss)
glow_src = to_final(glow_ss)

bbox = glyph_m.getbbox()
x0, y0, x1, y1 = bbox
print("M rounded bbox final:", bbox, "w,h =", x1 - x0, y1 - y0)

# --- white glow: same recipe as v3 ---
glow = glow_src.filter(ImageFilter.GaussianBlur(17))
ga = np.asarray(glow).astype(np.float32) / 255.0
ga = np.power(ga, 0.65) * 0.92
glow_m = Image.fromarray((ga * 255).astype("uint8"))

def solid_layer(color, m):
    im = Image.new("RGBA", (S, S), color + (255,))
    im.putalpha(m)
    return im

group = Image.new("RGBA", (S, S), (0, 0, 0, 0))
group = Image.alpha_composite(group, solid_layer((255, 255, 255), glow_m))
group = Image.alpha_composite(group, solid_layer((0, 0, 0), black_m))

# layer 3: 7 colour stripes, same geometry as v2/v3 (GAP rows -> black seams);
# stripes are clipped by the ROUNDED glyph, so stripe ends follow the round contour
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
band_h = (y1 - y0) / NB
glyph_arr = np.asarray(glyph_m)
for i, col in enumerate(stripe_cols):
    by0 = int(y0 + i * band_h)
    by1 = int(by0 + band_h - (GAP if i < NB - 1 else 0))
    band = np.zeros((S, S), dtype="uint8")
    band[by0:by1, :] = 255
    band_mask = Image.fromarray(np.minimum(band, glyph_arr).astype("uint8"))
    group = Image.alpha_composite(group, solid_layer(col, band_mask))

icon = Image.alpha_composite(icon, group)
icon.save(f"{OUT}/mypictures-icon-1024.png")
print("master v4 saved")

# ---------- comparison 4: v3 sharp / v4 rounded / v4 desktop ----------
old = Image.open(f"{OUT}/mypictures-icon-1024-v3sharp.png").convert("RGBA")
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
for x, label in zip(xs, ["v3 尖角版", "v4 圆润版", "v4 桌面大小"]):
    cd.text((x + cell // 2, 520), label, font=lf, anchor="mm", fill=(40, 40, 40))
comp.save(f"{OUT}/icon-compare4.png")
print("compare4 saved")

# ---------- audit helpers ----------
zoom = icon.crop((330, 330, 700, 700)).resize((740, 740), Image.LANCZOS)
zoom.save("/tmp/icon_v4_zoom.png")
old_zoom = old.crop((330, 330, 700, 700)).resize((740, 740), Image.LANCZOS)
old_zoom.save("/tmp/icon_v3_zoom.png")
print("audit helpers saved")
