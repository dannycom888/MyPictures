from PIL import Image, ImageDraw, ImageFont, ImageFilter

S = 1024
C = S // 2

# ---------- new icon ----------
icon = Image.new("RGBA", (S, S), (0, 0, 0, 0))
d = ImageDraw.Draw(icon)
# white rounded-square base
d.rounded_rectangle([24, 24, S - 24, S - 24], radius=235, fill=(255, 255, 255, 255))

# petals: (clockwise angle from top, color)
petals = [
    (0,   (246, 139, 31)),   # top orange
    (45,  (255, 210, 31)),   # upper-right yellow
    (90,  (142, 221, 31)),   # right lime green
    (135, (20, 184, 166)),   # lower-right teal
    (180, (74, 125, 221)),   # bottom blue
    (225, (142, 107, 200)),  # lower-left purple
    (270, (212, 103, 168)),  # left pink
    (315, (238, 83, 79)),    # upper-left red
]
petal_layer_all = Image.new("RGBA", (S, S), (0, 0, 0, 0))
for ang, col in petals:
    layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    # ellipse petal pointing up: center 190px above centre, semi-major 178, semi-minor 106
    ld.ellipse([C - 106, C - 190 - 178, C + 106, C - 190 + 178], fill=col + (168,))
    layer = layer.rotate(-ang, resample=Image.BICUBIC, center=(C, C))
    petal_layer_all = Image.alpha_composite(petal_layer_all, layer)
petal_layer_all = petal_layer_all.filter(ImageFilter.GaussianBlur(1.6))

# clip petals to the white rounded square
mask = Image.new("L", (S, S), 0)
md = ImageDraw.Draw(mask)
md.rounded_rectangle([24, 24, S - 24, S - 24], radius=235, fill=255)
icon.paste(petal_layer_all, (0, 0), Image.composite(petal_layer_all.split()[3], Image.new("L", (S, S), 0), mask))
# simpler correct clip: composite petals only where mask
base = icon.copy()
tmp = Image.new("RGBA", (S, S), (0, 0, 0, 0))
tmp = Image.alpha_composite(tmp, petal_layer_all)
clipped = Image.new("RGBA", (S, S), (0, 0, 0, 0))
clipped.paste(tmp, (0, 0), mask)
icon = Image.alpha_composite(base, clipped)
d = ImageDraw.Draw(icon)

# centre: small white dot, then letter M (dark + white outline)
d.ellipse([C - 24, C - 24, C + 24, C + 24], fill=(255, 255, 255, 255))
font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 148)
d.text((C, C), "M", font=font, anchor="mm", fill=(26, 38, 64, 255),
       stroke_width=9, stroke_fill=(255, 255, 255, 255))

icon.save("/home/hatch/workspace/my-pictures/icon/mypictures-icon-1024.png")
print("master saved")

# ---------- comparison ----------
orig = Image.open("/home/hatch/workspace/user/files/Screenshot_20261129-090418_Gallery_29_vub6.jpg").convert("RGB")
crop = orig.crop((78, 338, 662, 822)).resize((420, 420), Image.LANCZOS)

W, H = 1500, 620
comp = Image.new("RGB", (W, H), (255, 255, 255))
cell = 420
xs = [40, 540, 1040]
comp.paste(crop, (xs[0], 40))
new_big = icon.resize((cell, cell), Image.LANCZOS)
comp.paste(new_big, (xs[1], 40), new_big)
small = icon.resize((96, 96), Image.LANCZOS)
comp.paste(small, (xs[2] + (cell - 96) // 2, 40 + (cell - 96) // 2), small)

try:
    lf = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc", 44)
except Exception:
    lf = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSerifCJK-Bold.ttc", 44)
cd = ImageDraw.Draw(comp)
for x, label in zip(xs, ["原图", "新图标", "桌面大小"]):
    cd.text((x + cell // 2, 520), label, font=lf, anchor="mm", fill=(40, 40, 40))
comp.save("/home/hatch/workspace/my-pictures/icon/icon-compare.png")
print("compare saved")
