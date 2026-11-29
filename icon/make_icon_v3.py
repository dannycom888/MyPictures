from PIL import Image, ImageDraw, ImageFont, ImageFilter
import numpy as np

S = 1024
C = S // 2
OUT = "/home/hatch/workspace/my-pictures/icon"

# ---------- base icon: petals identical to make_icon.py / v2 ----------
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

# ---------- centre M v3: stripes -> black thin lines -> white glow ----------
# All MASKS are rendered supersampled and downscaled on their own (single
# channel, so no RGB bleed); colour layers are pasted at final resolution.
# (v3 first pass resized a composited RGBA group and LANCZOS bled the black
# RGB of transparent pixels into the glow tail, greying it -- fixed here.)
SS = 4
FONT_PATH = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FSIZE = 196  # same as v2: M size/position unchanged
font_big = ImageFont.truetype(FONT_PATH, FSIZE * SS)

def text_mask_final(stroke_px):
    m = Image.new("L", (S * SS, S * SS), 0)
    dr = ImageDraw.Draw(m)
    dr.text((C * SS, C * SS), "M", font=font_big, anchor="mm", fill=255,
            stroke_width=stroke_px * SS, stroke_fill=255)
    return m.resize((S, S), Image.LANCZOS)

glyph_m = text_mask_final(0)
bbox = glyph_m.getbbox()
x0, y0, x1, y1 = bbox
print("M bbox final:", bbox, "w,h =", x1 - x0, y1 - y0)

BLACK_PX = 4                                # black line ~4px at final size
black_m = text_mask_final(BLACK_PX)         # glyph + 4px ring = black footprint

# --- white glow: blur the (slightly dilated) footprint at final res ---
glow_src = text_mask_final(BLACK_PX + 3)
glow = glow_src.filter(ImageFilter.GaussianBlur(17))   # ~17px radius
ga = np.asarray(glow).astype(np.float32) / 255.0
ga = np.power(ga, 0.65) * 0.92   # brightest hugging the M, decaying outward
glow_m = Image.fromarray((ga * 255).astype("uint8"))

def solid_layer(color, m):
    im = Image.new("RGBA", (S, S), color + (255,))
    im.putalpha(m)
    return im

# NOTE: layers must be combined with alpha_composite, NOT paste(mask):
# paste() multiplies RGB by the mask as well, corrupting straight alpha
# and turning the translucent glow into a grey veil.
group = Image.new("RGBA", (S, S), (0, 0, 0, 0))
# layer 1 (bottom): white glow, soft feathered edge, no hard ring
group = Image.alpha_composite(group, solid_layer((255, 255, 255), glow_m))
# layer 2: black footprint (outer thin ring + underlay so seams read black)
group = Image.alpha_composite(group, solid_layer((0, 0, 0), black_m))

# layer 3: 7 colour stripes, same geometry as v2 (GAP rows uncovered -> black seams)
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
GAP = 7  # final px, same as v2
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
print("master v3 saved")

# ---------- comparison 3: v2 hard white outline / v3 black+glow / v3 desktop ----------
old = Image.open(f"{OUT}/mypictures-icon-1024-v2white.png").convert("RGBA")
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
for x, label in zip(xs, ["v2 硬白描边版", "v3 黑线+白发光版", "v3 桌面大小"]):
    cd.text((x + cell // 2, 520), label, font=lf, anchor="mm", fill=(40, 40, 40))
comp.save(f"{OUT}/icon-compare3.png")
print("compare3 saved")

# ---------- audit helpers ----------
zoom = icon.crop((330, 330, 700, 700)).resize((740, 740), Image.LANCZOS)
zoom.save("/tmp/icon_v3_zoom.png")
print("audit helpers saved")
